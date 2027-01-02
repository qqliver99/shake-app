// Puts the Mac's page together from public/ and mac/page/, once as it is and once for the engine from 2018.
// node mac/build.mjs <folder with node_modules for esbuild and postcss> <out>
import { createRequire } from 'node:module'; import { readFileSync, writeFileSync, mkdirSync, copyFileSync, readdirSync, existsSync } from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const [, , MODULES, OUT] = process.argv, here = path.dirname(fileURLToPath(import.meta.url)), pub = path.join(here, '../public'), page = path.join(here, 'page'), need = createRequire(path.join(path.resolve(MODULES), 'x.js'));
const esbuild = need('esbuild'), postcss = need('postcss');
const split = (s, c = ',') => { const out = []; let d = 0, at = ''; for (const ch of s) { if (ch === '(') d++; if (ch === ')') d--; if (ch === c && !d) { out.push(at.trim()); at = ''; } else at += ch; } return [...out, at.trim()].filter(Boolean); };

// ---------- the page for Chrome 66 ----------
const SCREEN = { vw: 11.8, vh: 7.6, vmax: 11.8, vmin: 7.6, dvh: 7.6, cqh: 3, px: 1, '%': 4 }, slug = s => 'h-' + s.replace(/[^a-z0-9]+/gi, '-').replace(/^-|-$/g, '');
const size = s => { let t = s.replace(/var\(--w\)/g, '200px').replace(/var\(--g\)/g, '108px').replace(/var\(--u\)/g, '4.5px').replace(/calc/g, '').replace(/(-?[\d.]+)([a-z%]+)/g, (_, n, u) => `(${n}*${SCREEN[u] ?? NaN})`); try { return Function(`return ${t}`)(); } catch { return NaN; } };
function pick(v) { // min(), max() and clamp() become whichever part wins in a window this size
  for (let m; (m = v.match(/\b(min|max|clamp)\((?!.*\b(?:min|max|clamp)\()/));) {
    let d = 1, i = m.index + m[0].length; while (d) { if (v[i] === '(') d++; if (v[i] === ')') d--; i++; }
    let a = split(v.slice(m.index + m[0].length, i - 1)), n = a.map(size), w = m[1] === 'clamp' ? a[[0, 1, 2].sort((x, y) => n[x] - n[y])[1]] : a[n.indexOf(Math[m[1]](...n))];
    if (!w) throw new Error('can’t size ' + v); if (/[+\-*/]/.test(w) && !/^calc|^var|^-?[\d.]+[a-z%]+$/.test(w)) w = `calc(${w})`; v = v.slice(0, m.index) + w + v.slice(i);
  } return v.replace(/(\d)dvh/g, '$1vh');
}
const has = [];
function selectors(sel) {
  sel = sel.replace(/([^\s>+~,()]*)((?::is\([^)]*\))*):has\(((?:[^()]|\([^()]*\))*)\)/g, (_, who, is, what) => { const c = slug(what); for (const w of is ? split(is.slice(4, -1)) : [who || '*']) has.push([w, what, c]); return who + is + '.' + c; });
  let all = [sel];
  for (let more = true; more;) { more = false; all = all.flatMap(s => { const i = s.indexOf(':is('); if (i < 0) return [s]; more = true; let d = 1, j = i + 4; while (d) { if (s[j] === '(') d++; if (s[j] === ')') d--; j++; } return split(s.slice(i + 4, j - 1)).map(x => s.slice(0, i) + '\0' + x + '\0' + s.slice(j)).map(x => { const [a, b, c] = x.split('\0'); return /^[a-z*]/i.test(b) && /[^\s>+~(]$/.test(a) ? a.replace(/([^\s>+~]*)$/, (_, t) => b + t) + c : a + b + c; }); }); }
  return all;
}
const older = () => ({ postcssPlugin: 'older', Once(root) {
  root.walkRules(r => {
    if (r.parent?.name?.endsWith('keyframes')) return;
    r.selectors = [...new Set(r.selectors.flatMap(selectors))].filter(s => !/:focus-visible/.test(s)); if (!r.selector) r.remove();
  });
  root.walkDecls(d => {
    d.value = d.value.replace(/env\([^)]*\)/g, '0px');
    if (/gradient\(/.test(d.value)) d.value = d.value.replace(/(#[0-9a-f]{3,8}|var\(--[\w-]+\)) (-?[\d.]+(?:px|%|deg)?) (-?[\d.]+(?:px|%|deg)?)(?=\s*[,)])/gi, '$1 $2,$1 $3'); // two places for one colour came later
    if (d.prop === 'inset') { const v = split(d.value, ' '), [t, r = t, b = t, l = r] = v; d.replaceWith({ prop: 'top', value: t }, { prop: 'right', value: r }, { prop: 'bottom', value: b }, { prop: 'left', value: l }); return; }
    if (/\b(min|max|clamp)\(/.test(d.value) && !d.value.includes('minmax') || /dvh/.test(d.value)) d.value = pick(d.value);
    if (d.prop === 'overflow-wrap' && d.value === 'anywhere') d.replaceWith({ prop: 'word-break', value: 'break-word' });
    if (d.value.includes('safe center')) d.value = 'center';
    if (/conic-gradient|^path\(|cqh/.test(d.value) || ['aspect-ratio', 'container-type', 'backdrop-filter', '-webkit-backdrop-filter', 'text-wrap'].includes(d.prop) || d.value === 'clip') d.remove();
    if (d.prop === 'padding-block') d.replaceWith({ prop: 'padding-top', value: d.value }, { prop: 'padding-bottom', value: d.value });
    if (d.prop === 'margin-inline') d.replaceWith({ prop: 'margin-left', value: d.value }, { prop: 'margin-right', value: d.value });
  });
  root.walkRules(r => { // turning and moving on their own came later
    const get = p => r.nodes.find(n => n.prop === p), t = get('translate'), o = get('rotate'), s = get('scale'); if (!t && !o && !s) return;
    const f = [t && `translate(${split(t.value, ' ').join(',')})`, o && `rotate(${o.value})`, s && `scale(${s.value})`].filter(Boolean).join(' '), was = get('transform');
    if (was) was.value = `${f} ${was.value}`; else r.append({ prop: 'transform', value: f }); for (const x of [t, o, s]) x?.remove();
  });
  root.walkRules(r => { // space between things in a flexible row
    const get = p => r.nodes.filter(n => n.prop === p).pop()?.value, g = get('gap'); if (!g || !/flex/.test(get('display') || '')) return;
    const [down, across = down] = split(g, ' '), col = /column/.test(get('flex-direction') || ''), wrap = /wrap/.test(get('flex-wrap') || '');
    if (!wrap) r.after(postcss.rule({ selectors: r.selectors.map(s => /::/.test(s) ? 'x-none' : s + '>*+*'), nodes: [postcss.decl({ prop: col ? 'margin-top' : 'margin-left', value: col ? down : across })] }));
    else r.after(postcss.rule({ selectors: r.selectors.map(s => s + '>*'), nodes: [postcss.decl({ prop: 'margin-right', value: across }), postcss.decl({ prop: 'margin-bottom', value: down })] }));
  });
} });
older.postcss = true;

function files(dir) { mkdirSync(path.join(dir, 'intro'), { recursive: true }); for (const f of ['bowlby.woff2', 'classic.woff2', 'wide.woff2', 'icon-192.png', 'icon-512.png', 'zero-logo.png', 'zero-icon.webp', 'zero-words.webp', 'intro.mp3']) if (existsSync(path.join(pub, f))) copyFileSync(path.join(pub, f), path.join(dir, f)); for (const f of readdirSync(path.join(pub, 'intro'))) copyFileSync(path.join(pub, 'intro', f), path.join(dir, 'intro', f)); }
const rooted = { name: 'rooted', setup(b) {
  b.onResolve({ filter: /^\// }, a => a.kind === 'entry-point' ? undefined : { path: path.join(pub, a.path) });
  // app.js waits for the language before anything else. Old engines can't wait at the top of a file, so the rest of it moves inside a function.
  b.onLoad({ filter: /public\/app\.js$/ }, a => { const s = readFileSync(a.path, 'utf8').split('\n'), i = s.findLastIndex(l => l.startsWith('import ')) + 1; return { contents: [...s.slice(0, i), '(async () => {', ...s.slice(i), '})();'].join('\n'), loader: 'js' }; });
  b.onResolve({ filter: /lang\/\$|^\/lang\// }, a => ({ path: path.join(pub, a.path) }));
  b.onLoad({ filter: /public\/lang\.js$/ }, a => { const L = readdirSync(path.join(pub, 'lang')).map(f => f.slice(0, 2)); return { contents: readFileSync(a.path, 'utf8').replace('await import(`/lang/${code}.js`)', 'await ALL[code]()') + `\nconst ALL = {${L.map(l => `${l}: () => import('/lang/${l}.js')`)}};`, loader: 'js' }; });
} };
for (const [name, target] of [['page', 'chrome138'], ['page-old', 'chrome66']]) {
  const dir = path.join(OUT, name), old = name === 'page-old'; files(dir);
  await esbuild.build({ entryPoints: [path.join(page, 'main.js')], bundle: true, format: 'esm', splitting: true, outdir: dir, target, plugins: [rooted], charset: 'utf8', logLevel: 'warning', legalComments: 'none' });
  let html = readFileSync(path.join(page, 'index.html'), 'utf8'), style = readFileSync(path.join(pub, 'style.css'), 'utf8'), desk = readFileSync(path.join(page, 'desk.css'), 'utf8');
  if (old) {
    const run = css => postcss([older()]).process(css, { from: undefined }).css; style = run(style); desk = run(desk) + '\n' + readFileSync(path.join(page, 'old.css'), 'utf8');
    for (const f of ['rays.svg', 'disco.svg']) copyFileSync(path.join(page, f), path.join(dir, f)); writeFileSync(path.join(dir, 'has.js'), `window.OLD_HAS = ${JSON.stringify(has)};\n`); html = html.replace('<script type="module"', '<script src="/has.js"></script>\n<script type="module"');
  }
  writeFileSync(path.join(dir, 'index.html'), html); writeFileSync(path.join(dir, 'style.css'), style); writeFileSync(path.join(dir, 'desk.css'), desk); copyFileSync(path.join(pub, 'glass.css'), path.join(dir, 'glass.css'));
}
console.log('pages built;', has.length, ':has() rules turned into classes');
