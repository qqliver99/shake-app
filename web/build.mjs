// Makes shake.html, one file with everything in it.  node web/build.mjs <folder with node_modules for esbuild> <out.html> [room code]
// A file with a room code in it is private: whoever has it can join that room. Keep those out of the repository.
import { createRequire } from 'node:module'; import { readFileSync, writeFileSync, readdirSync } from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const [, , MODULES, OUT, ROOM] = process.argv, here = path.dirname(fileURLToPath(import.meta.url)), pub = path.join(here, '../public'), esbuild = createRequire(path.join(path.resolve(MODULES), 'x.js'))('esbuild');
if (ROOM && !/^([a-z0-9]{16}|[0-9a-f]{32})$/.test(ROOM)) throw new Error('a room code is 16 small letters and numbers');
const TYPE = { png: 'image/png', webp: 'image/webp', woff2: 'font/woff2' }, data = f => `data:${TYPE[f.split('.').pop()]};base64,${readFileSync(path.join(pub, f)).toString('base64')}`;
const inside = s => s.replace(/(['(])\/([\w-]+\.(?:png|webp|woff2))(?=['")])/g, (_, q, f) => q + data(f));
const one = { name: 'one', setup(b) {
  b.onResolve({ filter: /^\// }, a => a.kind === 'entry-point' ? undefined : { path: path.join(pub, a.path) });
  b.onLoad({ filter: /public\/\w+\.js$/ }, a => {
    let s = inside(readFileSync(a.path, 'utf8')); const name = path.basename(a.path);
    if (name === 'app.js') { const l = s.split('\n'), i = l.findLastIndex(x => x.startsWith('import ')) + 1; s = [...l.slice(0, i), '(async () => {', ...l.slice(i), '})();'].join('\n'); }
    if (name === 'lang.js') s = s.replace('await import(`/lang/${code}.js`)', 'await ALL[code]()') + `\nconst ALL = {${readdirSync(path.join(pub, 'lang')).map(f => `${f.slice(0, 2)}: () => import('/lang/${f}')`)}};`;
    if (name === 'intro.js') { if (!s.includes('`/intro/${look}${n}.webp`')) throw new Error('the intro’s pictures moved'); s = s.replace('`/intro/${look}${n}.webp`', 'PICS[look + n]') + `\nconst PICS = ${JSON.stringify(Object.fromEntries(readdirSync(path.join(pub, 'intro')).map(f => [f.slice(0, -5), data('intro/' + f)])))};`; }
    return { contents: s, loader: 'js' };
  });
} };
const js = (await esbuild.build({ entryPoints: [path.join(here, 'main.js')], bundle: true, write: false, format: 'iife', minify: true, target: ['chrome90', 'safari15', 'firefox95'], plugins: [one], charset: 'utf8', legalComments: 'none', logLevel: 'warning' })).outputFiles[0].text.replace(/<\/script/gi, '<\\/script');
const css = f => inside(readFileSync(path.join(pub, f), 'utf8')); let html = readFileSync(path.join(pub, 'index.html'), 'utf8');
const swap = (a, b) => { if (!html.includes(a)) throw new Error('not in index.html: ' + a); html = html.replace(a, () => b); };
swap('<link rel="manifest" href="/manifest.webmanifest">\n', ''); swap('<link rel="icon" href="/icon-192.png">', `<link rel="icon" href="${data('icon-192.png')}">`); swap('<link rel="apple-touch-icon" href="/icon-192.png">\n', '');
swap('<link rel="stylesheet" href="/style.css">', `<style>${css('style.css')}</style>`); swap('<link rel="stylesheet" href="/glass.css" id="glassCss" media="not all">', `<style id="glassCss" media="not all">${css('glass.css')}</style>`);
swap('<script type="module" src="/app.js"></script>', `${ROOM ? `<script>window.ROOM = '${ROOM}'</script>\n` : ''}<script>${js}</script>`);
const left = html.match(/(?:src|href)="\/[^"]*"/g); if (left) throw new Error('still outside: ' + left); writeFileSync(OUT, html); console.log(OUT, Math.round(html.length / 1024) + ' KB', ROOM ? 'with a room code' : 'without a room code');
