import { LABELS, LevelMeter, SpectrumAnalyzer, linearity, reading, stability } from './core.js';

// Apple non dichiara la sensibilità del microfono: 120 dB a fondo scala è una stima di partenza.
const DEFAULT_OFFSET = 120;
const STABILITY_SECONDS = 30;
const CALIBRATION_SECONDS = 5;

const $ = id => document.getElementById(id);
const number = db => db.toLocaleString('it-IT', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const signed = db => (Math.abs(db) < 0.05 ? '' : db > 0 ? '+' : '−') + number(Math.abs(db));
const chosen = name => document.querySelector(`input[name=${name}]:checked`).value;

let audio = null;      // Misura in corso.
let capture = null;    // Prova o calibrazione in corso.
let proposed = null;   // Correzione misurata e non ancora applicata.
let microphone = '';
let offset = DEFAULT_OFFSET;
let calibrated = false;
let bands = null;
let dominantHz = 0;
let selected = -1;
const points = [];     // Letture con il fonometro: dBFS non corretti.
const results = { settings: null, stability: [], notes: [] };

// --- Correzione salvata, una per microfono -------------------------------------------

const storageKey = () => 'offset:' + microphone;

function loadOffset() {
  let saved = null;
  try { saved = localStorage.getItem(storageKey()); } catch { /* Archivio non disponibile. */ }
  calibrated = saved !== null && Number.isFinite(Number(saved));
  offset = calibrated ? Number(saved) : DEFAULT_OFFSET;
  showCalibration();
}

function saveOffset(value) {
  try {
    if (value === null) localStorage.removeItem(storageKey());
    else localStorage.setItem(storageKey(), String(value));
  } catch {
    results.notes.push('correzione non salvata: archivio non disponibile');
  }
  calibrated = value !== null;
  offset = value ?? DEFAULT_OFFSET;
  showCalibration();
}

function showCalibration() {
  $('state').textContent = calibrated ? `corretto di ${signed(offset - DEFAULT_OFFSET)} dB` : 'non calibrato';
  $('reset').hidden = !calibrated;
}

// --- Microfono -----------------------------------------------------------------------

function notice(text, alert = false) {
  if ($('notice').textContent !== text) $('notice').textContent = text;
  $('notice').toggleAttribute('data-alert', alert);
}

const ERRORS = {
  NotAllowedError: 'Il microfono non è consentito. In Safari tocca il menu accanto all\'indirizzo, apri le impostazioni del sito e consenti il microfono.',
  NotFoundError: 'Non trovo nessun microfono.',
  NotReadableError: 'Il microfono è occupato da un\'altra app. Chiudila e riprova.',
};

async function start() {
  $('toggle').disabled = true;
  const session = { stream: null, context: null, node: null, lock: null };
  try {
    if (!navigator.mediaDevices || !window.AudioWorkletNode) throw new Error('questo browser è troppo vecchio');
    // Va creato subito dopo il tocco, altrimenti Safari lo lascia fermo.
    session.context = new AudioContext();
    const resumed = session.context.resume();
    session.stream = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false, channelCount: 1 },
    });
    await resumed;
    await session.context.audioWorklet.addModule('capture.js');
    const track = session.stream.getAudioTracks()[0];
    const rate = session.context.sampleRate;
    session.meter = new LevelMeter(rate);
    session.analyzer = new SpectrumAnalyzer(rate);
    session.node = new AudioWorkletNode(session.context, 'capture', { numberOfInputs: 1, numberOfOutputs: 1 });
    session.node.port.onmessage = event => { if (audio === session) receive(event.data); };
    session.context.createMediaStreamSource(session.stream).connect(session.node);
    session.node.connect(session.context.destination);

    track.addEventListener('ended', () => interrupt(session, 'Il microfono si è scollegato o è passato a un\'altra app.'));
    track.addEventListener('mute', () => interrupt(session, 'Il telefono ha sospeso il microfono.'));
    session.context.addEventListener('statechange', () => {
      if (session.context.state !== 'running') interrupt(session, 'Il telefono ha sospeso l\'audio.');
    });

    microphone = track.label || 'microfono';
    results.settings = { ...track.getSettings(), contextRate: rate };
    delete results.settings.deviceId;
    delete results.settings.groupId;
    results.supported = ['echoCancellation', 'noiseSuppression', 'autoGainControl']
      .filter(name => navigator.mediaDevices.getSupportedConstraints()[name]);
    loadOffset();
    audio = session;
    $('toggle').textContent = 'Ferma';
    $('stability').disabled = $('calibrate').disabled = false;
    notice('Misura in corso.');
    keepAwake(session);
    showReport();
  } catch (error) {
    release(session);
    notice(ERRORS[error.name] ?? `La misura non parte: ${error.message}.`, true);
  } finally {
    $('toggle').disabled = false;
  }
}

async function keepAwake(session) {
  try {
    const lock = await navigator.wakeLock.request('screen');
    if (audio === session) session.lock = lock; else lock.release();
  } catch {
    if (audio === session) results.notes.push('schermo non mantenuto acceso');
  }
}

