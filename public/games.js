// The one-player games besides 7.4 Disco, and the pictures for the newer Duals.
import { el } from './ui.js';
import { T } from './lang.js';

const draw = s => { const t = document.createElement('template'); t.innerHTML = s; return t.content.firstChild; };

// Colour Machine: a light runs along seven lamps. A shake while it's on the marked one fills that stripe of the 7. Three misses and the machine breaks.
export const COLOURS = ['#e5133f', '#ff7a00', '#ffd400', '#22b573', '#14b8d4', '#2f7bff', '#9b5cff'];
export class Machine {
  constructor(tell, rand = Math.random) { this.tell = tell; this.rand = rand; this.points = 0; this.lives = 3; this.round = 0; this.at = 0; this.was = -1; this.dir = 1; this.moved = 0; this.ready = 0; this.next = 0; this.full = new Set(); this.over = false; this.pick(); }
  speed() { return Math.max(170, 440 - this.round * 45 - this.full.size * 8); } // ms on each lamp
  pick() { const left = COLOURS.map((_, i) => i).filter(i => !this.full.has(i) && i !== this.at); this.target = left.length ? left[Math.floor(this.rand() * left.length)] : this.at; }
  tick(t) {
    if (this.over || t < this.next) return;
    if (this.full.size === 7) { this.full.clear(); this.round++; this.pick(); this.tell('fresh'); }
    if (this.at + this.dir < 0 || this.at + this.dir > 6) this.dir = -this.dir;
    this.was = this.at; this.at += this.dir; this.moved = t; this.next = t + this.speed(); this.tell('light');
  }
  // One shake is several jolts, so only the first counts. The light may have just moved on while the phone was getting going.
  jolt(t) {
    if (this.over || t < this.ready) return; const hit = this.at === this.target || this.was === this.target && t - this.moved < 120;
    this.ready = t + 800; this.next = t + 800; this.was = -1;
    if (!hit) { this.lives--; this.over = !this.lives; return this.tell('miss'); }
    const i = this.at = this.target; this.full.add(i); this.points++;
    if (this.full.size === 7) { this.ready = this.next = t + 2400; return this.tell('seven', i); }
    this.pick(); this.tell('hit', i);
  }
}
// The 7 in its ring. It's cut into seven stripes side by side, each going along the top and down the leg, that together are exactly the 7.
export const RING = 'M50.78 8.72a41.92 40.83 0 1 0 0 81.66a41.92 40.83 0 1 0 0-81.66zM51.0 17.32a32.62 32.08 0 1 0 0 64.16a32.62 32.08 0 1 0 0-64.16z', SEVEN = 'M31.16 30.43H72.72L53.47 73.72H39.09L54.46 41.63H31.16z';
const line = t => [[31.16, 30.43 + 11.20 * t], [72.72 - 18.26 * t, 30.43 + 11.20 * t], [53.47 - 14.38 * t, 73.72]].map(p => p.map(n => n.toFixed(2)).join(' '));
const sevenArt = () => `<svg viewBox="7 6 87.600 87.600" aria-hidden="true" class="big7"><path class="ring" d="${RING}"/>` + COLOURS.map((c, i) => `<path class="stripe7" style="--c:${c}" d="M${[...line(i / 7), ...line((i + 1) / 7).reverse()].join('L')}z"/>`).join('') + '</svg>';
export function machineGame({ sticker, button, sound, done }) {
  const seven = draw(sevenArt()), stripes = [...seven.querySelectorAll('.stripe7')], lamps = COLOURS.map(c => { const e = el('i'); e.style.setProperty('--c', c); return e; }), hearts = [0, 1, 2].map(() => el('i')), fans = ['party', 'cool'].map(id => el('img', { src: sticker(id), alt: '' }));
  const score = el('b', { className: 'gameCount' }, '0'), say = el('p', {}, T('Shake when the light hits the arrow!')), box = el('div', { className: 'machine' }, el('div', { className: 'tube' }, seven, ...fans), el('div', { className: 'dials' }, score, el('span', { className: 'bulbs' }, ...hearts)), el('div', { className: 'lamps' }, ...lamps));
  const now = () => performance.now(); let frame = 0, late = 0;
  const show = () => { lamps.forEach((e, i) => { e.classList.toggle('on', i === g.at); e.classList.toggle('want', i === g.target && g.full.size < 7); }); stripes.forEach((e, i) => e.classList.toggle('full', g.full.has(i))); score.textContent = g.points; hearts.forEach((e, i) => e.classList.toggle('out', i >= g.lives)); box.style.setProperty('--want', COLOURS[g.target]); };
  const flash = (c, words) => { box.classList.remove('good', 'bad', 'won'); void box.offsetWidth; box.classList.add(c); say.textContent = words; };
  const g = new Machine((what, i) => {
    show();
    if (what === 'light') return sound('lamp', g.at);
    if (what === 'fresh') { box.classList.remove('won'); say.textContent = T('Faster!'); return; }
    if (what === 'hit') { flash('good', T('Perfect!')); sound('step', 100); }
    if (what === 'seven') { flash('won', T('Full colour!')); sound('win'); }
    if (what === 'miss') { flash('bad', T('Miss')); sound('bonk'); if (g.over) late = setTimeout(() => done(g.points), 900); }
  });
  const tick = () => { g.tick(now()); if (!g.over) frame = requestAnimationFrame(tick); };
  return { nodes: [box, say, button], jolt: () => g.jolt(now()), start() { g.ready = now() + 500; g.next = now() + 700; show(); frame = requestAnimationFrame(tick); }, stop() { cancelAnimationFrame(frame); clearTimeout(late); g.over = true; } };
}

