# The sound for zero.js: voices, an original tune (instruments in band.py), and the app's own jingle at the end. python zero.py model.onnx voices.bin jingle.wav out.wav
import os, sys; os.environ['AD_LEN'] = '40'
from band import *; from scipy.signal import resample_poly; from kokoro_onnx import Kokoro
M = 'am_michael'; SAY = [(.35, '¡Hola!', 'ef_dora', 'es', .8, -.5), (.95, 'Bonjour !', 'ff_siwis', 'fr-fr', .8, .3), (1.6, 'Ciao!', 'im_nicola', 'it', .8, .5), (2.1, 'Olá!', 'pf_dora', 'pt-br', .8, 0), (2.65, 'Hey!', 'af_heart', 'en-us', .8, -.4),
  (3.5, 'All over the world, people have something to say.', M), (6.65, 'Now they can say it for free.', M), (9.5, 'Introducing Shake Zero.', M), (12.35, 'It works on anything.', M), (14.3, 'New phone.', M), (15.65, 'Old phone.', M), (17.1, 'Really, really old phone.', M),
  (20.45, 'Send messages. Photos. Videos. Sounds. And stickers.', M), (24.45, 'Get them, too. All free.', M), (26.85, 'No SIM card. No internet. No bill.', M), (30.5, 'Wherever you are in the world, just get together, and shake.', M), (34.75, 'Shake Zero. Free messages, for everyone.', M)]
B = .5; C = [(48, [60, 64, 67, 72]), (43, [59, 62, 67, 71]), (45, [60, 64, 69, 72]), (41, [60, 65, 69, 72])]; STOP = 37.5
TUNE = [(0, 76, 1), (1, 79, .5), (1.5, 76, .5), (2, 84, 1.4), (4, 83, 1), (5, 79, .5), (5.5, 74, 1.4), (8, 76, 1), (9, 81, .5), (9.5, 79, .5), (10, 76, 1.4), (12, 77, .5), (12.5, 79, .5), (13, 81, .5), (13.5, 79, .5), (14, 74, 1.4)]
for bar in range(int(STOP / 2) + 1): # two seconds each
    t = bar * 2; low, ch = C[bar % 4]
    if t + .01 > STOP: break
    hush = 8 <= t < 9 # room for the FREE
    for b in (0, 1, 1.5, 2.5, 3, 3.5):
        if t + b * B < STOP and not (hush and b < 2): strum(t + b * B, ch, .1 if t < 4 else .13, up=b % 1 == .5, d=.5)
    if t >= 4:
        for b in (0, 1.5, 2, 3.5):
            if t + b * B < STOP: add(t + b * B, string(hz(low - 12), .6, .25, .99), .32); add(t + b * B, kick(), .5)
        for b in (1, 3):
            if t + b * B < STOP: add(t + b * B, clap(), .32, .1)
        for b in range(8):
            if t + b * B / 2 < STOP: add(t + b * B / 2, noise(.05, 6000, 14000, 70), .10 if b % 2 else .06, .3)
for start, whist in ((12, 1), (20, 1), (28, 1)):
    for b, m, d in TUNE:
        if start + b * B < STOP: add(start + b * B, whistle(m, d * B * .9), .055, -.15); add(start + b * B, bell(m + 12, .8), .035, .35)
for i, m in enumerate((48, 60, 64, 67, 72)): add(STOP + i * .02, string(hz(m), 1.2, .5, .993), .16)
# noises for what happens
for i, t in enumerate((.35, .95, 1.6, 2.1, 2.65, 3.9, 4.5, 5.1, 5.6)): add(t, bell((72, 76, 79, 84, 88)[i % 5], .35), .16, (-.5, .4, .5, 0, -.4)[i % 5])
def whoosh(t, d=.5, v=.5): n = T(d); b, a = butter(2, [500, 5000], 'band', fs=R); add(t, lfilter(b, a, rng.normal(size=len(n))) * np.sin(np.pi * n / d) ** 2, v * .3)
def rattle(t, v=.16):
    for i in range(6): add(t + i * .05, noise(.05, 3000 + i % 2 * 1800, 7500, 60), v, (-.5, .5)[i % 2])
def slam(t): add(t, kick(), 1.1); add(t, noise(.7, 200, 7000, 7), .28); add(t, bell(84, 1.6), .12)
whoosh(7.6, .5); slam(8.15); whoosh(8.7, 1.3, .8); slam(10.0); slam(12.97)
for t in (14.15, 15.45, 17.05, 18.9): whoosh(t - .05, .4)
for i in range(4): add(18.95 + i * .1, bell((72, 76, 79, 84)[i], .5), .12)
for t in (20.85, 21.5, 22.1, 22.7, 23.5, 24.35, 24.75, 25.15, 25.55): rattle(t - .12); whoosh(t, .5, .5); add(t + .52, bell(79, .5), .16); add(t + .58, bell(84, .5), .16)
for t in (27.15, 28.3, 29.4): add(t, noise(.16, 250, 1200, 26), .4); add(t, kick(), .5)
for i in range(4): rattle(32.9 + i * .3, .10)
slam(34.65)
finish('music.tmp.wav'); music, _ = sf.read('music.tmp.wav'); os.remove('music.tmp.wav'); music = np.pad(music, ((0, max(0, N - len(music))), (0, 0)))[:N]
k = Kokoro(sys.argv[1], sys.argv[2]); voice = np.zeros((N, 2)); ends = 0
for at, words, who, *more in SAY:
    lang, vol, pan = more if more else ('en-us', 1, 0); a, r = k.create(words, voice=who, speed=1., lang=lang); a = resample_poly(a, R, r); a = a / np.abs(a).max() * .8 * vol; i = int(at * R); a = a[:N - i]; voice[i:i + len(a), 0] += a * min(1, 1 - pan); voice[i:i + len(a), 1] += a * min(1, 1 + pan); print(at, round(at + len(a) / R, 2), 'OVERLAP' if at + .3 < ends and not more else '', words); ends = at + len(a) / R
b, a = butter(1, 90, 'high', fs=R); voice = lfilter(b, a, voice, axis=0); level = lfilter(*butter(1, 3, fs=R), np.abs(voice).max(1)); duck = 1 - .55 * np.clip(level / .06, 0, 1)
j, r = sf.read(sys.argv[3]); j = resample_poly(j if j.ndim == 1 else j.mean(1), R, r); i = int(37.8 * R); j = j[:N - i]; tail = np.zeros((N, 2)); tail[i:i + len(j)] += j[:, None]
mix = np.tanh(music * duck[:, None] * .6 + voice * .95 + tail * 1.1); mix[-int(.3 * R):] *= np.linspace(1, 0, int(.3 * R))[:, None]; sf.write(sys.argv[4], mix * .92 / np.abs(mix).max(), R)
