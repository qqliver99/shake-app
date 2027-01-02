import { Shaker } from '/motion.js';
import { Mesh } from '/mesh.js';
import { Both, guessCountry, newNumber, withAddr, cleanNumber, showNumber, countryOf, newKeys } from '/line.js';
import { COUNTRIES } from '/countries.js';
import { Feed, newId } from '/feed.js';
import { createTimeline } from '/timeline.js';
import { VERSION, ADDRESSES, FONTS, MAX_THINGS, MAX_BUDDIES, MAX_POSTS, CAPTION_MAX, cleanCaption, TEXT_MAX, STATUS_MAX, cleanName, cleanAddr, cleanPic, cleanFont, cleanColor, cleanStatus, SIZES, cleanSize } from '/names.js';
import { history, isChain, holds, cardFor, grow, newest, message, links } from '/chain.js';
import { RING, SEVEN, machineGame, saysGame, can } from '/games.js';
import { stickerUrl } from '/stickers.js';
import { el, fontRow, colorRow, sticker, stickerBtns } from '/ui.js';
import { groove, buzz, buzzOn, play, soft, hush, soundOn, soundEverywhere, wakeSound } from '/sounds.js';
import { Solo } from '/duals.js';
import { danceFloor, Stepper, sideways } from '/dance.js';
import { TERMS, termsText } from '/terms.js';
import { INTRO, playIntro, introOn } from '/intro.js';
import { glass } from '/glass.js';
import { T, lang, LANGS, useLang, phoneLang, labels } from '/lang.js';
import { madeOn, signed } from '/made.js';
import { takeShot, editShot, markCopy, cameraBusy, closeCamera } from '/camera.js';

const native = window.Native; // set only inside the Android and Mac apps: they talk directly, with no server
const phone = native && !native.far; // shake.html has a radio too (far.js), but it runs in a browser, with a browser's rules
const desk = window.Desk; // set only on a Mac (mac/page/desk.js): a big window, and a key to press instead of shaking

const $ = id => document.getElementById(id);
const ICONS = {
  next: '<path d="M9 5l7 7-7 7"/>',
  more: '<path d="M5 12h.01M12 12h.01M19 12h.01" stroke-width="3.500"/>',
  // solid ones, for the videos on a Mac
  stickerFull: '<path fill="currentColor" d="M20 13V7a3 3 0 0 0-3-3H7a3 3 0 0 0-3 3v10a3 3 0 0 0 3 3h6z"/><path class="cut" d="M20 13h-4a3 3 0 0 0-3 3v4M8.500 9v.5M15 9v.5M8.500 12.800a4 4 0 0 0 3 1.400"/>',
  shakeFull: '<path fill="currentColor" d="M8 4h8v16H8z"/><path class="cut" d="M11 17h2"/><path d="M4 8v8M1.500 10v4M20 8v8M22.500 10v4"/>',
  link: '<path d="M10 14a4.500 4.500 0 0 1 0-6.400l3-3a4.500 4.500 0 0 1 6.400 6.400l-1.700 1.700M14 10a4.500 4.500 0 0 1 0 6.400l-3 3A4.500 4.500 0 0 1 4.600 13l1.700-1.700"/>',
  plane: '<path d="M21 3 10.500 13.500M21 3l-6.500 18-4-7.500L3 9.500z"/>',
  gear: '<circle cx="12" cy="12" r="3.200"/><path d="M12 2.800v3M12 18.200v3M2.800 12h3M18.200 12h3M5.500 5.500l2.100 2.100M16.400 16.400l2.100 2.100M5.500 18.500l2.100-2.100M16.400 7.600l2.100-2.100"/><circle cx="12" cy="12" r="6.400"/>',
  sticker: '<path d="M20 13V7a3 3 0 0 0-3-3H7a3 3 0 0 0-3 3v10a3 3 0 0 0 3 3h6zM20 13h-4a3 3 0 0 0-3 3v4M8.500 9v.5M15 9v.5M8.500 13a4 4 0 0 0 3.500 1.500"/>',
  shake: '<path d="M8 4h8v16H8zM11 17h2M4 8v8M1.500 10v4M20 8v8M22.500 10v4"/>',
  stuff: '<path d="M3 13v7h18v-7l-3-9H6zM3 13h5l2 3h4l2-3h5"/>',
  duals: '<path d="M7 7h10a5 5 0 0 1 5 5v3a3 3 0 0 1-5.500 1.500L15 14H9l-1.500 2.500A3 3 0 0 1 2 15v-3a5 5 0 0 1 5-5zM7 9.500v3M5.500 11h3M16 10v.5M18 12v.5"/>',
  people: '<circle cx="9" cy="8" r="4"/><path d="M2 20a7 7 0 0 1 14 0M16 4.500a4 4 0 0 1 0 7M18.500 14a7 7 0 0 1 3.500 6"/>',
  timeline: '<path d="M4 3h16v9H4zM4 16h16M4 20.500h10"/>',
  up: '<path d="M12 4 4 12h4.500v8h7v-8H20z"/>',
  down: '<path d="M12 20 4 12h4.500V4h7v8H20z"/>',
  comment: '<path d="M4 5h16v11H10l-5 4v-4H4z"/>',
  save: '<path d="M12 4v11M7 10.500l5 5 5-5M5 20h14"/>',
  lock: '<path d="M5 11h14v9H5zM8 11V8a4 4 0 0 1 8 0v3"/>',
  play: '<path d="M8 5v14l11-7z" fill="currentColor"/>',
  media: '<path d="M3 7h4l2-3h6l2 3h4v13H3z"/><circle cx="12" cy="13" r="4"/>',
  text: '<path d="M4 5h16v11H10l-5 4v-4H4z"/><path d="M8 9h8M8 12h5"/>',
  photo: '<path d="M3 7h4l2-3h6l2 3h4v13H3z"/><circle cx="12" cy="13" r="4"/>',
  video: '<path d="M3 6h12v12H3zM15 11l6-4v10l-6-4z"/>',
  audio: '<path d="M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0zM5 11a7 7 0 0 0 14 0M12 18v3"/>',
  status: '<circle cx="12" cy="12" r="9"/><path d="M8 14a5 5 0 0 0 8 0M9 9v.5M15 9v.5"/>',
  tug: '<path d="M2 12h20M7 8l-4 4 4 4M17 8l4 4-4 4M12 8v8"/>',
  draw: '<path d="M13 2 5 13h6l-1 9 9-12h-7z"/>',
  bomb: '<circle cx="10" cy="15" r="7" fill="currentColor"/><path d="M14 9q1-4 4-4"/><path d="M20.5 1.5v1M22.5 5h-1M22 2.500l-.5.5" stroke="#ffd400" stroke-width="1.6"/>',
  rps: '<path d="M8 12V5a1.5 1.5 0 0 1 3 0v6-8a1.5 1.5 0 0 1 3 0v8-6a1.5 1.5 0 0 1 3 0v10a6 6 0 0 1-11 3l-3-5a1.5 1.5 0 0 1 3-1z"/>',
  freeze: '<rect x="7" y="2" width="10" height="20" rx="5"/><circle cx="12" cy="7" r="2"/><circle cx="12" cy="12" r="2"/><circle cx="12" cy="17" r="2" fill="currentColor"/>',
  seven: `<g fill="currentColor" stroke="none"><path d="M7.700 5 8.700.200h6.600l1 4.800zM7.700 19l1 4.800h6.600l1-4.800zM20 10.300h1.600q.8 0 .8.800v1.800q0 .8-.8.800H20z"/><path fill-rule="evenodd" transform="translate(1.840 2.060) scale(.2)" d="${RING}${SEVEN}"/></g>`, // a watch
  fizz: '<path d="M7 7h10l1.500 2.500v9L17 21H7l-1.500-2.500v-9zM5.500 12h13M5.500 17h13M9 3.500v.1M12 2v2M15 3.500v.1"/>',
  colour: `<path fill="currentColor" stroke="none" fill-rule="evenodd" transform="translate(-2.220 -1.920) scale(.28)" d="${RING}${SEVEN}"/>`,
  says: '<path d="M3 9v6h4l6 4.500v-15L7 9zM16.500 9q2 3 0 6M19.500 6.500q4 5.500 0 11"/>',
  solo: '<circle cx="15" cy="4" r="2.200"/><path d="M4 7.500l5 2.500 5-1 5-5M14 9l-2 6 5 3-1 4.500M12 15l-3 3-5 1"/>',
  disco: '<path d="M12 1v4"/><circle cx="12" cy="13" r="8"/><path d="M4.500 10.500h15M4.500 15.500h15M12 5c-4.500 4.500-4.500 11.500 0 16M12 5c4.500 4.500 4.500 11.500 0 16"/>',
  rock: '<path d="M6 10a2 2 0 0 1 4-1 2 2 0 0 1 4 0 2 2 0 0 1 4 1v5a6 6 0 0 1-12 0zM6 13h7"/>',
  paper: '<path d="M7 12V6a1.4 1.4 0 0 1 3 0V4a1.4 1.4 0 0 1 3 0v1a1.4 1.4 0 0 1 3 0v3a1.4 1.4 0 0 1 3 0v7a6 6 0 0 1-11 3l-4-5a1.5 1.5 0 0 1 3-1zM10 6v5M13 5v6M16 8v3"/>',
  scissors: '<circle cx="6" cy="18" r="3"/><circle cx="18" cy="18" r="3"/><path d="M8 16 16 3M16 16 8 3"/>',
};
const icon = (n, cls = '') => { const t = document.createElement('template'); t.innerHTML = `<svg viewBox="0 0 24 24" aria-hidden="true" class="${cls}">${ICONS[n]}</svg>`; return t.content.firstChild; };
const HUES = ['#e5133f', '#0a5bd6', '#0b6b4f', '#b34700', '#7a1f8a', '#1a1208'];
const GAMES = {
  tug: ['Tug of War', 'Shake harder than your friend to drag the rope to your side.'],
  draw: ['Quick Draw', 'Hold still. When it says SHAKE, be first. Too early and you lose.'],
  bomb: ['Hot Bomb', 'Got the bomb? Shake it over to your friend before it blows.'],
  rps: ['Rock Paper Shake', 'Pick your hand in secret, then shake to throw it.'],
  disco: ['Disco Moves', 'Arrows fall down the middle. Move your phone left or right to send each one to its side.'],
  freeze: ['Freeze!', 'Shake to run on green. Don’t move on red, or you slide back.'],
  seven: ['Lucky 7', 'Count in your head and shake at exactly 7 seconds. Closest wins.'],
  fizz: ['Fizz Up', 'Shake your can more than your friend, but stop before it bursts.'],
  solo: ['7.4 Disco', 'Dance on your own! Move your phone left or right as each arrow lands.'],
  colour: ['Colour Machine', 'Shake when the light hits the right colour. Fill all 7 to light up the 7!'],
  says: ['Shake Says', 'Do what it says, faster and faster. One mistake and it’s over.'],
};
const KINDS = { text: 'Text', media: 'Media', audio: 'Audio', status: 'Status', sticker: 'Stickers' };
const NAMES = { text: 'Message', photo: 'Photo', video: 'Video', audio: 'Sound', status: 'Status', sticker: 'Sticker' };
const SENT = { text: '{0} sent you a message', photo: '{0} sent you a photo', video: '{0} sent you a video', audio: '{0} sent you a sound', status: '{0} sent you a status', sticker: '{0} sent you a sticker' };

// ---------- saved on this phone ----------
const read = (k, d) => { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch { return d; } };
const save = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch {} };
await useLang(read('lang', null) ?? (read('me', null) ? 'en' : phoneLang())).catch(() => {}); // people who were here before languages stay in English until they choose
let me = read('me', null), pals = read('pals', {}), unseen = read('unseen', 0);
if (me && !me.key) me = null;
if (me) { me.name = cleanName(me.name) || 'shaker'; me.addr = cleanAddr(me.addr); me.pic = cleanPic(me.pic); me.status = cleanStatus(me.status); }
const address = w => (w.name || '?') + ADDRESSES[cleanAddr(w.addr)].at;

let dbp;
const db = () => dbp ||= new Promise((ok, no) => {
  const r = indexedDB.open('shake', 3);
  r.onupgradeneeded = () => { for (const n of ['stuff', 'outbox', 'posts']) if (!r.result.objectStoreNames.contains(n)) r.result.createObjectStore(n, { keyPath: 'id' }); };
  r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error);
});
const store = name => async (mode, fn) => { const s = (await db()).transaction(name, mode).objectStore(name); return new Promise((ok, no) => { const r = fn(s); r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error); }); };
const cards = () => stuff('readonly', s => s.getAll()).catch(() => []), cardWith = async id => (await cards()).find(r => holds(r, id));
let turn = Promise.resolve(); const inTurn = f => turn = turn.then(f, f); // two things never change the same card at once
const stuff = store('stuff'), outbox = store('outbox'), kept = store('posts'); // outbox: waiting for a no-shake buddy to be close by

// ---------- feedback ----------
let toastT; const toast = s => { soft('note'); $('toast').textContent = s; $('toast').classList.add('up'); clearTimeout(toastT); toastT = setTimeout(() => $('toast').classList.remove('up'), 3200); };
let sayT; const readying = () => items.find(i => i.up != null);
const BEST = { solo: 'discoBest', colour: 'colourBest', says: 'saysBest' }; // the games for one person, and where their best score is kept
const HINT = () => BEST[dualPick] ? T('{0} is loaded. Shake to start!', T(GAMES[dualPick][0])) : dualPick ? T('{0} is loaded. Shake together to start!', T(GAMES[dualPick][0])) : !items.length ? T('Put something in the envelope, or just shake to receive.') : readying() ? T('Getting it ready… {0}%', Math.round(readying().up * 100)) : items.every(i => i.to) ? T('Loaded! Shake with {0} to reply.', items[0].toName) : me.addr === 'experience' ? T('Loaded! Now shake both phones.') : T('Loaded! Get close and shake both phones.');
const say = (s, ms = 3500) => { $('say').textContent = s || HINT(); clearTimeout(sayT); if (s) sayT = setTimeout(() => say(), ms); };
const face = (w, cls = '') => { const pic = cleanPic(w.pic), f = el('div', { className: 'face ' + cls }, pic ? el('img', { src: pic, alt: '' }) : (w.name || '?')[0].toUpperCase()); f.style.background = HUES[w.hue] || HUES[0]; return f; };
// A tiny tag for friends whose app is SHAKE ZERO!!, which says so in its hello.
const tag = w => w.zero ? el('em', { className: 'zeroTag' }, T('a zero user')) : '';
if (desk) { desk.face = face; desk.tag = tag; }

