# Speaks the script. Needs kokoro-onnx, soundfile and its two model files. python voice.py model.onnx voices.bin folder
import sys, soundfile as sf
from kokoro_onnx import Kokoro
LINES = [(.8, 'Say you took a photo you really love.'), (3.35, 'And your friend, who’s standing right there, wants it.'), (6.75, 'Just put it in an envelope.'), (8.85, 'And shake.'),
         (11.2, 'That’s it. It’s on their phone.'), (13.8, 'Want to settle who’s buying lunch?'), (16.0, 'Shake for that, too.'), (19.7, 'And to see what your buddies are up to? Just walk up to them.'),
         (24.55, 'No signal? No internet? No problem.'), (27.75, 'Put it in. Shake it. It’s theirs.'), (31.35, 'Shake!')]
if __name__ == '__main__':
    k = Kokoro(sys.argv[1], sys.argv[2])
    for i, (at, words) in enumerate(LINES):
        a, r = k.create(words, voice='am_michael', speed=.98, lang='en-us'); sf.write(f'{sys.argv[3]}/l{i}.wav', a, r); nxt = LINES[i + 1][0] if i + 1 < len(LINES) else 33.2; print(i, at, round(at + len(a) / r, 2), 'OVERLAP' if at + len(a) / r > nxt else 'ok')
