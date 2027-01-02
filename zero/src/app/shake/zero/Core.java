package app.shake.zero;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import java.io.*;
import java.util.*;
import org.json.*;

/** The running app, apart from what's on the screen: who you are, who you know, what you got and what's waiting to go. Main thread only. */
class Core implements Mesh.On {
    /** What the screen does when something happens. */
    interface Screen { void redraw(); void meet(JSONObject who); void close(); void arrived(JSONObject rec); void say(String s); void home(); void dual(JSONObject m); boolean ring(JSONObject r); void unring(String id); boolean calling(JSONObject c); boolean left(String s); }
    private static Core one; static Core get(Context c) { if (one == null) one = new Core(c.getApplicationContext()); return one; }
    static final String[] HUES = {"#e5133f", "#0a5bd6", "#0b6b4f", "#b34700", "#7a1f8a", "#1a1208"};

    final Context app; final SharedPreferences prefs; private final Handler main = new Handler(Looper.getMainLooper());
    final File out, in, kept; private Lan lan; Mesh mesh; final Feed feed; final Far.Book book; Screen screen; private boolean shown;
    private JSONObject leaving; JSONObject me, pals, gave; final List<JSONObject> stuff = new ArrayList<JSONObject>(), outbox = new ArrayList<JSONObject>(); String say; boolean wifi = true, offline; String blue = ""; int unseen, posts;
    private final Map<String, String> posting = new HashMap<String, String>(); // thing -> the waiting entry it belongs to, while it's on its way
    private final Map<String, Boolean> files = new HashMap<String, Boolean>(); private final Map<String, JSONObject> wants = new HashMap<String, JSONObject>(); private final Set<String> flight = new HashSet<String>(); private long slowest;

    private Core(Context c) {
        app = c; prefs = c.getSharedPreferences("zero", 0); out = dir("out"); in = dir("in"); kept = dir("stuff"); for (File f : in.listFiles()) f.delete();
        me = json("me"); pals = json("pals"); gave = json("gave"); leaving = json("leaving"); unseen = prefs.getInt("unseen", 0); posts = prefs.getInt("posts", 0); feed = new Feed(this, dir("posts")); load(stuff, "stuff.json"); load(outbox, "outbox.json");
        Set<String> waiting = new HashSet<String>(); for (JSONObject o : outbox) { JSONArray a = o.optJSONArray("items"); for (int i = 0; i < a.length(); i++) waiting.add(a.optJSONObject(i).optString("file")); }
        for (File f : out.listFiles()) if (!waiting.contains(f.getPath())) f.delete();
        String dev = prefs.getString("dev", ""); if (dev.length() == 0) prefs.edit().putString("dev", dev = Util.hex(Curve.random(8))).commit();
        Far.load(c); book = new Far.Book(prefs); lan = new Lan(c, in, dev, book, (what, a, b, n) -> radio(what, a, b, n)); if (ready()) join();
    }
    private File dir(String n) { File f = new File(app.getFilesDir(), n); f.mkdirs(); return f; }
    private JSONObject json(String k) { try { return new JSONObject(prefs.getString(k, "{}")); } catch (JSONException e) { return new JSONObject(); } }
    private void load(List<JSONObject> to, String name) { String s = Util.read(new File(app.getFilesDir(), name)); if (s != null) try { JSONArray a = new JSONArray(s); for (int i = 0; i < a.length(); i++) to.add(a.getJSONObject(i)); } catch (JSONException ignored) {} }
    private boolean store(List<JSONObject> from, String name) { return Util.write(new File(app.getFilesDir(), name), new JSONArray(from).toString()); }
    private boolean saveStuff() { return store(stuff, "stuff.json"); }
    void savePals() { prefs.edit().putString("pals", pals.toString()).commit(); redraw(); }
    boolean ready() { return me.has("key") && me.optString("name").length() > 0; }
    void setMe(JSONObject changes) {
        try { if (!me.has("key")) { me.put("key", Util.hex(Curve.random(24))); me.put("hue", Curve.random(1)[0] & 3); } for (Iterator<?> i = changes.keys(); i.hasNext(); ) { String k = (String) i.next(); me.put(k, changes.get(k)); } } catch (JSONException ignored) {}
        prefs.edit().putString("me", me.toString()).commit(); if (mesh == null) { join(); if (shown) start(); } else { mesh.profile(); card4far(); } redraw();
    }
    private void join() { mesh = new Mesh(lan, Util.sha(me.optString("key")).substring(0, 16), this); card4far(); }
    private void card4far() { lan.far.me = Mesh.o("id", mesh.id, "name", me.optString("name"), "hue", me.optInt("hue")); }

