package app.shake.zero;

import android.graphics.*;
import android.hardware.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** A Dual on the screen, or a game for one. Each phone only says what it did; Dual.java on one of them is the referee. */
class Play extends Over implements SensorEventListener {
    static final Map<String, String[]> ABOUT = new LinkedHashMap<String, String[]>(); static {
        String[][] a = {{"tug", "Tug of War", "Shake harder than your friend to drag the rope to your side."}, {"draw", "Quick Draw", "Hold still. When it says SHAKE, be first. Too early and you lose."}, {"bomb", "Hot Bomb", "Got the bomb? Shake it over to your friend before it blows."}, {"rps", "Rock Paper Shake", "Pick your hand in secret, then shake to throw it."}, {"disco", "Disco Moves", "Move your phone left or right to send each arrow to its side."}, {"freeze", "Freeze!", "Shake to run on green. Don't move on red, or you slide back."}, {"seven", "Lucky 7", "Count in your head and shake at exactly 7 seconds. Closest wins."}, {"fizz", "Fizz Up", "Shake your can more than your friend, but stop before it bursts."},
            {"solo", "7.4 Disco", "Dance on your own! Move your phone left or right as each arrow lands."}, {"colour", "Colour Machine", "Shake when the light hits the right colour. Fill all 7!"}, {"says", "Shake Says", "Do what it says, faster and faster. One mistake and it's over."}}; for (String[] g : a) ABOUT.put(g[0], g); }
    private static final String[] NAMES = {"tug", "draw", "bomb", "rps", "disco", "freeze", "seven", "fizz", "solo", "colour", "says"}; private static final int[] ICONS = {R.drawable.camera_crop_width, R.drawable.ic_launcher_alarmclock, R.drawable.ic_dialog_alert, R.drawable.ic_settings_accessibility, R.drawable.ic_menu_party_shuffle, R.drawable.ic_menu_stop, R.drawable.game_seven, R.drawable.ic_list_spam, R.drawable.ic_menu_playback, R.drawable.game_colour, R.drawable.ic_volume};
    /** Each game has an icon that Android 2.0 came with, but Lucky 7 and Colour Machine have their own from SHAKE!!. */
    static int icon(String g) { return ICONS[Arrays.asList(NAMES).indexOf(g)]; }
    static ImageView picture(Main m, String g) { ImageView i = Look.size(Look.image(m, icon(g)), 40, 40, 0); if (pale(icon(g))) i.setColorFilter(LIGHT); return i; }
    private static boolean pale(int i) { return i != R.drawable.ic_launcher_alarmclock && i != R.drawable.camera_crop_width && i != R.drawable.game_seven && i != R.drawable.game_colour; }
    static final ColorFilter LIGHT = new LightingColorFilter(0xffffffff, 0x00484848); // its menu icons were made for a white menu, and this is a black screen
    private static final int GREEN = 0xff2f8f2f, RED = 0xffb3261e, NIGHT = 0xff101418, GOLD = 0xffffb52e; private static final int[] COLOURS = {0xffe5133f, 0xffff7a00, 0xffffd400, 0xff22b573, 0xff14b8d4, 0xff2f7bff, 0xff9b5cff}; private static final String[] ORDERS = {"left", "right", "shake", "freeze"}, SAYS = {"Left", "Right", "SHAKE!", "FREEZE!"};
    private static final Random dice = new Random();

    private Dual solo; private Dual.Side self; private String game = "", phase = "", word = "", say = "", top = ""; private JSONObject foe; private int back; private final Stage stage; private final LinearLayout keys; private final TextView score; private final FrameLayout left, right; private final boolean buttons; private final Handler hand = new Handler(); private boolean done, closed, single; private long start, overAt, length; private float pull;
    Play(Main m) {
        super(m); buttons = m.core.prefs.getBoolean("keys", false); left = new FrameLayout(m); right = new FrameLayout(m); score = Look.size(Look.text(m, "", 24, -1, true), 0, Look.WRAP, 1); score.setGravity(Gravity.CENTER); LinearLayout head = Look.box(m, false, Look.size(left, 40, 40, 0), score, Look.size(right, 40, 40, 0)); head.setBackgroundResource(R.drawable.title_bar); Look.pad(head, 6, 4, 6, 4);
        stage = new Stage(); keys = Look.pad(Look.box(m, false), 6, 4, 6, 6); LinearLayout low = Look.box(m, false, Look.size(Look.button(m, "Leave", () -> back()), 0, Look.WRAP, 1)); low.setBackgroundResource(R.drawable.bottom_bar); Look.pad(low, 4, 5, 4, 1); addView(Look.box(m, true, Look.size(head, Look.FILL, Look.WRAP, 0), Look.size(stage, Look.FILL, 0, 1), keys, low), new LayoutParams(Look.FILL, Look.FILL));
    }
    /** A game for one: this phone is the referee and nobody else is needed. */
    void alone(String g) { self = new Dual.Side() { public void send(JSONObject x) { if (!closed) hear(x); } public JSONObject card() { return m.core.card(); } }; single = true; solo = new Dual(g, self, null); }
    private void send(Object... kv) { JSONObject x = Mesh.o(kv); if (single) solo.input(self, x); else m.core.mesh.jolt(x); }
    private static long now() { return SystemClock.uptimeMillis(); }
    private String name() { return foe == null ? "them" : foe.optString("name"); }

