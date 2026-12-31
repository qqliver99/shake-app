import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Feed } from '../public/feed.js';
const wait = (ms = 15) => new Promise(r => setTimeout(r, ms));
function phones(...names) {
  const all = {}, close = new Set(), pair = (a, b) => [a, b].sort().join();
  const id = n => n.padEnd(16, '0').replace(/[^0-9a-f]/g, 'a');
  for (const n of names) {
    const p = all[id(n)] = { id: id(n), disk: new Map(), log: [], sent: [], busy: false };
    p.make = () => p.f = new Feed({
      store: { all: async () => [...p.disk.values()], put: async x => { p.disk.set(x.id, { ...x }); }, del: async x => { p.disk.delete(x); } },
      me: () => ({ id: p.id, name: n, hue: 1 }), near: () => Object.keys(all).filter(o => close.has(pair(o, p.id))),
      send: (to, m) => { if (!close.has(pair(to, p.id))) return false; const s = JSON.stringify(m); assert.ok(s.length < 32000); p.sent.push(m); setTimeout(() => close.has(pair(to, p.id)) && all[to].f.hear({ id: p.id, name: n, hue: 1 }, JSON.parse(s)), 1); return true; },
      files: { stage: async b => 's' + b, send: (_, s) => 'f' + s, drop() {}, fetch: async f => f }, busy: () => p.busy, emit: m => p.log.push(m), pause: 10 });
    p.make();
  }
  const ps = Object.values(all);
  return [...ps, { meet: async (a, b) => { close.add(pair(a.id, b.id)); a.f.sync(b.id); b.f.sync(a.id); await wait(40); }, part: async (a, b) => { close.delete(pair(a.id, b.id)); a.f.gone(b.id); b.f.gone(a.id); await wait(5); } }];
}
const only = p => p.f.list()[0];