function release(session) {
  session.stream?.getTracks().forEach(track => track.stop());
  session.lock?.release().catch(() => {});
  if (session.context && session.context.state !== 'closed') session.context.close().catch(() => {});
}

function stop(message, alert = false) {
  const session = audio;
  if (!session) return;
  render();
  audio = null;
  release(session);
  if (capture) {
    capture.output.textContent = 'Prova interrotta. Riavvia la misura e ripetila.';
    capture = null;
  }
  $('toggle').textContent = 'Avvia';
  $('stability').disabled = $('calibrate').disabled = true;
  notice(message, alert);
  showReport();
}

function interrupt(session, reason) {
  if (audio !== session) return;
  results.notes.push('interruzione: ' + reason);
  stop(reason + ' La misura si è fermata: i valori sono quelli raccolti fino a qui.', true);
}

document.addEventListener('visibilitychange', () => {
  if (document.hidden && audio) interrupt(audio, 'Hai lasciato la pagina.');
});

function receive(block) {
  const levels = audio.meter.process(block);
  const frame = audio.analyzer.process(block);
  if (frame) {
    bands = frame.bands;
    dominantHz = frame.dominantHz;
    drawSpectrum();
  }
  if (capture && levels) {
    capture.levels.push(levels[capture.weighting]);
    capture.samples += block.length;
    const left = Math.ceil(capture.seconds - capture.samples / audio.meter.rate);
    if (left > 0) capture.output.textContent = `Ancora ${left} s, non toccare nulla.`;
    else {
      const finished = capture;
      capture = null;
      $('stability').disabled = $('calibrate').disabled = false;
      finished.done(finished.levels);
      showReport();
    }
  }
}

// --- Prove ---------------------------------------------------------------------------

function begin(seconds, output, done) {
  capture = { seconds, output, done, weighting: chosen('weighting'), levels: [], samples: 0 };
  $('stability').disabled = $('calibrate').disabled = true;
}

$('stability').addEventListener('click', () => begin(STABILITY_SECONDS, $('stabilityResult'), levels => {
  const r = stability(levels);
  results.stability.push(r);
  $('stabilityResult').textContent = r.stable
    ? `Stabile: dall'inizio alla fine è cambiato di ${signed(r.drift)} dB.`
    : `Non stabile: dall'inizio alla fine è cambiato di ${signed(r.drift)} dB, con oscillazioni di ${number(r.range)} dB. Se il rumore era costante, il telefono sta modificando il suono.`;
}));

$('calibrate').addEventListener('click', () => {
  const text = $('reference').value.trim().replace(',', '.');
  const reference = Number(text);
  if (!text || !(reference >= 20 && reference <= 140)) {
    $('calibrationResult').textContent = 'Scrivi il valore del fonometro, tra 20 e 140 dB.';
    return;
  }
  $('apply').hidden = true;
  proposed = null;
  const weighting = chosen('weighting');
  begin(CALIBRATION_SECONDS, $('calibrationResult'), levels => {
    const r = reading(levels);
    const shown = r.level + offset;
    if (r.spread > 1) {
      $('calibrationResult').textContent = `Il suono non era costante (variazione di ${number(r.spread)} dB). Ripeti con un rumore più stabile.`;
      return;
    }
    points.push({ reference, level: r.level, weighting });
    proposed = reference - r.level;
    $('calibrationResult').textContent = `Il telefono legge ${number(shown)} dB${weighting}, il fonometro ${number(reference)}: differenza ${signed(reference - shown)} dB.`;
    $('apply').hidden = false;
    // Punti con ponderazioni diverse non si possono confrontare.
    const same = points.filter(p => p.weighting === weighting);
    const l = linearity(same);
    $('linearityResult').textContent = l === null ? ''
      : l.linear
        ? `Il telefono segue il fonometro: ${number(l.measured)} dB di aumento contro ${number(l.expected)}.`
        : `Il telefono non segue il fonometro: ${number(l.measured)} dB di aumento contro ${number(l.expected)}. La calibrazione vale solo vicino al livello usato.`;
  });
});

$('apply').addEventListener('click', () => {
  saveOffset(proposed);
  $('apply').hidden = true;
  $('calibrationResult').textContent = 'Correzione applicata e salvata in questo browser.';
  drawSpectrum();
  render();
  showReport();
});

$('reset').addEventListener('click', () => {
  saveOffset(null);
  $('calibrationResult').textContent = 'Correzione tolta.';
  drawSpectrum();
  render();
  showReport();
});

// --- Schermo -------------------------------------------------------------------------

