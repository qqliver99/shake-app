# The sound for shake.js: an original beat where the shaker is phones being shaken. python shake.py jingle.wav out.wav (instruments in band.py)
import os, sys; os.environ['AD_LEN'] = '32'
from band import *; from scipy.signal import resample_poly
B = .5
def sub(m, d): t = T(d); f = hz(m) * (1 + 1.2 * np.exp(-t * 45)); x = np.sin(2 * np.pi * np.cumsum(f) / R); return np.tanh(x * 2.2) * np.minimum(1, t / .004) * np.clip((d - t) / .05, 0, 1) * np.exp(-t * 1.6)
def pluck(m, d=.35, bright=2600): t = T(d); x = sum(np.sign(np.sin(2 * np.pi * hz(m) * k * t)) for k in (1, 1.006, .995)) / 3; b, a = butter(2, bright, fs=R); return lfilter(b, a, x) * np.exp(-t * 11) * np.minimum(1, t / .003)
def whoosh(t, d=.5, v=.5): n = T(d); b, a = butter(2, [500, 6000], 'band', fs=R); add(t, lfilter(b, a, rng.normal(size=len(n))) * np.sin(np.pi * n / d) ** 2, v * .3)
def rise(t, d, v): n = T(d); b, a = butter(1, 2500, 'high', fs=R); add(t, lfilter(b, a, rng.normal(size=len(n))) * (n / d) ** 3, v)
def rattle(t, v=.2, n=6, hzs=12.8):
    for i in range(n): add(t + i / hzs, noise(.06, 2600 + i % 2 * 1700, 8000, 55), v * (1 - i / n * .6), (-.55, .55)[i % 2]); add(t + i / hzs, noise(.03, 300, 1400, 90), v * .9 * (1 - i / n * .6), (-.4, .4)[i % 2])
def boom(t, v=1.): add(t, kick(), 1.1 * v); add(t, sub(29, 1.1), .5 * v); add(t, noise(.8, 200, 8000, 6), .22 * v)
def tap(t): add(t, noise(.03, 1800, 7000, 130), .5); add(t, pluck(84, .1), .05)
BASS = [29, 29, 32, 27] # F F Ab Eb, a bar each
RIFF = [(0, 65), (.75, 68), (1.5, 65), (2.25, 72), (3, 70), (3.5, 68)]
def groove(a, b, full=True):
    for n in range(round((b - a) / B)):
        t = a + n * B; bar = int((t - 6) / 2) % 4; root = BASS[bar]; beat = n % 4
        if full: add(t, kick(), .85); add(t, sub(root + 12 if beat == 3 else root, .42), .42)
        elif beat in (0, 2): add(t, sub(root, .7), .36); add(t, kick(), .5)
        if beat % 2: add(t, clap(), .55 if full else .25, .05)
        for i in range(4): add(t + i * B / 4, noise(.045, 3200 + i % 2 * 1500, 9000, 60), (.07, .035, .11, .045)[i] * (1 if full else .6), (-.4, .4)[i % 2])
    for n in range(round((b - a) / 2 + .49)):
        for at, m in RIFF:
            t = a + n * 2 + at * B
            if t < b: add(t, pluck(m, .4, 3200 if full else 1500), .10 if full else .07, .25); add(t, pluck(m - 12, .4, 1800), .07, -.25)
# before: small, quiet, ordinary
for t in (.5, 1.5, 2.5): tap(t); add(t, sub(29, .8), .22)
for i in range(7): add(1.55 + i * .07, noise(.02, 2500, 6000, 150), .10)
add(3.75, noise(.1, 200, 2500, 50), .3); add(4, sub(29, 1.2), .16); rattle(5.3, .22, 8, 18); rise(5.1, .86, .22)
# the drop: each beat of the picture is a real shake
boom(6); groove(6, 10)
for n in range(8): rattle(6 + n * .5, .13, 5)
rise(9.3, .7, .12); groove(10, 14, False); whoosh(10.3, .6, .4); whoosh(11.2, .6, .5); add(11.78, kick(), .6); add(11.78, noise(.12, 900, 6000, 40), .22); whoosh(12.3, .4, .5); add(12.7, bell(77, .6), .12)
groove(14, 15.5, False); [rattle(t, .24, 6) for t in (14.5, 15, 15.5)]; rise(15.2, .74, .14); whoosh(15.84, .36, 1.1); boom(16.12, .9); add(16.12, bell(77, 1.4), .17, .2); add(16.24, bell(84, 1.6), .17, .2); add(16.22, noise(.16, 1500, 9000, 22), .16); whoosh(16.35, .5, .5); add(16.92, sub(32, .8), .25); add(16.92, bell(89, .8), .08); rise(17.3, .7, .14)
boom(18, .7); groove(18, 22.5)
for t in (18.25, 18.75, 19.75, 20.25): rattle(t, .16, 5)
add(18.8, bell(77, .7), .12); add(18.9, bell(84, .7), .12); whoosh(20.9, .6, .5)
for i, m in enumerate((65, 68, 72, 77)): add(21.3 + i * .08, bell(m + 12, .6), .11)
# nothing but a hum, then everybody
add(22.5, sub(29, 1.3), .22); add(22.6, pluck(65, .5, 900), .06); boom(24, .95); rise(24.3, .68, .2); rattle(24.5, .14, 7, 15); boom(25, .8); groove(25, 28)
for n in range(6): rattle(25 + n * .5, .14, 5)
boom(26.5, .6)
finish('music.tmp.wav'); mix, _ = sf.read('music.tmp.wav'); os.remove('music.tmp.wav'); mix = np.pad(mix, ((0, max(0, N - len(mix))), (0, 0)))[:N]; mix[int(28 * R):] *= np.exp(-np.arange(N - int(28 * R)) / R * 9)[:, None]
j, r = sf.read(sys.argv[1]); j = resample_poly(j if j.ndim == 1 else j.mean(1), R, r); i = int(28 * R); j = j[:N - i]; mix /= np.abs(mix).max(); mix[i:i + len(j)] += (j / np.abs(j).max() * .7)[:, None]
mix = np.tanh(mix * 1.5); sf.write(sys.argv[2], mix * .9 / np.abs(mix).max(), R)
