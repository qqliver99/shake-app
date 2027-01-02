// SHAKE!! numbers: how friends who are far apart find each other. Your number is like a phone number, so it's no secret: all it can do is ring you.
// Nobody gets in until you say yes. Then the two apps have a secret of their own, and a room (far.js) that only they can open.
//
// How it stays safe when anyone can listen to a relay, and anyone can guess a number:
//   ring   the caller promises a key (only its hash)          pick  the other side shows theirs
//   open   the caller shows the promised key, and who they are, locked with what both keys make together
//   yes    who the other side is, locked the same way
// Someone in the middle would need keys of their own, and then the three stickers each side sees don't match. As the caller promised first, nobody can go looking for keys that do.
// SHAKE ZERO!! speaks the same way (Far.java).
import { Far, Hub, RELAYS, hex, unhex, rnd, sha, lock, enc, dec } from './far.js';
import { COUNTRIES } from './countries.js';
import { STICKER_IDS, cleanName } from './names.js';

// ---------- numbers ----------
// 14 digits: half of the world (2), country (3), time zone (2), your own (6), and which address you use (1).
// Only the first 13 find you, so a friend's note of your number still works after you change your address.
const ADDRS = ['shake', 'hotlive', 'experience'];
export const zone = (y = new Date().getFullYear()) => Math.floor(Math.abs(Math.max(new Date(y, 0, 1).getTimezoneOffset(), new Date(y, 6, 1).getTimezoneOffset())) / 60); // whole hours from London, without summer time
export function guessCountry(tz = Intl.DateTimeFormat().resolvedOptions().timeZone) { const i = COUNTRIES.findIndex(c => c.zones.includes(tz)); return i < 0 ? 0 : i + 1; } // 0: no idea
// Everything but the address. own: keep these six digits, when only the country changes.
export function newNumber(country, own) {
  if (!own) { let n; do n = crypto.getRandomValues(new Uint32Array(1))[0]; while (n >= 4294000000); own = String(n % 1000000).padStart(6, '0'); }
  return COUNTRIES[country - 1].half + String(country).padStart(3, '0') + String(zone()).padStart(2, '0') + own;
}
export const withAddr = (n, addr) => n + (ADDRS.indexOf(addr) + 1 || 1);
export const cleanNumber = s => { s = String(s ?? '').replace(/\D/g, ''); return /^[12][12]\d{11}[123]$/.test(s) && +s.slice(2, 5) >= 1 && +s.slice(2, 5) <= COUNTRIES.length ? s : ''; };
export const showNumber = s => s.replace(/^(.{5})(.{9})$/, '$1/$2');
export const countryOf = s => +s.slice(2, 5);

// ---------- keys ----------
const P256 = { name: 'ECDH', namedCurve: 'P-256' };
export async function newKeys() { const k = await crypto.subtle.generateKey(P256, true, ['deriveBits']); return { pub: hex(new Uint8Array(await crypto.subtle.exportKey('raw', k.publicKey))), jwk: await crypto.subtle.exportKey('jwk', k.privateKey) }; }
// What only these two can work out. nonces: new for every call, so the stickers are too.
async function between(mine, jwk, theirs, caller, callee, n1, n2) {
  const pub = await crypto.subtle.importKey('raw', unhex(theirs), P256, false, []), key = await crypto.subtle.importKey('jwk', jwk, P256, false, ['deriveBits']); // throws when it isn't a real key
  const both = new Uint8Array(await crypto.subtle.deriveBits({ name: 'ECDH', public: pub }, key, 256)), pair = [mine, theirs].sort().join(':');
  const s = await sha(both, `${caller}:${callee}:${n1}:${n2}:stickers`), pics = [0, 1, 2].map(i => STICKER_IDS[(s[i * 4] * 16777216 + (s[i * 4 + 1] << 16) + (s[i * 4 + 2] << 8) + s[i * 4 + 3]) % 18]);
  return { room: hex(await sha(both, pair + ':room')).slice(0, 32), secret: hex(await sha(both, pair + ':friend')), box: await lock(hex(await sha(both, pair + ':who'))), pics };
}
const isHex = (s, n) => typeof s === 'string' && s.length === n && /^[0-9a-f]+$/.test(s), KEY = 130, EVERY = 3000, GONE = 20000;

