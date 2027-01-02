// SHAKE!! over the internet, for friends who are far apart. In shake.html it is the only radio; in the apps it runs next to the one for people close by.
// It has the same names as window.Native on Android, so the page is the same code. Far.java in SHAKE ZERO!! speaks the same way.
// They find each other through public message relays (MQTT), then talk browser to browser (WebRTC). If that can't
// get through, everything keeps going over the relay. What a relay sees is scrambled with the room's key, which only the file or link holds.
const enc = new TextEncoder(), dec = new TextDecoder(), PIECE = 16000, MB = 1048576;
const hex = b => [...b].map(x => x.toString(16).padStart(2, '0')).join(''), unhex = s => new Uint8Array(s.match(/../g).map(x => parseInt(x, 16)));
const rnd = n => hex(crypto.getRandomValues(new Uint8Array(n))), join = (...a) => { const o = new Uint8Array(a.reduce((n, x) => n + x.length, 0)); let i = 0; for (const x of a) { o.set(x, i); i += x.length; } return o; };
const u32 = n => new Uint8Array([n >>> 24, n >>> 16, n >>> 8, n]), at32 = (b, i) => ((b[i] << 24) | (b[i + 1] << 16) | (b[i + 2] << 8) | b[i + 3]) >>> 0;
export const RELAYS = ['wss://mqtt.eclipseprojects.io/mqtt', 'wss://broker.hivemq.com:8884/mqtt', 'wss://broker.emqx.io:8084/mqtt'];
// A room's code: 16 letters and numbers, without the ones that look alike. Whoever has it can meet you.
const ABC = 'abcdefghjkmnpqrstuvwxyz23456789';
export const newCode = () => { let s = ''; while (s.length < 16) for (const n of crypto.getRandomValues(new Uint8Array(16))) if (n < 248 && s.length < 16) s += ABC[n % 31]; return s; };
export const cleanCode = s => { s = String(s ?? '').toLowerCase().replace(/[^a-z0-9]/g, ''); return /^([a-z0-9]{16}|[0-9a-f]{32})$/.test(s) ? s : ''; }; // 32 is what the first shake.html had
export const showCode = s => s.toUpperCase().replace(/(.{4})(?=.)/g, '$1-');
const STUN = ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478'];

// Just enough MQTT 3.1.1: join, listen, say. Comes back by itself when the connection drops.
class Relay {
  constructor(url, topics, { up, got }) { Object.assign(this, { url, topics, up, got, tries: 0 }); this.open(); }
  open() {
    if (this.over) return; let ws; try { ws = this.ws = new WebSocket(this.url, 'mqtt'); } catch { return this.again(); }
    ws.binaryType = 'arraybuffer'; let buf = new Uint8Array(0); const str = s => { const b = typeof s === 'string' ? enc.encode(s) : s; return join(new Uint8Array([b.length >> 8, b.length & 255]), b); };
    const late = setTimeout(() => ws.close(), 12000);
    ws.onopen = () => this.raw(0x10, join(str('MQTT'), new Uint8Array([4, 2, 0, 40]), str('s' + rnd(10))));
    ws.onmessage = e => {
      buf = join(buf, new Uint8Array(e.data));
      for (;;) {
        let n = 0, i = 1, k = 0, b; do { if (i >= buf.length) return; b = buf[i++]; n |= (b & 127) << k; k += 7; } while (b & 128);
        if (buf.length < i + n) return; const type = buf[0] >> 4, body = buf.slice(i, i + n); buf = buf.slice(i + n);
        if (type === 2) { if (body[1]) return ws.close(); this.raw(0x82, join(new Uint8Array([0, 1]), ...this.topics.map(t => join(str(t), new Uint8Array([0]))))); }
        else if (type === 9) { clearTimeout(late); this.on = true; this.tries = 0; this.beat = setInterval(() => this.raw(0xc0, new Uint8Array(0)), 25000); this.up(this); }
        else if (type === 3) this.got(body.slice(2 + (body[0] << 8 | body[1])), this);
      }
    };
    ws.onclose = () => { clearTimeout(late); clearInterval(this.beat); const was = this.on; this.on = false; if (was) this.up(this); this.again(); }; ws.onerror = () => {};
  }
  again() { if (!this.over) this.timer = setTimeout(() => this.open(), Math.min(30000, 1000 * 2 ** this.tries++)); }
  raw(head, body) { if (this.ws.readyState !== 1) return; const n = []; let l = body.length; do { n.push((l & 127) | (l > 127 ? 128 : 0)); l >>= 7; } while (l); this.ws.send(join(new Uint8Array([head, ...n]), body)); }
  say(topic, data) { const t = enc.encode(topic); this.raw(0x30, join(new Uint8Array([t.length >> 8, t.length & 255]), t, data)); }
  stop() { this.over = true; clearTimeout(this.timer); this.ws?.close(); }
}

