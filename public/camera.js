// The camera, and the editor for drawing, text and filters.
import { FILTERS, painter } from './filters.js';
import { madeOn, signed } from './made.js';
import { ZERO_END, zeroArt, zeroEnd } from './zeroend.js';
import { el, fontRow, colorRow, stickerBtns } from './ui.js';
import { STICKERS, stickerUrl } from './stickers.js';
import { FONTS, CAPTION_MAX } from './names.js';
import { buzz, play, soft, hush, render } from './sounds.js';
import { T } from './lang.js';

export const MAX_RECORD = 30, MAX_EDIT = 60;
// Level 4.0 so full-HD phone cameras fit; the hardware formats come first because they keep up.
const recType = () => ['video/mp4;codecs=avc1.42E028,mp4a.40.2', 'video/mp4', 'video/webm;codecs=h264,opus', 'video/webm;codecs=vp8,opus', 'video/webm'].find(t => MediaRecorder.isTypeSupported(t));
const plain = t => (t || 'video/webm').split(';')[0];
const toJpeg = c => new Promise((ok, no) => c.toBlob(b => b ? ok(b) : no(new Error('photo')), 'image/jpeg', .88));
const roundBtn = (id, label, path, onclick) => { const b = el('button', { id, className: 'round', ariaLabel: label, onclick }); b.innerHTML = `<svg viewBox="0 0 24 24" aria-hidden="true">${path}</svg>`; return b; };
const X = '<path d="M5 5l14 14M19 5 5 19"/>';
const TICK = '<path d="M5 12.5l4.5 4.5L19 7.5"/>';

let closeNow = null;
export const cameraBusy = () => !!closeNow;
export function closeCamera() { closeNow?.(); }
const full = yes => window.Native?.fullscreen?.(yes); // hides the phone's own bars
// Slides a full-screen view away, then removes it.
const leave = box => { if (!box) return; box.classList.add('out'); box.inert = true; setTimeout(() => box.remove(), 230); };

