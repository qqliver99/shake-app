// shake.html: SHAKE!! as one file, for friends who are far apart.
import { Line, cleanNumber } from '../public/line.js';
import { setOther } from '../public/lang.js';
import { SWAP } from './words.js';
const keep = (k, v) => { try { if (v) localStorage.setItem(k, v); return localStorage.getItem(k); } catch { return v; } }, rnd = () => [...crypto.getRandomValues(new Uint8Array(16))].map(b => b.toString(16).padStart(2, '0')).join('');
const far = window.Native = new Line({ emit: (...a) => window.fromNative?.(...a), dev: keep('dev') || keep('dev', rnd().slice(16)), ...(window.RELAYS && { relays: window.RELAYS }), ...(window.NO_DIRECT && { rtc: null }) });
far.invited = cleanNumber(location.hash.slice(1)); if (location.hash) try { history.replaceState(null, '', location.pathname); } catch {} // a friend's number, from the link they sent
far.badge = n => { document.title = (n ? `(${n}) ` : '') + 'SHAKE!!'; };
document.addEventListener('visibilitychange', () => { window.fromNative?.('shown', !document.hidden); if (!document.hidden) far.beacon(); });
addEventListener('pagehide', () => { far.bye(); }); addEventListener('pageshow', e => { if (e.persisted) location.reload(); });
const LANGS = ['es', 'fr', 'de', 'it', 'pt', 'hi', 'ja', 'ko', 'zh'];
setOther((s, code) => Object.hasOwn(SWAP, s) ? SWAP[s][LANGS.indexOf(code) + 1] : undefined);
import('../public/app.js');