// Puts pieces back in order and sends lost ones again, whichever way they travel. Messages and files each have their own, so a video never holds up a word.
class Lane {
  constructor(n, put, whole, part) { Object.assign(this, { n, put, whole, part }); this.queue = []; this.out = new Map(); this.seq = 0; this.next = 0; this.held = new Map(); this.bits = []; this.size = 0; }
  send(msg) { for (let i = 0; i === 0 || i < msg.length; i += PIECE) this.queue.push([i + PIECE >= msg.length ? 1 : 0, msg.subarray(i, i + PIECE)]); this.pump(); }
  pump() { while (this.queue.length && this.out.size < this.room()) { const [last, d] = this.queue.shift(), s = this.seq++, pkt = join(new Uint8Array([this.n]), u32(s), new Uint8Array([last]), d); this.out.set(s, { pkt, at: Date.now() }); this.put(pkt); } }
  room() { return this.fast?.() ? 64 : 12; }
  ack(n) { for (const s of this.out.keys()) if (s < n) this.out.delete(s); else break; this.pump(); }
  nudge() { let k = 0; for (const o of this.out.values()) if (Date.now() - o.at > 4000) { o.at = Date.now(); this.put(o.pkt); if (++k > 5) break; } }
  hear(b) {
    const s = at32(b, 1); if (s >= this.next && s < this.next + 500) this.held.set(s, b);
    for (let p; (p = this.held.get(this.next)); this.next++) {
      this.held.delete(this.next); const d = p.subarray(6); this.bits.push(d); this.size += d.length; if (this.size > 52 * MB) { this.bits = []; this.size = 0; }
      if (p[5]) { const all = this.bits; this.bits = []; this.size = 0; this.whole(all); } else this.part?.(this.bits[0], this.size);
    }
    this.put(join(new Uint8Array([this.n | 128]), u32(this.next)));
  }
}

