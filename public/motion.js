// Turns raw motion readings into "jolts" (one snap of the wrist) and "shakes" (three quick jolts).
export class Shaker {
  constructor({ jolt = () => {}, shake = () => {} } = {}) {
    this.onJolt = jolt; this.onShake = shake; this.force = 12; // m/s²; Settings can change it
    this.g = null; this.dir = null; this.last = -1e9; this.run = []; this.quiet = -1e9;
  }
  reading(a, withGravity, now) {
    let v = a && a.x != null ? [a.x, a.y, a.z] : null;
    if (!v) {
      if (!withGravity || withGravity.x == null) return;
      const r = [withGravity.x, withGravity.y, withGravity.z];
      this.g = this.g ? this.g.map((k, i) => k * .9 + r[i] * .1) : r;
      v = r.map((k, i) => k - this.g[i]);
    }
    if (Math.hypot(...v) < this.force) return;
    const since = now - this.last;
    const turned = !this.dir || v[0] * this.dir[0] + v[1] * this.dir[1] + v[2] * this.dir[2] < 0;
    if (since < 90 || (!turned && since < 250)) return;
    this.dir = v; this.hit(now);
  }
  hit(now) {
    this.last = now;
    this.onJolt(now);
    this.run = this.run.filter(t => now - t < 1000); this.run.push(now);
    if (this.run.length >= 3 && now - this.quiet > 1200) { this.run = []; this.quiet = now; this.onShake(now); }
  }
}
