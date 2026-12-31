// Port of android DateTextParser.kt: detect date/time words in a task title.
export interface ParsedDateResult {
  date: string | null;
  time: string | null;
  cleanedTitle: string;
}

const WEEKDAY: Record<string, number> = { 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6, 日: 0, 天: 0 };
const CN_DIGITS: Record<string, number> = {
  零: 0, 〇: 0, 一: 1, 二: 2, 两: 2, 三: 3, 四: 4, 五: 5, 六: 6, 七: 7, 八: 8, 九: 9,
};

const p2 = (n: number) => String(n).padStart(2, '0');
const fmtDate = (d: Date) => `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}`;
const addDays = (d: Date, n: number) => {
  const r = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  r.setDate(r.getDate() + n);
  return r;
};

function parseHour(raw: string): number | null {
  if (/^\d+$/.test(raw)) return Number(raw);
  if (raw === '十') return 10;
  if (raw === '十一') return 11;
  if (raw === '十二') return 12;
  if (raw.length === 1 && raw in CN_DIGITS) return CN_DIGITS[raw];
  return null;
}

function formatTime(h: number, m: number): string | null {
  if (h < 0 || h > 23 || m < 0 || m > 59) return null;
  return `${p2(h)}:${p2(m)}`;
}

export function parseDateText(input: string, todayDate: Date = new Date()): ParsedDateResult {
  const today = new Date(todayDate.getFullYear(), todayDate.getMonth(), todayDate.getDate());
  let working = input;
  let foundDate: Date | null = null;
  let foundTime: string | null = null;

  const cut = (m: RegExpMatchArray) => {
    working = working.slice(0, m.index!) + working.slice(m.index! + m[0].length);
  };
  const remove = (re: RegExp) => {
    const m = working.match(re);
    if (m) cut(m);
  };

  let m = working.match(/(?<!\d)(20\d{2})[-/](0?[1-9]|1[0-2])[-/](0?[1-9]|[12]\d|3[01])(?!\d)/);
  if (m) {
    const d = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
    if (d.getMonth() === Number(m[2]) - 1) {
      foundDate = d;
      cut(m);
    }
  }

  if (!foundDate) {
    m = working.match(/(1[0-2]|0?[1-9])月(3[01]|[12]\d|0?[1-9])[日号]?/);
    if (m) {
      const c = new Date(today.getFullYear(), Number(m[1]) - 1, Number(m[2]));
      if (c.getMonth() === Number(m[1]) - 1) {
        foundDate = c < today ? new Date(c.getFullYear() + 1, c.getMonth(), c.getDate()) : c;
        cut(m);
      }
    }
  }

  if (!foundDate) {
    m = working.match(/下(?:周|星期|礼拜)([一二三四五六日天])/);
    if (m) {
      const dow = WEEKDAY[m[1]];
      const daysToNextMon = ((8 - today.getDay()) % 7) || 7;
      const nextMon = addDays(today, daysToNextMon);
      foundDate = addDays(nextMon, (dow + 6) % 7);
      cut(m);
    }
  }

  if (!foundDate) {
    m = working.match(/(?:这|本)(?:周|星期|礼拜)([一二三四五六日天])/);
    if (m) {
      const dow = WEEKDAY[m[1]];
      foundDate = addDays(today, (dow - today.getDay() + 7) % 7);
      cut(m);
    }
  }

  if (!foundDate) {
    if (/大后天/.test(working)) {
      remove(/大后天/);
      foundDate = addDays(today, 3);
    } else if (/后天/.test(working)) {
      remove(/后天/);
      foundDate = addDays(today, 2);
    } else if (/明晚|明天晚上/.test(working)) {
      remove(/明晚|明天晚上/);
      foundDate = addDays(today, 1);
      foundTime = foundTime ?? '20:00';
    } else if (/明早|明天早上|明天上午/.test(working)) {
      remove(/明早|明天早上|明天上午/);
      foundDate = addDays(today, 1);
      foundTime = foundTime ?? '09:00';
    } else if (/明天|明日/.test(working)) {
      remove(/明天|明日/);
      foundDate = addDays(today, 1);
    } else if (/今晚|今天晚上/.test(working)) {
      remove(/今晚|今天晚上/);
      foundDate = today;
      foundTime = foundTime ?? '20:00';
    } else if (/今早|今天早上|今天上午/.test(working)) {
      remove(/今早|今天早上|今天上午/);
      foundDate = today;
      foundTime = foundTime ?? '09:00';
    } else if (/今天|今日/.test(working)) {
      remove(/今天|今日/);
      foundDate = today;
    }
  }

  m = working.match(/(早上|上午|中午|下午|晚上|今晚|明晚)?\s*([01]?\d|2[0-3])[:：]([0-5]\d)(?!\d)/);
  if (m) {
    const period = m[1] ?? '';
    let h = Number(m[2]);
    if (['下午', '晚上', '今晚', '明晚'].includes(period) && h >= 1 && h <= 11) h += 12;
    if (period === '中午' && h >= 1 && h <= 10) h += 12;
    const f = formatTime(h, Number(m[3]));
    if (f) {
      foundTime = f;
      if (period === '今晚') foundDate = foundDate ?? today;
      if (period === '明晚') foundDate = foundDate ?? addDays(today, 1);
      if (!foundDate) foundDate = today;
      cut(m);
    }
  }

  m = working.match(/(早上|上午|中午|下午|晚上)?\s*(\d{1,2}|十二|十一|十|[一二两三四五六七八九零])点(半|([0-5]?\d)分?)?/);
  if (m) {
    const period = m[1] ?? '';
    let h = parseHour(m[2]);
    const min = m[3] === '半' ? 30 : m[4] ? Number(m[4]) : 0;
    if (h !== null) {
      if (['下午', '晚上'].includes(period) && h >= 1 && h <= 11) h += 12;
      if (period === '中午' && h >= 1 && h <= 10) h += 12;
      const f = formatTime(h, min);
      if (f) {
        foundTime = f;
        if (!foundDate) foundDate = today;
        cut(m);
      }
    }
  }

  const cleaned = working
    .replace(/\s{2,}/g, ' ')
    .replace(/^[\s,，。、\-·]+|[\s,，。、\-·]+$/g, '');

  return {
    date: foundDate ? fmtDate(foundDate) : null,
    time: foundTime,
    cleanedTitle: cleaned || input.trim(),
  };
}
