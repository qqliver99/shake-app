// Small sound effects, made on the spot from tones and noise, so there are no sound files to load.
const NOTE = [523, 587, 659, 784, 880, 1047];
// tone: a note sliding from f to `to`. hiss: filtered noise, for paper, air and rattles.
function kit(ac, out) {
  const env = (vol, t, d) => { const g = ac.createGain(); g.gain.setValueAtTime(.0001, t); g.gain.exponentialRampToValueAtTime(vol, t + Math.min(.012, d / 4)); g.gain.exponentialRampToValueAtTime(.0001, t + d); g.connect(out); return g; };
  const t0 = ac.currentTime + .005;
  return {
    tone(f, to, d, { at = 0, vol = .3, type = 'triangle' } = {}) { const o = ac.createOscillator(), t = t0 + at; o.type = type; o.frequency.setValueAtTime(f, t); o.frequency.exponentialRampToValueAtTime(to, t + d); o.connect(env(vol, t, d)); o.start(t); o.stop(t + d); },
    hiss(f, to, d, { at = 0, vol = .3, q = 1, type = 'bandpass' } = {}) {
      const n = Math.ceil(ac.sampleRate * d), b = ac.createBuffer(1, n, ac.sampleRate), c = b.getChannelData(0), t = t0 + at; for (let i = 0; i < n; i++) c[i] = Math.random() * 2 - 1;
      const s = ac.createBufferSource(), k = ac.createBiquadFilter(); s.buffer = b; k.type = type; k.Q.value = q; k.frequency.setValueAtTime(f, t); k.frequency.exponentialRampToValueAtTime(to, t + d); s.connect(k).connect(env(vol, t, d)); s.start(t);
    },
  };
}
export const SOUNDS = {
  // getting around. n: which tab, so each has its own note
  tab: ({ tone }, n = 0) => tone(NOTE[n] * .75, NOTE[n], .08, { vol: .32, type: 'sine' }),
  camera: ({ tone, hiss }) => { hiss(400, 3500, .28, { vol: .3 }); tone(300, 900, .22, { vol: .14, type: 'sine' }); hiss(5000, 4000, .03, { at: .27, vol: .4 }); },
  shutter: ({ hiss }) => { hiss(3500, 2500, .035, { vol: .7 }); hiss(2200, 1500, .05, { at: .075, vol: .6 }); },
  // the tiny ones, for everything you touch
  tap: ({ tone }) => tone(620, 780, .04, { vol: .2, type: 'sine' }),
  key: ({ hiss, tone }) => { hiss(3200 + Math.random() * 900, 2600, .02, { vol: .3 }); tone(900, 700, .018, { vol: .08, type: 'sine' }); },
  erase: ({ hiss, tone }) => { hiss(1800, 1200, .025, { vol: .3 }); tone(500, 380, .02, { vol: .1, type: 'sine' }); },
  slide: ({ tone }, n = 0) => tone(400 + 600 * n, 410 + 600 * n, .025, { vol: .14, type: 'sine' }), // n: 0 to 1, how far along
  scribble: ({ hiss }) => hiss(2400 + Math.random() * 1600, 2000 + Math.random() * 1200, .06, { vol: .22, q: 3 }),
  place: ({ tone }) => tone(520, 330, .06, { vol: .26, type: 'sine' }),
  flip: ({ hiss, tone }) => { hiss(1200, 3600, .09, { vol: .4 }); tone(500, 750, .09, { vol: .12, type: 'sine' }); },
  stop: ({ tone }) => tone(700, 420, .1, { vol: .22, type: 'sine' }),
  open: ({ hiss, tone }) => { hiss(1500, 4200, .08, { vol: .3 }); tone(420, 640, .07, { vol: .16, type: 'sine' }); },
  close: ({ hiss, tone }) => { hiss(3600, 1300, .08, { vol: .26 }); tone(600, 400, .07, { vol: .16, type: 'sine' }); },
  note: ({ tone }) => { tone(740, 740, .05, { vol: .18, type: 'sine' }); tone(740, 740, .06, { at: .08, vol: .14, type: 'sine' }); },
  oops: ({ tone }) => { tone(330, 300, .09, { vol: .24 }); tone(260, 230, .13, { at: .1, vol: .24 }); },
  saved: ({ tone }) => { tone(784, 784, .07, { vol: .22 }); tone(1175, 1175, .14, { at: .07, vol: .2 }); },
  link: ({ tone }) => { tone(660, 660, .05, { vol: .14, type: 'sine' }); tone(990, 990, .09, { at: .06, vol: .14, type: 'sine' }); },
  arrived: ({ tone }) => { tone(880, 880, .07, { vol: .22, type: 'sine' }); tone(1175, 1175, .07, { at: .07, vol: .22, type: 'sine' }); tone(1568, 1568, .18, { at: .14, vol: .18, type: 'sine' }); },
  hello: ({ tone, hiss }) => { hiss(4500, 5500, .05, { vol: .2 }); hiss(4500, 5500, .05, { at: .07, vol: .25 }); [0, 3, 5].forEach((n, i) => tone(NOTE[n], NOTE[n], .12, { at: .13 + i * .08, vol: .18 })); },
  like: ({ tone, hiss }) => { for (let i = 0; i < 4; i++) hiss(3500, 5000, .04, { at: i * .05, vol: .3 }); [0, 2, 4, 5].forEach((n, i) => tone(NOTE[n], NOTE[n] * 1.02, .16, { at: .12 + i * .07, vol: .22 })); },
  upvote: ({ tone }) => { tone(NOTE[1], NOTE[4], .1, { vol: .24, type: 'sine' }); tone(NOTE[5], NOTE[5], .14, { at: .09, vol: .2, type: 'sine' }); },
  // the envelope. n: how many things are in it now
  drop: ({ tone, hiss }, n = 1) => { hiss(2500, 5000, .11, { vol: .28, q: .7 }); tone(420, 130, .11, { at: .09, vol: .5, type: 'sine' }); tone(NOTE[n - 1] || 523, NOTE[n - 1] || 523, .16, { at: .17, vol: .18 }); },
  out: ({ tone, hiss }) => { tone(200, 480, .09, { vol: .3, type: 'sine' }); hiss(4000, 2000, .08, { vol: .16 }); },
  ready: ({ tone }) => tone(880, 1320, .08, { vol: .26, type: 'sine' }),
  shake: ({ tone, hiss }) => { for (let i = 0; i < 6; i++) hiss(i % 2 ? 6500 : 4200, i % 2 ? 6000 : 3800, .055, { at: i * .07, vol: .3 + i * .05, q: 2 }); tone(220, 700, .42, { vol: .12 }); },
  whoosh: ({ tone, hiss }) => { hiss(500, 5500, .34, { vol: 1.3, q: 1 }); tone(400, 1500, .26, { vol: .16, type: 'sine' }); },
  land: ({ tone, hiss }) => { hiss(3000, 500, .12, { vol: .3 }); [0, 2, 3, 5].forEach((n, i) => tone(NOTE[n], NOTE[n], .2, { at: .08 + i * .07, vol: .24 })); },
  meet: ({ tone }) => { tone(587, 587, .12, { vol: .25 }); tone(880, 880, .2, { at: .11, vol: .25 }); },
  // under "Viewed on SHAKE!!" at the end of videos: a rattle while the logo wobbles, then da-da-da-DAA. Done within 2 seconds.
  jingle: ({ tone, hiss }) => {
    for (let i = 0; i < 6; i++) hiss(i % 2 ? 6500 : 4200, i % 2 ? 6000 : 3800, .055, { at: i * .07, vol: .17 - i * .015, q: 2 });
    [[0, .12], [2, .26], [3, .4]].forEach(([n, at]) => { tone(NOTE[n], NOTE[n], .2, { at, vol: .13 }); tone(NOTE[n] * 2, NOTE[n] * 2, .12, { at, vol: .035, type: 'sine' }); });
    tone(131, 131, .3, { at: .12, vol: .16, type: 'sine' }); tone(131, 131, .9, { at: .62, vol: .18, type: 'sine' });
    [0, 2, 3, 5].forEach((n, i) => tone(NOTE[n], NOTE[n], 1.1, { at: .62 + i * .012, vol: i === 3 ? .13 : .065 })); tone(2093, 2093, .7, { at: .78, vol: .04, type: 'sine' });
  },
  // the same, for videos made on SHAKE ZERO!!: a phone buzzing on a table, then a ringtone from 2009 with an echo.
  zeroJingle: ({ tone, hiss }) => {
    for (let b = 0; b < 2; b++) for (let i = 0; i < 5; i++) { tone(150, 138, .03, { at: b * .2 + i * .03, vol: .13, type: 'sawtooth' }); hiss(900, 700, .025, { at: b * .2 + i * .03, vol: .1, q: 2 }); }
    [2, 4, 3, 5, 4].forEach((n, i) => { const at = .44 + i * .095; tone(NOTE[n], NOTE[n], .11, { at, vol: .075, type: 'square' }); tone(NOTE[n], NOTE[n], .1, { at: at + .19, vol: .022, type: 'square' }); if (i % 2 === 0) tone(NOTE[0] / 2, NOTE[0] / 2, .09, { at, vol: .13 }); });
    [[NOTE[5], .07], [NOTE[2] * 2, .05], [NOTE[3], .05]].forEach(([f, vol]) => tone(f, f, .75, { at: .94, vol, type: 'square' })); tone(NOTE[0] / 2, NOTE[0] / 2, .8, { at: .94, vol: .17 }); tone(NOTE[5] * 2, NOTE[5] * 2, .8, { at: 1.06, vol: .05, type: 'sine' });
  },
  // the Duals
  count: ({ tone }) => tone(440, 440, .1, { vol: .28 }),
  start: ({ tone }) => { tone(880, 880, .32, { vol: .28 }); tone(1320, 1320, .32, { vol: .12 }); },
  pull: ({ tone, hiss }, n = 0) => { tone(260 + 260 * Math.max(-.6, n), 330 + 330 * Math.max(-.6, n), .06, { vol: .26 }); hiss(1200, 800, .04, { vol: .14 }); }, // higher as you win
  now: ({ tone, hiss }) => { tone(1050, 1050, .3, { vol: .26, type: 'square' }); tone(1575, 1575, .3, { vol: .12, type: 'square' }); hiss(6000, 5000, .06, { vol: .4 }); },
  swing: ({ hiss }) => hiss(900, 3800, .13, { vol: 1.4, q: 1 }),
  fuse: ({ tone, hiss }, n = 0) => { tone(n ? 1100 : 700, n ? 1000 : 640, .035, { vol: n ? .28 : .12 }); hiss(7000, 6500, .05, { vol: n ? .16 : .06 }); },
  hot: ({ tone }) => { tone(330, 220, .12, { vol: .28, type: 'sawtooth' }); tone(330, 220, .12, { at: .14, vol: .28, type: 'sawtooth' }); },
  phew: ({ hiss, tone }) => { hiss(3500, 700, .22, { vol: .3 }); tone(700, 1000, .1, { vol: .16, type: 'sine' }); },
  boom: ({ tone, hiss }) => { hiss(900, 60, .8, { vol: 1, q: .5, type: 'lowpass' }); tone(160, 35, .7, { vol: .7, type: 'sine' }); },
  pick: ({ tone }, n = 0) => tone(NOTE[n], NOTE[n] * 1.2, .07, { vol: .32, type: 'sine' }),
  step: ({ tone, hiss }, n = 0) => { if (!n) return tone(170, 120, .09, { vol: .25 }); tone(NOTE[5], NOTE[5], .07, { vol: .16 }); if (n > 50) tone(NOTE[5] * 1.5, NOTE[5] * 1.5, .12, { at: .05, vol: .14 }); hiss(6000, 7000, .03, { vol: .12 }); },
  lamp: ({ tone }, n = 0) => tone(330 + 40 * n, 330 + 40 * n, .04, { vol: .1, type: 'sine' }), // n: which lamp
  bonk: ({ tone, hiss }) => { tone(260, 70, .28, { vol: .5 }); hiss(900, 200, .12, { vol: .4 }); },
  fizz: ({ hiss, tone }, n = 0) => { hiss(3000 + 4000 * n, 5000 + 4000 * n, .07, { vol: .3 }); tone(300 + 500 * n, 360 + 560 * n, .05, { vol: .14, type: 'sine' }); }, // n: 0 to 1, how full
  burst: ({ hiss, tone }) => { tone(900, 90, .12, { vol: .5 }); hiss(6000, 900, .9, { vol: .8, q: .6 }); },
  win: ({ tone }) => [0, 2, 3, 5].forEach((n, i) => { tone(NOTE[n], NOTE[n], i === 3 ? .45 : .13, { at: i * .11, vol: .3 }); tone(NOTE[n] / 2, NOTE[n] / 2, i === 3 ? .45 : .13, { at: i * .11, vol: .14, type: 'square' }); }),
  lose: ({ tone }) => [392, 370, 349].forEach((f, i) => tone(f, i === 2 ? 250 : f * .97, i === 2 ? .5 : .16, { at: i * .18, vol: .2, type: 'sawtooth' })),
  tie: ({ tone }) => { tone(523, 523, .12, { vol: .24 }); tone(523, 523, .2, { at: .15, vol: .24 }); },
};
// to: where the sound goes, the speaker unless told otherwise.
export function render(ac, name, n, to = ac.destination) {
  const out = ac.createDynamicsCompressor(), g = ac.createGain(); g.gain.value = 1.5; out.connect(g).connect(to);
  SOUNDS[name](kit(ac, out), n); if (to === ac.destination) setTimeout(() => g.disconnect(), 2500); // a recording can be paused for longer than that
}

