# The music for the 7.0 ad, made from scratch: sunny strumming, a whistled hook of five quick notes and two long ones, and a guitar twang. python tune.py out.wav (needs numpy, scipy, soundfile)
import sys, numpy as np, soundfile as sf
from scipy.signal import lfilter, butter
R = 48000; LEN = 24.5; N = int(LEN * R); rng = np.random.default_rng(7); out = np.zeros((N + 3 * R, 2))
GO, BEAT, TWANG = 3.52, .4925, 19.28  # the band starts at GO; 32 beats later comes the twang. seven.html uses the same numbers
FLIPS = [2.0425, 4.2588, 5.49, 6.475, 7.46, 8.1988, 8.9375, 9.6763, 10.4150, 11.4, 12.1388, 12.8775, 13.6163, 14.1088, 14.8475, 15.5863, 17.0638, 18.5413]  # five becomes two
hz = lambda m: 440 * 2 ** ((m - 69) / 12); at = lambda b: GO + b * BEAT; T = lambda d: np.arange(int(d * R)) / R
def add(t, s, vol, pan=0.):
    i = int(t * R)
    if i < 0: s, i = s[-i:], 0
    s = s[:len(out) - i]; out[i:i + len(s), 0] += s * vol * np.sqrt(.5 * (1 - pan)) * 1.414; out[i:i + len(s), 1] += s * vol * np.sqrt(.5 * (1 + pan)) * 1.414
def string(f, d, bright=.5, hold=.996):
    n = int(R / f); k = (R / (n + .5)) / f; m = int(d * R / k) + 8; x = lfilter([bright], [1, bright - 1], rng.uniform(-1, 1, n)); src = np.zeros(m); src[:n] = x - x.mean()
    a = np.zeros(n + 2); a[0], a[n], a[n + 1] = 1, -hold / 2, -hold / 2; y = lfilter([1], a, src)  # a plucked string, then nudged exactly in tune
    return np.interp(np.arange(int(d * R)) / k, np.arange(m), y) * np.minimum(1, np.arange(int(d * R))[::-1] / 900)
def whistle(m, d):
    t = T(d + .12); bend = -.6 * np.exp(-t * 45); vib = .16 * np.sin(2 * np.pi * 5.6 * t) * np.clip((t - .16) * 5, 0, 1); ph = 2 * np.pi * np.cumsum(hz(m + bend + vib)) / R
    env = np.clip(t / .025, 0, 1) * np.clip((d + .12 - t) / .11, 0, 1); b, a = butter(2, [hz(m) * .9, hz(m) * 1.15], 'band', fs=R); return (np.sin(ph) + .1 * np.sin(2 * ph) + .25 * lfilter(b, a, rng.normal(size=len(t)))) * env
def bell(m, d=1.): t = T(d); return (np.sin(2 * np.pi * hz(m) * t) + .3 * np.sin(2 * np.pi * hz(m) * 4 * t) * np.exp(-t * 16)) * np.exp(-t * 5) * np.clip(t / .002, 0, 1)
def noise(d, lo, hi, fall): t = T(d); b, a = butter(2, [lo, hi], 'band', fs=R); return lfilter(b, a, rng.normal(size=len(t))) * np.exp(-t * fall)
def kick(): t = T(.24); return np.sin(2 * np.pi * (50 * t + 4.5 * (1 - np.exp(-t * 32)))) * np.exp(-t * 15)
def snare(): t = T(.18); return .55 * np.sin(2 * np.pi * 190 * t) * np.exp(-t * 30) + noise(.18, 1500, 8000, 24)
def clap():
    c = np.zeros(int(.16 * R))
    for d in (0, .011, .023): i, n = int(d * R), noise(.1, 900, 3800, 50); c[i:i + len(n)] += n
    return c
def strum(t, notes, vol, up=False, d=.9):
    for i, m in enumerate(notes[::-1] if up else notes): add(t + i * .009, string(hz(m), d, .55, .993), vol * (.8 if up else 1), -.35); add(t + i * .009 + .012, string(hz(m), d, .4, .993), vol * .6, .4)
