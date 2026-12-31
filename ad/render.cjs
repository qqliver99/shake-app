// Draws every frame of ad.html, or of the page named in PAGE. node render.cjs <folder for frames> [only these seconds, for a quick look]
const http = require('http'), fs = require('fs'), path = require('path'), { chromium } = require('playwright');
const root = path.join(__dirname, '..'), dir = process.argv[2], only = process.argv.slice(3).map(Number), FPS = 30;
const types = { '.html': 'text/html', '.jpg': 'image/jpeg', '.png': 'image/png', '.woff2': 'font/woff2' };
const server = http.createServer((q, r) => { const f = path.join(root, path.normalize(new URL(q.url, 'http://x').pathname)); if (!f.startsWith(root + path.sep) || !fs.existsSync(f)) return r.writeHead(404).end(); r.setHeader('content-type', types[path.extname(f)] || 'application/octet-stream'); fs.createReadStream(f).pipe(r); });
server.listen(0, '127.0.0.1', async () => {
  const b = await chromium.launch(), N = 4; let next = 0, total;
  await Promise.all(Array.from({ length: only.length ? 1 : N }, async () => {
    const p = await b.newPage({ viewport: { width: 1920, height: 1080 } }); await p.goto(`http://127.0.0.1:${server.address().port}/ad/${process.env.PAGE || 'ad.html'}?render`);
    await p.evaluate(async () => { await document.fonts.load('40px Bowlby'); await Promise.all([...document.images].map(i => i.decode())); }); total = Math.round(await p.evaluate('LENGTH') * FPS);
    while (true) { const i = next++; if (i >= (only.length || total)) break; await p.evaluate(t => seek(t), only.length ? only[i] : i / FPS); await p.screenshot({ path: path.join(dir, `f${String(i).padStart(4, '0')}.jpg`), type: 'jpeg', quality: 95 }); }
  })); await b.close(); server.close(); console.log('frames', only.length || total);
});
