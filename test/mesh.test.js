import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Mesh } from '../public/mesh.js';
const wait = ms => new Promise(r => setTimeout(r, ms));
function phone(name, { addr = 'shake', key = name.padEnd(24, '#'), secrets = new Map(), left = new Map() } = {}) {
  const p = { lets: new Set(), sentTo: new Map(), left, addr, name, log: [], peers: new Map(), secrets, allowed: new Set() };
  const native = { start() {}, dropFile() {}, dropIncoming() {}, writeFile: () => true, sendFile: () => '7',
    allowFiles: (ep, y) => y ? p.allowed.add(ep) : p.allowed.delete(ep),
    sendBytes: (ep, s) => { assert.ok(s.length < 32000); setTimeout(() => p.peers.get(ep)?.m.fromNative('msg', name, s), 5); } };
  p.m = new Mesh({ native, me: () => ({ key, name, hue: 1, status: '', addr: p.addr }), secrets, left: id => left.get(id), lets: id => p.lets.has(id), gave: (id, x) => p.sentTo.get(x) === id, emit: m => { if (m.t === 'landed') p.sentTo.set(m.x, m.who.id); p.log.push(m); }, countdown: 20 });
  p.has = f => p.log.find(typeof f === 'string' ? m => m.t === f : f); p.clear = () => { p.log.length = 0; };
  p.until = async f => { for (let i = 0; i < 1000; i++) { const m = p.has(f); if (m) return m; await wait(10); } throw new Error(`${name} never got ${f}`); };
  return p;
}
async function link(a, b) { a.peers.set(b.name, b); b.peers.set(a.name, a); a.m.fromNative('up', b.name); b.m.fromNative('up', a.name); await wait(60); }
const shake = (...ps) => { ps.forEach(p => p.clear()); ps.forEach(p => p.m.send({ t: 'shake' })); };
async function friends(a, b) { shake(a, b); await a.until('meet'); await b.until('meet'); a.m.send({ t: 'answer', yes: true }); await wait(30); assert.ok(!b.has('receive')); b.m.send({ t: 'answer', yes: true }); await a.until('match'); await b.until('match'); await wait(30); }
async function two(x, y) { const a = phone(x), b = phone(y); await a.m.start(); await b.m.start(); await link(a, b); return [a, b]; }

