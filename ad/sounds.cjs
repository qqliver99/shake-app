// Plays the app's own sound effects into one WAV at the right moments. node sounds.cjs out.wav
const http = require('http'), fs = require('fs'), path = require('path'), { chromium } = require('playwright');
const CUES = [[5, 'tap'], [5.05, 'open'], [5.9, 'tap'], [7.9, 'tap'], [7.98, 'drop', 1], [9.75, 'shake'], [10.45, 'whoosh'], [10.8, 'land'], [15.35, 'tap'], [15.4, 'pick', 3], [16.75, 'count'], [17.1, 'start'], [17.3, 'pull'], [17.5, 'pull'], [17.7, 'pull'], [17.9, 'pull'], [18.1, 'pull'], [18.35, 'win'], [21.1, 'tap'], [21.15, 'tab', 4], [22.9, 'tap'], [22.95, 'open'], [23.1, 'shake'], [23.55, 'like'], [24.75, 'place'], [25.65, 'place'], [26.5, 'ready'], [29.1, 'shake'], [29.65, 'whoosh'], [29.95, 'land'], [31, 'arrived']];
const pub = path.join(__dirname, '../public'), server = http.createServer((q, r) => { r.setHeader('content-type', q.url === '/' ? 'text/html' : 'text/javascript'); r.end(q.url === '/' ? '<!DOCTYPE html>' : fs.readFileSync(path.join(pub, 'sounds.js'))); });
server.listen(0, '127.0.0.1', async () => {
  const b = await chromium.launch(), p = await b.newPage(), clips = {}; await p.goto(`http://127.0.0.1:${server.address().port}/`);
  for (const [, n, x] of CUES) clips[n + (x ?? '')] ||= await p.evaluate(async ([n, x]) => { const { render } = await import('/s.js'); const ac = new OfflineAudioContext(1, 48000 * 1.6, 48000); render(ac, n, x); return [...(await ac.startRendering()).getChannelData(0)].map(v => Math.round(v * 1e5) / 1e5); }, [n, x]);
  await b.close(); server.close(); const all = new Float32Array(48000 * 33.2);
  for (const [t, n, x] of CUES) clips[n + (x ?? '')].forEach((v, i) => { const k = Math.round(t * 48000) + i; if (k < all.length) all[k] += v; });
  const h = Buffer.alloc(44); h.write('RIFF', 0); h.writeUInt32LE(36 + all.length * 2, 4); h.write('WAVEfmt ', 8); h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(1, 22); h.writeUInt32LE(48000, 24); h.writeUInt32LE(96000, 28); h.writeUInt16LE(2, 32); h.writeUInt16LE(16, 34); h.write('data', 36); h.writeUInt32LE(all.length * 2, 40);
  const d = Buffer.alloc(all.length * 2); all.forEach((v, i) => d.writeInt16LE(Math.max(-1, Math.min(1, v)) * 32767 | 0, i * 2)); fs.writeFileSync(process.argv[2], Buffer.concat([h, d])); console.log('sounds ok');
});