// Tap for a photo, hold for a video. Resolves with { kind, blob, secs } or null.
// from: where the finger was, so the camera opens out of that spot.
export function takeShot(say, from) {
  return new Promise(done => {
    let stream, rec, back = !window.Desk, hold, t0, tick, over = false, busy = false;
    const view = el('video', { muted: true, playsInline: true, autoplay: true }), clock = el('b', { id: 'clock' }, T('Tap for a photo, hold for a video'));
    const shutter = el('button', { id: 'shutter', ariaLabel: T('Tap for a photo, hold for a video'), disabled: true });
    const flip = roundBtn('flip', T('Flip camera'), '<path d="M4 9a8 8 0 0 1 14-3l2 2M20 3v5h-5M20 15a8 8 0 0 1-14 3l-2-2M4 21v-5h5"/>', () => { if (!rec && !busy) { play('flip'); back = !back; open(); } });
    if (window.Desk) flip.hidden = true; // a Mac has one camera, and it looks at you
    const box = el('section', { id: 'cam', role: 'dialog', ariaLabel: T('Camera') }, view,
      el('div', { className: 'camTop' }, roundBtn('camClose', T('Close'), X, () => finish(null)), flip),
      el('div', { className: 'camLow' }, clock, shutter));
    const off = () => { stream?.getTracks().forEach(t => t.stop()); stream = null; };
    const finish = r => { if (over) return; over = true; closeNow = null; clearTimeout(hold); clearInterval(tick); hush(false); if (!r) { full(false); soft('close'); } else if (r.kind === 'video') play('stop'); box.classList.add(r ? 'taken' : 'shut'); if (!r && rec?.state === 'recording') { rec.onstop = null; rec.stop(); } off(); view.srcObject = null; leave(box); done(r); };
    closeNow = () => finish(null);
    async function open() {
      busy = true; shutter.disabled = true; view.classList.remove('on'); off(); view.srcObject = null;
      const video = { facingMode: back ? 'environment' : 'user', width: { ideal: 1920 }, height: { ideal: 1080 }, frameRate: { ideal: 30 } };
      const get = c => navigator.mediaDevices.getUserMedia(c);
      let s;
      try { s = await get({ video, audio: { echoCancellation: false } }).catch(() => get({ video })).catch(() => get({ video: true })); }
      catch { busy = false; if (!over) { say(T('Allow the camera for SHAKE!! to use it.')); finish(null); } return; }
      if (over) return s.getTracks().forEach(t => t.stop());
      stream = s; view.classList.toggle('mirror', !back); view.srcObject = s;
      if (!view.videoWidth) await new Promise(r => { view.onloadeddata = r; setTimeout(r, 4000); });
      await view.play().catch(() => {});
      busy = false; if (over) return; view.classList.add('on'); shutter.disabled = false;
    }
    async function photo() {
      if (busy || !view.videoWidth) return; busy = true; shutter.disabled = true;
      // Keep exactly the part that was on screen.
      const vw = view.videoWidth, vh = view.videoHeight, r = view.getBoundingClientRect(), k = Math.max(r.width / vw, r.height / vh), w = Math.round(r.width / k), h = Math.round(r.height / k);
      const c = el('canvas', { width: w, height: h }), g = c.getContext('2d');
      if (!back) { g.translate(w, 0); g.scale(-1, 1); }
      g.drawImage(view, (vw - w) / 2, (vh - h) / 2, w, h, 0, 0, w, h); view.pause();
      box.append(el('i', { className: 'flash' })); play('shutter'); buzz(20);
      try { const blob = await toJpeg(c); finish({ kind: 'photo', blob }); } catch { say(T('That photo didn’t work. Try again.')); finish(null); }
    }
    function record() {
      hold = null; const parts = []; let type;
      try { type = recType(); rec = new MediaRecorder(stream, { mimeType: type, videoBitsPerSecond: 3500000 }); hush(true); rec.start(500); } catch { hush(false); rec = null; return say(T('This phone can’t record video here.')); }
      rec.ondataavailable = e => { if (e.data.size) parts.push(e.data); };
      rec.onstop = () => { const blob = new Blob(parts, { type: plain(rec.mimeType || type) }); if (!blob.size) { say(T('That video didn’t record. Try again.')); return finish(null); } finish({ kind: 'video', blob, secs: (performance.now() - t0) / 1000 }); };
      t0 = performance.now(); shutter.classList.add('rec'); flip.hidden = true; buzz(40);
      const show = () => { const s = (performance.now() - t0) / 1000; clock.textContent = T('{0} of {1}', Math.floor(s), MAX_RECORD); if (s >= MAX_RECORD) stop(); };
      show(); tick = setInterval(show, 200);
    }
    const stop = () => { clearInterval(tick); if (rec?.state === 'recording') rec.stop(); };
    const letGo = () => setTimeout(stop, Math.max(0, 700 - (performance.now() - t0)));
    shutter.onpointerdown = e => { e.preventDefault(); if (rec || busy || shutter.disabled) return; try { shutter.setPointerCapture(e.pointerId); } catch {} hold = setTimeout(record, 280); };
    shutter.onpointerup = () => { if (rec) letGo(); else if (hold) { clearTimeout(hold); hold = null; photo(); } };
    shutter.onpointercancel = () => { clearTimeout(hold); hold = null; if (rec) letGo(); };
    box.oncontextmenu = e => e.preventDefault();
    shutter.onclick = e => { if (e.detail === 0 && !rec && !shutter.disabled) photo(); }; // keyboard and screen readers
    if (from) { box.style.setProperty('--x', from.x + 'px'); box.style.setProperty('--y', from.y + 'px'); }
    full(true); document.body.append(box); open();
  });
}

function lines(g, text, max) {
  const out = []; let line = '';
  for (const w of text.split(/\s+/)) { const next = line ? line + ' ' + w : w; if (line && g.measureText(next).width > max) { out.push(line); line = w; } else line = next; }
  return line ? [...out, line] : out;
}