export class Far {
  // emit(...): what window.fromNative takes. most: the biggest file that may go over a relay, as those belong to everybody.
  constructor({ room, emit, relays = RELAYS, most = 12 * MB, dev = rnd(8), rtc = typeof RTCPeerConnection === 'undefined' ? null : RTCPeerConnection }) {
    Object.assign(this, { room, emit, urls: relays, most, dev, rtc }); this.far = true; this.sid = rnd(8); this.peers = new Map(); this.staged = new Map(); this.came = new Map(); this.dead = new Set(); this.relays = [];
  }
  async start() {
    const h = async s => new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(s)));
    this.key = await crypto.subtle.importKey('raw', await h(this.room + ':key'), 'AES-GCM', false, ['encrypt', 'decrypt']); this.topic = 'shk/' + hex((await h(this.room + ':topic')).subarray(0, 16));
    this.relays = this.urls.map(u => new Relay(u, [this.topic, `${this.topic}/${this.sid}`], { up: r => { const ok = this.relays.some(r => r.on) || r.on; if (ok !== this.ok) { this.ok = ok; this.emit('state', ok || this.peers.size > 0, 'No connection yet.'); } if (r.on) this.beacon(); }, got: (d, r) => this.opened(d, r) }));
    this.clock = setInterval(() => this.tick(), 1000); this.n = 0;
  }
  stop() { clearInterval(this.clock); this.bye(); for (const p of this.peers.values()) p.pc?.close(); setTimeout(() => this.relays.forEach(r => r.stop()), 50); }
  tick() {
    if (++this.n % 8 === 0) this.beacon();
    for (const p of [...this.peers.values()]) { if (Date.now() - p.heard > 40000) this.lose(p); else if (p.up) { p.words.nudge(); p.files.nudge(); if (!p.dc && this.sid < p.sid && this.n - p.tried > 60) this.direct(p); } }
  }

  // ---------- through the relay ----------
  async seal(b) { const iv = crypto.getRandomValues(new Uint8Array(12)); return join(iv, new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, this.key, b))); }
  async tell(o, to, r) { const d = await this.seal(join(new Uint8Array([0]), enc.encode(JSON.stringify({ ...o, sid: this.sid, dev: this.dev })))); for (const x of r ? [r] : this.relays) if (x.on) x.say(to ? `${this.topic}/${to}` : this.topic, d); }
  beacon() { return this.tell({ t: 'here' }); }
  bye() { return this.tell({ t: 'bye' }); }
  async opened(d, r) {
    let b; try { b = new Uint8Array(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: d.subarray(0, 12) }, this.key, d.subarray(12))); } catch { return; } // not from this room
    if (b[0] === 1) { const p = this.peers.get(hex(b.subarray(1, 9))); if (p?.up && hex(b.subarray(9, 17)) === p.mine) { p.heard = Date.now(); this.packet(p, b.subarray(17)); } return; }
    let m; try { m = JSON.parse(dec.decode(b.subarray(1))); } catch { return; }
    if (!/^[0-9a-f]{16}$/.test(m.sid) || m.sid === this.sid || this.dead.has(m.sid)) return;
    let p = this.peers.get(m.sid);
    if (m.t === 'bye') { this.dead.add(m.sid); if (p) this.lose(p); return; }
    if (p && m.t === 'hi' && p.theirs && p.theirs !== m.mine) { this.lose(p); p = null; } // they started over
    if (!p) { for (const o of [...this.peers.values()]) if (o.dev === m.dev) { this.dead.add(o.sid); this.lose(o); } p = { sid: m.sid, dev: m.dev, mine: rnd(8), theirs: null, up: false, tried: -99 }; this.peers.set(m.sid, p); } // the same person, back in a new tab
    p.heard = Date.now(); if (!p.via?.on) p.via = r;
    if (m.t === 'here') { if (!p.up) this.hi(p, r); return; }
    p.theirs = m.mine; const first = !p.up && m.theirs === p.mine; if (first || m.theirs !== p.mine || m.up === false && p.up) await this.hi(p, r, first); // also when they missed my last one; before anything else, or they'd ignore what comes next
    if (first && !p.up && this.peers.get(p.sid) === p) this.ready(p);
  }
  hi(p, r, up = p.up) { return this.tell({ t: 'hi', mine: p.mine, theirs: p.theirs, up: up || p.up }, p.sid, r); }
  ready(p) {
    p.up = true; const put = b => this.put(p, b), fast = () => p.dc?.readyState === 'open';
    p.words = new Lane(0, put, a => this.heard(p, join(...a))); p.files = new Lane(1, put, a => this.arrived(p, a), (head, n) => { if (head.length > 12) this.emit('progress', hex(head.subarray(0, 8)), Math.min(.99, n / (at32(head, 8) + 12))); });
    p.words.fast = p.files.fast = fast; this.emit('up', p.sid); if (this.sid < p.sid) this.direct(p);
  }
  lose(p) { this.peers.delete(p.sid); this.shut(p); if (p.up) { p.up = false; this.emit('down', p.sid); } }
  async put(p, b) {
    if (p.dc?.readyState === 'open') try { return p.dc.send(b); } catch {}
    const d = await this.seal(join(new Uint8Array([1]), unhex(this.sid), unhex(p.theirs), b)), r = p.via?.on ? p.via : this.relays.find(r => r.on); r?.say(`${this.topic}/${p.sid}`, d);
  }
  packet(p, b) { const l = (b[0] & 127) === 1 ? p.files : p.words; if (b[0] & 128) l.ack(at32(b, 1)); else l.hear(b); }
  heard(p, b) { const s = dec.decode(b.subarray(1)); if (b[0] === 109) return this.emit('msg', p.sid, s); const m = JSON.parse(s); if (m.nofile) this.emit('file', m.nofile, false); else this.signal(p, m).catch(() => this.shut(p)); }
  word(p, kind, s) { p.words.send(join(enc.encode(kind), enc.encode(s))); }

  // ---------- straight from one browser to the other ----------
  shut(p) { p.dc = null; const pc = p.pc; p.pc = null; pc?.close(); }
  join(p) {
    this.shut(p); const pc = p.pc = new this.rtc({ iceServers: [{ urls: STUN }] }); p.ice = [];
    pc.onicecandidate = e => { if (e.candidate && p.up) this.word(p, 's', JSON.stringify({ ice: e.candidate })); };
    pc.oniceconnectionstatechange = () => { if (p.pc === pc && pc.iceConnectionState === 'failed') this.shut(p); }; // older engines only have this one
    pc.onconnectionstatechange = () => { if (p.pc === pc && ['failed', 'closed'].includes(pc.connectionState)) this.shut(p); };
    return pc;
  }
  wire(p, dc) { dc.binaryType = 'arraybuffer'; dc.onopen = () => { p.dc = dc; p.words.pump(); p.files.pump(); }; dc.onclose = () => { if (p.dc === dc) p.dc = null; }; dc.onmessage = e => { if (!p.up) return; p.heard = Date.now(); this.packet(p, new Uint8Array(e.data)); }; if (dc.readyState === 'open') dc.onopen(); }
  async direct(p) {
    if (!this.rtc) return; p.tried = this.n ?? 0;
    try { const pc = this.join(p); this.wire(p, pc.createDataChannel('shake')); await pc.setLocalDescription(await pc.createOffer()); this.word(p, 's', JSON.stringify({ sdp: pc.localDescription })); } catch { this.shut(p); }
  }
  async signal(p, m) {
    if (!this.rtc) return;
    if (m.sdp?.type === 'offer') { const pc = this.join(p); pc.ondatachannel = e => this.wire(p, e.channel); await pc.setRemoteDescription(m.sdp); await pc.setLocalDescription(await pc.createAnswer()); this.word(p, 's', JSON.stringify({ sdp: pc.localDescription })); }
    else if (m.sdp) await p.pc?.setRemoteDescription(m.sdp);
    else if (m.ice && p.pc) { if (!p.pc.remoteDescription) { p.ice.push(m.ice); return; } await p.pc.addIceCandidate(m.ice).catch(() => {}); return; }
    for (const i of p.ice?.splice(0) ?? []) await p.pc?.addIceCandidate(i).catch(() => {});
  }

  // ---------- what the page asks for ----------
  sendBytes(ep, s) { const p = this.peers.get(ep); if (p?.up) this.word(p, 'm', s); }
  allowFiles(ep, yes) { const p = this.peers.get(ep); if (p) p.ok = yes; }
  hold(blob) { const id = rnd(8); this.staged.set(id, blob); return id; }
  sendFile(ep, staged) {
    const id = rnd(8), p = this.peers.get(ep), blob = this.staged.get(staged); if (!p?.up) return id; if (!blob) { this.word(p, 's', JSON.stringify({ nofile: id })); return id; }
    (async () => {
      for (let i = 0; i < 15 && blob.size > this.most && p.up && p.dc?.readyState !== 'open'; i++) await new Promise(r => setTimeout(r, 1000)); // give the straight way a chance first
      if (!p.up) return; if (blob.size > this.most && p.dc?.readyState !== 'open') { this.word(p, 's', JSON.stringify({ nofile: id })); return this.emit('toobig', Math.round(this.most / MB)); }
      const d = new Uint8Array(await blob.arrayBuffer()); if (p.up) p.files.send(join(unhex(id), u32(d.length), d));
    })();
    return id;
  }
  arrived(p, bits) { const all = join(...bits), id = hex(all.subarray(0, 8)); if (!p.ok || all.length !== at32(all, 8) + 12) return this.emit('file', id, false); this.came.set(id, new Blob([all.subarray(12)])); this.emit('file', id, true); }
  take(id) { const b = this.came.get(id); this.came.delete(id); return b; }
  isFar() { return true; }
  dropFile(id) { this.staged.delete(id); }
  dropIncoming(id) { this.came.delete(id); }
}
for (const n of ['notify', 'keep', 'allow', 'locate', 'leave']) Far.prototype[n] = () => {}; // only real phones have these