export class Line {
  // emit: as in far.js, and also
  //   ('ring', { id, name, number, hue, pics })  someone wants to connect; reply with answer(id, 'yes' | 'no' | 'block')
  //   ('unring', id)                             they gave up
  //   ('calling', { at, number, name, pics })    how my own call is going: 'ring', 'wait' (they're being asked), 'yes', 'no', or null when it's over
  //   ('friend', { id, name, hue, secret, number })
  constructor({ emit, relays = RELAYS, ...more }) { Object.assign(this, { emit, urls: relays, more }); this.far = true; this.fars = new Map(); this.calls = new Map(); this.staged = new Map(); this.refused = new Map(); }
  // book: { number (13 digits), pub, jwk, friends: [{ k, room, id, name, number }], blocked: [k] }, kept by save(book). me(): { id, name, hue, number (14) }.
  use({ book, save, me }) { Object.assign(this, { book, save, me }); return this; }
  async start() {
    if (this.hub) return; this.hub = new Hub(this.urls); this.clock = setInterval(() => this.tick(), 1000); this.ups = () => { const ok = this.hub.ok; if (ok !== this.ok) { this.ok = ok; this.emit('state', ok, 'No connection yet.'); } }; this.hub.ups.add(this.ups);
    for (const f of this.book.friends) this.join(f); await this.listen();
  }
  stop() { clearInterval(this.clock); this.hang(true); for (const [id, c] of this.calls) if (c.shown) this.emit('unring', id); this.calls.clear(); for (const f of this.fars.values()) f.close(); this.fars.clear(); const h = this.hub; h?.ups.delete(this.ups); this.hub = null; this.ok = false; setTimeout(() => h?.stop(), 80); }
  async listen() { // under my own number
    const n = this.book.number; if (!n) return; const d = await door(n); if (!this.hub || this.book.number !== n) return; this.off?.(); this.door = d; this.off = this.hub.add([d.topic], (b, r) => this.rung(d, b, r));
  }
  renumber(n) { this.book.number = n; this.save(this.book); return this.hub ? this.listen() : null; }
  tick() {
    const c = this.call; if (c && Date.now() - c.at >= EVERY) { c.at = Date.now(); this.again(c); }
    for (const [id, c] of this.calls) if (Date.now() - c.heard > GONE) { this.calls.delete(id); if (c.shown) this.emit('unring', id); }
  }
  join(f) {
    if (!this.hub || this.fars.has(f.k)) return; const far = new Far({ ...this.more, hub: this.hub, room: f.room, emit: this.emit }); far.staged = this.staged; this.fars.set(f.k, far);
    for (const x of this.fars.values()) x.every = Math.min(16, Math.max(8, this.fars.size * 2)); far.start().catch(e => console.warn(e)); // many friends: say "I'm here" less often, as the relays are everybody's
  }
  // Both said yes.
  befriend({ k, room, secret }, w) {
    const f = { k, room, id: w.id, name: w.name, number: w.number }, b = this.book; b.friends = [f, ...b.friends.filter(x => x.k !== k)].slice(0, 50); b.blocked = b.blocked.filter(x => x !== k); this.save(b); this.emit('friend', { ...w, secret }); this.join(f);
  }
  // I left them, but the room stays until they've heard it.
  leave(id) { for (const f of this.book.friends) if (f.id === id) f.left = true; this.save(this.book); }
  forget(id) { const b = this.book; for (const f of b.friends.filter(f => f.id === id)) { this.fars.get(f.k)?.close(); this.fars.delete(f.k); } b.friends = b.friends.filter(f => f.id !== id); this.save(b); }

