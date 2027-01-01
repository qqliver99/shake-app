// Languages. Every sentence in the code is written in English inside T('…'), and lang/xx.js holds what it is in another language.
// {0}, {1}… are filled in with names and numbers. Anything missing stays English.
export const LANGS = { en: 'English', es: 'Español', fr: 'Français', de: 'Deutsch', it: 'Italiano', pt: 'Português', hi: 'हिन्दी', ja: '日本語', ko: '한국어', zh: '简体中文' };
let words = {}, now = 'en';
export const lang = () => now;
let other = null; export const setOther = f => { other = f; }; // the Mac says some things differently
export const T = (s, ...v) => String(other?.(s, now) ?? words[s] ?? s).replace(/\{(\d)\}/g, (_, i) => v[i] ?? '');
export const termsIn = () => words.TERMS; // undefined in English
export const phoneLang = () => (navigator.languages || [navigator.language]).map(l => String(l).slice(0, 2)).find(l => LANGS[l]) || 'en';
export async function useLang(code) {
  if (!Object.hasOwn(LANGS, code)) code = 'en';
  words = code === 'en' ? {} : (await import(`/lang/${code}.js`)).default; now = code;
  document.documentElement.lang = code === 'zh' ? 'zh-Hans' : code; labels();
}
// The words that are already in index.html.
export function labels(root = document) { for (const e of root.querySelectorAll('[data-t]')) { e.dataset.t ||= e.textContent; e.textContent = T(e.dataset.t); } }