    @Override void back() { if (!single) m.core.mesh.leave(); m.over(null); }
    @Override void stop() { closed = true; still(); if (solo != null) solo.end(self); }
    @Override void rest(boolean yes) { if (yes && solo != null) back(); }
    /** Ends whatever was moving. */
    private void still() { hand.removeCallbacksAndMessages(null); feel(false); stage.moving = false; keys.removeAllViews(); judge = null; }
    private void key(String s, Runnable go) { Button b = Look.button(m, s, go); keys.addView(b, Look.at(0, Look.WRAP, 1)); }
    private void tap(String s) { if (buttons) key(s, () -> jolt()); }
    private void set(String word, String say, int back) { this.word = word; this.say = say; this.back = back; keys.setBackgroundColor(back); stage.invalidate(); }

    // ---------- what the referee says ----------
    void hear(final JSONObject d) {
        String ev = d.optString("ev");
        if (ev.equals("count")) {
            still(); game = d.optString("game"); String[] about = ABOUT.get(game); if (about == null) { back(); return; } foe = d.optJSONObject("foe"); phase = "count"; top = about[1]; pull = 0; done = false; faces(d); final int n = (int) Math.ceil(d.optDouble("ms") / 1000); for (int i = 0; i < n; i++) { final int k = n - i; hand.postDelayed(() -> { set("" + k, about[2], NIGHT); m.core.buzz(25); }, i * 1000L); } return;
        }
        if (phase.length() == 0) return;
        if (ev.equals("play")) {
            hand.removeCallbacksAndMessages(null); phase = "play"; top = ""; done = false; start = now(); length = d.optLong("ms"); m.core.buzz(80);
            if (game.equals("tug")) { set("PULL!", "Shake shake shake!", NIGHT); tap("Tap fast"); } if (game.equals("draw")) { start = 0; set("Wait...", "Hold still.", NIGHT); tap("Tap here"); } if (game.equals("bomb")) bomb(d.optBoolean("mine"));
            if (game.equals("rps")) { pick = null; set("", "Pick your hand. They can't see it.", NIGHT); for (final String[] h : new String[][]{{"rock", "Rock"}, {"paper", "Paper"}, {"scissors", "Scissors"}}) key(h[1], () -> { if (done) return; boolean first = pick == null; pick = h[0]; set(h[1], "Now shake to throw!", NIGHT); if (first) tap("Throw"); }); }
            if (game.equals("disco") || game.equals("solo")) dance(d); if (game.equals("freeze")) { mine = theirs = 0; red = false; hold = 0; set("RUN!", "Shake to run!", GREEN); tap("Tap fast"); } if (game.equals("seven")) { set("", "Shake at 7 seconds!", NIGHT); stage.moving = true; tap("Tap here"); } if (game.equals("fizz")) { fizz = 0; hiss = burst = false; set("0", "Fill it up!", NIGHT); stage.moving = true; tap("Tap fast"); }
            if (game.equals("colour")) { light = new Lights(); set("", "Shake when the light hits the arrow!", NIGHT); stage.moving = true; tap("Tap here"); } if (game.equals("says")) { order = new Orders(); set("...", "", NIGHT); stage.moving = true; feel(true); if (buttons) { key("Left", () -> order.move(-1, now())); key("SHAKE!", () -> order.jolt(now(), 4)); key("Right", () -> order.move(1, now())); } } stage.invalidate();
        }
        if (ev.equals("light")) { red = d.optBoolean("red"); start = now(); m.core.buzz(red ? 200 : 60); set(red ? "FREEZE!" : "RUN!", red ? "Don't move!" : "Shake to run!", red ? RED : GREEN); }
        if (ev.equals("race")) { JSONArray a = d.optJSONArray("pos"); mine = (float) a.optDouble(0); theirs = (float) a.optDouble(1); if (d.optString("caught").equals("me")) { say = "Caught! You slide back."; m.core.buzz(250); } stage.invalidate(); }
        if (ev.equals("locked") || ev.equals("thrown")) { boolean me = d.optBoolean("me"); if (me) keys.removeAllViews(); if (me || !done) { say = me ? "Locked in! Waiting for " + name() + "..." : name() + " is ready..."; stage.invalidate(); } }
        if (ev.equals("fizz")) { fizz = d.optInt("n"); if (d.optBoolean("burst")) { burst = done = true; keys.removeAllViews(); m.core.buzz(400); set("POP!", "It burst!", NIGHT); } else { if (d.optBoolean("hiss") && !hiss) { hiss = true; say = "It's hissing! Stop in time!"; m.core.buzz(120); } word = "" + fizz; stage.invalidate(); } }
        if (ev.equals("points")) { JSONArray a = d.optJSONArray("points"); mine = a.optInt(0); theirs = a.optInt(1); }
        if (ev.equals("pos")) { pull = (float) d.optDouble("pos"); stage.invalidate(); }
        if (ev.equals("go")) { start = now(); m.core.buzz(150); set("SHAKE!", "", GREEN); }
        if (ev.equals("pass")) { bomb(d.optBoolean("mine")); if (d.optBoolean("mine")) m.core.buzz(100); }
        if (ev.equals("again")) { say = d.optBoolean("me") ? "Waiting for " + name() + "..." : name() + " wants another. Shake!"; stage.invalidate(); }
        if (ev.equals("over")) over(d);
    }
    private void faces(JSONObject d) { left.removeAllViews(); right.removeAllViews(); left.addView(Look.face(m, m.core.me, 40)); if (foe != null) right.addView(Look.face(m, foe, 40)); JSONArray s = d.optJSONArray("score"); score.setText(single ? "Best: " + m.core.prefs.getInt("best_" + game, 0) : s.optInt(0) + " - " + s.optInt(1)); }
    private void over(JSONObject d) {
        still(); phase = "over"; overAt = now(); top = ""; if (single) {
            int n = d.optJSONArray("points").optInt(0), best = m.core.prefs.getInt("best_" + game, 0); if (n > best) { m.core.prefs.edit().putInt("best_" + game, n).commit(); top = "New best!"; } faces(d); m.core.buzz(n > best ? 300 : 120); set("" + n, (n > best ? "" : "Best: " + best + "\n") + "Shake to go again.", n > best ? GREEN : NIGHT); tap("Go again"); return; }
        faces(d); String r = d.optString("result"), e = d.optString("early"), why = ""; if (e.equals("me")) why = "Too early!"; else if (e.equals("foe")) why = name() + " went too early."; else for (String k : new String[]{"times", "points", "picks"}) if (d.optJSONArray(k) != null) why = "You: " + part(k, d.optJSONArray(k), 0) + ". " + name() + ": " + part(k, d.optJSONArray(k), 1); if (game.equals("bomb")) why = r.equals("win") ? "It blew up on " + name() + "." : "It blew up on you.";
        m.core.buzz(r.equals("win") ? 250 : 400); set(r.equals("win") ? "You win!" : r.equals("lose") ? "You lose" : "Tie!", why + (why.length() > 0 ? "\n" : "") + "Both shake to go again.", r.equals("win") ? GREEN : NIGHT); tap("Go again");
    }
    private static String part(String k, JSONArray a, int i) { if (a.isNull(i)) return k.equals("times") ? "no shake" : "nothing"; return k.equals("times") ? String.format(Locale.US, "%.2fs", a.optDouble(i) / 1000) : k.equals("points") ? a.optInt(i) == -1 ? "burst" : "" + a.optInt(i) : a.optString(i).substring(0, 1).toUpperCase() + a.optString(i).substring(1); }
    private boolean hot; private void bomb(boolean mine) { keys.removeAllViews(); hot = mine; set(mine ? "BOMB!" : "Phew", mine ? "Shake it away!" : name() + " has it. Get ready...", mine ? RED : NIGHT); if (mine) tap("Tap 3 times"); }

