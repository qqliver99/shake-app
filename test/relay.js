// A tiny message relay (MQTT) for trying shake.html without the internet. lose: how many messages out of 100 to drop.
import { WebSocketServer } from 'ws';
export function relay(port = 0, { lose = 0, seen = [] } = {}) { // lose can change along the way: r.lose(n)
  const wss = new WebSocketServer({ port, handleProtocols: () => 'mqtt' }), all = new Set();
  const pack = (h, b) => { const n = []; let l = b.length; do { n.push((l & 127) | (l > 127 ? 128 : 0)); l >>= 7; } while (l); return Buffer.concat([Buffer.from([h, ...n]), b]); };
  wss.on('connection', ws => {
    const me = { ws, topics: new Set() }; all.add(me); ws.on('close', () => all.delete(me)); ws.on('error', () => {});
    ws.on('message', d => {
      let i = 1, n = 0, k = 0, b; do { b = d[i++]; n |= (b & 127) << k; k += 7; } while (b & 128); const body = d.subarray(i, i + n), type = d[0] >> 4;
      if (type === 1) ws.send(pack(0x20, Buffer.from([0, 0])));
      if (type === 12) ws.send(pack(0xd0, Buffer.alloc(0)));
      if (type === 8) { let j = 2; while (j < body.length) { const l = body.readUInt16BE(j); me.topics.add(body.toString('utf8', j + 2, j + 2 + l)); j += 3 + l; } ws.send(pack(0x90, Buffer.from([body[0], body[1], 0]))); }
      if (type === 10) { let j = 2; while (j < body.length) { const l = body.readUInt16BE(j); me.topics.delete(body.toString('utf8', j + 2, j + 2 + l)); j += 2 + l; } ws.send(pack(0xb0, body.subarray(0, 2))); }
      if (type === 3) { const t = body.toString('utf8', 2, 2 + body.readUInt16BE(0)); seen.push(Buffer.from(body)); if (Math.random() * 100 < lose) return; for (const o of all) if (o.topics.has(t)) o.ws.send(pack(0x30, body)); }
    });
  });
  return new Promise(r => wss.on('listening', () => r({ url: `ws://127.0.0.1:${wss.address().port}`, seen, lose: n => { lose = n; }, close: () => { for (const o of all) o.ws.terminate(); wss.close(); } })));
}