test('posts copy over when phones are close, files too, and nothing is copied twice', async () => {
  const [a, b, go] = phones('ada', 'bea'); a.f.add({ kind: 'text', text: 'hi' }); a.f.add({ kind: 'video', type: 'video/mp4', blob: 'V' });
  assert.equal(b.f.list().length, 0); await go.meet(a, b);
  assert.equal(b.f.list().length, 2); assert.equal(b.f.list().find(p => p.kind === 'video').blob, 'fsV'); assert.equal(a.f.staged.size, 0);
  a.sent.length = 0; b.f.sync(a.id, true); await wait(); assert.equal(a.sent.filter(m => m.op === 'post' || m.op === 'file').length, 0);
  assert.equal(b.log.find(m => m.ev === 'synced' && m.asked).fresh, 0);
});
test('votes and stickers wait until you meet, even after a restart; the rest is locked', async () => {
  const [a, b, go] = phones('ada', 'bea'); a.f.add({ kind: 'text', text: 'hi' }); await go.meet(a, b); await go.part(a, b);
  b.f.react(only(b), { vote: 1 }); b.f.react(only(b), { sticker: 'love' });
  assert.equal(b.f.like(only(b)), false); assert.equal(b.f.comment(only(b), 'yo'), false); assert.equal(b.f.can(only(b)), false);
  assert.equal(b.f.view(only(b)).up, 1); assert.equal(a.f.view(only(a)).up, 0);
  b.make(); await b.f.open(); await go.meet(a, b);
  assert.deepEqual([a.f.view(only(a)).up, a.f.view(only(a)).stickers.love], [1, 1]); assert.equal(only(b).my.waiting, false); assert.equal(b.f.view(only(b)).up, 1);
  assert.equal(b.f.like(only(b)), true); assert.equal(b.f.like(only(b)), false); assert.equal(b.f.comment(only(b), '  nice  '), true); await wait();
  assert.equal(a.f.view(only(a)).likes, 1); assert.equal(b.f.view(only(b)).comments[0].text, 'nice');
  b.f.react(only(b), { vote: 0 }); await wait(); assert.equal(a.f.view(only(a)).up, 0);
});
test('everyone sees the same counts, and a deleted post goes everywhere', async () => {
  const [a, b, c, go] = phones('ada', 'bea', 'cab'); a.f.add({ kind: 'status', text: 'yo' }); await go.meet(a, b); await go.meet(a, c);
  b.f.react(only(b), { vote: 1 }); c.f.react(only(c), { vote: -1 }); c.f.like(only(c)); await wait();
  for (const p of [a, b, c]) { const v = p.f.view(only(p)); assert.deepEqual([v.up, v.down, v.likes], [1, 1, 1]); }
  await go.part(a, b); a.f.erase(only(a)); await wait(); assert.equal(c.f.list().length, 0); assert.equal(b.f.list().length, 1); await go.meet(a, b); assert.equal(b.f.list().length, 0);
});
test('nobody can touch someone else’s posts or send junk', async () => {
  const [a, b, c, go] = phones('ada', 'bea', 'cab'); a.f.add({ kind: 'text', text: 'mine' }); await go.meet(a, b); const id = only(a).id, bad = { id: c.id, name: 'cab' };
  b.f.hear(bad, { op: 'list', ids: [] }); b.f.hear(bad, { op: 'sum', id, sum: { up: 99 } }); b.f.hear(bad, { op: 'post', post: { id, kind: 'text', text: 'fake' } });
  assert.equal(only(b).text, 'mine'); assert.equal(b.f.view(only(b)).up, 0);
  for (const post of [null, {}, { id: 'x', kind: 'text', text: 'a' }, { id: 'f'.repeat(16), kind: 'video', type: 'text/html' }, { id: 'f'.repeat(16), kind: 'audio', type: 'audio/mp3' }]) b.f.hear(bad, { op: 'post', post });
  b.f.hear(bad, { op: 'file', id, file: 'evil' }); a.f.hear(bad, { op: 'react', id, vote: 500, sticker: 'nope!' });
  assert.equal(b.f.list().length, 1); assert.equal(a.f.view(only(a)).up, 1); assert.deepEqual(a.f.view(only(a)).stickers, {});
});
test('20 posts each, long comments fit, and an envelope goes before the files', async () => {
  const [a, b, go] = phones('ada', 'bea'); for (let i = 0; i < 25; i++) { a.f.add({ kind: 'text', text: 'n' + i }); await wait(2); }
  a.f.add({ kind: 'photo', type: 'image/jpeg', blob: 'P' }); assert.equal(a.f.list().length, 20); b.busy = true; await go.meet(a, b); assert.equal(b.f.list().length, 20);
  const pic = () => b.f.list().find(p => p.kind === 'photo'); assert.equal(pic().blob, undefined); b.busy = false; await wait(60); assert.equal(pic().blob, 'fsP');
  for (let i = 0; i < 60; i++) b.f.comment(pic(), '😝'.repeat(400)); await wait(60); assert.equal(b.f.view(pic()).comments.length, 30); assert.equal([...b.f.view(pic()).comments[0].text].length, 150); assert.equal(b.f.view(pic()).said, 60);
});
test('losing the link half way: the file comes next time', async () => {
  const [a, b, go] = phones('ada', 'bea'); a.f.add({ kind: 'video', type: 'video/mp4', blob: 'V' });
  let stuck = true; const was = b.f.files.fetch; b.f.files.fetch = f => stuck ? new Promise(() => {}) : was(f);
  await go.meet(a, b); assert.equal(only(b).blob, undefined); await go.part(a, b); assert.equal(a.f.staged.size, 0); stuck = false; await go.meet(a, b); assert.equal(only(b).blob, 'fsV');
});
test('you can react on your own posts too, and buddies see it', async () => {
  const [a, b, go] = phones('ada', 'bea'); a.f.add({ kind: 'text', text: 'hi' }); const p = only(a);
  a.f.react(p, { vote: 1 }); a.f.react(p, { sticker: 'cool' }); assert.equal(a.f.like(p), true); assert.equal(a.f.like(p), false); assert.equal(a.f.comment(p, 'me'), true);
  let v = a.f.view(p); assert.deepEqual([v.up, v.likes, v.stickers.cool, v.my.vote, v.said], [1, 1, 1, 1, 1]);
  await go.meet(a, b); b.f.react(only(b), { vote: 1 }); await wait(); assert.equal(a.f.view(p).up, 2); v = b.f.view(only(b)); assert.deepEqual([v.up, v.likes, v.my.like], [2, 1, undefined]);
  a.f.react(p, { vote: -1 }); await wait(); v = b.f.view(only(b)); assert.deepEqual([v.up, v.down], [1, 1]);
});
test('a caption and the no-watermark note travel with a post', async () => {
  const [a, b, go] = phones('ada', 'bea'); a.f.add({ kind: 'video', type: 'video/mp4', blob: 'V', cap: 'x'.repeat(400), secs: 4, clean: true }); await go.meet(a, b);
  const p = only(b); assert.deepEqual([p.cap.length, p.secs, p.clean], [150, 4, true]);
});
