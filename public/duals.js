// The five Duals. The server is the referee; phones only report their jolts.
export const GAMES = ['tug', 'draw', 'bomb', 'rps', 'disco'];
const TUG_WIN = 15, TUG_MS = 20000, BOMB_JOLTS = 3;
const BEATS = { rock: 'scissors', paper: 'rock', scissors: 'paper' };
const rand = (a, b) => a + Math.random() * (b - a);
// Disco Moves. A step this close to its beat is perfect or good, in ms.
export const PERFECT = 170, GOOD = 330, BEAT = 500;
// When each arrow lands, in ms; below zero means left. Every second beat at first, then quick left-rights mixed in.
// On quick ones the side always changes, because there's no time to bring the phone back.
export function danceSteps() {
  const out = []; let at = 4, dir = Math.random() < .5 ? -1 : 1, same = 0;
  const add = (gap, turn) => { if (turn || same >= 2) { dir = -dir; same = 0; } else same++; out.push(at * BEAT * dir); at += gap; };
  for (let i = 0; i < 8; i++) add(2, Math.random() < .5);
  for (let i = 0; i < 4; i++) { add(1, Math.random() < .5); add(2, true); }
  for (let i = 0; i < 3; i++) { add(1, Math.random() < .5); add(1, true); add(2, true); }
  return out;
}

// 7.4 Disco: the same dance for one person, so this phone is the referee and nobody else is needed.
export class Solo {
  constructor(tell, { countdown = 3000 } = {}) { this.tell = tell; this.countdown = countdown; }
  after(ms, fn) { clearTimeout(this.timer); this.timer = setTimeout(fn, ms); }
  round() { this.phase = 'count'; this.tell({ ev: 'count', game: 'solo', ms: this.countdown, score: [0, 0] }); this.after(this.countdown, () => this.play()); }
  play() {
    this.phase = 'play'; this.steps = danceSteps(); this.points = 0; this.did = new Set(); this.tell({ ev: 'play', steps: this.steps, beat: BEAT });
    this.after(Math.abs(this.steps.at(-1)) + 3000, () => this.over());
  }
  input(m) {
    if (this.phase === 'over') return this.round();
    if (this.phase !== 'play' || !(m.step in this.steps) || this.did.has(m.step)) return;
    this.did.add(m.step); this.points += m.pts; this.tell({ ev: 'points', points: [this.points] });
    if (this.did.size === this.steps.length) this.after(900, () => this.over());
  }
  over() { this.phase = 'over'; this.tell({ ev: 'over', points: [this.points] }); }
  end() { clearTimeout(this.timer); this.phase = 'gone'; }
}

export class Dual {
  constructor(game, a, b, { countdown = 3000, onEnd = () => {} } = {}) {
    this.game = game; this.p = [a, b]; this.score = [0, 0];
    this.countdown = countdown; this.onEnd = onEnd; this.timers = new Set();
    a.dual = b.dual = this;
    this.round();
  }
  each(fn) { this.p.forEach((c, i) => c.send({ t: 'dual', game: this.game, ...fn(i) })); }
  after(ms, fn) {
    const t = setTimeout(() => { this.timers.delete(t); fn(); }, ms);
    this.timers.add(t);
  }
  clear() { this.timers.forEach(clearTimeout); this.timers.clear(); }

  round() {
    this.clear();
    this.phase = 'count'; this.again = new Set(); this.last = [0, 0];
    this.each(i => ({ ev: 'count', ms: this.countdown, foe: this.p[1 - i].card(), score: this.scoreFor(i) }));
    this.after(this.countdown, () => this.play());
  }
  scoreFor(i) { return [this.score[i], this.score[1 - i]]; }

