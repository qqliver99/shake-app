// The Mac's side of the page: spamming a key instead of shaking, dropped files, who's nearby, and the menus.
import { setOther, T, lang } from '../../public/lang.js';
import { el } from '../../public/ui.js';
import { LIST, SWAP, IN } from './words.js';
import { blue } from './blue.js';

const $ = id => document.getElementById(id), native = window.Native;
const own = new Map(LIST.map((s, i) => [s, i]));
// "fn" in a sentence turns into the key that was picked.
const KEYS = { fn: 'fn', Space: '␣' };
const read = (k, d) => { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch { return d; } }, save = (k, v) => localStorage.setItem(k, JSON.stringify(v));
let key = KEYS[read('key', 'fn')] ? read('key', 'fn') : 'fn';
// How friends are found: 'wifi', or 'blue' for Bluetooth. With Bluetooth the phone's own sentences about it are right.
const canBlue = native.info().blue; let link = canBlue && read('link', 'wifi') === 'blue' ? 'blue' : 'wifi'; native.link(link);
const BLUE = new Set(['Looking for phones nearby…', 'No phone found yet. Open SHAKE!! on theirs, with Bluetooth on.', 'Saved. It goes to {0} when your phones are near each other.', 'No shake buddy nearby. Get close, with SHAKE!! open on both phones.', 'Turn on Bluetooth and Wi-Fi', 'Same room', 'As far as the phones can reach']);
setOther((s, code) => {
  if (link === 'blue' && BLUE.has(s)) return;
  const mac = Object.hasOwn(SWAP, s) ? SWAP[s] : s, i = own.get(mac); if (i === undefined) return;
  const t = code === 'en' ? mac : IN[code]?.[i] ?? mac;
  return key === 'fn' || i === own.get(SWAP['#mac']) || KEEP.has(mac) ? t : t.replace(/\bfn\b/g, () => code === 'en' ? 'Space' : IN[code][own.get('Space')]);
});
const KEEP = new Set(['No fn key? Click here together', 'No fn key? Click here', 'No fn key on your keyboard? Pick Space.', 'Does fn open emoji or something else? In Keyboard settings, set “Press 🌐 key to” to “Do Nothing”.']);

let app = null, run = [], held = new Set(), quiet = 0, heard = false;
const NEED = { light: 3, normal: 5, hard: 8 }, need = () => NEED[read('force', 'normal')] ?? 5, WINDOW = 1700;

const pips = n => { const box = $('pips'); if (box.childElementCount !== need()) box.replaceChildren(...Array.from({ length: need() }, () => el('i'))); [...box.children].forEach((p, i) => p.classList.toggle('on', i < n)); };
let fade; function press() {
  const k = $('fnKey'); k.classList.remove('hit'); void k.offsetWidth; k.classList.add('hit');
  if (!app?.can()) return; const now = performance.now();
  if (app.playing()) return app.jolt();
  if (now < quiet) return;
  run = run.filter(t => now - t < WINDOW); run.push(now); pips(run.length); clearTimeout(fade); fade = setTimeout(() => { run = []; pips(0); }, WINDOW);
  const env = $('env'); env.classList.remove('nudged'); void env.offsetWidth; env.classList.add('nudged');
  if (run.length < need()) { app.sounds('pull', run.length / need()); return; }
  run = []; quiet = now + 900; clearTimeout(fade); setTimeout(() => pips(0), 350);
  if (app.over()) app.jolt(); else app.shake();
}
const writing = e => e.target.closest?.('input:not([type=range]), textarea, [contenteditable]');
// fn comes from the Mac itself (fn.c). If that can't run, some browsers' engines still say "Fn".
function down(what, isDown) { if (!isDown) { held.delete(what); return; } if (held.has(what)) return; held.add(what); if (what === key) press(); }
addEventListener('keydown', e => {
  if (e.code === 'Fn' || e.key === 'Fn') { if (!heard) down('fn', true); return; }
  if (e.code === 'Space' && key === 'Space' && !writing(e)) { e.preventDefault(); if (!e.repeat) down('Space', true); return; }
  const d = app?.playing(); if (!d || e.metaKey || e.ctrlKey || e.altKey) return;
  const way = { ArrowLeft: -1, ArrowRight: 1 }[e.code];
  if (way && d.step) { e.preventDefault(); if (!e.repeat) d.step(way); return; }
  if (d.game === 'rps' && d.phase === 'play') { // 1, 2, 3, or the arrows to go along the hands
    const all = ['rock', 'paper', 'scissors'], i = all.indexOf(d.pick), to = { Digit1: 0, Digit2: 1, Digit3: 2 }[e.code] ?? (way ? i < 0 ? (way > 0 ? 0 : 2) : (i + way + 3) % 3 : null);
    if (to !== null) { e.preventDefault(); $('h-' + all[to])?.click(); }
  }
}, true);
addEventListener('keyup', e => { if (e.code === 'Fn' || e.key === 'Fn') { if (!heard) down('fn', false); } else if (e.code === 'Space' && key === 'Space') { down('Space', false); if (!writing(e)) e.preventDefault(); } }, true);
addEventListener('keydown', e => { if (e.key === 'Escape' && !$('sheet').open && app) { e.preventDefault(); app.back(); } });
addEventListener('blur', () => held.clear());
addEventListener('keydown', e => { if (e.key === 'Tab') document.documentElement.classList.add('kb'); }); addEventListener('pointerdown', () => document.documentElement.classList.remove('kb'), true);
$('fnKey').addEventListener('click', e => { if (e.detail) press(); }); // clicking it fast works too
$('fnKey').tabIndex = -1;

