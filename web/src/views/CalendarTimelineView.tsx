import { useEffect, useMemo, useRef, useState } from 'react';
import { ArrowUp, CalendarDays, ChevronDown, ChevronLeft, ChevronRight, ChevronUp, Plus, Star, X } from 'lucide-react';
import { RECURRENCE_LABELS, localTodayString, type RecurrenceRule, type TaskItem, type TaskStep, type TodoList } from '../types.ts';
import { playTaskCompleteSound } from '../utils/sound.ts';
import { orderedWeekdayHeaders, usePrefs, weekStartDay } from '../utils/prefs.ts';
import { formatRecurrenceCompact } from '../utils/recurrence.ts';
import { DateTimePickerModal } from '../components/DateTimePickerModal.tsx';
import { CustomRecurrenceModal } from '../components/CustomRecurrenceModal.tsx';
import type { CreateTaskInput } from '../store/localStore.ts';

type Props = {
  tasks: TaskItem[];
  lists: TodoList[];
  defaultListId: string | null;
  onCreateTask: (input: CreateTaskInput) => void;
  onUpdateTask: (taskId: string, patch: Partial<TaskItem>) => void;
  onToggleComplete: (taskId: string) => void;
  onDeleteTask: (taskId: string) => boolean;
  onAddStep: (taskId: string, title: string) => void;
  onToggleStep: (stepId: string, completed: boolean) => void;
  onDeleteStep: (stepId: string) => void;
  onToast: (msg: string, onUndo?: () => void) => void;
};

const START_HOUR = 0;
const END_HOUR = 24;
const HOUR_HEIGHT = 64; // px per hour
const TOUCH_LONG_PRESS_MS = 260;
const EDGE_ZONE_PX = 68;
const MAX_EDGE_SCROLL_STEP = 11;

function pad2(n: number): string {
  return String(n).padStart(2, '0');
}

function formatDateKey(y: number, mZero: number, d: number): string {
  return `${y}-${pad2(mZero + 1)}-${pad2(d)}`;
}

function minsToHHmm(total: number): string {
  const clamped = Math.max(0, Math.min(23 * 60 + 59, Math.round(total)));
  return `${pad2(Math.floor(clamped / 60))}:${pad2(clamped % 60)}`;
}

function hhmmToMins(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return (h || 0) * 60 + (m || 0);
}

// Compute Google Calendar style side-by-side column positions for overlapping timed tasks
function computeOverlapLayout(tasks: TaskItem[]): Record<string, { col: number; total: number }> {
  const sorted = [...tasks].sort((a, b) => hhmmToMins(a.due_time || '00:00') - hhmmToMins(b.due_time || '00:00'));
  const result: Record<string, { col: number; total: number }> = {};

  let cluster: Array<{ task: TaskItem; start: number; end: number; col: number }> = [];
  let clusterEnd = -1;

  const flush = () => {
    if (cluster.length === 0) return;
    const maxCol = Math.max(...cluster.map((c) => c.col)) + 1;
    for (const c of cluster) result[c.task.id] = { col: c.col, total: maxCol };
    cluster = [];
    clusterEnd = -1;
  };

  for (const task of sorted) {
    const start = hhmmToMins(task.due_time || '00:00');
    const end = start + Math.max(30, task.duration_minutes || 60);
    if (cluster.length > 0 && start >= clusterEnd) flush();

    const usedCols = new Set(cluster.filter((c) => c.end > start).map((c) => c.col));
    let col = 0;
    while (usedCols.has(col)) col++;
    cluster.push({ task, start, end, col });
    clusterEnd = Math.max(clusterEnd, end);
  }
  flush();
  return result;
}