// ---------- the SHAKE!! mark and the clip at the end of videos ----------
function logo(c, x, y, px, shade) {
  c.save(); c.translate(x, y); c.rotate(-.07); c.textAlign = 'center'; c.textBaseline = 'middle'; c.lineJoin = 'round'; c.font = `${px}px Bowlby, Impact, sans-serif`;
  c.fillStyle = shade; c.fillText('SHAKE!!', px * .06, px * .06);
  if (shade === '#fff') { c.strokeStyle = shade; c.lineWidth = px * .16; c.strokeText('SHAKE!!', 0, 0); }
  c.fillStyle = '#e5133f'; c.fillText('SHAKE!!', 0, 0); c.restore();
}
const art = {}; for (const id in STICKERS) { art[id] = new Image(); art[id].src = stickerUrl(id); }
const badge = new Image(); badge.src = '/icon-192.png';
const zeroLogo = new Image(); zeroLogo.src = '/zero-logo.png';
// The mark on what was made with SHAKE ZERO!!, the way that app draws it (Pics.java).
function stampZero(c, w, h, who) {
  const u = Math.min(w, h) / 100, x = w - 3 * u, y = h - 3 * u; c.save(); c.textAlign = 'right'; c.textBaseline = 'alphabetic'; c.fillStyle = '#fff'; c.shadowColor = '#000c'; c.shadowBlur = 1.2 * u; c.shadowOffsetY = .3 * u;
  c.font = `700 ${3.6 * u}px system-ui, sans-serif`; c.fillText(who, x, y); c.font = `700 ${6 * u}px system-ui, sans-serif`; c.fillText('SHAKE ZERO!!', x, y - 5 * u);
  if (zeroLogo.naturalWidth) c.drawImage(zeroLogo, x - c.measureText('SHAKE ZERO!!').width - 11 * u, y - 12 * u, 10 * u, 10 * u); c.restore();
}
// Bottom right corner: the app icon and the logo, with the sender's username and address under it.
function stampMark(c, w, h, who, zero) {
  if (zero) return stampZero(c, w, h, who);
  const u = Math.min(w, h) / 100; let px = 4 * u;
  c.save(); c.font = `700 ${px}px system-ui, sans-serif`; const wide = c.measureText(who).width;
  if (wide > w - 8 * u) { px *= (w - 8 * u) / wide; c.font = `700 ${px}px system-ui, sans-serif`; }
  const tw = c.measureText(who).width, right = w - 4 * u, base = h - 4 * u;
  c.font = `${9 * u}px Bowlby, Impact, sans-serif`; const lw = c.measureText('SHAKE!!').width;
  const mid = base - px - 7.5 * u, side = 11 * u, left = right - lw - 2.5 * u - side;
  c.globalAlpha = .92; logo(c, right - lw / 2, mid, 9 * u, '#fff');
  if (badge.naturalWidth) { // the app icon with rounded corners and a white rim
    const box = (x, y, s, r) => { c.beginPath(); c.moveTo(x + r, y); c.arcTo(x + s, y, x + s, y + s, r); c.arcTo(x + s, y + s, x, y + s, r); c.arcTo(x, y + s, x, y, r); c.arcTo(x, y, x + s, y, r); c.closePath(); };
    const rim = .7 * u; c.save(); c.fillStyle = '#fff'; box(left - rim, mid - side / 2 - rim, side + 2 * rim, 3.2 * u); c.fill();
    box(left, mid - side / 2, side, 2.6 * u); c.clip(); c.drawImage(badge, left, mid - side / 2, side, side); c.restore();
  }
  c.font = `700 ${px}px system-ui, sans-serif`; c.textAlign = 'left'; c.textBaseline = 'alphabetic'; c.lineJoin = 'round';
  c.strokeStyle = '#1a1208'; c.lineWidth = px * .22; c.strokeText(who, right - tw, base); c.fillStyle = '#fff'; c.fillText(who, right - tw, base); c.restore();
}
// A video ends with the clip and the jingle of the app that made it: 'shake' or 'zero'. endLength also gets what the clip needs.
let zeroPics = null; export async function endLength(app) { if (app !== 'zero') { await artReady(); return 2200; } zeroPics = await zeroArt(); return ZERO_END; }
export function endClip(c, w, h, ms, app) {
  if (app === 'zero') return zeroEnd(c, w, h, ms, zeroPics);
  const u = Math.min(w, h) / 100, pop = Math.min(1, ms / 220), shake = ms < 1100 ? Math.sin(ms / 28) * 3 * u * (1 - ms / 1100) : 0;
  c.save(); c.fillStyle = '#ffd400'; c.fillRect(0, 0, w, h); c.translate(w / 2 + shake, h / 2); c.scale(.7 + .3 * pop, .7 + .3 * pop);
  c.fillStyle = '#1a1208'; c.textAlign = 'center'; c.textBaseline = 'middle'; c.font = `${7 * u}px Bowlby, Impact, sans-serif`; c.fillText('Viewed on', 0, -14 * u);
  logo(c, 0, 0, 17 * u, '#1a1208'); c.restore();
}
// The mark as a picture, for SHAKE ZERO!! (zero/ending.cjs).
export async function shakeMark() { await artReady(); const all = el('canvas', { width: 600, height: 600 }), mark = el('canvas', { width: 420, height: 90 }); stampMark(all.getContext('2d'), 600, 600, ''); mark.getContext('2d').drawImage(all, -168, -465); return mark; }