    // ---------- the screen comes and goes ----------
    private final Runnable sleep = () -> { if (!shown) { lan.stop(); lan.far.stop(); } };
    boolean shown() { return shown; }
    void shown(Screen s, boolean yes) {
        if (!yes && screen != s) return; shown = yes; if (yes) screen = s; main.removeCallbacks(sleep);
        if (yes) { if (mesh != null) start(); New.unnote(app); } else main.postDelayed(sleep, 60000); // picking a photo also leaves the screen, so it stays connected for a minute
    }
    private void start() { lan.start(how()); if (!net()) return; if (book.number().length() == 0 && Far.guess() > 0) book.number(Far.newNumber(Far.guess(), null)); lan.far.start(); String n = prefs.getString("calling", ""); if (n.length() > 0) lan.far.dial(n); }
    /** Friends far away. Still being tried out, so it's off until someone switches it on. */
    boolean net() { return prefs.getBoolean("net", false); } boolean online;
    void net(boolean yes) { prefs.edit().putBoolean("net", yes).commit(); lan.far.stop(); online = false; calling = null; rings.clear(); if (shown && mesh != null) start(); redraw(); }
    /** My number, or nothing until a country is picked. */
    String number() { String n = book.number(); return n.length() == 0 ? "" : n + "1"; }
    void country(int c) { String n = book.number(); lan.far.renumber(Far.newNumber(c, n.length() == 0 ? null : n.substring(7))); }
    void newNumber() { lan.far.renumber(Far.newNumber(Far.countryOf(book.number()), null)); }
    JSONObject calling; private final List<JSONObject> rings = new ArrayList<JSONObject>(); // how my own call is going, and who waits for a yes or no
    void dial(String n) { prefs.edit().putString("calling", n).commit(); calling = null; lan.far.dial(n); }
    void hang() { prefs.edit().putString("calling", "").commit(); calling = null; lan.far.hang(); }
    void answer(String id, String say) { for (Iterator<JSONObject> i = rings.iterator(); i.hasNext(); ) { JSONObject r = i.next(); if (!r.optString("id").equals(id)) continue; i.remove(); lan.far.answer(id, say); if (say.equals("yes")) hint("Connected with " + r.optString("name") + "!"); else if (say.equals("block")) hint("Blocked. They won't be told."); } main.postDelayed(ringing, 600); }
    /** One at a time, and never in the middle of something else. */
    private final Runnable ringing = new Runnable() { public void run() { main.removeCallbacks(this); if (!rings.isEmpty() && (!shown || !screen.ring(rings.get(0)))) main.postDelayed(this, 1000); } };
    private void line(String what, String a) {
        if (what.equals("unring")) { for (Iterator<JSONObject> i = rings.iterator(); i.hasNext(); ) if (i.next().optString("id").equals(a)) i.remove(); if (screen != null) screen.unring(a); return; }
        JSONObject m; try { m = new JSONObject(a); } catch (JSONException e) { return; } String at = m.optString("at");
        if (what.equals("ring")) { rings.add(m); buzz(200); if (shown && rings.size() == 1 && screen.ring(m)) return; note(m.optString("name") + " wants to connect", "Touch to answer"); ringing.run(); }
        else if (what.equals("friend")) { String id = m.optString("id"); if (leaving.has(id)) { leaving.remove(id); keepLeaving(); } JSONObject p = pal(id); if (p == null || Thing.str(p, "k") == null) secret(id, m.optString("secret")); remember(Mesh.o("id", id, "name", m.optString("name"), "hue", m.optInt("hue"))); mesh.again(id); }
        else { boolean was = calling != null; calling = at.matches("ring|wait") ? m : null; if (at.matches("yes|no")) prefs.edit().putString("calling", "").commit(); if (at.equals("ring") || at.equals("wait") && !was || at.length() == 0) return; if (screen == null || !shown || !screen.calling(m)) note(at.equals("yes") ? "Connected with " + m.optString("name") + "!" : at.equals("no") ? "They said no." : "Ringing. Waiting for a yes...", ""); }
    }
    /** "wifi", "blue" or "both". */
    String how() { return prefs.getString("how", "wifi"); }
    void how(String s) { if (s.equals(how())) return; prefs.edit().putString("how", s).commit(); lan.stop(); wifi = true; offline = false; blue = ""; if (shown && mesh != null) lan.start(s); redraw(); }
    /** What finding people is up to, and after a line break what touching it should fix, if anything. */
    String looking() {
        if (net() && online && (offline || !wifi || how().equals("blue"))) return "Looking on the internet..."; if (net() && how().equals("wifi") && wifi && !offline) return online ? "Looking on your Wi-Fi and the internet..." : "Looking on your Wi-Fi. Internet: connecting...";
        String h = how(), w = offline ? "Can't use the network right now" : wifi ? "" : "Turn on Wi-Fi to find friends\nwifi", b = blue.length() == 0 || blue.equals("ok") ? "" : blue.equals("none") ? "This phone has no Bluetooth" : blue.equals("off") ? "Turn on Bluetooth to find friends\noff" : blue.equals("ask") ? "Bluetooth needs Location allowed. Touch here\nask" : "Turn on Location for Bluetooth\nplace";
        if (h.equals("wifi")) return w.length() > 0 ? w : "Looking on your Wi-Fi..."; if (h.equals("blue")) return b.length() > 0 ? b : "Looking with Bluetooth...";
        if (w.length() == 0 && b.length() == 0) return "Looking with Wi-Fi and Bluetooth..."; if (w.length() == 0) return "On Wi-Fi only. " + b; return b.length() == 0 ? "Looking with Bluetooth. Wi-Fi is off.\nwifi" : b;
    }
    /** The camera is another screen, but it's still us: stay connected. */
    void away(boolean yes) { main.removeCallbacks(sleep); if (yes) main.postDelayed(sleep, 60000); }
    void redraw() { if (screen != null) screen.redraw(); }
    void tell(String s) { say = s; if (screen != null) screen.redraw(); }
    private final java.util.concurrent.ExecutorService buzzer = java.util.concurrent.Executors.newSingleThreadExecutor(); private volatile boolean buzzing;
    /** On its own thread: on some old phones the vibrator gets stuck, and it must not take the app with it. */
    void buzz(final int ms) { if (buzzing || !prefs.getBoolean("buzz", true)) return; buzzing = true; buzzer.execute(() -> { try { ((Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE)).vibrate(ms); } catch (RuntimeException ignored) {} buzzing = false; }); }