// Shake Says: one order after another, each with less time. left/right are moves, shake is four jolts, freeze is doing nothing.
export const ORDERS = ['left', 'right', 'shake', 'freeze'];
export class Says {
  constructor(tell, rand = Math.random) { this.tell = tell; this.rand = rand; this.points = 0; this.now = null; this.next = 0; this.over = false; this.last = ''; }
  time() { return Math.max(1150, 2600 - this.points * 75); }
  tick(t) {
    if (this.over) return;
    if (!this.now && t >= this.next) {
      const pick = ORDERS.filter(o => o !== this.last || o === 'left' || o === 'right').filter(o => this.points || o !== 'freeze'), ms = this.time();
      this.last = pick[Math.floor(this.rand() * pick.length)]; this.now = { order: this.last, at: t, until: t + (this.last === 'freeze' ? Math.max(1300, ms * .75) : ms), jolts: 0 };
      this.tell('order', this.now.order, this.now.until - t);
    } else if (this.now && t >= this.now.until) this.now.order === 'freeze' ? this.good(t) : this.bad();
  }
  good(t) { this.points++; this.now = null; this.next = t + Math.max(650, 950 - this.points * 15); this.tell('good'); }
  bad() { this.over = true; this.tell('bad', this.now.order); }
  // The phone may still be coming to rest when an order appears, and nobody can react that fast, so the start doesn't count.
  fresh(t) { return !this.now || this.over || t - this.now.at < (this.now.order === 'freeze' ? 600 : 220); }
  move(dir, t) {
    if (this.fresh(t)) return; const o = this.now.order;
    if (o === 'freeze') return this.bad();
    if (o !== 'shake') o === (dir < 0 ? 'left' : 'right') ? this.good(t) : this.bad();
  }
  jolt(t, n = 1) {
    if (this.fresh(t)) return;
    if (this.now.order === 'freeze') return this.bad();
    if (this.now.order === 'shake' && (this.now.jolts += n) >= 4) this.good(t);
  }
}
const SIGNS = {
  left: '<svg viewBox="0 0 100 100" aria-hidden="true" class="sign"><path d="M6 50 50 8v23h42v38H50v23z"/></svg>', right: '<svg viewBox="0 0 100 100" aria-hidden="true" class="sign"><path d="M94 50 50 8v23H8v38h42v23z"/></svg>',
  shake: '<svg viewBox="0 0 100 100" aria-hidden="true" class="sign wob"><rect x="31" y="10" width="38" height="80" rx="9"/><path class="line" d="M19 30q-9 20 0 40M81 30q9 20 0 40"/></svg>', freeze: '<svg viewBox="0 0 100 100" aria-hidden="true" class="sign"><path d="M33 6h34l27 27v34L67 94H33L6 67V33z"/></svg>',
};
export function saysGame({ buttons, fit, sound, done }) {
  const words = { left: 'Left', right: 'Right', shake: 'SHAKE!', freeze: 'FREEZE!' };
  const score = el('b', { className: 'gameCount' }, '0'), pic = el('div', { className: 'order' }), word = el('div', { className: 'huge' }, '…'), bar = el('i'), all = el('div', { className: 'says' }, score, pic, word, el('div', { className: 'timeLeft' }, bar));
  let frame = 0, late = 0; const now = () => performance.now();
  const g = new Says((what, order, ms) => {
    if (what === 'order') { all.dataset.o = order; pic.replaceChildren(draw(SIGNS[order])); word.textContent = T(words[order]); fit(word); bar.getAnimations?.().forEach(a => a.cancel()); bar.animate?.([{ transform: 'none' }, { transform: 'scaleX(0)' }], { duration: ms, fill: 'forwards' }); sound('pick', ['left', 'right', 'shake', 'freeze'].indexOf(order)); }
    if (what === 'good') { score.textContent = g.points; all.dataset.o = 'good'; pic.replaceChildren(draw('<svg viewBox="0 0 100 100" aria-hidden="true" class="sign"><path class="line" d="M16 54l24 24 44-54"/></svg>')); word.textContent = T('Good!'); fit(word); bar.getAnimations?.().forEach(a => a.cancel()); sound('step', 100); }
    if (what === 'bad') { all.dataset.o = 'bad'; bar.getAnimations?.().forEach(a => a.pause()); sound('bonk'); late = setTimeout(() => done(g.points), 900); }
  });
  const tick = () => { g.tick(now()); if (!g.over) frame = requestAnimationFrame(tick); };
  const key = (id, n, go) => el('button', { id: 'say-' + id, type: 'button', onclick: go }, T(n));
  return {
    nodes: [all, buttons && el('div', { className: 'keys' }, key('left', 'Left', () => g.move(-1, now())), key('shake', 'SHAKE!', () => g.jolt(now(), 4)), key('right', 'Right', () => g.move(1, now())))],
    move: d => g.move(d, now()), jolt: () => g.jolt(now()),
    start() { g.next = now() + 500; frame = requestAnimationFrame(tick); }, stop() { cancelAnimationFrame(frame); clearTimeout(late); g.over = true; },
  };
}

// Fizz Up: a can that swells and shakes more the fuller it is.
export function can() {
  const e = draw('<svg viewBox="0 0 120 180" aria-hidden="true" class="can"><g class="foam"><circle cx="38" cy="20" r="15"/><circle cx="60" cy="12" r="18"/><circle cx="83" cy="20" r="15"/></g><path class="tin" d="M28 26h64l12 18v104l-12 20H28l-12-20V44z"/><path class="stripe" d="M16 78l88-20v46l-88 20z"/><path class="bolt" d="M66 62 44 98h15l-5 26 24-37H62z"/><path class="rim" d="M28 26h64M28 168h64"/></svg>');
  return { node: e, fill(n, hiss) { e.style.setProperty('--n', Math.min(1, n / 60).toFixed(2)); e.classList.toggle('hiss', hiss); }, burst() { e.classList.remove('hiss'); e.classList.add('popped'); } };
}