// Plays a video through once and records it again with whatever paint() puts on top, then the end clip.
// sound: { dest, ac }, kept between goes, because a video can only be wired up for sound once.
async function film(src, W, H, paint, { end, sound, progress, stopped }) {
  const long = end && await endLength(end);
  src.pause(); src.loop = false; src.muted = false; src.currentTime = 0;
  const c = el('canvas', { width: W, height: H }), cg = c.getContext('2d', { alpha: false }); paint(cg);
  const out = c.captureStream(30);
  try { if (!sound.dest) { sound.ac = new AudioContext(); sound.dest = sound.ac.createMediaStreamDestination(); sound.ac.createMediaElementSource(src).connect(sound.dest); } await sound.ac.resume(); sound.dest.stream.getAudioTracks().forEach(t => out.addTrack(t.clone())); } catch { src.muted = true; }
  const type = recType(), rec = new MediaRecorder(out, { mimeType: type, videoBitsPerSecond: 3500000 }), parts = [];
  rec.ondataavailable = e => { if (e.data.size) parts.push(e.data); };
  rec.start(500);
  // Leaving the app pauses the work; coming back carries on.
  const away = () => { if (document.hidden) { src.pause(); sound.ac?.suspend(); if (rec.state === 'recording') rec.pause(); } else { sound.ac?.resume(); if (rec.state === 'paused') rec.resume(); if (!src.ended) src.play().catch(() => {}); } };
  document.addEventListener('visibilitychange', away);
  try {
    await new Promise((ok, no) => {
      src.onerror = no; let seenAt = -1, since = performance.now(); // gives up only if the video truly stops, however slow the phone
      const watch = setInterval(() => { if (stopped()) { clearInterval(watch); no(new Error('stopped')); } else if (document.hidden || src.currentTime !== seenAt) { seenAt = src.currentTime; since = performance.now(); } else if (performance.now() - since > 6000) { clearInterval(watch); no(new Error('stuck')); } }, 500);
      src.onended = () => { clearInterval(watch); ok(); };
      const step = () => { if (stopped()) { clearInterval(watch); return no(new Error('stopped')); } if (src.ended) return; paint(cg); progress(src.currentTime); requestAnimationFrame(step); };
      src.play().then(step, no);
    });
    if (end) await new Promise((ok, no) => {
      let ms = 0, last = performance.now(); try { if (sound.dest) render(sound.ac, end === 'zero' ? 'zeroJingle' : 'jingle', 0, sound.dest); } catch {} // into the video, not the speaker
      const step = now => { if (stopped()) return no(new Error('stopped')); ms += Math.min(100, Math.max(0, now - last)); last = now; endClip(cg, W, H, ms, end); if (ms >= long) return ok(); requestAnimationFrame(step); };
      requestAnimationFrame(step);
    });
  } finally { document.removeEventListener('visibilitychange', away); src.onended = src.onerror = null; await new Promise(r => { rec.onstop = r; rec.state === 'inactive' ? r() : rec.stop(); }); out.getTracks().forEach(t => t.stop()); }
  const b = new Blob(parts, { type: plain(rec.mimeType || type) }); if (!b.size) throw new Error('empty'); return b;
}
const artReady = () => Promise.all(['700 40px "Shake Classic"', '700 40px "Shake Wide"', '40px Bowlby'].map(f => document.fonts.load(f)).concat([badge, zeroLogo, ...Object.values(art)].map(i => i.decode().catch(() => {}))));
const sized = (w, h, most) => { const k = Math.min(1, most / Math.max(w, h)); return [w, h].map(n => Math.max(2, Math.round(n * k / 2) * 2)); };
// A copy of a clean photo or video with the mark of whoever made it. What already has a mark stays as it is. src: the <video> to play it in, while the person waits.
export async function markCopy(blob, kind, who, { src, progress, stopped, zero } = {}) {
  if (await madeOn(blob)) return blob; await artReady(); const url = URL.createObjectURL(blob), app = zero ? 'zero' : 'shake';
  try {
    if (kind === 'photo') {
      const img = el('img', { src: url }); await img.decode(); const W = img.naturalWidth, H = img.naturalHeight, c = el('canvas', { width: W, height: H }), g = c.getContext('2d');
      g.fillStyle = '#fff'; g.fillRect(0, 0, W, H); g.drawImage(img, 0, 0); stampMark(g, W, H, who, zero); return signed(await toJpeg(c), app);
    }
    await new Promise((ok, no) => { src.onloadeddata = ok; src.onerror = no; setTimeout(no, 10000); src.src = url; src.load(); });
    const [W, H] = sized(src.videoWidth, src.videoHeight, 1280), mark = el('canvas', { width: W, height: H }), sound = {}; stampMark(mark.getContext('2d'), W, H, who, zero);
    try { return signed(await film(src, W, H, c => { c.drawImage(src, 0, 0, W, H); c.drawImage(mark, 0, 0); }, { end: app, sound, progress, stopped }), app); } finally { sound.ac?.close(); src.pause(); }
  } finally { URL.revokeObjectURL(url); }
}

