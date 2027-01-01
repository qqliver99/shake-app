import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import WebSocket from 'ws';
import { createApp, nearby } from '../server.js';
import { Shaker } from '../public/motion.js';

const app = createApp({ windowMs: 200, countdown: 20, maxFile: 1000 });
let base; const open = [];
before(() => new Promise(r => app.server.listen(0, () => { base = `localhost:${app.server.address().port}`; r(); })));
after(() => { open.forEach(w => w.terminate()); app.server.close(); });
const wait = ms => new Promise(r => setTimeout(r, ms));

async function phone(name, { ip = '1.1.1.1', geo, friends = [], key = name.padEnd(24, '#') } = {}) {
  const ws = new WebSocket(`ws://${base}/ws`, { headers: { 'x-forwarded-for': ip } }), log = [], waiting = [];
  open.push(ws);
  ws.on('message', d => { const m = JSON.parse(d); const i = waiting.findIndex(w => w.f(m)); i < 0 ? log.push(m) : waiting.splice(i, 1)[0].ok(m); });
  const p = { key, ws, log, send: o => ws.send(JSON.stringify(o)),
    next: f => { if (typeof f === 'string') { const t = f; f = m => m.t === t; } const i = log.findIndex(f); return i >= 0 ? Promise.resolve(log.splice(i, 1)[0]) : new Promise((ok, no) => { waiting.push({ f, ok }); setTimeout(() => no(new Error(name + ' timed out')), 9000).unref(); }); } };
  await new Promise(r => ws.on('open', r));
  p.send({ t: 'hello', key, name, friends, geo }); p.id = (await p.next('welcome')).id; return p;
}
async function pair(n, ip) { const a = await phone(n + 'A', { ip }), b = await phone(n + 'B', { ip }); a.send({ t: 'shake' }); b.send({ t: 'shake' }); await a.next('meet'); await b.next('meet'); a.send({ t: 'answer', yes: true }); b.send({ t: 'answer', yes: true }); await a.next('match'); await b.next('match'); return [a, b]; }

