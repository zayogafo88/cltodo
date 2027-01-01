import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError, apiFetch, getCachedUser, getToken, setCachedUser } from '../api/client.ts';
import type { ListGroup, RecurrenceRule, TaskItem, TaskStep, TodoList, User } from '../types.ts';
import { localTodayString } from '../types.ts';
import { computeNextDueDate, generateUuid, shouldSpawnNextRecurrence } from '../utils/recurrence.ts';

const STORE_KEY = 'ctd_local_store_v1';

export const LOCAL_DEFAULT_LIST_ID = 'local-default';
export const SYNC_DEBOUNCE_MS = 30_000;
export const RESUME_COOLDOWN_MS = 5 * 60_000;
export const RECONNECT_COOLDOWN_MS = 60_000;

export type SyncStatus = 'idle' | 'syncing' | 'synced' | 'offline' | 'error' | 'auth_expired';

interface OutboxGroup {
  rev: number;
  data: ListGroup;
  base_updated_at?: number;
}
interface OutboxDeleted {
  rev: number;
}
interface OutboxList {
  rev: number;
  data: TodoList;
  deleted_at?: number | null;
  base_updated_at?: number;
}
interface OutboxGroupAssign {
  rev: number;
  group_id: string | null;
}
interface OutboxTask {
  rev: number;
  data: TaskItem;
  deleted_at?: number | null;
  base_updated_at?: number;
}
interface OutboxStep {
  rev: number;
  data: TaskStep;
  deleted_at?: number | null;
  base_updated_at?: number;
}

interface Outbox {
  groups: Record<string, OutboxGroup>;
  deletedGroupIds: Record<string, OutboxDeleted>;
  lists: Record<string, OutboxList>;
  groupAssignments: Record<string, OutboxGroupAssign>;
  tasks: Record<string, OutboxTask>;
  steps: Record<string, OutboxStep>;
}

interface PersistedStore {
  userId: string;
  cursor: number;
  serverOffsetMs: number;
  lastSyncAt: number;
  lists: TodoList[];
  groups: ListGroup[];
  tasks: TaskItem[];
  outbox: Outbox;
}

interface SyncResponse {
  ok: boolean;
  applied: number;
  user: User;
  serverTime: number;
  cursor: number;
  full: boolean;
  lists: TodoList[];
  groups: ListGroup[];
  tasks: Array<TaskItem & { deleted_at?: number | null }>;
  steps: Array<TaskStep & { deleted_at?: number | null }>;
}

function emptyOutbox(): Outbox {
  return {
    groups: {},
    deletedGroupIds: {},
    lists: {},
    groupAssignments: {},
    tasks: {},
    steps: {},
  };
}

function countOutbox(outbox: Outbox): number {
  return (
    Object.keys(outbox.groups).length +
    Object.keys(outbox.deletedGroupIds).length +
    Object.keys(outbox.lists).length +
    Object.keys(outbox.groupAssignments).length +
    Object.keys(outbox.tasks).length +
    Object.keys(outbox.steps).length
  );
}

function emptyStore(userId = ''): PersistedStore {
  return {
    userId,
    cursor: 0,
    serverOffsetMs: 0,
    lastSyncAt: 0,
    lists: [],
    groups: [],
    tasks: [],
    outbox: emptyOutbox(),
  };
}

function loadStore(): PersistedStore {
  try {
    const raw = localStorage.getItem(STORE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<PersistedStore>;
      return {
        userId: parsed.userId ?? '',
        cursor: Number(parsed.cursor) || 0,
        serverOffsetMs: Number(parsed.serverOffsetMs) || 0,
        lastSyncAt: Number(parsed.lastSyncAt) || 0,
        lists: Array.isArray(parsed.lists) ? parsed.lists : [],
        groups: Array.isArray(parsed.groups) ? parsed.groups : [],
        tasks: Array.isArray(parsed.tasks) ? parsed.tasks : [],
        outbox: {
          groups: parsed.outbox?.groups ?? {},
          deletedGroupIds: parsed.outbox?.deletedGroupIds ?? {},
          lists: parsed.outbox?.lists ?? {},
          groupAssignments: parsed.outbox?.groupAssignments ?? {},
          tasks: parsed.outbox?.tasks ?? {},
          steps: parsed.outbox?.steps ?? {},
        },
      };
    }
  } catch {
    // ignore corrupt cache
  }

  // Upgrade seed from pre-v1 caches
  const seeded = emptyStore(getCachedUser()?.id ?? '');
  try {
    const oldLists = localStorage.getItem('cloudtodo_cache_lists');
    const oldGroups = localStorage.getItem('cloudtodo_cache_groups');
    if (oldLists) seeded.lists = JSON.parse(oldLists) as TodoList[];
    if (oldGroups) seeded.groups = JSON.parse(oldGroups) as ListGroup[];
  } catch {
    // ignore
  }
  return seeded;
}

function saveStore(store: PersistedStore): void {
  try {
    localStorage.setItem(STORE_KEY, JSON.stringify(store));
  } catch {
    // storage quota exceeded - keep in-memory state alive
  }
}

function enrichListNames(tasks: TaskItem[], lists: TodoList[]): TaskItem[] {
  const byId = new Map(lists.map((l) => [l.id, l]));
  return tasks.map((t) => {
    const list = byId.get(t.list_id);
    if (!list) return t;
    return {
      ...t,
      list_name: list.name,
      list_theme_gradient: list.theme_gradient,
    };
  });
}

function sortGroups(groups: ListGroup[]): ListGroup[] {
  return [...groups].sort((a, b) => (a.sort_order ?? 0) - (b.sort_order ?? 0));
}