let ac = null, on = true, hushed = false, last = -1e9, next = null;
let shaky = true;
export const buzzOn = yes => { shaky = yes; };
export const buzz = p => { if (shaky) navigator.vibrate?.(p); };
export const soundOn = yes => { on = yes; };
export async function wakeSound() { ac ||= new (window.AudioContext || window.webkitAudioContext)(); if (ac.state !== 'running') await ac.resume?.().catch(() => {}); }
// A piece of music from a file. start() plays it and says how many seconds until it's heard.
export async function song(url) {
  const r = await fetch(url); if (!r.ok) throw new Error('no music'); await wakeSound(); const b = await ac.decodeAudioData(await r.arrayBuffer()), s = ac.createBufferSource(), g = ac.createGain(); s.buffer = b; s.connect(g).connect(ac.destination);
  return { start() { s.start(); return Math.min(.3, ac.outputLatency || ac.baseLatency || 0); }, stop() { g.gain.setTargetAtTime(0, ac.currentTime, .06); try { s.stop(ac.currentTime + .4); } catch {} } };
}
export const hush = yes => { hushed = yes; }; // while recording, so our own sounds don't end up in it
export function play(name, n) {
  if (!on || !ac || hushed || document.hidden) return;
  if (ac.state !== 'running') return void ac.resume?.().catch(() => {});
  last = performance.now();
  render(ac, name, n);
}
// The music for Disco Moves: kick, clap, hats, a bouncing bass and a little tune. Every beat is `beat` ms. Gives back a way to stop it.
export function groove(beat, beats) {
  if (!on || !ac || hushed || ac.state !== 'running') return () => {};
  const out = ac.createDynamicsCompressor(), g = ac.createGain(), b = beat / 1000, t0 = ac.currentTime - Math.min(.3, ac.outputLatency || ac.baseLatency || 0); out.connect(g).connect(ac.destination);
  const ROOT = [110, 87.3, 130.8, 98], TUNE = [[0, 7, 12], [0, 4, 9], [4, 7, 12], [2, 7, 11]]; let k = 0;
  const next = () => {
    const { tone, hiss } = kit(ac, out);
    for (; k < beats && t0 + k * b < ac.currentTime + .7; k++) {
      const at = Math.max(0, t0 + k * b - ac.currentTime - .005), r = ROOT[(k >> 2) % 4], n = TUNE[(k >> 2) % 4], o = { type: 'triangle' };
      tone(150, 46, .16, { at, vol: .7, type: 'sine' }); hiss(8500, 8000, .05, { at: at + b / 2, vol: .3 });
      if (k % 2) hiss(1900, 1500, .1, { at, vol: .5 });
      tone(r * 2, r * 2, b * .4, { ...o, at, vol: .22 }); tone(r * 4, r * 4, b * .4, { ...o, at: at + b / 2, vol: .2 });
      if (k >= 4) { const f = 440 * 2 ** (n[k % 3] / 12); tone(f, f, b * .35, { ...o, at: at + b / 2, vol: .09 }); if (k % 4 === 3) tone(f * 1.5, f * 1.5, b * .2, { ...o, at: at + b * .75, vol: .07 }); }
    }
  };
  next(); const timer = setInterval(next, 200);
  return () => { clearInterval(timer); g.gain.setTargetAtTime(0, ac.currentTime, .05); setTimeout(() => g.disconnect(), 400); };
}
// Plays only if nothing more telling does at the same moment. A plain tap gives way to everything.
export function soft(name) {
  if (next) { if (name !== 'tap') next = name; return; }
  next = name; setTimeout(() => { const n = next; next = null; if (performance.now() - last > 120) play(n); }, 25);
}
// Every button ticks, typing clicks, and sliders hum up and down.
export function soundEverywhere() {
  let at = 0; const often = ms => { const now = performance.now(); if (now - at < ms) return false; at = now; return true; };
  addEventListener('click', e => { if (e.isTrusted && e.target.closest?.('button, a')) soft('tap'); });
  addEventListener('input', e => {
    const t = e.target; if (t.type === 'file' || !often(t.type === 'range' ? 45 : 30)) return;
    if (t.type === 'range') play('slide', (t.value - t.min) / (t.max - t.min)); else play(e.inputType?.startsWith('delete') ? 'erase' : 'key');
  }, true);
}