    private void radio(String what, String a, String b, double n) {
        if (what.equals("up")) mesh.up(a); else if (what.equals("down")) mesh.down(a); else if (what.equals("msg")) mesh.hear(a, b);
        else if (what.equals("wifi")) { boolean w = a != null; if (w != wifi || offline) { wifi = w; offline = false; redraw(); } } else if (what.equals("online")) { online = a != null; redraw(); } else if (what.matches("ring|unring|calling|friend")) line(what, a); else if (what.equals("toobig")) { if (shown) screen.say("Too big for the internet. The limit is " + a + " MB."); } else if (what.equals("blue")) { blue = a; redraw(); } else if (what.equals("offline")) { offline = true; redraw(); }
        else if (what.equals("progress")) { JSONObject r = wants.get(a); if (r != null) { put(r, "part", n); redraw(); } }
        else if (what.equals("file")) { JSONObject r = wants.remove(a); if (r != null) arrived(r, a, n == 1); else if (!feed.arrived(a, new File(in, a), n == 1)) files.put(a, n == 1); }
    }
    static void put(JSONObject o, String k, Object v) { try { if (v == null) o.remove(k); else o.put(k, v); } catch (JSONException ignored) {} }

    // ---------- what the other phones do ----------
    public void near() { for (JSONObject w : mesh.near()) { JSONObject p = pal(w.optString("id")); if (p != null && w.optBoolean("zero") && !p.optBoolean("zero")) { put(p, "zero", true); savePals(); } } redraw(); }
    public JSONObject card() { return Mesh.o("zero", true, "name", me.optString("name"), "addr", "shake", "pic", me.optString("pic"), "hue", me.optInt("hue"), "status", me.optString("status"), "font", Mesh.font(me.optString("font")), "color", Mesh.color(me.optString("color"))); }
    JSONObject pal(String id) { return pals.optJSONObject(id); }
    public String secret(String id) { JSONObject p = pal(id); return p == null ? null : Thing.str(p, "k"); }
    public void secret(String id, String s) { if (leaving.has(id)) { leaving.remove(id); keepLeaving(); book.left(id, false); } JSONObject p = pal(id); if (p == null) put(pals, id, p = new JSONObject()); put(p, "k", s); savePals(); }
    public boolean lets(String id) { JSONObject p = pal(id); return p != null && p.optBoolean("letIn"); }
    public boolean gave(String id, String x) { return id.equals(gave.optString(x)); }
    private void remember(JSONObject w) { JSONObject p = pal(w.optString("id")); if (p == null) put(pals, w.optString("id"), p = new JSONObject()); for (Iterator<?> i = w.keys(); i.hasNext(); ) { String k = (String) i.next(); put(p, k, w.opt(k)); } put(p, "ts", System.currentTimeMillis()); savePals(); }
    public void meet(JSONObject who) { buzz(200); if (screen != null) screen.meet(who); else mesh.answer(false); }
    public void nomeet(String why) { if (screen != null) screen.close(); tell(why.equals("timeout") ? "Took too long. Shake again." : "Not connected."); }
    public void miss(String why) { tell(why.equals("alone") ? net() ? "Nobody found yet. Open SHAKE!! on both sides, with Internet switched on." : how().equals("wifi") ? "Nobody found yet. Open SHAKE!! on their phone, on the same Wi-Fi." : how().equals("blue") ? "Nobody found yet. Bluetooth can take a moment. Try Wi-Fi in Settings if it stays like this." : "Nobody found yet. Open SHAKE!! on their phone and stay close." : why.equals("crowd") ? "Too many people shaking! Try again, just you two." : why.equals("far") ? "Too far apart for one of your addresses. Move closer!" : net() ? "Nobody shook back. Far apart? Shake within 10 seconds." : "Nobody shook back. Shake together!"); }
    public void match(JSONObject who, int sending, int getting, boolean held) {
        if (screen != null) screen.close(); remember(who); buzz(60); String n = who.optString("name");
        if (sending > 0) tell("Sending to " + n + "..."); else if (getting > 0) tell("Getting something from " + n + "..."); else if (held) tell("That reply is for someone else, so it stayed in your envelope."); else tell("You're connected with " + n + "!");
    }
    public void unloaded(List<Thing> went) { flight.clear(); slowest = 0; for (Thing t : went) flight.add(t.x); redraw(); }
    public void landed(String x, String id, JSONObject who, boolean direct, long ms) {
        put(gave, x, id); if (gave.length() > 500) gave.remove((String) gave.keys().next()); prefs.edit().putString("gave", gave.toString()).commit();
        if (direct) { posted(x, who); return; } if (!flight.remove(x)) return; slowest = Math.max(slowest, ms); if (flight.isEmpty()) { buzz(40); tell(String.format(Locale.US, "Landed with %s in %.2fs", who.optString("name"), slowest / 1000f)); }
    }
    public void gone(String id, boolean lost) { feed.gone(id); for (Iterator<String> i = posting.values().iterator(); i.hasNext(); ) { JSONObject o = entry(i.next()); if (o == null || id.equals(o.optString("to"))) i.remove(); } if (lost && !flight.isEmpty()) { flight.clear(); tell("It dropped on the way. Pick it and shake again."); } }
    public void trusted(String id) { JSONObject p = pal(id); if (p != null && "asked".equals(p.optString("buddy"))) mesh.buddy(id, "ask"); post(id); feed.sync(id, false); }
    public void dual(JSONObject m) { if (m.optString("ev").equals("old")) tell(m.optJSONObject("who").optString("name") + " needs the newest SHAKE!! to play this."); else if (screen != null) screen.dual(m); else mesh.leave(); }
    /** What you touched in Duals waits for the next shake. */
    void pick(String g) { mesh.pick = g; say = null; if (screen != null) screen.home(); redraw(); }
    // ---------- the Timeline ----------
    public void tl(JSONObject who, JSONObject m) { feed.hear(who, m); }
    boolean busy() { return !mesh.items.isEmpty() || mesh.pick != null || mesh.playing() || !flight.isEmpty(); }
    /** The Timeline waits for this file. It may be here already. */
    void expect(String f) { if (files.containsKey(f)) feed.arrived(f, new File(in, f), files.remove(f)); }
    void hint(String s) { if (shown) screen.say(s); }
    void reacted(String s) { if (shown) { buzz(60); screen.say(s); } else New.note(app, s, "Touch to see it", 2); }
    void fresh(JSONObject p) { posts(posts + 1); if (!shown) { String k = p.optString("kind"), t = k.equals("sticker") ? "" : p.optString("text", p.optString("cap")); New.note(app, feed.person(p).optString("name") + " posted " + (k.equals("text") ? "something" : "a " + k), t.length() == 0 ? "Touch to see it" : t, 2); } }
    void posts(int n) { posts = n; prefs.edit().putInt("posts", n).commit(); redraw(); }
    public void buddy(JSONObject who, String say) {
        JSONObject p = pal(who.optString("id")); if (p == null) return; String n = who.optString("name"), id = who.optString("id");
        if (say.equals("ask")) { if (p.optBoolean("letIn")) { mesh.buddy(id, "yes"); return; } if (!p.optBoolean("asks")) note(n + " wants to be your no-shake buddy", "See People to answer."); put(p, "asks", true); }
        else if (say.equals("yes")) { if ("asked".equals(p.optString("buddy"))) note(n + " is now your no-shake buddy!", "You can send without shaking."); if (p.has("buddy")) put(p, "buddy", "yes"); }
        else if (p.has("buddy")) { put(p, "buddy", null); drop(id, true); note(n + " isn't taking no-shake stuff.", ""); }
        savePals();
    }
    private void note(String title, String text) { if (shown) screen.say(title); else New.note(app, title, text, 1); }