function sortSteps(steps: TaskStep[]): TaskStep[] {
  return [...steps].sort((a, b) => (a.sort_order ?? 0) - (b.sort_order ?? 0));
}

export type CreateTaskInput = {
  id?: string;
  list_id: string;
  title: string;
  note?: string;
  is_important?: boolean | number;
  my_day_date?: string | null;
  due_date?: string | null;
  due_time?: string | null;
  duration_minutes?: number;
  recurrence_rule?: RecurrenceRule;
  steps?: Array<{ title: string }>;
};

export function useLocalStore(options: {
  user: User | null;
  onUserUpdated: (user: User) => void;
  onBootSyncDone: () => void;
  onToast: (msg: string) => void;
}) {
  const { user, onUserUpdated, onBootSyncDone, onToast } = options;

  const [store, setStore] = useState<PersistedStore>(loadStore);
  const storeRef = useRef<PersistedStore>(store);
  const revRef = useRef<number>(1);
  const debounceRef = useRef<number | null>(null);
  const reconnectTimerRef = useRef<number | null>(null);
  const inFlightRef = useRef<boolean>(false);
  const queuedForceRef = useRef<boolean>(false);
  const authExpiredRef = useRef<boolean>(false);

  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  const [syncStatus, setSyncStatus] = useState<SyncStatus>(() =>
    typeof navigator !== 'undefined' && !navigator.onLine ? 'offline' : 'idle'
  );
  const [authExpired, setAuthExpired] = useState<boolean>(false);

  const onUserUpdatedRef = useRef(onUserUpdated);
  onUserUpdatedRef.current = onUserUpdated;
  const onBootSyncDoneRef = useRef(onBootSyncDone);
  onBootSyncDoneRef.current = onBootSyncDone;
  const onToastRef = useRef(onToast);
  onToastRef.current = onToast;
  const userRef = useRef(user);
  userRef.current = user;

  // Ensure revRef stays above any persisted rev after reload
  useEffect(() => {
    const o = storeRef.current.outbox;
    let maxRev = revRef.current;
    for (const r of [
      ...Object.values(o.groups),
      ...Object.values(o.deletedGroupIds),
      ...Object.values(o.lists),
      ...Object.values(o.groupAssignments),
      ...Object.values(o.tasks),
      ...Object.values(o.steps),
    ]) {
      if (r.rev >= maxRev) maxRev = r.rev + 1;
    }
    revRef.current = maxRev;
  }, []);

  const commit = useCallback((updater: (prev: PersistedStore) => PersistedStore): PersistedStore => {
    const next = updater(storeRef.current);
    storeRef.current = next;
    setStore(next);
    saveStore(next);
    return next;
  }, []);

  const clearDebounce = useCallback(() => {
    if (debounceRef.current !== null) {
      window.clearTimeout(debounceRef.current);
      debounceRef.current = null;
    }
  }, []);

  const nextRev = () => {
    revRef.current += 1;
    return revRef.current;
  };

  const nextTs = (existing?: number) => {
    const now = Date.now() + storeRef.current.serverOffsetMs;
    return Math.max(now, (existing ?? 0) + 1);
  };

  const syncNow = useCallback(
    async (opts?: { force?: boolean; keepalive?: boolean }): Promise<boolean> => {
      const token = getToken();
      if (!token) {
        onBootSyncDoneRef.current();
        return false;
      }
      if (authExpiredRef.current && !opts?.force) {
        onBootSyncDoneRef.current();
        return false;
      }
      if (typeof navigator !== 'undefined' && !navigator.onLine) {
        setIsOnline(false);
        setSyncStatus('offline');
        onBootSyncDoneRef.current();
        return false;
      }
      if (inFlightRef.current) {
        if (opts?.force) queuedForceRef.current = true;
        return false;
      }

      clearDebounce();
      inFlightRef.current = true;
      setSyncStatus('syncing');

      const snap = storeRef.current;
      const out = snap.outbox;

      const sentRevs = {
        groups: new Map(Object.entries(out.groups).map(([k, v]) => [k, v.rev])),
        deletedGroupIds: new Map(Object.entries(out.deletedGroupIds).map(([k, v]) => [k, v.rev])),
        lists: new Map(Object.entries(out.lists).map(([k, v]) => [k, v.rev])),
        groupAssignments: new Map(Object.entries(out.groupAssignments).map(([k, v]) => [k, v.rev])),
        tasks: new Map(Object.entries(out.tasks).map(([k, v]) => [k, v.rev])),
        steps: new Map(Object.entries(out.steps).map(([k, v]) => [k, v.rev])),
      };

      const pushGroups = Object.values(out.groups).map((entry) => ({
        id: entry.data.id,
        name: entry.data.name,
        is_collapsed: entry.data.is_collapsed,
        sort_order: entry.data.sort_order,
        updated_at: entry.data.updated_at,
        base_updated_at: entry.base_updated_at,
      }));
      const pushDeletedGroupIds = Object.keys(out.deletedGroupIds);
      const pushLists = Object.values(out.lists).map((entry) => ({
        id: entry.data.id,
        name: entry.data.name,
        icon: entry.data.icon,
        theme_color: entry.data.theme_color,
        theme_gradient: entry.data.theme_gradient,
        sort_order: entry.data.sort_order,
        updated_at: entry.data.updated_at,
        base_updated_at: entry.base_updated_at,
        deleted_at: entry.deleted_at ?? null,
      }));
      const pushGroupAssignments = Object.entries(out.groupAssignments).map(([list_id, entry]) => ({
        list_id,
        group_id: entry.group_id,
      }));
      const pushTasks = Object.values(out.tasks).map((entry) => ({
        id: entry.data.id,
        list_id: entry.data.list_id,
        title: entry.data.title,
        note: entry.data.note,
        is_completed: entry.data.is_completed,
        completed_at: entry.data.completed_at,
        is_important: entry.data.is_important,
        my_day_date: entry.data.my_day_date,
        due_date: entry.data.due_date,
        due_time: entry.data.due_time,
        duration_minutes: entry.data.duration_minutes,
        recurrence_rule: entry.data.recurrence_rule,
        created_at: entry.data.created_at,
        updated_at: entry.data.updated_at,
        base_updated_at: entry.base_updated_at,
        deleted_at: entry.deleted_at ?? null,
      }));
      const pushSteps = Object.values(out.steps).map((entry) => ({
        id: entry.data.id,
        task_id: entry.data.task_id,
        title: entry.data.title,
        is_completed: entry.data.is_completed,
        sort_order: entry.data.sort_order,
        updated_at: entry.data.updated_at,
        base_updated_at: entry.base_updated_at,
        deleted_at: entry.deleted_at ?? null,
      }));

      const hasPush =
        pushGroups.length > 0 ||
        pushDeletedGroupIds.length > 0 ||
        pushLists.length > 0 ||
        pushGroupAssignments.length > 0 ||
        pushTasks.length > 0 ||
        pushSteps.length > 0;

      const bodyObj: Record<string, unknown> = {
        cursor: snap.cursor,
        tz_offset_minutes: new Date().getTimezoneOffset(),
      };
      if (hasPush) {
        bodyObj.push = {
          groups: pushGroups,
          deleted_group_ids: pushDeletedGroupIds,
          lists: pushLists,
          group_assignments: pushGroupAssignments,
          tasks: pushTasks,
          steps: pushSteps,
        };
      }
      const bodyStr = JSON.stringify(bodyObj);
      const useKeepalive = Boolean(opts?.keepalive && bodyStr.length < 60_000);

      try {
        const res = await apiFetch<SyncResponse>('/api/v1/sync', {
          method: 'POST',
          body: bodyStr,
          keepalive: useKeepalive,
        });

        authExpiredRef.current = false;
        setAuthExpired(false);
        setIsOnline(true);
        setCachedUser(res.user);
        onUserUpdatedRef.current(res.user);

        const nextServerOffset = res.serverTime - Date.now();
        let hasRemainingDirty = false;

        commit((prev) => {
          // Prune only entries whose rev matches what we sent (protect mid-flight edits!)
          const rem: Outbox = {
            groups: { ...prev.outbox.groups },
            deletedGroupIds: { ...prev.outbox.deletedGroupIds },
            lists: { ...prev.outbox.lists },
            groupAssignments: { ...prev.outbox.groupAssignments },
            tasks: { ...prev.outbox.tasks },
            steps: { ...prev.outbox.steps },
          };

          for (const [k, rev] of sentRevs.groups) if (rem.groups[k]?.rev === rev) delete rem.groups[k];
          for (const [k, rev] of sentRevs.deletedGroupIds)
            if (rem.deletedGroupIds[k]?.rev === rev) delete rem.deletedGroupIds[k];
          for (const [k, rev] of sentRevs.lists) if (rem.lists[k]?.rev === rev) delete rem.lists[k];
          for (const [k, rev] of sentRevs.groupAssignments)
            if (rem.groupAssignments[k]?.rev === rev) delete rem.groupAssignments[k];
          for (const [k, rev] of sentRevs.tasks) if (rem.tasks[k]?.rev === rev) delete rem.tasks[k];
          for (const [k, rev] of sentRevs.steps) if (rem.steps[k]?.rev === rev) delete rem.steps[k];

          hasRemainingDirty = countOutbox(rem) > 0;

          // Merge groups (server returns full active list)
          const groupMap = new Map<string, ListGroup>();
          for (const g of res.groups) {
            if (rem.deletedGroupIds[g.id]) continue;
            groupMap.set(g.id, g);
          }
          for (const [id, entry] of Object.entries(rem.groups)) {
            if (!rem.deletedGroupIds[id]) groupMap.set(id, entry.data);
          }
          const mergedGroups = sortGroups(Array.from(groupMap.values()));

          // Merge lists (server returns full active list)
          const listMap = new Map<string, TodoList>();
          for (const l of res.lists) {
            if (rem.lists[l.id]?.deleted_at) continue;
            listMap.set(l.id, l);
          }
          for (const [id, entry] of Object.entries(rem.lists)) {
            if (entry.deleted_at) listMap.delete(id);
            else listMap.set(id, entry.data);
          }
          for (const [listId, assign] of Object.entries(rem.groupAssignments)) {
            const existingList = listMap.get(listId);
            if (existingList) listMap.set(listId, { ...existingList, group_id: assign.group_id });
          }
          const mergedLists = Array.from(listMap.values());
          const validListIds = new Set(mergedLists.map((l) => l.id));

          // Merge tasks + steps
          const taskMap = new Map<string, TaskItem>();
          if (res.full) {
            const stepsByTask = new Map<string, TaskStep[]>();
            for (const s of res.steps) {
              if (s.deleted_at) continue;
              const arr = stepsByTask.get(s.task_id) ?? [];
              arr.push({
                id: s.id,
                task_id: s.task_id,
                title: s.title,
                is_completed: s.is_completed,
                sort_order: s.sort_order,
                updated_at: s.updated_at,
              });
              stepsByTask.set(s.task_id, arr);
            }
            for (const t of res.tasks) {
              if (t.deleted_at) continue;
              taskMap.set(t.id, {
                ...t,
                steps: sortSteps(stepsByTask.get(t.id) ?? []),
              });
            }
          } else {
            for (const t of prev.tasks) {
              taskMap.set(t.id, t);
            }
            for (const t of res.tasks) {
              const dirty = rem.tasks[t.id];
              if (dirty) continue;
              if (t.deleted_at) {
                taskMap.delete(t.id);
              } else {
                const existing = taskMap.get(t.id);
                taskMap.set(t.id, {
                  ...t,
                  steps: existing ? existing.steps : [],
                });
              }
            }
            // Apply incremental step deltas while preserving dirty steps
            const dirtySteps = rem.steps;
            for (const s of res.steps) {
              if (dirtySteps[s.id]) continue;
              const parent = taskMap.get(s.task_id);
              if (!parent) continue;
              const filtered = parent.steps.filter((x) => x.id !== s.id);
              if (!s.deleted_at) {
                filtered.push({
                  id: s.id,
                  task_id: s.task_id,
                  title: s.title,
                  is_completed: s.is_completed,
                  sort_order: s.sort_order,
                  updated_at: s.updated_at,
                });
              }
              taskMap.set(s.task_id, { ...parent, steps: sortSteps(filtered) });
            }
          }

          // Re-apply still-dirty tasks (mid-flight edits)
          for (const [id, entry] of Object.entries(rem.tasks)) {
            if (entry.deleted_at) {
              taskMap.delete(id);
            } else {
              const serverVersion = taskMap.get(id);
              taskMap.set(id, {
                ...entry.data,
                steps: entry.data.steps ?? serverVersion?.steps ?? [],
              });
            }
          }

          // Re-apply still-dirty steps (mid-flight edits)
          for (const [id, entry] of Object.entries(rem.steps)) {
            const parent = taskMap.get(entry.data.task_id);
            if (!parent) continue;
            const filtered = parent.steps.filter((x) => x.id !== id);
            if (!entry.deleted_at) filtered.push(entry.data);
            taskMap.set(parent.id, { ...parent, steps: sortSteps(filtered) });
          }

          // Drop non-dirty tasks whose list is no longer accessible (e.g. removed from shared list or deleted)
          for (const [id, t] of Array.from(taskMap.entries())) {
            if (!validListIds.has(t.list_id) && !rem.tasks[id]) {
              taskMap.delete(id);
            }
          }

          return {
            userId: res.user.id,
            cursor: res.serverTime,
            serverOffsetMs: nextServerOffset,
            lastSyncAt: Date.now(),
            lists: mergedLists,
            groups: mergedGroups,
            tasks: enrichListNames(Array.from(taskMap.values()), mergedLists),
            outbox: rem,
          };
        });

        setSyncStatus('synced');
        onBootSyncDoneRef.current();

        if (hasRemainingDirty && debounceRef.current === null) {
          debounceRef.current = window.setTimeout(() => {
            debounceRef.current = null;
            void syncNow();
          }, SYNC_DEBOUNCE_MS);
        }
        return true;
      } catch (err) {
        onBootSyncDoneRef.current();
        if (err instanceof ApiError && err.status === 401) {
          // NEVER wipe token, cached user, local data, or pending outbox on 401!
          authExpiredRef.current = true;
          setAuthExpired(true);
          setSyncStatus('auth_expired');
          onToastRef.current('登录已过期，本地数据已保留，请重新登录以同步');
          return false;
        }
        if (typeof navigator !== 'undefined' && !navigator.onLine) {
          setIsOnline(false);
          setSyncStatus('offline');
        } else {
          setSyncStatus('error');
        }
        return false;
      } finally {
        inFlightRef.current = false;
        if (queuedForceRef.current) {
          queuedForceRef.current = false;
          void syncNow({ force: true });
        }
      }
    },
    [clearDebounce, commit]
  );

  const scheduleDebouncedSync = useCallback(() => {
    if (typeof navigator !== 'undefined' && !navigator.onLine) {
      setSyncStatus('offline');
      return;
    }
    clearDebounce();
    debounceRef.current = window.setTimeout(() => {
      debounceRef.current = null;
      void syncNow();
    }, SYNC_DEBOUNCE_MS);
  }, [clearDebounce, syncNow]);

  // Startup sync (runs once when token exists) + online/offline + visibility + pagehide
  const hasToken = Boolean(getToken());
  useEffect(() => {
    if (!hasToken) {
      onBootSyncDoneRef.current();
      return;
    }

    if (typeof navigator !== 'undefined' && navigator.onLine) {
      void syncNow();
    } else {
      setIsOnline(false);
      setSyncStatus('offline');
      onBootSyncDoneRef.current();
    }

    const handleOnline = () => {
      setIsOnline(true);
      if (reconnectTimerRef.current !== null) window.clearTimeout(reconnectTimerRef.current);
      reconnectTimerRef.current = window.setTimeout(() => {
        reconnectTimerRef.current = null;
        const s = storeRef.current;
        const dirty = countOutbox(s.outbox) > 0;
        if (dirty || !s.lastSyncAt || Date.now() - s.lastSyncAt >= RECONNECT_COOLDOWN_MS) {
          void syncNow();
        }
      }, 1500);
    };

    const handleOffline = () => {
      setIsOnline(false);
      setSyncStatus('offline');
    };

    const handleVisibility = () => {
      if (document.visibilityState === 'hidden') {
        if (countOutbox(storeRef.current.outbox) > 0 && navigator.onLine) {
          void syncNow({ keepalive: true });
        }
      } else if (document.visibilityState === 'visible') {
        if (!navigator.onLine) {
          setIsOnline(false);
          setSyncStatus('offline');
          return;
        }
        const s = storeRef.current;
        const dirty = countOutbox(s.outbox) > 0;
        if (dirty || Date.now() - s.lastSyncAt >= RESUME_COOLDOWN_MS) {
          void syncNow();
        }
      }
    };

    const handlePageHide = () => {
      if (countOutbox(storeRef.current.outbox) > 0 && navigator.onLine) {
        void syncNow({ keepalive: true });
      }
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    document.addEventListener('visibilitychange', handleVisibility);
    window.addEventListener('pagehide', handlePageHide);

    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
      document.removeEventListener('visibilitychange', handleVisibility);
      window.removeEventListener('pagehide', handlePageHide);
      clearDebounce();
      if (reconnectTimerRef.current !== null) {
        window.clearTimeout(reconnectTimerRef.current);
        reconnectTimerRef.current = null;
      }
    };
  }, [hasToken, clearDebounce, syncNow]);

  // --- Local-First Mutations (0ms, offline-capable, 30s debounced merged sync) ---

  const createTask = useCallback(
    (input: CreateTaskInput): TaskItem => {
      const currentUser = userRef.current;
      const now = nextTs();
      const id = input.id || generateUuid();
      const list = storeRef.current.lists.find((l) => l.id === input.list_id);
      const steps: TaskStep[] = (input.steps ?? []).map((s, idx) => ({
        id: generateUuid(),
        task_id: id,
        title: s.title,
        is_completed: 0,
        sort_order: idx,
        updated_at: now,
      }));
      const task: TaskItem = {
        id,
        list_id: input.list_id,
        creator_id: currentUser?.id ?? '',
        creator_username: currentUser?.username ?? '',
        list_name: list?.name,
        list_theme_gradient: list?.theme_gradient,
        title: input.title,
        note: input.note ?? '',
        is_completed: 0,
        completed_at: null,
        is_important: input.is_important ? 1 : 0,
        my_day_date: input.my_day_date ?? null,
        due_date: input.due_date ?? null,
        due_time: input.due_time ?? null,
        duration_minutes: input.duration_minutes ?? 60,
        reminder_at: null,
        recurrence_rule: input.recurrence_rule ?? 'none',
        created_at: now,
        updated_at: now,
        effective_my_day_date: input.my_day_date ?? null,
        steps,
      };

      commit((prev) => {
        const nextSteps = { ...prev.outbox.steps };
        for (const s of steps) {
          nextSteps[s.id] = { rev: nextRev(), data: s, deleted_at: null };
        }
        return {
          ...prev,
          tasks: [task, ...prev.tasks],
          outbox: {
            ...prev.outbox,
            tasks: {
              ...prev.outbox.tasks,
              [task.id]: { rev: nextRev(), data: task, deleted_at: null },
            },
            steps: nextSteps,
          },
        };
      });
      scheduleDebouncedSync();
      return task;
    },
    [commit, scheduleDebouncedSync]
  );

  const updateTask = useCallback(
    (taskId: string, patch: Partial<TaskItem>) => {
      let mutated = false;
      commit((prev) => {
        const target = prev.tasks.find((t) => t.id === taskId);
        if (!target) return prev;
        mutated = true;
        const ts = nextTs(target.updated_at);
        const list = patch.list_id ? prev.lists.find((l) => l.id === patch.list_id) : undefined;
        const updated: TaskItem = {
          ...target,
          ...patch,
          id: target.id,
          list_name: list ? list.name : target.list_name,
          list_theme_gradient: list ? list.theme_gradient : target.list_theme_gradient,
          updated_at: ts,
          effective_my_day_date:
            patch.my_day_date !== undefined ? patch.my_day_date : target.effective_my_day_date,
        };
        const existingOutbox = prev.outbox.tasks[taskId];
        return {
          ...prev,
          tasks: prev.tasks.map((t) => (t.id === taskId ? updated : t)),
          outbox: {
            ...prev.outbox,
            tasks: {
              ...prev.outbox.tasks,
              [taskId]: {
                rev: nextRev(),
                data: updated,
                deleted_at: null,
                base_updated_at: existingOutbox ? existingOutbox.base_updated_at : target.updated_at,
              },
            },
          },
        };
      });
      if (mutated) scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const toggleComplete = useCallback(
    (taskId: string): { completed: boolean; spawnedTask: TaskItem | null } => {
      let completed = false;
      let spawnedTask: TaskItem | null = null;
      commit((prev) => {
        const target = prev.tasks.find((t) => t.id === taskId);
        if (!target) return prev;
        completed = !target.is_completed;
        const ts = nextTs(target.updated_at);
        const updated: TaskItem = {
          ...target,
          is_completed: completed ? 1 : 0,
          completed_at: completed ? ts : null,
          updated_at: ts,
        };
        const existingOutbox = prev.outbox.tasks[taskId];
        const nextTasksOutbox: Record<string, OutboxTask> = {
          ...prev.outbox.tasks,
          [taskId]: {
            rev: nextRev(),
            data: updated,
            deleted_at: null,
            base_updated_at: existingOutbox ? existingOutbox.base_updated_at : target.updated_at,
          },
        };
        const nextStepsOutbox: Record<string, OutboxStep> = { ...prev.outbox.steps };
        let nextTasks = prev.tasks.map((t) => (t.id === taskId ? updated : t));

        // Local recurrence spawn: only the latest date occurrence may spawn the next task
        if (completed && !target.is_completed && target.recurrence_rule !== 'none') {
          const nextDueDate = computeNextDueDate(target.due_date, target.recurrence_rule);
          if (nextDueDate && shouldSpawnNextRecurrence(target, prev.tasks, nextDueDate)) {
            const nextId = generateUuid();
            const copiedSteps: TaskStep[] = target.steps.map((s, idx) => ({
              id: generateUuid(),
              task_id: nextId,
              title: s.title,
              is_completed: 0,
              sort_order: s.sort_order ?? idx,
              updated_at: ts,
            }));
            spawnedTask = {
              ...target,
              id: nextId,
              is_completed: 0,
              completed_at: null,
              my_day_date: nextDueDate === localTodayString() ? nextDueDate : null,
              effective_my_day_date: nextDueDate === localTodayString() ? nextDueDate : null,
              due_date: nextDueDate,
              created_at: ts,
              updated_at: ts,
              steps: copiedSteps,
            };
            nextTasks = [spawnedTask, ...nextTasks];
            nextTasksOutbox[nextId] = {
              rev: nextRev(),
              data: spawnedTask,
              deleted_at: null,
            };
            for (const st of copiedSteps) {
              nextStepsOutbox[st.id] = { rev: nextRev(), data: st, deleted_at: null };
            }
          }
        }

        return {
          ...prev,
          tasks: nextTasks,
          outbox: {
            ...prev.outbox,
            tasks: nextTasksOutbox,
            steps: nextStepsOutbox,
          },
        };
      });
      scheduleDebouncedSync();
      return { completed, spawnedTask };
    },
    [commit, scheduleDebouncedSync]
  );

  const deleteTasks = useCallback(
    (taskIds: string[]) => {
      if (taskIds.length === 0) return;
      const idSet = new Set(taskIds);
      commit((prev) => {
        const nextTasksOutbox = { ...prev.outbox.tasks };
        const nextStepsOutbox = { ...prev.outbox.steps };
        for (const id of idSet) {
          const target = prev.tasks.find((t) => t.id === id);
          if (!target) continue;
          const ts = nextTs(target.updated_at);
          const existing = nextTasksOutbox[id];
          // Remove pending step entries belonging to this deleted task
          for (const [sid, sEntry] of Object.entries(nextStepsOutbox)) {
            if (sEntry.data.task_id === id) delete nextStepsOutbox[sid];
          }
          // If task was never synced to server (no base_updated_at & was created locally), drop it from outbox
          if (existing && existing.base_updated_at === undefined && !inFlightRef.current) {
            delete nextTasksOutbox[id];
          } else {
            nextTasksOutbox[id] = {
              rev: nextRev(),
              data: { ...target, updated_at: ts },
              deleted_at: ts,
              base_updated_at: existing ? existing.base_updated_at : target.updated_at,
            };
          }
        }
        return {
          ...prev,
          tasks: prev.tasks.filter((t) => !idSet.has(t.id)),
          outbox: {
            ...prev.outbox,
            tasks: nextTasksOutbox,
            steps: nextStepsOutbox,
          },
        };
      });
      scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const deleteTask = useCallback((taskId: string) => deleteTasks([taskId]), [deleteTasks]);

  const addStep = useCallback(
    (taskId: string, title: string): TaskStep | null => {
      const trimmed = title.trim();
      if (!trimmed) return null;
      let created: TaskStep | null = null;
      commit((prev) => {
        const parent = prev.tasks.find((t) => t.id === taskId);
        if (!parent) return prev;
        const ts = nextTs();
        created = {
          id: generateUuid(),
          task_id: taskId,
          title: trimmed,
          is_completed: 0,
          sort_order: parent.steps.length,
          updated_at: ts,
        };
        return {
          ...prev,
          tasks: prev.tasks.map((t) => (t.id === taskId ? { ...t, steps: [...t.steps, created!] } : t)),
          outbox: {
            ...prev.outbox,
            steps: {
              ...prev.outbox.steps,
              [created.id]: { rev: nextRev(), data: created, deleted_at: null },
            },
          },
        };
      });
      if (created) scheduleDebouncedSync();
      return created;
    },
    [commit, scheduleDebouncedSync]
  );

  const toggleStep = useCallback(
    (stepId: string, completed: boolean) => {
      let mutated = false;
      commit((prev) => {
        let updatedStep: TaskStep | null = null;
        let origUpdatedAt: number | undefined;
        const nextTasks = prev.tasks.map((t) => {
          const match = t.steps.find((s) => s.id === stepId);
          if (!match) return t;
          mutated = true;
          origUpdatedAt = match.updated_at;
          updatedStep = {
            ...match,
            is_completed: completed ? 1 : 0,
            updated_at: nextTs(match.updated_at),
          };
          return {
            ...t,
            steps: t.steps.map((s) => (s.id === stepId ? updatedStep! : s)),
          };
        });
        if (!updatedStep) return prev;
        const existing = prev.outbox.steps[stepId];
        return {
          ...prev,
          tasks: nextTasks,
          outbox: {
            ...prev.outbox,
            steps: {
              ...prev.outbox.steps,
              [stepId]: {
                rev: nextRev(),
                data: updatedStep,
                deleted_at: null,
                base_updated_at: existing ? existing.base_updated_at : origUpdatedAt,
              },
            },
          },
        };
      });
      if (mutated) scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const deleteStep = useCallback(
    (stepId: string) => {
      let mutated = false;
      commit((prev) => {
        let target: TaskStep | null = null;
        const nextTasks = prev.tasks.map((t) => {
          const match = t.steps.find((s) => s.id === stepId);
          if (!match) return t;
          mutated = true;
          target = match;
          return { ...t, steps: t.steps.filter((s) => s.id !== stepId) };
        });
        if (!target) return prev;
        const stepObj = target as TaskStep;
        const nextStepsOutbox = { ...prev.outbox.steps };
        const existing = nextStepsOutbox[stepId];
        if (existing && existing.base_updated_at === undefined && !inFlightRef.current) {
          delete nextStepsOutbox[stepId];
        } else {
          const ts = nextTs(stepObj.updated_at);
          nextStepsOutbox[stepId] = {
            rev: nextRev(),
            data: { ...stepObj, updated_at: ts },
            deleted_at: ts,
            base_updated_at: existing ? existing.base_updated_at : stepObj.updated_at,
          };
        }
        return {
          ...prev,
          tasks: nextTasks,
          outbox: { ...prev.outbox, steps: nextStepsOutbox },
        };
      });
      if (mutated) scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const createList = useCallback(
    (name: string, icon: string, themeGradient = 'theme-aurora'): TodoList => {
      const ts = nextTs();
      const list: TodoList = {
        id: generateUuid(),
        owner_id: userRef.current?.id ?? '',
        name: name.trim(),
        icon,
        theme_color: '#3b5bdb',
        theme_gradient: themeGradient,
        is_default: 0,
        share_enabled: 0,
        share_code: null,
        sort_order: ts,
        group_id: null,
        my_role: 'owner',
        member_count: 1,
        updated_at: ts,
      };
      commit((prev) => ({
        ...prev,
        lists: [...prev.lists, list],
        outbox: {
          ...prev.outbox,
          lists: {
            ...prev.outbox.lists,
            [list.id]: { rev: nextRev(), data: list, deleted_at: null },
          },
        },
      }));
      scheduleDebouncedSync();
      return list;
    },
    [commit, scheduleDebouncedSync]
  );

  const updateList = useCallback(
    (listId: string, patch: Partial<Pick<TodoList, 'name' | 'icon' | 'theme_color' | 'theme_gradient'>>) => {
      let mutated = false;
      commit((prev) => {
        const target = prev.lists.find((l) => l.id === listId);
        if (!target) return prev;
        mutated = true;
        const ts = nextTs(target.updated_at);
        const updated: TodoList = { ...target, ...patch, updated_at: ts };
        const nextLists = prev.lists.map((l) => (l.id === listId ? updated : l));
        const existing = prev.outbox.lists[listId];
        return {
          ...prev,
          lists: nextLists,
          tasks: enrichListNames(prev.tasks, nextLists),
          outbox: {
            ...prev.outbox,
            lists: {
              ...prev.outbox.lists,
              [listId]: {
                rev: nextRev(),
                data: updated,
                deleted_at: null,
                base_updated_at: existing ? existing.base_updated_at : target.updated_at,
              },
            },
          },
        };
      });
      if (mutated) scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const deleteList = useCallback(
    (listId: string) => {
      commit((prev) => {
        const target = prev.lists.find((l) => l.id === listId);
        if (!target || target.is_default) return prev;
        const ts = nextTs(target.updated_at);
        const nextListsOutbox = { ...prev.outbox.lists };
        const nextGroupAssignments = { ...prev.outbox.groupAssignments };
        const nextTasksOutbox = { ...prev.outbox.tasks };
        const nextStepsOutbox = { ...prev.outbox.steps };
        delete nextGroupAssignments[listId];

        const removedTaskIds = new Set(prev.tasks.filter((t) => t.list_id === listId).map((t) => t.id));
        for (const tid of removedTaskIds) delete nextTasksOutbox[tid];
        for (const [sid, sEntry] of Object.entries(nextStepsOutbox)) {
          if (removedTaskIds.has(sEntry.data.task_id)) delete nextStepsOutbox[sid];
        }

        const existing = nextListsOutbox[listId];
        if (existing && existing.base_updated_at === undefined && !inFlightRef.current) {
          delete nextListsOutbox[listId];
        } else {
          nextListsOutbox[listId] = {
            rev: nextRev(),
            data: { ...target, updated_at: ts },
            deleted_at: ts,
            base_updated_at: existing ? existing.base_updated_at : target.updated_at,
          };
        }
        return {
          ...prev,
          lists: prev.lists.filter((l) => l.id !== listId),
          tasks: prev.tasks.filter((t) => t.list_id !== listId),
          outbox: {
            ...prev.outbox,
            lists: nextListsOutbox,
            groupAssignments: nextGroupAssignments,
            tasks: nextTasksOutbox,
            steps: nextStepsOutbox,
          },
        };
      });
      scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const duplicateList = useCallback(
    (sourceList: TodoList): TodoList => {
      const created = createList(
        `${sourceList.name} 副本`,
        sourceList.icon,
        sourceList.theme_gradient || 'theme-aurora'
      );
      const pending = storeRef.current.tasks.filter((t) => t.list_id === sourceList.id && !t.is_completed);
      for (const t of pending) {
        createTask({
          list_id: created.id,
          title: t.title,
          note: t.note,
          is_important: Boolean(t.is_important),
          due_date: t.due_date,
          due_time: t.due_time,
          duration_minutes: t.duration_minutes,
          recurrence_rule: t.recurrence_rule,
          steps: t.steps.map((s) => ({ title: s.title })),
        });
      }
      return created;
    },
    [createList, createTask]
  );

  const createGroup = useCallback(
    (name: string): ListGroup => {
      const ts = nextTs();
      const group: ListGroup = {
        id: generateUuid(),
        name: name.trim(),
        is_collapsed: 0,
        sort_order: ts,
        updated_at: ts,
      };
      commit((prev) => ({
        ...prev,
        groups: sortGroups([...prev.groups, group]),
        outbox: {
          ...prev.outbox,
          groups: {
            ...prev.outbox.groups,
            [group.id]: { rev: nextRev(), data: group },
          },
        },
      }));
      scheduleDebouncedSync();
      return group;
    },
    [commit, scheduleDebouncedSync]
  );

  const updateGroup = useCallback(
    (groupId: string, patch: Partial<Pick<ListGroup, 'name' | 'is_collapsed' | 'sort_order'>>) => {
      let mutated = false;
      commit((prev) => {
        const target = prev.groups.find((g) => g.id === groupId);
        if (!target) return prev;
        mutated = true;
        const ts = nextTs(target.updated_at);
        const updated: ListGroup = { ...target, ...patch, updated_at: ts };
        const existing = prev.outbox.groups[groupId];
        return {
          ...prev,
          groups: prev.groups.map((g) => (g.id === groupId ? updated : g)),
          outbox: {
            ...prev.outbox,
            groups: {
              ...prev.outbox.groups,
              [groupId]: {
                rev: nextRev(),
                data: updated,
                base_updated_at: existing ? existing.base_updated_at : target.updated_at,
              },
            },
          },
        };
      });
      if (mutated) scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const deleteGroup = useCallback(
    (groupId: string) => {
      commit((prev) => {
        const nextGroupsOutbox = { ...prev.outbox.groups };
        const nextDeletedGroups = { ...prev.outbox.deletedGroupIds };
        const nextAssign = { ...prev.outbox.groupAssignments };
        const createdLocally =
          Boolean(nextGroupsOutbox[groupId]) &&
          nextGroupsOutbox[groupId].base_updated_at === undefined &&
          !inFlightRef.current;
        delete nextGroupsOutbox[groupId];
        if (!createdLocally) {
          nextDeletedGroups[groupId] = { rev: nextRev() };
        }
        for (const [lid, entry] of Object.entries(nextAssign)) {
          if (entry.group_id === groupId) delete nextAssign[lid];
        }
        return {
          ...prev,
          groups: prev.groups.filter((g) => g.id !== groupId),
          lists: prev.lists.map((l) => (l.group_id === groupId ? { ...l, group_id: null } : l)),
          outbox: {
            ...prev.outbox,
            groups: nextGroupsOutbox,
            deletedGroupIds: nextDeletedGroups,
            groupAssignments: nextAssign,
          },
        };
      });
      scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const setListGroup = useCallback(
    (listId: string, groupId: string | null) => {
      commit((prev) => ({
        ...prev,
        lists: prev.lists.map((l) => (l.id === listId ? { ...l, group_id: groupId } : l)),
        outbox: {
          ...prev.outbox,
          groupAssignments: {
            ...prev.outbox.groupAssignments,
            [listId]: { rev: nextRev(), group_id: groupId },
          },
        },
      }));
      scheduleDebouncedSync();
    },
    [commit, scheduleDebouncedSync]
  );

  const clearStoreForLogout = useCallback(() => {
    clearDebounce();
    authExpiredRef.current = false;
    setAuthExpired(false);
    const fresh = emptyStore('');
    storeRef.current = fresh;
    setStore(fresh);
    localStorage.removeItem(STORE_KEY);
    localStorage.removeItem('cloudtodo_cache_lists');
    localStorage.removeItem('cloudtodo_cache_counts');
    localStorage.removeItem('cloudtodo_cache_groups');
    setSyncStatus('idle');
  }, [clearDebounce]);

  const ensureGuestDefaultList = useCallback(() => {
    commit((prev) => {
      if (prev.lists.some((l) => l.is_default)) return prev;
      const now = Date.now();
      const defaultList: TodoList = {
        id: LOCAL_DEFAULT_LIST_ID,
        owner_id: 'guest',
        name: '任务',
        icon: '📥',
        theme_color: '#334155',
        theme_gradient: 'theme-graphite',
        is_default: 1,
        share_enabled: 0,
        share_code: null,
        sort_order: 0,
        group_id: null,
        my_role: 'owner',
        member_count: 1,
        updated_at: now,
      };
      return {
        ...prev,
        lists: [defaultList, ...prev.lists],
      };
    });
  }, [commit]);

  const onReauthenticated = useCallback(
    (nextUser: User) => {
      authExpiredRef.current = false;
      setAuthExpired(false);
      setCachedUser(nextUser);
      const prevUserId = storeRef.current.userId;
      // Only wipe local store if switching between two DIFFERENT real cloud accounts;
      // upgrading from guest / empty local mode preserves all local tasks/lists/groups to merge into cloud!
      if (prevUserId && prevUserId !== 'guest' && prevUserId !== nextUser.id) {
        const fresh = emptyStore(nextUser.id);
        storeRef.current = fresh;
        setStore(fresh);
        saveStore(fresh);
      }
      onUserUpdatedRef.current(nextUser);
      void syncNow({ force: true });
    },
    [syncNow]
  );

  const pendingCount = countOutbox(store.outbox);

  return {
    lists: store.lists,
    groups: store.groups,
    tasks: store.tasks,
    lastSyncAt: store.lastSyncAt,
    pendingCount,
    isOnline,
    syncStatus,
    authExpired,
    syncNow,
    ensureGuestDefaultList,
    createTask,
    updateTask,
    toggleComplete,
    deleteTask,
    deleteTasks,
    addStep,
    toggleStep,
    deleteStep,
    createList,
    updateList,
    deleteList,
    duplicateList,
    createGroup,
    updateGroup,
    deleteGroup,
    setListGroup,
    clearStoreForLogout,
    onReauthenticated,
  };
}