export function CalendarTimelineView({
  tasks,
  lists,
  defaultListId,
  onCreateTask,
  onUpdateTask,
  onToggleComplete,
  onDeleteTask,
  onAddStep,
  onToggleStep,
  onDeleteStep,
  onToast,
}: Props) {
  const prefs = usePrefs();
  const todayStr = localTodayString();
  const [selectedDate, setSelectedDate] = useState(todayStr);
  const [viewYear, setViewYear] = useState(() => Number(todayStr.slice(0, 4)));
  const [viewMonth, setViewMonth] = useState(() => Number(todayStr.slice(5, 7)) - 1);
  const [snapMinutes, setSnapMinutes] = useState<10 | 15 | 30>(15);
  const [mobileCalendarOpen, setMobileCalendarOpen] = useState(false);

  const [lastUsedListId, setLastUsedListId] = useState<string>(
    defaultListId || lists.find((l) => l.is_default)?.id || lists[0]?.id || ''
  );

  useEffect(() => {
    if (defaultListId) {
      setLastUsedListId(defaultListId);
    }
  }, [defaultListId]);

  const originList = useMemo(
    () => (defaultListId ? lists.find((l) => l.id === defaultListId) ?? null : null),
    [defaultListId, lists]
  );

  // Scroll lock, edge auto-scroll & drag guide
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const innerRef = useRef<HTMLDivElement | null>(null);
  const [scrollLocked, setScrollLocked] = useState(false);
  const [guideTop, setGuideTop] = useState<number | null>(null);
  const [guideTime, setGuideTime] = useState('');
  const [dragBanner, setDragBanner] = useState<string | null>(null);
  const [dragPreview, setDragPreview] = useState<{ id: string; top: number; time: string } | null>(null);
  const [lastUndo, setLastUndo] = useState<{ taskId: string; title: string; prevTime: string } | null>(null);

  // Active drag state ref for 60fps edge auto-scroll RAF loop & touchmove prevention
  const activeDragRef = useRef<{
    kind: 'create' | 'move';
    taskId?: string;
    clientY: number;
    snappedMin: number;
  } | null>(null);
  const rafRef = useRef<number | null>(null);
  const suppressNextClickRef = useRef(false);

  // Inline bottom Quick Add bar (for fast timeline creation) + Edit modal (for existing tasks)
  const [quickAddOpen, setQuickAddOpen] = useState(false);
  const quickTitleInputRef = useRef<HTMLInputElement | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [editingTaskId, setEditingTaskId] = useState<string | null>(null);
  const editingTask = useMemo(
    () => (editingTaskId ? tasks.find((t) => t.id === editingTaskId) ?? null : null),
    [tasks, editingTaskId]
  );
  const [formTitle, setFormTitle] = useState('');
  const [formListId, setFormListId] = useState('');
  const [formDate, setFormDate] = useState(todayStr);
  const [formTime, setFormTime] = useState('09:00');
  const [formDuration, setFormDuration] = useState(60);
  const [formMyDay, setFormMyDay] = useState(true);
  const [formAllDay, setFormAllDay] = useState(false);
  const [formImportant, setFormImportant] = useState(false);
  const [formNote, setFormNote] = useState('');
  const [formRecurrence, setFormRecurrence] = useState<RecurrenceRule>('none');
  const [dtPickerTab, setDtPickerTab] = useState<'date' | 'time' | null>(null);
  const [customRepeatOpen, setCustomRepeatOpen] = useState(false);
  const [draftSteps, setDraftSteps] = useState<TaskStep[]>([]);
  const [newStepText, setNewStepText] = useState('');
  const formSteps = editingTask ? editingTask.steps : draftSteps;

  useEffect(() => {
    if (quickAddOpen) {
      window.setTimeout(() => quickTitleInputRef.current?.focus(), 30);
    }
  }, [quickAddOpen]);

  const monthKey = `${viewYear}-${pad2(viewMonth + 1)}`;

  const badges = useMemo(() => {
    const counts: Record<string, number> = {};
    const prefix = `${monthKey}-`;
    for (const t of tasks) {
      if (t.is_completed || !t.due_date || !t.due_date.startsWith(prefix)) continue;
      counts[t.due_date] = (counts[t.due_date] ?? 0) + 1;
    }
    return counts;
  }, [tasks, monthKey]);

  const dayTasks = useMemo(
    () =>
      tasks
        .filter((t) => t.due_date === selectedDate)
        .sort((a, b) => {
          if (Boolean(a.is_completed) !== Boolean(b.is_completed)) return a.is_completed ? 1 : -1;
          return (a.due_time || '').localeCompare(b.due_time || '');
        }),
    [tasks, selectedDate]
  );

  // Auto-scroll timeline to ~8:00 AM on first mount
  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = Math.max(0, 7.5 * HOUR_HEIGHT);
    }
  }, []);

  // Block native touch scrolling while a long-press drag is actively locked
  useEffect(() => {
    const preventTouchScroll = (ev: TouchEvent) => {
      if (activeDragRef.current) {
        ev.preventDefault();
      }
    };
    window.addEventListener('touchmove', preventTouchScroll, { passive: false });
    return () => {
      window.removeEventListener('touchmove', preventTouchScroll);
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    };
  }, []);

  const calendarCells = useMemo(() => {
    const firstDay = new Date(viewYear, viewMonth, 1);
    const startOffset = (firstDay.getDay() - weekStartDay(prefs.startOfWeek) + 7) % 7;
    const daysInMonth = new Date(viewYear, viewMonth + 1, 0).getDate();
    const cells: Array<{ day: number | null; dateStr: string }> = [];
    for (let i = 0; i < startOffset; i++) cells.push({ day: null, dateStr: `empty-${i}` });
    for (let d = 1; d <= daysInMonth; d++) cells.push({ day: d, dateStr: formatDateKey(viewYear, viewMonth, d) });
    return cells;
  }, [viewYear, viewMonth, prefs.startOfWeek]);

  const allDayTasks = useMemo(() => dayTasks.filter((t) => !t.due_time), [dayTasks]);
  const timedTasks = useMemo(() => dayTasks.filter((t) => Boolean(t.due_time)), [dayTasks]);
  const overlapLayout = useMemo(() => computeOverlapLayout(timedTasks), [timedTasks]);

  const now = new Date();
  const isTodaySelected = selectedDate === todayStr;
  const nowMinutes = now.getHours() * 60 + now.getMinutes();

  function openCreateModal(timeStr: string) {
    setEditingTaskId(null);
    setFormTitle('');
    const fallbackList = defaultListId || lastUsedListId || lists.find((l) => l.is_default)?.id || lists[0]?.id || '';
    setFormListId(fallbackList);
    setFormDate(selectedDate);
    setFormTime(timeStr);
    setFormAllDay(false);
    setFormImportant(false);
    setFormDuration(60);
    setFormMyDay(selectedDate === todayStr);
    setFormNote('');
    setFormRecurrence('none');
    setDraftSteps([]);
    setNewStepText('');
    setModalOpen(false);
    setQuickAddOpen(true);
  }

  function openEditModal(task: TaskItem) {
    setQuickAddOpen(false);
    setEditingTaskId(task.id);
    setFormTitle(task.title);
    setFormListId(task.list_id);
    setFormDate(task.due_date || selectedDate);
    setFormAllDay(!task.due_time);
    setFormTime(task.due_time || '09:00');
    setFormImportant(Boolean(task.is_important));
    setFormDuration(task.duration_minutes || 60);
    setFormMyDay(task.my_day_date === todayStr);
    setFormNote(task.note || '');
    setFormRecurrence(task.recurrence_rule || 'none');
    setDraftSteps(task.steps || []);
    setNewStepText('');
    setModalOpen(true);
  }

  function handleAddStep() {
    const t = newStepText.trim();
    if (!t) return;
    if (editingTask) {
      onAddStep(editingTask.id, t);
    } else {
      setDraftSteps((prev) => [
        ...prev,
        { id: `temp-${Date.now()}-${Math.random()}`, task_id: '', title: t, is_completed: 0, sort_order: prev.length },
      ]);
    }
    setNewStepText('');
  }

  function handleToggleStep(step: TaskStep) {
    const nextCompleted = step.is_completed ? 0 : 1;
    if (editingTask) {
      onToggleStep(step.id, Boolean(nextCompleted));
    } else {
      if (nextCompleted === 1 && prefs.playSoundOnComplete) playTaskCompleteSound();
      setDraftSteps((prev) => prev.map((s) => (s.id === step.id ? { ...s, is_completed: nextCompleted } : s)));
    }
  }

  function handleDeleteStep(step: TaskStep) {
    if (editingTask) {
      onDeleteStep(step.id);
    } else {
      setDraftSteps((prev) => prev.filter((s) => s.id !== step.id));
    }
  }

  function submitModal(e: React.FormEvent) {
    e.preventDefault();
    const title = formTitle.trim();
    if (!title) return;

    const myDayVal = formMyDay ? todayStr : null;
    const dueTimeVal = formAllDay ? null : formTime;

    if (editingTask) {
      onUpdateTask(editingTask.id, {
        title,
        note: formNote,
        list_id: formListId,
        due_date: formDate,
        due_time: dueTimeVal,
        is_important: formImportant ? 1 : 0,
        duration_minutes: formDuration,
        my_day_date: myDayVal,
        recurrence_rule: formRecurrence,
      });
      setModalOpen(false);
      onToast(`已更新「${title}」`);
    } else {
      setModalOpen(false);
      setQuickAddOpen(false);
      onCreateTask({
        title,
        note: formNote,
        list_id: formListId,
        due_date: formDate,
        due_time: dueTimeVal,
        is_important: formImportant,
        duration_minutes: formDuration,
        my_day_date: myDayVal,
        recurrence_rule: formRecurrence,
        steps: draftSteps.map((s) => ({ title: s.title })),
      });
      setDraftSteps([]);
      setLastUsedListId(formListId);
      onToast(formAllDay ? `已创建全天任务「${title}」` : `已在 ${formTime} 创建任务「${title}」`);
    }
  }

  function deleteEditingTask() {
    if (!editingTask) return;
    if (onDeleteTask(editingTask.id)) {
      setModalOpen(false);
      setEditingTaskId(null);
    }
  }

  function toggleComplete(taskId: string) {
    onToggleComplete(taskId);
  }

  function revertTaskTime(taskId: string, prevTime: string) {
    onUpdateTask(taskId, { due_time: prevTime });
    setLastUndo((cur) => (cur?.taskId === taskId && cur?.prevTime === prevTime ? null : cur));
    onToast(`已撤回至 ${prevTime}`);
  }

  function calcSnappedFromClientY(clientY: number): number {
    const inner = innerRef.current;
    if (!inner) return 9 * 60;
    const rect = inner.getBoundingClientRect();
    const y = Math.max(0, Math.min(24 * HOUR_HEIGHT - 1, clientY - rect.top));
    const rawMin = (y / HOUR_HEIGHT) * 60;
    const maxMin = 23 * 60 + Math.min(50, 60 - snapMinutes);
    return Math.max(0, Math.min(maxMin, Math.round(rawMin / snapMinutes) * snapMinutes));
  }

  function syncActiveDragVisual(clientY: number) {
    const active = activeDragRef.current;
    if (!active) return;
    const snappedMin = calcSnappedFromClientY(clientY);
    active.snappedMin = snappedMin;
    const snappedTop = (snappedMin / 60) * HOUR_HEIGHT;
    const formatted = minsToHHmm(snappedMin);
    setGuideTop(snappedTop);
    setGuideTime(formatted);
    if (active.kind === 'move' && active.taskId) {
      setDragPreview({ id: active.taskId, top: snappedTop, time: formatted });
      setDragBanner(`松开调整至 ${formatted}`);
    } else {
      setDragBanner(`松开在 ${formatted} 新建任务`);
    }
  }

  function startEdgeAutoScrollLoop() {
    if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    const tick = () => {
      const active = activeDragRef.current;
      const scroller = scrollRef.current;
      if (!active || !scroller) {
        rafRef.current = null;
        return;
      }
      const rect = scroller.getBoundingClientRect();
      const relY = active.clientY - rect.top;
      let delta = 0;
      if (relY < EDGE_ZONE_PX) {
        const ratio = Math.min(1, Math.max(0, (EDGE_ZONE_PX - relY) / EDGE_ZONE_PX));
        delta = -(MAX_EDGE_SCROLL_STEP * (0.3 + 0.7 * ratio));
      } else if (relY > rect.height - EDGE_ZONE_PX) {
        const ratio = Math.min(1, Math.max(0, (relY - (rect.height - EDGE_ZONE_PX)) / EDGE_ZONE_PX));
        delta = MAX_EDGE_SCROLL_STEP * (0.3 + 0.7 * ratio);
      }
      if (delta !== 0) {
        const before = scroller.scrollTop;
        scroller.scrollTop = Math.max(0, Math.min(scroller.scrollHeight - scroller.clientHeight, before + delta));
        if (scroller.scrollTop !== before) {
          syncActiveDragVisual(active.clientY);
        }
      }
      rafRef.current = requestAnimationFrame(tick);
    };
    rafRef.current = requestAnimationFrame(tick);
  }

  function stopActiveDrag() {
    activeDragRef.current = null;
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    setScrollLocked(false);
    setDragPreview(null);
    setGuideTop(null);
    setDragBanner(null);
  }

  // Desktop hover over blank timeline shows live snapped guide line + time bubble
  function handleBlankPointerMove(e: React.PointerEvent<HTMLDivElement>) {
    if (activeDragRef.current || modalOpen || quickAddOpen) return;
    if (e.pointerType !== 'mouse') return;
    const snappedMin = calcSnappedFromClientY(e.clientY);
    setGuideTop((snappedMin / 60) * HOUR_HEIGHT);
    setGuideTime(minsToHHmm(snappedMin));
  }

  function handleBlankPointerLeave() {
    if (activeDragRef.current) return;
    setGuideTop(null);
  }

  // Mobile touch: long-press blank timeline -> guide line + edge auto-scroll -> release opens Quick Add bar
  function handleBlankPointerDown(e: React.PointerEvent<HTMLDivElement>) {
    if (e.pointerType === 'mouse' || modalOpen || quickAddOpen) return;
    const startX = e.clientX;
    const startY = e.clientY;
    let activated = false;

    const timer = window.setTimeout(() => {
      activated = true;
      suppressNextClickRef.current = true;
      navigator.vibrate?.(18);
      setScrollLocked(true);
      activeDragRef.current = {
        kind: 'create',
        clientY: startY,
        snappedMin: calcSnappedFromClientY(startY),
      };
      syncActiveDragVisual(startY);
      startEdgeAutoScrollLoop();
    }, TOUCH_LONG_PRESS_MS);

    const onMove = (me: PointerEvent) => {
      if (!activated) {
        if (Math.hypot(me.clientX - startX, me.clientY - startY) > 8) {
          // User is scrolling normally -> cancel long-press cleanly
          window.clearTimeout(timer);
          cleanup();
        }
        return;
      }
      me.preventDefault();
      if (activeDragRef.current) {
        activeDragRef.current.clientY = me.clientY;
        syncActiveDragVisual(me.clientY);
      }
    };

    const onEnd = () => {
      window.clearTimeout(timer);
      cleanup();
      if (activated && activeDragRef.current) {
        const finalTime = minsToHHmm(activeDragRef.current.snappedMin);
        stopActiveDrag();
        openCreateModal(finalTime);
        window.setTimeout(() => {
          suppressNextClickRef.current = false;
        }, 300);
      }
    };

    const cleanup = () => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onEnd);
      window.removeEventListener('pointercancel', onEnd);
    };

    window.addEventListener('pointermove', onMove, { passive: false });
    window.addEventListener('pointerup', onEnd);
    window.addEventListener('pointercancel', onEnd);
  }

  // Desktop single click anywhere on blank timeline creates a task at that snapped time
  function handleBlankClick(e: React.MouseEvent<HTMLDivElement>) {
    if (suppressNextClickRef.current || activeDragRef.current) return;
    // Ignore touch taps on blank space so accidental scroll taps don't pop up the modal (mobile uses long-press or + button)
    if (window.matchMedia('(pointer: coarse)').matches) return;
    const snappedMin = calcSnappedFromClientY(e.clientY);
    setGuideTop(null);
    openCreateModal(minsToHHmm(snappedMin));
  }

  // Task block:
  // - Desktop mouse: immediate press-and-drag (no wait) with edge auto-scroll; click -> edit modal
  // - Mobile touch: short tap -> edit modal; swipe -> native scroll; long-press (~260ms) -> drag with edge auto-scroll!
  function handleTaskPointerDown(e: React.PointerEvent<HTMLDivElement>, task: TaskItem) {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    e.stopPropagation();

    const isTouch = e.pointerType !== 'mouse';
    const startX = e.clientX;
    const startY = e.clientY;
    const prevTime = task.due_time || '09:00';
    const origMin = hhmmToMins(prevTime);

    let dragging = false;
    let movedBeforeLongPress = false;
    let longPressTimer: number | null = null;

    const beginDrag = (clientY: number) => {
      dragging = true;
      suppressNextClickRef.current = true;
      if (isTouch) navigator.vibrate?.(18);
      setScrollLocked(true);
      activeDragRef.current = {
        kind: 'move',
        taskId: task.id,
        clientY,
        snappedMin: origMin,
      };
      const origTop = (origMin / 60) * HOUR_HEIGHT;
      setDragPreview({ id: task.id, top: origTop, time: prevTime });
      setGuideTop(origTop);
      setGuideTime(prevTime);
      setDragBanner(`松开调整至 ${prevTime}`);
      startEdgeAutoScrollLoop();
    };

    if (isTouch) {
      longPressTimer = window.setTimeout(() => {
        if (!movedBeforeLongPress) beginDrag(startY);
      }, TOUCH_LONG_PRESS_MS);
    }

    const onMove = (me: PointerEvent) => {
      const dist = Math.hypot(me.clientX - startX, me.clientY - startY);
      if (!dragging) {
        if (isTouch) {
          if (dist > 8) {
            movedBeforeLongPress = true;
            if (longPressTimer !== null) window.clearTimeout(longPressTimer);
            cleanup(); // Let native browser scroll take over smoothly!
          }
          return;
        } else if (Math.abs(me.clientY - startY) > 5) {
          beginDrag(me.clientY);
        }
      }
      if (dragging && activeDragRef.current) {
        me.preventDefault();
        activeDragRef.current.clientY = me.clientY;
        syncActiveDragVisual(me.clientY);
      }
    };

    const onUp = async (ue: PointerEvent) => {
      if (longPressTimer !== null) window.clearTimeout(longPressTimer);
      cleanup();
      if (dragging && activeDragRef.current) {
        const nextTime = minsToHHmm(activeDragRef.current.snappedMin);
        stopActiveDrag();
        window.setTimeout(() => {
          suppressNextClickRef.current = false;
        }, 250);
        if (nextTime !== prevTime) {
          onUpdateTask(task.id, { due_time: nextTime });
          setLastUndo({ taskId: task.id, title: task.title, prevTime });
          onToast(`已调整至 ${nextTime}`, () => {
            revertTaskTime(task.id, prevTime);
          });
        }
      } else if (!movedBeforeLongPress && ue.type === 'pointerup') {
        openEditModal(task);
      }
    };

    const cleanup = () => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
      window.removeEventListener('pointercancel', onUp);
    };

    window.addEventListener('pointermove', onMove, { passive: false });
    window.addEventListener('pointerup', onUp);
    window.addEventListener('pointercancel', onUp);
  }

  function shiftMonth(delta: number) {
    const next = new Date(viewYear, viewMonth + delta, 1);
    setViewYear(next.getFullYear());
    setViewMonth(next.getMonth());
  }

  function shiftSelectedDay(delta: number) {
    const [y, m, d] = selectedDate.split('-').map(Number);
    const next = new Date(y, (m || 1) - 1, (d || 1) + delta);
    setSelectedDate(formatDateKey(next.getFullYear(), next.getMonth(), next.getDate()));
    setViewYear(next.getFullYear());
    setViewMonth(next.getMonth());
  }

  function jumpToday() {
    setSelectedDate(todayStr);
    setViewYear(Number(todayStr.slice(0, 4)));
    setViewMonth(Number(todayStr.slice(5, 7)) - 1);
    if (scrollRef.current) scrollRef.current.scrollTop = Math.max(0, (now.getHours() - 1) * HOUR_HEIGHT);
  }

  return (
    <div className="flex-1 min-h-0 h-full overflow-hidden flex flex-col lg:grid lg:grid-cols-[320px_1fr] bg-white">
      {/* Mobile Compact Date Bar (toggles collapsible Month Calendar so timeline has full height on phones) */}
      <div className="lg:hidden shrink-0 px-3 py-2 bg-slate-50 border-b border-slate-200 flex items-center justify-between gap-2">
        <div className="flex items-center gap-1">
          <button type="button" onClick={() => shiftSelectedDay(-1)} className="p-1.5 rounded-lg hover:bg-slate-200">
            <ChevronLeft className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => setMobileCalendarOpen((v) => !v)}
            className="px-2 py-1 rounded-lg hover:bg-slate-200/70 flex items-center gap-1 text-xs font-bold text-slate-800"
          >
            <CalendarDays className="w-3.5 h-3.5 text-indigo-600" />
            <span>{selectedDate}</span>
            {mobileCalendarOpen ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
          </button>
          <button type="button" onClick={() => shiftSelectedDay(1)} className="p-1.5 rounded-lg hover:bg-slate-200">
            <ChevronRight className="w-4 h-4" />
          </button>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={jumpToday}
            className="px-2.5 py-1 rounded-lg bg-indigo-600 text-white text-xs font-semibold"
          >
            今天
          </button>
        </div>
      </div>

      {/* Left Month Calendar (Always visible on desktop lg+, collapsible on mobile) */}
      <div
        className={`${
          mobileCalendarOpen ? 'block' : 'hidden'
        } lg:flex bg-slate-50 border-b lg:border-b-0 lg:border-r border-slate-200 p-3.5 lg:p-4 flex-col justify-between overflow-y-auto shrink-0 max-h-[48vh] lg:max-h-none`}
      >
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5">
              <button onClick={() => shiftMonth(-1)} className="p-1.5 rounded-lg hover:bg-slate-200">
                <ChevronLeft className="w-4 h-4" />
              </button>
              <span className="text-sm font-bold text-slate-800">
                {viewYear} 年 {viewMonth + 1} 月
              </span>
              <button onClick={() => shiftMonth(1)} className="p-1.5 rounded-lg hover:bg-slate-200">
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>
            <button onClick={jumpToday} className="px-2.5 py-1 rounded-xl bg-indigo-600 text-white text-xs font-semibold">
              回到今天
            </button>
          </div>

          <div className="grid grid-cols-7 text-center text-xs font-semibold text-slate-400">
            {orderedWeekdayHeaders(prefs.startOfWeek).map((w) => <div key={w}>{w}</div>)}
          </div>

          <div className="grid grid-cols-7 gap-1.5">
            {calendarCells.map((cell) => {
              if (!cell.day) return <div key={cell.dateStr} />;
              const count = badges[cell.dateStr] || 0;
              const isSelected = cell.dateStr === selectedDate;
              const isToday = cell.dateStr === todayStr;
              return (
                <button
                  key={cell.dateStr}
                  onClick={() => {
                    setSelectedDate(cell.dateStr);
                    setMobileCalendarOpen(false);
                  }}
                  className={`relative h-9 rounded-xl text-xs font-semibold transition flex items-center justify-center ${
                    isSelected
                      ? 'bg-indigo-600 text-white shadow-sm'
                      : isToday
                        ? 'bg-indigo-50 text-indigo-700 ring-1 ring-indigo-300'
                        : 'hover:bg-slate-200/70 text-slate-700'
                  }`}
                >
                  {cell.day}
                  {count > 0 && (
                    <span
                      className={`absolute -top-1 -right-1 min-w-[16px] h-4 px-1 rounded-full text-[11px] leading-4 font-bold ${
                        isSelected ? 'bg-amber-400 text-slate-900' : 'bg-rose-500 text-white'
                      }`}
                    >
                      {count}
                    </span>
                  )}
                </button>
              );
            })}
          </div>

          <div className="hidden lg:block rounded-2xl bg-indigo-50 border border-indigo-100 p-3 text-xs text-indigo-900 space-y-1">
            <div className="font-bold">时间轴操作提示</div>
            <p>• 桌面端：移动即显刻度线，<strong>单击新建</strong>，<strong>按住任务卡直接拖动</strong></p>
            <p>• 手机端：正常滑动滚动，<strong>长按空白处或任务卡</strong>拖动定位（靠近上下边缘自动滚动），松开即生效</p>
            <p>• 单击任务卡片可编辑标题、子任务、备注或删除</p>
          </div>
        </div>
      </div>

      {/* Right Single-Scroll Timeline */}
      <div className="flex-1 min-h-0 flex flex-col overflow-hidden relative">
        <div className="px-3 sm:px-4 py-2.5 border-b border-slate-200 flex flex-wrap items-center justify-between gap-2 shrink-0 bg-white">
          <div className="flex items-center gap-2 min-w-0 flex-wrap">
            <h3 className="hidden lg:block text-base font-bold text-slate-900">
              {selectedDate} {isTodaySelected && <span className="text-xs text-indigo-600">（今天）</span>}
            </h3>
            {originList && (
              <span className="px-2.5 py-0.5 rounded-full bg-indigo-50 text-indigo-700 border border-indigo-200 text-xs font-semibold shrink-0">
                新建默认归属：{originList.icon} {originList.name}
              </span>
            )}
            <span className="lg:hidden text-xs text-slate-500 truncate">
              长按空白新建 · 长按任务拖动
            </span>
            {lastUndo && (
              <button
                type="button"
                onClick={() => revertTaskTime(lastUndo.taskId, lastUndo.prevTime)}
                className="px-2.5 py-1 rounded-xl bg-amber-100 hover:bg-amber-200 text-amber-900 text-xs font-semibold transition shrink-0"
              >
                ↩ 撤回至 {lastUndo.prevTime}
              </button>
            )}
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <span className="text-xs text-slate-500">吸附：</span>
            <div className="inline-flex rounded-xl bg-slate-100 p-0.5 text-xs font-semibold">
              {([10, 15, 30] as const).map((m) => (
                <button
                  key={m}
                  onClick={() => setSnapMinutes(m)}
                  className={`px-2 sm:px-2.5 py-1 rounded-lg transition ${
                    snapMinutes === m ? 'bg-white text-indigo-600 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  {m} 分
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* All-day tasks strip */}
        <div className="px-3 sm:px-4 py-2 bg-slate-50 border-b border-slate-200 flex items-center gap-2 overflow-x-auto no-scrollbar shrink-0">
          <span className="text-xs font-semibold text-slate-500 shrink-0">全天</span>
          {allDayTasks.length === 0 && <span className="text-xs text-slate-400 shrink-0">无全天任务</span>}
          {allDayTasks.map((t) => (
            <button
              key={t.id}
              onClick={() => openEditModal(t)}
              className={`px-2.5 py-1 rounded-lg bg-white border border-slate-200 text-xs font-medium shadow-2xs shrink-0 ${
                t.is_completed ? 'line-through text-slate-400' : 'text-slate-700'
              }`}
            >
              {t.title}
            </button>
          ))}
        </div>

        {/* Floating drag hint banner when long-press dragging */}
        {dragBanner && (
          <div className="pointer-events-none absolute top-[96px] left-1/2 -translate-x-1/2 z-40 px-3.5 py-1.5 rounded-full bg-indigo-600 text-white text-xs font-bold shadow-lg whitespace-nowrap">
            {dragBanner}
          </div>
        )}

        {/* Scrollable Hour Grid */}
        <div
          ref={scrollRef}
          onContextMenu={(e) => e.preventDefault()}
          className={`flex-1 min-h-0 relative timeline-scroll timeline-touch-surface ${
            scrollLocked ? 'overflow-hidden touch-none' : 'overflow-y-auto touch-pan-y'
          }`}
        >
          <div
            ref={innerRef}
            onPointerDown={handleBlankPointerDown}
            onPointerMove={handleBlankPointerMove}
            onPointerLeave={handleBlankPointerLeave}
            onClick={handleBlankClick}
            className="relative cursor-crosshair"
            style={{ height: `${(END_HOUR - START_HOUR) * HOUR_HEIGHT}px` }}
          >
            {Array.from({ length: END_HOUR - START_HOUR }).map((_, h) => {
              const hh = `${pad2(h)}:00`;
              return (
                <div
                  key={h}
                  className="group absolute left-0 right-0 border-t border-slate-100 hover:bg-indigo-50/35 flex items-start"
                  style={{ top: `${h * HOUR_HEIGHT}px`, height: `${HOUR_HEIGHT}px` }}
                >
                  <div className="w-12 sm:w-14 pr-2 sm:pr-2.5 -mt-2 text-right font-mono text-xs text-slate-400 shrink-0">{hh}</div>
                  <div className="flex-1 h-full border-l border-slate-100 relative">
                    <div className="border-t border-dashed border-slate-100 mt-[32px]" />
                    <button
                      type="button"
                      onPointerDown={(e) => e.stopPropagation()}
                      onClick={(e) => {
                        e.stopPropagation();
                        openCreateModal(hh);
                      }}
                      className="hidden sm:block opacity-0 group-hover:opacity-100 transition absolute right-3 top-1.5 px-2 py-0.5 rounded-lg bg-indigo-600 text-white text-xs font-semibold shadow-sm"
                    >
                      + {hh}
                    </button>
                  </div>
                </div>
              );
            })}

            {/* Current time red line */}
            {isTodaySelected && (
              <div
                className="absolute left-12 sm:left-14 right-3 pointer-events-none z-20 flex items-center"
                style={{ top: `${(nowMinutes / 60) * HOUR_HEIGHT}px` }}
              >
                <div className="w-2.5 h-2.5 rounded-full bg-rose-500 -ml-1.5" />
                <div className="flex-1 h-[2px] bg-rose-500" />
                <span className="ml-1 px-1.5 py-0.5 rounded bg-rose-500 text-white text-xs font-mono font-bold">
                  {minsToHHmm(nowMinutes)}
                </span>
              </div>
            )}

            {/* Live Snap Guide */}
            {guideTop !== null && (
              <div className="absolute left-12 sm:left-14 right-3 pointer-events-none z-30 flex items-center" style={{ top: `${guideTop}px` }}>
                <span className="-ml-11 sm:-ml-12 mr-2 px-1.5 sm:px-2 py-0.5 rounded-lg bg-indigo-600 text-white font-mono text-xs font-bold shadow">
                  {guideTime}
                </span>
                <div className="flex-1 border-t-2 border-dashed border-indigo-500" />
              </div>
            )}

            {/* Timed task cards (inside grid-aligned column overlay so cards never overlap time labels) */}
            <div className="absolute inset-y-0 left-12 sm:left-14 right-2 sm:right-3 pointer-events-none">
              {timedTasks.map((task) => {
                const isDraggingThis = dragPreview?.id === task.id;
                const startMin = hhmmToMins(task.due_time || '09:00');
                const top = isDraggingThis ? dragPreview.top : (startMin / 60) * HOUR_HEIGHT;
                const height = Math.max(42, ((task.duration_minutes || 60) / 60) * HOUR_HEIGHT);
                const displayTime = isDraggingThis ? dragPreview.time : task.due_time;
                const layout = overlapLayout[task.id] || { col: 0, total: 1 };
                const widthPct = 100 / layout.total;
                const leftPct = layout.col * widthPct;

                return (
                  <div
                    key={task.id}
                    onPointerDown={(e) => handleTaskPointerDown(e, task)}
                    onContextMenu={(e) => e.preventDefault()}
                    onClick={(e) => e.stopPropagation()}
                    style={{
                      top: `${top}px`,
                      height: `${height}px`,
                      left: isDraggingThis ? '4px' : `calc(${leftPct}% + 4px)`,
                      width: isDraggingThis ? 'calc(100% - 8px)' : `calc(${widthPct}% - 8px)`,
                    }}
                    className={`pointer-events-auto absolute rounded-xl border-l-4 px-2.5 sm:px-3 py-1.5 shadow-sm cursor-grab active:cursor-grabbing timeline-touch-surface ${
                      isDraggingThis
                        ? 'dragging-block bg-indigo-100 border-indigo-600 text-indigo-950 ring-2 ring-indigo-500'
                        : task.is_completed
                          ? 'bg-slate-100 border-slate-300 text-slate-400'
                          : 'bg-indigo-50/95 border-indigo-500 text-indigo-950'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-1.5">
                      <div className="flex items-center gap-1.5 min-w-0">
                        <button
                          type="button"
                          onPointerDown={(e) => e.stopPropagation()}
                          onClick={(e) => {
                            e.stopPropagation();
                            toggleComplete(task.id);
                          }}
                          className={`w-4 h-4 rounded-full border-2 flex items-center justify-center shrink-0 text-[10px] ${
                            task.is_completed ? 'bg-indigo-600 border-indigo-600 text-white' : 'border-indigo-400 bg-white'
                          }`}
                        >
                          {task.is_completed ? '✓' : ''}
                        </button>
                        <span className={`text-xs font-bold truncate ${task.is_completed ? 'line-through' : ''}`}>
                          {task.title}
                        </span>
                      </div>
                      <span className="text-xs font-mono font-semibold shrink-0">{displayTime}</span>
                    </div>
                    <div className="text-[11px] opacity-75 mt-0.5 pl-5 truncate flex items-center gap-2">
                      <span>{task.list_name || '任务'}</span>
                      {task.steps && task.steps.length > 0 && (
                        <span>☑️ {task.steps.filter((s) => s.is_completed).length}/{task.steps.length}</span>
                      )}
                      {task.note && <span>📝 备注</span>}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
        {/* Mobile Timeline Circular '+' FAB (matching Android & list view) */}
        {!quickAddOpen && !modalOpen && (
          <button
            type="button"
            onClick={() => {
              const nextMins = Math.ceil((now.getHours() * 60 + now.getMinutes()) / snapMinutes) * snapMinutes;
              openCreateModal(minsToHHmm(nextMins));
            }}
            title="新建日程"
            className="lg:hidden fixed right-5 bottom-[max(1.25rem,env(safe-area-inset-bottom))] z-30 w-14 h-14 rounded-full bg-indigo-600 hover:bg-indigo-700 active:scale-95 text-white shadow-2xl flex items-center justify-center transition"
          >
            <Plus className="w-7 h-7" />
          </button>
        )}
      </div>

      {/* Inline Microsoft To Do style Bottom Quick Add Bar (replaces popup modal for timeline creation!) */}
      {quickAddOpen && (
        <div
          style={{ top: 'var(--vvt, 0px)', height: 'var(--vvh, 100dvh)' }}
          className="fixed left-0 right-0 z-50 flex flex-col justify-end items-center"
        >
          <div
            onClick={() => setQuickAddOpen(false)}
            className="absolute inset-0 bg-black/35 backdrop-blur-[1px]"
          />
          <form
            onSubmit={submitModal}
            className="relative z-10 w-full lg:max-w-[640px] lg:mb-5 bg-white rounded-t-2xl lg:rounded-2xl shadow-2xl px-4 pt-3.5 pb-3 lg:pb-3.5 space-y-2.5 border-t lg:border border-slate-200/80"
          >
            <div className="flex items-center gap-2.5 w-full min-w-0">
              <span className="w-5 h-5 rounded-full border-2 border-slate-300 shrink-0" />
              <input
                ref={quickTitleInputRef}
                type="text"
                autoFocus
                placeholder="添加任务"
                value={formTitle}
                onChange={(e) => setFormTitle(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Escape') {
                    setQuickAddOpen(false);
                  } else if (e.key === 'Enter' && e.nativeEvent.isComposing) {
                    e.preventDefault();
                  }
                }}
                className="flex-1 w-0 min-w-0 bg-transparent text-base text-slate-800 placeholder:text-slate-400 focus:placeholder:text-transparent focus:outline-none"
              />
              <button
                type="button"
                onClick={() => setFormImportant((v) => !v)}
                title={formImportant ? '取消重要' : '标为重要'}
                className={`p-1.5 rounded-lg transition shrink-0 ${
                  formImportant ? 'text-amber-500 bg-amber-50' : 'text-slate-400 hover:text-amber-500'
                }`}
              >
                <Star className={`w-4 h-4 ${formImportant ? 'fill-amber-400 text-amber-400' : ''}`} />
              </button>
              <button
                type="submit"
                disabled={!formTitle.trim()}
                title="创建任务"
                className={`w-8 h-8 rounded-lg flex items-center justify-center shrink-0 transition ${
                  formTitle.trim() ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-400'
                }`}
              >
                <ArrowUp className="w-4 h-4" />
              </button>
            </div>

            <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pt-2 border-t border-slate-100">
              {/* 归属清单 */}
              <select
                value={formListId}
                onChange={(e) => setFormListId(e.target.value)}
                className="px-2.5 py-1 rounded-lg bg-indigo-50 text-indigo-700 text-xs font-semibold shrink-0 focus:outline-none"
              >
                {lists.map((l) => (
                  <option key={l.id} value={l.id}>
                    {l.icon} {l.name}
                  </option>
                ))}
              </select>

              {/* 日期与时间（直达切换） */}
              <button
                type="button"
                onClick={() => setDtPickerTab('date')}
                className="px-2.5 py-1 rounded-lg bg-slate-100 text-slate-700 text-xs font-mono shrink-0 hover:bg-slate-200"
              >
                {formDate}
              </button>

              {/* 时间 / 全天 */}
              <button
                type="button"
                onClick={() => setFormAllDay((v) => !v)}
                className={`px-2.5 py-1 rounded-lg text-xs font-medium shrink-0 transition ${
                  formAllDay ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-600'
                }`}
              >
                全天
              </button>
              {!formAllDay && (
                <button
                  type="button"
                  onClick={() => setDtPickerTab('time')}
                  className="px-2.5 py-1 rounded-lg bg-slate-100 text-indigo-700 text-xs font-mono font-semibold shrink-0 hover:bg-slate-200"
                >
                  {formTime}
                </button>
              )}

              {/* 重复 */}
              <select
                value={formRecurrence.startsWith('custom:') ? '__custom__' : formRecurrence}
                onChange={(e) => {
                  const val = e.target.value;
                  if (val === '__custom__') setCustomRepeatOpen(true);
                  else setFormRecurrence(val as RecurrenceRule);
                }}
                className="px-2 py-1 rounded-lg bg-slate-100 text-slate-600 text-xs font-medium shrink-0 focus:outline-none"
              >
                {(['none', 'daily', 'weekdays', 'weekly', 'monthly', 'yearly'] as const).map((key) => (
                  <option key={key} value={key}>
                    {key === 'none' ? '重复' : RECURRENCE_LABELS[key]}
                  </option>
                ))}
                <option value="__custom__">
                  {formRecurrence.startsWith('custom:') ? formatRecurrenceCompact(formRecurrence, prefs.startOfWeek) : '自定义...'}
                </option>
              </select>

              {/* 更多设置（可补填子任务和备注） */}
              <button
                type="button"
                onClick={() => {
                  setQuickAddOpen(false);
                  setModalOpen(true);
                }}
                className="px-2.5 py-1 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-600 text-xs font-medium shrink-0"
              >
                更多
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Full Edit / Detailed Timeline Task Modal */}
      {modalOpen && (
        <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-3 sm:p-4">
          <form onSubmit={submitModal} className="w-full max-w-[460px] max-h-[90dvh] overflow-y-auto bg-white rounded-3xl p-4 sm:p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-slate-900">{editingTask ? '编辑时间轴任务' : '在时间轴新建任务'}</h3>
              <button type="button" onClick={() => setModalOpen(false)} className="w-8 h-8 rounded-full bg-slate-100 flex items-center justify-center">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-3">
              <div>
                <label className="text-xs font-semibold text-slate-500">任务标题</label>
                <div className="mt-1 flex items-center gap-2 w-full min-w-0">
                  <input
                    type="text"
                    required
                    autoFocus
                    value={formTitle}
                    onChange={(e) => setFormTitle(e.target.value)}
                    placeholder="例如：评审方案"
                    className="flex-1 w-0 min-w-0 px-3 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  />
                  <button
                    type="button"
                    onClick={() => setFormImportant((v) => !v)}
                    title={formImportant ? '取消重要' : '标为重要'}
                    className={`p-2.5 rounded-xl transition shrink-0 ${
                      formImportant ? 'bg-amber-50 text-amber-500' : 'bg-slate-100 text-slate-400 hover:text-amber-500'
                    }`}
                  >
                    <Star className={`w-5 h-5 ${formImportant ? 'fill-amber-400 text-amber-400' : ''}`} />
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                <div className="min-w-0">
                  <label className="text-xs font-semibold text-slate-500">归属清单</label>
                  <select
                    value={formListId}
                    onChange={(e) => setFormListId(e.target.value)}
                    className="mt-1 w-full min-w-0 px-3 py-2.5 rounded-xl bg-slate-100 text-xs font-semibold text-slate-700"
                  >
                    {lists.map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.icon} {l.name}
                        {l.share_enabled ? ' (共享)' : ''}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="min-w-0">
                  <label className="text-xs font-semibold text-slate-500">重复规则</label>
                  <div className="mt-1 flex items-center gap-1.5">
                    <select
                      value={formRecurrence.startsWith('custom:') ? '__custom__' : formRecurrence}
                      onChange={(e) => {
                        const val = e.target.value;
                        if (val === '__custom__') setCustomRepeatOpen(true);
                        else setFormRecurrence(val as RecurrenceRule);
                      }}
                      className="flex-1 min-w-0 px-3 py-2.5 rounded-xl bg-slate-100 text-xs font-semibold text-slate-700"
                    >
                      {(['none', 'daily', 'weekdays', 'weekly', 'monthly', 'yearly'] as const).map((key) => (
                        <option key={key} value={key}>
                          {RECURRENCE_LABELS[key]}
                        </option>
                      ))}
                      <option value="__custom__">
                        {formRecurrence.startsWith('custom:') ? formatRecurrenceCompact(formRecurrence, prefs.startOfWeek) : '自定义...'}
                      </option>
                    </select>
                    {formRecurrence.startsWith('custom:') && (
                      <button
                        type="button"
                        onClick={() => setCustomRepeatOpen(true)}
                        className="px-2.5 py-2.5 rounded-xl bg-indigo-50 text-indigo-600 text-xs font-semibold shrink-0"
                      >
                        编辑
                      </button>
                    )}
                  </div>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                <div className="min-w-0">
                  <label className="text-xs font-semibold text-slate-500">日期</label>
                  <button
                    type="button"
                    onClick={() => setDtPickerTab('date')}
                    className="mt-1 w-full min-w-0 px-3 py-2 rounded-xl bg-slate-100 hover:bg-slate-200 text-xs font-mono text-left text-slate-800"
                  >
                    {formDate}
                  </button>
                </div>
                <div className="min-w-0">
                  <div className="flex items-center justify-between">
                    <label className="text-xs font-semibold text-slate-500">精确时间</label>
                    <label className="flex items-center gap-1 text-xs text-slate-600 cursor-pointer">
                      <input
                        type="checkbox"
                        checked={formAllDay}
                        onChange={(e) => setFormAllDay(e.target.checked)}
                        className="accent-indigo-600 w-3.5 h-3.5"
                      />
                      全天
                    </label>
                  </div>
                  <button
                    type="button"
                    disabled={formAllDay}
                    onClick={() => setDtPickerTab('time')}
                    className="mt-1 w-full min-w-0 px-3 py-2 rounded-xl bg-slate-100 hover:bg-slate-200 disabled:opacity-45 text-xs font-mono text-left text-slate-800"
                  >
                    {formAllDay ? '全天' : formTime}
                  </button>
                </div>
              </div>

              <div className="flex items-center justify-between gap-2 pt-1 flex-wrap">
                <label className="flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={formMyDay}
                    onChange={(e) => setFormMyDay(e.target.checked)}
                    className="w-4 h-4 accent-indigo-600"
                  />
                  同时加入「我的一天」
                </label>
                <select
                  value={formDuration}
                  onChange={(e) => setFormDuration(Number(e.target.value))}
                  className="px-2.5 py-1.5 rounded-lg bg-slate-100 text-xs font-medium"
                >
                  <option value={30}>30 分钟</option>
                  <option value={45}>45 分钟</option>
                  <option value={60}>60 分钟</option>
                  <option value={90}>90 分钟</option>
                  <option value={120}>120 分钟</option>
                </select>
              </div>

              {/* Subtasks / Steps */}
              <div className="rounded-2xl bg-slate-50 border border-slate-200 p-3 space-y-2">
                <div className="text-xs font-semibold text-slate-600">
                  子任务步骤 {formSteps.length > 0 && `(${formSteps.filter((s) => s.is_completed).length}/${formSteps.length})`}
                </div>
                {formSteps.map((s) => (
                  <div key={s.id} className="flex items-center gap-2 text-xs group">
                    <input
                      type="checkbox"
                      checked={Boolean(s.is_completed)}
                      onChange={() => handleToggleStep(s)}
                      className="accent-indigo-600 w-3.5 h-3.5 shrink-0"
                    />
                    <span className={`flex-1 min-w-0 break-words ${s.is_completed ? 'line-through text-slate-400' : 'text-slate-700'}`}>
                      {s.title}
                    </span>
                    <button
                      type="button"
                      onClick={() => handleDeleteStep(s)}
                      className="text-slate-400 hover:text-rose-500 p-0.5 shrink-0"
                    >
                      <X className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
                <div className="flex items-center gap-1.5 pt-0.5 w-full min-w-0">
                  <input
                    type="text"
                    placeholder="添加步骤"
                    value={newStepText}
                    onChange={(e) => setNewStepText(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                        e.preventDefault();
                        handleAddStep();
                      }
                    }}
                    className="flex-1 w-0 min-w-0 px-2.5 py-1.5 rounded-lg bg-white border border-slate-200 text-xs placeholder:text-slate-400 focus:placeholder:text-transparent focus:outline-none focus:border-indigo-400"
                  />
                  <button
                    type="button"
                    onClick={handleAddStep}
                    className="p-1.5 rounded-lg bg-indigo-50 text-indigo-600 hover:bg-indigo-100 shrink-0"
                  >
                    <Plus className="w-4 h-4" />
                  </button>
                </div>
              </div>

              {/* Note */}
              <div>
                <label className="text-xs font-semibold text-slate-500">备注</label>
                <textarea
                  rows={3}
                  value={formNote}
                  onChange={(e) => setFormNote(e.target.value)}
                  placeholder="添加任务详细备注..."
                  className="mt-1 w-full px-3 py-2 rounded-xl bg-slate-100 text-xs focus:outline-none focus:ring-2 focus:ring-indigo-500 resize-none"
                />
              </div>
            </div>

            <div className="flex items-center justify-between pt-1">
              {editingTask ? (
                <button type="button" onClick={deleteEditingTask} className="px-3 py-2 rounded-xl text-rose-500 hover:bg-rose-50 text-xs font-semibold">
                  删除
                </button>
              ) : (
                <span />
              )}
              <div className="flex gap-2">
                <button type="button" onClick={() => setModalOpen(false)} className="px-3.5 py-2 rounded-xl bg-slate-100 text-xs font-semibold text-slate-600">
                  取消
                </button>
                <button type="submit" className="px-4 py-2 rounded-xl bg-indigo-600 text-white text-xs font-bold">
                  {editingTask ? '保存修改' : '创建并同步'}
                </button>
              </div>
            </div>
          </form>
        </div>
      )}

      {dtPickerTab && (
        <DateTimePickerModal
          initialDate={formDate}
          initialTime={formAllDay ? null : formTime}
          initialTab={dtPickerTab}
          onClose={() => setDtPickerTab(null)}
          onSave={(date, time) => {
            setFormDate(date);
            setSelectedDate(date);
            if (time) {
              setFormAllDay(false);
              setFormTime(time);
            } else {
              setFormAllDay(true);
            }
            setDtPickerTab(null);
          }}
        />
      )}

      {customRepeatOpen && (
        <CustomRecurrenceModal
          initialRule={formRecurrence}
          baseDate={formDate}
          onClose={() => setCustomRepeatOpen(false)}
          onConfirm={(rule) => {
            setFormRecurrence(rule);
            setCustomRepeatOpen(false);
          }}
        />
      )}
    </div>
  );
}
