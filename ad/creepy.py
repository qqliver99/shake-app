# The sound for creepy.html: a test tone that goes sour. python creepy.py model.onnx voices.bin out.wav
import sys, re, json, os, numpy as np, soundfile as sf
from scipy.signal import butter, sosfilt, resample_poly
from kokoro_onnx import Kokoro
R = 48000; T = 43; N = T * R; t = np.arange(N) / R; rng = np.random.default_rng(19); out = np.zeros(N)
GLITCH = json.loads(re.search(r'const GLITCH = (.*);', open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'creepy.html')).read()).group(1))
curve = lambda *p: np.interp(t, [a for a, _ in p], [b for _, b in p])
filt = lambda x, lo, hi: sosfilt(butter(2, [lo, hi], 'band', fs=R, output='sos'), x)
def add(at, s, vol=1.): i = int(at * R); s = s[:max(0, N - i)]; out[i:i + len(s)] += s * vol
def note(f, d, k=5.): x = np.arange(int(d * R)) / R; return (np.sin(2 * np.pi * f * x) + .3 * np.sin(4 * np.pi * f * x)) * np.exp(-x * k) * np.minimum(1, x * 200)
# the test tone: steady, then it sags and wobbles
pitch = curve((0, 440), (7, 440), (11, 436), (15, 400), (19, 170), (19.5, 60), (38.4, 60), (38.41, 440), (41.3, 440), (41.9, 120)) * (1 + curve((0, 0), (7, .001), (19, .05), (38.4, .05), (38.41, 0)) * np.sin(2 * np.pi * 3.1 * t))
out += np.sin(2 * np.pi * np.cumsum(pitch) / R) * curve((0, 0), (.9, 0), (.95, .1), (12, .1), (19.4, .16), (19.6, 0), (38.4, 0), (38.42, .1), (41.85, .1), (41.95, 0))
# tape hiss and mains hum
out += filt(rng.normal(size=N), 1500, 7000) * curve((0, .02), (18, .035), (36.15, .04), (36.2, .003), (38.4, .003), (38.41, .02), (42, .02), (42.2, 0)); out += np.sin(2 * np.pi * 50 * t) * curve((0, .015), (19, .05), (36.15, .05), (36.2, 0), (38.4, 0), (38.41, .015), (42, .015), (42.1, 0))
# a drone that never quite agrees with itself
dr = curve((0, 0), (9, 0), (19, .10), (29, .17), (35.9, .30), (36.2, 0), (T, 0))
for f, a in ((41, 1), (43.6, .8), (61.7, .5), (65.3, .5), (87.1, .28), (92.4, .25)): out += dr * a * .5 * np.sin(2 * np.pi * f * t + 2.2 * np.sin(2 * np.pi * .13 * t + f))
for f in (740, 784, 831, 1109, 1175): out += curve((0, 0), (30, 0), (35.8, .022), (36.2, 0), (T, 0)) * np.sin(2 * np.pi * np.cumsum(f * (1 + curve((0, 0), (30, 0), (36.2, .35), (T, 0)))) / R + f) # rising strings
for a, d, v in GLITCH: # crackle
    n = int(d * R); gate = np.repeat(rng.random(n // 1200 + 1) < .6, 1200)[:n]; x = np.arange(n) / R; add(a, (filt(rng.normal(size=n), 700, 6000) * .5 + np.sign(np.sin(2 * np.pi * 95 * x * (1 + 2 * rng.random()))) * .12) * gate, .42 * v)
for i, f in enumerate((523, 659, 784, 1047)): add(.05 + i * .16, note(f, .8), .17) # hello!
beats = 20.6
while beats < 35.8: # a heart, getting quicker
    for d, v in ((0, .55), (.22, .36)): x = np.arange(int(.25 * R)) / R; add(beats + d, np.sin(2 * np.pi * (48 * x + 2.2 * (1 - np.exp(-x * 40)))) * np.exp(-x * 16), v)
    beats += np.interp(beats, [20, 29, 35], [1.5, .85, .5])
for i, at in enumerate((22.4, 23.7, 25.0, 26.1, 27.0, 27.8)): add(at, note(880 * 2 ** (i / 12), .5, 8), .16)
for i in range(18): add(29.5 + i * .11 + (.5 if i > 8 else 0), filt(rng.normal(size=int(.05 * R)), 2500, 6500) * np.linspace(1, 0, int(.05 * R)), .22) # something rattles
for i, f in enumerate((1047, 784, 659, 523)): add(31.6 + i * .42, note(f * .47, 2.2, 1.6), .13) # the hello, backwards and too slow
say = Kokoro(sys.argv[1], sys.argv[2])
for at, words, slow, vol in ((2.6, 'Please stand by.', 1, .5), (12.75, 'Please stand still.', 1.22, .55), (15.1, 'Do not shake your phone.', 1.35, .6), (17.35, 'It can feel you shaking.', 1.5, .62), (27.75, 'Behind you.', 1.6, .6), (36.75, 'Now you’re theirs.', 1.45, .5), (39.0, 'Please stand by.', 1, .5)):
    a, r = say.create(words, voice='am_michael', speed=.92 * min(slow, 1.35), lang='en-us'); a = resample_poly(a, int(R / 100 * slow), r // 100); a = a / np.abs(a).max()
    a = filt(a, 250, 3600) if slow < 1.4 else a # an old speaker, until it is too close for that
    if slow > 1: a[:] = a + .5 * np.interp(np.arange(len(a)) * .94, np.arange(len(a)), a)
    print(words, at, round(at + len(a) / R, 2)); add(at, a / np.abs(a).max(), vol)
x = np.arange(int(.5 * R)) / R; add(41.9, np.sin(2 * np.pi * (900 * x - 850 * x ** 2)) * np.exp(-x * 14), .25)
out = np.tanh(out * 1.1); out *= .88 / np.abs(out).max(); sf.write(sys.argv[3], out, R)
