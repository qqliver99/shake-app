// SHAKE!! for Mac. One window, the menus, the Wi-Fi link (lan.js) and the fn key. The page itself is in page/.
'use strict';
const RELAY = /^(wss?|https?):\/\/(mqtt\.eclipseprojects\.io|broker\.hivemq\.com|broker\.emqx\.io)(:\d+)?\/mqtt$/; // for friends far away (public/far.js), only when that's switched on
const electron = require('electron'), { app, BrowserWindow, Menu, ipcMain, protocol, session, shell, Notification, systemPreferences, nativeImage } = electron;
const fs = require('fs'), path = require('path'), { spawn, execFile } = require('child_process'), readline = require('readline');
const { Lan, PORT } = require('./lan.js'), { Blue } = require('./blue.js');
const LEGACY = Number(process.versions.chrome.split('.')[0]) < 110, MAC = process.platform === 'darwin';
const PAGE = path.join(__dirname, LEGACY ? 'page-old' : 'page'), HOME = 'shake://app/';
const TYPES = { html: 'text/html', js: 'text/javascript', css: 'text/css', png: 'image/png', webp: 'image/webp', mp3: 'audio/mpeg', woff2: 'font/woff2', svg: 'image/svg+xml' };
const EXT = { 'image/jpeg': 'jpg', 'image/png': 'png', 'image/webp': 'webp', 'image/gif': 'gif', 'video/mp4': 'mp4', 'video/webm': 'webm', 'video/quicktime': 'mov', 'audio/mpeg': 'mp3', 'audio/mp4': 'm4a', 'audio/webm': 'weba', 'audio/ogg': 'ogg', 'audio/wav': 'wav', 'audio/x-wav': 'wav' };
const CAN_BLUE = MAC ? Number(require('os').release().split('.')[0]) >= 14 : !!process.env.SHAKE_BLUE; // the engine's Bluetooth needs OS X 10.10
let win = null, lan = null, blue = null, quitting = false, out, incoming, openAt = null, notes = [];

if (process.env.SHAKE_DATA) app.setPath('userData', process.env.SHAKE_DATA);
if (LEGACY) protocol.registerStandardSchemes(['shake'], { secure: true });
else protocol.registerSchemesAsPrivileged([{ scheme: 'shake', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true } }]);
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
for (const s of ['disable-component-update', 'disable-background-networking', 'disable-domain-reliability', 'no-pings']) app.commandLine.appendSwitch(s);

const first = process.env.SHAKE_DATA ? true : LEGACY ? !app.makeSingleInstance(show) : app.requestSingleInstanceLock();
if (!first) app.quit(); else { if (!LEGACY) app.on('second-instance', show); app.on('ready', open); }

const tell = (...a) => { if (win && !win.isDestroyed()) win.webContents.send('event', ...a); };
function show() { if (!win) return; if (win.isMinimized()) win.restore(); win.show(); win.focus(); }
function fresh(name) { const d = path.join(app.getPath('userData'), name); try { fs.mkdirSync(d); } catch (x) {} for (const f of fs.readdirSync(d)) try { fs.unlinkSync(path.join(d, f)); } catch (x) {} return d; }
const safe = (dir, id) => path.join(dir, String(id).replace(/[^0-9a-zA-Z-]/g, '_'));

