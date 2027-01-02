// Opens the app shell even on bad signal; always prefers the newest version.
const SHELL = ['/', '/app.js', '/motion.js', '/mesh.js', '/far.js', '/line.js', '/countries.js', '/feed.js', '/timeline.js', '/duals.js', '/dance.js', '/games.js', '/names.js', '/ui.js', '/terms.js', '/intro.js', '/intro/home.webp', '/intro/edit.webp', '/intro/got.webp', '/intro/duals.webp', '/intro/stickers.webp', '/intro/people.webp', '/intro/feed.webp', '/intro/glass-home.webp', '/intro/glass-edit.webp', '/intro/glass-got.webp', '/intro/glass-duals.webp', '/intro/glass-stickers.webp', '/intro/glass-people.webp', '/intro/glass-feed.webp', '/camera.js', '/filters.js', '/zero-logo.png', '/zero-icon.webp', '/zero-words.webp', '/zeroend.js', '/made.js', '/chain.js', '/lang.js', '/lang/es.js', '/lang/fr.js', '/lang/de.js', '/lang/it.js', '/lang/pt.js', '/lang/hi.js', '/lang/ja.js', '/lang/ko.js', '/lang/zh.js', '/sounds.js', '/stickers.js', '/classic.woff2', '/wide.woff2', '/style.css', '/glass.css', '/glass.js', '/bowlby.woff2', '/icon-192.png'];
self.addEventListener('install', e => { self.skipWaiting(); e.waitUntil(caches.open('shake').then(c => c.addAll(SHELL))); });
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin || !SHELL.includes(u.pathname)) return;
  e.respondWith(fetch(e.request).then(r => {
    if (r.ok) { const copy = r.clone(); caches.open('shake').then(c => c.put(e.request, copy)); }
    return r;
  }).catch(() => caches.match(e.request)));
});
