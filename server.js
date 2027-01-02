import http from 'node:http';
import https from 'node:https';
import { createHash, randomBytes } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { WebSocketServer } from 'ws';
import { Dual, GAMES } from './public/duals.js';
import { cleanName, cleanAddr, cleanPic, MAX_THINGS, cleanFont, cleanColor, cleanStatus, cleanWords, cleanCaption } from './public/names.js';

const PUBLIC = fileURLToPath(new URL('./public/', import.meta.url));
const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.png': 'image/png', '.webp': 'image/webp', '.mp3': 'audio/mpeg', '.woff2': 'font/woff2', '.webmanifest': 'application/manifest+json' };
const MB = 1024 * 1024;
const MEDIA = /^(image\/(jpeg|png|webp|gif)|video\/(mp4|webm|quicktime|3gpp)|audio\/[\w.+-]+)$/;
const idOf = key => createHash('sha256').update(key).digest('hex').slice(0, 16);

function metres(a, b) {
  const r = Math.PI / 180, x = (b.lon - a.lon) * r * Math.cos((a.lat + b.lat) / 2 * r), y = (b.lat - a.lat) * r;
  return Math.hypot(x, y) * 6371000;
}
function network(req) {
  let ip = String(req.headers['x-forwarded-for'] || '').split(',')[0].trim() || req.socket.remoteAddress || '';
  ip = ip.replace(/^::ffff:/, '');
  return ip.includes(':') ? ip.split(':').slice(0, 4).join(':') : ip; // IPv6 homes share a /64
}
// true = side by side, false = definitely apart, null = can't tell
export function nearby(a, b) {
  if (a.geo && b.geo) return metres(a.geo, b.geo) <= 150 + Math.min(a.geo.acc, 300) + Math.min(b.geo.acc, 300);
  return a.net === b.net ? true : null;
}

