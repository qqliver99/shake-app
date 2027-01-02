export const VERSION = '7.5.2.2'; // keep the same as versionName in android/app/build.gradle
// Usernames, addresses and profile pictures. Shared by the app, the phone-to-phone code and the server.
export const ADDRESSES = {
  shake: { at: '@shake!!.apk', label: 'Normal distance', about: 'Same room', signal: -82 },
  hotlive: { at: '@hotlive.apk', label: 'Short distance', about: 'Right next to each other', signal: -60 },
  experience: { at: '@experience.apk', label: 'Long distance', about: 'As far as the phones can reach', signal: null },
}; // signal: weakest Bluetooth strength (dBm) that still counts; null = anything
export const cleanName = s => String(s ?? '').replace(/[^A-Za-z0-9._]/g, '').slice(0, 20);
export const cleanAddr = a => Object.hasOwn(ADDRESSES, a) ? a : 'shake';
export const cleanPic = p => typeof p === 'string' && p.length < 16000 && /^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(p) ? p : '';

// Styles for statuses and for text on photos.
export const FONTS = {
  classic: { label: 'Classic', css: '"Arial Narrow Bold", "Shake Classic", sans-serif' },
  wide: { label: 'Wide', css: '"Shake Wide", "Courier New", monospace' },
  system: { label: 'System', css: 'system-ui, Roboto, sans-serif' },
};
export const COLORS = ['#ffffff', '#1a1208', '#e5133f', '#ff7a00', '#ffd400', '#19b35a', '#19c5d1', '#0a5bd6', '#8a3ffc', '#ff5fa8'];
export const SIZES = { s: .8, m: 1, l: 1.5 }; // how big a reply is written; m isn't sent along
export const MAX_THINGS = 3, MAX_BUDDIES = 3, TEXT_MAX = 600, STATUS_MAX = 30, MAX_POSTS = 20, COMMENT_MAX = 150, CAPTION_MAX = 150;
export const STICKER_IDS = ['hi', 'haha', 'love', 'sad', 'angry', 'cool', 'sleepy', 'wow', 'party', 'nice', 'nope', 'brb', 'silly', 'sick', 'woohoo', 'freezing', 'sob', 'smirk'];
export const cleanFont = f => Object.hasOwn(FONTS, f) ? f : 'system';
export const cleanSize = s => s === 's' || s === 'l' ? s : undefined;
export const cleanColor = (c, or = '#1a1208') => /^#[0-9a-f]{6}$/i.test(c) ? c : or;
const cut = (s, n) => [...String(s ?? '').trim()].slice(0, n).join('');
export const cleanStatus = s => cut(s, STATUS_MAX);
export const cleanCaption = s => cut(s, CAPTION_MAX) || undefined;
export const cleanComment = s => cut(s, COMMENT_MAX);
const THUMB = /^data:image\/jpeg;base64,[\w+/=]+$/;
export const cleanThumb = (t, max = 24000) => typeof t === 'string' && t.length <= max && THUMB.test(t) ? t : undefined;
// Checks the kinds without a file. A status or a sticker can carry the message it replies to; a sticker's text is its id.
export function cleanWords(i) {
  if (i?.kind === 'text') { const text = cut(i.text, TEXT_MAX); return text ? { kind: 'text', text } : null; }
  const sticker = i?.kind === 'sticker'; if (!sticker && i?.kind !== 'status') return null;
  const text = sticker ? STICKER_IDS.find(s => s === i.text) : cleanStatus(i.text); if (!text) return null;
  const o = sticker ? { kind: 'sticker', text } : { kind: 'status', text, font: cleanFont(i.font), color: cleanColor(i.color) }, r = i.re;
  if (!sticker && cleanSize(i.size)) o.size = i.size;
  if (r && ['text', 'status', 'photo', 'video', 'audio'].includes(r.kind)) o.re = { kind: r.kind, text: cut(r.text, 80), thumb: cleanThumb(r.thumb, 9000) };
  if (r?.kind === 'sticker' && STICKER_IDS.includes(r.text)) o.re = { kind: 'sticker', text: r.text };
  return o;
}
