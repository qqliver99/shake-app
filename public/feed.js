// The Timeline. Everyone keeps their own posts, and buddies copy them when their phones are close.
// The phone that made a post keeps the real count of votes, stickers, likes and comments.
import { MAX_POSTS, STICKER_IDS, cleanName, cleanThumb, cleanWords, cleanComment, cleanCaption } from './names.js';

const MEDIA = { photo: /^image\/(jpeg|png|webp|gif)$/, video: /^video\/[\w.+-]+$/ }, ID = /^[0-9a-f]{16}$/;
export const newId = () => [...crypto.getRandomValues(new Uint8Array(8))].map(b => b.toString(16).padStart(2, '0')).join('');
const count = n => Math.min(9999, Math.max(0, Math.trunc(Number(n) || 0)));
const when = t => Math.min(Date.now(), Number(t) > 0 ? Number(t) : Date.now());
const newest = (a, b) => b.ts - a.ts;
const KEEP = 100, SHOW = 30; // comments kept on the poster's phone, and how many travel

export class Feed {
  // store: { all(), put(post), del(id) }. near(): ids of buddies in reach right now. send(id, m): false when out of reach.
  // files: { stage(blob), send(id, staged), drop(staged), fetch(file, type) }. busy(): is a shake waiting to use the radio?
  constructor({ store, me, near, send, files, busy = () => false, emit = () => {}, pause = 1200 }) {
    Object.assign(this, { store, me, near, send, files, busy, emit, pause });
    this.posts = new Map(); this.staged = new Map(); this.getting = null; this.skip = new Set();
  }
  async open() { for (const p of await this.store.all()) this.posts.set(p.id, p); this.emit({ ev: 'change' }); }
  list() { return [...this.posts.values()].sort(newest); }
  by(id) { return this.list().filter(p => id ? !p.mine && p.by === id : p.mine); }
  can(p) { return !!p.mine || this.near().includes(p.by); } // comments and SHAKE LIKE!! need the poster close by
  async save(p) { this.posts.set(p.id, p); this.emit({ ev: 'change', id: p.id }); try { await this.store.put(p); } catch { this.emit({ ev: 'full' }); } }
  remove(p) { this.posts.delete(p.id); this.emit({ ev: 'change', id: p.id }); return this.store.del(p.id).catch(() => {}); }

  // ---------- your own posts ----------
  add(post) {
    const p = { ...post, id: newId(), mine: true, ts: Date.now(), reacts: {}, comments: [] }; const saved = this.save(p);
    for (const old of this.by().slice(MAX_POSTS)) this.remove(old);
    for (const id of this.near()) { this.send(id, { op: 'post', post: this.pack(p) }); this.sendList(id); }
    return saved.then(() => p);
  }
  erase(p) { if (!p.mine) return; this.remove(p); for (const id of this.near()) this.sendList(id); }
  eraseComment(p, cid) { if (!p.mine) return; p.comments = p.comments.filter(c => c.id !== cid); this.save(p); this.share(p); }
  // clean: no watermark in the file, so it has to be added when someone saves a copy.
  pack({ id, kind, text, font, color, type, thumb, ts, cap, secs, clean }) { return { id, kind, text, font, color, type, thumb, ts, cap, secs, clean }; }
  sendList(id) { return this.send(id, { op: 'list', ids: this.by().map(p => p.id) }); }
  // Someone's own reaction is left out of the counts they get, because their phone adds it itself.
  tally(p, except) {
    const s = { up: 0, down: 0, likes: 0, stickers: {}, comments: p.comments.slice(-SHOW), said: p.comments.length };
    for (const [id, r] of Object.entries(p.reacts)) {
      if (id === except) continue;
      if (r.vote > 0) s.up++; if (r.vote < 0) s.down++; if (r.like) s.likes++; if (r.sticker) s.stickers[r.sticker] = (s.stickers[r.sticker] || 0) + 1;
    }
    return s;
  }
  share(p) { for (const id of this.near()) this.send(id, { op: 'sum', id: p.id, sum: this.tally(p, id) }); }

  // What the screen shows for a post.
  view(p) {
    if (p.mine) return { ...this.tally(p), my: p.reacts[this.me().id] || {} };
    const s = p.sum || { up: 0, down: 0, likes: 0, stickers: {}, comments: [], said: 0 }, my = p.my || {}, stickers = { ...s.stickers };
    if (my.sticker) stickers[my.sticker] = (stickers[my.sticker] || 0) + 1;
    return { ...s, up: s.up + (my.vote > 0), down: s.down + (my.vote < 0), likes: s.likes + !!my.like, stickers, my };
  }

