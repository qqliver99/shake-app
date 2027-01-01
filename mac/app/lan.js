// The Mac's radio. Finds everyone on the same Wi-Fi with SHAKE!! open and keeps a link to each.
// Phones have the same thing in Lan.java. Everything after the first hello is encrypted with keys made for that one link.
// This runs in very old and very new versions of Node, so it's written plainly.
'use strict';
const dgram = require('dgram'), net = require('net'), os = require('os'), fs = require('fs'), path = require('path'), crypto = require('crypto');

const PORT = 53117, GROUP = '239.255.83.72', EVERY = 2000, BIG = 4 * 1048576, MAX_FILE = 60 * 1048576, CHUNK = 64 * 1024;
const TEXT = 1, START = 2, CHUNKS = 3, END = 4, CANCEL = 5, PING = 0;

class Lan {
  constructor(o) { // { incoming: folder, event(...), kind }
    this.incoming = o.incoming; this.event = o.event; this.kind = o.kind || 'mac'; this.port = o.port || PORT;
    this.tag = crypto.randomBytes(8).toString('hex'); // new every launch, so it can't be used to follow anyone
    this.found = new Map(); this.links = new Map(); this.trying = new Set(); this.allowed = new Set(); this.on = false; this.mode = 'wifi'; // or 'blue': then blue.js brings the links
  }
  start() {
    if (this.on) return; this.on = true;
    if (this.mode === 'blue') { this.timer = setInterval(() => this.pings(), EVERY); return void this.event('state', true, ''); }
    this.server = net.createServer(s => this.meet(s, null));
    this.server.on('error', () => this.event('state', false, 'Turn on Bluetooth and Wi-Fi'));
    const server = this.server; server.listen(0, '0.0.0.0', () => {
      if (this.server !== server) return; // switched over meanwhile
      const u = this.udp = dgram.createSocket({ type: 'udp4', reuseAddr: true });
      u.on('error', e => { console.warn('lan', e.message); try { u.close(); } catch (x) {} this.udp = null; });
      u.on('message', (b, from) => this.hear(b, from));
      u.bind(this.port, () => { try { u.setBroadcast(true); u.setMulticastTTL(1); } catch (x) {} this.joined = ''; this.tick(); this.timer = setInterval(() => this.tick(), EVERY); });
      this.event('state', true, '');
    });
  }
  stop() {
    this.on = false; clearInterval(this.timer); if (this.udp) try { this.udp.close(); } catch (x) {} this.udp = null;
    if (this.server) this.server.close(); this.server = null; for (const l of Array.from(this.links.values())) l.sock.destroy(); this.found.clear();
  }
  // Every address this Mac has on a network, and where to shout on it.
  nets() {
    const out = [], all = os.networkInterfaces();
    for (const name in all) for (const a of all[name]) if (a.family === 'IPv4' || a.family === 4) {
      const ip = a.address.split('.').map(Number), mask = a.netmask.split('.').map(Number);
      out.push({ ip: a.address, all: a.internal ? null : ip.map((x, i) => (x & mask[i]) | (~mask[i] & 255)).join('.') });
    }
    return out;
  }
  hello() { return Buffer.from(JSON.stringify({ app: 'shake', v: 1, tag: this.tag, kind: this.kind, port: this.server.address().port })); }
  tick() {
    const nets = this.nets(), key = nets.map(n => n.ip).join(), b = this.hello();
    if (!this.udp) return;
    if (key !== this.joined) { this.joined = key; for (const n of nets) try { this.udp.addMembership(GROUP, n.ip); } catch (x) {} } // again after changing Wi-Fi
    const shout = to => { try { this.udp.send(b, 0, b.length, this.port, to, () => {}); } catch (x) {} };
    for (const n of nets) { if (n.all) shout(n.all); try { this.udp.setMulticastInterface(n.ip); shout(GROUP); } catch (x) {} }
    const now = Date.now();
    for (const [tag, f] of this.found) {
      if (now - f.at > 9000) { this.found.delete(tag); continue; }
      if (this.links.has(tag) || this.trying.has(tag)) continue;
      // The Mac rings phones, because a Mac's firewall may stop phones from ringing it. Between Macs the lower tag rings. The other steps in if that hasn't worked.
      const mine = f.kind === this.kind ? this.tag < tag : this.kind === 'mac';
      if (mine || now - f.first > 6000) this.ring(tag, f);
    }
    this.pings();
  }
  pings() {
    const now = Date.now(); for (const l of this.links.values()) { if (now - l.heard > 12000) l.sock.destroy(); else this.frame(l, PING, Buffer.alloc(0)); }
  }
  hear(b, from) {
    let m; try { m = JSON.parse(b.toString()); } catch (x) { return; }
    if (!m || m.app !== 'shake' || m.v !== 1 || m.tag === this.tag || !/^[0-9a-f]{16}$/.test(m.tag) || !(m.port > 0 && m.port < 65536)) return;
    if (this.kind === 'phone' && m.kind !== 'mac') return; // phones find each other by radio
    const old = this.found.get(m.tag);
    this.found.set(m.tag, { host: from.address, port: m.port, kind: m.kind === 'mac' ? 'mac' : 'phone', at: Date.now(), first: old ? old.first : Date.now() });
    if (!old && this.udp) { const h = this.hello(); this.udp.send(h, 0, h.length, from.port, from.address, () => {}); } // some networks only carry this one way
  }
  ring(tag, f) {
    this.trying.add(tag); const s = net.connect(f.port, f.host);
    const done = () => this.trying.delete(tag); s.once('close', done); s.setTimeout(6000, () => { if (!this.links.has(tag)) s.destroy(); });
    s.once('connect', () => { if (this.on && this.mode === 'wifi') this.meet(s, tag); else s.destroy(); });
    s.on('error', () => {});
  }
  // Both sides say who they are and swap one-time public keys.
  meet(sock, expect, slow) {
    if (!slow) sock.setNoDelay(true); sock.on('error', () => {});
    const dh = crypto.createECDH('prime256v1'), pub = dh.generateKeys(), l = { sock, slow, buf: Buffer.alloc(0), ready: false, heard: Date.now(), sent: 0, got: 0, files: new Map(), out: new Map() };
    const raw = Buffer.from(JSON.stringify({ v: 1, tag: this.tag, kind: this.kind, pub: pub.toString('base64') })), n = Buffer.alloc(4); n.writeUInt32BE(raw.length, 0); sock.write(Buffer.concat([n, raw]));
    const late = setTimeout(() => { if (!l.ready) sock.destroy(); }, slow ? 15000 : 6000);
    const open = b => {
      const m = JSON.parse(b.toString()), them = Buffer.from(String(m.pub), 'base64');
      if (m.v !== 1 || !/^[0-9a-f]{16}$/.test(m.tag) || m.tag === this.tag || (expect && m.tag !== expect) || this.links.has(m.tag)) throw new Error('no');
      const shared = dh.computeSecret(them), key = (a, b) => crypto.createHash('sha256').update('shake-lan-1').update(shared).update(a).update(b).digest();
      l.write = key(pub, them); l.read = key(them, pub); l.tag = m.tag; l.ep = 'lan:' + m.tag; l.ready = true; clearTimeout(late);
      this.links.set(m.tag, l); this.trying.delete(m.tag); this.event('up', l.ep);
    };
    sock.on('data', d => {
      l.heard = Date.now(); l.buf = l.buf.length ? Buffer.concat([l.buf, d]) : d;
      try {
        while (l.buf.length >= 4) {
          const len = l.buf.readUInt32BE(0); if (len > (l.ready ? BIG : 4096)) throw new Error('big');
          if (l.buf.length < 4 + len) break;
          const f = l.buf.slice(4, 4 + len); l.buf = l.buf.slice(4 + len);
          if (!l.ready) open(f); else this.take(l, f);
        }
      } catch (e) { sock.destroy(); }
    });
    sock.on('close', () => {
      clearTimeout(late); l.gone = true; for (const id of Array.from(l.files.keys())) this.finish(l, id, false); for (const go of l.out.values()) go();
      if (l.ready && this.links.get(l.tag) === l) { this.links.delete(l.tag); this.allowed.delete(l.ep); const f = this.found.get(l.tag); if (f) f.first = Date.now(); this.event('down', l.ep); }
    });
  }
  frame(l, type, data) {
    if (l.gone) return false;
    const iv = Buffer.alloc(12); iv.writeUIntBE(l.sent++, 6, 6); const c = crypto.createCipheriv('aes-256-gcm', l.write, iv);
    const body = Buffer.concat([c.update(Buffer.concat([Buffer.from([type]), data])), c.final(), c.getAuthTag()]), n = Buffer.alloc(4); n.writeUInt32BE(body.length, 0);
    return l.sock.write(Buffer.concat([n, body]));
  }
  take(l, f) {
    const iv = Buffer.alloc(12); iv.writeUIntBE(l.got++, 6, 6); const d = crypto.createDecipheriv('aes-256-gcm', l.read, iv); d.setAuthTag(f.slice(f.length - 16));
    const b = Buffer.concat([d.update(f.slice(0, f.length - 16)), d.final()]), type = b[0], rest = b.slice(1);
    if (type === TEXT) return this.event('msg', l.ep, rest.toString());
    if (type === START) {
      const m = JSON.parse(rest.toString()), id = String(m.id); if (!/^\d{1,18}$/.test(id) || l.files.has(id)) return;
      if (!this.allowed.has(l.ep) || !(m.size >= 0 && m.size <= MAX_FILE)) return void this.frame(l, CANCEL, Buffer.from(id));
      const at = path.join(this.incoming, id); let fd; try { fd = fs.openSync(at, 'wx'); } catch (x) { return void this.frame(l, CANCEL, Buffer.from(id)); }
      l.files.set(id, { fd, size: m.size, got: 0, at, told: 0 }); return;
    }
    if (type === CHUNKS) {
      const id = String(rest.readUIntBE(2, 6)), w = l.files.get(id), data = rest.slice(8); if (!w) return;
      if (w.got + data.length > w.size) return this.finish(l, id, false);
      try { fs.writeSync(w.fd, data, 0, data.length); } catch (x) { this.frame(l, CANCEL, Buffer.from(id)); return this.finish(l, id, false); }
      w.got += data.length; if (Date.now() - w.told > 80) { w.told = Date.now(); this.event('progress', id, w.got / Math.max(1, w.size)); } return;
    }
    if (type === END) { const id = rest.toString(), w = l.files.get(id); if (w) this.finish(l, id, w.got === w.size); return; }
    if (type === CANCEL) { const id = rest.toString(), go = l.out.get(id); if (go) { l.out.delete(id); go(); } else if (l.files.has(id)) this.finish(l, id, false); }
  }
  finish(l, id, ok) { const w = l.files.get(id); l.files.delete(id); try { fs.closeSync(w.fd); if (!ok) fs.unlinkSync(w.at); } catch (x) {} this.event('file', id, ok); }

