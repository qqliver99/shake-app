// Disco Moves: arrows fall down the middle of the screen, and moving the phone left or right throws them at the symbol on that side.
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
  mark(s, pts, way = 0) { s.pts = pts; this.tell(this.steps.indexOf(s), pts, way); } // way: where it was thrown, 0 if it wasn't
  move(dir, t) {
    const near = this.steps.filter(s => s.pts === null && Math.abs(s.at - t) <= GOOD).sort((a, b) => Math.abs(a.at - t) - Math.abs(b.at - t));
    if (!near.length) return; // moving back between arrows is fine
    if (near[0].dir !== dir && Math.abs(near[0].at - t) <= PERFECT) return this.mark(near[0], 0, dir);
    const s = near.find(s => s.dir === dir); if (s) this.mark(s, Math.abs(s.at - t) <= PERFECT ? 100 : 50, dir);
  }
  pass(t) { for (const s of this.steps) if (s.pts === null && t > s.at + GOOD) this.mark(s, 0); }
}

const arrow = d => { const t = document.createElement('template'); t.innerHTML = `<svg viewBox="0 0 100 100" aria-hidden="true" class="arrow ${d < 0 ? 'left' : 'right'}"><path d="M6 50 50 8v23h42v38H50v23z"/></svg>`; return t.content.firstChild; };
const FALL = 1500; // ms from the top to the symbols

export function danceFloor({ buttons, steps, beat, names, onStep, sound }) {
  const word = el('b', { className: 'word', ariaLive: 'off' }), points = el('p', { className: 'points' });
  // The symbols the arrows are thrown at. With "Buttons in games" on, they can be pressed too.
  const goal = (d, n) => buttons ? el('button', { id: d < 0 ? 'stepLeft' : 'stepRight', className: 'goal', type: 'button', ariaLabel: T(n), onpointerdown: e => { e.preventDefault(); move(d); }, onclick: e => { if (!e.detail) move(d); } }, arrow(d)) : el('div', { className: 'goal' }, arrow(d));
  const goals = { '-1': goal(-1, 'Left'), 1: goal(1, 'Right') }, lane = el('div', { className: 'lane' }, el('i', { className: 'spot' }), goals[-1], goals[1]);
  const all = steps.map(s => { const a = arrow(s); a.style.opacity = 0; lane.append(a); return a; });
  const LOW = 62, place = (x, y) => `translate(-50%,-50%) translateX(${x.toFixed(1)}px) translateY(${y.toFixed(1)}px)`; // LOW: how far the symbols' middles are from the bottom
  let t0 = null, run = 0, frame = 0;
  const judge = new Judge(steps, (i, pts, way) => {
    run = pts ? run + 1 : 0; const a = all[i];
    if (way) { // off it flies, the right way or not
      a.classList.add('thrown', pts ? 'hit' : 'wrong'); a.style.opacity = 1; a.style.transform = place(way * (lane.clientWidth / 2 - LOW), lane.clientHeight - LOW);
      if (pts) { goals[way].classList.remove('lit'); void goals[way].offsetWidth; goals[way].classList.add('lit'); }
    } else a.classList.add('missed');
    word.textContent = (pts === 100 ? T('Perfect!') : pts ? T('Good!') : T('Miss')) + (run > 2 ? ` ×${run}` : ''); word.className = 'word ' + (pts === 100 ? 'p' : pts ? 'g' : 'm');
    word.getAnimations?.().forEach(a => a.cancel()); word.animate?.([{ transform: 'scale(1.35) rotate(-4deg)' }, { transform: 'rotate(-4deg)' }], 160);
    sound(pts); onStep(i, pts);
  });
  const now = () => performance.now() - t0, move = d => { if (t0 !== null) judge.move(d, now()); };
  const draw = () => {
    const t = now(), low = lane.clientHeight - LOW; judge.pass(t);
    lane.style.setProperty('--beat', (1 - t % beat / beat).toFixed(2));
    judge.steps.forEach((s, i) => {
      const k = (s.at - t) / FALL, a = all[i]; if (a.classList.contains('thrown')) return;
      const seen = k <= 1 && k > -.3; a.style.opacity = !seen ? 0 : s.pts === 0 ? .3 : 1; if (seen) a.style.transform = place(0, low - k * (low + 50));
    });
    frame = requestAnimationFrame(draw);
  };
  const score = (...now) => points.replaceChildren(...names.map((n, i) => el('span', {}, n, ' ', el('b', {}, String(now[i]))))); score(0, 0);
  return { nodes: [points, word, lane], move, score, start() { t0 = performance.now(); draw(); }, stop() { cancelAnimationFrame(frame); t0 = null; } };
}