export function createApp({ windowMs = 2000, maxFile = 50 * MB, maxTotal = 250 * MB, keepMs = 15 * 60000, countdown = 3000, tls = null, setup = null } = {}) {
  // tls + setup are only used by local.js, where every phone is on the same Wi-Fi.
  const clients = new Map();  // id -> client
  const blobs = new Map();    // id -> { owner, type, data, timer }
  const landings = new Map(); // transfer id -> { sender, to, blob, at }
  let used = 0;

  // ---------- files, held in memory only until they land ----------
  function dropBlob(id) {
    const b = blobs.get(id);
    if (b) { clearTimeout(b.timer); used -= b.data.length; blobs.delete(id); }
  }
  function upload(req, res) {
    const fail = (code, msg) => { if (!res.headersSent) { res.writeHead(code, { connection: 'close' }); res.end(msg); } };
    const owner = clients.get(idOf(String(req.headers['x-key'] || '')));
    const type = String(req.headers['content-type'] || '').split(';')[0].trim().toLowerCase();
    if (!owner) return fail(401, 'Not connected');
    if (!MEDIA.test(type)) return fail(415, 'That kind of file is not supported');
    const chunks = []; let size = 0, done = false;
    const release = () => { if (!done) { done = true; used -= size; } };
    req.on('data', c => {
      if (done) return;
      size += c.length; used += c.length;
      if (size > maxFile) { release(); fail(413, `Too big. The limit is ${Math.round(maxFile / MB)} MB`); }
      else if (used > maxTotal) { release(); fail(503, 'SHAKE!! is busy. Try again in a minute'); }
      else chunks.push(c);
    });
    req.on('close', release);
    req.on('end', () => {
      if (done) return;
      done = true;
      const id = randomBytes(16).toString('hex');
      const timer = setTimeout(() => dropBlob(id), keepMs); timer.unref();
      blobs.set(id, { owner: owner.id, type, data: Buffer.concat(chunks), timer });
      res.writeHead(201, { 'content-type': 'application/json' }); res.end(JSON.stringify({ id }));
    });
  }
  function download(req, res, id) {
    const b = blobs.get(id);
    if (!b) { res.writeHead(404); return res.end(); }
    const total = b.data.length, h = { 'content-type': b.type, 'accept-ranges': 'bytes', 'cache-control': 'private, no-store', 'content-security-policy': 'sandbox' };
    const r = /^bytes=(\d*)-(\d*)$/.exec(req.headers.range || ''); // iPhones insist on ranges for video
    if (r && (r[1] || r[2])) {
      const start = r[1] ? +r[1] : Math.max(0, total - +r[2]);
      const end = r[1] && r[2] ? Math.min(+r[2], total - 1) : total - 1;
      if (start > end) { res.writeHead(416, { 'content-range': `bytes */${total}` }); return res.end(); }
      res.writeHead(206, { ...h, 'content-range': `bytes ${start}-${end}/${total}`, 'content-length': end - start + 1 });
      return res.end(b.data.subarray(start, end + 1));
    }
    res.writeHead(200, { ...h, 'content-length': total }); res.end(b.data);
  }

  const handler = async (req, res) => {
    res.setHeader('x-content-type-options', 'nosniff');
    res.setHeader('referrer-policy', 'no-referrer');
    const url = new URL(req.url, 'http://x').pathname;
    if (url === '/health') return res.end('ok');
    if (setup?.(url, res)) return;
    if (url === '/blob' && req.method === 'POST') return upload(req, res);
    if (url.startsWith('/blob/')) return download(req, res, url.slice(6));
    const file = path.join(PUBLIC, url === '/' ? 'index.html' : path.normalize(url));
    const type = TYPES[path.extname(file)];
    if (!file.startsWith(PUBLIC) || !type) { res.writeHead(404); return res.end(); }
    try {
      const data = await readFile(file);
      res.writeHead(200, {
        'content-type': type, 'cache-control': 'no-cache',
        'content-security-policy': "default-src 'self'; connect-src 'self' ws: wss:; img-src 'self' blob: data:; media-src 'self' blob:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'",
      });
      res.end(data);
    } catch { res.writeHead(404); res.end(); }
  };
  const server = tls ? https.createServer(tls, handler) : http.createServer(handler);

  // ---------- matching two shakes ----------
  const friends = (a, b) => a.friends.has(b.id) && b.friends.has(a.id);
  function calm(c) { clearTimeout(c.shakeTimer); c.shaking = false; }

  function shake(c) {
    if (c.dual || c.meeting) return;
    calm(c);
    const others = [...clients.values()].filter(o => o !== c && o.shaking);
    const pals = others.filter(o => friends(c, o) && (nearby(c, o) !== false || (c.addr === 'experience' && o.addr === 'experience'))) // two friends on long distance can be anywhere;
    const found = pals.length ? pals : others.filter(o => nearby(c, o) === true);
    if (found.length === 1) { calm(found[0]); return match(c, found[0]); }
    if (found.length > 1) { for (const o of [c, ...found]) { calm(o); o.send({ t: 'miss', why: 'crowd' }); } return; }
    c.shaking = true;
    c.shakeTimer = setTimeout(() => { c.shaking = false; c.send({ t: 'miss', why: c.geo || tls ? 'nobody' : 'location' }); }, windowMs);
  }
  function match(a, b) {
    if (friends(a, b)) return exchange(a, b);
    // First time: both people check the name before anything moves.
    const m = { a, b, yes: new Set() };
    m.timer = setTimeout(() => endMeeting(m, 'timeout'), 30000);
    a.meeting = b.meeting = m;
    a.send({ t: 'meet', who: b.card() }); b.send({ t: 'meet', who: a.card() });
  }
  function endMeeting(m, why) {
    clearTimeout(m.timer); m.a.meeting = m.b.meeting = null;
    if (why) for (const c of [m.a, m.b]) c.send({ t: 'nomeet', why });
  }
  function answer(c, yes) {
    const m = c.meeting; if (!m) return;
    if (!yes) return endMeeting(m, 'no');
    m.yes.add(c);
    if (m.yes.size < 2) return;
    endMeeting(m);
    m.a.friends.add(m.b.id); m.b.friends.add(m.a.id);
    exchange(m.a, m.b);
  }
  const forWho = (from, to) => from.items.filter(i => !i.to || i.to === to.id); // a reply only goes to the person it answers
  function exchange(a, b) {
    const d = [a, b].find(c => c.pick);
    for (const [me, you] of [[a, b], [b, a]]) me.send({ t: 'match', who: you.card(), sending: d ? 0 : forWho(me, you).length, getting: d ? 0 : forWho(you, me).length, held: !d && me.items.length > forWho(me, you).length });
    if (d) {
      const game = d.pick;
      for (const c of [a, b]) if (c.pick) { c.pick = null; c.send({ t: 'unloaded', left: c.items.map(i => i.n), xs: [] }); }
      return new Dual(game, a, b, { countdown });
    }
    const out = [[a, b], [b, a]].map(([from, to]) => [from, to, forWho(from, to)]);
    for (const [from, to, things] of out) {
      if (!things.length) continue;
      from.items = from.items.filter(i => !things.includes(i));
      const g = randomBytes(4).toString('hex');
      const xs = things.map(({ n, to: _, x: known, of, ...item }) => { // a reply keeps its id, so the chain it's in can find it
        const x = known && !landings.has(known) && !answerable.has(known) ? known : randomBytes(8).toString('hex');
        landings.set(x, { sender: from.id, to: to.id, blob: item.blob, at: Date.now() });
        setTimeout(() => landings.delete(x), keepMs).unref();
        to.send({ t: 'receive', x, g, n: things.length, of, from: from.card(), item });
        return x;
      });
      from.send({ t: 'unloaded', left: from.items.map(i => i.n), xs });
    }
  }
  const HEX = /^[0-9a-f]{16}$/, answerable = new Map(); // thing -> who sent it to whom, so it can be answered without a shake
  function landed(c, x) {
    const l = landings.get(x); if (!l || l.to !== c.id) return;
    landings.delete(x); if (l.blob) dropBlob(l.blob);
    answerable.set(x, { sender: l.sender, to: l.to }); if (answerable.size > 20000) answerable.delete(answerable.keys().next().value);
    clients.get(l.sender)?.send({ t: 'landed', x, direct: l.direct, who: c.card(), ms: Date.now() - l.at });
  }
  function reply(c, m) {
    const x = String(m.x), to = clients.get(String(m.to)), a = answerable.get(String(m.of)), item = ['status', 'sticker'].includes(m.item?.kind) && cleanWords(m.item);
    if (!/^[0-9a-f]{16}$/.test(x) || landings.has(x)) return;
    if (!item || !to || !friends(c, to) || a?.sender !== to.id || a.to !== c.id) return c.send({ t: 'noreply', x });
    landings.set(x, { sender: c.id, to: to.id, at: Date.now(), direct: true }); setTimeout(() => landings.delete(x), keepMs).unref();
    to.send({ t: 'receive', x, g: x.slice(0, 8), n: 1, direct: true, of: String(m.of), from: c.card(), item });
  }
  function load(c, m) {
    const want = (Array.isArray(m.items) ? m.items : []).slice(0, MAX_THINGS), old = c.items;
    c.items = want.map(i => {
      const b = ['photo', 'video', 'audio'].includes(i?.kind) && blobs.get(i.blob);
      const item = b ? b.owner === c.id && { kind: i.kind, blob: i.blob, type: b.type, size: b.data.length, cap: cleanCaption(i.cap) } : cleanWords(i);
      return item && { ...item, n: Number(i.n) || 0, to: i.to ? String(i.to) : undefined, ...(i.to && HEX.test(i.x) && HEX.test(i.of) && { x: i.x, of: i.of }) };
    }).filter(Boolean);
    c.pick = GAMES.includes(m.dual) ? m.dual : null;
    for (const i of old) if (i.blob && !c.items.some(k => k.blob === i.blob)) dropBlob(i.blob);
    c.send({ t: 'loaded', ok: c.items.length === want.length });
  }
  function profile(c, m) {
    c.name = cleanName(m.name) || 'Someone'; c.addr = cleanAddr(m.addr); c.pic = cleanPic(m.pic); c.hue = Math.abs(Math.trunc(Number(m.hue) || 0)) % 6; c.status = cleanStatus(m.status); c.font = cleanFont(m.font); c.color = cleanColor(m.color);
  }
  function locate(c, g) {
    const n = [g?.lat, g?.lon, g?.acc];
    c.geo = n.every(Number.isFinite) ? { lat: g.lat, lon: g.lon, acc: Math.abs(g.acc) } : null;
  }

  // ---------- connections ----------
  const wss = new WebSocketServer({ server, path: '/ws', maxPayload: 64 * 1024, verifyClient: ({ req, origin }) => {
    try { return !origin || new URL(origin).host === req.headers.host; } catch { return false; }
  } });
  wss.on('connection', (ws, req) => {
    let c = null, budget = 60;
    const refill = setInterval(() => { budget = 60; }, 1000);
    ws.alive = true;
    ws.on('pong', () => { ws.alive = true; });
    ws.on('error', () => {});
    ws.on('message', raw => {
      if (--budget < 0) return;
      let m; try { m = JSON.parse(raw); } catch { return; }
      if (!m || typeof m !== 'object') return;
      if (!c) {
        if (m.t !== 'hello' || typeof m.key !== 'string' || m.key.length < 20) return ws.close();
        const id = idOf(m.key), old = clients.get(id);
        if (old) { gone(old); old.ws.close(4000, 'replaced'); }
        c = { id, ws, items: [], pick: null, net: tls ? 'local' : network(req), friends: new Set((Array.isArray(m.friends) ? m.friends : []).slice(0, 1000).map(String)),
          send: o => { if (ws.readyState === 1) ws.send(JSON.stringify(o)); },
          card: () => ({ id, name: c.name, hue: c.hue, status: c.status, font: c.font, color: c.color, addr: c.addr, pic: c.pic }) };
        profile(c, m); if (!tls) locate(c, m.geo); clients.set(id, c);
        return c.send({ t: 'welcome', id, maxFile });
      }
      if (m.t === 'shake') shake(c);
      else if (m.t === 'load') load(c, m);
      else if (m.t === 'answer') answer(c, m.yes === true);
      else if (m.t === 'got') landed(c, String(m.x));
      else if (m.t === 'reply') reply(c, m);
      else if (m.t === 'jolt') c.dual?.input(c, m);
      else if (m.t === 'leave') c.dual?.end(c);
      else if (m.t === 'profile') profile(c, m);
      else if (m.t === 'geo') { if (!tls) locate(c, m.geo); }
      else if (m.t === 'unfriend') c.friends.delete(String(m.id));
    });
    ws.on('close', () => { clearInterval(refill); if (c && clients.get(c.id) === c) gone(c); });
  });
  function gone(c) {
    clients.delete(c.id); calm(c); c.dual?.end(c);
    if (c.meeting) endMeeting(c.meeting, 'no');
  }
  const beat = setInterval(() => { for (const ws of wss.clients) { if (!ws.alive) ws.terminate(); else { ws.alive = false; ws.ping(); } } }, 25000);
  server.on('close', () => clearInterval(beat));
  return { server, wss, stats: () => ({ used, blobs: blobs.size, clients: clients.size }) };
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const port = process.env.PORT || 3000;
  createApp().server.listen(port, () => console.log(`SHAKE!! is running on http://localhost:${port}`));
}