// Two radios as one: the phone's or Mac's own for people close by, and Far for everyone else when it's switched on.
export class Both {
  constructor(native, emit) { Object.assign(this, { native, emit }); this.blobs = new Map(); this.far = null; }
  // room: a code, or nothing to switch it off.
  reach(room, more = {}) {
    if (this.far) { const f = this.far; this.far = null; for (const p of [...f.peers.values()]) { f.peers.delete(p.sid); f.shut(p); if (p.up) this.emit('down', p.sid); } f.stop(); }
    if (!room) return; const far = this.far = new Far({ room, ...more, emit: (...a) => { if (this.far === far) a[0] === 'state' ? this.emit('online', a[1]) : this.emit(...a); } }); far.staged = this.blobs; far.start().catch(e => console.warn(e));
  }
  isFar(ep) { return !!this.far?.peers.has(ep); }
  start() { this.native.start(); }
  sendBytes(ep, s) { (this.isFar(ep) ? this.far : this.native).sendBytes(ep, s); }
  allowFiles(ep, yes) { (this.isFar(ep) ? this.far : this.native).allowFiles(ep, yes); }
  sendFile(ep, id) { return (this.isFar(ep) ? this.far : this.native).sendFile(ep, id); }
  writeFile(id, b) { return this.native.writeFile(id, b); }
  also(id, blob) { this.blobs.set(id, blob); }
  take(id) { return this.far?.take(id); }
  dropFile(id) { this.blobs.delete(id); this.native.dropFile(id); }
  dropIncoming(id) { if (this.far?.came.delete(id)) return; this.native.dropIncoming(id); }
}
