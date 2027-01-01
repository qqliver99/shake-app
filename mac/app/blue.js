// Bluetooth instead of Wi-Fi, for when a network keeps devices apart. Only with phones: a Mac's web engine can call, but not be called.
// The page does the calling (mac/page/blue.js), because that's where the engine has Bluetooth. This side finds phones, and turns packets into a stream for lan.js, which does the rest.
// The phone's end, and what the packets are, is in Blue.java.
'use strict';
const { Duplex } = require('stream');
const AHEAD = 12; // packets on their way before the phone has to say it got some

class Pipe extends Duplex {
  constructor(say, shut) { // say(bytes), shut()
    super(); this.say = say; this.shut = shut; this.size = 20; this.sent = 0; this.acked = 0; this.heard = 0; this.rest = Buffer.alloc(0); this.then = null; this.moved = Date.now();
    this.watch = setInterval(() => { if (this.sent !== this.acked && Date.now() - this.moved > 8000) this.destroy(); }, 1000);
    say(Buffer.from([3, 1]));
  }
  hear(b) {
    if (this.destroyed) return;
    if (b[0] === 3 && b.length > 2) { this.size = Math.max(20, Math.min(512, b.readUInt16BE(1))); this.pump(); }
    else if (b[0] === 2) { const n = (b[1] + 1 - this.acked) & 255; if (n <= ((this.sent - this.acked) & 255)) { this.acked = (this.acked + n) & 255; this.moved = Date.now(); } this.pump(); }
    else if (b[0] === 1) { if (b[1] !== this.heard) return void this.destroy(); this.heard = (this.heard + 1) & 255; this.push(b.slice(2)); } // a lost piece: link again
    else if (b[0] === 4) this.destroy();
  }
  pump() {
    while (this.rest.length && ((this.sent - this.acked) & 255) < AHEAD && !this.destroyed) {
      if (this.sent === this.acked) this.moved = Date.now();
      const part = this.rest.slice(0, this.size - 2); this.rest = this.rest.slice(part.length); this.say(Buffer.concat([Buffer.from([1, this.sent]), part])); this.sent = (this.sent + 1) & 255;
    }
    if (!this.rest.length && this.then) { const go = this.then; this.then = null; go(); }
  }
  _write(b, enc, done) { this.rest = b; this.then = done; this.pump(); }
  _read() {}
  _destroy(e, done) { clearInterval(this.watch); this.then = null; this.shut(); done(e); }
}

class Blue {
  constructor(o) { Object.assign(this, o); this.on = false; this.pipes = new Map(); this.names = new Map(); this.rest = new Map(); this.n = 0; this.pick = null; this.chosen = null; } // { page(): webContents, tell(...), meet(pipe) }
  start() { if (this.on) return; this.on = true; this.look(); }
  stop() { this.on = false; clearTimeout(this.soon); this.cancel(); for (const p of Array.from(this.pipes.values())) p.destroy(); }
  cancel() { const go = this.pick; this.pick = null; if (go) try { go(''); } catch (x) {} }
  // Web pages may only look for Bluetooth things after a click, so this counts as one.
  look() {
    if (!this.on || this.looking) return; const page = this.page(); if (!page) return;
    this.looking = true; this.chosen = null; const n = ++this.n, stop = setTimeout(() => this.cancel(), 20000);
    const over = how => {
      clearTimeout(stop); this.looking = false; this.pick = null; if (how !== 'up' && this.chosen) this.rest.set(this.chosen, Date.now() + 8000); // let someone else have a go first
      if (this.on) { clearTimeout(this.soon); this.soon = setTimeout(() => this.look(), this.pipes.size ? 15000 : 1500); }
    };
    page.executeJavaScript(`window.Desk && Desk.blue ? Desk.blue.look(${n}) : 'no'`, true).then(over, () => over('no'));
  }
  found(list, pick) { // everything around with SHAKE!! open, as it turns up
    if (!this.on) return pick('');
    const d = list.find(x => !Array.from(this.names.values()).includes(x.deviceId) && !(this.rest.get(x.deviceId) > Date.now()));
    if (!d || this.chosen) { this.pick = pick; return; } this.pick = null; this.chosen = d.deviceId; pick(d.deviceId);
  }
  // ---------- from the page ----------
  up(n) {
    if (!this.on || n !== this.n || this.pipes.has(n)) return this.tell('blue', 'shut', n);
    const p = new Pipe(b => this.tell('blue', 'say', n, b.toString('base64')), () => { this.pipes.delete(n); this.names.delete(n); this.tell('blue', 'shut', n); });
    this.pipes.set(n, p); this.names.set(n, this.chosen); this.meet(p);
  }
  hear(n, b64) { const p = this.pipes.get(n); if (p) p.hear(Buffer.from(b64, 'base64')); }
  down(n) { const p = this.pipes.get(n); if (p) p.destroy(); if (this.on && !this.looking) { clearTimeout(this.soon); this.soon = setTimeout(() => this.look(), 1500); } }
}
module.exports = { Blue, Pipe };
