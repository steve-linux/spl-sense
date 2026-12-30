import assert from 'node:assert/strict';
import test from 'node:test';
import { LABELS, LevelMeter, SpectrumAnalyzer, WeightingFilter, linearity, reading, stability } from '../public/core.js';

const RATE = 48000;
const sine = (hz, dbfs, seconds) => Float32Array.from({ length: seconds * RATE },
  (_, i) => Math.SQRT2 * 10 ** (dbfs / 20) * Math.sin(2 * Math.PI * hz * i / RATE));
const near = (actual, expected, tolerance) =>
  assert.ok(Math.abs(actual - expected) <= tolerance, `${actual} invece di ${expected}`);
const feed = (target, samples) => {
  let last = null;
  for (let i = 0; i < samples.length; i += 2048) last = target.process(samples.subarray(i, i + 2048)) ?? last;
  return last;
};

test('A e C restano nelle tolleranze di classe 1', () => {
  const table = [[31.5, -39.4, -3, 1.5, 1.5], [63, -26.2, -0.8, 1, 1], [125, -16.1, -0.2, 1, 1], [250, -8.6, 0, 1, 1],
    [500, -3.2, 0, 1, 1], [1000, 0, 0, 0.7, 0.7], [2000, 1.2, -0.2, 1, 1], [4000, 1, -0.8, 1, 1],
    [8000, -1.1, -3, 1.5, 2.5], [16000, -6.6, -8.5, 2.5, 16]];
  for (const rate of [44100, 48000]) for (const [hz, a, c, up, down] of table) {
    for (const [weighting, target] of [['A', a], ['C', c]]) {
      const error = new WeightingFilter(weighting, rate).responseDb(hz) - target;
      assert.ok(error <= up && error >= -down, `${weighting} ${hz} Hz ${rate}: ${error}`);
    }
  }
});

test('un tono a 1 kHz dà lo stesso livello con A, C e Z', () => {
  const meter = new LevelMeter(RATE);
  feed(meter, sine(1000, -36, 3));
  for (const w of ['A', 'C', 'Z']) {
    near(meter.snapshot(w, 'fast').leq, -36, 0.05);
    near(meter.snapshot(w, 'fast').level, -36, 0.1);
  }
  near(meter.snapshot('A', 'fast').peakC, -33, 0.1);
});

test('A attenua i bassi anche sul segnale', () => {
  const meter = new LevelMeter(RATE);
  feed(meter, sine(125, -30, 3));
  near(meter.snapshot('A', 'fast').leq, -46.1, 0.3);
  near(meter.snapshot('Z', 'fast').leq, -30, 0.05);
});

test('Fast e Slow calano con la loro costante di tempo', () => {
  const meter = new LevelMeter(RATE);
  feed(meter, sine(1000, -20, 5.5));
  feed(meter, new Float32Array(RATE / 2));
  near(meter.snapshot('Z', 'fast').level, -20 - 4.343 * 4, 0.2);
  near(meter.snapshot('Z', 'slow').level, -20 - 4.343 * 0.5, 0.2);
  assert.ok(meter.muted);
});

test('Leq fa la media in energia', () => {
  const meter = new LevelMeter(RATE);
  feed(meter, sine(1000, -60, 10.5));
  feed(meter, sine(1000, -30, 10));
  const s = meter.snapshot('Z', 'fast');
  near(s.seconds, 20, 0.05);
  near(s.leq, -33, 0.1);
  near(s.min, -60, 0.2);
  near(s.max, -30, 0.2);
});

test('segnala la saturazione', () => {
  const meter = new LevelMeter(RATE);
  feed(meter, sine(1000, -1, 1).map(x => Math.max(-1, Math.min(1, x))));
  assert.ok(meter.snapshot('A', 'fast').clipping);
});

test('lo spettro trova banda, livello e frequenza', () => {
  for (const [hz, label] of [[1000, '1k'], [125, '125'], [8000, '8k']]) {
    const frame = feed(new SpectrumAnalyzer(RATE), sine(hz, -30, 1));
    const top = frame.bands.indexOf(Math.max(...frame.bands));
    assert.equal(LABELS[top], label);
    near(frame.bands[top], -30, 0.2);
    near(frame.dominantHz, hz, 0.5);
  }
});

test('calibrazione, stabilità e linearità', () => {
  near(reading([-40, -40, -40]).level, -40, 1e-9);
  assert.ok(reading([-40, -36, -44]).spread > 1);
  assert.ok(stability(Array(300).fill(-40)).stable);
  // Riduzione del rumore: un suono costante che sparisce poco per volta.
  assert.equal(stability(Array.from({ length: 300 }, (_, i) => -40 - i / 50)).stable, false);
  assert.equal(linearity([{ reference: 60, level: -60 }, { reference: 65, level: -55 }]), null);
  assert.ok(linearity([{ reference: 60, level: -60 }, { reference: 80, level: -39.5 }]).linear);
  assert.equal(linearity([{ reference: 60, level: -60 }, { reference: 80, level: -50 }]).linear, false);
});
