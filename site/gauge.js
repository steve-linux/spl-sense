{
  const NS = 'http://www.w3.org/2000/svg';
  const CX = 320, CY = 385, R = 330, SPAN = 60;
  const angle = db => (db - 70) / 50 * SPAN;
  const at = (db, r) => {
    const a = angle(db) * Math.PI / 180;
    return [CX + r * Math.sin(a), CY - r * Math.cos(a)];
  };
  const add = (name, attrs, text) => {
    const el = document.createElementNS(NS, name);
    for (const key in attrs) el.setAttribute(key, attrs[key]);
    if (text) el.textContent = text;
    scale.append(el);
  };
  const scale = document.getElementById('scale');
  for (let db = 20; db <= 120; db += 2) {
    const big = db % 20 === 0;
    const [x1, y1] = at(db, 308), [x2, y2] = at(db, big ? 280 : 294);
    add('line', { x1, y1, x2, y2, class: big ? 'tick big' : 'tick' });
    if (big) {
      const [x, y] = at(db, 252);
      add('text', { x, y: y + 9, 'font-size': 26 }, String(db));
    }
  }

  const hero = document.getElementById('hero');
  const slider = document.getElementById('level');
  const value = document.getElementById('value');
  const needle = document.getElementById('needle');
  const show = () => {
    const db = Number(slider.value);
    const text = db.toLocaleString('it-IT', { minimumFractionDigits: 1 });
    value.textContent = text;
    slider.setAttribute('aria-valuetext', text + ' dBA');
    needle.setAttribute('transform', `rotate(${angle(db)} ${CX} ${CY})`);
    // Stesse soglie di levelColor() nell'app.
    hero.dataset.zone = db < 70 ? 'mint' : db < 85 ? 'amber' : 'red';
  };
  slider.addEventListener('input', show);
  show();
}
