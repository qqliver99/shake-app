// shake.html: SHAKE!! as one file, for two people who are far apart.
import { Far } from './far.js';
import { setOther } from '../public/lang.js';
import { SWAP } from './words.js';
const keep = (k, v) => { try { if (v) localStorage.setItem(k, v); return localStorage.getItem(k); } catch { return v; } }, rnd = () => [...crypto.getRandomValues(new Uint8Array(16))].map(b => b.toString(16).padStart(2, '0')).join('');
// Everyone with the same code is in the same room. It comes after the # in a link, or sits in the file itself.
const good = s => /^[0-9a-f]{32}$/.test(s) && s, room = good(location.hash.slice(1)) || good(window.ROOM) || good(keep('room')) || rnd();
if (!window.ROOM) { keep('room', room); try { history.replaceState(null, '', '#' + room); } catch {} }
const far = window.Native = new Far({ room, emit: (...a) => window.fromNative?.(...a), dev: keep('dev') || keep('dev', rnd().slice(16)), ...(window.RELAYS && { relays: window.RELAYS }), ...(window.NO_DIRECT && { rtc: null }) });
far.badge = n => { document.title = (n ? `(${n}) ` : '') + 'SHAKE!!'; };
document.addEventListener('visibilitychange', () => { window.fromNative?.('shown', !document.hidden); if (!document.hidden && far.key) far.beacon(); });
addEventListener('pagehide', () => { if (far.key) far.bye(); }); addEventListener('pageshow', e => { if (e.persisted) location.reload(); });
const LANGS = ['es', 'fr', 'de', 'it', 'pt', 'hi', 'ja', 'ko', 'zh'];
setOther((s, code) => Object.hasOwn(SWAP, s) ? SWAP[s][LANGS.indexOf(code) + 1] : undefined);
import('../public/app.js');