  play() {
    this.phase = 'play';
    if (this.game === 'tug') {
      this.pos = 0; // positive = player 0 is winning
      this.each(() => ({ ev: 'play', ms: TUG_MS }));
      this.after(TUG_MS, () => this.over(this.pos > 0 ? 0 : this.pos < 0 ? 1 : -1));
    } else if (this.game === 'draw') {
      this.times = [null, null]; this.live = false;
      this.each(() => ({ ev: 'play' }));
      this.after(rand(2000, 6000), () => {
        this.live = true;
        this.each(() => ({ ev: 'go' }));
        this.after(3000, () => this.judgeDraw());
      });
    } else if (this.game === 'bomb') {
      this.holder = Math.random() < .5 ? 0 : 1; this.hits = 0;
      this.each(i => ({ ev: 'play', mine: this.holder === i }));
      this.after(rand(8000, 18000), () => this.over(1 - this.holder));
    } else if (this.game === 'disco') {
      this.steps = danceSteps(); this.points = [0, 0]; this.did = [new Set(), new Set()];
      this.each(() => ({ ev: 'play', steps: this.steps, beat: BEAT }));
      this.after(Math.abs(this.steps.at(-1)) + 3000, () => this.judgeDisco());
    } else {
      this.picks = [null, null];
      this.each(() => ({ ev: 'play', ms: 20000 }));
      this.after(20000, () => this.judgeRps());
    }
  }

  // One jolt of a phone, or a "ready for another round" shake.
  input(c, m) {
    const i = this.p.indexOf(c), now = Date.now();
    if (this.phase === 'over') {
      if (now - this.overAt < 1000) return;
      this.again.add(i);
      if (this.again.size === 2) this.round();
      else this.each(j => ({ ev: 'again', me: this.again.has(j) }));
      return;
    }
    if (this.phase !== 'play') return;
    if (this.game === 'disco') { // each phone times its own steps, so a slow connection doesn't matter
      const k = m.step, did = this.did[i]; if (!Number.isInteger(k) || k < 0 || k >= this.steps.length || did.has(k)) return;
      did.add(k); this.points[i] += m.pts === 100 || m.pts === 50 ? m.pts : 0;
      this.each(j => ({ ev: 'points', points: [this.points[j], this.points[1 - j]] }));
      if (this.did.every(d => d.size === this.steps.length)) this.after(900, () => this.judgeDisco());
      return;
    }
    if (now - this.last[i] < 80) return;
    this.last[i] = now;
    if (this.game === 'tug') {
      this.pos += i ? -1 : 1;
      this.each(j => ({ ev: 'pos', pos: (j ? -this.pos : this.pos) / TUG_WIN }));
      if (Math.abs(this.pos) >= TUG_WIN) this.over(this.pos > 0 ? 0 : 1);
    } else if (this.game === 'draw') {
      if (m.early || !this.live) return this.over(1 - i, { early: i });
      if (this.times[i] !== null) return;
      // Measured on the phone, so a slow connection doesn't cost you the round.
      this.times[i] = Math.min(3000, Math.max(80, Number(m.ms) || 3000));
      if (this.times.every(x => x !== null)) this.judgeDraw();
    } else if (this.game === 'bomb') {
      if (i !== this.holder || ++this.hits < BOMB_JOLTS) return;
      this.hits = 0; this.holder = 1 - i;
      this.each(j => ({ ev: 'pass', mine: this.holder === j }));
    } else {
      if (this.picks[i] || !Object.hasOwn(BEATS, m.pick)) return;
      this.picks[i] = m.pick;
      if (this.picks.every(Boolean)) this.judgeRps();
      else this.each(j => ({ ev: 'thrown', me: j === i }));
    }
  }
  judgeDraw() {
    const [a, b] = this.times.map(x => x ?? Infinity);
    this.over(a === b ? -1 : a < b ? 0 : 1, { times: this.times });
  }
  judgeRps() {
    const [a, b] = this.picks;
    this.over(a === b ? -1 : !b || BEATS[a] === b ? 0 : 1, { picks: this.picks });
  }
  judgeDisco() { const [a, b] = this.points; this.over(a === b ? -1 : a > b ? 0 : 1, { points: this.points }); }
  over(winner, x = {}) {
    this.clear();
    this.phase = 'over'; this.overAt = Date.now();
    if (winner >= 0) this.score[winner]++;
    this.each(i => ({
      ev: 'over', result: winner < 0 ? 'tie' : winner === i ? 'win' : 'lose', score: this.scoreFor(i),
      times: x.times && [x.times[i], x.times[1 - i]],
      points: x.points && [x.points[i], x.points[1 - i]],
      picks: x.picks && [x.picks[i], x.picks[1 - i]],
      early: x.early === undefined ? null : x.early === i ? 'me' : 'foe',
    }));
  }
  end(leaver) {
    this.clear();
    for (const c of this.p) { c.dual = null; if (c !== leaver) c.send({ t: 'dual', ev: 'left' }); }
    this.onEnd();
  }
}
