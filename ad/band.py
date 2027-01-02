# The instruments for the ads, made from tones and noise. add() puts a sound at a time; finish() adds the room and writes the file.
import os, numpy as np, soundfile as sf
from scipy.signal import lfilter, butter
R = 48000; LEN = float(os.environ.get('AD_LEN', 24.5)); N = int(LEN * R); rng = np.random.default_rng(7); out = np.zeros((N + 3 * R, 2))
hz = lambda m: 440 * 2 ** ((m - 69) / 12); T = lambda d: np.arange(int(d * R)) / R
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
# the twang: one fat string, scooped up to its note and shaken with the whammy bar, over a soft chord
def twang(m, d, vib, bend=None):
    t = T(d); semi = (-2.2 * np.exp(-t * 20) if bend is None else bend(t)) + vib * np.sin(2 * np.pi * 5.2 * t) * np.clip((t - .12) * 4, 0, 1) * np.exp(-t * .55); pos = np.cumsum(2 ** (semi / 12)); y = string(hz(m), d * 1.1, .92, .9985); y = np.interp(pos, np.arange(len(y)), y)
    b, a = butter(2, [90, 5200], 'band', fs=R); y = lfilter(b, a, y); return np.tanh(y / np.abs(y).max() * 2.1) * np.exp(-t * .45) * np.clip((d - t) / .5, 0, 1)
def stop(t): k = int((t - .02) * R); g = np.ones(len(out)); g[k:k + int(.03 * R)] = np.linspace(1, 0, int(.03 * R)); g[k + int(.03 * R):] = 0; out[:] = out * g[:, None]  # silence, all at once
def finish(name):
    wet = np.zeros_like(out)
    for d, g in ((.029, .17), (.043, .14), (.067, .11), (.103, .08)): k = int(d * R); wet[k:] += out[:-k][:, ::-1] * g
    mix = lfilter(*butter(1, 35, 'high', fs=R), out + wet, axis=0)[:N]; mix[-int(.5 * R):] *= np.linspace(1, 0, int(.5 * R))[:, None]; mix *= .62 / np.percentile(np.abs(mix), 99.9); mix = np.tanh(mix); mix *= .8 / np.abs(mix).max(); sf.write(name, mix, R)
