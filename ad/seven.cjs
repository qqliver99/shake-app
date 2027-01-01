// node seven.cjs clip.mp4 out.mp4 [only these seconds, as pictures in the folder named by LOOK]. Needs playwright and ffmpeg.
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), { execFileSync: run } = require('child_process'), { chromium } = require('playwright');
const [clip, to, ...only] = process.argv.slice(2), root = path.join(__dirname, '..'), tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'seven-')), FPS = 25; fs.mkdirSync(tmp + '/in'); fs.mkdirSync(tmp + '/out');
run('ffmpeg', ['-loglevel', 'error', '-i', clip, '-vf', `fps=${FPS}`, '-q:v', '2', '-t', '19.4', tmp + '/in/%04d.jpg']);
const types = { '.html': 'text/html', '.js': 'text/javascript', '.jpg': 'image/jpeg', '.png': 'image/png', '.woff2': 'font/woff2' };
const server = http.createServer((q, r) => { const u = new URL(q.url, 'http://x').pathname, base = u.startsWith('/frames/') ? tmp + '/in' : root, f = path.join(base, path.normalize(u.replace('/frames', ''))); if (!f.startsWith(base + path.sep) || !fs.existsSync(f)) return r.writeHead(404).end(); r.setHeader('content-type', types[path.extname(f)] || 'application/octet-stream'); fs.createReadStream(f).pipe(r); });
server.listen(0, '127.0.0.1', async () => {
  const b = await chromium.launch(), want = only.map(s => Math.round(s * FPS)); let n = 0, total = want.length;
  await Promise.all(Array.from({ length: 4 }, async () => { const p = await b.newPage(); p.on('pageerror', e => console.error(String(e))); await p.goto(`http://127.0.0.1:${server.address().port}/ad/seven.html`); await p.evaluate(() => ready); total ||= Math.round(await p.evaluate('LENGTH') * FPS);
    while (n < total) { const i = n++; fs.writeFileSync(path.join(want.length ? process.env.LOOK : tmp + '/out', String(i).padStart(4, '0') + '.jpg'), Buffer.from(await p.evaluate(i => draw(i), want.length ? want[i] : i), 'base64')); } }));
  await b.close(); server.close();
  if (!want.length) run('ffmpeg', ['-y', '-loglevel', 'error', '-framerate', String(FPS), '-i', tmp + '/out/%04d.jpg', '-i', clip, '-map', '0:v', '-map', '1:a', '-c:v', 'libx264', '-crf', '18', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '192k', '-af', `apad=whole_dur=${total / FPS}`, '-t', String(total / FPS), '-movflags', '+faststart', to]);
  fs.rmSync(tmp, { recursive: true }); console.log('frames', total);
});
