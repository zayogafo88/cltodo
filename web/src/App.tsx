import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpDown,
  Calendar,
  Check,
  ChevronDown,
  ChevronRight,
  CloudOff,
  Download,
  FolderPlus,
  KeyRound,
  LogOut,
  Menu,
  MoreVertical,
  Pencil,
  Plus,
  QrCode,
  RefreshCw,
  Search,
  Settings,
  Share2,
  Shield,
  Star,
  Sun,
  Trash2,
  Users,
  X,
} from 'lucide-react';
import QRCode from 'qrcode';
import { apiFetch, downloadBackupJson, getCachedUser, getToken, setCachedUser, setToken } from './api/client.ts';
import {
  THEME_OPTIONS,
  localTodayString,
  type ListGroup,
  type SmartViewKey,
  type TaskItem,
  type TodoList,
  type User,
} from './types.ts';
import { formatRecurrenceCompact } from './utils/recurrence.ts';
import { AuthView } from './views/AuthView.tsx';
import { AdminView } from './views/AdminView.tsx';
import { CalendarTimelineView } from './views/CalendarTimelineView.tsx';
import { TaskDrawer } from './components/TaskDrawer.tsx';
import { ShareModal } from './components/ShareModal.tsx';
import { playTaskCompleteSound } from './utils/sound.ts';
import { QuickAddBar, type QuickRemind } from './components/QuickAddBar.tsx';
import { SettingsModal } from './components/SettingsModal.tsx';
import { ListMenuSheet } from './components/ListMenuSheet.tsx';
import { parseDateText } from './utils/dateTextParser.ts';
import { SORT_LABELS, getSort, setSort, usePrefs, type SortPref } from './utils/prefs.ts';
import { useLocalStore } from './store/localStore.ts';
import type { RecurrenceRule } from './types.ts';

type Mode =
  | { type: 'smart'; key: SmartViewKey }
  | { type: 'list'; id: string }
  | { type: 'calendar' }
  | { type: 'admin' };

type SmartCounts = { myday: number; important: number; planned: number };

const SMART_META: Record<SmartViewKey, { name: string; icon: string; theme: string }> = {
  myday: { name: '我的一天', icon: '☀️', theme: 'theme-aurora' },
  important: { name: '重要', icon: '⭐', theme: 'theme-rose' },
  planned: { name: '计划内', icon: '📅', theme: 'theme-forest' },
};

const LIST_ICON_CHOICES = ['📋', '🏠', '🛒', '💼', '📚', '💪', '✈️', '💡', '🎯', '🎵', '🍔', '⚡'];

const GUEST_MODE_KEY = 'cloudtodo_guest_mode';
const GUEST_USER: User = { id: 'guest', username: '本地离线用户', role: 'user', is_active: 1 };

