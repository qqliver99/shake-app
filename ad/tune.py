# The music for the 7.0 ad, made from scratch: sunny strumming, a whistled hook of five quick notes and two long ones, and a guitar twang. python tune.py out.wav (needs numpy, scipy, soundfile)
import sys
from band import *
GO, BEAT, TWANG = 3.52, .4925, 19.28  # the band starts at GO; 32 beats later comes the twang. seven.html uses the same numbers
FLIPS = [2.0425, 4.2588, 5.49, 6.475, 7.46, 8.1988, 8.9375, 9.6763, 10.4150, 11.4, 12.1388, 12.8775, 13.6163, 14.1088, 14.8475, 15.5863, 17.0638, 18.5413]  # five becomes two
at = lambda b: GO + b * BEAT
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
stop(TWANG)
add(TWANG, twang(50, 4.9, .42), 1.25, -.08); add(TWANG + .004, twang(38, 4.9, .42), .6, .1); add(TWANG, noise(.02, 1800, 6000, 200), .5)
for i, m in enumerate([57, 62, 66, 69, 74]): add(TWANG + .05 + i * .022, string(hz(m), 4., .45, .9982), .13, -.4 + i * .2)
add(TWANG + .8, bell(81, 1.2), .12, -.2); add(TWANG + .87, bell(86, 1.4), .12, .2)              # Update 7.0!
for i, m in enumerate([86, 90, 93]): add(TWANG + 1.37 + i * .07, bell(m, 1.3), .1, -.2 + i * .2)  # Try our stickers now!
finish(sys.argv[1])
