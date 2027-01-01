// Builds elements; strings always become text, so nothing a friend sends can run as code.
export function el(tag, props = {}, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
    else if (k in e && k !== 'list') e[k] = v; else e.setAttribute(k, v);
  }
  e.append(...kids.filter(k => k != null && k !== false)); return e;
}
import { T } from './lang.js';
import { FONTS, COLORS } from './names.js';
import { STICKERS, stickerUrl } from './stickers.js';
export const sticker = id => el('img', { className: 'sticker', src: stickerUrl(id), alt: `${STICKERS[id].name} sticker` });
// Every sticker as a button.
export const stickerBtns = pick => Object.keys(STICKERS).map(id => el('button', { type: 'button', id: 'sticker-' + id, className: 'pickSticker', onclick: () => pick(id) }, sticker(id)));
// A row of fonts and a row of colours, used for statuses and for text on photos.
export function fontRow(now, pick) {
  const row = el('div', { className: 'fonts' }), draw = on => row.replaceChildren(...Object.entries(FONTS).map(([k, f]) => { const b = el('button', { type: 'button', id: 'font-' + k, ariaPressed: String(k === on), onclick: () => { draw(k); pick(k); } }, T(f.label)); b.style.fontFamily = f.css; return b; }));
  draw(now); return row;
}
export function colorRow(now, pick) {
  const row = el('div', { className: 'colors' }), draw = on => row.replaceChildren(...COLORS.map((c, i) => { const b = el('button', { type: 'button', id: 'color-' + i, ariaLabel: `${T('Colour')} ${i + 1}`, ariaPressed: String(c === on), onclick: () => { draw(c); pick(c); } }); b.style.background = c; return b; }));
  draw(now); return row;
}
