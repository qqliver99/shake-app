// The Liquid glass look: off unless it's switched on in Settings. The look itself is glass.css, which isn't used at all while it's off.
const $ = id => document.getElementById(id);
const NS = 'http://www.w3.org/2000/svg', svg = (tag, set, ...kids) => { const e = document.createElementNS(NS, tag); for (const k in set) e.setAttribute(k, set[k]); e.append(...kids); return e; };
// Only Chromium (Android's web view is one) can bend what's behind an element. Everywhere else it's just frosted.
const bends = /Chrome\//.test(navigator.userAgent);
const EDGE = 22, PULL = 46; // how wide the curved edge of the glass is, and how far it bends things, in px
let filter = null, size = '', watch = null;

// A picture that says, for every spot on the glass, which way the light bends there: red is sideways, green is up and down.
function lens(w, h, r) {
  const c = document.createElement('canvas'); c.width = w; c.height = h; const g = c.getContext('2d'), d = g.createImageData(w, h);
  for (let y = 0, i = 0; y < h; y++) for (let x = 0; x < w; x++, i += 4) {
    const px = x + .5 - w / 2, py = y + .5 - h / 2, qx = Math.abs(px) - w / 2 + r, qy = Math.abs(py) - h / 2 + r, ox = Math.max(qx, 0), oy = Math.max(qy, 0), far = Math.hypot(ox, oy);
    const inside = r - far - Math.min(Math.max(qx, qy), 0), k = Math.max(0, 1 - inside / EDGE) ** 2; // 1 at the rim, 0 on the flat part
    const nx = far ? ox / far : qx > qy ? 1 : 0, ny = far ? oy / far : qx > qy ? 0 : 1;
    d.data[i] = 128 - Math.sign(px) * nx * k * 127; d.data[i + 1] = 128 - Math.sign(py) * ny * k * 127; d.data[i + 2] = 128; d.data[i + 3] = 255;
  }
  g.putImageData(d, 0, 0); return c.toDataURL();
}
function fit() {
  const bar = $('tabs'), w = Math.round(bar.offsetWidth), h = Math.round(bar.offsetHeight); if (!w || !h || size === `${w} ${h}`) return; size = `${w} ${h}`;
  const box = { x: 0, y: 0, width: w, height: h };
  const next = svg('svg', { width: 0, height: 0, 'aria-hidden': true, style: 'position:absolute' }, svg('filter', { id: 'lens', filterUnits: 'userSpaceOnUse', primitiveUnits: 'userSpaceOnUse', 'color-interpolation-filters': 'sRGB', ...box },
    svg('feImage', { href: lens(w, h, Math.min(h / 2, 34)), result: 'map', preserveAspectRatio: 'none', ...box }),
    svg('feGaussianBlur', { in: 'SourceGraphic', stdDeviation: 5, result: 'soft' }),
    svg('feDisplacementMap', { in: 'soft', in2: 'map', scale: PULL, xChannelSelector: 'R', yChannelSelector: 'G' })));
  filter?.remove(); filter = next; document.body.append(filter);
}
export function glass(yes) {
  $('glassCss').media = yes ? 'all' : 'not all'; document.documentElement.classList.toggle('glass', yes); document.documentElement.classList.toggle('bends', yes && bends);
  watch?.disconnect(); watch = null;
  if (yes && bends) { watch = new ResizeObserver(fit); watch.observe($('tabs')); fit(); } else { filter?.remove(); filter = null; size = ''; }
}