    public void receive(JSONObject from, String x, String g, boolean direct, JSONObject i) {
        String file = Thing.str(i, "file"); i.remove("file");
        if (from == null || has(x)) { if (file != null) { if (files.remove(file) != null) new File(in, file).delete(); else wants.put(file, new JSONObject()); } if (from != null) mesh.got(from.optString("id"), x); return; } // refused, or sent twice after a dropped link
        JSONObject who = new JSONObject(); for (String k : new String[]{"id", "name", "addr", "pic", "hue", "zero"}) put(who, k, from.opt(k));
        if (i.optString("kind").equals("status") && !i.has("re")) { put(from, "status", i.opt("text")); put(from, "font", i.opt("font")); put(from, "color", i.opt("color")); } remember(from);
        JSONObject r = i; put(r, "id", x); put(r, "g", g); put(r, "from", who); put(r, "ts", System.currentTimeMillis()); if (shown) buzz(120);
        if (file == null) { keep(r); return; }
        put(r, "part", 0.0); if (shown) screen.arrived(r); if (files.containsKey(file)) arrived(r, file, files.remove(file)); else wants.put(file, r);
    }
    private boolean has(String x) { for (JSONObject r : stuff) if (Chain.holds(r, x)) return true; for (JSONObject r : wants.values()) if (x.equals(r.optString("id"))) return true; return false; }
    private void arrived(JSONObject r, String file, boolean ok) {
        File f = new File(in, file); if (!r.has("id")) { f.delete(); return; } File to = new File(kept, r.optString("id")); r.remove("part");
        if (!ok || !f.renameTo(to)) { f.delete(); put(r, "lost", true); if (shown) screen.say("Something dropped on the way. Ask them to send it again."); redraw(); return; }
        put(r, "file", to.getPath()); keep(r);
    }
    private void keep(JSONObject r) {
        JSONObject c = Chain.cardFor(stuff, r.optJSONObject("from").optString("id"), r); if (c != null) { Chain.grow(c, r); stuff.remove(c); } stuff.add(0, c == null ? r : c);
        if (!saveStuff()) { if (c == null) stuff.remove(r); if (shown) screen.say("Your phone is full, so this one won't be kept."); return; } JSONObject from = r.optJSONObject("from"); mesh.got(from.optString("id"), r.optString("id")); String n = from.optString("name"), k = r.optString("kind");
        say = n + " sent you something. It's in Stuff."; if (shown) { screen.arrived(c == null ? r : c); redraw(); return; } unseen(unseen + 1); String t = k.equals("sticker") ? "" : r.optString("text", r.optString("cap"));
        New.note(app, r.has("re") ? n + " sent you a reply" : n + " sent you " + (k.equals("audio") ? "a sound" : "a " + (k.equals("text") ? "message" : k)), t.length() == 0 ? "Touch to open it" : t, 1);
    }
    void unseen(int n) { unseen = n; prefs.edit().putInt("unseen", n).commit(); }
    void delete(JSONObject r) { stuff.remove(r); if (r.has("file")) new File(r.optString("file")).delete(); saveStuff(); redraw(); }

