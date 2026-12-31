# An original little tune (plucked strings, bells, soft clicks), mixed with the voice and the app's sounds. python mix.py voicefolder sounds.wav out.wav
import sys, numpy as np, soundfile as sf
from scipy.signal import resample_poly, lfilter, butter
from voice import LINES
R = 48000; N = int(33.2 * R); rng = np.random.default_rng(4); L = np.zeros(N); Rt = np.zeros(N); B = 60 / 112
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
def add(at, s, vol, pan=0.):
    i = int(at * R); s = s[:max(0, N - i)]; L[i:i + len(s)] += s * vol * (1 - max(0, pan)); Rt[i:i + len(s)] += s * vol * (1 + min(0, pan))
def pluck(m, dur=1.1, soft=.5):
    n = int(R / hz(m)); b = np.zeros(n + 1); x = rng.uniform(-1, 1, n); b[:n] = lfilter([1 - soft], [1, -soft], x); src = np.zeros(int(dur * R)); src[:n] = b[:n] - b[:n].mean()
    a = np.zeros(n + 2); a[0] = 1; a[n] = -.4975; a[n + 1] = -.4975; y = lfilter([1], a, src); return y * np.exp(-np.arange(len(y)) / R * 1.6) * np.minimum(1, np.arange(len(y))[::-1] / 2000)
def bell(m, dur=1.2):
    t = np.arange(int(dur * R)) / R; return (np.sin(2 * np.pi * hz(m) * t) + .35 * np.sin(2 * np.pi * hz(m) * 4 * t) * np.exp(-t * 14)) * np.exp(-t * 4.2)
def snap():
    t = np.arange(int(.09 * R)) / R; b, a = butter(2, [1400, 5200], 'band', fs=R); return lfilter(b, a, rng.normal(size=len(t))) * np.exp(-t * 62)
def thump():
    t = np.arange(int(.22 * R)) / R; return np.sin(2 * np.pi * (62 * t + 5 * (1 - np.exp(-t * 30)))) * np.exp(-t * 17)
CH = [(48, [60, 64, 67, 72]), (43, [59, 62, 67, 71]), (45, [60, 64, 69, 72]), (41, [60, 65, 69, 72])]  # C G Am F
TUNE = [(0, 79), (1.5, 76), (2, 79), (3, 84), (4, 83), (5.5, 79), (6.5, 74), (8, 76), (9.5, 72), (10, 76), (11, 81), (12, 79), (13.5, 77), (14.5, 72)]
end = 30.6; bar = 0
while bar * 4 * B < end - .2:
    root, notes = CH[bar % 4]; t0 = bar * 4 * B
    for k, (b, d) in enumerate([(0, 0), (1, 1), (1.5, 2), (2, 1), (2.5, 3), (3, 2), (3.5, 1)]):
        if t0 + b * B < end: add(t0 + b * B + rng.uniform(0, .006), pluck(notes[d]), .30 if k else .36, -.25)
    if bar >= 1:
        for b in (0, 2.5):
            if t0 + b * B < end: add(t0 + b * B, pluck(root - 0, 1.3, .8), .5, 0)
    if bar >= 2:
        for b in (1, 3):
            if t0 + b * B < end: add(t0 + b * B, snap(), .30, .2)
        for b in (0, 2):
            if t0 + b * B < end: add(t0 + b * B, thump(), .34)
    bar += 1
for start in (4, 12):
    for b, m in TUNE:
        t = (start * 4 + b) * B
        if t < end: add(t, bell(m), .085, .3)
for i, m in enumerate((48, 60, 64, 67, 72, 76)): add(31.0 + i * .035, pluck(m, 2.1, .6), .34)  # the last chord
music = np.stack([L, Rt], 1); wet = np.zeros_like(music)
for d, g in ((.031, .22), (.047, .17), (.071, .12)): k = int(d * R); wet[k:] += music[:-k] * g
music += wet
voice = np.zeros(N)
for i, (at, _) in enumerate(LINES):
    a, r = sf.read(f'{sys.argv[1]}/l{i}.wav'); a = resample_poly(a, R, r); a = a / np.abs(a).max() * .8; k = int(at * R); a = a[:N - k]; voice[k:k + len(a)] += a
fx, _ = sf.read(sys.argv[2]); fx = np.pad(fx, (0, max(0, N - len(fx))))[:N]
level = lfilter(*butter(1, 3, fs=R), np.abs(voice)); duck = 1 - .5 * np.clip(level / .06, 0, 1)
b, a = butter(1, 90, 'high', fs=R); voice = lfilter(b, a, voice)
out = music * duck[:, None] * .62 + voice[:, None] * .95 + fx[:, None] * .42 * (1 - .35 * np.clip(level / .06, 0, 1))[:, None]
out[-int(.5 * R):] *= np.linspace(1, 0, int(.5 * R))[:, None]; out = np.tanh(out * 1.05) ; out *= .92 / np.abs(out).max(); sf.write(sys.argv[3], out, R)
rms = lambda x: round(20 * np.log10(np.sqrt((x ** 2).mean()) + 1e-9), 1); print('voice', rms(voice[voice != 0]), 'music under it', rms((music * duck[:, None] * .62)[level > .03]), 'peak', np.abs(out).max())
