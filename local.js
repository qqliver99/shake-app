// Runs SHAKE!! on this computer for phones on the same Wi-Fi.
import { networkInterfaces } from 'node:os';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { randomBytes } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import forge from 'node-forge';
import qr from 'qrcode-terminal';
import { createApp } from './server.js';

const port = Number(process.env.PORT) || 3443;
const home = ip => /^192\.168\./.test(ip) ? 0 : /^10\./.test(ip) ? 1 : /^172\.(1[6-9]|2\d|3[01])\./.test(ip) ? 2 : 3;
const virtual = n => /docker|veth|vmnet|vbox|virtual|vethernet|wsl|tun|tap|br-/i.test(n) ? 1 : 0;
const ips = Object.entries(networkInterfaces())
  .flatMap(([n, a]) => a.filter(x => x.family === 'IPv4' && !x.internal).map(x => ({ n, ip: x.address })))
  .sort((a, b) => virtual(a.n) - virtual(b.n) || home(a.ip) - home(b.ip)).map(x => x.ip);
if (!ips.length) { console.error('\nThis computer is not on a network. Join your Wi-Fi and try again.\n'); process.exit(1); }

// The signing key is thrown away after one use, so trusting this certificate can't be abused for other sites.
function makeCert() {
  const { pki, md } = forge, year = 365 * 864e5;
  const cert = (cn, issuer, pub, signKey, ext) => {
    const c = pki.createCertificate();
    c.publicKey = pub; c.serialNumber = '01' + randomBytes(12).toString('hex');
    c.validity.notBefore = new Date(Date.now() - 864e5); c.validity.notAfter = new Date(Date.now() + year);
    c.setSubject([{ name: 'commonName', value: cn }]); c.setIssuer([{ name: 'commonName', value: issuer }]);
    c.setExtensions(ext); c.sign(signKey, md.sha256.create()); return pki.certificateToPem(c);
  };
  const name = `SHAKE local ${randomBytes(2).toString('hex')}`;
  const root = pki.rsa.generateKeyPair(2048), leaf = pki.rsa.generateKeyPair(2048);
  return {
    ips, made: Date.now(), key: pki.privateKeyToPem(leaf.privateKey),
    ca: cert(name, name, root.publicKey, root.privateKey, [{ name: 'basicConstraints', cA: true, critical: true }, { name: 'keyUsage', keyCertSign: true, critical: true }]),
    cert: cert('SHAKE local server', name, leaf.publicKey, root.privateKey, [{ name: 'basicConstraints', cA: false }, { name: 'keyUsage', digitalSignature: true, keyEncipherment: true, critical: true }, { name: 'extKeyUsage', serverAuth: true },
      { name: 'subjectAltName', altNames: [{ type: 2, value: 'localhost' }, ...['127.0.0.1', ...ips].map(ip => ({ type: 7, ip }))] }]),
  };
}
const dir = fileURLToPath(new URL('./.local/', import.meta.url)), file = dir + 'cert.json';
let c; try { c = JSON.parse(readFileSync(file)); } catch {}
if (!c || !ips.every(ip => c.ips.includes(ip)) || Date.now() - c.made > 300 * 864e5) {
  c = makeCert(); mkdirSync(dir, { recursive: true }); writeFileSync(file, JSON.stringify(c), { mode: 0o600 });
}

const help = `<!DOCTYPE html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>iPhone setup</title><link rel="stylesheet" href="/style.css">
<main style="padding:24px;max-width:560px;margin:auto"><h2>iPhone setup</h2><p>Once per iPhone. This lets it trust the computer running SHAKE!!</p>
<ol><li><a href="/shake.crt">Download the certificate</a> and tap Allow.</li><li>Open Settings, tap Profile Downloaded, then Install.</li><li>Go to Settings &gt; General &gt; About &gt; Certificate Trust Settings and switch on SHAKE local</li><li><a href="/">Open SHAKE!!</a></li></ol>
<p>Finished with SHAKE!!? Remove it in Settings &gt; General &gt; VPN &amp; Device Management.</p></main>`;
const { server } = createApp({
  tls: { key: c.key, cert: c.cert },
  setup(url, res) {
    if (url === '/setup') { res.writeHead(200, { 'content-type': 'text/html; charset=utf-8' }); res.end(help); return true; }
    if (url === '/shake.crt') { res.writeHead(200, { 'content-type': 'application/x-x509-ca-cert' }); res.end(c.ca); return true; }
  },
});
server.on('error', e => { console.error(e.code === 'EADDRINUSE' ? '\nSHAKE!! is already running in another window.\n' : e.message); process.exit(1); });
server.listen(port, '0.0.0.0', () => {
  const link = `https://${ips[0]}:${port}`;
  qr.generate(link, { small: true }, code => console.log(`\n${code}\n  SHAKE!! is running. Scan this with both phones, or type:\n\n      ${link}\n`
    + (ips.length > 1 ? `\n  If that doesn't open, try: ${ips.slice(1).map(i => `https://${i}:${port}`).join('  ')}\n` : '')
    + '\n  Phones must be on the same Wi-Fi as this computer.\n  The phone will warn that the page is not private. That is expected here:\n  Android: Advanced > Proceed.   iPhone: Show Details > visit this website.\n\n  Keep this window open while you play.\n'));
});
