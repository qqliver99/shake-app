// The intro that plays once after a big update. Raise INTRO (and the number in NUMBER) for the next one.
// Everything on screen is a function of the time, seek(t), so it stays in step with the music: public/intro.mp3.
import { el } from './ui.js';
import { T } from './lang.js';
import { song } from './sounds.js';
import { STICKERS, stickerUrl } from './stickers.js';
export const INTRO = '7.0';
const NUMBER = '7.0';
const SCREENS = ['home', 'edit', 'got', 'duals', 'stickers', 'people', 'feed'];
// The music: a drum roll from ROLL to OPEN, then a note for each of HITS, and a crash at BOOM.
const ROLL = .5, OPEN = 2.14, WELCOME = 4.08, BOOM = 5.17, FADE = 7.35, END = 7.9;
const HITS = [[2.16, 'home', 'Shake!'], [2.54, 'edit', 'Snap!'], [2.9, 'duals', 'Duals!'], [3.26, 'stickers', 'Stickers!'], [3.71, 'feed', 'Timeline!']];
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), out = x => 1 - (1 - clamp(x)) ** 3, into = x => clamp(x) ** 3;
const back = x => { x = clamp(x) - 1; return 1 + 2.7 * x ** 3 + 1.7 * x ** 2; }; // goes a little too far, then settles

export function scene(calm = false) {
  const look = document.documentElement.classList.contains('glass') ? 'glass-' : ''; // with Liquid glass on, its pictures are of the app in glass
  const pic = n => el('img', { src: `/intro/${look}${n}.webp`, alt: '' }), card = (...k) => el('div', { className: 'inCard' }, ...k);
  const rays = el('div', { className: 'inRays' }), dark = el('div', { className: 'inDark' }), glow = el('div', { className: 'inGlow' });
  const tunnel = Array.from({ length: 12 }, (_, i) => card(pic(SCREENS[i % SCREENS.length]))), stars = HITS.map(h => card(pic(h[1])));
  const words = HITS.map(h => el('b', { className: 'inWord' }, T(h[2]))), env = el('div', { className: 'inEnv' }, el('i'), el('u'));
  const ids = Object.keys(STICKERS), bits = Array.from({ length: 18 }, (_, i) => el('img', { className: 'inBit', src: stickerUrl(ids[i % ids.length]), alt: '' }));
  const hello = el('p', { className: 'inHello' }, T('Welcome to update...')), number = el('h1', { className: 'inNumber' }, NUMBER), ring = el('div', { className: 'inRing' });
  const cam = el('div', { className: 'inCam' }, rays, dark, ...tunnel, glow, env, ...stars, ...words, ring, ...bits, hello, number), box = el('div', { id: 'intro', role: 'dialog', ariaLabel: `${T('Welcome to update...')} ${NUMBER}` }, cam);
  const put = (e, seen, move) => { e.style.opacity = seen; e.style.visibility = seen > .003 ? 'visible' : 'hidden'; if (seen > .003 && move) e.style.transform = move; };
  function seek(t) {
    if (calm) t = Math.max(BOOM + 1.4, t); // for people who turned animations off: just the words
    const W = innerWidth, H = innerHeight, u = Math.min(W, H * .6) / 100, roll = clamp((t - ROLL) / (OPEN - ROLL)), boom = t - BOOM;
    const jolt = boom > 0 && !calm ? Math.exp(-boom * 6) * 3.2 * u : 0;
    cam.style.transform = `translate(${Math.sin(t * 71) * jolt}px,${Math.cos(t * 83) * jolt}px)`;
    put(rays, t < OPEN ? 0 : 1, `rotate(${calm ? 0 : t * 14}deg)`);
    // It starts dark, opens up with the envelope, and goes dark again for the quiet moment before the crash.
    put(dark, t < BOOM ? Math.max(1 - out((t - OPEN + .04) / .22), out((t - WELCOME) / .35) * .9) : .9 * (1 - out(boom / .12)));
    // Every screen of the app rushing past, faster and faster.
    tunnel.forEach((e, i) => {
      const run = i / tunnel.length + roll * .9 + roll ** 2 * 2.1, k = run % 1, a = i * 2.4, r = 62 * u;
      put(e, t > ROLL - .1 && t < OPEN + .1 ? clamp((t - ROLL + .1) / .3) * clamp(k / .25) * clamp((1 - k) / .08) * (1 - clamp((t - OPEN) / .1)) : 0, `translate3d(${Math.cos(a) * r}px,${Math.sin(a) * r * 1.25}px,${-2600 + k * 3300}px) rotateY(${-Math.cos(a) * 34}deg) rotateZ(${Math.sin(a * 3) * 9}deg)`);
    });
    put(glow, t < OPEN + .25 ? roll * .9 * (1 - clamp((t - OPEN) / .25)) : 0, `scale(${.5 + roll})`);
    // The envelope shakes harder and harder until it bursts.
    const burst = clamp((t - OPEN + .03) / .22), w = roll ** 1.3;
    put(env, out(t / .35) * (1 - burst), `translate(${Math.sin(t * 47) * 7 * u * w}px,${Math.cos(t * 39) * 2 * u * w}px) rotate(${Math.sin(t * 47 + .6) * 13 * w}deg) scale(${.55 + .15 * out(t / .5) + .4 * roll + burst * 2.2})`);
    // One screen for every note. Each flies in, and leaves past your ear when the next one comes.
    HITS.forEach(([at], i) => {
      const on = t - at, off = t - (HITS[i + 1]?.[0] ?? WELCOME), side = i % 2 ? 1 : -1, l = into((off + .07) / .26), a = back((on + .05) / .24);
      const live = on > -.05 && l < 1;
      put(stars[i], live ? clamp((on + .05) / .07) * (1 - clamp((l - .6) / .4)) : 0, `translate3d(${side * l * W}px,${5 * u + (1 - a) * 30 * u}px,${-900 * (1 - a) + l * 420 + on * 50}px) rotateY(${side * (-9 - 55 * l + 24 * (1 - a))}deg) rotateZ(${side * (2.5 + l * 12)}deg)`);
      put(words[i], live ? clamp((on + .02) / .06) * (1 - clamp(l / .4)) : 0, `translate(-50%,-50%) rotate(${side * 5}deg) scale(${.3 + .7 * back((on + .02) / .2)})`);
    });
    put(hello, clamp((t - WELCOME - .06) / .18), `translate(-50%,-50%) translateY(${(1 - out((t - WELCOME - .06) / .4)) * 8 * u}px) scale(${1 + .04 * clamp((t - WELCOME) / (BOOM - WELCOME))})`);
    hello.style.color = boom > 0 ? '#1a1208' : '#fff';
    put(number, boom > -.09 ? clamp((boom + .09) / .05) : 0, `translate(-50%,-50%) rotate(-5deg) scale(${boom < 0 ? 1 - boom * 30 : 1 + (calm ? 0 : Math.sin(boom * 16) * .1 * Math.exp(-boom * 4) + boom * .02)})`);
    put(ring, boom > 0 && !calm ? 1 - clamp(boom / .6) : 0, `scale(${.2 + out(boom / .6) * 2.4})`);
    bits.forEach((e, i) => { const a = i / bits.length * 6.283 + (i % 3) * .2, k = out(boom / 1.1), far = (62 + (i * 37 % 40)) * u; put(e, boom > 0 ? clamp(boom / .06) * (calm ? 1 : 1 - clamp((boom - 1.5) / .5)) : 0, `translate(${Math.cos(a) * far * k}px,${Math.sin(a) * far * 1.25 * k + Math.max(0, boom) ** 2 * 7 * u}px) rotate(${(i % 2 ? 1 : -1) * boom * 110}deg) scale(${.5 + .5 * k})`); });
    box.style.opacity = 1 - clamp((t - FADE) / (END - FADE));
  }
  // Some languages need more room than English: make the words as big as the screen allows.
  const fit = () => { for (const [e, size] of [[hello, 6.5], ...words.map(w => [w, 14.5])]) { const k = box.clientWidth * .9 / (e.offsetWidth || 1); if (k < 1 && box.clientWidth) e.style.fontSize = `calc(${size * k}*var(--u))`; } };
  return { box, seek, ready: () => Promise.all([document.fonts.load('40px Bowlby'), ...[...box.querySelectorAll('img')].map(i => i.decode().catch(() => {}))]).then(fit) };
}