export default function App() {
  const [guestMode, setGuestMode] = useState<boolean>(() => localStorage.getItem(GUEST_MODE_KEY) === '1');
  const [showGuestAuth, setShowGuestAuth] = useState<boolean>(false);
  const [user, setUser] = useState<User | null>(() => {
    if (!getToken()) {
      return localStorage.getItem(GUEST_MODE_KEY) === '1' ? GUEST_USER : null;
    }
    const cached = getCachedUser();
    if (cached) return cached;
    if (typeof navigator !== 'undefined' && !navigator.onLine) {
      return { id: '', username: '离线用户', role: 'user', is_active: 1 };
    }
    return null;
  });
  const [bootLoading, setBootLoading] = useState<boolean>(() =>
    Boolean(getToken() && !getCachedUser() && (typeof navigator === 'undefined' || navigator.onLine))
  );
  const [reLoginOpen, setReLoginOpen] = useState(false);
  const [reLoginPwd, setReLoginPwd] = useState('');
  const [reLoginLoading, setReLoginLoading] = useState(false);
  const [reLoginError, setReLoginError] = useState('');

  const [groupMenuOpenId, setGroupMenuOpenId] = useState<string | null>(null);
  const [groupMenuPos, setGroupMenuPos] = useState<{ top: number; left: number }>({ top: 0, left: 0 });
  const [createGroupOpen, setCreateGroupOpen] = useState(false);
  const [createGroupName, setCreateGroupName] = useState('');
  const [renameGroupTarget, setRenameGroupTarget] = useState<ListGroup | null>(null);
  const [renameGroupName, setRenameGroupName] = useState('');
  const [manageGroupTarget, setManageGroupTarget] = useState<ListGroup | null>(null);
  const [manageGroupIsNew, setManageGroupIsNew] = useState(false);
  const [mode, setMode] = useState<Mode>({ type: 'smart', key: 'myday' });
  const [selectedTaskId, setSelectedTaskId] = useState<string | null>(null);
  const [search, setSearch] = useState('');
  const [completedOpen, setCompletedOpen] = useState(true);

  const [quickTitle, setQuickTitle] = useState('');
  const [quickDue, setQuickDue] = useState<string | null>(null);
  const [quickRemind, setQuickRemind] = useState<QuickRemind | null>(null);
  const [quickRepeat, setQuickRepeat] = useState<RecurrenceRule>('none');
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [listMenuOpen, setListMenuOpen] = useState(false);
  const prefs = usePrefs();
  const [mobileAddOpen, setMobileAddOpen] = useState(false);
  const desktopQuickInputRef = useRef<HTMLInputElement | null>(null);
  const mobileQuickInputRef = useRef<HTMLInputElement | null>(null);

  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [shareModalList, setShareModalList] = useState<TodoList | null>(null);
  const [joinOpen, setJoinOpen] = useState(false);
  const [joinCode, setJoinCode] = useState('');
  const [newListOpen, setNewListOpen] = useState(false);
  const [newListName, setNewListName] = useState('');
  const [newListIcon, setNewListIcon] = useState('📋');

  const [editListModal, setEditListModal] = useState<TodoList | null>(null);
  const [editListName, setEditListName] = useState('');
  const [editListIcon, setEditListIcon] = useState('📋');
  const [editListTheme, setEditListTheme] = useState('theme-aurora');

  const [gearOpen, setGearOpen] = useState(false);
  const [appQrOpen, setAppQrOpen] = useState(false);
  const [appQrUrl, setAppQrUrl] = useState('');
  const [pwdOpen, setPwdOpen] = useState(false);
  const [oldPwd, setOldPwd] = useState('');
  const [newPwd, setNewPwd] = useState('');

  const [fontSize, setFontSize] = useState<number>(() => {
    const saved = Number(localStorage.getItem('cloudtodo_font_size'));
    return [15, 17, 19, 21].includes(saved) ? saved : 17;
  });
  const [themeMode, setThemeMode] = useState<'system' | 'light' | 'dark'>(() => {
    const saved = localStorage.getItem('cloudtodo_theme_mode');
    return saved === 'light' || saved === 'dark' || saved === 'system' ? saved : 'system';
  });
  const [toast, setToast] = useState<{ msg: string; onUndo?: () => void } | null>(null);
  const [calendarOriginListId, setCalendarOriginListId] = useState<string | null>(null);
  const [confirmClearCompleted, setConfirmClearCompleted] = useState(false);
  const completedPressTimerRef = useRef<number | null>(null);
  const completedPressStartRef = useRef<{ x: number; y: number } | null>(null);
  const completedLongPressedRef = useRef(false);

  useEffect(() => {
    if (mobileAddOpen) {
      window.setTimeout(() => mobileQuickInputRef.current?.focus(), 30);
    }
  }, [mobileAddOpen]);

  useEffect(() => {
    localStorage.setItem('cloudtodo_theme_mode', themeMode);
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const apply = () => {
      const isDark = themeMode === 'dark' || (themeMode === 'system' && mq.matches);
      document.documentElement.dataset.theme = isDark ? 'dark' : 'light';
    };
    apply();
    mq.addEventListener('change', apply);
    return () => mq.removeEventListener('change', apply);
  }, [themeMode]);

  useEffect(() => {
    if (appQrOpen) {
      const payload = `cloudtodo://connect?server=${encodeURIComponent(window.location.origin)}`;
      QRCode.toDataURL(payload, { width: 220, margin: 2 }).then(setAppQrUrl).catch(() => {});
    }
  }, [appQrOpen]);

  useEffect(() => {
    document.documentElement.style.setProperty('--app-font-size', `${fontSize}px`);
    localStorage.setItem('cloudtodo_font_size', String(fontSize));
  }, [fontSize]);

  const showToast = useCallback((msg: string, onUndo?: () => void) => {
    const item = { msg, onUndo };
    setToast(item);
    window.setTimeout(() => setToast((cur) => (cur === item ? null : cur)), onUndo ? 5500 : 2800);
  }, []);

  const handleBootSyncDone = useCallback(() => {
    setBootLoading(false);
  }, []);

  const store = useLocalStore({
    user,
    onUserUpdated: setUser,
    onBootSyncDone: handleBootSyncDone,
    onToast: showToast,
  });

  // Capture ?join=XXXXXX deep link immediately (even before login)
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const code = params.get('join')?.trim().toUpperCase();
    if (code) {
      sessionStorage.setItem('ctd_pending_join_code', code);
      window.history.replaceState({}, '', window.location.pathname);
      if (!getToken() || guestMode) {
        setShowGuestAuth(true);
        showToast(`请先登录后自动加入共享清单（${code}）`);
      }
    }
  }, [guestMode, showToast]);

  // Auto-join pending shared list once a real logged-in session is ready
  useEffect(() => {
    if (!user || guestMode || !getToken()) return;
    const pendingCode = sessionStorage.getItem('ctd_pending_join_code')?.trim().toUpperCase();
    if (!pendingCode) return;
    if (!navigator.onLine) {
      setJoinCode(pendingCode);
      setJoinOpen(true);
      showToast('当前离线，联网后可加入共享清单');
      return;
    }
    sessionStorage.removeItem('ctd_pending_join_code');
    apiFetch<{ list: TodoList }>('/api/v1/lists/join', {
      method: 'POST',
      body: JSON.stringify({ code: pendingCode }),
    })
      .then(async (res) => {
        await store.syncNow({ force: true });
        setMode({ type: 'list', id: res.list.id });
        showToast(`已自动加入共享清单「${res.list.name}」`);
      })
      .catch((err) => {
        setJoinCode(pendingCode);
        setJoinOpen(true);
        showToast(err instanceof Error ? err.message : '加入共享清单失败');
      });
  }, [user, guestMode, store, showToast]);

  const todayStr = localTodayString();

  // Derive lists (with local pending_count) and smartCounts entirely offline in 0ms
  const lists = useMemo(() => {
    const counts = new Map<string, number>();
    for (const t of store.tasks) {
      if (!t.is_completed) counts.set(t.list_id, (counts.get(t.list_id) ?? 0) + 1);
    }
    return [...store.lists]
      .sort((a, b) => {
        if (Boolean(a.is_default) !== Boolean(b.is_default)) return a.is_default ? -1 : 1;
        return (a.sort_order ?? 0) - (b.sort_order ?? 0);
      })
      .map((l) => ({ ...l, pending_count: counts.get(l.id) ?? 0 }));
  }, [store.lists, store.tasks]);

  const groups = store.groups;

  const smartCounts: SmartCounts = useMemo(() => {
    let myday = 0;
    let important = 0;
    let planned = 0;
    for (const t of store.tasks) {
      if (t.is_completed) continue;
      if (t.my_day_date === todayStr || (prefs.showDueTodayInMyDay && t.due_date === todayStr)) myday++;
      if (t.is_important) important++;
      if (t.due_date || t.recurrence_rule !== 'none') planned++;
    }
    return { myday, important, planned };
  }, [store.tasks, todayStr, prefs.showDueTodayInMyDay]);

  // Visible tasks for the current view or global search (0ms local filtering)
  const tasks = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (q) {
      return store.tasks.filter(
        (t) => t.title.toLowerCase().includes(q) || (t.note && t.note.toLowerCase().includes(q))
      );
    }
    if (mode.type === 'list') {
      return store.tasks.filter((t) => t.list_id === mode.id);
    }
    if (mode.type === 'smart') {
      if (mode.key === 'myday') {
        return store.tasks.filter(
          (t) => t.my_day_date === todayStr || (prefs.showDueTodayInMyDay && t.due_date === todayStr)
        );
      }
      if (mode.key === 'important') {
        return store.tasks.filter((t) => Boolean(t.is_important));
      }
      return store.tasks.filter((t) => Boolean(t.due_date) || t.recurrence_rule !== 'none');
    }
    return store.tasks;
  }, [store.tasks, search, mode, todayStr, prefs.showDueTodayInMyDay]);

  const activeList = useMemo(
    () => (mode.type === 'list' ? lists.find((l) => l.id === mode.id) ?? null : null),
    [mode, lists]
  );

  const selectedTask = useMemo(
    () => store.tasks.find((t) => t.id === selectedTaskId) ?? null,
    [store.tasks, selectedTaskId]
  );

  const sortKeyId = mode.type === 'list' ? mode.id : mode.type === 'smart' ? mode.key : '';
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const sortPref: SortPref | null = useMemo(() => (sortKeyId ? getSort(sortKeyId) : null), [sortKeyId, prefs, listMenuOpen]);
  const pendingTasks = useMemo(() => {
    const arr = tasks.filter((t) => !t.is_completed);
    const created = (t: TaskItem) => t.created_at ?? 0;
    let cmp: (a: TaskItem, b: TaskItem) => number;
    if (sortPref) {
      const dir = sortPref.asc ? 1 : -1;
      const k = sortPref.key;
      cmp = (a, b) => {
        let r = 0;
        if (k === 'importance') r = (a.is_important ? 1 : 0) - (b.is_important ? 1 : 0);
        else if (k === 'due') r = (a.due_date ? `${a.due_date} ${a.due_time ?? ''}` : '\uffff').localeCompare(b.due_date ? `${b.due_date} ${b.due_time ?? ''}` : '\uffff');
        else if (k === 'myday') r = (a.my_day_date || a.effective_my_day_date ? 1 : 0) - (b.my_day_date || b.effective_my_day_date ? 1 : 0);
        else if (k === 'alpha') r = a.title.localeCompare(b.title, 'zh');
        else r = created(a) - created(b);
        return r * dir;
      };
      return [...arr].sort(cmp);
    }
    if (!prefs.addTaskAtTop) arr.sort((a, b) => created(a) - created(b));
    else arr.sort((a, b) => created(b) - created(a));
    if (prefs.moveStarredToTop) arr.sort((a, b) => (b.is_important ? 1 : 0) - (a.is_important ? 1 : 0));
    return arr;
  }, [tasks, sortPref, prefs.addTaskAtTop, prefs.moveStarredToTop]);
  const completedTasks = useMemo(() => tasks.filter((t) => Boolean(t.is_completed)), [tasks]);

  const isGuest = !getToken() && guestMode;

  useEffect(() => {
    if (isGuest) {
      store.ensureGuestDefaultList();
    }
  }, [isGuest, store.ensureGuestDefaultList]);

  // --- Manual Sync & Re-Login ---

  async function handleManualSync() {
    if (isGuest) {
      setShowGuestAuth(true);
      return;
    }
    if (!store.isOnline) {
      showToast('当前处于离线模式，改动已保存在本地');
      return;
    }
    if (store.authExpired) {
      setReLoginError('');
      setReLoginPwd('');
      setReLoginOpen(true);
      return;
    }
    const ok = await store.syncNow({ force: true });
    if (ok) showToast('已同步最新数据');
    else showToast('同步失败，本地改动已保留');
  }

  async function handleReLoginSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!user) return;
    setReLoginError('');
    setReLoginLoading(true);
    try {
      const res = await apiFetch<{ token: string; user: User }>('/api/v1/auth/login', {
        method: 'POST',
        body: JSON.stringify({ username: user.username, password: reLoginPwd, deviceName: 'Web' }),
      });
      setToken(res.token);
      setReLoginOpen(false);
      setReLoginPwd('');
      store.onReauthenticated(res.user);
      showToast('已重新登录，正在同步本地改动');
    } catch (err) {
      setReLoginError(err instanceof Error ? err.message : '登录失败');
    } finally {
      setReLoginLoading(false);
    }
  }

  // --- Local-First 0ms Handlers (Works Offline + 30s Debounced Merged Sync) ---

  function handleAddTask() {
    let title = quickTitle.trim();
    if (!title || !user) return;
    const today = localTodayString();
    let parsedDate: string | null = null;
    let parsedTime: string | null = null;
    if (prefs.detectDateInTitle) {
      const r = parseDateText(title);
      parsedDate = r.date;
      parsedTime = r.time;
      if (prefs.removeDateFromTitle && (r.date || r.time)) title = r.cleanedTitle;
    }
    const defaultList = lists.find((l) => l.is_default) ?? lists[0];
    const targetListId = mode.type === 'list' ? mode.id : defaultList?.id || '';
    if (!targetListId) {
      showToast('请先等待初始清单加载或新建一个清单');
      return;
    }
    const isImportant = mode.type === 'smart' && mode.key === 'important';
    const myDayDate = mode.type === 'smart' && mode.key === 'myday' ? today : null;
    const dueDate = quickRemind?.date ?? quickDue ?? parsedDate ?? (mode.type === 'smart' && mode.key === 'planned' ? today : null);
    const dueTime = quickRemind?.time ?? (quickRemind || quickDue ? null : parsedTime);
    const repeatRule = quickRepeat;

    setQuickTitle('');
    setQuickDue(null);
    setQuickRemind(null);
    setQuickRepeat('none');

    store.createTask({
      list_id: targetListId,
      title,
      is_important: isImportant,
      my_day_date: myDayDate,
      due_date: dueDate,
      due_time: dueTime,
      recurrence_rule: repeatRule,
    });
  }

  function handleToggleComplete(taskId: string) {
    const res = store.toggleComplete(taskId);
    if (res.completed && prefs.playSoundOnComplete) playTaskCompleteSound();
    if (res.spawnedTask) showToast('已完成重复任务，已自动生成下一期');
  }

  function handleUpdateTask(taskId: string, patch: Partial<TaskItem>) {
    store.updateTask(taskId, patch);
  }

  function handleDeleteTask(taskId: string): boolean {
    if (prefs.confirmBeforeDelete && !window.confirm('确定删除此任务？')) return false;
    store.deleteTask(taskId);
    if (selectedTaskId === taskId) setSelectedTaskId(null);
    showToast('已删除任务');
    return true;
  }

  function handleClearAllCompleted() {
    const ids = completedTasks.map((t) => t.id);
    if (ids.length === 0) {
      setConfirmClearCompleted(false);
      return;
    }
    const idSet = new Set(ids);
    setConfirmClearCompleted(false);
    store.deleteTasks(ids);
    if (selectedTaskId && idSet.has(selectedTaskId)) setSelectedTaskId(null);
    showToast(`已清空 ${ids.length} 条已完成任务`);
  }

  function openCalendarFromCurrentView() {
    const originId = mode.type === 'list' ? mode.id : null;
    setCalendarOriginListId(originId);
    setSearch('');
    setMode({ type: 'calendar' });
    setSidebarOpen(false);
  }

  function cancelCompletedLongPress() {
    if (completedPressTimerRef.current !== null) {
      window.clearTimeout(completedPressTimerRef.current);
      completedPressTimerRef.current = null;
    }
    completedPressStartRef.current = null;
  }

  function handleCompletedPointerDown(e: React.PointerEvent<HTMLButtonElement>) {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    completedLongPressedRef.current = false;
    completedPressStartRef.current = { x: e.clientX, y: e.clientY };
    cancelCompletedLongPress();
    completedPressTimerRef.current = window.setTimeout(() => {
      completedLongPressedRef.current = true;
      completedPressTimerRef.current = null;
      navigator.vibrate?.(20);
      setConfirmClearCompleted(true);
    }, 550);
  }

  function handleCompletedPointerMove(e: React.PointerEvent<HTMLButtonElement>) {
    const start = completedPressStartRef.current;
    if (!start) return;
    if (Math.hypot(e.clientX - start.x, e.clientY - start.y) > 10) {
      cancelCompletedLongPress();
    }
  }

  function handleAddStep(taskId: string, title: string) {
    store.addStep(taskId, title);
  }

  function handleToggleStep(stepId: string, completed: boolean) {
    if (completed && prefs.playSoundOnComplete) playTaskCompleteSound();
    store.toggleStep(stepId, completed);
  }

  function handleDeleteStep(stepId: string) {
    store.deleteStep(stepId);
  }

  function handleCreateList(e: React.FormEvent) {
    e.preventDefault();
    const name = newListName.trim();
    if (!name) return;
    const created = store.createList(name, newListIcon, 'theme-aurora');
    setNewListName('');
    setNewListIcon('📋');
    setNewListOpen(false);
    setMode({ type: 'list', id: created.id });
    showToast(`已新建清单「${name}」`);
  }

  function handleSaveEditList(e: React.FormEvent) {
    e.preventDefault();
    if (!editListModal) return;
    const name = editListName.trim();
    if (!name) return;
    store.updateList(editListModal.id, { name, icon: editListIcon, theme_gradient: editListTheme });
    setEditListModal(null);
    showToast('已更新清单');
  }

  function handleDeleteList(list: TodoList) {
    if (!window.confirm(`确定删除清单「${list.name}」及其全部任务？此操作不可撤销。`)) return;
    setEditListModal(null);
    store.deleteList(list.id);
    if (mode.type === 'list' && mode.id === list.id) {
      setMode({ type: 'smart', key: 'myday' });
    }
    showToast(`已删除清单「${list.name}」`);
  }

  // --- List Groups (matching Microsoft To Do folders) ---

  function handleCreateGroup(e: React.FormEvent) {
    e.preventDefault();
    const name = createGroupName.trim();
    if (!name) return;
    const created = store.createGroup(name);
    setCreateGroupName('');
    setCreateGroupOpen(false);
    // Immediately open "将列表添加到组中" matching Microsoft To Do flow
    setManageGroupIsNew(true);
    setManageGroupTarget(created);
  }

  function handleRenameGroup(e: React.FormEvent) {
    e.preventDefault();
    if (!renameGroupTarget) return;
    const name = renameGroupName.trim();
    if (!name) return;
    store.updateGroup(renameGroupTarget.id, { name });
    setRenameGroupTarget(null);
    showToast('已重命名分组');
  }

  function handleToggleGroupCollapse(group: ListGroup) {
    store.updateGroup(group.id, { is_collapsed: group.is_collapsed ? 0 : 1 });
  }

  function handleToggleListInGroup(groupId: string, list: TodoList) {
    const inThisGroup = list.group_id === groupId;
    store.setListGroup(list.id, inThisGroup ? null : groupId);
  }

  function handleUngroupAndDelete(group: ListGroup) {
    if (!window.confirm(`确定取消分组「${group.name}」吗？\n组内的所有清单和任务都会完整保留，仅移除分组。`)) return;
    setGroupMenuOpenId(null);
    store.deleteGroup(group.id);
    showToast(`已取消分组「${group.name}」`);
  }

  async function handleJoinSharedList(e: React.FormEvent) {
    e.preventDefault();
    const cleanCode = joinCode.trim().toUpperCase();
    if (!cleanCode) return;
    if (!user || guestMode || !getToken()) {
      sessionStorage.setItem('ctd_pending_join_code', cleanCode);
      setJoinOpen(false);
      setShowGuestAuth(true);
      showToast(`请先登录后自动加入共享清单（${cleanCode}）`);
      return;
    }
    if (!navigator.onLine) {
      showToast('加入共享清单需要联网');
      return;
    }
    try {
      const res = await apiFetch<{ list: TodoList }>('/api/v1/lists/join', {
        method: 'POST',
        body: JSON.stringify({ code: cleanCode }),
      });
      setJoinOpen(false);
      setJoinCode('');
      await store.syncNow({ force: true });
      setMode({ type: 'list', id: res.list.id });
      showToast(`已加入共享清单「${res.list.name}」`);
    } catch (err) {
      showToast(err instanceof Error ? err.message : '加入失败');
    }
  }

  function handleChangeTheme(themeKey: string) {
    if (!activeList) return;
    store.updateList(activeList.id, { theme_gradient: themeKey });
  }

  async function handleChangePassword(e: React.FormEvent) {
    e.preventDefault();
    if (!navigator.onLine) {
      showToast('修改密码需要联网');
      return;
    }
    try {
      await apiFetch('/api/v1/auth/change-password', {
        method: 'POST',
        body: JSON.stringify({ oldPassword: oldPwd, newPassword: newPwd }),
      });
      setPwdOpen(false);
      setOldPwd('');
      setNewPwd('');
      showToast('密码已更新，其他设备已自动下线');
    } catch (err) {
      showToast(err instanceof Error ? err.message : '修改密码失败');
    }
  }

  async function handleLogout() {
    if (store.pendingCount > 0) {
      if (store.isOnline && !store.authExpired) {
        await store.syncNow({ force: true });
      }
      if (store.pendingCount > 0) {
        const proceed = window.confirm(
          `当前仍有 ${store.pendingCount} 条本地修改未同步到云端，退出登录将清空这些本地记录，确定继续吗？`
        );
        if (!proceed) return;
      }
    }
    await apiFetch('/api/v1/auth/logout', { method: 'POST' }).catch(() => {});
    store.clearStoreForLogout();
    setToken(null);
    setCachedUser(null);
    setUser(null);
  }

  if (bootLoading) {
    return <div className="min-h-screen flex items-center justify-center text-sm text-slate-500">正在连接 CloudToDo...</div>;
  }

  function handleEnterGuestMode() {
    localStorage.setItem(GUEST_MODE_KEY, '1');
    setGuestMode(true);
    setShowGuestAuth(false);
    setUser(GUEST_USER);
    store.ensureGuestDefaultList();
  }

  if (!user || showGuestAuth) {
    return (
      <AuthView
        onAuthed={(u) => {
          localStorage.removeItem(GUEST_MODE_KEY);
          setGuestMode(false);
          setShowGuestAuth(false);
          store.onReauthenticated(u);
          showToast('登录成功，正在同步本地数据');
        }}
        onUseOffline={!showGuestAuth ? handleEnterGuestMode : undefined}
        onCancel={showGuestAuth ? () => setShowGuestAuth(false) : undefined}
      />
    );
  }

  const syncTimeText = store.lastSyncAt
    ? new Date(store.lastSyncAt).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false })
    : '';
  const syncLabel = isGuest
    ? '本地模式 · 点击登录同步'
    : store.authExpired
      ? '登录已过期'
      : !store.isOnline
        ? store.pendingCount > 0
          ? `离线 · 待同步 ${store.pendingCount}`
          : '离线模式'
        : store.syncStatus === 'syncing'
          ? '正在同步...'
          : store.pendingCount > 0
            ? `待同步 ${store.pendingCount} 项`
            : store.syncStatus === 'error'
              ? '同步待重试'
              : syncTimeText
                ? `已同步 ${syncTimeText}`
                : '本地优先模式';
  const syncTextCls = isGuest
    ? 'text-indigo-600'
    : store.authExpired
      ? 'text-amber-600'
      : !store.isOnline
        ? 'text-slate-500'
        : store.syncStatus === 'error'
          ? 'text-rose-500'
          : store.pendingCount > 0
            ? 'text-amber-600'
            : 'text-emerald-600';

  const isSearching = Boolean(search.trim());
  const headerTitle = isSearching
    ? `搜索：${search.trim()}`
    : mode.type === 'smart'
      ? SMART_META[mode.key].name
      : activeList
        ? activeList.name
        : '';
  const headerIcon = isSearching ? '🔍' : mode.type === 'smart' ? SMART_META[mode.key].icon : activeList?.icon || '';
  const canvasTheme = isSearching
    ? 'theme-graphite'
    : mode.type === 'smart'
      ? SMART_META[mode.key].theme
      : activeList?.theme_gradient || 'theme-aurora';

  return (
    <div className="h-[100dvh] w-full max-w-full overflow-hidden flex bg-white text-slate-800">
      {/* Mobile Sidebar Backdrop */}
      {sidebarOpen && (
        <div onClick={() => setSidebarOpen(false)} className="fixed inset-0 bg-black/40 z-30 lg:hidden" />
      )}

      {/* Left Sidebar */}
      <aside
        className={`fixed lg:static inset-y-0 left-0 z-40 w-[264px] bg-slate-50 border-r border-slate-200 flex flex-col justify-between p-3 transition-transform duration-200 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full lg:translate-x-0'
        }`}
      >
        <div className="space-y-3 overflow-y-auto">
          <div className="flex items-center justify-between px-1.5 pt-1">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="w-8 h-8 rounded-full bg-indigo-600 text-white font-bold text-xs flex items-center justify-center uppercase shrink-0">
                {user.username.slice(0, 1)}
              </div>
              <div className="min-w-0">
                <div className="text-xs font-bold truncate">{user.username}</div>
                <div className={`text-[11px] flex items-center gap-1 truncate ${syncTextCls}`}>
                  {!store.isOnline && <CloudOff className="w-3 h-3 shrink-0" />}
                  <span className="truncate">{syncLabel}</span>
                </div>
              </div>
            </div>

            <div className="flex items-center gap-0.5 shrink-0">
              <button
                type="button"
                onClick={handleManualSync}
                title="立即同步"
                className="p-2 rounded-xl text-slate-500 hover:bg-slate-200 hover:text-indigo-600 transition relative"
              >
                <RefreshCw className={`w-4 h-4 ${store.syncStatus === 'syncing' ? 'animate-spin text-indigo-600' : ''}`} />
                {store.pendingCount > 0 && store.syncStatus !== 'syncing' && (
                  <span className="absolute top-1.5 right-1.5 w-1.5 h-1.5 rounded-full bg-amber-500" />
                )}
              </button>
              <div className="relative">
                <button
                  type="button"
                  onClick={() => setGearOpen((v) => !v)}
                  title="设置与管理"
                  className={`p-2 rounded-xl transition ${
                    gearOpen ? 'bg-indigo-100 text-indigo-700' : 'text-slate-500 hover:bg-slate-200 hover:text-slate-800'
                  }`}
                >
                  <Settings className="w-4 h-4" />
                </button>

              {gearOpen && (
                <>
                  <div onClick={() => setGearOpen(false)} className="fixed inset-0 z-40" />
                  <div className="fixed left-3 top-16 w-[min(260px,calc(100vw-24px))] max-h-[calc(100vh-80px)] overflow-y-auto rounded-2xl bg-white border border-slate-200 shadow-2xl p-2.5 z-50 space-y-1.5">
                    <button
                      type="button"
                      onClick={() => { setGearOpen(false); setSettingsOpen(true); }}
                      className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-semibold text-indigo-700 hover:bg-indigo-50 transition"
                    >
                      <Settings className="w-4 h-4" />
                      <span>设置（常规 / 外观）</span>
                    </button>
                    <div className="px-2 py-1.5 rounded-xl bg-slate-50 space-y-1.5">
                      <div className="text-xs font-semibold text-slate-500">外观主题</div>
                      <div className="grid grid-cols-3 gap-1">
                        {(
                          [
                            ['system', '跟随系统'],
                            ['light', '浅色'],
                            ['dark', '深色'],
                          ] as const
                        ).map(([modeKey, label]) => (
                          <button
                            key={modeKey}
                            type="button"
                            onClick={() => setThemeMode(modeKey)}
                            className={`py-1 rounded-lg text-xs font-semibold transition ${
                              themeMode === modeKey ? 'bg-indigo-600 text-white' : 'bg-white border border-slate-200 text-slate-600'
                            }`}
                          >
                            {label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="px-2 py-1.5 rounded-xl bg-slate-50 space-y-1.5">
                      <div className="text-xs font-semibold text-slate-500">字体大小</div>
                      <div className="grid grid-cols-4 gap-1">
                        {([15, 17, 19, 21] as const).map((sz) => (
                          <button
                            key={sz}
                            type="button"
                            onClick={() => setFontSize(sz)}
                            className={`py-1 rounded-lg text-xs font-semibold transition ${
                              fontSize === sz ? 'bg-indigo-600 text-white' : 'bg-white border border-slate-200 text-slate-600'
                            }`}
                          >
                            {sz === 15 ? '小' : sz === 17 ? '中' : sz === 19 ? '大' : '特'}
                          </button>
                        ))}
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() => { setGearOpen(false); setAppQrOpen(true); }}
                      className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-medium text-slate-700 hover:bg-slate-100 transition"
                    >
                      <QrCode className="w-4 h-4 text-indigo-600" />
                      <span>手机 App 扫码连接</span>
                    </button>

                    {!isGuest && (
                      <>
                        <button
                          type="button"
                          onClick={() => { setGearOpen(false); setPwdOpen(true); }}
                          className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-medium text-slate-700 hover:bg-slate-100 transition"
                        >
                          <KeyRound className="w-4 h-4 text-slate-500" />
                          <span>修改登录密码</span>
                        </button>

                        <button
                          type="button"
                          onClick={() => {
                            setGearOpen(false);
                            downloadBackupJson('user').then(() => showToast('已导出个人备份 JSON')).catch(() => showToast('导出失败'));
                          }}
                          className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-medium text-slate-700 hover:bg-slate-100 transition"
                        >
                          <Download className="w-4 h-4 text-slate-500" />
                          <span>导出 JSON 备份</span>
                        </button>
                      </>
                    )}

                    {!isGuest && user.role === 'admin' && (
                      <button
                        type="button"
                        onClick={() => { setGearOpen(false); setMode({ type: 'admin' }); setSidebarOpen(false); }}
                        className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-semibold text-indigo-700 hover:bg-indigo-50 transition"
                      >
                        <Shield className="w-4 h-4" />
                        <span>管理员后台</span>
                      </button>
                    )}

                    <div className="border-t border-slate-100 my-1" />

                    {isGuest ? (
                      <button
                        type="button"
                        onClick={() => { setGearOpen(false); setShowGuestAuth(true); }}
                        className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-semibold text-indigo-600 hover:bg-indigo-50 transition"
                      >
                        <RefreshCw className="w-4 h-4" />
                        <span>登录云端账号并同步</span>
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => { setGearOpen(false); handleLogout(); }}
                        className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-xs font-medium text-rose-600 hover:bg-rose-50 transition"
                      >
                        <LogOut className="w-4 h-4" />
                        <span>退出登录</span>
                      </button>
                    )}
                  </div>
                </>
              )}
              </div>
            </div>
          </div>

          <div className="relative">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
            <input
              type="text"
              placeholder="全局搜索任务、备注..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className="w-full pl-9 pr-8 py-2 rounded-xl bg-white border border-slate-200 text-xs focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
            />
            {search && (
              <button
                type="button"
                onClick={() => setSearch('')}
                className="absolute right-2.5 top-2 text-slate-400 hover:text-slate-700"
              >
                <X className="w-4 h-4" />
              </button>
            )}
          </div>

          <div className="space-y-1">
            {(
              [
                { key: 'myday', label: '我的一天', icon: <Sun className="w-4 h-4 text-blue-500" />, count: smartCounts.myday },
                { key: 'important', label: '重要', icon: <Star className="w-4 h-4 text-rose-500" />, count: smartCounts.important },
                { key: 'planned', label: '计划内', icon: <Calendar className="w-4 h-4 text-emerald-600" />, count: smartCounts.planned },
              ] as const
            ).map((item) => {
              const active = !isSearching && mode.type === 'smart' && mode.key === item.key;
              return (
                <button
                  key={item.key}
                  onClick={() => { setSearch(''); setMode({ type: 'smart', key: item.key }); setSidebarOpen(false); }}
                  className={`w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs transition ${
                    active ? 'bg-indigo-50 text-indigo-700 font-semibold' : 'text-slate-700 hover:bg-slate-200/60 font-medium'
                  }`}
                >
                  <span className="flex items-center gap-2.5">
                    {item.icon}
                    <span>{item.label}</span>
                  </span>
                  <span className={`text-xs ${active ? 'text-indigo-600 font-bold' : 'text-slate-400'}`}>
                    {item.count || ''}
                  </span>
                </button>
              );
            })}
            <button
              onClick={openCalendarFromCurrentView}
              className={`w-full flex items-center gap-2.5 px-3 py-2 rounded-xl text-xs transition ${
                mode.type === 'calendar' ? 'bg-indigo-50 text-indigo-700 font-semibold' : 'text-slate-700 hover:bg-slate-200/60 font-medium'
              }`}
            >
              <Calendar className="w-4 h-4 text-indigo-600" />
              <span>日历与时间轴</span>
            </button>
          </div>

          <div className="border-t border-slate-200" />

          <div className="flex items-center justify-between px-2">
            <span className="text-xs font-semibold text-slate-400">我的清单</span>
            <button onClick={() => setJoinOpen(true)} className="text-xs font-semibold text-indigo-600 hover:underline">
              输入共享码
            </button>
          </div>

          <div className="space-y-1">
            {(() => {
              const defaultLists = lists.filter((l) => Boolean(l.is_default));
              const customLists = lists.filter((l) => !l.is_default);
              const groupIds = new Set(groups.map((g) => g.id));
              const ungrouped = customLists.filter((l) => !l.group_id || !groupIds.has(l.group_id));

              const renderListBtn = (l: TodoList) => {
                const active = !isSearching && mode.type === 'list' && mode.id === l.id;
                return (
                  <button
                    key={l.id}
                    onClick={() => { setSearch(''); setMode({ type: 'list', id: l.id }); setSidebarOpen(false); }}
                    className={`w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs transition ${
                      active ? 'bg-indigo-50 text-indigo-700 font-semibold' : 'text-slate-700 hover:bg-slate-200/60 font-medium'
                    }`}
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span>{l.icon}</span>
                      <span className="truncate">{l.name}</span>
                      {Boolean(l.share_enabled) && <span className="text-[11px] px-1 rounded bg-purple-100 text-purple-700">共享</span>}
                    </span>
                    <span className="text-xs text-slate-400">{l.pending_count || ''}</span>
                  </button>
                );
              };

              return (
                <>
                  {defaultLists.map(renderListBtn)}
                  {ungrouped.map(renderListBtn)}
                  {groups.map((g) => {
                    const memberLists = customLists.filter((l) => l.group_id === g.id);
                    const collapsed = Boolean(g.is_collapsed);
                    const menuOpen = groupMenuOpenId === g.id;
                    return (
                      <div key={g.id} className="pt-1">
                        <div className="relative flex items-center justify-between px-2 py-1.5 rounded-xl hover:bg-slate-200/60 transition">
                          <button
                            type="button"
                            onClick={() => handleToggleGroupCollapse(g)}
                            className="flex-1 min-w-0 flex items-center gap-1.5 text-left text-xs font-semibold text-slate-600"
                          >
                            <span className="truncate">{g.name}</span>
                          </button>
                          <div className="flex items-center gap-0.5 shrink-0">
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                const r = e.currentTarget.getBoundingClientRect();
                                setGroupMenuPos({ top: r.bottom + 4, left: Math.max(8, r.right - 160) });
                                setGroupMenuOpenId(menuOpen ? null : g.id);
                              }}
                              title="分组操作"
                              className="p-1 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-200/70"
                            >
                              <MoreVertical className="w-3.5 h-3.5" />
                            </button>
                            <button
                              type="button"
                              onClick={() => handleToggleGroupCollapse(g)}
                              title={collapsed ? '展开分组' : '折叠分组'}
                              className="p-1 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-200/70"
                            >
                              {collapsed ? <ChevronRight className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
                            </button>
                          </div>

                          {menuOpen && (
                            <>
                              <div onClick={() => setGroupMenuOpenId(null)} className="fixed inset-0 z-40" />
                              <div style={{ top: groupMenuPos.top, left: groupMenuPos.left }} className="fixed w-40 rounded-xl bg-white border border-slate-200 shadow-xl py-1 z-50 text-xs">
                                <button
                                  type="button"
                                  onClick={() => {
                                    setGroupMenuOpenId(null);
                                    setManageGroupIsNew(false);
                                    setManageGroupTarget(g);
                                  }}
                                  className="w-full text-left px-3 py-2 hover:bg-slate-100 text-slate-700 font-medium"
                                >
                                  添加/删除列表
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setGroupMenuOpenId(null);
                                    setRenameGroupName(g.name);
                                    setRenameGroupTarget(g);
                                  }}
                                  className="w-full text-left px-3 py-2 hover:bg-slate-100 text-slate-700 font-medium"
                                >
                                  重命名组
                                </button>
                                <button
                                  type="button"
                                  onClick={() => handleUngroupAndDelete(g)}
                                  className="w-full text-left px-3 py-2 hover:bg-rose-50 text-rose-600 font-medium"
                                >
                                  取消分组列表
                                </button>
                              </div>
                            </>
                          )}
                        </div>

                        {!collapsed && (
                          <div className="ml-3 pl-2 border-l border-slate-300/70 space-y-0.5 mt-0.5">
                            {memberLists.length === 0 ? (
                              <button
                                type="button"
                                onClick={() => {
                                  setManageGroupIsNew(false);
                                  setManageGroupTarget(g);
                                }}
                                className="w-full text-left px-3 py-2 rounded-xl text-[11px] text-slate-400 hover:bg-slate-200/40"
                              >
                                点击此处以添加列表
                              </button>
                            ) : (
                              memberLists.map(renderListBtn)
                            )}
                          </div>
                        )}
                      </div>
                    );
                  })}
                </>
              );
            })()}
          </div>
        </div>

        <div className="pt-3 border-t border-slate-200 flex items-center gap-1">
          <button
            onClick={() => setNewListOpen(true)}
            className="flex-1 flex items-center gap-2 px-3 py-2 rounded-xl text-xs font-semibold text-indigo-600 hover:bg-indigo-50 transition"
          >
            <Plus className="w-4 h-4" /> 新建列表
          </button>
          <button
            type="button"
            onClick={() => {
              setCreateGroupName('');
              setCreateGroupOpen(true);
            }}
            title="创建新组"
            className="p-2 rounded-xl text-slate-500 hover:text-indigo-600 hover:bg-indigo-50 transition shrink-0"
          >
            <FolderPlus className="w-4 h-4" />
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 min-w-0 flex flex-col h-full overflow-hidden">
        {/* Mobile Header */}
        <div className="lg:hidden px-3 py-2.5 border-b border-slate-200 bg-white flex items-center justify-between shrink-0">
          <button onClick={() => setSidebarOpen(true)} className="p-1.5 rounded-lg hover:bg-slate-100">
            <Menu className="w-5 h-5" />
          </button>
          <span className="text-sm font-bold text-slate-800 truncate px-2">
            {!isSearching && activeList ? `${activeList.icon} ${activeList.name}` : 'CloudToDo'}
          </span>
          <div className="flex items-center gap-1 shrink-0">
            <button
              type="button"
              onClick={handleManualSync}
              title={syncLabel}
              className={`relative p-1.5 rounded-lg hover:bg-indigo-50 ${
                store.authExpired ? 'text-amber-600' : !store.isOnline ? 'text-slate-400' : 'text-indigo-600'
              }`}
            >
              {!store.isOnline ? (
                <CloudOff className="w-5 h-5" />
              ) : (
                <RefreshCw className={`w-5 h-5 ${store.syncStatus === 'syncing' ? 'animate-spin' : ''}`} />
              )}
              {store.pendingCount > 0 && store.syncStatus !== 'syncing' && (
                <span className="absolute top-1 right-1 w-2 h-2 rounded-full bg-amber-500 ring-1 ring-white" />
              )}
            </button>
            {!isSearching && activeList && !activeList.is_default && (
              <button
                type="button"
                onClick={() => setShareModalList(activeList)}
                title="分享清单"
                className="p-1.5 rounded-lg text-indigo-600 hover:bg-indigo-50"
              >
                <Share2 className="w-5 h-5" />
              </button>
            )}
            <button
              type="button"
              onClick={openCalendarFromCurrentView}
              title={activeList ? `打开日历（新建任务默认归属「${activeList.name}」）` : '打开日历时间轴'}
              className="p-1.5 rounded-lg text-indigo-600 hover:bg-indigo-50"
            >
              <Calendar className="w-5 h-5" />
            </button>
          </div>
        </div>

        {store.authExpired && (
          <div className="shrink-0 px-3 sm:px-6 py-2 bg-amber-50 border-b border-amber-200 flex items-center justify-between gap-2 text-xs text-amber-800">
            <span className="flex items-center gap-1.5 min-w-0">
              <AlertTriangle className="w-4 h-4 shrink-0 text-amber-600" />
              <span className="truncate">登录状态已过期，本地修改已安全保留，重新登录后自动同步</span>
            </span>
            <button
              type="button"
              onClick={() => {
                setReLoginError('');
                setReLoginPwd('');
                setReLoginOpen(true);
              }}
              className="px-2.5 py-1 rounded-lg bg-amber-600 hover:bg-amber-700 text-white font-semibold shrink-0"
            >
              重新登录
            </button>
          </div>
        )}

        {!isSearching && mode.type === 'calendar' ? (
          <CalendarTimelineView
            tasks={store.tasks}
            lists={lists}
            defaultListId={calendarOriginListId}
            onCreateTask={(input) => store.createTask(input)}
            onUpdateTask={handleUpdateTask}
            onToggleComplete={handleToggleComplete}
            onDeleteTask={handleDeleteTask}
            onAddStep={handleAddStep}
            onToggleStep={handleToggleStep}
            onDeleteStep={handleDeleteStep}
            onToast={showToast}
          />
        ) : !isSearching && mode.type === 'admin' ? (
          <AdminView onToast={showToast} />
        ) : (
          <div className="flex-1 min-h-0 min-w-0 flex overflow-hidden relative">
            <main className={`flex-1 min-w-0 ${canvasTheme} flex flex-col overflow-hidden`}>
              {/* Fixed List Header */}
              <div className="shrink-0 px-3 sm:px-6 pt-3 sm:pt-5 pb-2.5 flex items-start justify-between gap-2.5 text-white">
                <div className="min-w-0">
                  <h2 className="text-xl sm:text-2xl font-bold flex items-center gap-2 drop-shadow-sm min-w-0">
                    <span className="shrink-0">{headerIcon}</span>
                    <span className="truncate">{headerTitle}</span>
                    {!isSearching && activeList && (
                      <button
                        onClick={() => setListMenuOpen(true)}
                        title="清单选项"
                        className="p-1.5 rounded-full bg-white/15 hover:bg-white/25 transition shrink-0"
                      >
                        <MoreVertical className="w-4 h-4" />
                      </button>
                    )}
                  </h2>
                  <p className="text-xs text-white/85 mt-0.5">{isSearching ? `共找到 ${tasks.length} 条匹配任务` : localTodayString()}</p>
                  {sortPref && !isSearching && (
                    <button
                      type="button"
                      onClick={() => activeList && setListMenuOpen(true)}
                      className="mt-1.5 inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-white/20 text-[11px] font-semibold"
                    >
                      <ArrowUpDown className="w-3 h-3" />
                      {SORT_LABELS[sortPref.key]} {sortPref.asc ? '↑' : '↓'}
                    </button>
                  )}
                </div>

                {!isSearching && (
                  <div className="flex items-center gap-1.5 sm:gap-2 flex-wrap justify-end shrink-0">
                    {activeList && (
                      <div className="hidden sm:flex items-center gap-1.5 bg-black/20 backdrop-blur-md px-2.5 py-1.5 rounded-full">
                        {THEME_OPTIONS.map((opt) => (
                          <button
                            key={opt.key}
                            onClick={() => handleChangeTheme(opt.key)}
                            title={opt.label}
                            className={`w-4 h-4 rounded-full ${opt.key} ring-1 ring-white/80 hover:scale-110 transition`}
                          />
                        ))}
                      </div>
                    )}
                    {activeList && !activeList.is_default && (
                      <button
                        type="button"
                        onClick={() => setShareModalList(activeList)}
                        title="分享清单"
                        className="hidden lg:inline-flex px-3 py-1.5 rounded-full bg-white/20 hover:bg-white/30 backdrop-blur-md text-xs font-semibold items-center gap-1.5"
                      >
                        {activeList.share_enabled ? <Users className="w-3.5 h-3.5" /> : <Share2 className="w-3.5 h-3.5" />}
                        <span>{activeList.share_enabled ? '已共享' : '分享'}</span>
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={openCalendarFromCurrentView}
                      title={activeList ? `打开日历（新建任务默认归属「${activeList.name}」）` : '打开日历时间轴'}
                      className="hidden lg:inline-flex px-3 py-1.5 rounded-full bg-white/20 hover:bg-white/30 backdrop-blur-md text-xs font-semibold items-center gap-1.5"
                    >
                      <Calendar className="w-3.5 h-3.5" />
                      <span>日历</span>
                    </button>
                  </div>
                )}
              </div>

              {/* Dedicated Scrollable Task Area with visible scrollbar */}
              <div className="flex-1 min-h-0 overflow-y-auto [overflow-anchor:none] task-scroll px-3 sm:px-6 pb-24 lg:pb-3 space-y-3">
                {/* Pending Tasks */}
                <div className="space-y-2">
                  {pendingTasks.length === 0 && (
                    <div className="rounded-2xl bg-white/15 backdrop-blur-md p-6 text-center text-white text-xs">
                      {isSearching ? '没有找到匹配的任务' : '暂无待办任务，点右下角 + 或下方输入框快速添加一条吧'}
                    </div>
                  )}
                  {pendingTasks.map((t) => {
                    const doneSteps = t.steps.filter((s) => s.is_completed).length;
                    return (
                      <div
                        key={t.id}
                        onClick={() => setSelectedTaskId(t.id)}
                        className={`todo-card cursor-pointer rounded-2xl px-3.5 sm:px-4 py-3 bg-white/95 backdrop-blur-md flex items-start gap-3 shadow-sm ${
                          selectedTaskId === t.id ? 'ring-2 ring-white bg-white shadow-lg' : ''
                        }`}
                      >
                        <button
                          onClick={(e) => { e.stopPropagation(); handleToggleComplete(t.id); }}
                          className="mt-0.5 w-5 h-5 rounded-full border-2 border-slate-300 hover:border-indigo-500 shrink-0"
                        />
                        <div className="flex-1 min-w-0">
                          <div className="text-sm font-semibold text-slate-800 break-words">{t.title}</div>
                          <div className="flex items-center flex-wrap gap-x-2.5 gap-y-1 mt-1 text-xs text-slate-500">
                            {(isSearching || mode.type === 'smart') && t.list_name && <span>{t.list_name}</span>}
                            {t.due_date && (
                              <span className="text-indigo-600 font-medium">
                                ⏰ {t.due_date.slice(5)} {t.due_time || '全天'}
                              </span>
                            )}
                            {t.recurrence_rule !== 'none' && (
                              <span className="text-emerald-600 font-medium">🔁 {formatRecurrenceCompact(t.recurrence_rule, prefs.startOfWeek)}</span>
                            )}
                            {t.steps.length > 0 && <span>☑️ {doneSteps}/{t.steps.length}</span>}
                            {t.note && <span>📝 备注</span>}
                          </div>
                        </div>
                        <button
                          onClick={(e) => { e.stopPropagation(); handleUpdateTask(t.id, { is_important: t.is_important ? 0 : 1 }); }}
                          className="shrink-0"
                        >
                          <Star className={`w-5 h-5 ${t.is_important ? 'fill-amber-400 text-amber-400' : 'text-slate-300'}`} />
                        </button>
                      </div>
                    );
                  })}
                </div>

                {/* Completed Accordion (Long-press header to clear all completed tasks) */}
                {completedTasks.length > 0 && (
                  <div className="space-y-2 pt-1">
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onPointerDown={handleCompletedPointerDown}
                        onPointerMove={handleCompletedPointerMove}
                        onPointerUp={cancelCompletedLongPress}
                        onPointerLeave={cancelCompletedLongPress}
                        onPointerCancel={cancelCompletedLongPress}
                        onContextMenu={(e) => e.preventDefault()}
                        onClick={() => {
                          if (completedLongPressedRef.current) {
                            completedLongPressedRef.current = false;
                            return;
                          }
                          setCompletedOpen((v) => !v);
                        }}
                        title="单击折叠/展开，长按清空所有已完成任务"
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-black/25 hover:bg-black/35 active:scale-95 text-white text-xs font-semibold select-none timeline-touch-surface transition"
                      >
                        <span>{completedOpen ? '▾' : '▸'}</span>
                        <span>已完成</span>
                        <span className="px-1.5 py-0.5 rounded bg-white/20">{completedTasks.length}</span>
                      </button>
                      <span className="text-[11px] text-white/75 select-none">长按清空</span>
                    </div>
                    {completedOpen &&
                      completedTasks.map((t) => (
                        <div
                          key={t.id}
                          onClick={() => setSelectedTaskId(t.id)}
                          className="cursor-pointer rounded-2xl px-3.5 sm:px-4 py-2.5 bg-white/80 flex items-center gap-3"
                        >
                          <button
                            onClick={(e) => { e.stopPropagation(); handleToggleComplete(t.id); }}
                            className="w-5 h-5 rounded-full bg-indigo-600 text-white text-xs flex items-center justify-center shrink-0"
                          >
                            ✓
                          </button>
                          <span className="text-sm line-through text-slate-400 flex-1 min-w-0 truncate">{t.title}</span>
                        </div>
                      ))}
                  </div>
                )}
              </div>

              {/* Desktop: Persistent Bottom Quick Add Bar */}
              {!isSearching && (
                <div className="hidden lg:block shrink-0 px-6 pt-2 pb-4">
                  <div className="w-full max-w-full bg-white/95 backdrop-blur-md rounded-2xl p-3.5 shadow-xl">
                    <QuickAddBar
                      variant="desktop"
                      value={quickTitle}
                      onChange={setQuickTitle}
                      onSubmit={handleAddTask}
                      inputRef={desktopQuickInputRef}
                      due={quickDue}
                      setDue={setQuickDue}
                      remind={quickRemind}
                      setRemind={setQuickRemind}
                      repeat={quickRepeat}
                      setRepeat={setQuickRepeat}
                    />
                  </div>
                </div>
              )}

              {/* Mobile: FAB + keyboard-hugging inline quick add (Android style) */}
              {!isSearching && !mobileAddOpen && (
                <button
                  type="button"
                  onClick={() => setMobileAddOpen(true)}
                  title="添加任务"
                  className="lg:hidden fixed right-5 bottom-[max(1.25rem,env(safe-area-inset-bottom))] z-30 w-14 h-14 rounded-full bg-indigo-600 hover:bg-indigo-700 active:scale-95 text-white shadow-2xl flex items-center justify-center transition"
                >
                  <Plus className="w-7 h-7" />
                </button>
              )}

              {!isSearching && mobileAddOpen && (
                <div
                  style={{ top: 'var(--vvt, 0px)', height: 'var(--vvh, 100dvh)' }}
                  className="lg:hidden fixed left-0 right-0 z-40 flex flex-col justify-end"
                >
                  <div onClick={() => setMobileAddOpen(false)} className="absolute inset-0 bg-black/35" />
                  <div className="relative z-10 w-full bg-white rounded-t-2xl border-t border-slate-200/80 shadow-2xl px-4 pt-3.5 pb-3">
                    <QuickAddBar
                      variant="mobile"
                      value={quickTitle}
                      onChange={setQuickTitle}
                      onSubmit={handleAddTask}
                      onEscape={() => setMobileAddOpen(false)}
                      inputRef={mobileQuickInputRef}
                      due={quickDue}
                      setDue={setQuickDue}
                      remind={quickRemind}
                      setRemind={setQuickRemind}
                      repeat={quickRepeat}
                      setRepeat={setQuickRepeat}
                    />
                  </div>
                </div>
              )}
            </main>

            {/* Desktop Task Drawer */}
            {selectedTask && (
              <div className="hidden md:block w-[330px] shrink-0 h-full">
                <TaskDrawer
                  task={selectedTask}
                  lists={lists}
                  onClose={() => setSelectedTaskId(null)}
                  onUpdate={handleUpdateTask}
                  onToggleComplete={handleToggleComplete}
                  onDelete={handleDeleteTask}
                  onAddStep={handleAddStep}
                  onToggleStep={handleToggleStep}
                  onDeleteStep={handleDeleteStep}
                />
              </div>
            )}

            {/* Mobile Task Drawer Overlay */}
            {selectedTask && (
              <div className="md:hidden fixed inset-0 z-50 bg-black/45 flex items-end">
                <div className="w-full h-[88vh] rounded-t-3xl overflow-hidden bg-slate-50 shadow-2xl">
                  <TaskDrawer
                    task={selectedTask}
                    lists={lists}
                    onClose={() => setSelectedTaskId(null)}
                    onUpdate={handleUpdateTask}
                    onToggleComplete={handleToggleComplete}
                    onDelete={handleDeleteTask}
                    onAddStep={handleAddStep}
                    onToggleStep={handleToggleStep}
                    onDeleteStep={handleDeleteStep}
                  />
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Modals */}
      {shareModalList && (
        <ShareModal
          list={shareModalList}
          currentUserId={user.id}
          onClose={() => setShareModalList(null)}
          onUpdated={() => {
            void store.syncNow({ force: true });
          }}
          onLeft={() => setMode({ type: 'smart', key: 'myday' })}
          onToast={showToast}
        />
      )}

      {newListOpen && (
        <div className="fixed inset-0 z-50 bg-black/45 flex items-center justify-center p-4">
          <form onSubmit={handleCreateList} className="w-full max-w-[380px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">新建自定义清单</h3>
              <button type="button" onClick={() => setNewListOpen(false)} className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {LIST_ICON_CHOICES.map((ic) => (
                <button
                  key={ic}
                  type="button"
                  onClick={() => setNewListIcon(ic)}
                  className={`w-9 h-9 rounded-xl text-base flex items-center justify-center transition ${
                    newListIcon === ic ? 'bg-indigo-100 ring-2 ring-indigo-500' : 'bg-slate-100 hover:bg-slate-200'
                  }`}
                >
                  {ic}
                </button>
              ))}
            </div>
            <input
              type="text"
              required
              autoFocus
              placeholder="例如：家庭采购、工作计划"
              value={newListName}
              onChange={(e) => setNewListName(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
            <button type="submit" className="w-full py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold">
              创建清单
            </button>
          </form>
        </div>
      )}

      {editListModal && (
        <div className="fixed inset-0 z-50 bg-black/45 flex items-center justify-center p-4">
          <form onSubmit={handleSaveEditList} className="w-full max-w-[380px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">编辑清单</h3>
              <button type="button" onClick={() => setEditListModal(null)} className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {LIST_ICON_CHOICES.map((ic) => (
                <button
                  key={ic}
                  type="button"
                  onClick={() => setEditListIcon(ic)}
                  className={`w-9 h-9 rounded-xl text-base flex items-center justify-center transition ${
                    editListIcon === ic ? 'bg-indigo-100 ring-2 ring-indigo-500' : 'bg-slate-100 hover:bg-slate-200'
                  }`}
                >
                  {ic}
                </button>
              ))}
            </div>
            <input
              type="text"
              required
              autoFocus
              value={editListName}
              onChange={(e) => setEditListName(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
            <div className="space-y-1.5">
              <div className="text-xs font-semibold text-slate-500">主题配色</div>
              <div className="flex items-center gap-2.5 flex-wrap">
                {THEME_OPTIONS.map((opt) => {
                  const selected = editListTheme === opt.key;
                  return (
                    <button
                      key={opt.key}
                      type="button"
                      onClick={() => setEditListTheme(opt.key)}
                      title={opt.label}
                      className={`w-7 h-7 rounded-full ${opt.key} flex items-center justify-center transition ${
                        selected ? 'ring-2 ring-offset-2 ring-indigo-500 scale-110' : 'opacity-85 hover:opacity-100'
                      }`}
                    >
                      {selected && <span className="w-2.5 h-2.5 rounded-full bg-white shadow" />}
                    </button>
                  );
                })}
              </div>
            </div>
            <div className="flex items-center justify-between gap-2 pt-1">
              {editListModal.my_role === 'owner' ? (
                <button
                  type="button"
                  onClick={() => handleDeleteList(editListModal)}
                  className="px-3 py-2 rounded-xl text-rose-500 hover:bg-rose-50 text-xs font-semibold flex items-center gap-1"
                >
                  <Trash2 className="w-3.5 h-3.5" /> 删除清单
                </button>
              ) : (
                <span />
              )}
              <button type="submit" className="px-5 py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold">
                保存
              </button>
            </div>
          </form>
        </div>
      )}

      {joinOpen && (
        <div className="fixed inset-0 z-50 bg-black/45 flex items-center justify-center p-4">
          <form onSubmit={handleJoinSharedList} className="w-full max-w-[360px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">输入 6 位共享邀请码</h3>
              <button type="button" onClick={() => setJoinOpen(false)} className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center">
                <X className="w-4 h-4" />
              </button>
            </div>
            <input
              type="text"
              required
              maxLength={6}
              autoFocus
              placeholder="例如 K7M9P2"
              value={joinCode}
              onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
              className="w-full text-center font-mono text-xl font-bold tracking-[0.28em] uppercase py-3 rounded-2xl bg-slate-100 border border-slate-200 focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
            <button type="submit" className="w-full py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold">
              加入共享清单
            </button>
          </form>
        </div>
      )}

      {pwdOpen && (
        <div className="fixed inset-0 z-50 bg-black/45 flex items-center justify-center p-4">
          <form onSubmit={handleChangePassword} className="w-full max-w-[360px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold">修改登录密码</h3>
              <button type="button" onClick={() => setPwdOpen(false)} className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center">
                <X className="w-4 h-4" />
              </button>
            </div>
            <input
              type="password"
              required
              placeholder="当前密码"
              value={oldPwd}
              onChange={(e) => setOldPwd(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
            <input
              type="password"
              required
              minLength={6}
              placeholder="新密码（至少 6 位）"
              value={newPwd}
              onChange={(e) => setNewPwd(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
            <button type="submit" className="w-full py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold">
              确认修改
            </button>
          </form>
        </div>
      )}

      {appQrOpen && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-[360px] bg-white rounded-3xl p-5 shadow-2xl space-y-4 text-center">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-slate-900">手机 App 扫码连接</h3>
              <button type="button" onClick={() => setAppQrOpen(false)} className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center">
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-slate-500">打开 CloudToDo Android 版登录页或设置页，点击「扫码录入地址」扫描下方二维码即可自动填入服务器地址：</p>
            <div className="flex justify-center">
              {appQrUrl ? (
                <img src={appQrUrl} alt="CloudToDo 服务器二维码" className="w-48 h-48 rounded-2xl border border-slate-200 p-2 bg-white shadow-sm" />
              ) : (
                <div className="w-48 h-48 rounded-2xl bg-slate-100 flex items-center justify-center text-xs text-slate-400">生成中...</div>
              )}
            </div>
            <div className="px-3 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-mono text-slate-600 break-all">
              {window.location.origin}
            </div>
            <button
              type="button"
              onClick={() => {
                navigator.clipboard?.writeText(window.location.origin);
                showToast('已复制服务器地址');
              }}
              className="w-full py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold"
            >
              复制服务器地址
            </button>
          </div>
        </div>
      )}

      {confirmClearCompleted && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-[360px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-slate-900">清空所有已完成任务？</h3>
              <button
                type="button"
                onClick={() => setConfirmClearCompleted(false)}
                className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-slate-600 leading-relaxed">
              确定永久删除当前列表中的 <strong>{completedTasks.length}</strong> 条已完成任务吗？此操作不可撤销。
            </p>
            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setConfirmClearCompleted(false)}
                className="px-4 py-2 rounded-xl bg-slate-100 text-xs font-semibold text-slate-600"
              >
                取消
              </button>
              <button
                type="button"
                onClick={handleClearAllCompleted}
                className="px-4 py-2 rounded-xl bg-rose-600 hover:bg-rose-700 text-white text-xs font-bold"
              >
                确认清空
              </button>
            </div>
          </div>
        </div>
      )}

      {createGroupOpen && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
          <form onSubmit={handleCreateGroup} className="w-full max-w-[360px] bg-white rounded-2xl p-5 shadow-2xl space-y-5">
            <h3 className="text-base font-bold text-slate-900">创建组</h3>
            <input
              type="text"
              required
              autoFocus
              placeholder="对此组命名"
              value={createGroupName}
              onChange={(e) => setCreateGroupName(e.target.value)}
              className="w-full px-1 py-2 bg-transparent border-b-2 border-indigo-500 text-sm focus:outline-none"
            />
            <div className="flex justify-end gap-3 pt-1">
              <button
                type="button"
                onClick={() => setCreateGroupOpen(false)}
                className="px-3.5 py-2 rounded-xl text-xs font-semibold text-slate-500 hover:bg-slate-100"
              >
                取消
              </button>
              <button
                type="submit"
                disabled={!createGroupName.trim()}
                className="px-4 py-2 rounded-xl text-xs font-bold text-indigo-600 hover:bg-indigo-50 disabled:text-slate-300"
              >
                创建组
              </button>
            </div>
          </form>
        </div>
      )}

      {renameGroupTarget && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
          <form onSubmit={handleRenameGroup} className="w-full max-w-[360px] bg-white rounded-2xl p-5 shadow-2xl space-y-5">
            <h3 className="text-base font-bold text-slate-900">重命名组</h3>
            <input
              type="text"
              required
              autoFocus
              placeholder="输入新的组名称"
              value={renameGroupName}
              onChange={(e) => setRenameGroupName(e.target.value)}
              className="w-full px-1 py-2 bg-transparent border-b-2 border-indigo-500 text-sm focus:outline-none"
            />
            <div className="flex justify-end gap-3 pt-1">
              <button
                type="button"
                onClick={() => setRenameGroupTarget(null)}
                className="px-3.5 py-2 rounded-xl text-xs font-semibold text-slate-500 hover:bg-slate-100"
              >
                取消
              </button>
              <button
                type="submit"
                disabled={!renameGroupName.trim()}
                className="px-4 py-2 rounded-xl text-xs font-bold text-indigo-600 hover:bg-indigo-50 disabled:text-slate-300"
              >
                保存
              </button>
            </div>
          </form>
        </div>
      )}

      {manageGroupTarget && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-[380px] bg-white rounded-2xl p-5 shadow-2xl space-y-4">
            <h3 className="text-base font-bold text-slate-900">
              将列表添加到组「{manageGroupTarget.name}」
            </h3>
            <div className="max-h-[55vh] overflow-y-auto divide-y divide-slate-100">
              {lists.filter((l) => !l.is_default).length === 0 ? (
                <div className="py-6 text-center text-xs text-slate-400">暂无可添加的自定义清单</div>
              ) : (
                lists
                  .filter((l) => !l.is_default)
                  .map((l) => {
                    const inThis = l.group_id === manageGroupTarget.id;
                    const otherGroup =
                      !inThis && l.group_id ? groups.find((g) => g.id === l.group_id)?.name : null;
                    return (
                      <button
                        key={l.id}
                        type="button"
                        onClick={() => handleToggleListInGroup(manageGroupTarget.id, l)}
                        className="w-full flex items-center justify-between py-3 px-1 hover:bg-slate-50 transition text-left"
                      >
                        <div className="flex items-center gap-2.5 min-w-0">
                          <span className="text-base">{l.icon}</span>
                          <div className="min-w-0">
                            <div className="text-sm font-medium text-slate-800 truncate">{l.name}</div>
                            {otherGroup && (
                              <div className="text-[11px] text-slate-400">当前在「{otherGroup}」</div>
                            )}
                          </div>
                        </div>
                        {inThis ? (
                          <span className="w-7 h-7 rounded-full bg-indigo-50 text-indigo-600 flex items-center justify-center shrink-0">
                            <Check className="w-4 h-4" />
                          </span>
                        ) : (
                          <span className="w-7 h-7 rounded-full hover:bg-indigo-50 text-indigo-600 flex items-center justify-center shrink-0">
                            <Plus className="w-4 h-4" />
                          </span>
                        )}
                      </button>
                    );
                  })
              )}
            </div>
            <div className="flex justify-end gap-3 pt-1">
              <button
                type="button"
                onClick={() => setManageGroupTarget(null)}
                className="px-4 py-2 rounded-xl text-xs font-bold text-indigo-600 hover:bg-indigo-50"
              >
                {manageGroupIsNew ? '跳过 / 完成' : '完成'}
              </button>
            </div>
          </div>
        </div>
      )}

      {settingsOpen && (
        <SettingsModal
          onClose={() => setSettingsOpen(false)}
          themeMode={themeMode}
          setThemeMode={setThemeMode}
          fontSize={fontSize}
          setFontSize={setFontSize}
        />
      )}

      {listMenuOpen && activeList && (
        <ListMenuSheet
          list={activeList}
          sort={getSort(activeList.id)}
          onClose={() => setListMenuOpen(false)}
          onRename={() => {
            setListMenuOpen(false);
            setEditListModal(activeList);
            setEditListName(activeList.name);
            setEditListIcon(activeList.icon);
            setEditListTheme(activeList.theme_gradient || 'theme-aurora');
          }}
          onSort={(v) => {
            setSort(activeList.id, v);
            setListMenuOpen(false);
          }}
          onShortcut={() => {
            setListMenuOpen(false);
            const url = `${window.location.origin}/`;
            navigator.clipboard?.writeText(url).catch(() => {});
            showToast('已复制链接。请用浏览器菜单“添加到主屏幕”创建快捷方式');
          }}
          onTheme={(k) => {
            handleChangeTheme(k);
            setListMenuOpen(false);
          }}
          onSend={() => {
            setListMenuOpen(false);
            const text = `${activeList.icon} ${activeList.name}\n` +
              tasks.map((t) => `${t.is_completed ? '☑' : '☐'} ${t.title}`).join('\n');
            if (navigator.share) navigator.share({ title: activeList.name, text }).catch(() => {});
            else navigator.clipboard?.writeText(text).then(() => showToast('已复制清单内容'));
          }}
          onDuplicate={() => {
            setListMenuOpen(false);
            const created = store.duplicateList(activeList);
            setMode({ type: 'list', id: created.id });
            showToast(`已复制为「${created.name}」`);
          }}
          onShare={() => {
            setListMenuOpen(false);
            setShareModalList(activeList);
          }}
          onDelete={() => {
            setListMenuOpen(false);
            handleDeleteList(activeList);
          }}
        />
      )}

      {reLoginOpen && (
        <div className="fixed inset-0 z-[80] bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
          <form onSubmit={handleReLoginSubmit} className="w-full max-w-[360px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-slate-900">重新登录以同步</h3>
              <button
                type="button"
                onClick={() => setReLoginOpen(false)}
                className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-slate-600 leading-relaxed">
              账号 <strong>{user.username}</strong> 的登录凭证已失效。你的本地数据与待同步修改仍完整保留，输入密码后将自动恢复同步。
            </p>
            <input
              type="password"
              autoFocus
              required
              placeholder="请输入登录密码"
              value={reLoginPwd}
              onChange={(e) => setReLoginPwd(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/30"
            />
            {reLoginError && <div className="text-xs text-rose-600 font-medium">{reLoginError}</div>}
            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setReLoginOpen(false)}
                className="px-4 py-2 rounded-xl bg-slate-100 text-xs font-semibold text-slate-600"
              >
                稍后再说
              </button>
              <button
                type="submit"
                disabled={reLoginLoading || !reLoginPwd}
                className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white text-xs font-semibold"
              >
                {reLoginLoading ? '登录中...' : '登录并同步'}
              </button>
            </div>
          </form>
        </div>
      )}

      {toast && (
        <div className="toast-pill fixed bottom-5 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-2xl bg-slate-900 text-white text-xs font-semibold shadow-xl flex items-center gap-3">
          <span>{toast.msg}</span>
          {toast.onUndo && (
            <button
              type="button"
              onClick={() => {
                const fn = toast.onUndo;
                setToast(null);
                fn?.();
              }}
              className="px-2.5 py-1 rounded-lg bg-indigo-500 hover:bg-indigo-400 text-white text-xs font-bold transition"
            >
              撤回
            </button>
          )}
        </div>
      )}
    </div>
  );
}
