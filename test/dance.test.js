import test from 'node:test';
import assert from 'node:assert/strict';
import { Stepper, Judge, sideways } from '../public/dance.js';
import { danceSteps, Dual, Solo, BEAT, GAMES } from '../public/duals.js';
// The push of a smooth move from one place to another, as a phone would measure it. moves: [start ms, how long, metres]
const push = (moves, t) => moves.reduce((a, [s, d, m]) => { const k = (t - s) / d; return k < 0 || k > 1 ? a : a + m / (d / 1000) ** 2 * (60 * k - 180 * k * k + 120 * k ** 3); }, 0);
const dance = (moves, { noise = .3, ms = 20, stepper = s => s } = {}) => { const got = [], f = new Stepper((d, t) => got.push([d, t])); let n = 1; for (let t = 0; t < 6000; t += ms) { n = (n * 48271) % 2147483647; f.reading(push(moves, t) + (n / 2147483647 - .5) * 2 * noise, t); } return got; };
const dirs = g => g.map(x => x[0]).join();

test('a move left is one step left, however it stops, and right is right', () => {
  for (const [d, m] of [[200, .1], [250, .2], [300, .3], [400, .3], [450, .4]]) for (const ms of [10, 20]) {
    assert.equal(dirs(dance([[500, d, -m]], { ms })), '-1', `left ${m} m in ${d} ms`); assert.equal(dirs(dance([[500, d, m]], { ms })), '1', `right ${m} m in ${d} ms`);
  }
});
test('left and back is left, right; quick left-rights all count; standing still and small wobbles do not', () => {
  assert.equal(dirs(dance([[500, 300, -.25], [1000, 300, .25]])), '-1,1');
  assert.equal(dirs(dance([[500, 300, -.25], [1000, 300, .25], [1500, 300, -.25], [2000, 300, .25], [2500, 300, -.25]])), '-1,1,-1,1,-1');
  assert.equal(dirs(dance([])), ''); assert.equal(dirs(dance([[500, 400, .05], [1000, 400, -.05]])), '');
  const t = dance([[500, 300, -.25]])[0][1]; assert.ok(t > 500 && t < 660, String(t));
});
test('sideways follows the screen', () => { assert.deepEqual([0, 90, 180, 270].map(a => sideways(2, 3, a)), [2, -3, -2, 3]); });
test('points: on the beat is 100, close is 50, wrong way or nothing is 0, and moving back is free', () => {
  const got = [], j = new Judge([-2000, -3000, 4000, 4500, -5000], (i, p, way) => got.push([i, p, way]));
  j.move(-1, 2050); j.move(1, 2500); j.move(-1, 2720); j.move(-1, 4010); j.pass(4900); j.move(-1, 5100);
  assert.deepEqual(got, [[0, 100, -1], [1, 50, -1], [2, 0, -1], [3, 0, 0], [4, 100, -1]]);
});
test('the dance: fair, both ways, and quick arrows always change side', () => {
  for (let n = 0; n < 300; n++) {
    const s = danceSteps(); assert.equal(s.length, 25);
    s.forEach((x, i) => { if (!i) return; const gap = Math.abs(x) - Math.abs(s[i - 1]); assert.ok(gap === BEAT || gap === 2 * BEAT); if (gap === BEAT) assert.ok(x * s[i - 1] < 0); });
    assert.ok(s.some(x => x < 0) && s.some(x => x > 0));
  }
});
test('the referee adds up points once per arrow and the better dancer wins', async () => {
  const log = [[], []], p = log.map(l => ({ send: m => l.push(m), card: () => ({}) })), d = new Dual('disco', ...p, { countdown: 1 });
  await new Promise(r => setTimeout(r, 15)); const n = log[0].find(m => m.ev === 'play').steps.length; assert.deepEqual(log[0].at(-1).steps, log[1].at(-1).steps);
  d.input(p[0], { step: 0, pts: 1e9 }); d.input(p[0], { step: 99, pts: 100 }); d.input(p[0], { step: 'x', pts: 100 }); assert.deepEqual(d.points, [0, 0]);
  for (let i = 0; i < n; i++) { d.input(p[0], { step: i, pts: 50 }); d.input(p[1], { step: i, pts: 100 }); d.input(p[1], { step: i, pts: 100 }); }
  await new Promise(r => setTimeout(r, 950)); const [a, b] = log.map(l => l.at(-1)); d.end();
  assert.equal(a.result, 'lose'); assert.equal(b.result, 'win'); assert.deepEqual(b.points, [n * 100, (n - 1) * 50]); assert.ok(GAMES.includes('disco'));
});
test('7.4 Disco: one person, points once per arrow, again on a shake, and quiet after leaving', async () => {
  const log = [], wait = ms => new Promise(r => setTimeout(r, ms)), d = new Solo(m => log.push(m), { countdown: 1 }); d.round(); await wait(15);
  const n = log.at(-1).steps.length; for (let i = 0; i < n; i++) { d.input({ step: i, pts: 50 }); d.input({ step: i, pts: 100 }); } d.input({}); d.input({ step: 99, pts: 100 });
  await wait(950); assert.deepEqual(log.at(-1), { ev: 'over', points: [n * 50] });
  d.input({}); assert.equal(log.at(-1).ev, 'count'); await wait(15); assert.equal(log.at(-1).ev, 'play'); d.end(); const k = log.length; d.input({ step: 0, pts: 100 }); await wait(20); assert.equal(log.length, k);
});
