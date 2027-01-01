import { X } from 'lucide-react';
import { START_OF_WEEK_OPTIONS, setPref, usePrefs, type GeneralPrefs, type StartOfWeek } from '../utils/prefs.ts';

type ThemeMode = 'system' | 'light' | 'dark';

interface Props {
  onClose: () => void;
  themeMode: ThemeMode;
  setThemeMode: (m: ThemeMode) => void;
  fontSize: number;
  setFontSize: (n: number) => void;
}

function Switch({ on, disabled, onChange }: { on: boolean; disabled?: boolean; onChange: (v: boolean) => void }) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={() => onChange(!on)}
      className={`w-11 h-6 rounded-full relative shrink-0 transition ${on ? 'bg-indigo-600' : 'bg-slate-300'} ${
        disabled ? 'opacity-40' : ''
      }`}
    >
      <span
        className={`absolute top-0.5 w-5 h-5 rounded-full bg-white shadow transition-all ${on ? 'left-[22px]' : 'left-0.5'}`}
      />
    </button>
  );
}

function Seg<T extends string | number>({
  value,
  options,
  onChange,
}: {
  value: T;
  options: Array<[T, string]>;
  onChange: (v: T) => void;
}) {
  return (
    <div className="flex gap-1.5">
      {options.map(([v, label]) => (
        <button
          key={String(v)}
          type="button"
          onClick={() => onChange(v)}
          className={`flex-1 py-1.5 rounded-xl text-xs font-semibold transition ${
            value === v ? 'bg-indigo-600 text-white' : 'bg-slate-100 text-slate-600'
          }`}
        >
          {label}
        </button>
      ))}
    </div>
  );
}

export function SettingsModal({ onClose, themeMode, setThemeMode, fontSize, setFontSize }: Props) {
  const p = usePrefs();
  const toggles: Array<[keyof GeneralPrefs, string, string?]> = [
    ['addTaskAtTop', '在顶部添加新任务'],
    ['moveStarredToTop', '将带有星标的任务移至顶部'],
    ['playSoundOnComplete', '播放完成提示音'],
    ['confirmBeforeDelete', '在删除前确认'],
    ['showDueTodayInMyDay', '在“我的一天”中显示“今天截止”的任务'],
    ['detectDateInTitle', '识别任务标题中的日期和时间'],
  ];
  const card = 'rounded-2xl bg-white border border-slate-200 overflow-hidden';
  const rowCls = 'flex items-center justify-between gap-3 px-4 py-3 text-sm text-slate-800';
  return (
    <div className="fixed inset-0 z-[70] flex items-end sm:items-center justify-center">
      <div className="absolute inset-0 bg-black/40" onClick={onClose} />
      <div className="relative w-full sm:w-[420px] max-h-[90vh] overflow-y-auto bg-slate-50 rounded-t-3xl sm:rounded-3xl shadow-2xl p-4 space-y-4">
        <div className="flex items-center">
          <h3 className="flex-1 text-lg font-bold text-slate-800">设置</h3>
          <button onClick={onClose} className="p-1.5 rounded-full hover:bg-slate-200">
            <X className="w-5 h-5 text-slate-500" />
          </button>
        </div>

        <section className="space-y-1.5">
          <div className="px-1 text-xs font-semibold text-indigo-600">常规</div>
          <div className={`${card} divide-y divide-slate-100`}>
            {toggles.map(([k, label]) => (
              <div key={k} className={rowCls}>
                <span>{label}</span>
                <Switch on={p[k] as boolean} onChange={(v) => setPref(k, v as never)} />
              </div>
            ))}
            <div className={rowCls}>
              <span className={p.detectDateInTitle ? '' : 'text-slate-400'}>识别后从任务标题中删除日期和时间</span>
              <Switch
                on={p.removeDateFromTitle}
                disabled={!p.detectDateInTitle}
                onChange={(v) => setPref('removeDateFromTitle', v)}
              />
            </div>
            <div className="px-4 py-3 flex items-center justify-between gap-3">
              <div className="text-sm text-slate-800">一周的开始</div>
              <select
                value={p.startOfWeek}
                onChange={(e) => setPref('startOfWeek', e.target.value as StartOfWeek)}
                className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-sm text-slate-800 outline-none focus:border-indigo-500"
              >
                {START_OF_WEEK_OPTIONS.map(([val, label]) => (
                  <option key={val} value={val}>
                    {label}
                  </option>
                ))}
              </select>
            </div>
          </div>
        </section>

        <section className="space-y-1.5">
          <div className="px-1 text-xs font-semibold text-indigo-600">外观与主题</div>
          <div className={`${card} px-4 py-3 space-y-3`}>
            <Seg<ThemeMode>
              value={themeMode}
              options={[
                ['system', '跟随系统'],
                ['light', '浅色'],
                ['dark', '深色'],
              ]}
              onChange={setThemeMode}
            />
            <div className="text-sm text-slate-800">字体大小</div>
            <Seg<number>
              value={fontSize}
              options={[
                [15, '小'],
                [17, '中'],
                [19, '大'],
                [21, '特大'],
              ]}
              onChange={setFontSize}
            />
          </div>
        </section>
      </div>
    </div>
  );
}