const P = { // the editor's own icons
  filters: '<circle cx="12" cy="8.500" r="5"/><circle cx="8" cy="15" r="5"/><circle cx="16" cy="15" r="5"/>',
  draw: '<path d="M4 20l1.200-4.800L16 4.400a2.200 2.200 0 0 1 3.200 0l.4.4a2.200 2.200 0 0 1 0 3.200L8.800 18.800zM14 6.500l3.500 3.500"/>',
  text: '<path d="M5 7V4.500h14V7M12 4.500v15M9 19.500h6"/>',
  stickers: '<path d="M20 13V7a3 3 0 0 0-3-3H7a3 3 0 0 0-3 3v10a3 3 0 0 0 3 3h6zM20 13h-4a3 3 0 0 0-3 3v4M8.500 9v.5M15 9v.5M8.500 13a4 4 0 0 0 3.500 1.500"/>',
  save: '<path d="M12 4v11M7 10.500l5 5 5-5M5 20h14"/>',
  go: '<path d="M4 12h15M13 5.500l6.500 6.500-6.500 6.500"/>',
};
const pic = k => { const t = document.createElement('template'); t.innerHTML = `<svg viewBox="0 0 24 24" aria-hidden="true">${P[k]}</svg>`; return t.content.firstChild; };
const railBtn = (id, k, label, props) => el('button', { id, className: 'railBtn', ...props }, el('i', {}, pic(k)), label);

