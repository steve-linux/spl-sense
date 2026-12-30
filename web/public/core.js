// Versione JavaScript dei calcoli di core/ (Kotlin): stessi filtri, costanti e finestre.
// Qui i livelli sono in dBFS; la correzione si somma solo quando si mostrano.

const FLOOR = 1e-14;
export const toDb = power => 10 * Math.log10(Math.max(power, FLOOR));
const mean = values => values.reduce((sum, v) => sum + v, 0) / values.length;
const energyMean = levels => toDb(mean(levels.map(db => 10 ** (db / 10))));

/** Trasformata bilineare di (B2 s² + B1 s + B0) / (s² + A1 s + A0). */
function biquad(b2, b1, b0, a1, a0, rate) {
  const k = 2 * rate, kk = k * k, norm = kk + a1 * k + a0;
  return {
    b0: (b2 * kk + b1 * k + b0) / norm,
    b1: (2 * b0 - 2 * b2 * kk) / norm,
    b2: (b2 * kk - b1 * k + b0) / norm,
    a1: (2 * a0 - 2 * kk) / norm,
    a2: (kk - a1 * k + a0) / norm,
    z1: 0, z2: 0,
  };
}

function magnitude(s, hz, rate) {
  const w = 2 * Math.PI * hz / rate;
  const re = (p, q, r) => p + q * Math.cos(w) + r * Math.cos(2 * w);
  const im = (q, r) => q * Math.sin(w) + r * Math.sin(2 * w);
  return Math.hypot(re(s.b0, s.b1, s.b2), im(s.b1, s.b2)) / Math.hypot(re(1, s.a1, s.a2), im(s.a1, s.a2));
}

/** Ponderazione dai poli della IEC 61672-1, 0 dB a 1 kHz. */
export class WeightingFilter {
  constructor(weighting, rate) {
    const w = [20.598997, 107.65265, 737.86223, 12194.217].map(f => 2 * Math.PI * f);
    const highPass = (p, q) => biquad(1, 0, 0, p + q, p * q, rate);
    const lowPass = p => biquad(0, 0, p * p, 2 * p, p * p, rate);
    this.rate = rate;
    this.sections = {
      Z: () => [],
      C: () => [highPass(w[0], w[0]), lowPass(w[3])],
      A: () => [highPass(w[0], w[0]), highPass(w[1], w[2]), lowPass(w[3])],
    }[weighting]();
    this.gain = 1 / this.raw(1000);
  }

  raw(hz) { return this.sections.reduce((g, s) => g * magnitude(s, hz, this.rate), 1); }

  responseDb(hz) { return 20 * Math.log10(this.raw(hz) * this.gain); }

  process(x) {
    for (const s of this.sections) {
      const y = s.b0 * x + s.z1;
      s.z1 = s.b1 * x - s.a1 * y + s.z2;
      s.z2 = s.b2 * x - s.a2 * y;
      x = y;
    }
    return x * this.gain;
  }
}

class Channel {
  constructor(weighting, rate) {
    this.filter = new WeightingFilter(weighting, rate);
    this.step = { fast: 1 - Math.exp(-1 / (0.125 * rate)), slow: 1 - Math.exp(-1 / rate) };
    this.fast = this.slow = this.sum = this.peak = 0;
    this.fastMax = this.slowMax = 0;
    this.fastMin = this.slowMin = Infinity;
    this.blockSum = 0;
  }

  warmUp(x) {
    const y = this.filter.process(x);
    this.fast += this.step.fast * (y * y - this.fast);
    this.slow = this.fast;
  }

  add(x) {
    const y = this.filter.process(x), square = y * y;
    this.fast += this.step.fast * (square - this.fast);
    this.slow += this.step.slow * (square - this.slow);
    if (this.fast > this.fastMax) this.fastMax = this.fast;
    if (this.fast < this.fastMin) this.fastMin = this.fast;
    if (this.slow > this.slowMax) this.slowMax = this.slow;
    if (this.slow < this.slowMin) this.slowMin = this.slow;
    if (square > this.peak) this.peak = square;
    this.sum += square;
    this.blockSum += square;
  }
}

export class LevelMeter {
  constructor(rate) {
    this.rate = rate;
    this.channels = { A: new Channel('A', rate), C: new Channel('C', rate), Z: new Channel('Z', rate) };
    this.warmupLeft = Math.round(rate / 2);
    this.samples = 0;
    this.sinceClip = Infinity;
    this.zeroRun = 0;
  }

  /** Livello medio del blocco per ponderazione, null finché i filtri si assestano. */
  process(block) {
    const channels = Object.values(this.channels);
    for (const c of channels) c.blockSum = 0;
    let counted = 0;
    for (const x of block) {
      const size = Math.abs(x);
      this.sinceClip = size >= 0.999 ? 0 : this.sinceClip + 1;
      this.zeroRun = size === 0 ? this.zeroRun + 1 : 0;
      if (this.warmupLeft > 0) {
        this.warmupLeft--;
        for (const c of channels) c.warmUp(x);
        continue;
      }
      for (const c of channels) c.add(x);
      counted++;
    }
    this.samples += counted;
    if (counted < block.length) return null;
    const { A, C, Z } = this.channels;
    return { A: toDb(A.blockSum / counted), C: toDb(C.blockSum / counted), Z: toDb(Z.blockSum / counted) };
  }

