import { useEffect, useState } from 'react';

export type StartOfWeek =
  | 'system'
  | 'sunday'
  | 'monday'
  | 'tuesday'
  | 'wednesday'
  | 'thursday'
  | 'friday'
  | 'saturday';

export const START_OF_WEEK_OPTIONS: Array<[StartOfWeek, string]> = [
  ['system', '系统默认'],
  ['sunday', '周日'],
  ['monday', '周一'],
  ['tuesday', '星期二'],
  ['wednesday', '星期三'],
  ['thursday', '星期四'],
  ['friday', '星期五'],
  ['saturday', '周六'],
];

export interface GeneralPrefs {
  addTaskAtTop: boolean;
  moveStarredToTop: boolean;
  playSoundOnComplete: boolean;
  confirmBeforeDelete: boolean;
  showDueTodayInMyDay: boolean;
  detectDateInTitle: boolean;
  removeDateFromTitle: boolean;
  startOfWeek: StartOfWeek;
}

const DEFAULTS: GeneralPrefs = {
  addTaskAtTop: true,
  moveStarredToTop: true,
  playSoundOnComplete: true,
  confirmBeforeDelete: true,
  showDueTodayInMyDay: true,
  detectDateInTitle: true,
  removeDateFromTitle: false,
  startOfWeek: 'system',
};

const KEY = 'ctd_general_prefs';
const EVT = 'ctd-prefs-changed';

export function getPrefs(): GeneralPrefs {
  try {
    return { ...DEFAULTS, ...(JSON.parse(localStorage.getItem(KEY) || '{}') as Partial<GeneralPrefs>) };
  } catch {
    return { ...DEFAULTS };
  }
}

export function setPref<K extends keyof GeneralPrefs>(k: K, v: GeneralPrefs[K]) {
  localStorage.setItem(KEY, JSON.stringify({ ...getPrefs(), [k]: v }));
  window.dispatchEvent(new Event(EVT));
}

export function usePrefs(): GeneralPrefs {
  const [p, setP] = useState(getPrefs);
  useEffect(() => {
    const h = () => setP(getPrefs());
    window.addEventListener(EVT, h);
    return () => window.removeEventListener(EVT, h);
  }, []);
  return p;
}

/** 0 = Sunday, 1 = Monday, ..., 6 = Saturday */
export function weekStartDay(p: StartOfWeek): number {
  switch (p) {
    case 'sunday': return 0;
    case 'monday': return 1;
    case 'tuesday': return 2;
    case 'wednesday': return 3;
    case 'thursday': return 4;
    case 'friday': return 5;
    case 'saturday': return 6;
    default: {
      try {
        const loc = new Intl.Locale(navigator.language) as Intl.Locale & { weekInfo?: { firstDay: number } };
        const first = loc.weekInfo?.firstDay;
        if (typeof first === 'number' && first >= 1 && first <= 7) {
          return first === 7 ? 0 : first;
        }
        return 1;
      } catch {
        return 1;
      }
    }
  }
}

const WEEKDAY_SINGLE = ['日', '一', '二', '三', '四', '五', '六'];

export function orderedWeekdayHeaders(p: StartOfWeek): string[] {
  const start = weekStartDay(p);
  return Array.from({ length: 7 }, (_, i) => WEEKDAY_SINGLE[(start + i) % 7]);
}

// ---- per-list sort ----
export type SortKey = 'importance' | 'due' | 'myday' | 'alpha' | 'created';
export interface SortPref {
  key: SortKey;
  asc: boolean;
}
export const SORT_LABELS: Record<SortKey, string> = {
  importance: '重要性',
  due: '到期日期',
  myday: '已添加到“我的一天”',
  alpha: '字母顺序',
  created: '创建日期',
};

export function getSort(listKey: string): SortPref | null {
  try {
    const raw = localStorage.getItem(`ctd_sort_${listKey}`);
    return raw ? (JSON.parse(raw) as SortPref) : null;
  } catch {
    return null;
  }
}
export function setSort(listKey: string, s: SortPref | null) {
  if (s) localStorage.setItem(`ctd_sort_${listKey}`, JSON.stringify(s));
  else localStorage.removeItem(`ctd_sort_${listKey}`);
  window.dispatchEvent(new Event(EVT));
}