  // ---------- reacting ----------
  // Votes and stickers work anywhere: they wait on this phone until the poster is close.
  react(p, change) {
    if (p.mine) return this.own(p, change);
    p.my = { ...p.my, ...change, waiting: true }; this.save(p); this.push(p);
  }
  // On your own post there is nobody to wait for.
  own(p, change) { const id = this.me().id; p.reacts = { ...p.reacts, [id]: { ...p.reacts[id], ...change } }; this.save(p); this.share(p); }
  push(p) { return this.send(p.by, { op: 'react', id: p.id, vote: p.my.vote || 0, sticker: p.my.sticker || '' }); }
  like(p) {
    if (p.mine) { if (this.view(p).my.like) return false; this.own(p, { like: true }); return true; }
    if (p.my?.like || !this.can(p) || !this.send(p.by, { op: 'like', id: p.id })) return false;
    p.my = { ...p.my, like: true }; this.save(p); return true;
  }
  comment(p, words) {
    const text = cleanComment(words); if (!text) return false;
    if (!p.mine) return this.can(p) && !!this.send(p.by, { op: 'comment', id: p.id, cid: newId(), text });
    this.keepComment(p, { id: this.me().id, ...this.me() }, newId(), text); return true;
  }
  keepComment(p, who, cid, text) {
    if (p.comments.some(c => c.id === cid)) return false;
    p.comments = [...p.comments, { id: cid, by: who.id, name: cleanName(who.name), hue: who.hue, text, ts: Date.now() }].slice(-KEEP);
    this.save(p); this.share(p); return true;
  }

  // ---------- when phones are close ----------
  sync(id, asked = false) {
    this.skip.clear();
    const ok = this.send(id, { op: 'ask', asked, have: this.by(id).map(p => p.id) });
    if (ok) for (const p of this.by(id)) if (p.my?.waiting) this.push(p);
    this.emit({ ev: 'near' }); return ok;
  }
  gone(id) {
    for (const [k, s] of this.staged) if (s.to === id) { this.files.drop(s.file); this.staged.delete(k); }
    if (this.getting?.by === id) this.getting = null;
    this.skip.clear(); this.emit({ ev: 'near' }); this.pull();
  }
  forget(id) { for (const p of this.by(id)) this.remove(p); }

