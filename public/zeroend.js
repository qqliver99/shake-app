// The end of a video made on SHAKE ZERO!!: everything that was cool in 2010. zero/ending.cjs makes its pictures, and the same clip as a file for that app.
export const ZERO_END = 2600, LOOP = 24, DRIFT = 24, CELL = 340, ACROSS = 7; // the icon: once around, then slowly from one side to the other
const load = s => { const i = new Image(); i.src = s; return i.decode().then(() => i); }; let art = null;
export const zeroArt = () => art ??= Promise.all([load('/zero-icon.webp'), load('/zero-words.webp')]).catch(e => { art = null; throw e; });
const clamp = x => Math.max(0, Math.min(1, x)), out = x => 1 - (1 - clamp(x)) ** 3, LAND = 940;
export function zeroEnd(c, w, h, ms, [icon, words]) {
  const u = Math.min(w, h) / 100; c.save(); c.fillStyle = '#000'; c.fillRect(0, 0, w, h); c.translate(w / 2, h / 2); c.imageSmoothingQuality = 'high';
  // it buzzes in like a phone on a table, goes around with the notes, and lands on the last one
  const cell = (n, a) => { c.globalAlpha = a; c.drawImage(icon, n % ACROSS * CELL, Math.floor(n / ACROSS) * CELL, CELL, CELL, -41 * u, -53 * u, 82 * u, 82 * u); }, inn = out(ms / 260);
  c.save(); const jolt = ms < 420 ? Math.sin(ms / 7) * 1.1 * u * (ms % 200 < 150 ? 1 : .1) : 0, hit = ms > LAND ? Math.exp(-(ms - LAND) / 90) * .07 : 0; c.translate(jolt, -12 * u); c.scale(.25 + .75 * inn + hit, .25 + .75 * inn + hit); c.translate(0, 12 * u);
  if (ms < LAND) cell(Math.min(LOOP - 1, Math.floor(clamp((ms - 420) / (LAND - 420)) ** .9 * LOOP)), inn); else { const k = clamp((ms - LAND) / (ZERO_END - LAND)), at = (1 - (1 - k) ** 1.6) * (DRIFT - 1), n = Math.floor(at); cell(LOOP + n, 1); if (n < DRIFT - 1) cell(LOOP + n + 1, at - n); } c.restore();
  const row = (y, sy, sh, dw, a) => { c.globalAlpha = a; c.drawImage(words, 0, sy, 900, sh, -dw / 2, y, dw, dw * sh / 900); };
  row(-46 * u, 0, 90, 92 * u, clamp((ms - 180) / 250));
  const k = clamp((ms - LAND + 40) / 170); if (k > 0) {
    const big = 1 + (1 - out(k)) * 1.3; c.save(); c.translate(0, 27 * u); c.scale(big, big); row(-9 * u, 90, 270, 92 * u, k);
    const g = (ms - 1250) / 650; if (g > 0 && g < 1) { const x = (-60 + 120 * g) * u; c.beginPath(); c.moveTo(x, -9 * u); c.lineTo(x + 13 * u, -9 * u); c.lineTo(x + 6 * u, 9 * u); c.lineTo(x - 7 * u, 9 * u); c.clip(); row(-9 * u, 360, 180, 92 * u, .85); } c.restore();
  }
  // a lens flare, of course
  c.globalCompositeOperation = 'lighter'; const light = (x, y, r, color, a, sx = 1, sy = 1) => { if (a <= .01) return; c.save(); c.globalAlpha = a; c.translate(x, y); c.scale(sx, sy); const g = c.createRadialGradient(0, 0, 0, 0, 0, r); g.addColorStop(0, color); g.addColorStop(.25, color + '88'); g.addColorStop(1, color + '00'); c.fillStyle = g; c.fillRect(-r, -r, 2 * r, 2 * r); c.restore(); };
  const t = (ms - LAND) / 1000, f = t < 0 ? clamp(1 + t / .09) * .6 : Math.exp(-t * 2.6), x = (-17 + 30 * Math.max(0, t)) * u, y = -29 * u;
  light(x, y, 46 * u, '#5aa8ff', f, 1, .028); light(x, y, 15 * u, '#9fd0ff', f); light(x, y, 5 * u, '#ffffff', f); for (const [d, r, p, a] of [[.5, 4, '#4f8cff', .35], [1.15, 2.4, '#ffb340', .45], [1.5, 6.5, '#7a5cff', .22], [2, 3.5, '#35d0c0', .3]]) light(x * (1 - d * 1.3), y * (1 - d * .8), r * u, p, f * a);
  const s = Math.max(0, 1 - Math.abs(ms - 1900) / 260); light(41 * u, 20 * u, 9 * u, '#ffffff', s, 1, .07); light(41 * u, 20 * u, 9 * u, '#ffffff', s, .07, 1); light(41 * u, 20 * u, 3 * u, '#cfe6ff', s);
  const end = clamp((ms - ZERO_END + 180) / 170); c.globalCompositeOperation = 'source-over'; if (end > 0) { c.globalAlpha = end; c.fillStyle = '#000'; c.fillRect(-w / 2, -h / 2, w, h); } c.restore();
}
