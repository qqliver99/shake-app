// The Mac app: its words, and its Wi-Fi link (mac/app/lan.js) between two Macs and a phone.
import test from 'node:test'; import assert from 'node:assert/strict'; import { createRequire } from 'node:module'; import { mkdtempSync, readFileSync, writeFileSync, existsSync } from 'node:fs'; import { tmpdir } from 'node:os'; import path from 'node:path'; import { randomBytes } from 'node:crypto';
import { LIST, SWAP, IN } from '../mac/page/words.js'; import fr from '../public/lang/fr.js';
const { Lan } = createRequire(import.meta.url)('../mac/app/lan.js'), holes = s => (s.match(/\{\d\}/g) || []).sort().join();
test('every Mac sentence is there in every language, and replaces one the phone really says', () => {
  for (const [l, all] of Object.entries(IN)) { assert.equal(all.length, LIST.length, l); all.forEach((s, i) => { assert.ok(s.trim(), l); assert.equal(holes(s), holes(LIST[i]), `${l}: ${LIST[i]}`); }); }
  for (const [phone, mac] of Object.entries(SWAP)) { assert.ok(LIST.includes(mac), phone); if (phone !== '#mac') { assert.ok(Object.hasOwn(fr, phone), phone); assert.equal(holes(mac), holes(phone), phone); } }
  for (const s of Object.keys(fr)) if (/\bphones?\b|\b[Tt]ap\b|Bluetooth/.test(s) && !Object.hasOwn(SWAP, s)) assert.ok(WEB.has(s), 'the Mac would say: ' + s);
});
const WEB = new Set(['Your phone will ask for motion, to feel the shake, and location, to find who’s next to you. Location is never saved.', 'Tap to wake it up', 'On iPhone? Fix it here', 'Or tap fast', 'Or tap here', 'Or tap 3 times', 'Or tap to throw', 'SHAKE!! needs Location on to find phones near you.', 'SHAKE!! can’t look for phones', 'Android won’t ask again, so turn it on yourself: tap Open, then Permissions, and allow everything there.', 'Location is off. Tap to turn it on', 'It also goes from your buddies’ phones the next time you’re near them.']);
test('Macs and phones link up over Wi-Fi, and only friends may send files', async () => {
  const port = 40000 + Math.floor(Math.random() * 20000), all = [], make = kind => { const dir = mkdtempSync(path.join(tmpdir(), 'lan')), ev = [], l = new Lan({ incoming: dir, kind, port, event: (...a) => ev.push(a) }); l.start(); all.push(l); return { l, ev, dir }; };
  const until = async f => { const t = Date.now(); while (!f()) { assert.ok(Date.now() - t < 12000, String(f)); await new Promise(r => setTimeout(r, 15)); } }, ups = x => x.ev.filter(e => e[0] === 'up').map(e => e[1]);
  const a = make('mac'), b = make('mac'), p = make('phone'), q = make('phone'); await until(() => ups(a).length === 3 && ups(b).length === 3);
  assert.equal(ups(p).length, 2); assert.ok(!ups(p).includes('lan:' + q.l.tag), 'phones leave each other to the radio');
  const to = 'lan:' + p.l.tag, from = 'lan:' + a.l.tag, file = path.join(a.dir, 'x'), data = randomBytes(700000); writeFileSync(file, data);
  a.l.send(to, 'héllo 😝'); await until(() => p.ev.some(e => e[0] === 'msg' && e[1] === from && e[2] === 'héllo 😝'));
  const no = a.l.sendFile(to, file); a.l.send(to, 'after'); await until(() => p.ev.some(e => e[2] === 'after')); assert.ok(!existsSync(path.join(p.dir, no)));
  p.l.allow(from, true); const id = a.l.sendFile(to, file); await until(() => p.ev.some(e => e[0] === 'file' && e[1] === id)); assert.deepEqual(readFileSync(path.join(p.dir, id)), data);
  b.l.stop(); await until(() => a.ev.some(e => e[0] === 'down')); all.forEach(l => l.stop());
});
test('Bluetooth packets carry a link both ways, and a lost one ends it', async () => {
  const { Pipe } = createRequire(import.meta.url)('../mac/app/blue.js'); let heard = 0; const got = [], ack = () => p.hear(Buffer.from([2, (heard - 1) & 255]));
  const p = new Pipe(b => { if (b[0] !== 1) return; assert.equal(b[1], heard & 255); assert.ok(b.length <= 182); heard++; got.push(b.subarray(2)); if (heard % 4 === 0) setImmediate(ack); }, () => {});
  p.hear(Buffer.from([3, 0, 182])); const data = randomBytes(180 * 400); await new Promise(r => p.write(data, r)); assert.deepEqual(Buffer.concat(got), data);
  const back = []; p.on('data', d => back.push(d)); for (let i = 0; i < 300; i++) p.hear(Buffer.from([1, i & 255, i & 255])); await new Promise(r => setTimeout(r, 20)); assert.equal(Buffer.concat(back).length, 300);
  const ended = new Promise(r => p.on('close', r)); p.hear(Buffer.from([1, 99, 0])); await ended;
});