// ---------- connection ----------
let ws, mesh, radio, online = false, geo = null, maxFile = 50 * 1048576, retry = 0;
const send = o => { if (mesh) return mesh.send(o); if (ws?.readyState === 1) { ws.send(JSON.stringify(o)); return true; } return false; };
// Reaching friends far away is still being tried out, so in the apps it stays off until someone switches it on.
let drawOnline = () => {};
const old = desk?.old && { relays: ['ws://broker.hivemq.com:8000/mqtt', 'ws://broker.emqx.io:8083/mqtt', 'wss://mqtt.eclipseprojects.io/mqtt'] }; // what old Macs trust has run out, and everything is scrambled before it leaves anyway
// Your SHAKE!! number (line.js), the key that goes with it, and the friends it found you.
let book = read('line', null); const keepBook = b => { book = b; save('line', b); };
const booked = native && (async () => { if (!book?.pub) { const c = guessCountry(); keepBook({ number: c ? newNumber(c) : '', ...await newKeys(), friends: [], blocked: [] }); } drawOnline(); })().catch(e => console.warn(e));
const myNumber = () => book?.number ? withAddr(book.number, me?.addr) : '', line = () => native?.far ? native : radio?.far;
const asMe = () => ({ book, save: keepBook, me: () => ({ id: mesh.id, name: me.name, hue: me.hue, number: myNumber() }) });
async function internet() {
  if (!native.far) { online = false; let dev = read('dev', ''); if (!dev) save('dev', dev = newId()); await booked; radio.reach(read('internet', false) && asMe(), { dev, ...old, ...(window.RELAYS && { relays: window.RELAYS }) }); }
  drawOnline(); if (!line()) { calling = null; for (const r of rings.splice(0)) hideRing(r.id); return; }
  const n = cleanNumber(read('calling', '')); if (n) line().dial(n);
  const to = native.invited; if (to) { native.invited = ''; if (!n && !knows(to)) askCall(to); }
}
const knows = n => n.slice(0, 13) === book.number || book.friends.some(f => !f.left && f.number?.slice(0, 13) === n.slice(0, 13));
// The number, which country it's for, and the box for a friend's. call(number): what Connect does.
function numberParts(call, given = '') {
  const out = el('output', { className: 'number' }), names = (() => { try { const d = new Intl.DisplayNames([lang()], { type: 'region' }); return c => d.of(c.code) || c.name; } catch { return c => c.name; } })();
  const pick = el('select', { className: 'country', ariaLabel: T('Your country'), onchange: async () => { await booked; const c = +pick.value; if (!c) return; const n = newNumber(c, book.number.slice(7)); line()?.hub ? line().renumber(n) : keepBook({ ...book, number: n }); draw(); } },
    el('option', { value: '0', disabled: true }, T('Pick your country')), ...COUNTRIES.map((c, i) => [names(c), i + 1]).sort((a, b) => a[0].localeCompare(b[0], lang())).map(([n, i]) => el('option', { value: String(i) }, `${n} (${String(i).padStart(3, '0')})`)));
  const field = el('input', { className: 'theirNumber', value: given && showNumber(given), placeholder: T('A friend’s number'), ariaLabel: T('A friend’s number'), inputMode: 'numeric', autocomplete: 'off', maxLength: 30 });
  const go = el('button', { type: 'button', className: 'callThem', onclick: () => { const n = cleanNumber(field.value); if (!book?.number) return toast(T('Pick your country first.')); if (!n) return toast(T('That number doesn’t look right. It has 14 digits.')); if (n.slice(0, 13) === book.number) return toast(T('That’s your own number.')); if (knows(n)) return toast(T('You’re already connected.')); field.value = ''; field.blur(); call(n); } }, T('Connect'));
  const draw = () => { const n = myNumber(); out.textContent = n ? showNumber(n) : '–'; pick.value = n ? String(countryOf(n)) : '0'; };
  draw(); return { out, pick, field, go, draw };
}
function netBox() {
  const box = el('div', { className: 'setBox', id: 'netBox' }), state = el('small', { role: 'status' }), p = numberParts(n => { dial(n); });
  const copy = async () => { if (myNumber()) toast(await copyText(showNumber(myNumber())) ? T('Copied. Only give it to people you know.') : T('Couldn’t copy it. Write it down instead.')); };
  const fresh = async () => { await booked; if (!book.number) return toast(T('Pick your country first.')); const n = newNumber(countryOf(book.number)); line()?.hub ? line().renumber(n) : keepBook({ ...book, number: n }); p.draw(); toast(T('You have a new number. Your friends stay connected.')); };
  const draw = () => { p.draw(); state.textContent = (native.far ? native.ok : online) ? T('Online. Keep SHAKE!! open on both sides.') : T('Connecting…'); box.hidden = !native.far && !read('internet', false); };
  if (native.far) box.append(el('b', {}, T('Internet'), ' ', el('em', { className: 'testing' }, 'TESTING')), state); // always on in shake.html
  box.append(el('b', {}, T('Your Internet Share Number')), T('Friends type it in to connect with you, and you say yes or no. It shows your country and time zone, so only give it to people you know.'), p.out, p.pick, el('div', { className: 'codeRow' }, el('button', { type: 'button', id: 'copyNumber', onclick: copy }, T('Copy')), el('button', { type: 'button', id: 'freshNumber', onclick: fresh }, T('New number'))),
    el('b', { className: 'addThem' }, T('Connect with a friend')), el('div', { className: 'codeRow' }, p.field, p.go)); if (!native.far) box.append(state);
  drawOnline = draw; draw(); return box;
}
// In shake.html there is nobody close by to find, so after your profile you share your number or put in your friend's.
const needsNumber = () => !!native?.far && !read('numberDone', false);
function numberStep(then) {
  $('hi').hidden = $('wake').hidden = true; const go = () => { save('numberDone', true); drawOnline = () => {}; page.remove(); then(); }, p = numberParts(n => { native.invited = ''; save('calling', n); go(); }, native.invited);
  const share = el('button', { className: 'big', id: 'shareNumber', onclick: async () => {
    const n = myNumber(); if (!n) return toast(T('Pick your country first.')); const web = /^https?:$/.test(location.protocol), text = T('Let’s use SHAKE!! together: {0}', web ? location.href.split('#')[0] + '#' + n : showNumber(n));
    try { if (!navigator.share) throw 0; await navigator.share({ text }); } catch (e) { if (e?.name === 'AbortError') return; if (!await copyText(web ? text : showNumber(n))) return toast(T('Couldn’t copy it. Write it down instead.')); toast(T('Copied. Only give it to people you know.')); }
    share.textContent = T('Start shaking'); share.onclick = go; // a new press, as phones only allow motion right after one
  } }, T('Share my number'));
  const page = el('section', { className: 'full', id: 'numberStep' }, el('h2', {}, T('Connect with your friend')), el('p', {}, T('This is your Internet Share Number. Share it, or enter your friend’s. Only one of you has to.')), p.out, p.pick, share, el('small', {}, T('or')), el('div', { className: 'codeRow' }, p.field, p.go)); $('hi').after(page);
  drawOnline = p.draw; p.draw();
}
// ---------- calling a friend's number, and being called ----------
let calling = null; const rings = []; // calling: how my own call is going. rings: who is waiting for a yes or no
const stickers3 = pics => el('div', { className: 'pics3' }, ...pics.map(sticker)), middle = { style: 'text-align:center' };
const dial = n => { if (!line()) return; save('calling', n); line().dial(n); showCall(); };
const free = () => shown && !$('sheet').open && !dual && !cameraBusy() && $('drop').hidden && !$('app').hidden && !introOn();
function askCall(n) {
  if (!free()) return setTimeout(askCall, 800, n);
  sheet(el('h2', middle, T('Connect with this number?')), el('p', { className: 'number' }, showNumber(n)), el('div', { className: 'row' }, el('button', { onclick: closeSheet }, T('No')), el('button', { id: 'yesCall', style: 'background:var(--hot)', onclick: () => { closeSheet(); dial(n); } }, T('Connect'))));
}
function showCall() {
  const c = calling; if (!c) return; const stop = () => { save('calling', ''); closeSheet(); line()?.hang(); };
  if (c.at === 'yes') sheet(el('h2', middle, T('Connected with {0}!', c.name)), stickers3(c.pics), el('p', {}, T('Did your friend see the same three stickers? If not, press Not them.')), el('div', { className: 'row' }, el('button', { id: 'notThem', onclick: () => { closeSheet(); removePal(c.id, true); } }, T('Not them')), el('button', { id: 'sameOnes', style: 'background:var(--hot)', onclick: closeSheet }, T('Yes, same ones'))));
  else sheet(el('h2', middle, c.at === 'wait' ? T('Waiting for a yes…') : T('Calling…')), el('p', { className: 'number' }, showNumber(c.number)), c.pics && stickers3(c.pics), el('p', {}, c.at === 'wait' ? T('Your friend should see these three stickers too.') : T('Your friend needs SHAKE!! open, with Internet switched on. It keeps trying while SHAKE!! is open.')), el('div', { className: 'row' }, el('button', { id: 'stopCall', onclick: stop }, T('Stop')), el('button', { id: 'hideCall', onclick: closeSheet }, T('Hide'))));
  $('sheet').dataset.call = '1';
}
// Leaving someone. They get told, right away or the next time both apps are open; until then their old secret is kept to prove it's really me.
let leaving = read('leaving', {}); const keepLeaving = () => save('leaving', leaving);
const forgetRoom = id => { if (line()) line().forget(id); else if (book) keepBook({ ...book, friends: book.friends.filter(f => f.id !== id) }); };
for (const id in leaving) if (Date.now() - leaving[id].ts > 60 * 864e5) { delete leaving[id]; keepLeaving(); if (book) keepBook({ ...book, friends: book.friends.filter(f => f.id !== id || !f.left) }); } // long gone
function dropPal(id) { delete pals[id]; dropPost(id); feed.forget(id); changedPals(); drawMates(); }
function removePal(id, quiet) {
  const k = pals[id]?.k; if (k && !quiet) { leaving[id] = { k, ts: Date.now() }; keepLeaving(); if (line()) line().leave(id); else if (book) { for (const f of book.friends) if (f.id === id) f.left = true; keepBook(book); } } else forgetRoom(id);
  send({ t: 'unfriend', id }); dropPal(id);
}
function askLeave(id) {
  const p = pals[id]; if (!p) return;
  sheet(face(p, 'xl'), el('h2', { style: 'text-align:center;margin-top:14px' }, T('Leave {0}?', p.name)), el('p', middle, T('{0} will be told that you left. You can connect again later.', p.name)),
    el('div', { className: 'row' }, el('button', { id: 'stay', onclick: closeSheet }, T('Stay')), el('button', { id: 'leaveNow', style: 'background:var(--hot)', onclick: () => { closeSheet(); removePal(id); play('whoosh'); toast(T('You left {0}.', p.name)); } }, T('Leave'))));
}
// Who you're connected to right now, on the home screen.
function drawMates() { const ids = mesh ? mesh.close().filter(id => pals[id]) : []; $('mates').hidden = !ids.length; $('mates').replaceChildren(...ids.map(id => { const b = el('button', { type: 'button', className: 'mate', onclick: () => askLeave(id) }, el('i'), el('span', {}, pals[id].name), el('b', {}, T('Leave'))); b.dataset.id = id; return b; })); }
const hideRing = id => { const i = rings.findIndex(r => r.id === id); if (i >= 0) rings.splice(i, 1); if ($('sheet').dataset.ring === id) closeSheet(); };
function showRing() {
  const r = rings[0]; if (!r) return; if (!free()) return setTimeout(showRing, 800); // whatever they're doing comes first
  const say = a => () => { rings.shift(); closeSheet(); const ok = line()?.answer(r.id, a); if (ok && a === 'yes') { play('meet'); toast(T('Connected with {0}!', r.name)); } else if (ok && a === 'block') toast(T('Blocked. They won’t be told.')); setTimeout(showRing, 600); };
  buzz([40, 40, 40]); play('meet'); sheet(face(r, 'xl'), el('h2', { style: 'text-align:center;margin-top:14px' }, T('{0} wants to connect', r.name)), r.number && el('p', { className: 'number' }, showNumber(r.number)), stickers3(r.pics),
    el('p', {}, T('Ask your friend which three stickers they see. Only say yes if they’re the same as these.')), el('div', { className: 'row' }, el('button', { id: 'ringNo', onclick: say('no') }, T('No')), el('button', { id: 'ringYes', style: 'background:var(--hot)', onclick: say('yes') }, T('Yes!'))), el('button', { className: 'plain', id: 'ringBlock', style: 'width:100%', onclick: say('block') }, T('Block')));
  $('sheet').dataset.meet = '1'; $('sheet').dataset.ring = r.id;
}
const LINE = {
  ring(r) { rings.push(r); const t = T('{0} wants to connect', r.name); if (away() && !native.far) notice(t, T('Tap to answer'), 'people', {}); else if (!free()) toast(t); if (rings.length === 1) showRing(); },
  unring: hideRing,
  calling(c) {
    const was = calling, mine = $('sheet').open && $('sheet').dataset.call; calling = c.at === 'ring' || c.at === 'wait' ? c : null; if (c.at === 'yes' || c.at === 'no') save('calling', '');
    if (c.at === 'yes') { play('meet'); if (mine || free()) { calling = c; showCall(); calling = null; } else toast(T('Connected with {0}!', c.name)); }
    else if (c.at === 'no') { if (mine) closeSheet(); toast(T('They said no.')); } else if (c.at === 'wait' && was && (mine || free())) showCall();
  },
  friend(f) { if (leaving[f.id]) { delete leaving[f.id]; keepLeaving(); } if (!pals[f.id]?.k) pals[f.id] = { ...pals[f.id], k: f.secret }; remember({ ...pals[f.id], id: f.id, name: f.name, hue: f.hue }); mesh.again(f.id); },
};
async function copyText(s) { try { await navigator.clipboard.writeText(s); return true; } catch { const t = el('textarea', { value: s }); ($('sheet').open ? $('sheet') : document.body).append(t); t.select(); const ok = document.execCommand('copy'); t.remove(); return ok; } }
function connect() {
  if (native) {
    radio = native.far ? native : new Both(native, (...a) => window.fromNative(...a)); mesh = new Mesh({ native: radio, me: () => me, emit: m => on[m.t]?.(m),
      lets: id => !!pals[id]?.letIn, gave: (id, x) => gave[x] === id,
      left: id => leaving[id]?.k, secrets: { get: id => pals[id]?.k, set: (id, k) => { if (leaving[id]) { delete leaving[id]; keepLeaving(); for (const f of book?.friends ?? []) if (f.id === id) delete f.left; keepBook(book); } pals[id] = { ...pals[id], k }; save('pals', pals); } } });
    window.fromNative = (...a) => {
      if (a[0] === 'motion') { const t = performance.now(); dual?.feet?.reading(sideways(a[1], a[2]), t); shaker.reading({ x: a[1], y: a[2], z: a[3] }, null, t); }
      else if (a[0] === 'shown') { shown = a[1]; if (!shown) { closeCamera(); tl.rest(); } else { redrawBell(); if (!$('sheet').open) tl.wake(); radio.far?.beacon(); } }
      else if (a[0] === 'open') follow(a[1]);
      else if (a[0] === 'back') back();
      else if (a[0] === 'online') { online = a[1]; drawOnline(); }
      else if (Object.hasOwn(LINE, a[0])) LINE[a[0]](...a.slice(1));
      else if (a[0] === 'toobig') toast(T('Too big. The limit is {0} MB.', a[1]));
      else if (a[0] === 'inset') low(a[1]);
      else mesh.fromNative(...a);
    };
    feed.open().catch(() => {}).then(() => native.far && booked.then(() => native.use(asMe()))).then(() => mesh.start()).then(internet); return keep();
  }
  ws = new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`);
  ws.onopen = () => send({ t: 'hello', key: me.key, name: me.name, addr: me.addr, pic: me.pic, hue: me.hue, status: me.status, font: me.font, color: me.color, friends: Object.keys(pals), geo });
  ws.onmessage = e => { const m = JSON.parse(e.data); on[m.t]?.(m); };
  ws.onclose = e => {
    $('net').hidden = false; $('stage').classList.remove('on');
    if (dual && !solo) closeDual(); // dancing alone needs no connection
    if ($('sheet').dataset.meet) closeSheet();
    if (e.code === 4000) { $('net').textContent = T('SHAKE!! is open somewhere else'); return; }
    // Local mode only: iPhones can refuse the live connection until the certificate is trusted.
    if (retry >= 2 && /^[\d.]+$/.test(location.hostname)) $('net').replaceChildren(T('Can’t connect.') + ' ', el('a', { href: '/setup', style: 'color:inherit' }, T('On iPhone? Fix it here')));
    setTimeout(connect, Math.min(5000, 300 * 2 ** retry++));
  };
}
document.addEventListener('visibilitychange', () => { if (!document.hidden) awake(); });
const awake = () => navigator.wakeLock?.request('screen').catch(() => {});

let lastRadio = null, someone = false, cantLook = false, radioOff = false, shown = true; // shown: is the app on screen (Android only)
const remember = w => { pals[w.id] = { ...pals[w.id], name: w.name, hue: w.hue, status: w.status, font: w.font, color: w.color, addr: w.addr, pic: w.pic, zero: w.zero, ts: Date.now() }; save('pals', pals); drawPeople(); };
const on = {
  left(m) {
    const p = pals[m.who.id], t = T('{0} left the connection', m.who.name); if (!p) return; dropPal(m.who.id); setTimeout(() => { if (!pals[m.who.id]) forgetRoom(m.who.id); }, 1500); // a moment, so my answer still gets there
    if (away() && !native.far) notice(t, T('You’re not connected any more.'), 'shake', { who: p }); else {
      const show = () => { if (pals[m.who.id]) return; if (!free()) return setTimeout(show, 800); sheet(face(p, 'xl'), el('h2', { style: 'text-align:center;margin-top:14px' }, t), el('p', middle, T('You’re not connected any more.')), el('button', { className: 'big', id: 'leftOk', onclick: closeSheet }, T('OK'))); }; // busy: it waits
      if (!free()) toast(t); show();
    }
  },
  leftok(m) { if (!leaving[m.id]) return; delete leaving[m.id]; keepLeaving(); forgetRoom(m.id); },
  near(m) { drawMates(); desk?.near([...mesh.links.values()].filter(l => l.who && !l.leaving).map(l => l.who)); for (const { who } of mesh.links.values()) if (who?.zero && pals[who.id] && !pals[who.id].zero) { pals[who.id].zero = true; changedPals(); } if (radioOff && !m.n) { if (someone) { someone = false; on.radio(lastRadio); } return; } if (m.n > 0 && !someone) soft('link'); someone = m.n > 0; $('net').hidden = m.n > 0; $('net').textContent = T('Looking for phones nearby…'); },
  radio(m) { drawOnline(); lastRadio = m; radioOff = !m.ok; cantLook = m.fix === 'allow'; $('net').hidden = m.ok || someone; if (m.ok) mesh.near(); else if (someone) return; else if (m.fix === 'allow') $('net').hidden = true; // no message for this: the phone's own pop-up asks, and shaking asks again
    else if (m.fix !== 'location') $('net').textContent = T(m.text);
    else if (!$('locate')) $('net').replaceChildren(el('button', { id: 'locate', onclick: () => native.locate() }, T(m.text))); },
  arriving(m) { const b = $('arr-' + m.file); if (b) b.textContent = T('Arriving… {0}%', Math.round(m.part * 100)); },
  welcome(m) { retry = 0; maxFile = m.maxFile; $('net').hidden = true; if (items.length || dualPick) load(); },
  loaded(m) { if (!m.ok) { empty(); toast(T('That expired. Pick it again.')); } },
  unloaded(m) {
    const sent = items.filter(i => !m.left.includes(i.n)); if (!m.xs.length && !dualPick) return;
    $('env').classList.add('go'); play('whoosh');
    items = items.filter(i => !sent.includes(i)); if (!m.xs.length) dualPick = null;
    setTimeout(() => { $('env').classList.remove('go'); sent.forEach(forget); drawSlot(); }, 340);
    if (m.xs.length) { flight = { xs: new Set(m.xs), ms: 0 }; say(T('Whoosh! Your envelope is on its way…'), 60000); }
  },
  landed(m) {
    if (mesh) { gave[m.x] = m.who.id; const all = Object.keys(gave); if (all.length > 500) delete gave[all[0]]; save('gave', gave); }
    if (m.direct) return posted(m);
    if (!flight?.xs.delete(m.x)) return;
    flight.ms = Math.max(flight.ms, m.ms); if (flight.xs.size) return;
    buzz(40); play('arrived'); say(T('Landed on {0}’s phone in {1}s', m.who.name, (flight.ms / 1000).toFixed(2)), 5000); flight = null;
  },
  noreply(m) { const o = posting.get(m.x); posting.delete(m.x); if (o) shakeInstead(o); },
  trusted(m) { drawMates(); if (pals[m.id]?.buddy === 'asked') send({ t: 'buddy', id: m.id, say: 'ask' }); post(m.id); feed.sync(m.id); },
  tl(m) { feed.hear(m.who, m.m); },
  gone(m) { drawMates(); if (mesh) feed.gone(m.id); for (const [x, o] of posting) if (o.to === m.id) posting.delete(x); if (m.lost && flight) { flight = null; say(T('It dropped on the way. Pick it and shake again.')); } },
  buddy(m) {
    const p = pals[m.who.id]; if (!p) return;
    if (m.say === 'ask') {
      if (p.letIn) return send({ t: 'buddy', id: m.who.id, say: 'yes' });
      if (!p.asks) { const t = T('{0} wants to be your no-shake buddy', p.name); if (!away()) toast(T('{0}. See People.', t)); else notice(t, T('Tap to answer'), 'people', { who: m.who }); }
      p.asks = true;
    } else if (m.say === 'yes') { if (p.buddy === 'asked') { const t = T('{0} is now your no-shake buddy!', p.name); if (!away()) play('meet'), toast(t); else notice(t, T('Tap to see it'), 'people', { who: m.who }); } if (p.buddy) p.buddy = 'yes'; }
    else if (p.buddy) { delete p.buddy; dropPost(m.who.id, true); toast(T('{0} isn’t taking no-shake stuff.', p.name)); }
    changedPals();
  },
  miss(m) {
    calmStage(); play('oops');
    say({ far: me.addr === 'hotlive' ? T('Too far apart for @hotlive.apk. Get right next to each other!') : T('Too far apart for one of your addresses. Move closer!'), alone: T('No phone found yet. Open SHAKE!! on theirs, with Bluetooth on.'), crowd: T('Too many people shaking! Try again, just you two.'), location: T('Nobody found. Allow location for SHAKE!!, or join the same Wi-Fi.'), nobody: T('Nobody shook back. Shake at the same time!') }[m.why], 4500);
  },
  meet(m) {
    calmStage(); buzz([40, 40, 40]); play('meet');
    sheet(face(m.who, 'xl'), el('h2', { style: 'text-align:center;margin-top:14px' }, T('Is this {0}?', m.who.name)),
      el('p', { className: 'addr', style: 'text-align:center' }, address(m.who), ' ', tag(m.who)),
      el('p', {}, T('You only check once. After that, shakes go straight through.')),
      el('div', { className: 'row' },
        el('button', { onclick: () => { send({ t: 'answer', yes: false }); closeSheet(); } }, T('No')),
        el('button', { id: 'yes', style: 'background:var(--hot)', onclick: e => { send({ t: 'answer', yes: true }); e.target.disabled = true; e.target.textContent = T('Waiting for them…'); } }, T('Yes!'))));
    $('sheet').dataset.meet = '1';
  },
  nomeet(m) { closeSheet(); toast(m.why === 'timeout' ? T('Took too long. Shake again.') : T('Not connected.')); },
  match(m) {
    closeSheet(); calmStage(); remember(m.who); buzz(60); if (!m.sending && !m.getting) play('meet');
    if (m.held) say(T('That reply is for {0}, so it stayed in your envelope.', items.find(i => i.to)?.toName || T('someone else')), 5000);
    else if (!m.sending && !m.getting) say(T('You’re connected with {0}!', m.who.name));
  },
  async receive(m) {
    const got = () => send({ t: 'got', x: m.x, to: m.from.id }), i = m.item;
    if (m.direct && (arrived.has(m.x) || await cardWith(m.x))) { if (i.blob) mesh.fetchFile(i.blob, i.type).catch(() => {}); return got(); } // sent twice after a dropped link
    arrived.add(m.x);
    remember(i.kind === 'status' && !i.re ? { ...m.from, status: i.text, font: i.font, color: i.color } : m.from);
    const rec = { id: m.x, from: m.from, kind: i.kind, text: i.text, font: i.font, color: i.color, size: i.size, re: i.re, of: m.of, cap: i.cap, ts: Date.now() }; let chain;
    const show = shown && !dual && !cameraBusy() && !$('sheet').open && !tl?.watching();
    if (shown) { buzz([80, 40, 80]); if (!cameraBusy()) play('land'); }
    // Online it plays while the rest arrives; phone to phone, a small preview shows first.
    const card = show && addDrop(m.g, rec, mesh || !i.blob ? null : `/blob/${i.blob}`, i.blob && mesh && i, m.n === 1 && (i.kind === 'photo' || i.kind === 'video'));
    if (i.blob) {
      try {
        if (mesh) rec.blob = await mesh.fetchFile(i.blob, i.type);
        else { const r = await fetch(`/blob/${i.blob}`); if (!r.ok) throw 0; rec.blob = await r.blob(); }
        if (card) mesh ? card.replaceWith(dropCard(rec, URL.createObjectURL(rec.blob))) : (card.querySelector('.row').prepend(saveBtn(rec)), ownCopy(card, rec.blob));
      } catch { arrived.delete(m.x); card?.remove(); if (!$('drop').querySelector('.card')) closeDrop(); if (shown) toast(T('Something dropped on the way. Ask them to send it again.')); return; }
    }
    try { await inTurn(async () => { const c = cardFor(await cards(), m.from.id, rec); if (c) chain = grow(c, rec); await stuff('readwrite', s => s.put(chain || rec)); }); } catch { if (m.direct) { arrived.delete(m.x); return; } toast(T('Phone storage is full, so this one won’t be kept.')); }
    got(); drawStuff(); if (chain && shown && $('sheet').open && $('sheet').dataset.chain === chain.id) { openChain(chain.id); return play('land'); }
    unseen++; save('unseen', unseen); drawTabs(); if (card && chain && isChain(chain)) card.querySelector('.row')?.prepend(el('button', { className: 'seeChain', onclick: () => { closeDrop(); openChain(chain.id); } }, T('See the chain')));
    if (native && away()) notice(T(rec.re ? '{0} sent you a reply' : SENT[rec.kind], rec.from.name), (rec.kind !== 'sticker' && rec.text || rec.cap || T('Tap to open it')) + (rec.re ? `\n↩ ${rec.re.kind !== 'sticker' && rec.re.text || T(NAMES[rec.re.kind])}` : ''), 'stuff', { who: rec.from, item: rec.id, image: await pictureOf(rec.kind, rec.blob, rec.text) || i.thumb });
    else if (shown && !show) toast(T('{0}. It’s in Stuff.', T(SENT[rec.kind], rec.from.name)));
  },
  dual: m => dualMsg(m),
};

// ---------- notifications ----------
// For when nobody is looking at SHAKE!!: who it's from with their picture, what it is, and a preview. tab: what a tap opens.
const away = () => !shown || !!desk?.away();
async function portrait(w) { // the picture on a square with round corners, or the first letter on their colour
  try {
    const c = el('canvas', { width: 160, height: 160 }), g = c.getContext('2d'), pic = cleanPic(w.pic); g.beginPath(); g.arc(80, 80, 80, 0, 7); g.clip(); g.fillStyle = HUES[w.hue] || HUES[0]; g.fillRect(0, 0, 160, 160);
    if (pic) { const i = new Image(); i.src = pic; await i.decode(); const k = Math.max(160 / i.naturalWidth, 160 / i.naturalHeight), x = i.naturalWidth * k, y = i.naturalHeight * k; g.drawImage(i, (160 - x) / 2, (160 - y) / 2, x, y); }
    else { g.fillStyle = '#fff'; g.font = '700 86px Wide, sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText((w.name || '?')[0].toUpperCase(), 80, 86); }
    return c.toDataURL('image/png');
  } catch {}
}
async function pictureOf(kind, blob, text) {
  if (kind === 'sticker') try { const i = new Image(); i.src = stickerUrl(text); await i.decode(); const c = el('canvas', { width: 480, height: 240 }), g = c.getContext('2d'); g.fillStyle = '#ffd400'; g.fillRect(0, 0, 480, 240); g.drawImage(i, 130, 10, 220, 220); return c.toDataURL('image/png'); } catch { return; }
  if (!blob || kind !== 'photo' && kind !== 'video') return;
  const url = URL.createObjectURL(blob); try { return await preview(kind, url, 720, 400000); } finally { URL.revokeObjectURL(url); }
}
async function notice(title, text, tab, { who, image, item } = {}) {
  const more = { who: who?.id, face: who && await portrait(who), image, item, reply: T('Reply'), react: T('React') };
  native.notify(title, text, tab, JSON.stringify(more));
}
let fresh = [], freshT; // posts often come a few at once, and that's one notification
function newPostNotice(p) {
  fresh.push(p); clearTimeout(freshT);
  freshT = setTimeout(async () => {
    const all = fresh; fresh = []; if (!away()) return; const p = all.at(-1), who = { id: p.by, ...person(p) };
    if (all.length > 1) return notice(T('{0} new posts on the Timeline', all.length), [...new Set(all.map(x => person(x).name))].join(', '), 'timeline', { who });
    notice(T('{0} posted something new', who.name), p.kind !== 'sticker' && p.text || p.cap || T('Tap to see it'), 'timeline', { who, image: await pictureOf(p.kind, p.blob, p.text) });
  }, 2500);
}
// A tap can open a place, or go straight to answering: "reply:" or "react:" and which thing.
async function follow(what) {
  const [go, id] = String(what).split(':'); if (!id) return tab(go);
  if (dual || cameraBusy() || $('app').hidden) return; closeSheet(); closeDrop(); tab('stuff');
  const card = await cardWith(id), rec = card && message(card, id); if (!rec || !pals[rec.from.id]) return;
  go === 'react' ? pickSticker(rec) : compose('status', rec);
}

// ---------- what you're sending ----------
// Each thing: { n, kind, text|file, font, color, re, to, url, blob, up }. A Dual travels alone.
let items = [], dualPick = null, counter = 0, flight = null;
const arrived = new Set(), gave = read('gave', {}); // gave: what landed with which friend, so they can answer it without a shake
function forget(i) { if (i.url) URL.revokeObjectURL(i.url); i.xhr?.abort(); }
function empty() { items.forEach(forget); items = []; dualPick = null; load(); drawSlot(); say(); }
function takeOut(i) { play('out'); items = items.filter(k => k !== i); forget(i); load(); drawSlot(); say(); }
const home = () => desk || tab('shake'); // on a Mac the envelope is always in sight
const room = () => items.length < MAX_THINGS || (toast(T('The envelope is full. It holds {0} things.', MAX_THINGS)), false);
function putIn(i) { dualPick = null; i.n = ++counter; items.push(i); home(); drawSlot(); say(); play('drop', items.length); return i; }
const load = () => send({ t: 'load', dual: dualPick, items: items.filter(i => i.up == null).map(({ n, kind, text, font, color, re, to, x, of, blob, type, thumb, cap }) => ({ n, kind, text, font, color, re, to, x, of, blob, cap, ...(mesh && { type, thumb }) })) });
// A tiny picture that travels with the shake itself, so something shows up at once.
async function preview(kind, url, max = 320, limit = 24000) {
  if (kind === 'audio') return;
  const v = kind === 'photo' ? new Image() : el('video', { muted: true, playsInline: true, preload: 'auto' });
  try {
    await Promise.race([new Promise((ok, no) => { v.onerror = no; v[kind === 'photo' ? 'onload' : 'onloadeddata'] = ok; v.src = url; }), new Promise((_, no) => setTimeout(no, 3000))]);
    const w = v.naturalWidth || v.videoWidth, h = v.naturalHeight || v.videoHeight, k = max / Math.max(w, h);
    const c = el('canvas', { width: Math.round(w * k), height: Math.round(h * k) }); c.getContext('2d').drawImage(v, 0, 0, c.width, c.height);
    const d = c.toDataURL('image/jpeg', .5); return d.length <= limit ? d : undefined;
  } catch {}
}
function peek(i) {
  if (i.kind === 'sticker') return sticker(i.text);
  if (i.thumb) return el('img', { src: i.thumb, alt: '' });
  if (i.kind === 'photo' && i.url) return el('img', { src: i.url, alt: '' });
  if (i.kind === 'video' && i.url) return el('video', { src: i.url + '#t=0.1', muted: true, playsInline: true, preload: 'metadata' });
  return icon(i.kind);
}
function drawSlot() {
  const env = $('env'), full = items.length > 0 || !!dualPick, last = items.at(-1);
  env.classList.toggle('shut', full && !readying()); env.classList.toggle('full-up', full);
  desk?.drawn({ me, dualPick }); $('envFrom').textContent = address(me); $('stamp').replaceChildren(face(me)); // your picture is the stamp
  $('slot').replaceChildren(...(dualPick ? [icon(dualPick), T(GAMES[dualPick][0])] : last ? [peek(last)] : []));
  $('inside').replaceChildren(...items.map(i => el('div', { className: 'thing' }, peek(i), i.up != null && el('i', { id: 'bar-' + i.n, style: `width:${i.up * 100}%` }), el('button', { ariaLabel: `${T('Take it out')}: ${T(NAMES[i.kind])}`, onclick: () => takeOut(i) }, '×'))),
    ...(items.length ? [el('span', {}, T('{0} of {1}', items.length, MAX_THINGS))] : dualPick ? [el('button', { className: 'plain', onclick: empty }, T('Take it out'))] : []));
  const near = mesh && items.length && !readying() ? Object.entries(pals).filter(([id, p]) => p.buddy === 'yes' && !items.some(i => i.to && i.to !== id)) : [];
  $('noshake').replaceChildren(...near.map(([id, p]) => el('button', { onclick: () => sendDirect(id) }, face(p), T('Send to {0}, no shake', p.name))));
}
function progress(i, part) { i.up = part; const b = $('bar-' + i.n); if (b) b.style.width = part * 100 + '%'; say(); }
async function shrink(file) { // photos go out as ~1600px JPEGs so they land fast
  if (file.type === 'image/gif') return file;
  const img = new Image(), url = URL.createObjectURL(file);
  try {
    img.src = url; await img.decode();
    const k = Math.min(1, (mesh ? 1280 : 1600) / Math.max(img.naturalWidth, img.naturalHeight));
    const c = el('canvas', { width: Math.round(img.naturalWidth * k), height: Math.round(img.naturalHeight * k) });
    const g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height); g.drawImage(img, 0, 0, c.width, c.height);
    return signed(await new Promise((ok, no) => c.toBlob(b => b ? ok(b) : no(), 'image/jpeg', mesh ? .75 : .82)), await madeOn(file));
  } finally { URL.revokeObjectURL(url); }
}
// The file goes up as soon as you pick it, so the shake itself has nothing to wait for.
async function setFile(kind, file, more) {
  try { if (kind === 'photo') file = await shrink(file); } catch { return toast(T('Couldn’t open that photo.')); }
  if (file.size > maxFile) return toast(T('Too big. The limit is {0} MB.', Math.round(maxFile / 1048576)));
  if (!room()) return;
  const type = (file.type || { video: 'video/mp4', audio: 'audio/mpeg' }[kind]).split(';')[0];
  const mine = putIn({ kind, file, type, cap: cleanCaption(more?.cap), url: URL.createObjectURL(file), up: 0 }), here = () => items.includes(mine);
  const ready = id => { mine.blob = id; mine.up = null; load(); drawSlot(); say(); play('ready'); };
  if (mesh) {
    try {
      mine.thumb = await preview(kind, mine.url);
      const id = await mesh.stage(file, p => { if (here()) progress(mine, p); }, () => !here());
      if (here()) ready(id); else if (id) radio.dropFile(id);
    } catch { if (here()) { takeOut(mine); toast(T('That didn’t load. Is the phone full?')); } }
    return;
  }
  const x = mine.xhr = new XMLHttpRequest();
  x.open('POST', '/blob'); x.setRequestHeader('x-key', me.key); x.setRequestHeader('content-type', type);
  x.upload.onprogress = e => { if (here()) progress(mine, e.loaded / e.total); };
  x.onload = () => {
    if (!here()) return;
    if (x.status !== 201) { takeOut(mine); return toast(T(x.responseText) || T('That didn’t load.')); }
    mine.xhr = null; ready(JSON.parse(x.responseText).id);
  };
  x.onerror = () => { if (here()) { takeOut(mine); toast(T('No connection. Try again.')); } };
  x.send(file);
}
function pickFile(accept, use) {
  const f = $('file'); f.accept = accept; f.value = '';
  f.onchange = () => { if (f.files[0]) use(f.files[0]); }; f.click();
}
function chooseMedia(use = setFile, only) {
  sheet(el('h2', {}, only ? T(only === 'photo' ? 'Post a photo' : 'Post a video') : T('Media')),
    el('button', { className: 'big', id: 'fromCam', onclick: async e => { const r = e.currentTarget.getBoundingClientRect(); closeSheet(); play('camera'); const s = await takeShot(toast, { x: r.x + r.width / 2, y: r.y + r.height / 2 }); if (s) edit(s, use); } }, T('My camera')),
    el('button', { className: 'big', id: 'fromRoll', style: 'background:var(--sky)', onclick: () => { closeSheet(); pickFile(only === 'photo' ? 'image/*' : only === 'video' ? 'video/*' : 'image/*,video/*', f => {
      const kind = f.type.startsWith('video/') ? 'video' : f.type.startsWith('image/') ? 'photo' : null;
      if (!kind) return toast(T('Pick a photo or a video.'));
      if (f.type === 'image/gif') return use('photo', f); // drawing on a GIF would freeze it
      edit({ kind, blob: f }, use);
    }); } }, T('Camera roll')));
}
async function edit(shot, use = setFile) { const e = await editShot(shot, address(me), toast, b => saveBlob(b, 'shake-' + Date.now().toString(36)), use !== setFile); if (e) use(e.kind, e.blob, e); }
// The message a reply answers, small enough to travel with it.
const reOf = async reply => reply && { kind: reply.kind, text: (reply.text || '').slice(0, 80), thumb: reply.blob && await thumbOf(reply) };
// A reply is a status or a sticker; these two buttons switch between them.
const replyTabs = (reply, now) => el('div', { className: 'seg' }, ...[['status', 'Status', () => compose('status', reply)], ['sticker', 'Sticker', () => pickSticker(reply)]].map(([k, n, go]) => el('button', { id: 'reply-' + k, ariaPressed: String(k === now), onclick: () => { if (k !== now) go(); } }, T(n))));
async function pickSticker(reply, post, react) { // react: just the stickers, from a photo or video that fills the screen
  if (!post && !reply && !room()) return;
  const re = await reOf(reply);
  sheet(el('h2', {}, react ? T('React') : reply ? T('Reply to {0}', reply.from.name) : T('Stickers')), re && quote(re, reply.from.name), reply && !react && replyTabs(reply, 'sticker'),
    el('div', { className: 'stickers' }, ...stickerBtns(id => { closeSheet(); if (post) return post({ kind: 'sticker', text: id }); closeDrop(); if (reply) return answer(reply, { kind: 'sticker', text: id, re }); putIn({ kind: 'sticker', text: id }); load(); })));
}
// Words. A status has a font and a colour; as a reply it carries the message it answers.
async function compose(kind, reply, post) {
  if (!post && !reply && !room()) return;
  const status = kind === 'status', max = status ? STATUS_MAX : TEXT_MAX;
  const style = { font: cleanFont(me.font), color: cleanColor(me.color) };
  const box = el(status ? 'input' : 'textarea', { id: 'words', maxLength: max, value: status && !reply ? me.status || '' : '', placeholder: reply ? T('Your reply') : status ? T('What are you up to?') : T('Say something'), ariaLabel: T(reply ? 'Reply' : KINDS[kind]), autocomplete: 'off' });
  const left = el('small', { id: 'left' }), show = () => { left.textContent = T('{0} of {1}', box.value.length, max); if (status) paintStatus(bubble, box.value ? style : {}); }, bubble = status && el('div', { className: 'status write' }, box);
  box.oninput = show;
  const re = await reOf(reply);
  sheet(el('h2', {}, reply ? T('Reply to {0}', reply.from.name) : status ? T('Your status') : T('Text')), re && quote(re, reply.from.name), reply && replyTabs(reply, 'status'), bubble || box, left,
    status && fontRow(style.font, f => { style.font = f; show(); }), status && colorRow(style.color, c => { style.color = c; show(); }),
    el('button', { className: 'big', id: 'loadIt', onclick: () => {
      const text = box.value.trim(); if (!text) return;
      if (status && !reply) { Object.assign(me, { status: text, ...style }); save('me', me); profile(); }
      box.blur(); closeSheet(); if (post) return post({ kind, text, ...(status && style) }); closeDrop(); if (reply) return answer(reply, { kind, text, ...style, re }); putIn({ kind, text, ...(status && style) }); load();
    } }, post ? T('Post it') : reply ? T('Send') : T('Put in envelope')));
  show(); box.focus();
}
async function thumbOf(rec) { const url = URL.createObjectURL(rec.blob); try { return await preview(rec.kind, url, 140, 9000); } finally { URL.revokeObjectURL(url); } }
// Pale colours get a dark background, so every status can be read.
function paintStatus(e, { font, color }) {
  const c = color && cleanColor(color), n = c && [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16));
  e.style.fontFamily = FONTS[cleanFont(font)].css; e.style.color = c || ''; e.style.setProperty('--bub', c && n[0] * .3 + n[1] * .59 + n[2] * .11 > 125 ? 'var(--ink)' : '#e6ebf7'); return e;
}
const quote = (re, who) => el('div', { className: 'quote' }, re.kind === 'sticker' ? sticker(re.text) : re.thumb ? el('img', { src: re.thumb, alt: '' }) : icon(re.kind), el('span', {}, el('b', {}, who), re.kind !== 'sticker' && re.text || T(NAMES[re.kind])));

// ---------- no-shake buddies ----------
const posting = new Map(); // thing id -> the outbox entry it belongs to, while it's on its way
const changedPals = () => { save('pals', pals); drawPeople(); drawTabs(); drawSlot(); keep(); };
// Keeps the radio on in the background, but only for people who use no-shake.
async function keep() {
  if (!native) return; const waiting = await outbox('readonly', s => s.count()).catch(() => 0);
  native.keep(waiting > 0 || read('listen', false) || Object.values(pals).some(p => p.letIn || p.buddy), waiting > 0);
}
async function sendDirect(id) {
  const list = items; if (!list.length || readying()) return;
  const entry = { id: newId(), to: id, ts: Date.now(), items: list.map(({ kind, text, font, color, size, re, x, of, type, thumb, cap, file }) => ({ of, x: x || newId(), kind, text, font, color, size, re, type, thumb, cap, file })) };
  try { await outbox('readwrite', s => s.put(entry)); } catch { return toast(T('Your phone is full.')); }
  items = []; load(); // out at once, so anything added next starts a new envelope
  $('env').classList.add('go'); play('whoosh'); setTimeout(() => { $('env').classList.remove('go'); list.forEach(forget); drawSlot(); say(mesh.linkTo(id) ? T('On its way to {0}…', pals[id]?.name) : T('Saved. It goes to {0} when your phones are near each other.', pals[id]?.name), 6000); }, 340);
  post(id); keep();
}
// A reply goes straight back to whoever sent the thing, without a shake. If they aren't close by, it waits for them.
async function answer(rec, item) {
  const id = rec.from.id, x = newId();
  const o = { id: newId(), to: id, toName: rec.from.name, reply: true, ts: Date.now(), items: [{ x, of: rec.id, ...item }] };
  play('whoosh'); inTurn(async () => { const c = await cardWith(rec.id); if (c) await stuff('readwrite', s => s.put(grow(c, { ...item, id: x, mine: true, ts: Date.now() }))); return c; }).then(c => { drawStuff(); if (c && rec.inChain) openChain(c.id); }).catch(() => {});
  if (!mesh) { posting.set(x, o); if (!send({ t: 'reply', to: id, of: rec.id, x, item })) { posting.delete(x); shakeInstead(o); } return; }
  try { await outbox('readwrite', s => s.put(o)); } catch { return toast(T('Your phone is full.')); }
  toast(mesh.linkTo(id) ? T('On its way to {0}…', rec.from.name) : T('Saved. It goes to {0} when your phones are near each other.', rec.from.name)); post(id); keep();
}
// Their SHAKE!! is older, or doesn't remember sending it: then the reply goes the old way, in the envelope.
async function shakeInstead(o) {
  if (dual || cameraBusy() || items.length >= MAX_THINGS) return mesh ? null : toast(T('The envelope is full. It holds {0} things.', MAX_THINGS)); // it stays waiting, and is tried again later
  await outbox('readwrite', s => s.delete(o.id)).catch(() => {});
  for (const i of o.items) putIn({ ...i, to: o.to, toName: o.toName });
  load(); keep(); toast(T('This reply to {0} needs a shake. It’s in your envelope.', o.toName));
}
// Sends whatever is waiting for this buddy. Things keep their ids, so a retry never shows up twice.
async function post(id) {
  const all = await outbox('readonly', s => s.getAll()).catch(() => []);
  for (const o of all.filter(o => o.to === id)) {
    const todo = o.items.filter(i => !posting.has(i.x)); if (!todo.length || !mesh.linkTo(id)) continue;
    if (o.reply && !mesh.takesReplies(id) && pals[id]?.buddy !== 'yes') { await shakeInstead(o); continue; }
    todo.forEach(i => posting.set(i.x, o));
    try { for (const i of todo) if (i.file) i.blob = await mesh.stage(i.file, () => {}); if (!mesh.direct(id, todo)) throw 0; } catch { todo.forEach(i => { posting.delete(i.x); if (i.blob) radio.dropFile(i.blob); }); }
  }
}
async function posted(m) {
  const o = posting.get(m.x); if (!o) return; posting.delete(m.x);
  o.items = o.items.filter(i => i.x !== m.x);
  await outbox('readwrite', s => o.items.length ? s.put({ ...o, items: o.items.map(({ blob, ...i }) => i) }) : s.delete(o.id)).catch(() => {});
  if (!o.items.length) { if (shown) (o.reply ? toast : say)(T('{0} got it!', m.who.name), 5000); keep(); }
}
async function dropPost(id, butReplies) { for (const o of await outbox('readonly', s => s.getAll()).catch(() => [])) if (o.to === id && !(butReplies && o.reply)) await outbox('readwrite', s => s.delete(o.id)); keep(); }
const buddySay = (id, p, say) => { p.letIn = say === 'yes'; delete p.asks; send({ t: 'buddy', id, say }); changedPals(); };
// Everything you can do with one friend, so the list itself stays short.
function palSheet(id, p) {
  const then = f => () => { closeSheet(); f(); }, part = (t, say, f) => el('div', { className: 'palPart' }, el('span', {}, t), el('button', { className: 'plain', onclick: then(f) }, say));
  sheet(el('div', { className: 'who' }, face(p), el('span', {}, address(p), ' ', tag(p))),
    mesh && !p.buddy && el('button', { className: 'big', id: 'addBuddy', onclick: () => {
      if (Object.values(pals).filter(k => k.buddy).length >= MAX_BUDDIES) return toast(T('You can have {0} no-shake buddies. Remove one first.', MAX_BUDDIES));
      closeSheet(); p.buddy = 'asked'; send({ t: 'buddy', id, say: 'ask' }); changedPals();
    } }, T('Make no-shake buddy')),
    mesh && p.buddy && part(p.buddy === 'yes' ? T('Your no-shake buddy.') : T('No-shake buddy: waiting for {0} to say yes.', p.name), T('Remove buddy'), () => { delete p.buddy; dropPost(id, true); changedPals(); }),
    mesh && p.letIn && part(T('{0} can send you stuff without shaking.', p.name), T('Stop'), () => buddySay(id, p, 'no')),
    el('div', { className: 'row' }, el('button', { className: 'soft', id: 'removePal', onclick: then(() => { if (mesh) return askLeave(id); delete pals[id]; send({ t: 'unfriend', id }); dropPost(id); changedPals(); }) }, T('Remove')), el('button', { id: 'palDone', onclick: closeSheet }, T('Done'))));
}
// ---------- the Timeline ----------
// Phone to phone only, so it lives in the Android app.
let newPosts = read('newPosts', 0);
const feed = native && new Feed({
  store: { all: () => kept('readonly', s => s.getAll()), put: p => kept('readwrite', s => s.put(p)), del: id => kept('readwrite', s => s.delete(id)) },
  me: () => ({ id: mesh?.id, name: me.name, hue: me.hue }), near: () => mesh?.close() || [], send: (id, m) => mesh.tl(id, m),
  files: { stage: b => mesh.stage(b, () => {}), send: (id, f) => mesh.sendFile(id, f), drop: f => radio.dropFile(f), fetch: (f, type) => mesh.fetchFile(f, type) },
  busy: () => items.length > 0 || !!dualPick || !!dual || !!flight,
  emit: m => {
    tl?.draw();
    if (m.ev === 'new' && m.p && away()) newPostNotice(m.p);
    if (m.ev === 'new' && (at !== 'timeline' || !shown)) { newPosts++; save('newPosts', newPosts); drawTabs(); }
    else if (m.ev === 'synced' && m.asked) { play('ready'); toast(m.fresh ? T('{0} new from {1}!', m.fresh, m.who.name) : T('You’re all caught up with {0}.', m.who.name)); }
    else if (m.ev === 'full') toast(T('Your phone is full, so that won’t be kept.'));
    else if (m.ev === 'reacted') {
      const t = m.what === 'like' ? T('{0} SHAKE LIKED your post!!', m.who.name) : m.what === 'comment' ? `${m.who.name}: ${m.text}` : T('{0} put a sticker on your post', m.who.name);
      if (away()) pictureOf(m.p.kind, m.p.blob, m.p.text).then(image => notice(t, T('Tap to see it'), 'timeline', { who: m.who, image })); else { if (m.what === 'like' && !cameraBusy() && !dual) tl.burst(); toast(t); }
    }
  },
});
const person = p => p.mine || p.by === mesh?.id ? me : { ...p.from, ...pals[p.by] };
const tl = feed && createTimeline({ feed, icon, face, tag, address, sheet, closeSheet, toast, paintStatus, buzz, newPost, keepFile, person });
// Posts have no watermark; the copy that gets saved does. A video is recorded again for that, so it takes as long as it plays.
async function keepFile(p) {
  const name = `shake-${p.id.slice(0, 6)}`, who = address(person(p)), zero = !!person(p).zero; if (!p.clean) return saveBlob(p.blob, name);
  if (p.kind === 'photo') try { return await saveBlob(await markCopy(p.blob, 'photo', who, { zero }), name); } catch { play('oops'); return toast(T('Couldn’t save it.')); }
  let stop = false; const src = el('video', { playsInline: true }), bar = el('i'), words = el('p', { role: 'status' }, T('Adding the watermark…'));
  tl.rest(); sheet(el('h2', {}, T('Saving video')), el('div', { className: 'saving' }, src), el('div', { className: 'raceway' }, bar), words, el('button', { className: 'plain', style: 'width:100%', onclick: closeSheet }, T('Cancel')));
  $('sheet').onclose = () => { stop = true; };
  try {
    const b = await markCopy(p.blob, 'video', who, { src, zero, stopped: () => stop || !src.isConnected, progress: t => { const all = Number.isFinite(src.duration) ? src.duration : p.secs, k = Math.min(1, t / (all || 30)); bar.style.transform = `scaleX(${k})`; words.textContent = `${T('Adding the watermark…')} ${Math.round(k * 100)}%`; } });
    if (stop || !src.isConnected) return; closeSheet(); await saveBlob(b, name);
  } catch { if (!stop && src.isConnected) { closeSheet(); play('oops'); toast(T('Couldn’t save it.')); } }
  finally { tl.wake(); }
}
function newPost() {
  const done = p => { play('whoosh'); feed.add(p); $('v-timeline').scrollTop = 0; toast(T('Posted! Your buddies get it when they’re near you.')); };
  // A GIF skips the editor, so it asks for its caption here.
  const gif = blob => { const url = URL.createObjectURL(blob), box = el('textarea', { id: 'words', maxLength: CAPTION_MAX, placeholder: T('Write a caption'), ariaLabel: T('Caption') }); sheet(el('h2', {}, T('Post a GIF')), el('div', { className: 'saving' }, el('img', { src: url, alt: '' })), box, el('button', { className: 'big', id: 'loadIt', onclick: () => { closeSheet(); file('photo', blob, { cap: box.value }); } }, T('Post'))); };
  const file = async (kind, blob, more) => {
    if (!more) return gif(blob);
    try { if (kind === 'photo') blob = await shrink(blob); } catch { return toast(T('Couldn’t open that photo.')); }
    if (blob.size > maxFile) return toast(T('Too big. The limit is {0} MB.', Math.round(maxFile / 1048576)));
    const url = URL.createObjectURL(blob), type = (blob.type || 'video/mp4').split(';')[0];
    const thumb = await preview(kind, url); URL.revokeObjectURL(url); done({ kind, type, blob, thumb, cap: cleanCaption(more.cap), secs: Math.round(more.secs || 0), clean: type !== 'image/gif' });
  };
  const go = { text: () => compose('text', null, done), status: () => compose('status', null, done), photo: () => chooseMedia(file, 'photo'), video: () => chooseMedia(file, 'video'), sticker: () => pickSticker(null, done) };
  sheet(el('h2', {}, T('New post')), el('div', { className: 'postKinds' }, ...Object.entries({ text: 'Text', status: 'Status', photo: 'Photo', video: 'Video', sticker: 'Stickers' }).map(([k, n]) => el('button', { id: 'post-' + k, onclick: go[k] }, icon(k), T(n)))),
    el('small', {}, T('Your newest {0} posts stay on your Timeline.', MAX_POSTS)));
}
function recordAudio() {
  if (!room()) return;
  let rec, chunks = [], stream, tick, cancelled = false;
  const stop = () => { hush(false); clearInterval(tick); stream?.getTracks().forEach(t => t.stop()); };
  const btn = el('button', { className: 'big', onclick: async () => {
    if (rec) return rec.stop();
    try { stream = await navigator.mediaDevices.getUserMedia({ audio: true }); } catch { return toast(T('Allow the microphone to record.')); }
    if (cancelled) return stop();
    rec = new MediaRecorder(stream); const t0 = Date.now();
    rec.ondataavailable = e => chunks.push(e.data);
    rec.onstop = () => { stop(); if (cancelled) return; play('stop'); closeSheet(); setFile('audio', new Blob(chunks, { type: (rec.mimeType || 'audio/mp4').split(';')[0].replace('video/', 'audio/') })); };
    hush(true); rec.start(); btn.textContent = `${T('Stop')} 0`;
    tick = setInterval(() => { const s = Math.floor((Date.now() - t0) / 1000); btn.textContent = `${T('Stop')} ${s}`; if (s >= 120) rec.stop(); }, 250);
  } }, T('Record'));
  sheet(el('h2', {}, T('Audio')), btn, el('button', { className: 'plain', onclick: () => { closeSheet(); pickFile('audio/*', f => setFile('audio', f)); } }, T('Choose a sound file instead')));
  $('sheet').onclose = () => { cancelled = true; if (rec?.state === 'recording') rec.stop(); else if (!rec) stop(); };
}

function sheet(...kids) {
  soft('open');
  const d = $('sheet'); if (d.open) d.close();
  d.onclose = null; for (const k of ['meet', 'chain', 'ring', 'call']) delete d.dataset[k]; d.replaceChildren(...kids.filter(Boolean)); d.showModal();
}
function closeSheet() { const d = $('sheet'); if (d.open) { soft('close'); d.close(); } d.replaceChildren(); for (const k of ['meet', 'chain', 'ring', 'call']) delete d.dataset[k]; }
$('sheet').addEventListener('cancel', e => { if ($('sheet').dataset.meet) e.preventDefault(); });
$('sheet').addEventListener('click', e => { if (e.target === $('sheet') && !$('sheet').dataset.meet) closeSheet(); });

// ---------- what lands ----------
let dropped = null; // the envelope on screen
function media(rec, src, live) {
  if (rec.kind === 'photo') return el('img', { src, alt: T('Photo from {0}', rec.from.name) });
  if (rec.kind === 'video') { const v = el('video', { src, controls: true, playsInline: true, loop: true }); if (live) v.play().catch(() => { v.muted = true; v.play().catch(() => {}); }); return v; }
  if (rec.kind === 'audio') { const a = el('audio', { src, controls: true }); if (live) a.play().catch(() => {}); return a; }
  if (rec.kind === 'sticker') return el('div', {}, rec.re && quote(rec.re, T('You')), sticker(rec.text));
  if (rec.kind === 'status') return el('div', {}, rec.re && quote(rec.re, T('You')), inSize(paintStatus(el('p', { className: 'txt status' }, rec.text), rec), rec.size, 26));
  return el('p', { className: 'txt' }, rec.text);
}
async function saveBlob(blob, name) {
  const ext = { 'image/jpeg': 'jpg', 'video/quicktime': 'mov', 'audio/mpeg': 'mp3', 'audio/mp4': 'm4a' }[blob.type] || blob.type.split('/')[1];
  if (mesh && !native.far) {
    const id = await mesh.stage(blob, () => {}).catch(() => null);
    const ok = id && native.saveFile(id, blob.type, name); play(ok ? 'saved' : 'oops');
    return toast(ok ? T('Saved to your phone') : T('Couldn’t save it.'));
  }
  const f = new File([blob], `${name}.${ext}`, { type: blob.type });
  if (navigator.canShare?.({ files: [f] })) try { return await navigator.share({ files: [f] }); } catch (e) { if (e.name === 'AbortError') return; }
  const url = URL.createObjectURL(f), a = el('a', { href: url, download: f.name }); a.click(); setTimeout(() => URL.revokeObjectURL(url), 5000);
}
const saveBtn = rec => el('button', { onclick: () => saveBlob(rec.blob, `shake-${rec.id.slice(0, 6)}`) }, T('Save'));
const replyBtn = rec => el('button', { className: 'reply', onclick: () => compose('status', rec) }, T('Reply'));
// A photo or video that came alone fills the whole screen: tap a video to pause it.
function bare(m) {
  if (m.tagName !== 'VIDEO') return [m];
  const bar = el('i'); m.controls = false; m.onclick = () => m.paused ? m.play().catch(() => {}) : m.pause();
  const tick = () => { if (!m.isConnected) return; if (m.duration) bar.style.transform = `scaleX(${Number.isFinite(m.duration) ? m.currentTime / m.duration : 0})`; requestAnimationFrame(tick); }; requestAnimationFrame(tick);
  return [m, el('div', { className: 'reelBar' }, bar)];
}
function dropCard(rec, src, waiting) {
  const solo = $('drop').classList.contains('solo');
  return el('div', { className: 'card' }, ...(waiting ? [waiting.thumb && el('img', { src: waiting.thumb, alt: T('Preview') }), el('p', { id: 'arr-' + waiting.blob, role: 'status' }, T('Arriving…'))] : solo ? bare(media(rec, src, true)) : [media(rec, src, true)]), rec.cap && el('p', { className: 'cap' }, rec.cap), el('div', { className: 'row' }, solo && !waiting && el('button', { className: 'react', onclick: () => pickSticker(rec, null, true) }, T('React')), rec.blob && saveBtn(rec), !waiting && replyBtn(rec)));
}
// Everything from one envelope lands on one screen.
// The server forgets a file once it has arrived, so what's on screen moves over to our own copy first.
function ownCopy(card, blob) {
  const v = card.querySelector(':scope > img, :scope > video, :scope > audio'); if (!v) return;
  const at = v.currentTime, going = v.paused === false; v.src = URL.createObjectURL(blob);
  if (at) v.currentTime = at; if (going) v.play().catch(() => {});
}
function addDrop(g, rec, src, waiting, solo) {
  if (dropped !== g) {
    closeDrop(); dropped = g; $('drop').classList.toggle('solo', !!solo);
    const still = waiting?.thumb || rec.kind === 'photo' && src, back = solo && el('div', { className: 'reelBack' }); if (back && still) back.style.backgroundImage = `url(${still})`;
    $('drop').replaceChildren(back || '', el('div', { className: 'mail', ariaHidden: 'true' }, el('i')), el('h2', {}, T('From {0}!', rec.from.name)), el('div', { className: 'row addr', style: 'align-items:center;margin:0' }, face(rec.from), el('span', {}, address(rec.from), ' ', tag(rec.from))),
      el('div', { id: 'dropped' }), solo ? el('button', { id: 'dropOk', className: 'round', ariaLabel: T('Close'), onclick: closeDrop }, '×') : el('button', { id: 'dropOk', onclick: closeDrop }, T('Nice')));
    $('drop').hidden = false;
  }
  const card = dropCard(rec, src, waiting); $('dropped').append(card); return card;
}
function closeDrop() { if (dropped) soft('close'); dropped = null; $('drop').replaceChildren(); $('drop').hidden = true; }

// ---------- chains ----------
let chainUrl, writing; // writing: the bar you're using, and whose chain it belongs to
// Everything the two of you said, first to last, each thing hooked onto the one before.
async function openChain(id) {
  const c = (await cards()).find(r => r.id === id); if (!c) return; if (chainUrl) URL.revokeObjectURL(chainUrl); chainUrl = c.blob && URL.createObjectURL(c.blob);
  const words = m => { const p = el('p', {}, m.text); if (m.kind === 'status') { p.style.fontFamily = FONTS[cleanFont(m.font)].css; inSize(p, m.size); } return p; };
  const what = m => m.blob ? el('div', {}, media(m, chainUrl), m.cap && el('p', {}, m.cap)) : m.kind === 'sticker' ? sticker(m.text) : m.kind === 'status' || m.kind === 'text' ? words(m) : el('div', {}, m.thumb ? el('img', { src: m.thumb, alt: T(NAMES[m.kind]) }) : icon(m.kind), el('small', {}, T(NAMES[m.kind])));
  const list = el('div', { className: 'chain', role: 'list', tabIndex: 0 }, ...history(c).map(m => el('div', { role: 'listitem', ariaLabel: m.mine ? T('You') : c.from.name, className: m.mine ? 'mine' : 'theirs' }, !m.mine && face(c.from), rim(el('div', { className: 'ring' }, what(m)), m)))), to = newest(c);
  const again = $('sheet').open && $('sheet').dataset.chain === id; if (!again) sheet(); const d = $('sheet'), bar = pals[c.from.id] && (writing?.id === id ? writing.bar : writeBar()); writing = bar && { id, bar }; d.dataset.chain = id; if (bar) bar.to = to; // the bar stays as it is, so nothing you're writing gets lost d.onclose = () => d.querySelectorAll('video, audio').forEach(m => m.pause());
  const top = el('div', { className: 'chainTop' }, el('button', { ariaLabel: T('Close'), onclick: closeSheet }, icon('next')), face(c.from), el('h2', {}, T('Chain with {0}', c.from.name)), c.blob && el('button', { className: 'keep', ariaLabel: T('Save'), title: T('Save'), onclick: () => saveBlob(c.blob, `shake-${c.id.slice(0, 6)}`) }, icon('save')));
  if (!again) { bar?.shut(); d.replaceChildren(top, list, bar || ''); } else { const old = d.querySelector('.chain'); d.querySelector('.chainTop').replaceWith(top); old.replaceWith(list); }
  let low = true; const end = () => { hookUp(list); if (low) list.scrollTop = list.scrollHeight; }; end(); list.querySelectorAll('img').forEach(i => i.decode?.().then(end).catch(() => {}));
  list.onscroll = () => { low = list.scrollHeight - list.scrollTop - list.clientHeight < 60; }; new ResizeObserver(end).observe(list); // the keyboard and the panel push the newest link up, not out of sight
  list.onpointerdown = () => bar?.shut(); document.fonts?.ready.then(end);
}
// A chain of paperclips from each bubble to the next, tucked in behind them where they come closest: the shorter the messages, the longer and more slanted it gets.
function hookUp(list) {
  list.querySelectorAll('.hook').forEach(h => h.remove()); const rings = [...list.querySelectorAll('.ring')], at = r => { const row = r.parentElement, l = row.offsetLeft + r.offsetLeft, t = row.offsetTop + r.offsetTop; return { l, t, r: l + r.offsetWidth, b: t + r.offsetHeight }; }; // where things are laid out, whatever is still moving
  for (let i = 1; i < rings.length; i++) {
    const [a, b] = [at(rings[i - 1]), at(rings[i])], right = (b.l + b.r) >= (a.l + a.r), from = Math.max(a.l, b.l), to = Math.min(a.r, b.r);
    let x1, x2; if (to - from < 110) { x1 = right ? a.r - 20 : a.l + 20; x2 = right ? b.l + 20 : b.r - 20; } else { const mid = (from + to) / 2, k = right ? 34 : -34; x1 = mid - k; x2 = mid + k; }
    const y1 = a.b - 8, y2 = b.t + 8, long = Math.hypot(x2 - x1, y2 - y1) + 24, h = el('i', { className: 'hook', ariaHidden: 'true' }), n = Math.max(2, Math.round((long - 54) / 43) + 1), step = (long - 54) / (n - 1);
    let clips = ''; for (let k = 0; k < n; k++) clips += `<path transform="translate(${k * step} 0) rotate(${k % 2 ? 7 : -7} 27 10)" d="M39 14.500H17a4.500 4.500 0 0 1 0-9H45a6.500 6.500 0 0 1 0 13H11A8.500 8.500 0 0 1 11 1.500H40"/>`;
    h.style.width = long + 'px'; h.style.left = (x1 + x2 - long) / 2 + 'px'; h.style.top = (y1 + y2) / 2 - 10 + 'px'; h.style.transform = `rotate(${Math.atan2(y2 - y1, x2 - x1)}rad)`;
    h.innerHTML = `<svg width="${long}" height="20" viewBox="0 0 ${long} 20"><g class="dark">${clips}</g><g class="shine">${clips}</g></svg>`; list.append(h);
  }
}
addEventListener('resize', () => document.querySelectorAll('.chain').forEach(hookUp));
// Bigger or smaller letters, when that was picked for a reply.
function inSize(e, size, base = 20) { if (size) e.style.fontSize = base * SIZES[size] + 'px'; return e; }
// The bar under a chain: write and send. Fonts, sizes, colours and stickers only show up once it's in use.
function writeBar() {
  const style = { font: cleanFont(me.font), color: cleanColor(me.color), size: 'm' };
  const reply = async item => { const to = { ...bar.to, inChain: true }; answer(to, { ...item, re: await reOf(to) }); };
  const box = el('input', { id: 'say2', maxLength: STATUS_MAX, placeholder: T('Your reply'), ariaLabel: T('Your reply'), autocomplete: 'off', enterKeyHint: 'send' }), left = el('small', { ariaHidden: 'true' });
  const show = () => { const n = STATUS_MAX - box.value.length; left.textContent = n <= 10 ? n : ''; box.style.fontFamily = box.value ? FONTS[style.font].css : ''; box.style.fontSize = ''; if (box.value) inSize(box, style.size, 18); pill.style.setProperty('--c', style.color); pill.classList.toggle('pale', style.color === '#ffffff'); };
  const open = what => { bar.dataset.open = what; stick.ariaPressed = String(what === 'stickers'); looks.hidden = what !== 'looks'; picks.hidden = what !== 'stickers'; };
  const go = () => { const text = box.value.trim(); if (!text) return box.focus(); reply({ kind: 'status', text, font: style.font, color: style.color, ...(cleanSize(style.size) && { size: style.size }) }); box.value = ''; show(); };
  const sizes = el('div', { className: 'sizes' }, ...Object.keys(SIZES).map((k, i) => el('button', { type: 'button', id: 'size-' + k, ariaLabel: `${T('Text size')} ${i + 1}`, ariaPressed: String(k === 'm'), onclick: e => { style.size = k; for (const b of sizes.children) b.ariaPressed = String(b === e.currentTarget); show(); } }, 'A')));
  const looks = el('div', { className: 'looks', hidden: true }, el('div', { className: 'looksTop' }, fontRow(style.font, f => { style.font = f; show(); }), sizes), colorRow(style.color, c => { style.color = c; show(); }));
  const picks = el('div', { className: 'picks', hidden: true }, ...stickerBtns(id => { open('looks'); reply({ kind: 'sticker', text: id }); }));
  const stick = el('button', { type: 'button', className: 'stick', ariaLabel: T('Stickers'), ariaPressed: 'false', onclick: () => open(bar.dataset.open === 'stickers' ? 'looks' : 'stickers') }, icon('sticker'));
  const pill = el('div', { className: 'pill' }, box, left);
  const bar = el('div', { className: 'chainLow' }, looks, picks, el('div', { className: 'sayRow' }, stick, pill, el('button', { type: 'button', className: 'sendIt', ariaLabel: T('Send'), onclick: go }, icon('plane'))));
  box.oninput = show; box.onfocus = box.onclick = () => open('looks'); box.onkeydown = e => { if (e.key === 'Enter' && !e.isComposing) { e.preventDefault(); go(); } };
  bar.onmousedown = e => { if (e.target !== box) e.preventDefault(); }; // pressing a colour doesn't put the keyboard away
  bar.shut = () => { if (!bar.dataset.open) return false; box.blur(); open(''); return true; }; show(); return bar;
}
// A status gives its bubble an outline in the colour it was written in; a sticker has no bubble.
const rim = (e, m) => { e.classList.toggle('bare', m.kind === 'sticker'); if (m.kind === 'status' && m.color) { e.style.setProperty('--c', cleanColor(m.color)); e.classList.toggle('pale', m.color === '#ffffff'); } return e; };
// On its card in Stuff a chain shows its newest links.
function chainCard(r, src, who, bin) {
  const all = history(r), bit = m => rim(el('span', { className: 'bit' + (m.mine ? ' mine' : '') }, m.kind === 'sticker' ? sticker(m.text) : m.kind === 'photo' && m.blob ? el('img', { src, alt: '' }) : m.thumb ? el('img', { src: m.thumb, alt: '' }) : m.text && m.kind !== 'audio' ? el('i', {}, m.text) : icon(m.kind)), m);
  return el('div', { className: 'card chainCard' }, who, el('button', { className: 'openChain', onclick: () => openChain(r.id) }, el('span', { className: 'bits', ariaHidden: 'true' }, ...all.slice(-4).map(bit)), el('span', {}, el('b', {}, icon('link'), el('span', {}, T('A chain of {0}', all.length))), T('See it all'))), el('div', { className: 'row' }, pals[r.from.id] && replyBtn(newest(r)), bin));
}

let urls = [];
async function drawStuff() {
  if ($('v-stuff').hidden) return;
  let all = []; try { all = await stuff('readonly', s => s.getAll()); } catch {}
  urls.forEach(URL.revokeObjectURL); urls = [];
  all.sort((a, b) => b.ts - a.ts);
  $('stuff').replaceChildren(...(all.length ? all.map(r => {
    let src; if (r.blob) urls.push(src = URL.createObjectURL(r.blob));
    const said = links(r)[0], who = el('div', { className: 'who' }, face(r.from), el('span', {}, address(r.from), ' ', tag(r.from)), el('time', {}, new Date(r.ts).toLocaleString(lang(), { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })));
    const bin = el('button', { className: 'plain', onclick: async () => { await inTurn(() => stuff('readwrite', s => s.delete(r.id))); drawStuff(); } }, T('Delete')); if (isChain(r)) return chainCard(r, src, who, bin);
    return el('div', { className: 'card' }, who,
      media(r, src), r.cap && el('p', { className: 'cap' }, r.cap), said?.mine && el('div', { className: 'youSaid' }, el('small', {}, T('You replied')), said.kind === 'sticker' ? sticker(said.text) : paintStatus(el('div', { className: 'status small' }, said.text), said)), el('div', { className: 'row' }, r.blob && saveBtn(r), pals[r.from.id] && replyBtn(r), bin));
  }) : [el('p', {}, T('Nothing yet. Everything friends shake to you is kept here, on this phone.'))]));
}

// ---------- people ----------
const profile = () => send({ t: 'profile', name: me.name, addr: me.addr, pic: me.pic, hue: me.hue, status: me.status, font: me.font, color: me.color });
const named = (w, more) => el('span', { className: 'named' }, el('b', {}, w.name || '?'), el('small', {}, ADDRESSES[cleanAddr(w.addr)].at, ' ', tag(w), more && el('em', {}, more)));
function drawPeople() {
  const list = Object.entries(pals).sort(([, a], [, b]) => !!b.asks - !!a.asks || b.ts - a.ts); // someone waiting for an answer comes first
  $('people').replaceChildren(list.length ? el('div', { className: 'card pals' }, ...list.map(([id, p]) => el('div', { className: 'pal' },
    el('button', { className: 'palRow', onclick: () => palSheet(id, p) }, face(p), named(p, p.buddy === 'yes' ? T('No-shake buddy') : p.buddy && T('Waiting for a yes')), icon('more')),
    p.status && paintStatus(el('div', { className: 'status small' }, p.status), p),
    mesh && p.asks && el('div', { className: 'palAsk' }, T('{0} wants to send you stuff without shaking.', p.name), el('div', { className: 'row' }, el('button', { className: 'soft', onclick: () => buddySay(id, p, 'no') }, T('No')), el('button', { onclick: () => buddySay(id, p, 'yes') }, T('Allow'))))))) : el('p', {}, T('Nobody yet. Go shake someone’s phone!')));
}
// One form, used on the first screen and for changing it later.
function profileForm(form, nameId, d, done, button, steps) {
  const pic = el('button', { type: 'button', className: 'picBtn', ariaLabel: T('Choose a profile picture'), onclick: () => pickPic(p => { d.pic = p; draw(); }) });
  const name = el('input', { id: nameId, maxLength: 20, autocomplete: 'off', autocapitalize: 'none', spellcheck: false, required: true, value: d.name });
  const rule = el('small', { id: nameId + 'Rule' }, T('Letters, numbers, . and _ only')), list = el('div', { className: 'addrs' });
  name.oninput = () => { const c = cleanName(name.value); rule.classList.toggle('bad', c !== name.value); if (c !== name.value) name.value = c; d.name = c; draw(); };
  const draw = () => {
    pic.replaceChildren(face(d.name || d.pic ? d : { ...d, name: '+' }, 'xl'), el('span', {}, d.pic ? T('Change picture') : T('Add a picture')));
    list.replaceChildren(...Object.entries(ADDRESSES).filter(([k]) => !desk || k !== 'hotlive').map(([k, a]) => el('button', { type: 'button', id: `${nameId}-${k}`, ariaPressed: String(d.addr === k), onclick: () => { d.addr = k; draw(); } }, el('b', {}, (d.name || 'you') + a.at), T(a.label), el('br'), T(a.about))));
  };
  if (steps) {
    // First time: address, then username, then picture, one screen each.
    let n = 0; const go = to => { const back = to < n; n = to; show(back); };
    const parts = [[T('Choose your address'), [list]], [T('Choose your username'), [el('label', { htmlFor: nameId }, T('Username')), name, rule]], [T('Choose your picture'), [pic]]];
    const show = back => {
      draw(); const last = n === parts.length - 1;
      form.replaceChildren(el('div', { className: 'step' + (back ? ' back' : '') }, el('h2', {}, parts[n][0]), ...parts[n][1]),
        el('button', { className: 'big', id: 'next' }, last ? button : T('Next')), n > 0 && el('button', { type: 'button', className: 'plain', style: 'width:100%', onclick: () => go(n - 1) }, T('Back')) || '',
        el('div', { className: 'dots', ariaHidden: 'true' }, ...parts.map((_, i) => el('i', { className: i === n ? 'now' : '' }))));
      if (n === 1 && !back) name.focus();
    };
    form.onsubmit = e => { e.preventDefault(); if (n < parts.length - 1) { if (n === 1) { if (!d.name) return; name.blur(); } return go(n + 1); } done(d); };
    return show();
  }
  form.replaceChildren(pic, el('label', { htmlFor: nameId }, T('Username')), name, rule, el('span', { className: 'lab' }, T('Your address')), list, el('button', { className: 'big' }, button));
  form.onsubmit = e => { e.preventDefault(); if (!d.name) return; name.blur(); done(d); };
  draw();
}
// Profile pictures are always square: anything else is cropped to its middle.
function pickPic(done) {
  const f = $('file'); f.accept = 'image/*'; f.value = '';
  f.onchange = async () => {
    if (!f.files[0]) return;
    const img = new Image(), url = URL.createObjectURL(f.files[0]);
    try {
      img.src = url; await img.decode();
      const n = Math.min(img.naturalWidth, img.naturalHeight), c = el('canvas', { width: 160, height: 160 }), g = c.getContext('2d');
      g.fillStyle = '#fff'; g.fillRect(0, 0, 160, 160); g.drawImage(img, (img.naturalWidth - n) / 2, (img.naturalHeight - n) / 2, n, n, 0, 0, 160, 160);
      const p = [.75, .5, .3].map(q => c.toDataURL('image/jpeg', q)).find(cleanPic); if (!p) throw 0; done(p);
    } catch { toast(T('Couldn’t open that picture.')); } finally { URL.revokeObjectURL(url); }
  };
  f.click();
}
let sounds = read('sounds', true); soundOn(sounds); buzzOn(read('buzz', true));
soundEverywhere(); $('version').textContent = 'v' + VERSION; 
addEventListener('pointerdown', wakeSound, true); // phones pause sound after a call or a while in the background
const drawMe = () => $('meCard').replaceChildren(el('div', { className: 'card' }, face(me), named(me), el('button', { id: 'editMe', onclick: editMe }, T('Edit'))));
function editMe() {
  const form = el('form', { id: 'meForm' });
  profileForm(form, 'meName', { ...me }, d => { Object.assign(me, { name: d.name, addr: d.addr, pic: d.pic }); save('me', me); profile(); drawMe(); drawSlot(); closeSheet(); toast(T('Saved')); }, T('Save'));
  sheet(el('h2', {}, T('You')), form, el('button', { className: 'plain', id: 'meCancel', style: 'width:100%', onclick: closeSheet }, T('Cancel')));
}

// ---------- Duals ----------
let solo = null; // the referee of a game for one, while it's on
let dual = null; // { game, foe, phase, ... }
const D = $('dual');
function dualScreen(cls, ...mid) {
  D.className = `full g-${dual.game === 'solo' ? 'disco' : dual.game} ${cls}`; D.hidden = false;
  D.replaceChildren(
    el('div', { className: 'top' }, face(me), el('span', { className: 'score' }, solo ? '★ ' + read(BEST[dual.game], 0) : `${dual.score[0]} – ${dual.score[1]}`), solo ? el('i', { className: 'noFoe' }) : face(dual.foe)),
    el('div', { className: 'mid' }, ...mid),
    el('button', { className: 'plain', id: 'quit', onclick: () => { if (!solo) send({ t: 'leave' }); closeDual(); } }, T('Leave')));
  D.querySelectorAll('.huge').forEach(fit);
}
// Shrinks a big word until it fits: some are long in other languages.
function fit(e) {
  e.style.fontSize = ''; const box = getComputedStyle(e.parentElement), room = e.parentElement.clientWidth - parseFloat(box.paddingLeft) - parseFloat(box.paddingRight);
  e.style.width = 'min-content'; const k = room / e.offsetWidth; e.style.width = ''; if (k < 1) e.style.fontSize = Math.floor(parseFloat(getComputedStyle(e).fontSize) * k) + 'px';
}
const huge = s => el('div', { className: 'huge' }, s);
if (read('glass', !!native?.far)) glass(true);
let gameButtons = read('gameButtons', false); // Settings can turn these on, for anyone who can't shake
const tapJolt = s => gameButtons && el('button', { className: 'big', id: 'tapJolt', onclick: () => jolt() }, s);
const restDual = () => { clearInterval(dual?.tick); dual?.stop?.(); if (dual) dual.stop = dual.feet = dual.step = dual.jolt = null; };
function closeDual() { restDual(); solo?.end(); solo = null; dual = null; D.hidden = true; }
function dualMsg(m) {
  if (m.ev === 'left') { if (dual) toast(T('{0} left the Dual.', dual.foe.name)); return closeDual(); }
  if (m.ev === 'old') return toast(T('{0} needs the newest SHAKE!! to play this.', m.who.name));
  if (m.ev === 'count') {
    restDual(); closeDrop();
    dual = { game: m.game, foe: m.foe, score: m.score, phase: 'count' };
    let n = Math.ceil(m.ms / 1000); const [title, how] = GAMES[m.game].map(s => T(s));
    const show = () => { dualScreen('', el('h2', {}, title), huge(String(n)), el('p', {}, how)); play('count'); };
    show(); dual.tick = setInterval(() => { if (--n > 0) show(); else clearInterval(dual.tick); }, 1000); return;
  }
  if (!dual) return;
  const g = dual.game;
  if (m.ev === 'play') {
    clearInterval(dual.tick); dual.phase = 'play'; play('start'); buzz(80);
    if (g === 'tug') { dualScreen('', huge(T('PULL!')), el('div', { className: 'rope' }, el('i', { id: 'rope' })), el('p', {}, T('Shake shake shake!')), tapJolt(T('Or tap fast'))); }
    if (g === 'draw') { dual.go = 0; dual.done = false; dualScreen('', huge(T('Wait…')), el('p', {}, T('Hold still.')), tapJolt(T('Or tap here'))); }
    if (g === 'bomb') { bomb(m.mine); dual.tick = setInterval(() => play('fuse', dual.mine ? 1 : 0), 500); }
    if (g === 'rps') { dual.pick = null; hands(); }
    if (g === 'disco' || g === 'solo') disco(m);
    if (g === 'freeze') race();
    if (g === 'seven') seven();
    if (g === 'fizz') fizz(m.ms);
    if (g === 'colour' || g === 'says') alone(g);
  }
  if (m.ev === 'light') dual.light?.(m.red);
  if (m.ev === 'race') dual.race?.(m);
  if (m.ev === 'locked') { if (m.me) { dual.lock?.(); $('sevenSay').textContent = T('Locked in! Waiting for {0}…', dual.foe.name); } else play('note'), dual.done || ($('sevenSay').textContent = T('{0} is ready…', dual.foe.name)); }
  if (m.ev === 'fizz') dual.fizz?.(m);
  if (m.ev === 'points') dual.score2?.(...m.points);
  if (m.ev === 'pos') { play('pull', m.pos); $('rope').style.transform = `scaleX(${(1 + m.pos) / 2})`; }
  if (m.ev === 'go') { dualScreen('go', huge(T('SHAKE!')), tapJolt(T('Or tap here'))); dual.go = performance.now(); play('now'); buzz(150); }
  if (m.ev === 'pass') { bomb(m.mine); play(m.mine ? 'hot' : 'phew'); if (m.mine) buzz(100); }
  if (m.ev === 'thrown' && !m.me) play('note'), $('rpsSay').textContent = T('{0} is ready…', dual.foe.name);
  if (m.ev === 'again') play('note'), $('againSay').textContent = m.me ? T('Waiting for {0}…', dual.foe.name) : T('{0} wants another. Shake!', dual.foe.name);
  if (m.ev === 'over' && solo) {
    restDual(); dual.phase = 'over'; dual.overAt = performance.now();
    const n = m.points[0], best = read(BEST[g], 0), top = n > best; if (top) save(BEST[g], n);
    dualScreen(top ? 'win' : '', top && el('h2', {}, T('New best!')), huge(String(n)), !top && el('p', {}, T('Best: {0}', best)), el('p', { id: 'againSay' }, T('Shake to go again.')), tapJolt(T('Go again')));
    play(top ? 'win' : 'tie'); buzz(top ? [60, 40, 60, 40, 120] : 120); return;
  }
  if (m.ev === 'over') {
    restDual(); dual.phase = 'over'; dual.score = m.score; dual.overAt = performance.now();
    const f = dual.foe.name, t = x => x == null ? T('no shake') : (x / 1000).toFixed(2) + 's';
    const why = m.early === 'me' ? T('Too early!') : m.early === 'foe' ? T('{0} went too early.', f) : m.times ? T('You: {0}. {1}: {2}', t(m.times[0]), f, t(m.times[1])) : m.points ? T('You: {0}. {1}: {2}', ...[m.points[0], f, m.points[1]].map(x => x === -1 ? T('burst') : x)) : m.picks ? T('You: {0}. {1}: {2}', T(HAND[m.picks[0]] || 'nothing'), f, T(HAND[m.picks[1]] || 'nothing')) : g === 'bomb' ? (m.result === 'win' ? T('It blew up on {0}.', f) : T('It blew up on you.')) : '';
    dualScreen(m.result, huge({ win: T('You win!'), lose: T('You lose'), tie: T('Tie!') }[m.result]), why && el('p', {}, why), el('p', { id: 'againSay' }, T('Both shake to go again.')), tapJolt(T('Go again')));
    if (g === 'bomb') { play('boom'); setTimeout(() => dual?.phase === 'over' && play(m.result), 700); } else play(m.result); buzz(m.result === 'win' ? [60, 40, 60, 40, 120] : 400);
  }
}
const SWAY = { light: .32, normal: .42, hard: .6 }; // how fast the phone must go sideways for a step, in m/s
function disco(m) {
  const floor = danceFloor({ buttons: gameButtons, steps: m.steps, beat: m.beat, names: solo ? [me.name] : [me.name, dual.foe.name], sound: n => play('step', n), onStep: (step, pts) => solo ? solo.input({ step, pts }) : send({ t: 'jolt', step, pts }) });
  dualScreen('', ...floor.nodes); native?.dance?.(true); awake();
  const quiet = groove(m.beat, Math.abs(m.steps.at(-1)) / m.beat + 2); floor.start();
  dual.step = floor.move; dual.score2 = floor.score; dual.feet = new Stepper(floor.move, SWAY[read('force', 'normal')] ?? SWAY.normal);
  dual.stop = () => { floor.stop(); quiet(); native?.dance?.(false); };
}
function race() {
  const run = [me, dual.foe].map(p => el('div', { className: 'racer' }, el('i', {}, face(p)))), word = huge(T('RUN!')), say = el('p', {}, T('Shake to run!')); let red = false, since = 0, hold = 0;
  dualScreen('', word, el('div', { className: 'raceway' }, ...run), say, tapJolt(T('Or tap fast'))); awake();
  const show = () => { D.classList.toggle('red', red); word.textContent = red ? T('FREEZE!') : T('RUN!'); fit(word); say.textContent = red ? T('Don’t move!') : T('Shake to run!'); };
  dual.light = r => { red = r; since = performance.now(); show(); play(r ? 'hot' : 'now'); buzz(r ? [90, 50, 90] : 60); };
  dual.race = m => { run.forEach((e, i) => { e.style.setProperty('--at', Math.min(1, m.pos[i])); }); if (!m.caught) return; const e = run[m.caught === 'me' ? 0 : 1]; e.classList.remove('caught'); void e.offsetWidth; e.classList.add('caught'); if (m.caught === 'me') { say.textContent = T('Caught! You slide back.'); play('bonk'); buzz(250); } };
  dual.jolt = () => { const t = performance.now(); if (t < hold) return; if (!red) { send({ t: 'jolt' }); return play('pull', .2); } if (t - since > 650) { hold = t + 900; send({ t: 'jolt', red: true }); } }; // a moment to stop first
}
function seven() {
  const clock = huge('0.00'), say = el('p', { id: 'sevenSay' }, T('Shake at 7 seconds!')), t0 = performance.now(); let frame = 0; clock.classList.add('clock'); dual.done = false; awake();
  dualScreen('', clock, say, tapJolt(T('Or tap here')));
  const tick = () => { const t = performance.now() - t0; if (t < 2500) { clock.textContent = (t / 1000).toFixed(2); clock.style.opacity = Math.min(1, (2600 - t) / 900); frame = requestAnimationFrame(tick); } else { clock.textContent = '?'; clock.style.opacity = 1; if (!dual.done) say.textContent = T('Keep counting in your head…'); } }; tick();
  dual.stop = () => cancelAnimationFrame(frame); dual.lock = () => $('tapJolt')?.remove();
  dual.jolt = () => { const ms = performance.now() - t0; if (dual.done || ms < 3000) return; dual.done = true; clock.textContent = '✓'; play('swing'); buzz(60); send({ t: 'jolt', ms }); };
}
function fizz(ms) {
  const c = can(), n = huge('0'), say = el('p', {}, T('Fill it up!')), bar = el('i'); let hiss = false; dualScreen('', c.node, n, say, el('div', { className: 'timeLeft' }, bar), tapJolt(T('Or tap fast'))); awake();
  bar.animate?.([{ transform: 'none' }, { transform: 'scaleX(0)' }], { duration: ms, fill: 'forwards' });
  dual.fizz = m => {
    if (m.burst) { dual.jolt = () => {}; c.burst(); n.textContent = T('POP!'); fit(n); say.textContent = T('It burst!'); D.classList.remove('hissing'); $('tapJolt')?.remove(); play('burst'); return buzz(400); }
    n.textContent = m.n; c.fill(m.n, m.hiss); play('fizz', Math.min(1, m.n / 60)); if (m.hiss && !hiss) { hiss = true; D.classList.add('hissing'); say.textContent = T('It’s hissing! Stop in time!'); buzz([60, 40, 60]); }
  };
  dual.jolt = () => send({ t: 'jolt' });
}
function alone(g) {
  const done = n => solo?.input({ end: n }), it = g === 'colour' ? machineGame({ sticker: stickerUrl, button: tapJolt(T('Or tap here')), sound: play, done }) : saysGame({ buttons: gameButtons, fit, sound: play, done });
  dualScreen('', ...it.nodes); native?.dance?.(true); awake(); it.start();
  dual.step = it.move; if (it.move) dual.feet = new Stepper(it.move, SWAY[read('force', 'normal')] ?? SWAY.normal);
  dual.jolt = it.jolt; dual.stop = () => { it.stop(); native?.dance?.(false); };
}
function bomb(mine) { dual.mine = mine; dualScreen(mine ? 'go mine' : '', icon('bomb', 'bomb'), huge(mine ? T('BOMB!') : T('Phew')), el('p', {}, mine ? T('Shake it away!') : T('{0} has it. Get ready…', dual.foe.name)), mine && tapJolt(T('Or tap 3 times'))); }
const HAND = { rock: 'Rock', paper: 'Paper', scissors: 'Scissors' };
function hands() {
  dualScreen('', el('h2', {}, T('Pick your hand')), el('div', { className: 'hands' }, ...['rock', 'paper', 'scissors'].map(p => el('button', { id: 'h-' + p, ariaPressed: String(dual.pick === p), onclick: () => { if (dual.done) return; dual.pick = p; play('pick', ['rock', 'paper', 'scissors'].indexOf(p)); hands(); } }, icon(p), T(HAND[p])))),
    el('p', { id: 'rpsSay' }, dual.pick ? T('Now shake to throw!') : T('They can’t see it yet.')), dual.pick && tapJolt(T('Or tap to throw')));
}
function jolt() {
  if (!dual) return;
  if (dual.phase === 'over') { if (performance.now() - dual.overAt > 1200) solo ? solo.input({}) : send({ t: 'jolt' }); return; }
  if (dual.phase !== 'play') return;
  if (dual.jolt) return dual.jolt();
  if (dual.game === 'disco' || solo) return;
  if (dual.game === 'draw') { if (dual.done) return; dual.done = true; send(dual.go ? { t: 'jolt', ms: performance.now() - dual.go } : { t: 'jolt', early: true }); }
  else if (dual.game === 'rps') { if (!dual.pick || dual.done) return; dual.done = true; send({ t: 'jolt', pick: dual.pick }); $('rpsSay').textContent = T('Thrown! Waiting for {0}…', dual.foe.name); $('tapJolt')?.remove(); }
  else send({ t: 'jolt' });
  if (dual.game !== 'tug') play('swing');
}

// ---------- the shake ----------
const calmStage = () => $('stage').classList.remove('on');
function shake() {
  if (shown && !dual && !cameraBusy() && tl?.onShake()) return;
  if (dual || $('sheet').open || $('app').hidden || !shown || cameraBusy() || introOn()) return;
  if (BEST[dualPick]) { const game = dualPick; closeDrop(); home(); buzz(50); play('shake'); empty(); solo = new Solo(dualMsg, { game }); solo.round(); return; }
  if (readying()) return say(T('Nearly ready… {0}%', Math.round(readying().up * 100)));
  if (cantLook && !mesh.links.size) return native.allow();
  closeDrop(); home();
  if (!send({ t: 'shake' })) return toast(T('No connection yet.'));
  $('stage').classList.add('on'); buzz(50); play('shake'); say(T('Shaking…'), mesh?.window > 2500 ? mesh.window : 2500);
  setTimeout(calmStage, mesh?.window > 2500 ? mesh.window : 2500);
}
// In a Dual every jolt counts; a rematch takes a proper shake, so putting the phone down won't start one.
const FORCE = { light: 8, normal: 12, hard: 18 }; // how hard a jolt must be, in m/s²
const shaker = new Shaker({ jolt: () => { if (dual && dual.phase !== 'over') jolt(); }, shake: () => dual?.phase === 'over' ? jolt() : shake() });
shaker.force = FORCE[read('force', 'normal')] ?? FORCE.normal;
$('tapShake').onclick = shake;

async function start(quiet = false) {
  const t0 = performance.now(); wakeSound().then(() => { if (!quiet && performance.now() - t0 < 1500) play('hello'); });
  if (!phone && typeof DeviceMotionEvent !== 'undefined' && DeviceMotionEvent.requestPermission) {
    const ok = await DeviceMotionEvent.requestPermission().catch(() => 'denied');
    if (ok !== 'granted') toast(T('Without motion, use the “Press here” button.'));
  }
  if (!phone) addEventListener('devicemotion', e => {
    const t = performance.now(), a = e.acceleration, g = e.accelerationIncludingGravity; shaker.reading(a, g, t);
    // iPhones count every direction the other way round. Gravity shows which kind this is, as the screen faces up or towards you.
    if (dual?.feet && a?.x != null) dual.feet.reading(sideways(a.x, a.y) * (g?.y != null && g.y - a.y + g.z - a.z < 0 ? -1 : 1), t);
  });
  if (!native) navigator.geolocation?.watchPosition(p => { geo = { lat: p.coords.latitude, lon: p.coords.longitude, acc: p.coords.accuracy }; send({ t: 'geo', geo }); }, () => {}, { enableHighAccuracy: true, maximumAge: 30000 });
  awake();
  $('hi').hidden = $('wake').hidden = true; $('app').hidden = false;
  drawMe(); drawPeople(); drawSlot(); tab('shake'); say(); connect();
}

// The first time after a big update, the intro comes first. Someone brand new has nothing to be welcomed back to, so they don't get it.
async function begin() {
  if (needsNumber()) return numberStep(begin);
  if (read('intro', '') === INTRO) return start();
  save('intro', INTRO); let going = false; const go = () => { if (!going) { going = true; start(true); } };
  if (!phone) go(); // browsers only allow motion right after a tap
  await playIntro({ loud: sounds, under: go }).catch(() => {}); go();
}
const replay = () => { closeSheet(); if (!dual) playIntro({ loud: sounds }).catch(() => {}); };
$('version').onclick = replay;

// ---------- settings ----------
let redrawBell = () => {}; // they may have been switched in the phone's own settings meanwhile
function settings() {
  const row = (id, name, note, key, now, set) => { // a switch
    const b = el('button', { id, className: 'switch', type: 'button', role: 'switch', onclick: () => { now = !now; save(key, now); set(now); draw(); play('ready'); } }, el('span', {}, el('b', {}, ...[name].flat()), note), el('i')), draw = () => b.setAttribute('aria-checked', now);
    draw(); return b;
  };
  const how = el('div', { className: 'pick3', role: 'group', ariaLabel: T('How hard to shake') }), drawHow = () => how.replaceChildren(...[['light', desk ? '3' : T('Light')], ['normal', desk ? '5' : T('Normal')], ['hard', desk ? '8' : T('Hard')]].map(([k, n]) =>
    el('button', { id: 'force-' + k, type: 'button', ariaPressed: String(read('force', 'normal') === k), onclick: () => { save('force', k); shaker.force = FORCE[k]; drawHow(); $('force-' + k).focus(); } }, n)));
  drawHow();
  const bell = native?.alerts && el('button', { id: 'alerts', className: 'switch', type: 'button', onclick: () => native.alerts() }), drawBell = () => { const on = native.alertsOn?.() ?? true; bell.replaceChildren(el('span', {}, el('b', {}, T('Notifications')), on ? T('Choose how they look and sound') : T('Off. Turn them on here')), icon('next')); };
  if (bell) { drawBell(); redrawBell = drawBell; }
  sheet(el('h2', {}, T('Settings')),
    row('sounds', T('Sound effects'), T('Taps, whooshes and jingles'), 'sounds', sounds, v => { sounds = v; soundOn(v); }),
    bell, bell && !desk && row('listen', T('Keep listening when closed'), T('So you hear about posts and likes from friends nearby too. Uses a bit more battery.'), 'listen', read('listen', false), () => keep()),
    !desk && row('buzz', T('Vibration'), T('Buzz when things happen'), 'buzz', read('buzz', true), v => { buzzOn(v); buzz(60); }),
    row('gameButtons', T('Buttons in games'), T('Tap instead of shaking in Duals'), 'gameButtons', gameButtons, v => { gameButtons = v; }),
    native && !native.far && row('internet', [T('Internet'), ' ', el('em', { className: 'testing' }, 'TESTING')], T('Connect with friends far away. You both need this on.'), 'internet', read('internet', false), () => internet()), native && netBox(),
    !desk?.old && row('glass', T('Liquid glass'), T('See-through, shiny buttons and bars'), 'glass', read('glass', !!native?.far), glass),
    el('div', { className: 'setBox' }, el('b', {}, T('How hard to shake')), T('Light if it misses your shakes, Hard if it goes off by itself.'), how), ...desk?.keys() ?? [],
    el('button', { id: 'pickLang', className: 'setBtn', onclick: () => languages(settings) }, '🌐 ', T('Language'), ': ', LANGS[lang()]),
    el('button', { id: 'watchIntro', className: 'setBtn', onclick: replay }, T('Watch the update video again')),
    el('button', { id: 'readTerms', className: 'setBtn', onclick: () => sheet(el('h2', {}, T('Terms and conditions')), termsText(), el('button', { className: 'big', onclick: settings }, T('Back'))) }, T('Terms and conditions')),
    el('button', { className: 'big', id: 'setDone', onclick: closeSheet }, T('Done')), el('small', { className: 'setVer' }, `SHAKE!! ${VERSION}`));
}
// Each language is listed in its own words, so anyone can find theirs.
function languages(then) {
  sheet(el('h2', {}, T('Language')), el('div', { className: 'langs' }, ...Object.entries(LANGS).map(([k, n]) => el('button', { id: 'lang-' + k, lang: k, ariaPressed: String(k === lang()), onclick: async () => {
    try { await useLang(k); } catch { return toast(T('That didn’t load.')); } save('lang', k); relabel(); play('ready'); then(); } }, n))),
    el('button', { className: 'plain', style: 'width:100%', onclick: then }, T('Back')));
}
// Says everything again in the language that was just picked.
function relabel() {
  $('version').ariaLabel = T('Version {0}. Play the intro again', VERSION); $('drop').ariaLabel = T('Something landed'); drawNote(); drawTabs(); drawKinds(); drawGames(); nativeWords(); desk?.relabel();
  if (!$('terms').hidden) { $('termsText').replaceChildren(termsText()); $('langBtn').textContent = '🌐 ' + LANGS[lang()]; }
  if (!me) return drawHi(); if ($('app').hidden) return;
  drawMe(); drawPeople(); drawMates(); drawSlot(); drawStuff(); tl?.draw(); say(); if (native && !$('net').hidden) { if (radioOff) on.radio(lastRadio); else on.near({ n: 0 }); }
}
// Android's own pop-ups and notifications are written by the app around this page, so it gets their words too.
const ANDROID = ['Stuff from buddies', 'Timeline', 'People', 'Ready for buddies', 'Ready for no-shake buddies', 'Friends close by can send you stuff', 'Turn on Location', 'SHAKE!! needs Location on to find phones near you.', 'Turn on', 'Not now', 'SHAKE!! can’t look for phones', 'Android won’t ask again, so turn it on yourself: tap Open, then Permissions, and allow everything there.', 'Open'];
const nativeWords = () => native?.words?.(JSON.stringify(Object.fromEntries(ANDROID.map(s => [s, T(s)]))));
for (const id of ['openSet', 'openSet2']) { $(id).prepend(icon('gear')); $(id).onclick = settings; }

// ---------- screens ----------
let at = 'shake';
const TABS = { shake: 'Shake', stuff: 'Stuff', duals: 'Duals', people: 'People', ...(native && { timeline: 'Timeline' }) };
document.documentElement.style.setProperty('--tabs', Object.keys(TABS).length);
const order = Object.keys(TABS);
// Built once and then only updated, so the highlight can glide from one tab to the next.
const pill = el('i', { className: 'pill' }), tabBtns = Object.entries(TABS).map(([k, n]) => el('button', { onclick: () => { if (k !== at) play('tab', order.indexOf(k)); tab(k); }, id: 'tab-' + k }, icon(k), el('b', { hidden: true })));
$('tabs').append(pill, ...tabBtns);
function drawTabs() {
  native?.badge?.(unseen + newPosts);
  Object.entries(TABS).forEach(([k, n], i) => {
    const b = tabBtns[i], note = k === 'stuff' && unseen > 0 ? String(unseen) : k === 'timeline' && newPosts > 0 ? String(newPosts) : k === 'people' && Object.values(pals).some(p => p.asks) ? '!' : '';
    b.dataset.name = T(n); b.lastChild.textContent = note; b.lastChild.hidden = !note; b.ariaLabel = b.title = T(n) + (note ? note === '!' ? ', ' + T('someone is asking') : `, ${T('{0} new', note)}` : '');
    if (k === at) { b.setAttribute('aria-current', 'page'); pill.style.transform = `translateX(${i * 100}%)`; } else b.removeAttribute('aria-current');
  });
}
// The phone's own bar at the bottom: ours reaches down behind it.
const low = n => document.documentElement.style.setProperty('--low', n + 'px');
if (native?.inset) low(native.inset());
// The phone's back button closes whatever is on top first.
function back() {
  if (introOn()) return; // it can't be skipped
  if (cameraBusy()) closeCamera(); else if ($('sheet').open) { if (!$('sheet').dataset.meet && !$('sheet').querySelector('.chainLow')?.shut()) closeSheet(); }
  else if (tl?.watching()) tl.closeReel(); else if (!$('drop').hidden) closeDrop(); else if (dual || at === 'shake' || $('app').hidden) native.leave(); else { play('tab'); tab('shake'); }
}
function tab(k) {
  const way = order.indexOf(k) - order.indexOf(at);
  at = k; for (const t in TABS) { const v = $('v-' + t); v.hidden = t !== k; v.classList.remove('from-left', 'from-right'); }
  if (way) $('v-' + k).classList.add(way > 0 ? 'from-right' : 'from-left');
  if (k === 'stuff') { unseen = 0; save('unseen', 0); drawStuff(); }
  if (k === 'timeline') { newPosts = 0; save('newPosts', 0); tl.draw(); }
  drawTabs();
}
const drawKinds = () => $('kinds').replaceChildren(...Object.entries(KINDS).map(([k, n]) => { const b = el('button', { onclick: () => k === 'audio' ? recordAudio() : k === 'media' ? room() && chooseMedia() : k === 'sticker' ? pickSticker() : compose(k) }, icon(k), T(n)); b.dataset.k = k; return b; }));
const drawGames = () => $('games').replaceChildren(...Object.entries(GAMES).map(([k, [n, how]]) => el('button', { className: `game g-${k}`, id: 'g-' + k, onclick: () => { empty(); dualPick = k; load(); home(); drawSlot(); say(); } }, BEST[k] && el('i', { className: 'behind', ariaHidden: 'true' }, 'SINGLEPLAYER'), icon(k), el('span', {}, el('b', {}, T(n)), T(how)))));
drawKinds(); drawGames();

const hello = { name: '', addr: 'shake', pic: '', hue: Math.floor(Math.random() * 5) };
const drawHi = () => profileForm($('hiForm'), 'name', hello, d => {  const key = [...crypto.getRandomValues(new Uint8Array(24))].map(b => b.toString(16).padStart(2, '0')).join('');
  me = { ...d, key, status: '' }; save('me', me); save('intro', INTRO); if (needsNumber()) numberStep(start); else start();
}, T('Start shaking'), true);
$('wakeBtn').onclick = begin;
const drawNote = () => { if (native) $('hiNote').textContent = T('Your phone will ask to find nearby devices. SHAKE!! needs no internet: your stuff goes straight to your friend’s phone.'); }; drawNote();
// Nothing starts, not even looking for phones, until the terms are agreed to.
if (read('terms', 0) < TERMS) {
  $('terms').hidden = false; $('langBtn').onclick = () => languages(closeSheet);
  $('agree').onclick = () => { save('terms', TERMS); $('terms').hidden = true; $('termsText').replaceChildren(); if (me) begin(); else $('hi').hidden = false; };
} else if (phone && me) begin(); else $(me ? 'wake' : 'hi').hidden = false; // a tap is needed each time: phones only allow motion and sound after one
relabel();
if (!native) navigator.serviceWorker?.register('/sw.js').catch(() => {});
// What the Mac's menus, keys and dropped files may use.
desk?.ready({ tab, settings, compose, recordAudio, pickSticker, chooseMedia, empty, edit, setFile, shake, jolt, back, toast, say, relabel, sounds: play, can: () => !$('app').hidden && !introOn(), playing: () => dual && dual.phase !== 'over' && dual, over: () => dual?.phase === 'over', busy: () => cameraBusy() || $('sheet').open,
  files() { if (room()) pickFile('image/*,video/*,audio/*', f => desk.put([f])); }, camera: async () => { if (!room() || cameraBusy()) return; closeSheet(); play('camera'); const s = await takeShot(toast); if (s) edit(s); } });