    // ---------- what you do ----------
    boolean putIn(Thing t) { if (mesh.items.size() >= Mesh.MAX_THINGS) { if (screen != null) screen.say("The envelope is full. It holds 3 things."); return false; } mesh.items.add(t); say = null; if (screen != null) screen.home(); redraw(); return true; }
    void takeOut(Thing t) { mesh.items.remove(t); if (t.file != null) t.file.delete(); say = null; redraw(); }
    void shake() { if (mesh == null) return; tell("Shaking..."); mesh.shake(); }
    private JSONObject entry(String id) { for (JSONObject o : outbox) if (id.equals(o.optString("id"))) return o; return null; }
    /** Things for one person that need no shake: an answer to something they sent, or stuff for a no-shake buddy. Waits if they aren't close by. */
    private void queue(String to, String name, boolean reply, List<Thing> things) {
        JSONArray a = new JSONArray(); for (Thing t : things) { if (t.x == null) t.x = Util.hex(Curve.random(8)); a.put(t.keep()); }
        outbox.add(Mesh.o("id", Util.hex(Curve.random(8)), "to", to, "toName", name, "reply", reply, "items", a)); store(outbox, "outbox.json");
        if (screen != null) screen.say(mesh.linkTo(to) != null ? "On its way to " + name + "..." : "Saved. It goes to " + name + (net() ? " when you're both online." : how().equals("wifi") ? " when you're on the same Wi-Fi." : " when you're close by.")); post(to);
    }
    void reply(JSONObject rec, Thing t) {
        JSONObject f = rec.optJSONObject("from"); t.of = rec.optString("id"); t.re = Pics.re(rec); t.x = Util.hex(Curve.random(8));
        for (JSONObject r : stuff) if (Chain.holds(r, t.of)) { Chain.grow(r, Mesh.o("id", t.x, "mine", true, "kind", t.kind, "text", t.text, "font", t.font, "color", t.color, "size", t.size, "ts", System.currentTimeMillis())); stuff.remove(r); stuff.add(0, r); saveStuff(); break; } queue(f.optString("id"), f.optString("name"), true, Collections.singletonList(t)); redraw();
    }
    void sendDirect(String id) { List<Thing> l = new ArrayList<Thing>(mesh.items); if (l.isEmpty()) return; mesh.items.clear(); queue(id, pal(id).optString("name"), false, l); redraw(); }
    private void post(String id) {
        for (JSONObject o : new ArrayList<JSONObject>(outbox)) {
            if (!id.equals(o.optString("to"))) continue; Mesh.Peer l = mesh.linkTo(id); if (l == null) return; JSONArray a = o.optJSONArray("items"); List<Thing> todo = new ArrayList<Thing>();
            for (int i = 0; i < a.length(); i++) { Thing t = Thing.kept(a.optJSONObject(i)); if (!posting.containsKey(t.x)) todo.add(t); } if (todo.isEmpty()) continue;
            JSONObject p = pal(id); if (o.optBoolean("reply") && !l.replies && !"yes".equals(p == null ? "" : p.optString("buddy"))) { shakeInstead(o); continue; }
            for (Thing t : todo) posting.put(t.x, o.optString("id")); mesh.direct(id, todo);
        }
    }
    private void posted(String x, JSONObject who) {
        String e = posting.remove(x); JSONObject o = e == null ? null : entry(e); if (o == null) return; JSONArray a = o.optJSONArray("items"), left = new JSONArray();
        for (int i = 0; i < a.length(); i++) { JSONObject t = a.optJSONObject(i); if (!x.equals(t.optString("x"))) left.put(t); else if (t.has("file")) new File(t.optString("file")).delete(); }
        put(o, "items", left); if (left.length() == 0) { outbox.remove(o); if (shown) screen.say(who.optString("name") + " got it!"); } store(outbox, "outbox.json");
    }
    public void noreply(String x) { String e = posting.remove(x); JSONObject o = e == null ? null : entry(e); if (o != null) shakeInstead(o); }
    /** Their SHAKE!! is older, or doesn't remember sending it: then the reply goes in the envelope. */
    private void shakeInstead(JSONObject o) {
        if (mesh.items.size() >= Mesh.MAX_THINGS) return; outbox.remove(o); store(outbox, "outbox.json"); JSONArray a = o.optJSONArray("items");
        for (int i = 0; i < a.length(); i++) { Thing t = Thing.kept(a.optJSONObject(i)); t.to = o.optString("to"); t.toName = o.optString("toName"); mesh.items.add(t); }
        if (shown) screen.say("This reply to " + o.optString("toName") + " needs a shake. It's in your envelope."); redraw();
    }
    private void drop(String id, boolean butReplies) { for (JSONObject o : new ArrayList<JSONObject>(outbox)) if (id.equals(o.optString("to")) && !(butReplies && o.optBoolean("reply"))) outbox.remove(o); store(outbox, "outbox.json"); }
    int buddies() { int n = 0; for (Iterator<?> i = pals.keys(); i.hasNext(); ) if (pal((String) i.next()).has("buddy")) n++; return n; }
    void askBuddy(String id) { if (buddies() >= 3) { screen.say("You can have 3 no-shake buddies. Remove one first."); return; } put(pal(id), "buddy", "asked"); mesh.buddy(id, "ask"); savePals(); screen.say(mesh.linkTo(id) != null ? "Asked " + pal(id).optString("name") + ". Now they have to say yes." : "Saved. They get asked when you're near each other."); }
    void endBuddy(String id) { put(pal(id), "buddy", null); drop(id, true); savePals(); }
    void letIn(String id, boolean yes) { JSONObject p = pal(id); put(p, "letIn", yes); put(p, "asks", null); mesh.buddy(id, yes ? "yes" : "no"); savePals(); }
    private void keepLeaving() { prefs.edit().putString("leaving", leaving.toString()).commit(); }
    /** Leaving someone. They get told, right away or the next time both apps are open; until then their old secret is kept to prove it's really me. */
    void leave(String id, boolean tell) { JSONObject p = pal(id); String k = p == null ? null : Thing.str(p, "k"); if (k != null && tell) { put(leaving, id, k); keepLeaving(); book.left(id, true); } else lan.far.forget(id); mesh.unfriend(id); dropPal(id); }
    private void dropPal(String id) { pals.remove(id); drop(id, false); feed.forget(id); savePals(); }
    public String leaving(String id) { return Thing.str(leaving, id); }
    public void leftok(String id) { if (!leaving.has(id)) return; leaving.remove(id); keepLeaving(); lan.far.forget(id); }
    public void left(JSONObject who) { final String id = who.optString("id"); if (pal(id) == null) return; dropPal(id); main.postDelayed(() -> { if (pal(id) == null) lan.far.forget(id); }, 1500); buzz(200); String t = who.optString("name") + " left the connection"; if (shown && screen.left(t)) return; note(t, "You're not connected any more."); }
}