test('strangers approve first, then a shake delivers both ways', async () => {
  const a = await phone('Ana'), b = await phone('Bo');
  a.send({ t: 'load', items: [{ kind: 'text', text: 'hi' }] });
  a.send({ t: 'shake' }); b.send({ t: 'shake' });
  assert.equal((await b.next('meet')).who.name, 'Ana');
  a.send({ t: 'answer', yes: true }); await wait(50);
  assert.ok(!b.log.some(m => m.t === 'receive'), 'nothing moves until both agree');
  b.send({ t: 'answer', yes: true });
  const r = await b.next('receive'); assert.equal(r.item.text, 'hi');
  b.send({ t: 'got', x: r.x }); assert.ok((await a.next('landed')).ms < 1000);
  a.send({ t: 'load', items: [{ kind: 'status', text: 'yo' }] }); b.send({ t: 'load', items: [{ kind: 'text', text: 'back' }] });
  a.send({ t: 'shake' }); b.send({ t: 'shake' });
  assert.equal((await b.next('receive')).item.kind, 'status'); assert.equal((await a.next('receive')).item.text, 'back');
});
test('a reply needs no shake, but only answers something you really sent', async () => {
  const [a, b] = await pair('re', '7.7.7.7'); a.send({ t: 'load', items: [{ kind: 'text', text: 'hi' }] }); await a.next('loaded'); a.send({ t: 'shake' }); b.send({ t: 'shake' });
  const r = await b.next('receive'); b.send({ t: 'got', x: r.x }); await a.next('landed');
  const say = (x, of) => b.send({ t: 'reply', to: a.id, of, x: x.repeat(16), item: { kind: 'sticker', text: 'hi', re: { kind: 'text', text: 'hi' } } });
  say('a', r.x); const g = await a.next('receive'); assert.deepEqual([g.item.kind, g.item.re.text, g.direct], ['sticker', 'hi', true]); a.send({ t: 'got', x: g.x }); assert.equal((await b.next('landed')).direct, true);
  say('b', 'f'.repeat(16)); assert.equal((await b.next('noreply')).x, 'b'.repeat(16));
});
test('files upload, stream with ranges, and vanish once landed', async () => {
  const [a, b] = await pair('f', '2.2.2.2'), body = Buffer.from('0123456789');
  const up = (type, d, key = a.key) => fetch(`http://${base}/blob`, { method: 'POST', headers: { 'x-key': key, 'content-type': type }, body: d });
  assert.equal((await up('image/svg+xml', body)).status, 415);
  assert.equal((await up('image/png', body, 'nope')).status, 401);
  assert.equal((await up('image/png', Buffer.alloc(2000))).status, 413);
  const { id } = await (await up('video/mp4', body)).json();
  b.send({ t: 'load', items: [{ kind: 'video', blob: id }] }); assert.equal((await b.next('loaded')).ok, false);
  a.send({ t: 'load', items: [{ kind: 'video', blob: id }] }); a.send({ t: 'shake' }); b.send({ t: 'shake' });
  const r = await b.next('receive'), url = `http://${base}/blob/${r.item.blob}`;
  const part = await fetch(url, { headers: { range: 'bytes=2-4' } });
  assert.equal(part.status, 206); assert.equal(await part.text(), '234');
  assert.equal(await (await fetch(url)).text(), '0123456789');
  b.send({ t: 'got', x: r.x }); await a.next('landed');
  assert.equal((await fetch(url)).status, 404); assert.equal(app.stats().used, 0);
});
test('people elsewhere never match; crowds are asked to retry', async () => {
  const a = await phone('x1', { ip: '3.1.1.1' }), b = await phone('x2', { ip: '3.2.2.2' });
  a.send({ t: 'shake' }); b.send({ t: 'shake' });
  assert.equal((await a.next('miss')).why, 'location'); await b.next('miss');
  assert.equal(nearby({ geo: { lat: 51.5, lon: 0, acc: 10 }, net: 1 }, { geo: { lat: 51.6, lon: 0, acc: 10 }, net: 1 }), false);
  assert.equal(nearby({ geo: { lat: 51.5, lon: 0, acc: 10 }, net: 1 }, { geo: { lat: 51.5001, lon: 0, acc: 10 }, net: 2 }), true);
});
async function game(g, ip) { const [a, b] = await pair(g, ip); a.send({ t: 'load', items: [], dual: g }); a.send({ t: 'shake' }); b.send({ t: 'shake' }); await a.next(m => m.ev === 'play'); const pb = await b.next(m => m.ev === 'play'); return [a, b, pb]; }
const over = p => p.next(m => m.ev === 'over');
test('tug: the harder shaker wins, and both shake for a rematch', async () => {
  const [a, b] = await game('tug', '4.4.4.4');
  for (let i = 0; i < 15; i++) { a.send({ t: 'jolt' }); await wait(95); }
  assert.equal((await over(a)).result, 'win'); assert.deepEqual((await over(b)).score, [0, 1]);
  await wait(1050); a.send({ t: 'jolt' }); b.send({ t: 'jolt' }); await b.next(m => m.ev === 'play');
  a.ws.close(); await b.next(m => m.ev === 'left');
});
test('draw: early loses, otherwise the faster reaction wins', async () => {
  let [a, b] = await game('draw', '5.5.5.5'); a.send({ t: 'jolt', early: true });
  assert.equal((await over(a)).early, 'me'); assert.equal((await over(b)).result, 'win');
  [a, b] = await game('draw', '5.5.5.6'); await b.next(m => m.ev === 'go');
  a.send({ t: 'jolt', ms: 400 }); b.send({ t: 'jolt', ms: 300 });
  assert.equal((await over(b)).result, 'win'); assert.deepEqual((await over(a)).times, [400, 300]);
});
test('bomb passes after three jolts', async () => {
  const [a, b, pb] = await game('bomb', '6.6.6.6'), h = pb.mine ? b : a, o = pb.mine ? a : b;
  for (let i = 0; i < 3; i++) { h.send({ t: 'jolt' }); await wait(95); }
  assert.equal((await o.next(m => m.ev === 'pass')).mine, true);
});
test('rock paper scissors', async () => {
  const [a, b] = await game('rps', '7.7.7.7'); a.send({ t: 'jolt', pick: 'constructor' }); await wait(90); a.send({ t: 'jolt', pick: 'rock' }); b.send({ t: 'jolt', pick: 'paper' });
  assert.equal((await over(b)).result, 'win'); assert.deepEqual((await over(a)).picks, ['rock', 'paper']);
});
test('motion: shaking counts, walking and one bump do not', () => {
  const run = (amp, hz, ms, grav) => { let n = 0; const s = new Shaker({ shake: () => n++ }); for (let t = 0; t < ms; t += 16) { const x = amp * Math.sin(t / 1000 * hz * 2 * Math.PI); grav ? s.reading(null, { x, y: 0, z: 9.8 }, t) : s.reading({ x, y: 0, z: 0 }, null, t); } return n; };
  assert.equal(run(25, 4, 1000), 1); assert.equal(run(30, 4, 1000, true), 1);
  assert.equal(run(5, 2, 5000), 0); assert.equal(run(30, 1, 400), 0);
});

test('motion: the setting changes how hard a shake must be', () => {
  const shakes = (force, amp) => { let n = 0; const s = new Shaker({ shake: () => n++ }); s.force = force; for (let t = 0; t < 2000; t += 16) s.reading({ x: amp * Math.sin(t / 1000 * 4 * 2 * Math.PI), y: 0, z: 0 }, null, t); return n > 0; };
  assert.deepEqual([shakes(8, 10), shakes(12, 10), shakes(12, 15), shakes(18, 15), shakes(18, 25)], [true, false, true, false, true]);
});
test('the version on the home screen is the version of the app', async () => {
  const { VERSION } = await import('../public/names.js'), { readFile } = await import('node:fs/promises');
  assert.ok((await readFile(new URL('../android/app/build.gradle', import.meta.url), 'utf8')).includes(`versionName '${VERSION}'`));
});
