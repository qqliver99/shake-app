import test from 'node:test'; import assert from 'node:assert/strict';
import WS from 'ws'; import { relay } from './relay.js'; import { Far, hex, sha, lock, enc } from '../public/far.js'; import { Line, Both, newKeys, newNumber, withAddr, cleanNumber, showNumber, guessCountry, countryOf } from '../public/line.js'; import { COUNTRIES } from '../public/countries.js'; import { readFileSync } from 'node:fs'; import { Mesh } from '../public/mesh.js';
globalThis.WebSocket ??= WS;
const ROOM = 'ab'.repeat(16), until = async (f, ms = 20000) => { for (let t = Date.now(); Date.now() - t < ms; await new Promise(r => setTimeout(r, 20))) { const v = f(); if (v) return v; } throw new Error('took too long'); };
function someone(name, url, room = ROOM) {
  const got = [], keys = {}, far = new Far({ room, relays: [].concat(url), rtc: null, emit: (...a) => mesh.fromNative(...a) });
  const mesh = new Mesh({ native: far, me: () => ({ key: name + 'key', name, addr: 'hotlive', hue: 1, status: '' }), secrets: { get: i => keys[i], set: (i, k) => { keys[i] = k; } }, emit: m => got.push(m) });
  return { got, far, mesh, last: t => got.find(m => m.t === t), take: async t => { const m = await until(() => got.find(m => m.t === t)); got.splice(got.indexOf(m), 1); return m; }, go: () => mesh.start() };
}
async function friends(a, b) { await Promise.all([a.go(), b.go()]); await until(() => a.mesh.close && [...a.mesh.links.values()].some(l => l.who) && [...b.mesh.links.values()].some(l => l.who)); a.mesh.send({ t: 'shake' }); await new Promise(r => setTimeout(r, 2500)); b.mesh.send({ t: 'shake' }); await a.take('meet'); await b.take('meet'); a.mesh.send({ t: 'answer', yes: true }); b.mesh.send({ t: 'answer', yes: true }); await a.take('match'); await b.take('match'); }