  hear(who, m) {
    const mine = this.posts.get(m.id)?.mine ? this.posts.get(m.id) : null, theirs = this.posts.get(m.id)?.by === who.id ? this.posts.get(m.id) : null;
    if (m.op === 'ask') {
      const have = new Set(Array.isArray(m.have) ? m.have : []); this.send(who.id, { op: 'list', asked: !!m.asked, ids: this.by().map(p => p.id) });
      for (const p of this.by()) { if (!have.has(p.id)) this.send(who.id, { op: 'post', post: this.pack(p) }); this.send(who.id, { op: 'sum', id: p.id, sum: this.tally(p, who.id) }); }
    } else if (m.op === 'list' && Array.isArray(m.ids)) {
      const ids = m.ids.slice(0, MAX_POSTS), had = this.by(who.id);
      for (const p of had) if (!ids.includes(p.id)) this.remove(p);
      if ('asked' in m) this.emit({ ev: 'synced', who, asked: m.asked, fresh: ids.filter(id => !had.some(p => p.id === id)).length });
      this.pull();
    } else if (m.op === 'post') this.take(who, m.post);
    else if (m.op === 'sum' && theirs) this.count(theirs, m.sum);
    else if (m.op === 'ok' && theirs?.my) { if ((theirs.my.vote || 0) === m.vote && (theirs.my.sticker || '') === m.sticker) { theirs.my = { ...theirs.my, waiting: false }; this.save(theirs); } }
    else if (m.op === 'file') this.arrive(who, m);
    else if (m.op === 'gotfile') { const k = who.id + m.id, s = this.staged.get(k); if (s) { this.files.drop(s.file); this.staged.delete(k); } }
    else if (!mine) { if (m.op === 'want') this.send(who.id, { op: 'file', id: m.id, file: null }); }
    else if (m.op === 'want') return this.give(who, mine);
    else if (m.op === 'react') {
      const r = mine.reacts[who.id] || {}, vote = Math.sign(Number(m.vote) || 0), sticker = STICKER_IDS.includes(m.sticker) ? m.sticker : '';
      if (sticker && sticker !== r.sticker) this.emit({ ev: 'reacted', who, what: 'sticker', p: mine });
      mine.reacts = { ...mine.reacts, [who.id]: { ...r, vote, sticker } }; this.save(mine); this.share(mine); this.send(who.id, { op: 'ok', id: mine.id, vote, sticker });
    } else if (m.op === 'like') {
      const r = mine.reacts[who.id] || {}; if (r.like) return;
      mine.reacts = { ...mine.reacts, [who.id]: { ...r, like: true } }; this.save(mine); this.share(mine); this.emit({ ev: 'reacted', who, what: 'like', p: mine });
    } else if (m.op === 'comment' && ID.test(m.cid)) {
      const text = cleanComment(m.text); if (text && this.keepComment(mine, who, m.cid, text)) this.emit({ ev: 'reacted', who, what: 'comment', text, p: mine });
    }
  }
  take(who, i) {
    if (!i || !ID.test(i.id) || this.posts.has(i.id)) return;
    const words = i.kind === 'photo' || i.kind === 'video' ? MEDIA[i.kind].test(i.type) && { kind: i.kind, type: i.type, thumb: cleanThumb(i.thumb), cap: cleanCaption(i.cap), secs: count(i.secs), clean: i.clean === true } : cleanWords({ kind: i.kind, text: i.text, font: i.font, color: i.color });
    if (!words) return;
    const p = { ...words, id: i.id, by: who.id, from: who, ts: when(i.ts), my: {} }; this.save(p);
    for (const old of this.by(who.id).slice(MAX_POSTS)) this.remove(old);
    this.emit({ ev: 'new', p }); this.pull();
  }
  count(p, s) {
    if (!s || typeof s !== 'object') return;
    const comments = (Array.isArray(s.comments) ? s.comments : []).slice(-SHOW).filter(c => c && ID.test(c.id)).map(c => ({ id: c.id, by: String(c.by).slice(0, 16), name: cleanName(c.name) || 'Someone', hue: count(c.hue) % 6, text: cleanComment(c.text), ts: when(c.ts) }));
    p.sum = { up: count(s.up), down: count(s.down), likes: count(s.likes), comments, said: count(s.said), stickers: Object.fromEntries(STICKER_IDS.filter(id => count(s.stickers?.[id])).map(id => [id, count(s.stickers[id])])) };
    this.save(p);
  }

  // ---------- photos and videos ----------
  // One at a time, and never while an envelope is waiting to go: a shake always comes first.
  pull() {
    if (this.getting) return;
    const near = this.near(), p = this.list().find(p => !p.mine && p.type && !p.blob && !this.skip.has(p.id) && near.includes(p.by)); if (!p) return;
    if (this.busy()) { clearTimeout(this.later); this.later = setTimeout(() => this.pull(), this.pause); this.later.unref?.(); return; }
    this.getting = { id: p.id, by: p.by }; if (!this.send(p.by, { op: 'want', id: p.id })) this.getting = null;
  }
  async give(who, p) {
    while (this.busy()) await new Promise(r => setTimeout(r, this.pause));
    const k = who.id + p.id; if (this.staged.has(k) || !this.near().includes(who.id)) return;
    let file = null; const s = { to: who.id }; this.staged.set(k, s);
    try { s.file = await this.files.stage(p.blob); if (this.staged.get(k) !== s) return this.files.drop(s.file); file = this.files.send(who.id, s.file); } catch { this.staged.delete(k); }
    this.send(who.id, { op: 'file', id: p.id, file });
  }
  async arrive(who, m) {
    const g = this.getting; if (g?.id !== m.id || g.by !== who.id || g.file) return;
    const p = this.posts.get(m.id); g.file = m.file;
    try { if (!m.file || !p) throw 0; const blob = await this.files.fetch(String(m.file), p.type); if (this.posts.has(p.id)) { p.blob = blob; await this.save(p); } }
    catch { this.skip.add(m.id); }
    this.send(who.id, { op: 'gotfile', id: m.id });
    if (this.getting === g) this.getting = null; this.pull();
  }
}
