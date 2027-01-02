// Phone to phone, no server. Speaks the same messages to app.js as server.js does,
// but over radio links that the Android app (window.Native) keeps open to phones close by.
import { Dual, GAMES } from './duals.js';
import { ADDRESSES, MAX_THINGS, cleanName, cleanAddr, cleanPic, cleanFont, cleanColor, cleanStatus, cleanThumb, cleanWords, cleanCaption } from './names.js';

const WINDOW = 2000, FAR = 10000, reach = l => l.far ? FAR : WINDOW, // over the internet (far.js) everything takes a little longer
  // One person can be linked twice, close by and over the internet. Close by comes first.
  once = all => all.filter(l => !all.some(o => o !== l && o.who.id === l.who.id && (l.far && !o.far || l.far === o.far && all.indexOf(o) < all.indexOf(l)))),
  enc = new TextEncoder();
const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
const random = n => hex(crypto.getRandomValues(new Uint8Array(n)));
const hash = async s => hex(await crypto.subtle.digest('SHA-256', enc.encode(s)));
const mac = async (secret, s) => hex(await crypto.subtle.sign('HMAC', await crypto.subtle.importKey('raw', enc.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']), enc.encode(s)));
const MEDIA = { photo: /^image\/(jpeg|png|webp|gif)$/, video: /^video\/[\w.+-]+$/, audio: /^audio\/[\w.+-]+$/ };

export class Mesh {
  // secrets: { get(id), set(id, secret) } remembers one shared secret per friend.
  // lets(id): may this friend send without shaking?
  // gave(id, x): did thing x go from here to this friend? Then they may answer it without a shake.
  // left(id): the old secret of someone I left, until they've been told.
  constructor({ native, me, secrets, emit, left = () => null, lets = () => false, gave = () => false, countdown = 3000 }) {
    Object.assign(this, { native, me, secrets, emit, left, lets, gave, countdown });
    this.links = new Map(); this.sent = new Map(); this.files = new Map(); this.wants = new Map(); this.early = new Map();
    this.items = []; this.dualPick = null; this.shaking = false; this.pair = null; this.dual = null;
  }
  async start() { this.id = (await hash(this.me().key)).slice(0, 16); this.native.start(); this.emit({ t: 'welcome', id: this.id, maxFile: 50 * 1048576 }); this.near(); }
  card() { const { name, hue, status, font, color, addr, pic } = this.me(); return { id: this.id, name, hue, status, font, color, addr, pic }; }
  tell(l, o) { this.native.sendBytes(l.ep, JSON.stringify(o)); }
  trust(l, yes) { l.trusted = yes; this.native.allowFiles(l.ep, yes); if (yes) this.emit({ t: 'trusted', id: l.who.id }); } // the radio refuses files from anyone else
  get window() { return Math.max(WINDOW, ...[...this.links.values()].filter(l => l.who).map(reach)); } // how long my shake counts
  linkTo(id) { return once([...this.links.values()].filter(l => l.trusted && l.who?.id === id))[0]; }
  // The Timeline: only ever with people you've shaken with.
  close() { return once([...this.links.values()].filter(l => l.trusted && l.who)).map(l => l.who.id); }
  tl(id, m) { const l = this.linkTo(id); if (!l) return false; this.tell(l, { t: 'tl', m }); return true; }
  sendFile(id, staged) { const l = this.linkTo(id); if (!l) throw new Error('gone'); return this.native.sendFile(l.ep, staged); }
  near() { this.emit({ t: 'near', n: once([...this.links.values()].filter(l => l.who && !l.leaving)).length }); }
  // Tells them I left, proving that it's me. If they aren't here now, they hear it the next time we meet.
  async part(l, k) { l.leaving = true; this.trust(l, false); this.tell(l, { t: 'left', mac: await mac(k, l.salt + this.id + ':left') }); this.tell(l, { t: 'bye' }); } // bye: for an older SHAKE!!
  // Friends again through their number, while still linked: prove it now, as the hello was long ago.
  async again(id) { const s = this.secrets.get(id); for (const l of this.links.values()) if (s && l.who?.id === id && !l.trusted) { l.leaving = false; this.tell(l, { t: 'proof', mac: await mac(s, l.salt + this.id) }); if (l.proof) this.run(l, () => this.hear(l, l.proof)); } this.near(); }

  // ---------- from the radio ----------
  fromNative(ev, a, b, c) {
    if (ev === 'up') {
      const l = { ep: a, far: !!this.native.isFar?.(a), nonce: random(16), who: null, trusted: false, shookAt: 0, reads: [], queue: Promise.resolve() };
      this.links.set(a, l); this.tell(l, { t: 'hello', nonce: l.nonce, replies: 1, ...this.card() });
      const held = this.early.get(a) || []; this.early.delete(a); for (const h of held) this.fromNative('msg', a, h);
    } else if (ev === 'down') { this.early.delete(a); this.drop(a); }
    else if (ev === 'msg') {
      const l = this.links.get(a);
      if (!l) { const q = this.early.get(a) || []; if (q.length < 5) q.push(b); this.early.set(a, q); return; } // the other phone linked up a moment before us
      let m; try { m = JSON.parse(b); } catch { return; }
      if (m && typeof m === 'object') this.run(l, () => this.hear(l, m));
    } else if (ev === 'progress') { if (this.wants.has(a) && b < 1) this.emit({ t: 'arriving', file: a, part: b }); }
    else if (ev === 'file') { if (this.wants.has(a)) { this.wants.get(a)(b); this.wants.delete(a); } else this.files.set(a, b); }
    else if (ev === 'range') { const l = this.links.get(a); if (l) { l.reads.push({ at: Date.now(), v: b }); if (l.reads.length > 20) l.reads.shift(); } }
    else if (ev === 'state') this.emit({ t: 'radio', ok: a, text: b, fix: c });
  }
  run(l, fn) { l.queue = l.queue.then(fn).catch(e => console.warn(e)); return l.queue; } // keeps each link's messages in order
  drop(ep) {
    const l = this.links.get(ep); if (!l) return;
    this.links.delete(ep);
    let lost = false;
    for (const [x, s] of this.sent) if (s.l === l) { this.sent.delete(x); if (s.file) this.native.dropFile(s.file); lost ||= !s.direct; }
    if (l.who) this.emit({ t: 'gone', id: l.who.id, lost }); const other = l.trusted && this.linkTo(l.who.id); if (other) this.emit({ t: 'trusted', id: l.who.id }); // still there the other way: carry on over that
    if (this.pair?.l === l) this.endPair('no');
    if (this.dual?.l === l) { this.dual.game?.end(this.dual.them); this.dual = null; this.emit({ t: 'dual', ev: 'left' }); }
    this.near();
  }

  async hear(l, m) {
    if (m.t === 'hello' || m.t === 'profile') {
      const id = m.t === 'hello' ? String(m.id) : l.who?.id;
      if (!/^[0-9a-f]{16}$/.test(id) || id === this.id) return;
      l.who = { id, name: cleanName(m.name) || 'Someone', addr: cleanAddr(m.addr), pic: cleanPic(m.pic), hue: Math.abs(Math.trunc(Number(m.hue) || 0)) % 6, status: cleanStatus(m.status), font: cleanFont(m.font), color: cleanColor(m.color), ...(m.zero === true && { zero: true }) };
      if (m.t === 'profile') return;
      l.salt = String(m.nonce); l.replies = m.replies === 1; // an older SHAKE!! only takes replies with a shake
      const was = this.left(id); if (was) await this.part(l, was);
      this.near(); if (this.shaking && Date.now() - this.shook < reach(l)) this.tell(l, { t: 'shake' }); // they turned up halfway through my shake
      const s = this.secrets.get(id);
      if (s && !was) this.tell(l, { t: 'proof', mac: await mac(s, String(m.nonce) + this.id) });
      return;
    }
    if (!l.who) return;
    // Anyone could claim to be your friend, so friends prove it with the secret made when you both said yes.
    if (m.t === 'proof') { const s = this.secrets.get(l.who.id); l.proof = m; this.trust(l, !!s && m.mac === await mac(s, l.nonce + l.who.id)); return; }
    if (m.t === 'bye') { this.trust(l, false); return; }
    if (m.t === 'left') {
      const s = this.secrets.get(l.who.id); if (s && m.mac !== await mac(s, l.nonce + l.who.id + ':left')) return;
      this.trust(l, false); this.tell(l, { t: 'leftok' }); if (s) this.emit({ t: 'left', who: l.who }); return;
    }
    if (m.t === 'leftok') { if (l.leaving) { l.leaving = false; this.emit({ t: 'leftok', id: l.who.id }); this.near(); } return; }
    if (m.t === 'shake') { l.shookAt = Date.now(); return this.seek(); }
    if (m.t === 'crowd') { if (this.shaking && !this.pair) { this.calm(); this.emit({ t: 'miss', why: 'crowd' }); } return; }
    if (m.t === 'pair') {
      if (!this.shaking || this.pair || this.dual) return this.tell(l, { t: 'pairno' });
      if (!this.inRange(l)) { this.calm(); this.emit({ t: 'miss', why: 'far' }); return this.tell(l, { t: 'pairno', far: true }); }
      this.tell(l, { t: 'pairok' }); return this.paired(l);
    }
    if (m.t === 'got') { const s = this.sent.get(m.x); if (s?.l === l) { this.sent.delete(m.x); if (s.file) this.native.dropFile(s.file); this.emit({ t: 'landed', x: m.x, direct: s.direct, who: l.who, ms: Date.now() - s.at }); } return; }
    if (m.t === 'noreply') { const s = this.sent.get(m.x); if (s?.l === l) { this.sent.delete(m.x); this.emit({ t: 'noreply', x: m.x }); } return; }
    if (m.t === 'item') return this.receive(l, m);
    if (m.t === 'buddy') { if (l.trusted && ['ask', 'yes', 'no'].includes(m.say)) this.emit({ t: 'buddy', who: l.who, say: m.say }); return; }
    if (m.t === 'tl') { if (l.trusted && m.m && typeof m.m === 'object') this.emit({ t: 'tl', who: l.who, m: m.m }); return; }
    if (this.dual?.l === l) {
      const g = this.dual.game;
      if (g) { if (m.t === 'jolt') g.input(this.dual.them, m); if (m.t === 'leave') { g.end(this.dual.them); this.dual = null; } }
      else if (m.t === 'dual' && m.m?.t === 'dual') { if (m.m.ev === 'left') this.dual = null; this.emit(m.m); }
      return;
    }
    const p = this.pair; if (p?.l !== l) return;
    if (m.t === 'pairok' && p.asking) return this.paired(l);
    if (m.t === 'pairno' && p.asking) { this.endPair(); this.emit({ t: 'miss', why: m.far ? 'far' : 'nobody' }); }
    if (m.t === 'no') this.endPair('no');
    if (m.t === 'yes' && !p.theirs) { p.theirs = String(m.share); return this.agreed(p); }
    if (m.t === 'go') { p.go = m; this.swap(p); }
  }

  // ---------- matching two shakes ----------
  // My address sets how close the other phone must be. Both phones check, so the stricter address wins.
  inRange(l) {
    if (l.far) return true; // the whole idea
    const need = ADDRESSES[cleanAddr(this.me().addr)].signal; if (need === null) return true;
    const now = Date.now(), reads = l.reads.filter(r => now - r.at < 6000).map(r => r.v);
    if (!reads.length) return this.me().addr !== 'hotlive'; // no reading: fine for the same room, not for short distance
    return Math.max(...reads) >= need;
  }
  calm() { clearTimeout(this.shakeTimer); this.shaking = false; }
  shake() {
    if (this.pair || this.dual) return;
    this.calm(); this.shaking = true; this.shook = Date.now();
    this.shakeTimer = setTimeout(() => { this.shaking = false; this.emit({ t: 'miss', why: this.why() }); }, this.window);
    for (const l of this.links.values()) if (l.who) this.tell(l, { t: 'shake' });
    this.seek();
  }
  why() {
    const known = [...this.links.values()].filter(l => l.who);
    return !known.length ? 'alone' : known.some(l => Date.now() - l.shookAt < reach(l) + 500 && !this.inRange(l)) ? 'far' : 'nobody';
  }
  seek() {
    if (!this.shaking || this.pair || this.dual) return;
    const now = Date.now(), all = once([...this.links.values()].filter(l => l.who && now - l.shookAt < reach(l) && now - this.shook < reach(l) && this.inRange(l))), pals = all.filter(l => l.trusted), found = pals.length ? pals : all;
    if (found.length > 1) { this.calm(); for (const l of found) { l.shookAt = 0; this.tell(l, { t: 'crowd' }); } return this.emit({ t: 'miss', why: 'crowd' }); }
    const l = found[0]; if (!l || this.id > l.who.id) return; // the lower id decides, so two phones never both decide
    this.calm(); this.setPair(l, l.far ? 8000 : 1500, 'lost').asking = true; this.tell(l, { t: 'pair' });
  }
  setPair(l, ms, why) {
    clearTimeout(this.pair?.timer); const p = this.pair = { l };
    p.timer = setTimeout(() => { if (this.pair !== p) return; if (why === 'timeout') this.tell(l, { t: 'no' }); this.endPair(why === 'timeout' && why); if (why !== 'timeout') this.emit({ t: 'miss', why: 'nobody' }); }, ms);
    return p;
  }
  endPair(why) { clearTimeout(this.pair?.timer); this.pair = null; if (why) this.emit({ t: 'nomeet', why }); }
  paired(l) {
    this.calm(); l.shookAt = 0;
    if (l.trusted) return this.go(this.setPair(l, l.far ? 15000 : 5000, 'lost'));
    this.setPair(l, 30000, 'timeout'); this.emit({ t: 'meet', who: l.who });
  }
  answer(yes) {
    const p = this.pair; if (!p || p.mine) return;
    if (!yes) { this.tell(p.l, { t: 'no' }); return this.endPair('no'); }
    p.mine = random(16); this.tell(p.l, { t: 'yes', share: p.mine });
    return this.run(p.l, () => this.agreed(p));
  }
  async agreed(p) {
    if (!p.mine || !p.theirs || p.done || this.pair !== p) return;
    p.done = true;
    const secret = await hash([p.mine, p.theirs].sort().join(':'));
    p.l.leaving = false; this.secrets.set(p.l.who.id, secret); this.trust(p.l, true);
    for (const l of this.links.values()) if (l !== p.l && l.who?.id === p.l.who.id) { // linked a second way too: that one may be trusted as well
      this.tell(l, { t: 'proof', mac: await mac(secret, l.salt + this.id) }); if (l.proof) this.run(l, () => this.hear(l, l.proof));
    }
    if (this.pair === p) this.go(p);
  }
  forWho(l) { return this.items.filter(i => !i.to || i.to === l.who.id); } // a reply only ever goes to the person it answers
  go(p) { p.at = Date.now(); p.ready = true; p.dualHere = this.dualPick; this.tell(p.l, { t: 'go', n: this.forWho(p.l).length, dual: p.dualHere, plays: GAMES }); this.swap(p); }
  swap(p) {
    if (!p.ready || !p.go || this.pair !== p) return;
    const { l } = p, host = this.id < l.who.id, theirs = GAMES.includes(p.go.dual) ? p.go.dual : null;
    let game = host ? p.dualHere || theirs : theirs || p.dualHere;
    // Someone on an older SHAKE!! doesn't have the newer Duals, and their phone carries on without one.
    const old = GAMES.indexOf(game) > 3 && !(Array.isArray(p.go.plays) && p.go.plays.includes(game)); if (old) game = null; // the first four have always been there
    this.endPair();
    const mine = game ? [] : this.forWho(l);
    l.open = game ? 0 : Math.min(MAX_THINGS, Number(p.go.n) || 0);
    this.emit({ t: 'match', who: l.who, sending: mine.length, getting: l.open, held: !game && this.items.length > mine.length });
    if (old) this.emit({ t: 'dual', ev: 'old', who: l.who });
    if (game) {
      if (p.dualHere) { this.dualPick = null; this.emit({ t: 'unloaded', left: this.items.map(i => i.n), xs: [] }); }
      this.dual = { l };
      if (host) { // this phone referees
        const us = { send: this.emit, card: () => this.card() }, them = { send: m => this.tell(l, { t: 'dual', m }), card: () => l.who };
        Object.assign(this.dual, { us, them, game: new Dual(game, us, them, { countdown: this.countdown }) });
      }
      return;
    }
    if (mine.length) {
      this.items = this.items.filter(i => !mine.includes(i));
      this.emit({ t: 'unloaded', left: this.items.map(i => i.n), xs: this.deliver(l, mine, p.at) });
    }
  }
  // Sends things over one link. xs: ids to reuse when trying again, so nothing shows up twice.
  deliver(l, things, at, direct = false) {
    const g = random(4);
    return things.map(it => {
      const x = it.x || random(8), { kind, text, font, color, size, re, type, thumb, cap } = it, item = { kind, text, font, color, size, re, type, thumb, cap };
      if (it.blob) item.file = this.native.sendFile(l.ep, it.blob);
      this.sent.set(x, { l, file: it.blob, at, direct });
      this.tell(l, { t: 'item', x, g, n: things.length, direct, of: it.of, item });
      return x;
    });
  }
  // To a no-shake buddy. False when they aren't close enough to reach.
  direct(id, things) { const l = this.linkTo(id); if (!l) return false; this.deliver(l, things, Date.now(), true); return true; }
  takesReplies(id) { return !!this.linkTo(id)?.replies; }
  refuse(file) { const f = String(file); if (this.files.delete(f)) this.native.dropIncoming(f); else this.wants.set(f, () => this.native.dropIncoming(f)); }
  async receive(l, { x, g, n, direct, of, item: i }) {
    if (!i || !/^[0-9a-f]{16}$/.test(x)) return;
    // Things only come in right after a shake, from someone you made a no-shake buddy, or as an answer to something you sent them.
    const answer = direct && of !== undefined, ok = l.trusted && (direct ? this.lets(l.who.id) || answer && ['status', 'sticker'].includes(i.kind) && this.gave(l.who.id, String(of)) : l.open > 0);
    if (!ok && answer) { if (i.file) this.refuse(i.file); if (l.trusted) this.tell(l, { t: 'noreply', x }); return; }
    if (!ok) { if (i.file) this.refuse(i.file); if (direct && l.trusted) this.tell(l, { t: 'buddy', say: 'no' }); return; }
    if (!direct) l.open--;
    let item = cleanWords(i);
    if (!item) {
      if (!MEDIA[i.kind]?.test(i.type)) return;
      item = { kind: i.kind, blob: String(i.file), type: i.type, thumb: cleanThumb(i.thumb), cap: cleanCaption(i.cap) };
    }
    this.emit({ t: 'receive', x, g: l.who.id + String(g).slice(0, 8), n: Number(n) || 0, direct: !!direct, ...(/^[0-9a-f]{16}$/.test(of) && { of }), from: l.who, item }); // of: what it answers
  }
  // Resolves once the file has fully arrived.
  async fetchFile(id, type) {
    const ok = this.files.has(id) ? this.files.get(id) : await new Promise(r => this.wants.set(id, r));
    this.files.delete(id); if (!ok) throw new Error('lost');
    const far = this.native.take?.(id); if (far) return new Blob([far], { type });
    const data = await (await fetch('/in/' + id)).arrayBuffer(); this.native.dropIncoming(id);
    return new Blob([data], { type });
  }
  // Hands a picked file to the Android side in pieces, ready for the shake.
  async stage(blob, progress, stopped = () => false) {
    if (this.native.hold) { progress(1); return this.native.hold(blob); }
    const id = random(8), step = 384 * 1024;
    for (let at = 0; at < blob.size; at += step) {
      if (stopped()) { this.native.dropFile(id); return null; }
      const b = await new Promise((ok, no) => { const r = new FileReader(); r.onload = () => ok(r.result.split(',')[1]); r.onerror = no; r.readAsDataURL(blob.slice(at, at + step)); });
      if (!this.native.writeFile(id, b)) throw new Error('full');
      progress(Math.min(1, (at + step) / blob.size));
    }
    this.native.also?.(id, blob); return id;
  }

  // ---------- from app.js ----------
  send(m) {
    if (m.t === 'shake') this.shake();
    else if (m.t === 'answer') this.answer(m.yes);
    else if (m.t === 'load') {
      const items = (m.items || []).slice(0, MAX_THINGS);
      for (const i of this.items) if (i.blob && !items.some(k => k.blob === i.blob)) this.native.dropFile(i.blob);
      this.items = items; this.dualPick = GAMES.includes(m.dual) ? m.dual : null; this.emit({ t: 'loaded', ok: true });
    }
    else if (m.t === 'buddy') { const l = this.linkTo(m.id); if (l) this.tell(l, { t: 'buddy', say: m.say }); }
    else if (m.t === 'got') { for (const l of this.links.values()) if (l.who?.id === m.to) this.tell(l, { t: 'got', x: m.x }); }
    else if (m.t === 'profile') { for (const l of this.links.values()) this.tell(l, { t: 'profile', ...this.card() }); }
    else if (m.t === 'unfriend') { for (const l of this.links.values()) if (l.who?.id === m.id) { const k = this.left(m.id); if (k) this.part(l, k); else { this.trust(l, false); this.tell(l, { t: 'bye' }); } } this.near(); }
    else if (this.dual) {
      const { l, game, us } = this.dual;
      if (game) { if (m.t === 'jolt') game.input(us, m); if (m.t === 'leave') { game.end(us); this.dual = null; } }
      else if (m.t === 'jolt' || m.t === 'leave') { this.tell(l, m); if (m.t === 'leave') this.dual = null; }
    }
    return true;
  }
}