// ---------- files dropped on the window, or pasted ----------
const kindOf = f => f.type.startsWith('image/') ? 'photo' : f.type.startsWith('video/') ? 'video' : f.type.startsWith('audio/') ? 'audio' : null;
function put(files) {
  const good = [...files].filter(kindOf).slice(0, 3); if (!good.length) return app.toast(T('Pick a photo or a video.'));
  const one = good.length === 1 && kindOf(good[0]) !== 'audio' && good[0].type !== 'image/gif';
  if (one) app.edit({ kind: kindOf(good[0]), blob: good[0] }); else (async () => { for (const f of good) await app.setFile(kindOf(f), f); })();
}
let over = 0; const ready = e => app?.can() && !app.playing() && !app.busy() && [...(e.dataTransfer?.types || [])].includes('Files');
addEventListener('dragenter', e => { if (ready(e)) { over++; $('dropHere').hidden = false; } });
addEventListener('dragleave', () => { if (over && !--over) $('dropHere').hidden = true; });
addEventListener('dragover', e => { e.preventDefault(); if (e.dataTransfer) e.dataTransfer.dropEffect = ready(e) ? 'copy' : 'none'; });
addEventListener('drop', e => { e.preventDefault(); over = 0; $('dropHere').hidden = true; if (ready(e)) put(e.dataTransfer.files); });
addEventListener('paste', e => { if (!writing(e) && e.clipboardData?.files.length && app?.can() && !app.busy() && !app.playing()) put(e.clipboardData.files); });
$('zone').onclick = () => app.files();
$('meChip').onclick = () => app.tab('people');

// ---------- menus ----------
function act(what) {
  if (!app?.can() || app.playing()) return; const [go, to] = what.split(' ');
  if (go === 'tab') { if (!app.busy()) app.tab(to); return; }
  if ($('sheet').dataset.meet || go !== 'settings' && app.busy() && !$('sheet').open) return;
  ({ settings: app.settings, text: () => app.compose('text'), status: () => app.compose('status'), open: app.files, camera: app.camera, audio: app.recordAudio, sticker: () => app.pickSticker(), empty: app.empty, shake: app.shake })[go]?.();
}
native.listen((...a) => {
  if (a[0] === 'key') { heard = true; down(a[1], a[2]); } else if (a[0] === 'do') act(a[1]);
  else if (a[0] === 'away') isAway = a[1];
  else if (a[0] === 'blue') blue[a[1]](...a.slice(2));
  else if (a[0] === 'full') document.documentElement.classList.toggle('wholeScreen', a[1]); else window.fromNative?.(...a);
});

