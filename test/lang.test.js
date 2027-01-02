import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const at = f => readFile(new URL('../public/' + f, import.meta.url), 'utf8');
const LANGS = ['es', 'fr', 'de', 'it', 'pt', 'hi', 'ja', 'ko', 'zh'];
const books = Object.fromEntries(await Promise.all(LANGS.map(async l => [l, (await import(`../public/lang/${l}.js`)).default])));
const holes = s => (s.match(/\{\d\}/g) || []).sort().join();

test('every language has the same sentences, with the same names and numbers in them', () => {
  const all = Object.keys(books.es).sort();
  for (const [l, b] of Object.entries(books)) {
    assert.deepEqual(Object.keys(b).sort(), all, l);
    for (const [en, words] of Object.entries(b)) if (en !== 'TERMS') { assert.ok(words.trim(), `${l}: ${en}`); assert.equal(holes(words), holes(en), `${l}: ${en}`); }
    assert.equal(b.TERMS.length, 12, l); assert.ok(b.TERMS.every(t => t.length === 2 && t[0] && t[1]), l);
  }
});
test('every sentence the screens use is translated', async () => {
  const used = new Set();
  for (const f of ['app', 'camera', 'timeline', 'ui', 'terms', 'intro', 'dance', 'games'])
    for (const [, inside] of (await at(f + '.js')).matchAll(/\bT\(((?:[^()']|'[^']*')*)/g)) for (const [, s] of inside.matchAll(/'([^']*)'/g)) if (/^[A-Z{].*[a-z}]/.test(s)) used.add(s);
  for (const [, s] of (await at('index.html')).matchAll(/data-t>([^<]+)</g)) used.add(s);
  for (const [, s] of (await at('names.js')).matchAll(/(?:label|about): '([^']+)'/g)) used.add(s);
  for (const [, s] of (await at('filters.js')).matchAll(/name: '([^']+)'/g)) used.add(s);
  const app = await at('app.js');
  for (const c of ['GAMES = \\{[^;]*;', 'KINDS = .*', 'NAMES = .*', 'SENT = .*', 'TABS = .*', 'ANDROID = .*', 'HAND = .*']) for (const [, s] of app.match(new RegExp('const ' + c))[0].matchAll(/'([A-Z{][^']*)'/g)) used.add(s);
  assert.ok(used.size > 250, String(used.size));
  assert.deepEqual([...used].filter(s => !(s in books.es)), []);
});
test('all languages open without internet and can be picked', async () => {
  const sw = await at('sw.js'), { LANGS: names } = await import('../public/lang.js');
  assert.deepEqual(Object.keys(names), ['en', ...LANGS]);
  for (const l of LANGS) assert.ok(sw.includes(`'/lang/${l}.js'`), l);
});