  // ---------- calling ----------
  async dial(number) {
    this.hang(true); const c = this.call = { id: rnd(8), number, n: rnd(8), at: Date.now(), step: 'ring' }; this.emit('calling', { at: 'ring', number });
    c.door = await door(number.slice(0, 13)); c.promise = hex(await sha(this.book.pub + ':' + c.n)); if (this.call !== c || !this.hub) return; c.off = this.hub.add([`${c.door.topic}/${c.id}`], (d, r) => this.replied(c, d, r), r => { if (r.on) this.again(c, r); });
  }
  again(c, r) { if (!c.promise) return; return this.put(c.door, c.door.topic, c.step === 'ring' ? { t: 'ring', id: c.id, c: c.promise } : { t: 'open', id: c.id, k: this.book.pub, n: c.n, x: c.x }, r); }
  hang(quiet) { const c = this.call; if (!c) return; this.call = null; if (c.door && this.hub) this.put(c.door, c.door.topic, { t: 'hang', id: c.id }); c.off?.(); if (!quiet) this.emit('calling', { at: null }); }
  async put(d, topic, o, r) { const b = await d.seal(enc.encode(JSON.stringify(o))); this.hub?.say(topic, b, r); }
  async who(s, id, side) { const { id: me, name, hue, number } = this.me(); return hex(await s.box.seal(enc.encode(JSON.stringify({ call: id, side, id: me, name, hue, number })))); }
  async reveal(s, x, id, side) { // who they say they are. Only the holder of the key could have locked it, for this call.
    if (typeof x !== 'string' || x.length > 2000 || !isHex(x, x.length)) return null; const b = await s.box.open(unhex(x)); if (!b) return null; let w; try { w = JSON.parse(dec.decode(b)); } catch { return null; }
    if (w.call !== id || w.side !== side || !isHex(w.id, 16) || w.id === this.me().id) return null; return { id: w.id, name: cleanName(w.name) || 'Someone', hue: Math.abs(Math.trunc(Number(w.hue) || 0)) % 6, number: cleanNumber(w.number) };
  }
  async replied(c, d) {
    const m = await c.door.open(d); if (!m || this.call !== c || m.id !== c.id) return;
    if (m.t === 'pick' && !c.k && isHex(m.k, KEY) && isHex(m.n, 16) && m.k !== this.book.pub) {
      c.k = m.k; try { const s = await between(this.book.pub, this.book.jwk, m.k, this.book.pub, m.k, c.n, m.n); c.x = await this.who(s, c.id, 'caller'); c.s = s; } catch { c.k = null; return; } if (this.call !== c) return; c.step = 'open'; c.at = Date.now(); this.again(c); this.emit('calling', { at: 'wait', number: c.number, pics: c.s.pics });
    } else if (c.s && m.t === 'yes') { const w = await this.reveal(c.s, m.x, c.id, 'callee'); if (!w || this.call !== c) return; this.call = null; c.off(); this.befriend({ k: c.k, ...c.s }, { ...w, number: w.number || c.number }); this.emit('calling', { at: 'yes', id: w.id, name: w.name, number: c.number, pics: c.s.pics }); }
    else if (c.s && m.t === 'no') { this.call = null; c.off(); this.emit('calling', { at: 'no', number: c.number }); }
  }

  // ---------- being called ----------
  async rung(door, d, r) {
    const m = await door.open(d); if (!m || !isHex(m.id, 16) || this.door !== door) return; let c = this.calls.get(m.id); const back = o => this.put(door, `${door.topic}/${m.id}`, { ...o, id: m.id }, r);
    if (m.t === 'ring' && isHex(m.c, 64)) {
      if (!c) { if (this.calls.size >= 40) { const o = [...this.calls].find(([, c]) => !c.shown); if (!o) return; this.calls.delete(o[0]); } this.calls.set(m.id, c = { promise: m.c, n: rnd(8) }); }
      c.heard = Date.now(); if (c.promise === m.c) back({ t: 'pick', k: this.book.pub, n: c.n });
    } else if (!c) return;
    else if (m.t === 'hang') { this.calls.delete(m.id); if (c.shown) this.emit('unring', m.id); }
    else if (m.t === 'open') {
      c.heard = Date.now(); if (c.said) return c.said === 'block' ? null : back(c.said === 'yes' ? { t: 'yes', x: c.x } : { t: 'no' }); if (c.busy || !isHex(m.k, KEY) || !isHex(m.n, 16) || m.k === this.book.pub) return; c.busy = true;
      if (hex(await sha(m.k + ':' + m.n)) !== c.promise) { this.calls.delete(m.id); return; }
      try { c.s = await between(this.book.pub, this.book.jwk, m.k, m.k, this.book.pub, m.n, c.n); } catch { return; } const w = await this.reveal(c.s, m.x, m.id, 'caller'); if (!w || this.calls.get(m.id) !== c) return;
      c.x = await this.who(c.s, m.id, 'callee'); c.w = w; c.k = m.k; c.back = back;
      if (this.book.blocked.includes(m.k)) c.said = 'block'; // they're never told
      else if (this.book.friends.some(f => f.k === m.k && !f.left)) { c.said = 'yes'; back({ t: 'yes', x: c.x }); } // already a friend, who lost me
      else if (Date.now() - (this.refused.get(m.k) ?? 0) < 60000) { c.said = 'no'; back({ t: 'no' }); }
      else if ([...this.calls.values()].filter(c => c.shown).length < 3) { c.shown = true; this.emit('ring', { ...w, id: m.id, pics: c.s.pics }); } else c.busy = false; // they'll ask again in a moment
    }
  }
  answer(id, say) {
    const c = this.calls.get(id); if (!c?.shown) return false; c.shown = false; c.said = say;
    if (say === 'yes') { c.back({ t: 'yes', x: c.x }); if (this.call && this.call.number.slice(0, 13) === c.w.number.slice(0, 13)) this.hang(); this.befriend({ k: c.k, ...c.s }, c.w); }
    else { this.refused.set(c.k, Date.now()); if (say === 'block') { this.book.blocked = [c.k, ...this.book.blocked].slice(0, 200); this.save(this.book); } else c.back({ t: 'no' }); } return true;
  }