test('far apart: shaking a little later still counts, files arrive whole over a bad line, and the relay can read none of it', async () => {
  const r = await relay(0, { lose: 4 }), a = someone('anastasia', r.url), b = someone('benjamin', r.url);
  try {
    await friends(a, b); const big = new Uint8Array(300000).map((_, i) => i * 7 % 251), id = await a.mesh.stage(new Blob([big]), () => {});
    a.mesh.send({ t: 'load', items: [{ n: 1, kind: 'photo', blob: id, type: 'image/jpeg' }, { n: 2, kind: 'text', text: 'salaam from far away' }] }); a.mesh.send({ t: 'shake' }); b.mesh.send({ t: 'shake' });
    const one = await b.take('receive'), two = await b.take('receive'); assert.equal(two.item.text, 'salaam from far away');
    assert.deepEqual(new Uint8Array(await (await b.mesh.fetchFile(one.item.blob, 'image/jpeg')).arrayBuffer()), big); b.mesh.send({ t: 'got', x: one.x, to: a.mesh.id }); await a.take('landed');
    const all = Buffer.concat(r.seen); for (const s of ['salaam', 'anastasia', 'benjamin', ROOM, 'hello']) assert.ok(!all.includes(s), s);
  } finally { a.far.stop(); b.far.stop(); await new Promise(r => setTimeout(r, 100)); r.close(); }
});
test('another code is another room, and leaving is noticed', async () => {
  const r = await relay(), dead = 'ws://127.0.0.1:9', a = someone('ana', [dead, r.url]), b = someone('ben', [r.url, dead]), c = someone('eve', r.url, 'cd'.repeat(16));
  try { await c.go(); await Promise.all([a.go(), b.go()]); await until(() => a.mesh.links.size === 1 && b.mesh.links.size === 1); await new Promise(r => setTimeout(r, 300)); assert.equal(c.mesh.links.size, 0); b.far.stop(); await until(() => a.mesh.links.size === 0); }
  finally { a.far.stop(); c.far.stop(); await new Promise(r => setTimeout(r, 100)); r.close(); }
});
test('a file that is too big for a relay says so on both sides', async () => {
  const r = await relay(), a = someone('ana', r.url), b = someone('ben', r.url); const was = globalThis.setTimeout;
  try { await Promise.all([a.go(), b.go()]); await until(() => a.mesh.links.size === 1 && b.mesh.links.size === 1); a.far.most = 10; const said = [], lost = []; a.far.emit = (...x) => said.push(x); b.far.emit = (...x) => lost.push(x); globalThis.setTimeout = (f, ms) => was(f, ms === 1000 ? 1 : ms); const id = a.far.sendFile([...a.mesh.links.keys()][0], a.far.hold(new Blob(['way more than ten']))); await until(() => lost.length); globalThis.setTimeout = was; assert.deepEqual(lost[0], ['file', id, false]); assert.equal(said[0][0], 'toobig'); }
  finally { globalThis.setTimeout = was; a.far.stop(); b.far.stop(); await new Promise(r => setTimeout(r, 100)); r.close(); }
});
// ---------- numbers ----------
async function caller(name, url, country = 9) {
  const log = [], book = { number: newNumber(country), ...await newKeys(), friends: [], blocked: [] }, id = hex(await sha(name)).slice(0, 16); let saved = 0;
  const line = new Line({ relays: [].concat(url), rtc: null, emit: (...a) => log.push(a) }).use({ book, save: () => saved++, me: () => ({ id, name, hue: 2, number: withAddr(book.number, 'shake') }) });
  return { line, log, book, id, number: withAddr(book.number, 'shake'), take: async (t, f = () => true, ms) => { const m = await until(() => log.find(a => a[0] === t && f(a[1])), ms); log.splice(log.indexOf(m), 1); return m; } };
}
const stop = async (r, ...all) => { all.forEach(a => a.line.stop()); await new Promise(r => setTimeout(r, 150)); r.close(); };
test('numbers: 14 digits, countries 001 to 200, and the same list in SHAKE ZERO!!', () => {
  assert.equal(COUNTRIES.length, 200); assert.equal(COUNTRIES[8].code, 'AU'); assert.equal(COUNTRIES[133].code, 'PK'); assert.equal(new Set(COUNTRIES.map(c => c.code)).size, 200);
  assert.deepEqual(readFileSync(new URL('../zero/assets/countries.txt', import.meta.url), 'utf8').trim().split('\n'), COUNTRIES.map(c => [c.code, c.name, c.half, c.zones.join(' ')].join('|')));
  for (let i = 1; i <= 200; i++) { const n = withAddr(newNumber(i), 'hotlive'); assert.match(n, /^[12][12]\d{11}2$/); assert.equal(countryOf(n), i); assert.equal(cleanNumber(' ' + showNumber(n) + '\n'), n); }
  assert.equal(newNumber(134, '000042').slice(0, 5) + newNumber(134, '000042').slice(7), '11134000042'); assert.equal(guessCountry('Asia/Karachi'), 134); assert.equal(guessCountry('Asia/Calcutta'), guessCountry('Asia/Kolkata')); assert.equal(guessCountry('Nowhere'), 0);
  for (const bad of ['', null, '123', '31009100000001', '21201100000001', '21000100000001', '21009100000004', '210091000000011']) assert.equal(cleanNumber(bad), '', String(bad));
});
test('calling a number: a yes makes a room for two, with the same stickers on both sides, and the relay learns nothing', async () => {
  const r = await relay(0, { lose: 5 }), a = await caller('anastasia', r.url), b = await caller('benjamin', r.url, 134);
  try {
    await a.line.start(); await a.line.dial(b.number); assert.equal((await a.take('calling'))[1].at, 'ring'); await new Promise(r => setTimeout(r, 300)); await b.line.start(); // they open it later
    const ring = (await b.take('ring'))[1], wait = (await a.take('calling', c => c.at === 'wait'))[1]; assert.equal(ring.name, 'anastasia'); assert.equal(ring.number, a.number); assert.deepEqual(ring.pics, wait.pics); assert.equal(ring.pics.length, 3);
    assert.equal(a.book.friends.length + b.book.friends.length, 0); assert.ok(!a.log.some(x => x[0] === 'up')); b.line.answer(ring.id, 'yes');
    const fa = (await a.take('friend'))[1], fb = (await b.take('friend'))[1]; assert.equal(fa.secret, fb.secret); assert.deepEqual([fa.id, fa.name, fb.id, fb.name], [b.id, 'benjamin', a.id, 'anastasia']); assert.equal(a.book.friends[0].room, b.book.friends[0].room);
    const up = (await a.take('up'))[1]; await b.take('up'); a.line.sendBytes(up, 'salaam'); assert.equal((await b.take('msg'))[2], 'salaam');
    const all = Buffer.concat(r.seen); for (const s of ['salaam', 'anastasia', 'benjamin', a.number, b.number, a.book.pub, fa.secret, a.book.friends[0].room]) assert.ok(!all.includes(s), s);
    // one side loses the other, and calls again: no need to ask twice
    r.lose(0); a.line.forget(b.id); assert.equal(a.book.friends.length, 0); await b.take('down'); b.log.length = 0; await a.line.dial(b.number); await a.take('friend'); await a.take('up'); assert.ok(!b.log.some(x => x[0] === 'ring'));
  } finally { await stop(r, a, b); }
});
test('no, block, hanging up, a wrong number and a new number', async () => {
  const r = await relay(), a = await caller('ana', r.url), b = await caller('ben', r.url), c = await caller('cat', r.url), ring = async () => (await b.take('ring'))[1];
  try {
    for (const x of [a, b, c]) await x.line.start();
    await a.line.dial(b.number); b.line.answer((await ring()).id, 'no'); await a.take('calling', x => x.at === 'no'); assert.equal(b.book.friends.length, 0);
    await a.line.dial(b.number); await a.take('calling', x => x.at === 'no'); assert.ok(!b.log.some(x => x[0] === 'ring')); // asking again right away doesn't bother them
    await c.line.dial(b.number); const one = await ring(); c.line.hang(); assert.equal((await b.take('unring'))[1], one.id); assert.equal(b.line.answer(one.id, 'yes'), false);
    await c.line.dial(b.number); b.line.answer((await ring()).id, 'block'); await new Promise(r => setTimeout(r, 3500)); await c.line.dial(b.number); await new Promise(r => setTimeout(r, 400)); assert.ok(!b.log.some(x => x[0] === 'ring')); assert.ok(!c.log.some(x => x[0] === 'calling' && ['no', 'yes'].includes(x[1].at))); // never told
    const was = b.number; await b.line.renumber(newNumber(9)); b.line.refused.clear(); await a.line.dial(was); await new Promise(r => setTimeout(r, 400)); assert.ok(!b.log.some(x => x[0] === 'ring')); await a.line.dial(withAddr(b.book.number, 'experience')); await ring(); // whichever address
  } finally { await stop(r, a, b, c); }
});
test('someone in the middle gets caught: a key that wasn’t promised is refused, and with their own the stickers differ', async () => {
  const r = await relay(), a = await caller('ana', r.url), b = await caller('ben', r.url), m = await caller('mal', r.url), m2 = await caller('mal', r.url);
  try {
    await b.line.start(); await m.line.start(); await m2.line.start(); await a.line.start();
    // mal answers under ben's number before ben does, and calls ben as "ana" at the same time
    b.line.off(); m.line.book.number = b.book.number; await m.line.listen(); await a.line.dial(b.number); const ra = (await m.take('ring'))[1]; await m.line.off(); await b.line.listen(); await m2.line.dial(b.number); const rb = (await b.take('ring'))[1]; m.line.answer(ra.id, 'yes');
    const seen = (await a.take('calling', x => x.at === 'yes'))[1]; assert.notDeepEqual(seen.pics, rb.pics); assert.notEqual(a.book.friends[0].room, m2.line.call.s.room);
    const d = { id: 'ab'.repeat(8), n: 'cd'.repeat(8) }, box = await lock(`number:${b.book.number}:key`), say = async o => m.line.hub.say(b.line.door.topic, await box.seal(enc.encode(JSON.stringify(o)))); await say({ t: 'ring', id: d.id, c: '00'.repeat(32) }); await until(() => b.line.calls.has(d.id)); await say({ t: 'open', id: d.id, k: m.book.pub, n: d.n, x: 'ff'.repeat(40) }); await until(() => !b.line.calls.has(d.id));
    for (const bad of [{}, { t: 'open', id: 1 }, { t: 'ring', id: 'zz' }, null, [], { t: 'ring', id: 'ab'.repeat(8), c: 7 }]) await say(bad); await new Promise(r => setTimeout(r, 200)); assert.ok(!b.log.some(x => x[0] === 'ring'));
  } finally { await stop(r, a, b, m, m2); }
});
test('in the apps: close by comes first, and the internet takes over when they walk away', async () => {
  const r = await relay(), room = 'ab'.repeat(16), air = {}; // air: the pretend radio for people close by
  const app = (name, pub, k) => { const book = { number: newNumber(9), pub, friends: [{ k, room, id: '', name: 'x', number: '' }], blocked: [] };
    const got = [], keys = {}, sent = [], emit = (...a) => mesh.fromNative(...a), near = { start() {}, sendBytes(ep, s) { sent.push(JSON.parse(s).t); setImmediate(() => air[ep]?.('msg', name, s)); }, allowFiles() {}, dropFile() {}, dropIncoming() {}, writeFile: () => true, sendFile: () => '1' };
    const both = new Both(near, (...a) => a[0] === 'online' || emit(...a)), mesh = new Mesh({ native: both, me: () => ({ key: name + 'key', name, addr: 'shake', hue: 1, status: '' }), secrets: { get: i => keys[i], set: (i, k) => { keys[i] = k; } }, emit: m => got.push(m), lets: () => true }); air[name] = emit;
    return { mesh, both, book, got, sent, emit, take: async t => { const m = await until(() => got.find(m => m.t === t)); got.splice(got.indexOf(m), 1); return m; } };
  }, a = app('ana', '01', '02'), b = app('ben', '02', '01');
  globalThis.FileReader ??= class { readAsDataURL(x) { x.arrayBuffer().then(d => { this.result = 'x,' + Buffer.from(d).toString('base64'); this.onload(); }); } };
  try {
    await a.mesh.start(); await b.mesh.start(); for (const x of [a, b]) x.both.reach({ book: x.book, save() {}, me: () => ({}) }, { relays: [r.url], rtc: null }); a.emit('up', 'ben'); b.emit('up', 'ana');
    await until(() => a.mesh.links.size === 2 && b.mesh.links.size === 2 && [...a.mesh.links.values(), ...b.mesh.links.values()].every(l => l.who)); assert.equal(a.got.filter(m => m.t === 'near').pop().n, 1); // one person, not two
    a.mesh.send({ t: 'shake' }); b.mesh.send({ t: 'shake' }); await a.take('meet'); await b.take('meet'); a.mesh.send({ t: 'answer', yes: true }); b.mesh.send({ t: 'answer', yes: true }); await a.take('match'); await b.take('match');
    for (const x of [a, b]) await until(() => [...x.mesh.links.values()].every(l => l.trusted)); assert.ok(!a.mesh.linkTo(b.mesh.id).far); const id = a.mesh.id; assert.ok(!b.got.some(m => m.t === 'miss'));
    a.emit('down', 'ben'); b.emit('down', 'ana');
    await until(() => a.mesh.linkTo(b.mesh.id)?.far && b.mesh.linkTo(id)?.far); const blob = await a.mesh.stage(new Blob(['a whole photo']), () => {}); a.mesh.direct(b.mesh.id, [{ kind: 'photo', blob, type: 'image/jpeg' }]);
    const m = await b.take('receive'); assert.equal(await (await b.mesh.fetchFile(m.item.blob, 'image/jpeg')).text(), 'a whole photo');
    a.both.reach(''); assert.equal(a.mesh.links.size, 0);
  } finally { a.both.reach(''); b.both.reach(''); await new Promise(r => setTimeout(r, 100)); r.close(); }
});