// The page comes from inside the app; the web is never loaded.
function fileFor(url) {
  let p = decodeURIComponent(url.replace(/^shake:\/\/app/, '').split(/[?#]/)[0]); if (p === '' || p === '/') p = '/index.html';
  if (p.startsWith('/in/')) return safe(incoming, p.slice(4));
  const f = path.normalize(path.join(PAGE, p)); return f.startsWith(PAGE + path.sep) ? f : null;
}
function serve() {
  const head = f => ({ 'content-type': TYPES[path.extname(f).slice(1)] || 'application/octet-stream', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' });
  if (LEGACY) protocol.registerBufferProtocol('shake', (r, done) => {
    const f = fileFor(r.url); fs.readFile(f || '', (e, data) => e ? done({ error: -6 }) : done({ data, mimeType: head(f)['content-type'] }));
  });
  else protocol.handle('shake', async r => {
    const f = fileFor(r.url); try { return new Response(await fs.promises.readFile(f || ''), { headers: head(f) }); } catch (x) { return new Response('', { status: 404 }); }
  });
}

function open() {
  out = fresh('out'); incoming = fresh('in'); serve();
  lan = new Lan({ incoming, event: tell, port: Number(process.env.SHAKE_PORT) || PORT });
  blue = new Blue({ page: () => win && !win.isDestroyed() ? win.webContents : null, tell, meet: p => lan.meet(p, null, true) });
  const ok = (wc, what, done) => done((what === 'media' || what === 'audioCapture' || what === 'videoCapture') && wc.getURL().startsWith(HOME));
  session.defaultSession.setPermissionRequestHandler(ok);
  // The engine has nothing to fetch from the web, so it can't.
  session.defaultSession.webRequest.onBeforeRequest((r, done) => done({ cancel: !RELAY.test(r.url) && !/^(shake|blob|data|devtools|chrome-devtools|chrome-extension):/.test(r.url) })); // nothing else ever comes from or goes to the web
  if (!LEGACY) { session.defaultSession.setSpellCheckerLanguages([]); session.defaultSession.setSpellCheckerEnabled(false); }
  win = new BrowserWindow({ width: 1180, height: 780, minWidth: 940, minHeight: 620, show: false, title: 'SHAKE!!', titleBarStyle: MAC ? 'hiddenInset' : undefined, backgroundColor: '#1a1208', acceptFirstMouse: true,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), nodeIntegration: false, contextIsolation: !LEGACY, sandbox: !LEGACY, backgroundThrottling: false, spellcheck: false } });
  win.webContents.on('select-bluetooth-device', (e, list, pick) => { e.preventDefault(); blue.found(list, pick); });
  win.webContents.on('will-navigate', (e, to) => { if (!String(to).startsWith(HOME)) e.preventDefault(); });
  if (LEGACY) win.webContents.on('new-window', e => e.preventDefault()); else win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.once('ready-to-show', () => win.show());
  win.on('close', e => { if (MAC && !quitting) { e.preventDefault(); if (win.isFullScreen()) { win.once('leave-full-screen', () => win.hide()); win.setFullScreen(false); } else win.hide(); } }); // stays reachable, like other Mac apps
  for (const ev of ['show', 'restore']) win.on(ev, () => tell('shown', true));
  for (const ev of ['hide', 'minimize']) win.on(ev, () => tell('shown', false));
  win.on('blur', () => tell('away', true)); win.on('focus', () => { tell('away', false); for (const n of notes) n.close(); notes = []; });
  win.on('enter-full-screen', () => tell('full', true)); win.on('leave-full-screen', () => tell('full', false));
  win.loadURL(HOME); menu(); watchFn();
}
app.on('before-quit', () => { quitting = true; if (blue) blue.stop(); if (lan) lan.stop(); if (fn) fn.kill(); });
app.on('window-all-closed', () => app.quit());
app.on('activate', show);

// ---------- the fn key ----------
// Web pages never hear about fn, so a tiny helper (fn.c) asks macOS 125 times a second whether it's down.
let fn = null, fnDown = false;
function watchFn() {
  const tool = process.env.SHAKE_FN || path.join(path.dirname(process.execPath), 'fnwatch'); if (!fs.existsSync(tool)) return;
  try { fn = spawn(tool, [], { stdio: ['pipe', 'pipe', 'ignore'] }); } catch (x) { return; }
  fn.on('error', () => { fn = null; }); fn.on('exit', () => { fn = null; });
  readline.createInterface({ input: fn.stdout }).on('line', s => { const down = s === '1'; if (down === fnDown) return; fnDown = down; if (win && win.isFocused()) tell('key', 'fn', down); });
}

// ---------- the page may ask these ----------
const can = {
  start() { lan.start(); if (lan.mode === 'blue') blue.start(); if (openAt) { tell('open', openAt); openAt = null; } },
  link(how) { // Wi-Fi or Bluetooth
    const mode = how === 'blue' && CAN_BLUE ? 'blue' : 'wifi', was = lan.on; if (mode === lan.mode) return; blue.stop(); lan.stop(); lan.mode = mode;
    if (was) { clearTimeout(this.again); this.again = setTimeout(() => this.start(), 400); } // once everyone has been said goodbye to
  },
  blue(what, n, b) { if (what === 'up') blue.up(n); else if (what === 'hear') blue.hear(n, b); else if (what === 'down') blue.down(n); },
  sendBytes(ep, text) { lan.send(ep, text); },
  writeFile(id, b64) { try { fs.appendFileSync(safe(out, id), Buffer.from(b64, 'base64')); return true; } catch (x) { return false; } },
  sendFile(ep, id) { return lan.sendFile(ep, safe(out, id)); },
  allowFiles(ep, yes) { lan.allow(ep, yes); },
  dropFile(id) { fs.unlink(safe(out, id), () => {}); },
  dropIncoming(id) { fs.unlink(safe(incoming, id), () => {}); },
  saveFile(id, type, name) { // into Downloads, without ever replacing something that's there
    const from = safe(out, id), dir = app.getPath('downloads'), ext = EXT[type] || 'bin', base = String(name).replace(/[^\w.-]/g, '_').slice(0, 60);
    try { for (let n = 0; n < 99; n++) { const to = path.join(dir, `${base}${n ? '-' + n : ''}.${ext}`); if (fs.existsSync(to)) continue; fs.copyFileSync(from, to, fs.constants.COPYFILE_EXCL); return true; } return false; } catch (x) { return false; } finally { fs.unlink(from, () => {}); }
  },
  notify(title, body, tab, more) { // with the picture it's about, or else who it's from
    if (!Notification.isSupported()) return; let m = {}; try { m = JSON.parse(more); } catch (x) {}
    let icon; for (const p of [m.image, m.face]) if (!icon && /^data:image\/(png|jpeg);base64,/.test(p)) { const i = nativeImage.createFromDataURL(p); if (!i.isEmpty()) icon = i; }
    const n = new Notification(Object.assign({ title: String(title), body: String(body), silent: false }, icon ? { icon } : {})); n.on('click', () => { show(); tell('open', tab); }); notes.push(n); if (notes.length > 20) notes.shift(); n.show(); },
  alerts() { shell.openExternal('x-apple.systempreferences:com.apple.preference.notifications'); },
  badge(n) { if (app.dock) app.dock.setBadge(n > 0 ? String(n) : ''); },
  keySettings() { shell.openExternal('x-apple.systempreferences:com.apple.preference.keyboard'); },
  menu(words) { menu(words); },
  info() { return { version: app.getVersion(), mac: MAC, fn: !!fn, globe, blue: CAN_BLUE }; },
};
const SYNC = { writeFile: 1, sendFile: 1, saveFile: 1, info: 1 };
ipcMain.on('native', (e, name, a) => {
  if (!win || e.sender !== win.webContents) return; let r;
  if (Object.prototype.hasOwnProperty.call(can, name)) r = can[name](...a);
  if (SYNC[name]) e.returnValue = r === undefined ? null : r;
});
// Newer Macs open the emoji picker, dictation or another keyboard with fn (the 🌐 key). Worth a hint; 0 means it does nothing.
let globe = false;
if (MAC && !LEGACY) execFile('/usr/bin/defaults', ['read', 'com.apple.HIToolbox', 'AppleFnUsageType'], (e, s) => { globe = String(s).trim() !== '0'; });
if (MAC && systemPreferences && systemPreferences.setUserDefault) { try { systemPreferences.setUserDefault('NSDisabledDictationMenuItem', 'boolean', true); systemPreferences.setUserDefault('NSDisabledCharacterPaletteMenuItem', 'boolean', true); } catch (x) {} }

// ---------- menus ----------
function menu(w) {
  const t = s => (w && w[s]) || s, go = (label, what, key) => ({ label: t(label), accelerator: key, click() { show(); tell('do', what); } }), line = { type: 'separator' };
  Menu.setApplicationMenu(Menu.buildFromTemplate([
    { label: 'SHAKE!!', submenu: [{ role: 'about', label: 'SHAKE!!' }, line, go('Settings', 'settings', 'Cmd+,'), line, { role: 'services', submenu: [] }, line, { role: 'hide' }, { role: LEGACY ? 'hideothers' : 'hideOthers' }, { role: 'unhide' }, line, { role: 'quit' }] },
    { label: t('Envelope'), submenu: [go('Text', 'text', 'CmdOrCtrl+N'), go('Photo or video', 'open', 'CmdOrCtrl+O'), go('My camera', 'camera', 'CmdOrCtrl+Shift+C'), go('Audio', 'audio', 'CmdOrCtrl+Shift+A'), go('Status', 'status', 'CmdOrCtrl+Shift+S'), go('Sticker', 'sticker', 'CmdOrCtrl+Shift+K'), line, go('Take it out', 'empty', 'CmdOrCtrl+Backspace'), go('Shake!', 'shake', 'CmdOrCtrl+Return'), line, { role: 'close' }] },
    { label: t('Edit'), submenu: [{ role: 'undo' }, { role: 'redo' }, line, { role: 'cut' }, { role: 'copy' }, { role: 'paste' }, { role: LEGACY ? 'selectall' : 'selectAll' }] },
    { label: t('View'), submenu: [go('Make', 'tab shake', 'CmdOrCtrl+1'), go('Stuff', 'tab stuff', 'CmdOrCtrl+2'), go('Duals', 'tab duals', 'CmdOrCtrl+3'), go('People', 'tab people', 'CmdOrCtrl+4'), go('Timeline', 'tab timeline', 'CmdOrCtrl+5'), line, { role: 'togglefullscreen' }] },
    { role: LEGACY ? 'window' : 'windowMenu', label: t('Window'), submenu: LEGACY ? [{ role: 'minimize' }, { role: 'zoom' }, line, { role: 'front' }] : undefined },
  ]));
}