    // ---------- what the phone does ----------
    private String pick; private float mine, theirs; private boolean red, hiss, burst; private long hold; private int fizz;
    @Override void shake() { if (phase.equals("over") && now() - overAt > 1200) send(); } // a rematch takes a proper shake, so putting the phone down won't start one
    @Override void jolt() {
        long t = now(); if (phase.equals("over")) { if (buttons && t - overAt > 1200) send(); return; } if (!phase.equals("play")) return;
        if (game.equals("tug") || game.equals("bomb")) send(); else if (game.equals("fizz")) { if (!burst) send(); }
        else if (game.equals("draw")) { if (done) return; done = true; if (start > 0) send("ms", t - start); else send("early", true); }
        else if (game.equals("rps")) { if (pick == null || done) return; done = true; send("pick", pick); }
        else if (game.equals("freeze")) { if (t < hold) return; if (!red) send(); else if (t - start > 650) { hold = t + 900; send("red", true); } } // a moment to stop first
        else if (game.equals("seven")) { if (done || t - start < Dual.SEVEN_FROM) return; done = true; m.core.buzz(60); word = "OK"; send("ms", t - start); }
        else if (game.equals("colour")) light.jolt(t); else if (game.equals("says")) order.jolt(t, 1);
    }
    /** Sideways moves. Turns how hard the phone is pushed into how fast it's going: stopping pushes the other way just as hard as starting. The same rules as public/dance.js. */
    private boolean feeling, plain; private double speed, fastest, pulled; private int way; private long readAt, stepAt;
    private void feel(boolean yes) { if (yes == feeling) return; feeling = yes; SensorManager s = (SensorManager) m.getSystemService(android.content.Context.SENSOR_SERVICE); if (!yes) { s.unregisterListener(this); return; } Sensor a = Build.VERSION.SDK_INT >= 9 ? s.getDefaultSensor(10) : null; plain = a == null; if (plain) a = s.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); speed = way = 0; readAt = stepAt = 0; pulled = Double.NaN; if (a != null) s.registerListener(this, a, SensorManager.SENSOR_DELAY_FASTEST); } // 10: without gravity, since Android 2.3
    @Override public void onAccuracyChanged(Sensor s, int a) {}
    @Override public void onSensorChanged(SensorEvent e) {
        long t = now(); double x = e.values[0], dt = readAt == 0 ? 0 : (t - readAt) / 1000.0; readAt = t; if (plain) { if (Double.isNaN(pulled)) pulled = x; pulled += (x - pulled) * Math.min(1, dt / .6); x -= pulled; } if (dt > .15) { speed = 0; return; }
        speed = (speed + (Math.abs(x) < .4 ? 0 : x) * dt) * Math.exp(-dt / .45); int d = speed > 0 ? 1 : speed < 0 ? -1 : 0; double s = Math.abs(speed), need = m.core.prefs.getFloat("force", 12) / 28.5; if (d == way) fastest = Math.max(fastest, s); if (s < need * .35) { way = 0; return; }
        if (s < need || d == way || t - stepAt < 220 || t - stepAt < 750 && s < fastest * .55) return; way = d; fastest = s; stepAt = t; move(d, t); // right after a big move, a small one the other way is only the phone stopping
    }
    private void move(int d, long t) { if (judge != null) judge.move(d, t - start); else if (game.equals("says") && phase.equals("play")) order.move(d, t); }

    // ---------- Disco Moves ----------
    private Judge judge; private class Judge {
        final int[] at, dir, pts, thrown; String word = ""; int run, color; long said, lit; int side;
        Judge(JSONArray s) { int n = s.length(); at = new int[n]; dir = new int[n]; pts = new int[n]; thrown = new int[n]; for (int i = 0; i < n; i++) { at[i] = Math.abs(s.optInt(i)); dir[i] = s.optInt(i) < 0 ? -1 : 1; pts[i] = -1; } }
        void mark(int i, int p, int way) { pts[i] = p; thrown[i] = way; run = p > 0 ? run + 1 : 0; word = (p == 100 ? "Perfect!" : p > 0 ? "Good!" : "Miss") + (run > 2 ? " x" + run : ""); color = p == 100 ? GOLD : p > 0 ? 0xff7be07b : 0xffff7060; said = now(); if (p > 0) { lit = said; side = way; m.core.buzz(20); } send("step", i, "pts", p); }
        void move(int d, long t) {
            int near = -1, same = -1; for (int i = 0; i < at.length; i++) if (pts[i] < 0 && Math.abs(at[i] - t) <= Dual.GOOD) { if (near < 0 || Math.abs(at[i] - t) < Math.abs(at[near] - t)) near = i; if (dir[i] == d && (same < 0 || Math.abs(at[i] - t) < Math.abs(at[same] - t))) same = i; } if (near < 0) return; // moving back between arrows is fine
            if (dir[near] != d && Math.abs(at[near] - t) <= Dual.PERFECT) { mark(near, 0, d); return; } if (same >= 0) mark(same, Math.abs(at[same] - t) <= Dual.PERFECT ? 100 : 50, d);
        }
        void pass(long t) { for (int i = 0; i < at.length; i++) if (pts[i] < 0 && t > at[i] + Dual.GOOD) mark(i, 0, 0); }
    }
    private void dance(JSONObject d) { mine = theirs = 0; set("", "", NIGHT); judge = new Judge(d.optJSONArray("steps")); stage.moving = true; feel(true); if (buttons) { key("Left", () -> move(-1, now())); key("Right", () -> move(1, now())); } }

    // ---------- Colour Machine ----------
    /** A light runs along seven lamps. A shake while it's on the marked one fills that stripe of the 7. Three misses and it breaks. */
    private Lights light; private class Lights {
        int points, lives = 3, round, at, was = -1, dir = 1, target; long moved, ready = now() + 500, next = now() + 700; final Set<Integer> full = new HashSet<Integer>(); boolean over; Lights() { choose(); }
        void choose() { List<Integer> l = new ArrayList<Integer>(); for (int i = 0; i < 7; i++) if (!full.contains(i) && i != at) l.add(i); target = l.isEmpty() ? at : l.get(dice.nextInt(l.size())); }
        void tick(long t) { if (over || t < next) return; if (full.size() == 7) { full.clear(); round++; choose(); say = "Faster!"; } if (at + dir < 0 || at + dir > 6) dir = -dir; was = at; at += dir; moved = t; next = t + Math.max(170, 440 - round * 45 - full.size() * 8); }
        /** One shake is several jolts, so only the first counts. The light may have just moved on while the phone was getting going. */
        void jolt(long t) {
            if (over || t < ready) return; boolean hit = at == target || was == target && t - moved < 120; ready = next = t + 800; was = -1; if (!hit) { lives--; say = "Miss"; m.core.buzz(200); if (lives == 0) { over = true; hand.postDelayed(() -> send("end", points), 900); } return; }
            at = target; full.add(at); points++; m.core.buzz(40); if (full.size() == 7) { ready = next = t + 2400; say = "Full colour!"; return; } choose(); say = "Perfect!";
        }
    }
    // ---------- Shake Says ----------
    private Orders order; private class Orders {
        int points, now = -1, last = -1, jolts; long at, until, next = Play.now() + 500; boolean over, good;
        void tick(long t) { if (over) return; if (now < 0 && t >= next) { List<Integer> l = new ArrayList<Integer>(); for (int i = 0; i < 4; i++) if ((i != last || i < 2) && (points > 0 || i != 3)) l.add(i); now = last = l.get(dice.nextInt(l.size())); long ms = Math.max(1150, 2600 - points * 75); at = t; until = t + (now == 3 ? Math.max(1300, ms * 3 / 4) : ms); jolts = 0; good = false; set(SAYS[now], "", now == 3 ? RED : now == 2 ? 0xffb35c00 : 0xff1f5fa8); m.core.buzz(30); } else if (now >= 0 && t >= until) if (now == 3) good(t); else bad(); }
        void good(long t) { points++; now = -1; good = true; next = t + Math.max(650, 950 - points * 15); set("Good!", "", GREEN); }
        void bad() { over = true; m.core.buzz(300); set("Oh no!", "", NIGHT); hand.postDelayed(() -> send("end", points), 900); }
        /** The phone may still be coming to rest when an order appears, and nobody can react that fast, so the start doesn't count. */
        boolean early(long t) { return now < 0 || over || t - at < (now == 3 ? 600 : 220); }
        void move(int d, long t) { if (early(t)) return; if (now == 3) bad(); else if (now != 2) if (now == (d < 0 ? 0 : 1)) good(t); else bad(); }
        void jolt(long t, int n) { if (early(t)) return; if (now == 3) bad(); else if (now == 2 && (jolts += n) >= 4) good(t); }
    }

    // ---------- the picture ----------
    private class Stage extends View {
        boolean moving; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final RectF r = new RectF(); private final Path path = new Path(); private final Map<Integer, Bitmap> icons = new HashMap<Integer, Bitmap>(); private final Bitmap[] faces = new Bitmap[2]; private JSONObject drawn; private float W, H, u; private android.text.StaticLayout small; private String had;
        Stage() { super(m); setContentDescription("Dual"); }
        private void words(Canvas c, String s, float size, float y, int color) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setTypeface(Look.font(m, true)); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(size); float w = p.measureText(s); if (w > W * .92f) p.setTextSize(size * W * .92f / w); p.setColor(color); p.setShadowLayer(u, 0, u * .5f, 0x99000000); c.drawText(s, W / 2, y + p.getTextSize() * .36f, p); p.setShadowLayer(0, 0, 0, 0); }
        private void about(Canvas c, String s, float y) { if (s.length() == 0) return; String k = s + W; if (!k.equals(had)) { had = k; android.text.TextPaint t = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); t.setTypeface(Look.font(m, false)); t.setTextSize(Look.dp(m, 18)); t.setColor(-1); small = new android.text.StaticLayout(s, t, Math.round(W * .88f), android.text.Layout.Alignment.ALIGN_CENTER, 1, 0, false); } c.save(); c.translate(W * .06f, y); small.draw(c); c.restore(); }
        private void icon(Canvas c, int id, float x, float y, float side) { Bitmap b = icons.get(id); if (b == null) icons.put(id, b = BitmapFactory.decodeResource(getResources(), id)); r.set(x - side / 2, y - side / 2, x + side / 2, y + side / 2); p.setColor(-1); p.setColorFilter(pale(id) ? LIGHT : null); c.drawBitmap(b, null, r, p); p.setColorFilter(null); }
        private void bar(Canvas c, float y, float part, int color) { p.setStyle(Paint.Style.FILL); p.setColor(0xff4a4a4a); r.set(W * .08f, y, W * .92f, y + 4 * u); c.drawRoundRect(r, 2 * u, 2 * u, p); p.setColor(color); r.right = r.left + r.width() * Math.max(0, Math.min(1, part)); c.drawRoundRect(r, 2 * u, 2 * u, p); }
        private void arrow(Canvas c, float x, float y, float s, int dir, int color, int a) { path.reset(); float[][] k = {{-.44f, 0}, {0, -.42f}, {0, -.19f}, {.42f, -.19f}, {.42f, .19f}, {0, .19f}, {0, .42f}}; for (int i = 0; i < 7; i++) { float q = x - k[i][0] * s * dir, v = y + k[i][1] * s; if (dir < 0) q = x + k[i][0] * s; if (i == 0) path.moveTo(q, v); else path.lineTo(q, v); } path.close(); p.setStyle(Paint.Style.FILL); p.setColor(color); p.setAlpha(a); c.drawPath(path, p); p.setAlpha(255); }
        private Bitmap face(int i) { if (faces[i] == null || i == 1 && drawn != foe) { if (i == 1) drawn = foe; faces[i] = Look.portrait(m, i == 0 ? m.core.me : foe, Look.dp(m, 40)); } return faces[i]; }

        @Override protected void onDraw(Canvas c) {
            W = getWidth(); H = getHeight(); u = Math.min(W, H) / 100; float mid = H / 2; long t = now(); c.drawColor(back); boolean play = phase.equals("play");
            if (play && game.equals("says")) { order.tick(t); says(c, t); } else if (play && game.equals("colour")) { light.tick(t); colour(c); } else if (play && judge != null) { judge.pass(t - start); disco(c, t); }
            else {
                float y = H * .42f; if (phase.equals("count")) { icon(c, Play.icon(game), W / 2, H * .17f, 24 * u); words(c, top, 12 * u, H * .34f, GOLD); y = H * .54f; } else if (top.length() > 0) words(c, top, 11 * u, H * .2f, GOLD);
                if (play && game.equals("seven")) { long k = t - start; if (done) word = "OK"; else if (k < 2500) word = String.format(Locale.US, "%.2f", k / 1000f); else { word = "?"; if (k < 2700) say = "Keep counting in your head..."; } }
                if (play && game.equals("tug")) { y = H * .25f; float x = W * .5f - pull * W * .36f, q = H * .5f; p.setColor(0xffc79a5b); p.setStrokeWidth(3 * u); c.drawLine(0, q, W, q, p); p.setColor(0xff8a8a8a); p.setStrokeWidth(u); c.drawLine(W / 2, q - 14 * u, W / 2, q + 14 * u, p); p.setColor(0xffe5133f); c.drawCircle(x, q, 6 * u, p); r.set(0, q - 7 * u, 14 * u, q + 7 * u); c.drawBitmap(face(0), null, r, p); r.offset(W - 14 * u, 0); c.drawBitmap(face(1), null, r, p); }
                if (play && game.equals("freeze")) { y = H * .17f; for (int i = 0; i < 2; i++) { float q = H * (.38f + .2f * i), x = W * .04f + Math.min(1, i == 0 ? mine : theirs) * (W * .8f - 15 * u); p.setColor(0x44000000); c.drawRect(0, q - 9 * u, W, q + 9 * u, p); for (int k = 0; k < 8; k++) { p.setColor(k % 2 == 0 ? -1 : 0xff101010); c.drawRect(W * .86f, q + (k - 4) * 2.25f * u, W * .86f + 2.5f * u, q + (k - 3) * 2.25f * u, p); p.setColor(k % 2 == 0 ? 0xff101010 : -1); c.drawRect(W * .86f + 2.5f * u, q + (k - 4) * 2.25f * u, W * .86f + 5 * u, q + (k - 3) * 2.25f * u, p); } r.set(x, q - 7.5f * u, x + 15 * u, q + 7.5f * u); c.drawBitmap(face(i), null, r, p); } }
                if (play && game.equals("bomb")) { icon(c, R.drawable.ic_dialog_alert, W / 2, H * .24f, 36 * u); y = H * .5f; }
                if (play && game.equals("rps")) { icon(c, R.drawable.ic_settings_accessibility, W / 2, H * .26f, 34 * u); y = H * .52f; }
                if (play && game.equals("fizz")) { can(c, t); y = H * .66f; bar(c, H * .93f, 1 - (float) (t - start) / Math.max(1, length), GOLD); }
                words(c, word, (word.length() < 3 ? 40 : 24) * u, y, -1); about(c, say, play && game.equals("freeze") || play && game.equals("tug") ? H * .74f : y + 18 * u);
            }
            if (moving) invalidate();
        }
        /** Swells and trembles more the fuller it is. */
        private void can(Canvas c, long t) {
            float k = Math.min(1, fizz / 60f), x = W / 2 + (burst ? 0 : (float) Math.sin(t * .07) * (hiss ? 2.5f : k * 1.2f) * u), y = H * .3f, w = (13 + 4 * k) * u, h = 21 * u; p.setStyle(Paint.Style.FILL); if (hiss || burst) { p.setColor(0xfff4f4ff); for (int i = 0; i < (burst ? 16 : 5); i++) { double a = i * 2.4 + t * .004; float q = burst ? 26 * u : 9 * u; c.drawCircle(x + (float) Math.cos(a) * q, y - h + (burst ? (float) Math.sin(a) * q : -2 * u), (burst ? 5 : 3.4f) * u, p); } }
            p.setColor(0xff9a9a9a); r.set(x - w * .8f, y - h - 2 * u, x + w * .8f, y + h + 2 * u); c.drawRoundRect(r, 4 * u, 4 * u, p); p.setColor(0xffe5133f); r.set(x - w, y - h + 2 * u, x + w, y + h - 2 * u); c.drawRoundRect(r, 3 * u, 3 * u, p); p.setColor(0xffffd400); c.drawRect(x - w, y - 7 * u, x + w, y + 7 * u, p); p.setColor(0x44ffffff); c.drawRect(x - w * .75f, y - h + 4 * u, x - w * .5f, y + h - 4 * u, p); p.setTypeface(Look.font(m, true)); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(13 * u); p.setColor(0xff1a1208); c.drawText("!!", x, y + 4.8f * u, p);
        }
        private void disco(Canvas c, long now) {
            long t = now - start; float low = H - 14 * u, s = 20 * u, beat = 1 - t % Dual.BEAT / (float) Dual.BEAT; for (int i = 0; i < 6; i++) { p.setStyle(Paint.Style.FILL); p.setColor(COLOURS[(i + (int) (t / Dual.BEAT)) % 7]); p.setAlpha(Math.round(25 + 45 * beat)); c.drawRect(W * i / 6, 0, W * (i + 1) / 6, H, p); } p.setAlpha(255);
            for (int d = -1; d <= 1; d += 2) { float x = W / 2 + d * (W / 2 - 14 * u); boolean lit = judge.side == d && now - judge.lit < 200; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(u * 1.2f); p.setColor(lit ? GOLD : 0xffbebebe); c.drawCircle(x, low, 13 * u, p); arrow(c, x, low, s * .8f, d, lit ? GOLD : 0xff6a6a6a, 255); }
            for (int i = 0; i < judge.at.length; i++) { float k = (judge.at[i] - t) / 1500f; int pts = judge.pts[i], way = judge.thrown[i]; if (k > 1) break; if (pts >= 0 && way != 0) { float f = Math.min(1, -k * 1500 / 260f + 1.3f); if (k < -.25f) continue; arrow(c, W / 2 + way * f * (W / 2 - 14 * u), low, s, judge.dir[i], pts > 0 ? GOLD : 0xffff7060, Math.max(0, Math.min(255, Math.round(255 * (1 + k * 4))))); } else if (k > -.3f) arrow(c, W / 2, low - k * (low + 12 * u), s, judge.dir[i], judge.dir[i] < 0 ? 0xff4aa8ff : 0xffff6fb0, pts == 0 ? 80 : 255); }
            p.setStyle(Paint.Style.FILL); words(c, single ? "" + (int) mine : (int) mine + " - " + (int) theirs, 13 * u, 9 * u, -1); if (now - judge.said < 700) words(c, judge.word, 15 * u, H * .5f, judge.color);
        }
        private void colour(Canvas c) {
            float s = Math.min(W * .6f, H - 66 * u), x = (W - s) / 2, y = 2 * u, k = s / 87.6f; p.setStyle(Paint.Style.STROKE); p.setColor(-1); p.setStrokeWidth(9 * k); c.drawCircle(W / 2, y + s / 2, s / 2 - 6 * k, p); p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 7; i++) { float a = i / 7f, b = (i + 1) / 7f; float[] q = {31.16f, 30.43f + 11.2f * a, 72.72f - 18.26f * a, 30.43f + 11.2f * a, 53.47f - 14.38f * a, 73.72f, 53.47f - 14.38f * b, 73.72f, 72.72f - 18.26f * b, 30.43f + 11.2f * b, 31.16f, 30.43f + 11.2f * b}; path.reset(); for (int j = 0; j < 12; j += 2) { float X = x + (q[j] - 7) * k, Y = y + (q[j + 1] - 6) * k; if (j == 0) path.moveTo(X, Y); else path.lineTo(X, Y); } path.close(); p.setColor(light.full.contains(i) ? COLOURS[i] : 0xff3a3a3a); c.drawPath(path, p); }
            float ly = y + s + 12 * u, w = W / 7.6f; for (int i = 0; i < 7; i++) { float lx = W / 2 + (i - 3) * w; p.setColor(COLOURS[i]); p.setAlpha(i == light.at ? 255 : 80); c.drawCircle(lx, ly, w * (i == light.at ? .44f : .34f), p); p.setAlpha(255); if (i == light.target && light.full.size() < 7) { path.reset(); path.moveTo(lx, ly + w * .55f); path.lineTo(lx - w * .3f, ly + w * 1.05f); path.lineTo(lx + w * .3f, ly + w * 1.05f); path.close(); p.setColor(-1); c.drawPath(path, p); } }
            words(c, light.points + "   " + "***".substring(0, light.lives).replace("*", "\u2022 ").trim(), 10 * u, ly + 22 * u, GOLD); about(c, say, ly + 29 * u);
        }
        private void says(Canvas c, long t) {
            float y = H * .36f, s = 42 * u; if (order.now == 0) arrow(c, W / 2, y, s, -1, -1, 255); else if (order.now == 1) arrow(c, W / 2, y, s, 1, -1, 255); else if (order.now == 2) icon(c, R.drawable.ic_vibrate, W / 2 + (float) Math.sin(t * .05) * 3 * u, y, s); else if (order.now == 3) { path.reset(); for (int i = 0; i < 8; i++) { double a = Math.PI / 8 + i * Math.PI / 4; float q = W / 2 + (float) Math.cos(a) * s * .5f, v = y + (float) Math.sin(a) * s * .5f; if (i == 0) path.moveTo(q, v); else path.lineTo(q, v); } path.close(); p.setStyle(Paint.Style.FILL); p.setColor(-1); c.drawPath(path, p); }
            words(c, "" + order.points, 13 * u, 10 * u, GOLD); words(c, order.over ? "Oh no!" : word, 22 * u, H * .68f, -1); if (order.now >= 0 && !order.over) bar(c, H * .86f, (float) (order.until - t) / (order.until - order.at), -1);
        }
    }
}