C = {'D': (38, [50, 57, 62, 66, 69]), 'G': (43, [50, 55, 59, 62, 67]), 'A': (45, [52, 57, 61, 64, 69]), 'Bm': (47, [54, 59, 62, 66, 71]), 'Em': (40, [52, 55, 59, 64, 67]), 'F#m': (42, [54, 57, 61, 66, 69])}
# before the band: a lazy picked line while the seaplane lands, and a run up into the song
for i, (b, m) in enumerate([(-7, 50), (-6.5, 57), (-6, 62), (-5.5, 66), (-5, 69), (-4.5, 66), (-4, 55), (-3.5, 62), (-3, 67), (-2.5, 71), (-2, 57), (-1.5, 61), (-1, 64), (-.5, 69)]): add(at(b), string(hz(m), 1.5, .5, .996), .34, -.2 + .03 * i)
for b, m, d in [(-5, 78, 1.3), (-3.5, 76, .4), (-3, 74, 1.4), (-1, 76, .4), (-.5, 73, .4)]: add(at(b), whistle(m, d * BEAT), .15, .15)
for i in range(4): add(at(-1 + i * .25), snare(), .1 + .05 * i, .05)
BARS = ['D', 'F#m', 'G', 'A', 'Bm', 'G', 'Em', 'A']
for bar, name in enumerate(BARS):
    root, notes = C[name]; b0 = bar * 4; add(at(b0), noise(1.1, 5000, 14000, 5), .17 if bar % 4 == 0 else 0, .3)
    for b, up, v in [(0, 0, .17), (1, 0, .13), (1.5, 1, .12), (2.5, 1, .13), (3, 0, .14), (3.5, 1, .12)]: strum(at(b0 + b), notes, v, up)
    low = root if root < 45 else root - 12
    for b, m in [(0, low), (1.5, low), (2, low + 7), (3, low + 12), (3.5, low + 7)]: add(at(b0 + b), string(hz(m), .55, .16, .996), .85)
    for b in (0, 1.5, 2): add(at(b0 + b), kick(), .62)
    for b in (1, 3): add(at(b0 + b), snare(), .25, .05); add(at(b0 + b), clap(), .3, -.15)
    for h in range(8): add(at(b0 + h / 2), noise(.05, 7000, 15000, 70), .13 if h % 2 else .08, .35)
# the hook: five, then two
HOOK = [(0, [74, 76, 78, 81, 78], [(83, 78), (81, 78)]), (8, [79, 78, 76, 74, 76], [(78, 74), (76, 73)]), (16, [78, 81, 83, 86, 83], [(81, 78), (83, 79)]), (24, [79, 81, 83, 81, 79], [(81, 76), (85, 81)])]  # the long ones have a second voice under them
for b0, five, two in HOOK:
    for i, m in enumerate(five): add(at(b0 + i / 2), whistle(m, .42 * BEAT), .2, .1); add(at(b0 + i / 2), bell(m + 12, .4), .045, .4)
    for b, (m, under) in zip((3, 5), two): add(at(b0 + b), whistle(m, 1.7 * BEAT), .21, .1); add(at(b0 + b), bell(m + 12), .06, .4); add(at(b0 + b), whistle(under, 1.7 * BEAT), .09, -.3)
for f in FLIPS: add(f, bell(88, .5), .11, -.3); add(f + .06, bell(93, .6), .1, .3)
for i in range(8): add(at(30 + i / 4), snare(), .07 + .025 * i, .05)
band = out.copy(); gate = np.ones(len(out)); k = int((TWANG - .02) * R); gate[k:k + int(.03 * R)] = np.linspace(1, 0, int(.03 * R)); gate[k + int(.03 * R):] = 0; out = band * gate[:, None]
# the twang: one fat string, scooped up to its note and shaken with the whammy bar, over a soft chord
def twang(m, d, vib):
    t = T(d); semi = -2.2 * np.exp(-t * 20) + vib * np.sin(2 * np.pi * 5.2 * t) * np.clip((t - .12) * 4, 0, 1) * np.exp(-t * .55); pos = np.cumsum(2 ** (semi / 12)); y = string(hz(m), d * 1.1, .92, .9985); y = np.interp(pos, np.arange(len(y)), y)
    b, a = butter(2, [90, 5200], 'band', fs=R); y = lfilter(b, a, y); return np.tanh(y / np.abs(y).max() * 2.1) * np.exp(-t * .45) * np.clip((d - t) / .5, 0, 1)
add(TWANG, twang(50, 4.9, .42), 1.25, -.08); add(TWANG + .004, twang(38, 4.9, .42), .6, .1); add(TWANG, noise(.02, 1800, 6000, 200), .5)
for i, m in enumerate([57, 62, 66, 69, 74]): add(TWANG + .05 + i * .022, string(hz(m), 4., .45, .9982), .13, -.4 + i * .2)
add(TWANG + .8, bell(81, 1.2), .12, -.2); add(TWANG + .87, bell(86, 1.4), .12, .2)              # Update 7.0!
for i, m in enumerate([86, 90, 93]): add(TWANG + 1.37 + i * .07, bell(m, 1.3), .1, -.2 + i * .2)  # Try our stickers now!
wet = np.zeros_like(out)
for d, g in ((.029, .17), (.043, .14), (.067, .11), (.103, .08)): k = int(d * R); wet[k:] += out[:-k][:, ::-1] * g
mix = lfilter(*butter(1, 35, 'high', fs=R), out + wet, axis=0)[:N]; mix[-int(.5 * R):] *= np.linspace(1, 0, int(.5 * R))[:, None]; mix *= .62 / np.percentile(np.abs(mix), 99.9); mix = np.tanh(mix); mix *= .8 / np.abs(mix).max(); sf.write(sys.argv[1], mix, R)