  snapshot(weighting, speed) {
    if (!this.samples) return null;
    const c = this.channels[weighting];
    return {
      seconds: this.samples / this.rate,
      level: toDb(c[speed]),
      min: toDb(c[speed + 'Min']),
      max: toDb(c[speed + 'Max']),
      leq: toDb(c.sum / this.samples),
      peakC: toDb(this.channels.C.peak),
      clipping: this.sinceClip < this.rate,
    };
  }

  /** Arrivano solo zeri: il microfono è bloccato. */
  get muted() { return this.zeroRun >= this.rate / 2; }
}

const SIZE = 16384;
export const LABELS = ['31,5', '40', '50', '63', '80', '100', '125', '160', '200', '250', '315', '400', '500', '630',
  '800', '1k', '1,25k', '1,6k', '2k', '2,5k', '3,15k', '4k', '5k', '6,3k', '8k', '10k', '12,5k', '16k'];
const CENTERS = LABELS.map((_, i) => 1000 * 2 ** ((i - 15) / 3));

/** Terzi d'ottava da una FFT con finestra di Hann e sovrapposizione del 50 %. */
export class SpectrumAnalyzer {
  constructor(rate) {
    this.binWidth = rate / SIZE;
    this.window = Float64Array.from({ length: SIZE }, (_, i) => 0.5 - 0.5 * Math.cos(2 * Math.PI * i / SIZE));
    this.scale = 2 / (SIZE * this.window.reduce((sum, w) => sum + w * w, 0));
    this.buffer = new Float32Array(SIZE);
    this.filled = 0;
  }

  /** L'ultimo spettro completato da questo blocco, o null. */
  process(block) {
    let frame = null;
    for (const x of block) {
      this.buffer[this.filled++] = x;
      if (this.filled === SIZE) {
        frame = this.analyze();
        this.buffer.copyWithin(0, SIZE / 2);
        this.filled = SIZE / 2;
      }
    }
    return frame;
  }

  analyze() {
    const re = this.window.map((w, i) => w * this.buffer[i]);
    const im = new Float64Array(SIZE);
    fft(re, im);
    const power = re.subarray(0, SIZE / 2).map((r, i) => (r * r + im[i] * im[i]) * this.scale);
    const edge = 2 ** (1 / 6);
    let peak = Math.max(1, Math.floor(20 / this.binWidth));
    for (let i = peak; i < power.length - 1; i++) if (power[i] > power[peak]) peak = i;
    const [left, mid, right] = [-1, 0, 1].map(d => Math.log10(power[peak + d] + 1e-20));
    const curvature = left - 2 * mid + right;
    const shift = curvature === 0 ? 0 : Math.max(-0.5, Math.min(0.5, 0.5 * (left - right) / curvature));
    return {
      bands: CENTERS.map(f => toDb(sumBetween(power, f / edge / this.binWidth, f * edge / this.binWidth))),
      dominantHz: (peak + shift) * this.binWidth,
    };
  }
}

function sumBetween(power, low, high) {
  let sum = 0;
  for (let bin = Math.floor(low); bin <= Math.min(Math.floor(high) + 1, power.length - 1); bin++) {
    const overlap = Math.min(high, bin + 0.5) - Math.max(low, bin - 0.5);
    if (overlap > 0) sum += power[bin] * overlap;
  }
  return sum;
}

function fft(re, im) {
  const n = re.length;
  for (let i = 1, j = 0; i < n; i++) {
    let bit = n >> 1;
    for (; j & bit; bit >>= 1) j ^= bit;
    j |= bit;
    if (i < j) {
      [re[i], re[j]] = [re[j], re[i]];
      [im[i], im[j]] = [im[j], im[i]];
    }
  }
  for (let length = 2; length <= n; length *= 2) {
    const half = length / 2;
    for (let k = 0; k < half; k++) {
      const cos = Math.cos(-2 * Math.PI * k / length), sin = Math.sin(-2 * Math.PI * k / length);
      for (let p = k; p < n; p += length) {
        const q = p + half;
        const tr = re[q] * cos - im[q] * sin, ti = re[q] * sin + im[q] * cos;
        re[q] = re[p] - tr; im[q] = im[p] - ti;
        re[p] += tr; im[p] += ti;
      }
    }
  }
}

/** Media in energia e scarto tipo dei blocchi letti durante la calibrazione. */
export function reading(levels) {
  const average = mean(levels);
  return { level: energyMean(levels), spread: Math.sqrt(mean(levels.map(v => (v - average) ** 2))) };
}

/**
 * Con un suono costante, di quanto cambia il livello tra il primo e l'ultimo quinto della prova,
 * e quanto oscillano le medie dei dieci tratti in cui è divisa.
 */
export function stability(levels) {
  const part = (from, to) => energyMean(levels.slice(Math.floor(from * levels.length), Math.floor(to * levels.length)));
  const tenths = Array.from({ length: 10 }, (_, i) => part(i / 10, (i + 1) / 10));
  const drift = part(0.8, 1) - part(0, 0.2);
  const range = Math.max(...tenths) - Math.min(...tenths);
  return { drift, range, stable: Math.abs(drift) <= 1 && range <= 1.5 };
}

/**
 * Confronta i due punti di taratura più distanti. Se il telefono comprime il suono, la sua
 * differenza è minore di quella del fonometro. Null se i punti distano meno di 10 dB.
 */
export function linearity(points) {
  if (points.length < 2) return null;
  const sorted = [...points].sort((a, b) => a.reference - b.reference);
  const low = sorted[0], high = sorted[sorted.length - 1];
  const expected = high.reference - low.reference;
  if (expected < 10) return null;
  const measured = high.level - low.level;
  return { expected, measured, linear: Math.abs(measured - expected) <= 2 };
}