let on = false;
export const introOn = () => on;
// Resolves when it's over. It can't be skipped: leave the app in the middle and it starts again when you're back.
// under(): called as it starts to fade, to put the app behind it.
export async function playIntro({ loud = true, under = () => {} } = {}) {
  if (on) return; on = true;
  const { box, seek, ready } = scene(matchMedia('(prefers-reduced-motion:reduce)').matches);
  let run = 0, shown = false, music = null, end; const ended = new Promise(r => { end = r; });
  const hush = () => { run++; music?.stop(); music = null; };
  async function play() {
    hush(); const mine = run; seek(0);
    // Never keeps anyone waiting: without the music or the pictures it still goes on after a moment.
    const late = new Promise(r => setTimeout(r, 2500)), asked = loud ? song('/intro.mp3').catch(() => null) : null;
    await Promise.race([Promise.all([ready().catch(() => {}), asked]), late]); if (mine !== run) return;
    const tune = asked && await Promise.race([asked, Promise.resolve(null)]); if (mine !== run) return;
    music = tune; const lag = music ? music.start() : 0, t0 = performance.now() + lag * 1000;
    const step = () => {
      if (mine !== run) return; const t = Math.max(0, (performance.now() - t0) / 1000); if (t >= END) return end();
      if (t >= FADE && !shown) { shown = true; under(); }
      try { seek(t); } catch (e) { end(); throw e; } // a broken picture must never lock anyone out
      requestAnimationFrame(step);
    };
    step();
  }
  const look = () => { if (shown) end(); else if (document.hidden) hush(); // once it's fading it has been seen: a pop-up from the app behind it doesn't bring it back
    else play().catch(end); };
  document.addEventListener('visibilitychange', look); window.Native?.fullscreen?.(true); document.body.append(box);
  try { seek(0); look(); await ended; }
  finally { on = false; hush(); document.removeEventListener('visibilitychange', look); window.Native?.fullscreen?.(false); under(); box.remove(); }
}
