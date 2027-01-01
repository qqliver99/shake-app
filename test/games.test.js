import test from 'node:test';
import assert from 'node:assert/strict';
import { Machine, Says } from '../public/games.js';
import { Dual, Solo, GAMES, SOLOS, FINISH, SLIDE } from '../public/duals.js';
const wait = ms => new Promise(r => setTimeout(r, ms));
const duel = async game => { const log = [[], []], p = log.map(l => ({ send: m => l.push(m), card: () => ({}) })), d = new Dual(game, ...p, { countdown: 1 }); await wait(15); return { log, p, d, last: i => log[i].at(-1) }; };
const shake = (d, c, m = {}) => { d.last = [0, 0]; d.input(c, { t: 'jolt', ...m }); };

test('Freeze!: first to the finish wins, and moving on red slides you back but never below the start', async () => {
  const { p, d, log, last } = await duel('freeze'); assert.equal(log[0].find(m => m.ev === 'light').red, false);
  shake(d, p[0], { red: true }); assert.deepEqual(last(1).pos, [0, 0]); assert.equal(last(1).caught, 'foe'); assert.equal(last(0).caught, 'me');
  for (let i = 0; i < 20; i++) shake(d, p[0]); shake(d, p[0], { red: true }); assert.equal(d.pos[0], 20 - SLIDE);
  for (let i = 0; i < FINISH; i++) shake(d, p[1]); assert.equal(last(1).result, 'win'); assert.equal(last(0).result, 'lose'); d.end();
});
test('Lucky 7: closest to 7 wins, early shakes do not count, the other only hears that it is locked', async () => {
  const { p, d, last } = await duel('seven'); shake(d, p[0], { ms: 900 }); shake(d, p[0], { ms: 'x' }); assert.deepEqual(d.times, [null, null]);
  shake(d, p[0], { ms: 6804 }); shake(d, p[0], { ms: 7000 }); assert.deepEqual(last(1), { t: 'dual', game: 'seven', ev: 'locked', me: false });
  shake(d, p[1], { ms: 7306 }); assert.equal(last(0).result, 'win'); assert.deepEqual(last(1).times, [7310, 6800]); d.end();
});
test('Fizz Up: the fuller can wins, a burst one loses, two burst ones tie', async () => {
  for (const [a, b, r] of [[10, 12, 'lose'], [10, 99, 'win'], [99, 99, 'tie'], [0, 99, 'win']]) {
    const { p, d, log, last } = await duel('fizz'); assert.ok(d.warn < d.full && d.warn > 10);
    for (let i = 0; i < a; i++) shake(d, p[0]); for (let i = 0; i < b; i++) shake(d, p[1]);
    if (b > 90) { const m = log[1].filter(m => m.ev === 'fizz'); assert.equal(m.length, d.full + 1); assert.ok(m.at(-1).burst && m.at(-2).hiss && !m.at(-2).burst); assert.ok(!log[0].some(x => x.ev === 'fizz' && x.n > a)); }
    d.judgeFizz(); assert.equal(last(0).result, r); assert.deepEqual(last(0).points, [a, b].map(x => x > 90 ? -1 : x)); d.end();
  }
});
test('the games for one: counted here, never offered to a friend, again on a shake', async () => {
  for (const game of ['colour', 'says']) {
    assert.ok(SOLOS.includes(game) && !GAMES.includes(game)); const log = [], s = new Solo(m => log.push(m), { countdown: 1, game }); s.round(); assert.equal(log[0].game, game); await wait(10);
    s.input({}); assert.equal(s.phase, 'play'); s.input({ end: 7 }); assert.deepEqual(log.at(-1), { ev: 'over', points: [7] }); s.input({}); assert.equal(s.phase, 'count'); s.end();
  }
});
const machine = (rand = () => 0) => { const log = [], g = new Machine((...a) => log.push(a[0]), rand); return { g, log }; };
test('Colour Machine: a shake on the marked lamp fills it, one shake counts once, and three misses end it', () => {
  const { g, log } = machine(); g.at = 3; g.target = 3; g.jolt(1000); g.jolt(1100); g.jolt(1700); assert.deepEqual([g.points, g.lives, [...g.full]], [1, 3, [3]]); assert.notEqual(g.target, 3);
  g.at = g.target + 1; g.was = g.target; g.moved = 2000; g.jolt(2100); assert.equal(g.points, 2, 'just after it moved on still counts');
  for (const t of [3000, 4000, 5000]) { g.at = (g.target + 2) % 7; g.was = -1; g.jolt(t); } assert.ok(g.over); assert.equal(g.points, 2); g.at = g.target; g.jolt(9000); assert.equal(g.points, 2); assert.equal(log.filter(x => x === 'miss').length, 3);
});
test('Colour Machine: the light visits every lamp one step at a time, and a full 7 starts a faster round', () => {
  const { g, log } = machine(Math.random); const seen = new Set(); let at = g.at;
  for (let t = 0; t < 200000 && g.round < 12; t += 16) { g.tick(t); if (g.at !== at) assert.equal(Math.abs(g.at - at), 1); at = g.at; seen.add(at); const was = g.speed(); if (g.at === g.target && t - g.moved > 60) g.jolt(t); assert.ok(g.speed() <= was || g.full.size === 0); at = g.at; }
  assert.equal(seen.size, 7); assert.ok(g.round >= 12, String(g.round)); assert.equal(g.lives, 3); assert.equal(log.filter(x => x === 'seven').length, 12); assert.equal(g.speed(), 170);
});
const says = order => { const log = [], g = new Says((...a) => log.push(a), () => 0); g.points = 1; g.tick(0); g.now.order = order; g.now.at = 0; return { g, log }; };
test('Shake Says: the right thing counts, the wrong thing or nothing ends it, and the start is forgiven', () => {
  for (const [order, go, good] of [['left', g => g.move(-1, 500), 1], ['left', g => g.move(1, 500), 0], ['left', g => g.move(1, 100), null], ['right', g => g.move(1, 500), 1], ['left', g => g.jolt(500), null],
    ['shake', g => { for (let i = 0; i < 4; i++) { g.jolt(400 + i * 100); g.move(i % 2 || -1, 400 + i * 100); } }, 1], ['shake', g => { g.jolt(500); g.jolt(600); }, null], ['shake', g => g.tick(9999), 0], ['freeze', g => g.tick(9999), 1], ['freeze', g => g.jolt(900), 0], ['freeze', g => g.move(1, 900), 0], ['freeze', g => g.jolt(300), null]]) {
    const { g, log } = says(order); go(g); assert.equal(log.at(-1)[0], good === null ? 'order' : good ? 'good' : 'bad', order + go); assert.equal(g.over, good === 0);
  }
  const g = new Says(() => {}); let was = 1e9; for (g.points = 0; g.points < 40; g.points++) { assert.ok(g.time() <= was && g.time() >= 1150); was = g.time(); }
});