  // ---------- what the page asks for: passed on to the right friend's room ----------
  with(ep) { for (const f of this.fars.values()) if (f.has(ep)) return f; }
  has(ep) { return !!this.with(ep); } isFar() { return true; }
  get peers() { return new Map([...this.fars.values()].flatMap(f => [...f.peers])); }
  beacon() { for (const f of this.fars.values()) if (f.box) f.beacon(); }
  bye() { for (const f of this.fars.values()) if (f.box) f.bye(); }
  sendBytes(ep, s) { this.with(ep)?.sendBytes(ep, s); } allowFiles(ep, yes) { this.with(ep)?.allowFiles(ep, yes); }
  hold(blob) { const id = rnd(8); this.staged.set(id, blob); return id; }
  sendFile(ep, id) { return this.with(ep)?.sendFile(ep, id) ?? rnd(8); }
  take(id) { for (const f of this.fars.values()) if (f.came.has(id)) return f.take(id); }
  dropFile(id) { this.staged.delete(id); } dropIncoming(id) { let had = false; for (const f of this.fars.values()) had = f.came.delete(id) || had; return had; }
}
for (const n of ['notify', 'keep', 'allow', 'locate', 'leave']) Line.prototype[n] = () => {}; // only real phones have these
// Where a number rings. Locked with the number, which only keeps out the curious: what matters is locked with real keys.
async function door(n) { const b = await lock(`number:${n}:key`), topic = 'shk/n/' + hex(await sha(`number:${n}:topic`)).slice(0, 32); return { topic, seal: b.seal, async open(d) { const x = await b.open(d); if (x) try { const m = JSON.parse(dec.decode(x)); return m && typeof m === 'object' ? m : null; } catch {} return null; } }; }

// Two radios as one: the phone's or Mac's own for people close by, and Line for everyone else when it's switched on.
export class Both {
  constructor(native, emit) { Object.assign(this, { native, emit }); this.blobs = new Map(); this.far = null; }
  // as: what Line.use takes, or nothing to switch it off.
  reach(as, more = {}) {
    if (this.far) { this.far.stop(); this.far = null; } if (!as) return;
    const far = this.far = new Line({ ...more, emit: (...a) => { if (this.far === far) a[0] === 'state' ? this.emit('online', a[1]) : this.emit(...a); } }).use(as); far.staged = this.blobs; far.start().catch(e => console.warn(e));
  }
  isFar(ep) { return !!this.far?.has(ep); }
  start() { this.native.start(); }
  sendBytes(ep, s) { (this.isFar(ep) ? this.far : this.native).sendBytes(ep, s); }
  allowFiles(ep, yes) { (this.isFar(ep) ? this.far : this.native).allowFiles(ep, yes); }
  sendFile(ep, id) { return (this.isFar(ep) ? this.far : this.native).sendFile(ep, id); }
  writeFile(id, b) { return this.native.writeFile(id, b); }
  also(id, blob) { this.blobs.set(id, blob); }
  take(id) { return this.far?.take(id); }
  dropFile(id) { this.blobs.delete(id); this.native.dropFile(id); }
  dropIncoming(id) { if (this.far?.dropIncoming(id)) return; this.native.dropIncoming(id); }
}