test('meet once, then swap both ways, and still friends after relinking', async () => {
  const [a, b] = await two('Ana', 'Bo');
  a.m.send({ t: 'load', items: [{ kind: 'text', text: 'hi' }] }); await friends(a, b);
  const r = await b.until('receive'); assert.equal(r.item.text, 'hi');
  b.m.send({ t: 'got', x: r.x, to: r.from.id }); assert.ok((await a.until('landed')).ms < 1000);
  for (const p of [a, b]) p.m.fromNative('down', p === a ? 'Bo' : 'Ana');
  await link(a, b);
  a.m.send({ t: 'load', items: [{ kind: 'photo', blob: 'f', type: 'image/jpeg' }] }); b.m.send({ t: 'load', items: [{ kind: 'status', text: 'yo' }] });
  shake(a, b); assert.equal((await b.until('receive')).item.blob, '7'); assert.equal((await a.until('receive')).item.text, 'yo'); assert.ok(!a.has('meet'));
});
test('someone copying a friend’s id is treated as a stranger and gets nothing', async () => {
  const [a, b] = await two('Cy', 'Di'); await friends(a, b); a.m.fromNative('down', 'Di');
  const fake = phone('Eve', { key: 'Di'.padEnd(24, '#'), secrets: new Map([[a.m.id, 'guess']]) }); await fake.m.start(); assert.equal(fake.m.id, b.m.id);
  await link(a, fake); a.m.send({ t: 'load', items: [{ kind: 'text', text: 'secret' }] }); shake(a, fake);
  await a.until('meet'); assert.ok(!fake.has('receive')); assert.ok(!a.allowed.has('Eve'));
});
test('alone, nobody back, saying no, and a crowd', async () => {
  const z = phone('Zed'); await z.m.start(); shake(z); assert.equal((await z.until('miss')).why, 'alone');
  const [a, b] = await two('Fi', 'Gus'); shake(a); assert.equal((await a.until('miss')).why, 'nobody');
  await wait(2100); shake(a, b); await a.until('meet'); await b.until('meet'); b.m.send({ t: 'answer', yes: false }); await a.until('nomeet');
  const c = phone('Hal'); await c.m.start(); await link(a, c); await link(b, c);
  const [lo, ...hi] = [a, b, c].sort((x, y) => x.m.id < y.m.id ? -1 : 1);
  hi.forEach(p => { p.clear(); p.m.send({ t: 'shake' }); }); lo.clear();
  await wait(1); lo.m.links.forEach(l => { l.shookAt = Date.now(); }); lo.m.send({ t: 'shake' });
  assert.equal((await lo.until('miss')).why, 'crowd'); await wait(50); assert.ok(!lo.has('meet'));
});
test('a third phone nearby does not get in the way', async () => {
  const [a, b] = await two('Ivy', 'Jo'), c = phone('Kit'); await c.m.start(); await link(a, c); await link(b, c); await friends(a, b);
  a.m.send({ t: 'load', items: [{ kind: 'text', text: 'x' }] }); c.clear(); shake(a, b); await b.until('receive'); assert.ok(!c.has('receive') && !c.has('match'));
});
for (const starter of [0, 1]) test(`a Dual started by phone ${starter + 1} runs on both and ends for both`, async () => {
  const ps = await two('Lu' + starter, 'Max' + starter), [a, b] = ps; await friends(a, b);
  ps[starter].m.send({ t: 'load', items: [], dual: 'tug' }); shake(a, b);
  for (const p of ps) await p.until(m => m.ev === 'play');
  for (let i = 0; i < 17; i++) { b.m.send({ t: 'jolt' }); await wait(95); }
  assert.equal((await b.until(m => m.ev === 'over')).result, 'win'); assert.equal((await a.until(m => m.ev === 'over')).result, 'lose');
  a.m.send({ t: 'leave' }); await b.until(m => m.ev === 'left'); assert.equal(a.m.dual, null); await wait(20); assert.equal(b.m.dual, null);
});
test('a hello that arrives before our side is ready is not lost', async () => {
  const a = phone('Ned'), b = phone('Oz'); await a.m.start(); await b.m.start(); a.peers.set('Oz', b); b.peers.set('Ned', a);
  a.m.fromNative('up', 'Oz'); await wait(50); b.m.fromNative('up', 'Ned'); await wait(50); await friends(a, b);
});
test('someone on SHAKE ZERO!! is known as one, and nobody else is', async () => {
  const a = phone('Zia'), b = phone('Ola'); const card = a.m.card.bind(a.m); a.m.card = () => ({ ...card(), zero: true }); await a.m.start(); await b.m.start(); await link(a, b);
  assert.equal(b.m.links.get('Zia').who.zero, true); assert.ok(!('zero' in a.m.links.get('Ola').who));
});
test('the address sets how close you must be, and the stricter one wins', async () => {
  const [a, b] = await two('Pip', 'Quin'); await friends(a, b);
  const tryAt = async (x, y, signal) => { a.addr = x; b.addr = y; for (const [p, o] of [[a, 'Quin'], [b, 'Pip']]) { const l = p.m.links.get(o); l.reads = []; if (signal) p.m.fromNative('range', o, signal); } shake(a, b); await wait(60); const ok = !!a.has('match') && !!b.has('match'); await wait(ok ? 0 : 2600); return ok || [a, b].some(p => p.has(m => m.why === 'far')) && 'far'; };
  assert.equal(await tryAt('hotlive', 'hotlive', -50), true);
  assert.equal(await tryAt('hotlive', 'experience', -70), 'far');
  assert.equal(await tryAt('shake', 'shake', -70), true);
  assert.equal(await tryAt('experience', 'shake', -90), 'far');
  assert.equal(await tryAt('experience', 'experience', -95), true);
  assert.equal(await tryAt('hotlive', 'shake', null), 'far');
});
test('names keep only letters, numbers, dot and underscore', async () => {
  const { cleanName, cleanPic } = await import('../public/names.js');
  assert.equal(cleanName('a b!@#.C_9é<'), 'ab.C_9'); assert.equal(cleanPic('data:image/svg+xml;base64,AA'), '');
});
const all = (p, t) => p.log.filter(m => m.t === t);
test('three things travel together, a fourth never gets in', async () => {
  const [a, b] = await two('Rae', 'Sol'); await friends(a, b);
  a.m.send({ t: 'load', items: [1, 2, 3, 4].map(n => ({ n, kind: 'text', text: 't' + n })) }); shake(a, b); await b.until('receive'); await wait(80);
  assert.deepEqual(all(b, 'receive').map(m => m.item.text), ['t1', 't2', 't3']); assert.equal(new Set(all(b, 'receive').map(m => m.g)).size, 1);
});
test('a reply only goes to the person it answers', async () => {
  const [a, b] = await two('Tam', 'Uma'), c = phone('Vic'); await c.m.start(); await link(a, c); await friends(a, b); await friends(a, c);
  a.m.send({ t: 'load', items: [{ n: 1, kind: 'status', text: 'ha', font: 'wide', color: '#ff0000', to: b.m.id, re: { kind: 'text', text: 'joke' } }] });
  shake(a, c); assert.equal((await a.until('match')).held, true); await wait(50); assert.ok(!c.has('receive'));
  await wait(2100); shake(a, b); const { item } = await b.until('receive'); assert.deepEqual([item.text, item.font, item.re.text], ['ha', 'wide', 'joke']);
});
test('no-shake: only with permission, only from friends', async () => {
  const [a, b] = await two('Wes', 'Xan'); assert.equal(a.m.direct(b.m.id, [{ kind: 'text', text: 'x' }]), false);
  await friends(a, b); b.clear(); a.clear(); const go = () => a.m.direct(b.m.id, [{ x: 'a'.repeat(16), kind: 'text', text: 'psst' }]);
  assert.equal(go(), true); assert.equal((await a.until('buddy')).say, 'no'); assert.ok(!b.has('receive'));
  b.lets.add(a.m.id); go(); const r = await b.until('receive'); assert.equal(r.direct, true); assert.equal(r.x, 'a'.repeat(16));
  a.m.links.get('Xan'); a.m.deliver(a.m.links.get('Xan'), [{ kind: 'text', text: 'no shake' }], 0); await wait(40); assert.equal(all(b, 'receive').length, 1, 'nothing gets in without a shake unless it says so');
});
test('a reply needs no shake, but only answers something you really sent', async () => {
  const [a, b] = await two('Ivy', 'Jon'); a.m.send({ t: 'load', items: [{ n: 1, kind: 'text', text: 'hi' }] }); await friends(a, b);
  const r = await b.until('receive'); b.m.send({ t: 'got', x: r.x, to: a.m.id }); await a.until('landed'); a.clear(); b.clear();
  const say = (x, of, kind = 'status') => b.m.direct(a.m.id, [{ x: x.repeat(16), of, kind, text: 'yo', re: { kind: 'text', text: 'hi' } }]);
  assert.equal(b.m.takesReplies(a.m.id), true); say('a', r.x); const g = await a.until('receive'); assert.deepEqual([g.item.text, g.item.re.text, g.direct], ['yo', 'hi', true]);
  say('b', 'f'.repeat(16)); assert.equal((await b.until('noreply')).x, 'b'.repeat(16)); say('c', r.x, 'text'); await b.until(m => m.t === 'noreply' && m.x === 'c'.repeat(16)); assert.equal(all(a, 'receive').length, 1);
});
test('limits: status 30, text 600', async () => {
  const { cleanWords } = await import('../public/names.js');
  assert.equal(cleanWords({ kind: 'status', text: 'x'.repeat(99) }).text.length, 30); assert.equal(cleanWords({ kind: 'text', text: 'x'.repeat(999) }).text.length, 600);
  assert.equal(cleanWords({ kind: 'status', text: 'a', size: 'l' }).size, 'l'); assert.ok(!('size' in cleanWords({ kind: 'status', text: 'a', size: '900px' })));
  assert.equal(cleanWords({ kind: 'status', text: 'a', color: 'red;x', font: '__proto__' }).color, '#1a1208');
});
test('stickers: only real ones, also as a reply and as the thing replied to', async () => {
  const { cleanWords, STICKER_IDS } = await import('../public/names.js'), { STICKERS } = await import('../public/stickers.js');
  assert.deepEqual(Object.keys(STICKERS), STICKER_IDS); assert.equal(cleanWords({ kind: 'sticker', text: '__proto__' }), null);
  assert.equal(cleanWords({ kind: 'status', text: 'a', re: { kind: 'sticker', text: 'x' } }).re, undefined);
  const [a, b] = await two('Yan', 'Zoe'); await friends(a, b);
  a.m.send({ t: 'load', items: [{ n: 1, kind: 'sticker', text: 'love', to: b.m.id, re: { kind: 'sticker', text: 'hi' } }] }); shake(a, b);
  const { item } = await b.until('receive'); assert.deepEqual([item.kind, item.text, item.re], ['sticker', 'love', { kind: 'sticker', text: 'hi' }]);
});
for (const game of ['disco', 'freeze', 'seven', 'fizz']) for (const older of [-1, 0, 1]) test(`${game} ${older < 0 ? 'runs when both phones know it' : `is left out when phone ${older + 1} has an older SHAKE!!`}`, async () => {
  const ps = await two('Pat' + game + older, 'Quin' + game + older), [a, b] = ps; await friends(a, b);
  if (older >= 0) ps.forEach((p, i) => { const tell = p.m.tell.bind(p.m); p.m.tell = (l, x) => { if (x.t === 'go') delete x[i === older ? 'plays' : 'dual']; return tell(l, x); }; }); // an older phone doesn't say what it plays, and doesn't know the name
  const fresh = ps[older === 0 ? 1 : 0]; fresh.m.send({ t: 'load', items: [], dual: game }); shake(a, b);
  if (older < 0) { const [x, y] = await Promise.all(ps.map(p => p.until(m => m.ev === 'play'))); assert.deepEqual([x.game, x.steps], [game, y.steps]); return a.m.send({ t: 'leave' }); }
  await fresh.until(m => m.ev === 'old'); await wait(60); for (const p of ps) { assert.equal(p.m.dual, null); assert.ok(!p.has(m => m.ev === 'count')); }
});
const leave = (a, b) => { a.left.set(b.m.id, a.secrets.get(b.m.id)); a.secrets.delete(b.m.id); a.m.send({ t: 'unfriend', id: b.m.id }); };
test('leaving: the other one is told, and both can be friends again', async () => {
  const [a, b] = await two('Lea', 'Max'); await friends(a, b); a.clear(); b.clear(); leave(a, b);
  assert.equal((await b.until('left')).who.name, 'Lea'); assert.equal((await a.until('leftok')).id, b.m.id); a.left.clear(); b.secrets.delete(a.m.id);
  assert.equal(b.log.filter(m => m.t === 'left').length, 1); assert.deepEqual(a.m.close(), []); assert.deepEqual(b.m.close(), []);
  await wait(2100); await friends(a, b); assert.equal(a.m.close().length, 1);
});
test('leaving someone who is offline: they hear it the next time, and only from the real one', async () => {
  const [a, b] = await two('Ned', 'Ola'); await friends(a, b); for (const p of [a, b]) { p.m.fromNative('down', p === a ? 'Ola' : 'Ned'); p.clear(); } leave(a, b);
  const fake = phone('Eve', { key: 'Ned'.padEnd(24, '#'), left: new Map([[b.m.id, 'guess']]) }); await fake.m.start(); await link(fake, b); await wait(100); assert.ok(!b.has('left')); fake.m.fromNative('down', 'Ola'); b.m.fromNative('down', 'Eve');
  await link(a, b); await b.until('left'); await a.until('leftok'); assert.ok(!b.m.close().length);
});
