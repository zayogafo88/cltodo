import { useEffect, useRef, useState } from 'react';
import { Calendar, Plus, Repeat, Star, Sun, Trash2, X } from 'lucide-react';
import { RECURRENCE_LABELS, localTodayString, type RecurrenceRule, type TaskItem, type TodoList } from '../types.ts';
import { usePrefs } from '../utils/prefs.ts';
import { formatRecurrenceParts } from '../utils/recurrence.ts';
import { DateTimePickerModal } from './DateTimePickerModal.tsx';
import { CustomRecurrenceModal } from './CustomRecurrenceModal.tsx';

type Props = {
  task: TaskItem;
  lists: TodoList[];
  onClose: () => void;
  onUpdate: (taskId: string, patch: Partial<TaskItem>) => Promise<void> | void;
  onToggleComplete: (taskId: string) => Promise<void> | void;
  onDelete: (taskId: string) => Promise<void> | void | boolean;
  onAddStep: (taskId: string, title: string) => Promise<void> | void;
  onToggleStep: (stepId: string, completed: boolean) => Promise<void> | void;
  onDeleteStep: (stepId: string) => Promise<void> | void;
};

export function TaskDrawer({
  task,
  lists,
  onClose,
  onUpdate,
  onToggleComplete,
  onDelete,
  onAddStep,
  onToggleStep,
  onDeleteStep,
}: Props) {
  const prefs = usePrefs();
  const [titleText, setTitleText] = useState(task.title);
  const [noteText, setNoteText] = useState(task.note || '');
  const [dueDate, setDueDate] = useState(task.due_date || '');
  const [dueTime, setDueTime] = useState(task.due_time || '');
  const [stepText, setStepText] = useState('');
  const [dtPickerTab, setDtPickerTab] = useState<'date' | 'time' | null>(null);
  const [customRepeatOpen, setCustomRepeatOpen] = useState(false);
  const stepInputRef = useRef<HTMLInputElement | null>(null);
  const today = localTodayString();
  const isMyDay = task.my_day_date === today;

  useEffect(() => {
    setTitleText(task.title);
    setNoteText(task.note || '');
  }, [task.id, task.title, task.note]);

  useEffect(() => {
    setDueDate(task.due_date || '');
    setDueTime(task.due_time || '');
  }, [task.id, task.due_date, task.due_time]);

  // 切换任务/卸载时提交未保存的修改
  const pendingRef = useRef<() => void>(() => {});

  function commitPendingEdits() {
    const trimmed = titleText.trim();
    const patch: Partial<TaskItem> = {};
    if (trimmed && trimmed !== task.title) patch.title = trimmed;
    if (noteText !== (task.note || '')) patch.note = noteText;
    if (dueDate !== (task.due_date || '')) patch.due_date = dueDate || null;
    if (dueTime !== (task.due_time || '')) patch.due_time = dueTime || null;
    if (Object.keys(patch).length > 0) {
      onUpdate(task.id, patch);
    }
  }

  // 注意：必须在 effect 中更新 ref。cleanup 总是先于新 effect 执行，
  // 因此切换任务时 cleanup 拿到的仍是“上一个任务”的闭包，不会把旧标题写到新任务上。
  useEffect(() => {
    pendingRef.current = commitPendingEdits;
  });
  useEffect(() => () => pendingRef.current(), [task.id]);

  function handleClose() {
    commitPendingEdits();
    onClose();
  }

  async function submitStep() {
    const t = stepText.trim();
    if (!t) return;
    setStepText('');
    await onAddStep(task.id, t);
    stepInputRef.current?.focus();
  }

  return (
    <aside className="bg-slate-50 border-l border-slate-200 flex flex-col justify-between p-4 h-full overflow-y-auto">
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <span className="text-xs font-semibold text-slate-500">任务详情</span>
          <button type="button" onClick={handleClose} className="p-1.5 rounded-lg hover:bg-slate-200 text-slate-500">
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="bg-white rounded-2xl p-3.5 border border-slate-200 space-y-3">
          <div className="flex items-start gap-2.5">
            <button
              type="button"
              onClick={() => onToggleComplete(task.id)}
              className={`mt-0.5 w-5 h-5 rounded-full border-2 flex items-center justify-center shrink-0 transition ${
                task.is_completed ? 'bg-indigo-600 border-indigo-600 text-white' : 'border-slate-300 hover:border-indigo-500'
              }`}
            >
              {task.is_completed ? '✓' : ''}
            </button>
            <input
              type="text"
              value={titleText}
              onChange={(e) => setTitleText(e.target.value)}
              onBlur={commitPendingEdits}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                  e.preventDefault();
                  commitPendingEdits();
                  e.currentTarget.blur();
                }
              }}
              className="flex-1 text-sm font-bold text-slate-800 bg-transparent focus:outline-none min-w-0"
            />
            <button type="button" onClick={() => onUpdate(task.id, { is_important: task.is_important ? 0 : 1 })}>
              <Star className={`w-5 h-5 ${task.is_important ? 'fill-amber-400 text-amber-400' : 'text-slate-300'}`} />
            </button>
          </div>

          <div className="space-y-1.5 pt-2 border-t border-slate-100">
            {task.steps.map((s) => (
              <div key={s.id} className="flex items-center gap-2 text-xs group">
                <input
                  type="checkbox"
                  checked={Boolean(s.is_completed)}
                  onChange={(e) => onToggleStep(s.id, e.target.checked)}
                  className="accent-indigo-600 w-3.5 h-3.5 shrink-0"
                />
                <span className={`flex-1 min-w-0 break-words ${s.is_completed ? 'line-through text-slate-400' : 'text-slate-700'}`}>
                  {s.title}
                </span>
                <button
                  type="button"
                  onClick={() => onDeleteStep(s.id)}
                  title="删除步骤"
                  className="opacity-100 md:opacity-0 md:group-hover:opacity-100 p-1 text-slate-400 hover:text-rose-500 transition shrink-0"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
            <div className="flex items-center gap-1.5 pt-1 w-full min-w-0">
              <input
                ref={stepInputRef}
                type="text"
                placeholder="添加步骤"
                value={stepText}
                onChange={(e) => setStepText(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                    e.preventDefault();
                    submitStep();
                  }
                }}
                className="flex-1 w-0 min-w-0 px-2.5 py-1.5 rounded-lg bg-slate-50 border border-slate-200 text-xs placeholder:text-slate-400 focus:placeholder:text-transparent focus:outline-none focus:border-indigo-400"
              />
              <button
                type="button"
                onClick={submitStep}
                title="添加步骤"
                className="p-1.5 rounded-lg bg-indigo-50 text-indigo-600 hover:bg-indigo-100 shrink-0"
              >
                <Plus className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        </div>

        <button
          type="button"
          onClick={() => onUpdate(task.id, { my_day_date: isMyDay ? null : today })}
          className={`w-full px-3.5 py-2.5 rounded-2xl border text-xs font-semibold flex items-center justify-between transition ${
            isMyDay ? 'bg-blue-50 border-blue-200 text-blue-700' : 'bg-white border-slate-200 text-slate-600'
          }`}
        >
          <span className="flex items-center gap-2">
            <Sun className="w-4 h-4" />
            {isMyDay ? '已添加到「我的一天」' : '添加到「我的一天」'}
          </span>
          <span>{isMyDay ? '✓' : '+'}</span>
        </button>

        <div className="bg-white rounded-2xl p-3.5 border border-slate-200 space-y-2.5">
          <div className="text-xs font-semibold text-slate-500 flex items-center gap-1.5">
            <Calendar className="w-3.5 h-3.5" /> 归属清单、日期与时间
          </div>
          <select
            value={task.list_id}
            onChange={(e) => onUpdate(task.id, { list_id: e.target.value })}
            className="w-full px-2.5 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-semibold text-slate-700"
          >
            {lists.map((l) => (
              <option key={l.id} value={l.id}>
                {l.icon} {l.name}
                {l.share_enabled ? ' (共享)' : ''}
              </option>
            ))}
          </select>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => setDtPickerTab('date')}
              className="w-full min-w-0 px-2.5 py-1.5 rounded-xl bg-slate-50 hover:bg-slate-100 border border-slate-200 text-xs font-mono text-left flex items-center justify-between"
            >
              <span className={dueDate ? 'text-slate-800' : 'text-slate-400'}>{dueDate || '选择日期'}</span>
              {dueDate && (
                <span
                  role="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    setDueDate('');
                    setDueTime('');
                    onUpdate(task.id, { due_date: null, due_time: null });
                  }}
                  className="text-slate-400 hover:text-rose-500 ml-1"
                >
                  ×
                </span>
              )}
            </button>
            <button
              type="button"
              onClick={() => setDtPickerTab('time')}
              className="w-full min-w-0 px-2.5 py-1.5 rounded-xl bg-slate-50 hover:bg-slate-100 border border-slate-200 text-xs font-mono text-left flex items-center justify-between"
            >
              <span className={dueTime ? 'text-slate-800' : 'text-slate-400'}>{dueTime || '选择时间'}</span>
              {dueTime && (
                <span
                  role="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    setDueTime('');
                    onUpdate(task.id, { due_time: null });
                  }}
                  className="text-slate-400 hover:text-rose-500 ml-1"
                >
                  ×
                </span>
              )}
            </button>
          </div>
          {(() => {
            const parts = formatRecurrenceParts(task.recurrence_rule, prefs.startOfWeek);
            const isCustom = task.recurrence_rule.startsWith('custom:');
            return (
              <div className="pt-1 space-y-1">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs text-slate-500 flex items-center gap-1.5 shrink-0">
                    <Repeat className="w-3.5 h-3.5" /> 重复规则
                  </span>
                  <div className="flex items-center gap-1.5">
                    <select
                      value={isCustom ? '__custom__' : task.recurrence_rule}
                      onChange={(e) => {
                        const val = e.target.value;
                        if (val === '__custom__') {
                          setCustomRepeatOpen(true);
                        } else {
                          onUpdate(task.id, { recurrence_rule: val as RecurrenceRule });
                        }
                      }}
                      className="px-2.5 py-1 rounded-lg bg-slate-50 border border-slate-200 text-xs font-medium"
                    >
                      {(['none', 'daily', 'weekdays', 'weekly', 'monthly', 'yearly'] as const).map((key) => (
                        <option key={key} value={key}>
                          {RECURRENCE_LABELS[key]}
                        </option>
                      ))}
                      <option value="__custom__">{isCustom ? `${parts.title} (自定义)` : '自定义...'}</option>
                    </select>
                    {isCustom && (
                      <button
                        type="button"
                        onClick={() => setCustomRepeatOpen(true)}
                        className="px-2 py-1 rounded-lg bg-indigo-50 text-indigo-600 text-[11px] font-semibold hover:bg-indigo-100"
                      >
                        编辑
                      </button>
                    )}
                  </div>
                </div>
                {parts.subtitle && (
                  <div className="text-[11px] text-emerald-600 pl-5">{parts.subtitle}</div>
                )}
              </div>
            );
          })()}
        </div>

        <div className="bg-white rounded-2xl p-3.5 border border-slate-200 space-y-1.5">
          <div className="text-xs font-semibold text-slate-500">备注</div>
          <textarea
            rows={4}
            value={noteText}
            onChange={(e) => setNoteText(e.target.value)}
            onBlur={commitPendingEdits}
            placeholder="添加任务备注..."
            className="w-full text-xs text-slate-700 bg-transparent focus:outline-none resize-none"
          />
        </div>
      </div>

      <div className="pt-3 mt-4 border-t border-slate-200 flex items-center justify-between text-xs text-slate-400">
        <span>添加者：@{task.creator_username || 'me'}</span>
        <button type="button" onClick={() => onDelete(task.id)} className="text-rose-500 hover:text-rose-600 font-semibold flex items-center gap-1">
          <Trash2 className="w-3.5 h-3.5" /> 删除
        </button>
      </div>

      {dtPickerTab && (
        <DateTimePickerModal
          initialDate={dueDate || today}
          initialTime={dueTime || null}
          initialTab={dtPickerTab}
          onClose={() => setDtPickerTab(null)}
          onSave={(date, time) => {
            setDueDate(date);
            setDueTime(time || '');
            onUpdate(task.id, { due_date: date, due_time: time });
            setDtPickerTab(null);
          }}
        />
      )}

      {customRepeatOpen && (
        <CustomRecurrenceModal
          initialRule={task.recurrence_rule}
          baseDate={dueDate || today}
          onClose={() => setCustomRepeatOpen(false)}
          onConfirm={(rule) => {
            onUpdate(task.id, { recurrence_rule: rule });
            setCustomRepeatOpen(false);
          }}
        />
      )}
    </aside>
  );
}
