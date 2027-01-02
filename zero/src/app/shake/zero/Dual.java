package app.shake.zero;

import android.os.Handler;
import android.os.SystemClock;
import java.util.*;
import org.json.*;

/** The referee of a Dual, on the phone with the lower id. The same rules and words as public/duals.js. Main thread only. */
class Dual {
    interface Side { void send(JSONObject m); JSONObject card(); }
    static final List<String> GAMES = Arrays.asList("tug", "draw", "bomb", "rps", "disco", "freeze", "seven", "fizz"), SOLOS = Arrays.asList("solo", "colour", "says");
    static final int PERFECT = 170, GOOD = 330, BEAT = 500, FINISH = 50, SEVEN = 7000, SEVEN_FROM = 3000, FIZZ_MS = 12000; private static final int TUG_WIN = 15, TUG_MS = 20000, FREEZE_MS = 75000, SLIDE = 8, NONE = -1;
    private static final List<String> HANDS = Arrays.asList("rock", "paper", "scissors"); // each is beaten by the next
    private static final Random dice = new Random(); private static long rand(int a, int b) { return a + dice.nextInt(b - a); }

    private final String game; private final Side[] p; private final boolean alone; private final Handler hand = new Handler(); private final Object token = new Object(); private final int[] score = {0, 0}, pos = {0, 0}, points = {0, 0}, fizz = {0, 0}, picks = {NONE, NONE}; private final long[] last = {0, 0}, times = {NONE, NONE}; private final boolean[] again = {false, false};
    private String phase; private int[] steps; private final List<Set<Integer>> did = new ArrayList<Set<Integer>>(); private int pull, holder, hits, full, warn; private boolean live, red; private long overAt;

    /** b is null in a game for one. */
    Dual(String game, Side a, Side b) { this.game = game; alone = b == null; p = alone ? new Side[]{a} : new Side[]{a, b}; round(); }
    private static long now() { return SystemClock.uptimeMillis(); }
    private void after(long ms, Runnable r) { hand.postAtTime(r, token, now() + ms); }
    private void clear() { hand.removeCallbacksAndMessages(token); }
    private void send(int i, Object... kv) { JSONObject m = Mesh.o(kv); Core.put(m, "t", "dual"); Core.put(m, "game", game); p[i].send(m); }
    private void each(Object... kv) { for (int i = 0; i < p.length; i++) send(i, kv); }
    private static JSONArray two(Object a, Object b) { JSONArray r = new JSONArray(); r.put(a); r.put(b); return r; }
    private JSONArray mine(int[] n, int i) { return two(n[i], n[1 - i]); }

    /** When each arrow lands, in ms; below zero means left. Every second beat at first, then quick left-rights mixed in. On quick ones the side always changes, because there's no time to bring the phone back. */
    static int[] dance() {
        List<Integer> out = new ArrayList<Integer>(); int[] s = {4, dice.nextBoolean() ? 1 : -1, 0};
        for (int i = 0; i < 8; i++) add(out, s, 2, dice.nextBoolean()); for (int i = 0; i < 4; i++) { add(out, s, 1, dice.nextBoolean()); add(out, s, 2, true); } for (int i = 0; i < 3; i++) { add(out, s, 1, dice.nextBoolean()); add(out, s, 1, true); add(out, s, 2, true); }
        int[] r = new int[out.size()]; for (int i = 0; i < r.length; i++) r[i] = out.get(i); return r;
    }
    private static void add(List<Integer> out, int[] s, int gap, boolean turn) { if (turn || s[2] >= 2) { s[1] = -s[1]; s[2] = 0; } else s[2]++; out.add(s[0] * BEAT * s[1]); s[0] += gap; }

    private void round() {
        clear(); phase = "count"; again[0] = again[1] = false; last[0] = last[1] = 0; for (int i = 0; i < p.length; i++) send(i, "ev", "count", "ms", 3000, "foe", alone ? null : p[1 - i].card(), "score", mine(score, i)); after(3000, () -> play());
    }
    private void play() {
        phase = "play"; points[0] = points[1] = pos[0] = pos[1] = fizz[0] = fizz[1] = pull = hits = 0; times[0] = times[1] = NONE; picks[0] = picks[1] = NONE;
        if (game.equals("tug")) { each("ev", "play", "ms", TUG_MS); after(TUG_MS, () -> over(pull > 0 ? 0 : pull < 0 ? 1 : -1)); }
        else if (game.equals("draw")) { live = false; each("ev", "play"); after(rand(2000, 6000), () -> { live = true; each("ev", "go"); after(3000, () -> judge()); }); }
        else if (game.equals("bomb")) { holder = dice.nextInt(2); for (int i = 0; i < 2; i++) send(i, "ev", "play", "mine", holder == i); after(rand(8000, 18000), () -> over(1 - holder)); }
        else if (game.equals("disco") || game.equals("solo")) { steps = dance(); did.clear(); did.add(new HashSet<Integer>()); did.add(new HashSet<Integer>()); JSONArray a = new JSONArray(); for (int s : steps) a.put(s); each("ev", "play", "steps", a, "beat", BEAT); after(Math.abs(steps[steps.length - 1]) + 3000, () -> judge()); }
        else if (game.equals("freeze")) { red = true; each("ev", "play"); light(); after(FREEZE_MS, () -> judge()); }
        else if (game.equals("seven")) { each("ev", "play"); after(13000, () -> judge()); }
        else if (game.equals("fizz")) { full = (int) rand(28, 67); warn = Math.round(full * rand(55, 86) / 100f); each("ev", "play", "ms", FIZZ_MS); after(FIZZ_MS, () -> judge()); } // both cans hold the same, and both start to hiss at the same point
        else if (game.equals("rps")) { each("ev", "play", "ms", 20000); after(20000, () -> judge()); }
        else each("ev", "play"); // the other games for one count their own points
    }
    private void light() { red = !red; each("ev", "light", "red", red); after(red ? rand(1600, 3000) : rand(1800, 4200), () -> light()); }

