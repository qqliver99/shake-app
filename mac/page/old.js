// What the engine for macOS 10.9 to 10.15 (Chrome 66, from 2018) is missing. Newer ones skip all of it.
const E = Element.prototype, add = (o, k, f) => { if (!o[k]) Object.defineProperty(o, k, { value: f, writable: true, configurable: true }); };
for (const P of [Element.prototype, Document.prototype, DocumentFragment.prototype]) add(P, 'replaceChildren', function (...k) { while (this.lastChild) this.removeChild(this.lastChild); this.append(...k); });
for (const P of [Array.prototype, String.prototype]) add(P, 'at', function (i) { return this[i < 0 ? this.length + i : i]; });
add(Object, 'hasOwn', (o, k) => Object.prototype.hasOwnProperty.call(o, k)); add(Object, 'fromEntries', all => { const o = {}; for (const [k, v] of all) o[k] = v; return o; });
add(Array.prototype, 'flat', function (n = 1) { return n < 1 ? this.slice() : this.reduce((a, x) => a.concat(Array.isArray(x) ? x.flat(n - 1) : [x]), []); }); add(Array.prototype, 'flatMap', function (f, t) { return this.map(f, t).flat(); });
add(Array.prototype, 'findLast', function (f) { for (let i = this.length; i--;) if (f(this[i], i, this)) return this[i]; });
add(String.prototype, 'replaceAll', function (a, b) { return a instanceof RegExp ? this.replace(a, b) : this.split(a).join(b); });
add(Promise, 'allSettled', all => Promise.all([...all].map(p => Promise.resolve(p).then(value => ({ status: 'fulfilled', value }), reason => ({ status: 'rejected', reason })))));
add(Blob.prototype, 'arrayBuffer', function () { return new Response(this).arrayBuffer(); }); add(Blob.prototype, 'text', function () { return new Response(this).text(); });
if (!('ariaLabel' in E)) for (const k of ['Label', 'Pressed', 'Hidden', 'Live', 'Checked', 'Current', 'Expanded']) Object.defineProperty(E, 'aria' + k, { get() { return this.getAttribute('aria-' + k.toLowerCase()); }, set(v) { this.setAttribute('aria-' + k.toLowerCase(), v); }, configurable: true });
if (!('inert' in E)) Object.defineProperty(HTMLElement.prototype, 'inert', { set(v) { this.style.pointerEvents = v ? 'none' : ''; }, get() { return this.style.pointerEvents === 'none'; }, configurable: true });
if (typeof ResizeObserver === 'undefined') window.ResizeObserver = class { observe() {} disconnect() {} };
// Styles that depend on what's inside: the converter turned each :has() into a class, and this keeps the classes right.
const HAS = window.OLD_HAS; if (HAS) {
  const look = () => { for (const [who, what, cls] of HAS) for (const e of document.querySelectorAll(who)) { const yes = !!e.querySelector(what); if (e.classList.contains(cls) !== yes) e.classList.toggle(cls, yes); } };
  new MutationObserver(look).observe(document.documentElement, { childList: true, subtree: true });
}
