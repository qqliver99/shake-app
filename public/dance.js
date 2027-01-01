// Disco Moves: arrows rise through the middle of the screen, and you move the phone left or right as they land on the target.
import { el } from './ui.js';
import { T } from './lang.js';
import { GOOD, PERFECT } from './duals.js';

// Turns sideways motion into steps: -1 is left, 1 is right. Stopping a move pushes the other way just as hard as starting it,
// so this follows how fast the phone is going, not how hard it's pushed.
export class Stepper {
  constructor(step, speed = .42) { this.step = step; this.speed = speed; this.v = 0; this.at = null; this.dir = 0; this.top = 0; this.last = -1e9; }
  reading(x, now) { // x: m/s², to the right of the screen
    const dt = this.at === null ? 0 : (now - this.at) / 1000; this.at = now;
    if (dt > .15) { this.v = 0; return; }
    this.v = (this.v + (Math.abs(x) < .4 ? 0 : x) * dt) * Math.exp(-dt / .45);
    const d = Math.sign(this.v), s = Math.abs(this.v);
    if (d === this.dir) this.top = Math.max(this.top, s);
    if (s < this.speed * .35) { this.dir = 0; return; }
    // Right after a big move, a small one the other way is only the phone stopping.
    if (s < this.speed || d === this.dir || now - this.last < 220 || (now - this.last < 750 && s < this.top * .55)) return;
    this.dir = d; this.top = s; this.last = now; this.step(d, now);
  }
}
// Which way is right, however the phone is turned.
export const sideways = (x, y, angle = globalThis.screen?.orientation?.angle || 0) => angle === 90 ? -y : angle === 270 ? y : angle === 180 ? -x : x;

// Decides what a step was worth. steps: [-2000, 3000, …], when each arrow lands in ms; below zero means left.
export class Judge {
  constructor(steps, tell) { this.steps = steps.map(s => ({ at: Math.abs(s), dir: Math.sign(s), pts: null })); this.tell = tell; }
  mark(s, pts) { s.pts = pts; this.tell(this.steps.indexOf(s), pts); }
  move(dir, t) {
    const near = this.steps.filter(s => s.pts === null && Math.abs(s.at - t) <= GOOD).sort((a, b) => Math.abs(a.at - t) - Math.abs(b.at - t));
    if (!near.length) return; // moving back between arrows is fine
    if (near[0].dir !== dir && Math.abs(near[0].at - t) <= PERFECT) return this.mark(near[0], 0);
    const s = near.find(s => s.dir === dir); if (s) this.mark(s, Math.abs(s.at - t) <= PERFECT ? 100 : 50);
  }
  pass(t) { for (const s of this.steps) if (s.pts === null && t > s.at + GOOD) this.mark(s, 0); }
}

const arrow = d => { const t = document.createElement('template'); t.innerHTML = `<svg viewBox="0 0 100 100" aria-hidden="true" class="arrow ${d < 0 ? 'left' : 'right'}"><path d="M6 50 50 8v23h42v38H50v23z"/></svg>`; return t.content.firstChild; };
const RISE = 1300; // ms from the bottom to the target

export function danceFloor({ steps, beat, names, onStep, sound }) {
  const lane = el('div', { className: 'lane' }, el('div', { className: 'aim' })), word = el('b', { className: 'word', ariaLive: 'off' }), points = el('p', { className: 'points' });
  const pads = el('div', { className: 'pads' }, ...[[-1, 'Left'], [1, 'Right']].map(([d, n]) => el('button', { id: d < 0 ? 'stepLeft' : 'stepRight', type: 'button', ariaLabel: T(n), onpointerdown: e => { e.preventDefault(); move(d); }, onclick: e => { if (!e.detail) move(d); } }, arrow(d))));
  const all = steps.map(s => { const a = arrow(s); a.style.opacity = 0; lane.append(a); return a; });
  let t0 = null, run = 0, frame = 0;
  const judge = new Judge(steps, (i, pts) => {
    run = pts ? run + 1 : 0; all[i].classList.add(pts ? 'hit' : 'missed');
    word.textContent = (pts === 100 ? T('Perfect!') : pts ? T('Good!') : T('Miss')) + (run > 2 ? ` ×${run}` : ''); word.className = 'word ' + (pts === 100 ? 'p' : pts ? 'g' : 'm');
    word.getAnimations?.().forEach(a => a.cancel()); word.animate?.([{ transform: 'scale(1.35) rotate(-4deg)' }, { transform: 'rotate(-4deg)' }], 160);
    sound(pts); onStep(i, pts);
  });
  const now = () => performance.now() - t0, move = d => { if (t0 === null) return; lane.dataset.go = d < 0 ? 'left' : 'right'; setTimeout(() => delete lane.dataset.go, 140); judge.move(d, now()); };
  const draw = () => {
    const t = now(), h = lane.clientHeight / 2 + 50; judge.pass(t);
    lane.parentElement?.style.setProperty('--beat', (1 - t % beat / beat).toFixed(2));
    judge.steps.forEach((s, i) => {
      const k = (s.at - t) / RISE, a = all[i]; if (a.classList.contains('hit')) return;
      a.style.opacity = k > 1 || k < -.45 ? 0 : s.pts === 0 ? .25 : 1; if (k <= 1 && k >= -.45) a.style.transform = `translate(-50%,-50%) translateY(${(k * h).toFixed(1)}px)`;
    });
    frame = requestAnimationFrame(draw);
  };
  const score = (mine, theirs) => points.replaceChildren(el('span', {}, names[0], ' ', el('b', {}, String(mine))), el('span', {}, names[1], ' ', el('b', {}, String(theirs)))); score(0, 0);
  return { nodes: [points, lane, word, pads], move, score, start() { t0 = performance.now(); draw(); }, stop() { cancelAnimationFrame(frame); t0 = null; } };
}