  // ---------- from the page ----------
  link(ep) { return this.links.get(String(ep).replace(/^lan:/, '')); }
  allow(ep, yes) { if (yes && this.link(ep)) this.allowed.add(ep); else this.allowed.delete(ep); }
  send(ep, text) { const l = this.link(ep); if (l) this.frame(l, TEXT, Buffer.from(String(text))); }
  // Sends a file in small pieces, so game moves and messages can slip in between. The id names it at both ends.
  sendFile(ep, file) {
    const id = String(1 + crypto.randomBytes(6).readUIntBE(0, 6)), l = this.link(ep); let fd, size;
    try { size = fs.statSync(file).size; fd = fs.openSync(file, 'r'); } catch (x) { return '0'; } // kept open, so the page may delete it once it's on its way
    if (!l) { fs.closeSync(fd); return '0'; }
    let at = 0, over = false; const num = Buffer.alloc(8); num.writeUIntBE(Number(id), 2, 6);
    const stop = () => { if (over) return; over = true; l.out.delete(id); fs.closeSync(fd); };
    l.out.set(id, stop); this.frame(l, START, Buffer.from(JSON.stringify({ id, size })));
    const next = () => {
      if (over || l.gone) return stop();
      const size = l.slow ? 2048 : CHUNK, b = Buffer.alloc(size); // small pieces over Bluetooth, so messages can slip in
      fs.read(fd, b, 0, size, at, (e, n) => {
        if (over) return; if (e || l.gone) { this.frame(l, CANCEL, Buffer.from(id)); return stop(); }
        if (!n) { this.frame(l, END, Buffer.from(id)); return stop(); }
        at += n; if (this.frame(l, CHUNKS, Buffer.concat([num, b.slice(0, n)]))) setImmediate(next); else l.sock.once('drain', next);
      });
    };
    next(); return id;
  }
}
module.exports = { Lan, PORT };