// Resolves with { blob, kind, cap, secs }, or null if closed. An envelope gets the marked file; a post gets the clean one.
// keep(blob, kind) saves a marked copy to the phone and says how that went.
export function editShot({ kind, blob, secs }, who, say, keep, post = false) {
  return new Promise(async done => {
    const url = URL.createObjectURL(blob), video = kind === 'video', before = await madeOn(blob).catch(() => null); // made with one of the apps before: it has its mark and ending already
    const src = video ? el('video', { src: url, muted: true, loop: true, playsInline: true, preload: 'auto' }) : el('img', { src: url, alt: '' });
    const fromCamera = video && !!secs, wire = {}, made = {}; let cap = '', over = false, paint = null, tool = null, filter = 0, cur = null, baking = false, box; const marks = [], texts = [];
    const finish = r => { if (over) return; over = true; closeNow = null; full(false); wire.ac?.close(); if (video) src.pause(); leave(box); setTimeout(() => { paint?.close(); if (video) { src.removeAttribute('src'); src.load(); } URL.revokeObjectURL(url); }, 400); done(r); };
    closeNow = () => finish(null); full(true);
    try {
      if (video) await new Promise((ok, no) => { src.onloadeddata = ok; src.onerror = no; setTimeout(no, 10000); src.load(); });
      else await src.decode();
      await artReady();
    } catch { if (!over) { say(video ? T('This phone can’t play that video.') : T('Couldn’t open that photo.')); finish(null); } return; }
    if (over) return;
    const w0 = video ? src.videoWidth : src.naturalWidth, h0 = video ? src.videoHeight : src.naturalHeight, [W, H] = sized(w0, h0, video ? 1280 : 1600);
    const unit = Math.min(W, H) / 100;
    // The picture's size on screen is fixed now, so the keyboard can't squash it later.
    const sw = document.documentElement.clientWidth, sh = Math.max(innerHeight, document.documentElement.clientHeight), a = W / H / (sw / sh);
    const scale = a > .72 && a < 1.4 ? Math.max(sw / W, sh / H) : Math.min(sw / W, sh / H), seen = Math.min(1, sw / (W * scale));
    const canvas = el('canvas', { id: 'canvas', width: W, height: H }), g = canvas.getContext('2d');
    if (video && !(secs = Number.isFinite(src.duration) ? src.duration : secs)) secs = MAX_EDIT + 1;
    const canEdit = !video || secs <= MAX_EDIT;

    // One painter makes both what's on screen and the finished file, so they always match. Without it (very old phones) there are no filters.
    let strong = 1, still = null; if (canEdit) paint = painter(W, H);
    const board = el('div', { id: 'board', style: `width:${W * scale}px;height:${H * scale}px;left:${(sw - W * scale) / 2}px;top:${(sh - H * scale) / 2}px` }, src, canvas);
    // What the painter looks at: a photo is shrunk once, a big video every frame.
    const from = () => { if (!video || Math.max(w0, h0) > 2048) { if (!still || video) { still ??= el('canvas', { width: W, height: H }); const c = still.getContext('2d'); if (!video) { c.fillStyle = '#fff'; c.fillRect(0, 0, W, H); } c.drawImage(src, 0, 0, W, H); } return still; } return src; };
    // The picture with its filter, W by H. Phones may take the graphics away while the app is in the background; then it starts over.
    function look() { if (!filter) return src; if (paint.lost()) { const p = painter(W, H); if (!p) throw new Error('filters'); paint.canvas.replaceWith(p.canvas); paint = p; } return paint.draw(from(), FILTERS[filter], strong, video ? src.currentTime : 1); }
    let running = false;
    function wear() {
      if (!filter) { paint?.canvas.remove(); return; }
      if (!baking) try { look(); } catch {} if (!paint.canvas.isConnected) src.after(paint.canvas);
      if (video && !running) { running = true; const next = () => { if (over || !filter) { running = false; return; } if (!baking && src.readyState > 1) try { look(); } catch {} src.requestVideoFrameCallback ? src.requestVideoFrameCallback(next) : requestAnimationFrame(next); }; src.requestVideoFrameCallback ? src.requestVideoFrameCallback(next) : requestAnimationFrame(next); }
    }
    function extras(c, skip) {
      c.lineCap = c.lineJoin = 'round';
      for (const m of marks) { c.strokeStyle = m.color; c.lineWidth = m.size * unit; c.beginPath(); m.pts.forEach(([x, y], i) => i ? c.lineTo(x, y) : c.moveTo(x, y)); if (m.pts.length === 1) c.lineTo(m.pts[0][0] + .1, m.pts[0][1]); c.stroke(); }
      c.textAlign = 'center'; c.textBaseline = 'middle';
      for (const t of texts) {
        if (t === skip) continue;
        if (t.sticker) { t.w = t.h = t.size * unit; c.drawImage(art[t.sticker], t.x - t.w / 2, t.y - t.h / 2, t.w, t.h); continue; }
        const px = t.size * unit; c.font = `700 ${px}px ${FONTS[t.font].css}`; c.fillStyle = t.color;
        const ls = lines(c, t.text, W * seen * .9); t.w = Math.max(px, ...ls.map(l => c.measureText(l).width)); t.h = Math.max(1, ls.length) * px * 1.15;
        ls.forEach((l, i) => c.fillText(l, t.x, t.y + (i - (ls.length - 1) / 2) * px * 1.15));
      }
    }
    let queued = false;
    const redraw = () => { if (queued) return; queued = true; requestAnimationFrame(() => { queued = false; if (!over && !baking) { g.clearRect(0, 0, W, H); extras(g, tool === 'text' ? cur : null); } }); };

    // ---------- tools ----------
    const panel = el('div', { id: 'panel' }), tools = el('div', { className: 'tools' }), rail = el('div', { className: 'rail' }), writer = el('div', { id: 'writer', hidden: true });
    let ink = '#ff5fa8', pen = 1.6;
    const small = paint && painter(72, 72), chips = small ? FILTERS.map((f, i) => {
      const s = 72, c = el('canvas', { width: s, height: s }), m = Math.min(w0, h0), sq = el('canvas', { width: s, height: s });
      sq.getContext('2d').drawImage(src, (w0 - m) / 2, (h0 - m) / 2, m, m, 0, 0, s, s); c.getContext('2d').drawImage(small.draw(sq, f, 1, 1), 0, 0);
      return el('button', { id: 'filter-' + f.name, onclick: () => { filter = i; play('pick', i % 6); wear(); panels(); } }, c, T(f.name));
    }) : []; small?.close();
    function panels() {
      const set = [chips.length && ['filters', 'Filters'], ['draw', 'Draw'], ['text', 'Text'], ['stickers', 'Stickers']].filter(Boolean);
      tools.replaceChildren(...(canEdit ? set.map(([t, n]) => railBtn('tool-' + t, t, T(n), { ariaPressed: String(tool === t), onclick: () => { cur = null; if (t === 'text') return write(null); tool = tool === t ? null : t; panels(); } })) : []));
      const strip = panel.querySelector('.strip')?.scrollLeft, p = canEdit ? [] : [el('span', {}, T('Editing works on videos up to {0} seconds.', MAX_EDIT))];
      if (tool === 'filters') { chips.forEach((c, i) => c.setAttribute('aria-pressed', i === filter)); if (filter) p.push(el('div', { className: 'row' }, el('input', { type: 'range', id: 'strong', min: .1, max: 1, step: .05, value: strong, ariaLabel: T('Strength'), oninput: e => { strong = +e.target.value; wear(); } }))); p.push(el('div', { className: 'strip' }, ...chips)); }
      if (tool === 'draw') p.push(colorRow(ink, c => { ink = c; }), el('div', { className: 'row' }, el('input', { type: 'range', min: .6, max: 6, step: .2, value: pen, ariaLabel: T('Brush size'), oninput: e => { pen = +e.target.value; } }), el('button', { id: 'undo', onclick: () => { play('out'); marks.pop(); redraw(); } }, T('Undo'))));
      if (tool === 'stickers') {
        // Tap one to add it, drag it into place; the last one touched can be resized or deleted.
        if (cur) { const it = cur; p.push(el('div', { className: 'row' }, el('input', { type: 'range', min: 12, max: 90, step: 1, value: it.size, id: 'stickerSize', ariaLabel: T('Sticker size'), oninput: e => { it.size = +e.target.value; redraw(); } }), el('button', { id: 'stickerDelete', onclick: () => { play('out'); texts.splice(texts.indexOf(it), 1); cur = null; panels(); redraw(); } }, T('Delete')))); }
        p.push(el('div', { className: 'strip' }, ...stickerBtns(id => { cur = { sticker: id, x: W / 2 + (texts.length % 3 - 1) * 12 * unit, y: H * .4 + (texts.length % 2) * 12 * unit, size: 34 }; texts.push(cur); play('drop'); panels(); redraw(); })));
      }
      panel.replaceChildren(...p); panel.hidden = !p.length; const now = panel.querySelector('.strip'); if (strip && now) now.scrollLeft = strip;
    }
    // Typing happens on its own layer, and everything else gets out of the way. The tools sit right above the keyboard.
    const room = () => { const v = visualViewport; if (v && v.scale === 1) { writer.style.height = v.height + 'px'; writer.style.top = v.offsetTop + 'px'; } }; // for browsers where the keyboard covers the page
    const openWriter = (kind, ...kids) => { writer.className = kind; writer.replaceChildren(...kids); writer.hidden = false; box.classList.add('writing'); room(); visualViewport?.addEventListener('resize', room); };
    const closeWriter = () => { writer.hidden = true; writer.replaceChildren(); box.classList.remove('writing'); visualViewport?.removeEventListener('resize', room); };
    // Afterwards the words can be dragged; tap them to change them.
    function write(t) {
      const fresh = !t; cur = t || { text: '', font: 'classic', color: '#ffffff', x: W / 2, y: H * .42, size: 11 }; tool = 'text'; panels(); redraw();
      const input = el('input', { id: 'editText', type: 'text', maxLength: 80, value: cur.text, placeholder: T('Type something'), ariaLabel: T('Text'), autocomplete: 'off', enterKeyHint: 'done', oninput: () => { cur.text = input.value; }, onkeydown: e => { if (e.key === 'Enter') end(); } });
      const style = () => { input.style.fontFamily = FONTS[cur.font].css; input.style.color = cur.color; input.style.fontSize = Math.max(18, Math.min(54, cur.size * unit * scale)) + 'px'; };
      const end = () => { cur.text = cur.text.trim(); if (!cur.text) { if (!fresh) texts.splice(texts.indexOf(cur), 1); } else if (fresh) texts.push(cur); play(cur.text ? 'place' : 'out'); cur = null; tool = null; input.blur(); closeWriter(); panels(); redraw(); };
      openWriter('words', el('div', { className: 'row' }, el('button', { id: 'textDelete', onclick: () => { cur.text = ''; end(); } }, fresh ? T('Cancel') : T('Delete')), el('button', { id: 'textDone', onclick: end }, T('Done'))), el('div', { className: 'page', onclick: () => input.focus() }, input),
        el('div', { className: 'writeBar' }, el('label', { className: 'size' }, el('i', {}, 'A'), el('input', { type: 'range', min: 5, max: 30, step: .5, value: cur.size, ariaLabel: T('Text size'), oninput: e => { cur.size = +e.target.value; style(); } }), el('b', {}, 'A')),
          colorRow(cur.color, c => { cur.color = c; style(); }), fontRow(cur.font, f => { cur.font = f; style(); })));
      style(); input.focus();
    }
    // The caption is typed where it's shown, at the bottom, with the picture still in view. A tap on the picture is as good as Done.
    function caption() {
      tool = null; cur = null; panels();
      const input = el('textarea', { id: 'capText', maxLength: CAPTION_MAX, value: cap, placeholder: T('Write a caption'), ariaLabel: T('Caption'), enterKeyHint: 'done', oninput: () => { left.textContent = T('{0} of {1}', input.value.length, CAPTION_MAX); grow(); }, onkeydown: e => { if (e.key === 'Enter') { e.preventDefault(); end(); } } }), left = el('small', {}, T('{0} of {1}', cap.length, CAPTION_MAX));
      const grow = () => { input.style.height = 'auto'; input.style.height = input.scrollHeight + 'px'; };
      const end = () => { cap = input.value.trim(); play(cap ? 'place' : 'out'); input.blur(); closeWriter(); capShow(); };
      openWriter('cap', el('div', { className: 'page', onclick: end }), el('div', { className: 'capBar' }, el('div', { className: 'capBox' }, input, left), roundBtn('textDone', T('Done'), TICK, end))); grow(); input.focus(); input.setSelectionRange(cap.length, cap.length);
    }
    const capBtn = el('button', { id: 'caption', onclick: caption }), capShow = () => { capBtn.textContent = cap || T('Add a caption…'); capBtn.classList.toggle('some', !!cap); }; capShow();
    const at = e => { const r = canvas.getBoundingClientRect(); return [(e.clientX - r.left) / r.width * W, (e.clientY - r.top) / r.height * H]; };
    let drag = null;
    canvas.onpointerdown = e => {
      if (!canEdit || baking || drag) return; const [x, y] = at(e); try { canvas.setPointerCapture(e.pointerId); } catch {}
      if (tool === 'draw') { drag = { color: ink, size: pen, pts: [[x, y]] }; marks.push(drag); box.classList.add('touching'); return redraw(); }
      const t = [...texts].reverse().find(t => Math.abs(x - t.x) < t.w / 2 + 5 * unit && Math.abs(y - t.y) < t.h / 2 + 4 * unit);
      if (t) drag = { t, x, y, dx: t.x - x, dy: t.y - y };
    };
    canvas.onpointermove = e => {
      if (!drag) return; const [x, y] = at(e);
      if (drag.pts) { const [lx, ly] = drag.pts.at(-1); if (Math.hypot(x - lx, y - ly) > .4 * unit) drag.pts.push([x, y]); if (performance.now() - (drag.heard || 0) > 75) { drag.heard = performance.now(); play('scribble'); } }
      else { if (Math.hypot(x - drag.x, y - drag.y) > 2 * unit) drag.moved = true; if (drag.moved) { box.classList.add('touching'); drag.t.x = Math.min(W, Math.max(0, x + drag.dx)); drag.t.y = Math.min(H, Math.max(0, y + drag.dy)); } }
      redraw();
    };
    canvas.onpointerup = () => { const d = drag; drag = null; box.classList.remove('touching'); if (d?.moved) play('place'); if (d?.t?.sticker) { cur = d.t; tool = 'stickers'; panels(); } else if (d?.t && !d.moved) write(d.t); };
    canvas.onpointercancel = () => { drag = null; box.classList.remove('touching'); };

    const top = mark => { const c = el('canvas', { width: W, height: H }), tg = c.getContext('2d'); extras(tg); if (mark) stampMark(tg, W, H, who); return c; };
    async function bake(mark, progress) {
      const over2 = top(mark);
      return film(src, W, H, c => { c.drawImage(look(), 0, 0, W, H); c.drawImage(over2, 0, 0); }, { end: mark && 'shake', sound: wire, progress: t => progress(Math.min(.99, t / secs)), stopped: () => over });
    }
    async function bakePhoto(mark) { const c = el('canvas', { width: W, height: H }), cg = c.getContext('2d'); cg.fillStyle = '#fff'; cg.fillRect(0, 0, W, H); cg.drawImage(look(), 0, 0, W, H); cg.drawImage(top(mark), 0, 0); return toJpeg(c); }
    // Makes the finished file once; using it again without a change takes no time.
    const bar = el('i'), busyText = el('b', {}), busy = el('div', { id: 'baking', role: 'status' }, busyText, el('div', { className: 'track' }, bar));
    async function finished(mark, words) {
      if (before) mark = false; if ((before || !mark && fromCamera) && !filter && !marks.length && !texts.length) return blob; // nothing to add, so nothing to wait for
      const now = JSON.stringify([filter, filter && strong, marks, texts]); if (made[mark]?.now === now) return made[mark].blob;
      const show = p => { busyText.textContent = `${words} ${Math.round(p * 100)}%`; bar.style.transform = `scaleX(${p})`; };
      baking = true; tool = null; panels(); show(0); if (video) box.classList.add('baking'); ok.disabled = keepIt.disabled = true;
      try { const b = signed(video ? await bake(mark, show) : await bakePhoto(mark), before || (mark && 'shake')); made[mark] = { now, blob: b }; return b; }
      finally {
        baking = false; ok.disabled = keepIt.disabled = false; box.classList.remove('baking'); redraw();
        if (video && !over) { src.muted = true; src.loop = true; src.play().catch(() => {}); }
      }
    }
    const oops = () => { if (!over) say(T('That didn’t work. Try again.')); };
    const ok = el('button', { id: 'editDone', className: 'big', onclick: async () => { if (baking) return; try { finish({ kind, blob: await finished(!post, T('Getting it ready')), cap, secs: video ? secs : 0 }); } catch { oops(); } } }, post ? T('Post') : T('Put in envelope'), pic('go'));
    const keepIt = railBtn('editSave', 'save', T('Save'), { onclick: async () => {
      if (baking) return; let b; try { b = await finished(true, T('Saving')); } catch { return oops(); }
      if (over) return; keepIt.disabled = true; try { await keep(b, kind); } finally { keepIt.disabled = false; }
    } });
    rail.append(tools, keepIt);
    box = el('section', { id: 'edit', role: 'dialog', ariaLabel: T('Edit') }, board, el('div', { className: 'camTop' }, roundBtn('editClose', T('Close'), X, () => finish(null))), rail, el('div', { className: 'camLow' }, panel, capBtn, ok), busy, writer);
    document.body.append(box); panels(); if (video) src.play().catch(() => {});
  });
}
