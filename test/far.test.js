import test from 'node:test'; import assert from 'node:assert/strict';
import WS from 'ws'; import { relay } from './relay.js'; import { Far, Both, newCode, cleanCode, showCode } from '../public/far.js'; import { Mesh } from '../public/mesh.js';
globalThis.WebSocket ??= WS;
const ROOM = 'ab'.repeat(16), until = async (f, ms = 20000) => { for (let t = Date.now(); Date.now() - t < ms; await new Promise(r => setTimeout(r, 20))) { const v = f(); if (v) return v; } throw new Error('took too long'); };
function someone(name, url, room = ROOM) {
  const got = [], keys = {}, far = new Far({ room, relays: [].concat(url), rtc: null, emit: (...a) => mesh.fromNative(...a) });
  const mesh = new Mesh({ native: far, me: () => ({ key: name + 'key', name, addr: 'hotlive', hue: 1, status: '' }), secrets: { get: i => keys[i], set: (i, k) => { keys[i] = k; } }, emit: m => got.push(m) });
  return { got, far, mesh, last: t => got.find(m => m.t === t), take: async t => { const m = await until(() => got.find(m => m.t === t)); got.splice(got.indexOf(m), 1); return m; }, go: () => mesh.start() };
}
async function friends(a, b) { await Promise.all([a.go(), b.go()]); await until(() => a.mesh.close && [...a.mesh.links.values()].some(l => l.who) && [...b.mesh.links.values()].some(l => l.who)); a.mesh.send({ t: 'shake' }); await new Promise(r => setTimeout(r, 2500)); b.mesh.send({ t: 'shake' }); await a.take('meet'); await b.take('meet'); a.mesh.send({ t: 'answer', yes: true }); b.mesh.send({ t: 'answer', yes: true }); await a.take('match'); await b.take('match'); }

test('far apart: shaking a little later still counts, files arrive whole over a bad line, and the relay can read none of it', async () => {
  const r = await relay(0, { lose: 8 }), a = someone('ana', r.url), b = someone('ben', r.url);
  try {
    await friends(a, b); const big = new Uint8Array(300000).map((_, i) => i * 7 % 251), id = await a.mesh.stage(new Blob([big]), () => {});
    a.mesh.send({ t: 'load', items: [{ n: 1, kind: 'photo', blob: id, type: 'image/jpeg' }, { n: 2, kind: 'text', text: 'salaam from far away' }] }); a.mesh.send({ t: 'shake' }); b.mesh.send({ t: 'shake' });
    const one = await b.take('receive'), two = await b.take('receive'); assert.equal(two.item.text, 'salaam from far away');
    assert.deepEqual(new Uint8Array(await (await b.mesh.fetchFile(one.item.blob, 'image/jpeg')).arrayBuffer()), big); b.mesh.send({ t: 'got', x: one.x, to: a.mesh.id }); await a.take('landed');
    const all = Buffer.concat(r.seen); for (const s of ['salaam', 'ana', 'ben', ROOM, 'hello']) assert.ok(!all.includes(s), s);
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
test('codes survive being copied, and only look-alike-free letters are in new ones', () => {
  for (let i = 0; i < 50; i++) { const c = newCode(); assert.match(c, /^[a-hjkmnp-z2-9]{16}$/); assert.equal(cleanCode(' ' + showCode(c) + '\n'), c); }
  for (const bad of ['', 'abc', null, 'a'.repeat(17)]) assert.equal(cleanCode(bad), '');
});
test('in the apps: close by comes first, and the internet takes over when they walk away', async () => {
  const r = await relay(), room = newCode(), air = {}; // air: the pretend radio for people close by
  const app = name => {
    const got = [], keys = {}, sent = [], emit = (...a) => mesh.fromNative(...a), near = { start() {}, sendBytes(ep, s) { sent.push(JSON.parse(s).t); setImmediate(() => air[ep]?.('msg', name, s)); }, allowFiles() {}, dropFile() {}, dropIncoming() {}, writeFile: () => true, sendFile: () => '1' };
    const both = new Both(near, (...a) => a[0] === 'online' || emit(...a)), mesh = new Mesh({ native: both, me: () => ({ key: name + 'key', name, addr: 'shake', hue: 1, status: '' }), secrets: { get: i => keys[i], set: (i, k) => { keys[i] = k; } }, emit: m => got.push(m), lets: () => true }); air[name] = emit;
    return { mesh, both, got, sent, emit, take: async t => { const m = await until(() => got.find(m => m.t === t)); got.splice(got.indexOf(m), 1); return m; } };
  }, a = app('ana'), b = app('ben');
  globalThis.FileReader ??= class { readAsDataURL(x) { x.arrayBuffer().then(d => { this.result = 'x,' + Buffer.from(d).toString('base64'); this.onload(); }); } };
  try {
    await a.mesh.start(); await b.mesh.start(); for (const x of [a, b]) x.both.reach(room, { relays: [r.url], rtc: null }); a.emit('up', 'ben'); b.emit('up', 'ana');
    await until(() => a.mesh.links.size === 2 && b.mesh.links.size === 2 && [...a.mesh.links.values(), ...b.mesh.links.values()].every(l => l.who)); assert.equal(a.got.filter(m => m.t === 'near').pop().n, 1); // one person, not two
    a.mesh.send({ t: 'shake' }); b.mesh.send({ t: 'shake' }); await a.take('meet'); await b.take('meet'); a.mesh.send({ t: 'answer', yes: true }); b.mesh.send({ t: 'answer', yes: true }); await a.take('match'); await b.take('match');
    for (const x of [a, b]) await until(() => [...x.mesh.links.values()].every(l => l.trusted)); assert.ok(!a.mesh.linkTo(b.mesh.id).far); const id = a.mesh.id; assert.ok(!b.got.some(m => m.t === 'miss'));
    a.emit('down', 'ben'); b.emit('down', 'ana');
    await until(() => a.mesh.linkTo(b.mesh.id)?.far && b.mesh.linkTo(id)?.far); const blob = await a.mesh.stage(new Blob(['a whole photo']), () => {}); a.mesh.direct(b.mesh.id, [{ kind: 'photo', blob, type: 'image/jpeg' }]);
    const m = await b.take('receive'); assert.equal(await (await b.mesh.fetchFile(m.item.blob, 'image/jpeg')).text(), 'a whole photo');
    a.both.reach(''); assert.equal(a.mesh.links.size, 0);
  } finally { a.both.reach(''); b.both.reach(''); await new Promise(r => setTimeout(r, 100)); r.close(); }
});