function render() {
  if (!audio) return;
  const weighting = chosen('weighting');
  const s = audio.meter.snapshot(weighting, chosen('speed'));
  if (audio.meter.muted) notice('Dal microfono arriva solo silenzio digitale: è bloccato.', true);
  else if (s?.clipping) notice('Suono troppo forte: il microfono satura e il valore è troppo basso.', true);
  else notice('Misura in corso.');
  if (!s) return;
  const level = s.level + offset;
  $('level').textContent = number(level);
  document.querySelector('.meter').dataset.zone = level < 70 ? 'low' : level < 85 ? 'amber' : 'red';
  $('leq').textContent = number(s.leq + offset);
  $('min').textContent = number(s.min + offset);
  $('max').textContent = number(s.max + offset);
  $('peak').textContent = number(s.peakC + offset);
  const seconds = Math.floor(s.seconds);
  $('time').textContent = `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
}
setInterval(render, 125);

const canvas = $('spectrum');
const LOW = 0, HIGH = 120, LEFT = 32, BOTTOM = 24, TOP = 8;

function drawSpectrum() {
  const width = canvas.clientWidth, height = canvas.clientHeight, scale = window.devicePixelRatio || 1;
  if (canvas.width !== Math.round(width * scale)) canvas.width = Math.round(width * scale);
  if (canvas.height !== Math.round(height * scale)) canvas.height = Math.round(height * scale);
  const g = canvas.getContext('2d');
  g.setTransform(scale, 0, 0, scale, 0, 0);
  g.clearRect(0, 0, width, height);
  const base = height - BOTTOM;
  const y = db => base - (Math.max(LOW, Math.min(HIGH, db)) - LOW) / (HIGH - LOW) * (base - TOP);
  g.font = '13px Barlow, sans-serif';
  g.textBaseline = 'middle';
  g.textAlign = 'right';
  for (let db = LOW; db <= HIGH; db += 30) {
    g.fillStyle = '#1d3157';
    g.fillRect(LEFT, y(db), width - LEFT, 1);
    g.fillStyle = '#a8bad6';
    g.fillText(String(db), LEFT - 6, y(db));
  }
  const step = (width - LEFT) / LABELS.length;
  g.textAlign = 'center';
  LABELS.forEach((label, i) => {
    const x = LEFT + i * step;
    if (['63', '250', '1k', '4k', '16k'].includes(label)) {
      g.fillStyle = '#a8bad6';
      g.fillText(label, Math.min(x + step / 2, width - 12), height - 9);
    }
    if (!bands) return;
    const top = y(bands[i] + offset);
    if (base - top < 1) return;
    g.fillStyle = i === selected ? '#ffffff' : '#02cdfa';
    g.beginPath();
    g.roundRect(x + 1, top, step - 2, base - top, [Math.min(3, base - top), Math.min(3, base - top), 0, 0]);
    g.fill();
  });
  if (bands) {
    $('band').textContent = selected >= 0
      ? `${LABELS[selected]} Hz: ${number(bands[selected] + offset)} dBZ`
      : `Frequenza dominante: ${Math.round(dominantHz).toLocaleString('it-IT')} Hz`;
  }
}

canvas.addEventListener('click', event => {
  const x = event.clientX - canvas.getBoundingClientRect().left - LEFT;
  const index = Math.floor(x / (canvas.clientWidth - LEFT) * LABELS.length);
  selected = index < 0 || index === selected ? -1 : Math.min(index, LABELS.length - 1);
  drawSpectrum();
});
window.addEventListener('resize', drawSpectrum);

function showUnits() {
  const unit = 'dB' + chosen('weighting');
  $('unit').textContent = $('referenceUnit').textContent = unit;
  render();
}
document.querySelectorAll('input[type=radio]').forEach(input => input.addEventListener('change', showUnits));

function showReport() {
  const lines = ['SPL Sense, prova web', navigator.userAgent];
  const s = results.settings;
  if (s) {
    lines.push('Microfono: ' + microphone, 'Impostazioni: ' + JSON.stringify(s),
      'Regolazioni riconosciute dal browser: ' + (results.supported.join(', ') || 'nessuna'));
  } else lines.push('Nessuna misura ancora.');
  results.stability.forEach(r => lines.push(`Stabilità 30 s: ${r.stable ? 'sì' : 'no'}, deriva ${signed(r.drift)} dB, oscillazione ${number(r.range)} dB`));
  points.forEach(p => lines.push(`Fonometro ${number(p.reference)} dB${p.weighting}, telefono ${number(p.level)} dBFS`));
  if ($('linearityResult').textContent) lines.push($('linearityResult').textContent);
  if (calibrated) lines.push(`Correzione: ${signed(offset - DEFAULT_OFFSET)} dB`);
  [...new Set(results.notes)].forEach(note => lines.push('Nota: ' + note));
  $('report').textContent = lines.join('\n');
}

$('copy').addEventListener('click', async () => {
  try {
    await navigator.clipboard.writeText($('report').textContent);
    $('copy').textContent = 'Copiato';
  } catch {
    getSelection().selectAllChildren($('report'));
    $('copy').textContent = 'Testo selezionato: copialo';
  }
  setTimeout(() => { $('copy').textContent = 'Copia i risultati'; }, 2500);
});

$('toggle').addEventListener('click', () => { if (audio) stop('Misura ferma.'); else start(); });

showUnits();
showReport();
drawSpectrum();
document.fonts?.ready.then(drawSpectrum);
