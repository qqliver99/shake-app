// The one-player games besides 7.4 Disco, and the pictures for the newer Duals.
import { el } from './ui.js';
import { T } from './lang.js';

const draw = s => { const t = document.createElement('template'); t.innerHTML = s; return t.content.firstChild; };

// Sticker Hop: the sticker falls, every shake makes it hop, and the posts come closer. Sizes are in pixels, times in seconds.
export class Hop {
  constructor(w, h, rand = Math.random) {
    this.w = w; this.h = h; this.rand = rand; this.x = w * .28; this.y = h * .45; this.v = 0; this.r = 21; this.wide = 60;
    this.points = 0; this.posts = []; this.on = false; this.over = false; this.since = 1;
  }
  hop() { if (this.over || this.since < .17) return false; this.on = true; this.since = 0; this.v = -.62 * this.h; return true; }
  add(x) {
    const gap = Math.max(160, this.h * Math.max(.3, .42 - this.points * .006)), low = gap / 2 + 24, high = this.h - gap / 2 - 24, was = this.posts.at(-1)?.y ?? this.h * .45, far = this.h * .3;
    const y = Math.min(Math.max(low, high), Math.max(low, was + (this.rand() * 2 - 1) * far)); this.posts.push({ x, y, gap, past: false });
  }
  // Moves everything on. Says true when a post was passed.
  step(dt) {
    this.since += dt; if (!this.on || this.over) return false; // it waits for the first shake
    const speed = Math.min(230, 140 + this.points * 4); let passed = false;
    this.v = Math.min(this.h * .9, this.v + 1.9 * this.h * dt); this.y = Math.max(this.r, this.y + this.v * dt); if (this.y === this.r && this.v < 0) this.v = 0;
    for (const p of this.posts) {
      p.x -= speed * dt; if (!p.past && p.x + this.wide < this.x - this.r) { p.past = passed = true; this.points++; }
      const nx = Math.max(p.x, Math.min(this.x, p.x + this.wide)) - this.x, top = p.y - p.gap / 2, low = p.y + p.gap / 2;
      if (Math.abs(nx) < this.r) { const reach = Math.sqrt(this.r ** 2 - nx ** 2); if (this.y - reach < top || this.y + reach > low) this.over = true; }
    }
    if (this.posts[0]?.x < -this.wide) this.posts.shift();
    if (!this.posts.length || this.posts.at(-1).x < this.w + 40 - 290) this.add(Math.max(this.w + 40, (this.posts.at(-1)?.x ?? 0) + 290));
    if (this.y > this.h - this.r) this.over = true;
    return passed;
  }
}
export function hopGame({ sticker, button, sound, done }) {
  const score = el('b', { className: 'gameCount' }, '0'), say = el('p', { className: 'tip' }, T('Shake to hop!')), bird = el('img', { className: 'hopper', src: sticker, alt: '' }), sky = el('div', { className: 'sky' }, bird, score, say);
  let g = null, frame = 0, last = 0, bars = new Map();
  const place = () => {
    bird.style.transform = `translate(${(g.x - 32).toFixed(1)}px,${(g.y - 32).toFixed(1)}px) rotate(${Math.max(-22, Math.min(50, g.v / g.h * 60)).toFixed(0)}deg)`;
    for (const p of g.posts) {
      let b = bars.get(p); if (!b) { b = [el('i', { className: 'pole' }), el('i', { className: 'pole' })]; b[0].style.height = p.y - p.gap / 2 + 'px'; b[1].style.top = p.y + p.gap / 2 + 'px'; bars.set(p, b); sky.prepend(...b); }
      for (const e of b) e.style.transform = `translateX(${p.x.toFixed(1)}px)`;
    }
    for (const [p, b] of bars) if (!g.posts.includes(p)) { b.forEach(e => e.remove()); bars.delete(p); }
  };
  const tick = now => {
    const dt = Math.min(.05, (now - last) / 1000); last = now;
    for (let i = 0; i < 2; i++) if (g.step(dt / 2)) { score.textContent = g.points; sound('step', 100); }
    place(); if (g.over) { bird.classList.add('hit'); sound('bonk'); frame = setTimeout(() => done(g.points), 650); return; }
    frame = requestAnimationFrame(tick);
  };
  return {
    nodes: [sky, button], jolt() { if (g?.hop()) { say.hidden = true; sound('hop'); } },
    start() { g = new Hop(sky.clientWidth, sky.clientHeight); last = performance.now(); place(); frame = requestAnimationFrame(tick); },
    stop() { cancelAnimationFrame(frame); clearTimeout(frame); if (g) g.over = true; },
  };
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
