let cachedAudioCtx: AudioContext | null = null;
let cachedBuffer: AudioBuffer | null = null;
let loadingPromise: Promise<AudioBuffer | null> | null = null;

function getAudioContext(): AudioContext | null {
  if (typeof window === 'undefined') return null;
  const Ctx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!Ctx) return null;
  if (!cachedAudioCtx) {
    try {
      cachedAudioCtx = new Ctx();
    } catch {
      return null;
    }
  }
  return cachedAudioCtx;
}

function loadChimeBuffer(ctx: AudioContext): Promise<AudioBuffer | null> {
  if (cachedBuffer) return Promise.resolve(cachedBuffer);
  if (!loadingPromise) {
    loadingPromise = fetch('/sounds/task_complete.wav')
      .then((res) => (res.ok ? res.arrayBuffer() : Promise.reject(new Error('missing'))))
      .then((ab) => ctx.decodeAudioData(ab))
      .then((buf) => {
        cachedBuffer = buf;
        return buf;
      })
      .catch(() => null);
  }
  return loadingPromise;
}

function playSynthFallback(ctx: AudioContext) {
  const now = ctx.currentTime;
  const notes: Array<[number, number, number, number]> = [
    [0.0, 783.99, 0.22, 0.24],
    [0.068, 1174.66, 0.25, 0.3],
  ];
  for (const [offset, freq, peak, dur] of notes) {
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(freq, now + offset);
    gain.gain.setValueAtTime(0.0001, now + offset);
    gain.gain.exponentialRampToValueAtTime(peak, now + offset + 0.01);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + offset + dur);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now + offset);
    osc.stop(now + offset + dur + 0.02);
  }
}

/**
 * Plays a crisp, Microsoft To Do style two-tone completion chime.
 * Triggered only when marking a task or subtask as completed.
 */
export function playTaskCompleteSound(): void {
  const ctx = getAudioContext();
  if (!ctx) return;
  if (ctx.state === 'suspended') {
    ctx.resume().catch(() => {});
  }
  if (cachedBuffer) {
    try {
      const src = ctx.createBufferSource();
      src.buffer = cachedBuffer;
      const gain = ctx.createGain();
      gain.gain.value = 0.72;
      src.connect(gain);
      gain.connect(ctx.destination);
      src.start();
      return;
    } catch {
      // fall through
    }
  }
  // Play immediately with Web Audio synth while warming the WAV buffer for subsequent clicks
  try {
    playSynthFallback(ctx);
  } catch {
    // ignore
  }
  loadChimeBuffer(ctx).catch(() => {});
}