    /** One jolt of a phone, or a "ready for another round" shake. */
    void input(Side c, JSONObject m) {
        final int i = c == p[0] ? 0 : 1; long now = now();
        if (phase.equals("over")) { if (now - overAt < 1000) return; if (alone) { round(); return; } again[i] = true; if (again[0] && again[1]) round(); else for (int j = 0; j < 2; j++) send(j, "ev", "again", "me", again[j]); return; }
        if (!phase.equals("play")) return;
        if (alone && !game.equals("solo")) { if (m.has("end")) { points[0] = m.optInt("end"); judge(); } return; }
        if (steps != null) { // each phone times its own steps, so a slow connection doesn't matter
            int k = m.optInt("step", -1), pts = m.optInt("pts"); if (k < 0 || k >= steps.length || !did.get(i).add(k)) return; if (pts == 100 || pts == 50) points[i] += pts;
            for (int j = 0; j < p.length; j++) send(j, "ev", "points", "points", mine(points, j)); if (did.get(0).size() == steps.length && (alone || did.get(1).size() == steps.length)) { after(900, () -> judge()); } return;
        }
        if (now - last[i] < 80) return; last[i] = now;
        if (game.equals("tug")) { pull += i == 0 ? 1 : -1; for (int j = 0; j < 2; j++) send(j, "ev", "pos", "pos", (double) (j == 0 ? pull : -pull) / TUG_WIN); if (Math.abs(pull) >= TUG_WIN) over(pull > 0 ? 0 : 1); }
        else if (game.equals("draw")) { if (m.optBoolean("early") || !live) { over(1 - i, "early", i); return; } if (times[i] != NONE) return; double ms = m.optDouble("ms", 3000); times[i] = Math.round(Math.min(3000, Math.max(80, ms > 0 ? ms : 3000))); if (times[0] != NONE && times[1] != NONE) judge(); } // measured on the phone, so a slow connection doesn't cost you the round
        else if (game.equals("bomb")) { if (i != holder || ++hits < 3) return; hits = 0; holder = 1 - i; for (int j = 0; j < 2; j++) send(j, "ev", "pass", "mine", holder == j); }
        else if (game.equals("freeze")) { boolean r = m.optBoolean("red"); pos[i] = r ? Math.max(0, pos[i] - SLIDE) : pos[i] + 1; for (int j = 0; j < 2; j++) send(j, "ev", "race", "pos", two((double) pos[j] / FINISH, (double) pos[1 - j] / FINISH), "caught", r ? j == i ? "me" : "foe" : null); if (pos[i] >= FINISH) judge(); }
        else if (game.equals("seven")) { double ms = m.optDouble("ms", 0); if (times[i] != NONE || !(ms >= SEVEN_FROM)) return; times[i] = Math.round(Math.min(13000, ms) / 10) * 10; if (times[0] != NONE && times[1] != NONE) judge(); else for (int j = 0; j < 2; j++) send(j, "ev", "locked", "me", j == i); }
        else if (game.equals("fizz")) { if (fizz[i] > full) return; int n = ++fizz[i]; send(i, "ev", "fizz", "n", n, "hiss", n >= warn, "burst", n > full); if (fizz[0] > full && fizz[1] > full) after(900, () -> judge()); }
        else { int k = HANDS.indexOf(m.optString("pick")); if (picks[i] != NONE || k < 0) return; picks[i] = k; if (picks[0] != NONE && picks[1] != NONE) judge(); else for (int j = 0; j < 2; j++) send(j, "ev", "thrown", "me", j == i); }
    }
    private static Object time(long t) { return t == NONE ? JSONObject.NULL : (Object) t; }
    private static Object hand(int k) { return k == NONE ? JSONObject.NULL : HANDS.get(k); }
    private static int less(double a, double b) { return a == b ? -1 : a < b ? 0 : 1; }
    private static double far(long t, long from) { return t == NONE ? 1e9 : Math.abs(t - from); }
    private void judge() {
        if (game.equals("draw")) over(less(far(times[0], 0), far(times[1], 0)), "times"); else if (game.equals("seven")) over(less(far(times[0], SEVEN), far(times[1], SEVEN)), "times");
        else if (game.equals("rps")) { int a = picks[0], b = picks[1]; over(a == b ? -1 : b == NONE || a != NONE && (b + 1) % 3 == a ? 0 : 1, "picks"); }
        else if (game.equals("freeze")) over(less(-pos[0], -pos[1]));
        else { if (game.equals("fizz")) for (int i = 0; i < 2; i++) points[i] = fizz[i] > full ? -1 : fizz[i]; over(alone ? -1 : less(-points[0], -points[1]), "points"); } // -1: it burst
    }
    private void over(int winner, Object... x) {
        clear(); phase = "over"; overAt = now(); if (winner >= 0) score[winner]++; String w = x.length > 0 ? (String) x[0] : "";
        for (int i = 0; i < p.length; i++) { int j = 1 - i; send(i, "ev", "over", "result", winner < 0 ? "tie" : winner == i ? "win" : "lose", "score", mine(score, i), "times", w.equals("times") ? two(time(times[i]), time(times[j])) : null, "points", w.equals("points") ? mine(points, i) : null, "picks", w.equals("picks") ? two(hand(picks[i]), hand(picks[j])) : null, "early", w.equals("early") ? (Integer) x[1] == i ? "me" : "foe" : null); }
    }
    void end(Side leaver) { clear(); phase = "gone"; for (Side c : p) if (c != leaver) c.send(Mesh.o("t", "dual", "ev", "left")); }
}