// Nobody found after a while: say what to try.
let lonely; const help = el('div', { id: 'lonely', hidden: true }); $('nearby').before(help);
function alone(yes) {
  clearTimeout(lonely); help.hidden = true; if (!yes || !canBlue) return;
  lonely = setTimeout(() => { help.replaceChildren(...link === 'wifi' ? [el('button', { type: 'button', onclick: () => setLink('blue') }, T('Can’t find the phone? Try Bluetooth'))] : [T('The phone needs SHAKE!! 7.5.1 or newer, open on the screen, with Bluetooth on.')]); help.hidden = false; }, 12000);
}
function setLink(to) { if (link === to) return; link = to; save('link', to); native.link(to); app.relabel(); alone(true); }

const face = (...a) => window.Desk.face(...a);
// Newer Macs can open emoji with fn. Said once, and it's in Settings too.
const tip = () => el('div', { className: 'setBox tip' }, T('Does fn open emoji or something else? In Keyboard settings, set “Press 🌐 key to” to “Do Nothing”.'), el('button', { type: 'button', onclick: () => native.keySettings() }, T('Open Keyboard settings')));
const hint = () => key === 'fn' && native.info().globe && tip();
const MENU = ['Settings', 'Envelope', 'Text', 'Photo or video', 'My camera', 'Audio', 'Status', 'Sticker', 'Take it out', 'Shake!', 'Edit', 'View', 'Make', 'Stuff', 'Duals', 'People', 'Timeline', 'Window'];
const showKey = () => { $('fnKey').firstChild.textContent = key === 'fn' ? 'fn' : T('Space'); $('fnKey').classList.toggle('wide', key !== 'fn'); pips(0); };
let isAway = false; // another app is in front
window.Desk = {
  away: () => isAway,
  old: native.legacy, put, blue,
  ready(a) { app = a; showKey(); alone(true); if (key === 'fn' && !read('fnTip', false) && native.info().globe) { const t = tip(); t.append(el('button', { type: 'button', onclick: () => { save('fnTip', true); t.remove(); } }, T('Got it'))); $('v-shake').append(t); } },
  near(list) { if (!list.length !== !$('nearby').childElementCount) alone(!list.length); $('nearby').replaceChildren(...list.map(w => el('div', { className: 'who' }, face(w), el('span', {}, w.name, ' ', window.Desk.tag(w))))); },
  drawn(now) { const { me, dualPick } = now; window.Desk.drawn.last = now; $('meChip').replaceChildren(face(me), el('span', {}, me.name)); for (const g of $('games').children) g.setAttribute('aria-pressed', String(g.id === 'g-' + dualPick)); },
  relabel() {
    showKey(); window.Desk.drawn.last && setTimeout(() => window.Desk.drawn(window.Desk.drawn.last)); native.menu(Object.fromEntries(MENU.map(s => [s, T(s)]))); const g = $('games'); g.style.setProperty('--two', JSON.stringify(T('For two'))); g.style.setProperty('--one', JSON.stringify(T('For one')));
    for (const e of document.querySelectorAll('[data-t]')) e.textContent = T(e.dataset.t); $('openSet').title = T('Settings');
  },
  // For Settings: how to find friends, and which key to spam.
  keys() {
    const way = el('div', { className: 'pick3' }), show = () => way.replaceChildren(...[['wifi', 'Wi-Fi'], ['blue', 'Bluetooth']].map(([k, name]) => el('button', { id: 'link-' + k, type: 'button', ariaPressed: String(k === link), disabled: k === 'blue' && !canBlue, onclick: () => { setLink(k); show(); } }, name))); show();
    const links = el('div', { className: 'setBox' }, el('b', {}, T('How to find friends')), canBlue ? T('Wi-Fi is the fastest. Bluetooth needs no Wi-Fi, but it only finds phones, and videos take a while.') : T('Bluetooth needs OS X 10.10 or newer.'), way);
    const row = el('div', { className: 'pick3' }), draw = () => row.replaceChildren(...Object.keys(KEYS).map(k => el('button', { id: 'key-' + k, type: 'button', ariaPressed: String(k === key), onclick: () => { key = k; save('key', k); app.relabel(); draw(); } }, k === 'fn' ? 'fn' : T('Space')))); draw();
    return [links, el('div', { className: 'setBox' }, el('b', {}, T('Key to spam')), T('No fn key on your keyboard? Pick Space.'), row, hint())];
  },
};
document.title = 'SHAKE!!';
