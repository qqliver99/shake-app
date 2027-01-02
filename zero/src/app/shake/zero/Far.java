package app.shake.zero;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Friends far away, over the internet. Speaks exactly like public/far.js, but always through the relays: old phones can't go browser to browser.
 * It finds them by their number, like public/line.js, which explains how that stays safe. Each friend then has a room with a key only the two of you have.
 * The relays are public (MQTT) and only see scrambled pieces. The lines to them are plain, as Android 2 is too old for today's secure ones, so the scrambling is all there is, and all that's needed.
 */
final class Far {
    private static final String[] HOSTS = {"mqtt.eclipseprojects.io", "broker.hivemq.com", "broker.emqx.io"}; private static final int PORT = 1883, PIECE = 16000, WINDOW = 12; static final long MOST = 12L * 1048576;
    // ---------- numbers: 14 digits, the same as in public/line.js ----------
    /** Countries 1 to 200: code | name | half of the world | time zones. */
    static List<String[]> countries; static void load(android.content.Context c) { if (countries != null) return; try { InputStream i = c.getAssets().open("countries.txt"); List<String[]> l = new ArrayList<String[]>(); for (String s : Util.read(i).trim().split("\n")) l.add(s.split("\\|")); i.close(); countries = l; } catch (IOException e) { throw new IllegalStateException(e); } }
    static int guess() { String tz = TimeZone.getDefault().getID(), c = Locale.getDefault().getCountry(); for (int i = 0; i < 200; i++) if ((" " + countries.get(i)[3] + " ").contains(" " + tz + " ")) return i + 1; for (int i = 0; i < 200; i++) if (countries.get(i)[0].equals(c)) return i + 1; return 0; }
    static String three(int n) { return String.format(Locale.US, "%03d", n); }
    /** All but the last digit, which is the address. ZERO!! only has @shake!!.apk, so that's always 1. own: keep these six digits. */
    static String newNumber(int country, String own) { if (own == null) { int n; do n = get(Curve.random(4), 0) & 0x7fffffff; while (n >= 2147000000); own = String.format(Locale.US, "%06d", n % 1000000); } return countries.get(country - 1)[2] + three(country) + String.format(Locale.US, "%02d", Math.abs(TimeZone.getDefault().getRawOffset()) / 3600000) + own; }
    static String cleanNumber(String s) { s = s.replaceAll("[^0-9]", ""); if (!s.matches("[12][12][0-9]{11}[123]")) return ""; int c = countryOf(s); return c >= 1 && c <= 200 ? s : ""; }
    static String showNumber(String s) { return s.replaceAll("^(.{5})(.{9})$", "$1/$2"); }
    static int countryOf(String s) { return Integer.parseInt(s.substring(2, 5)); }

    /** What's remembered: my number, its key, the friends it found me and who I blocked. Any thread. */
    static final class Book {
        private final android.content.SharedPreferences prefs; private JSONObject o;
        Book(android.content.SharedPreferences p) { prefs = p; try { o = new JSONObject(p.getString("line", "{}")); } catch (Exception e) { o = new JSONObject(); } }
        private void save() { prefs.edit().putString("line", o.toString()).commit(); }
        synchronized String number() { return o.optString("number"); } synchronized void number(String n) { Core.put(o, "number", n); save(); }
        synchronized Curve key() { String k = o.optString("key"); if (k.length() > 0) return new Curve(k, unhex(o.optString("pub"))); Curve c = new Curve(); Core.put(o, "key", c.secret()); Core.put(o, "pub", Util.hex(c.pub)); save(); return c; }
        synchronized List<JSONObject> friends() { List<JSONObject> l = new ArrayList<JSONObject>(); JSONArray a = o.optJSONArray("friends"); for (int i = 0; a != null && i < a.length(); i++) l.add(a.optJSONObject(i)); return l; }
        private void friends(List<JSONObject> l) { Core.put(o, "friends", new JSONArray(l)); save(); }
        synchronized void add(JSONObject f) { List<JSONObject> l = new ArrayList<JSONObject>(); l.add(f); for (JSONObject x : friends()) if (!x.optString("k").equals(f.optString("k")) && l.size() < 50) l.add(x); block(f.optString("k"), false); friends(l); }
        synchronized void drop(String id) { List<JSONObject> l = new ArrayList<JSONObject>(); for (JSONObject x : friends()) if (!x.optString("id").equals(id)) l.add(x); friends(l); }
        synchronized boolean friend(String k) { for (JSONObject x : friends()) if (x.optString("k").equals(k) && !x.optBoolean("left")) return true; return false; }
        /** I left them, or not after all. The room stays until they've heard it. */
        synchronized void left(String id, boolean yes) { List<JSONObject> l = friends(); for (JSONObject x : l) if (x.optString("id").equals(id)) Core.put(x, "left", yes ? true : null); friends(l); }
        synchronized boolean knows(String n) { n = n.substring(0, 13); if (n.equals(number())) return true; for (JSONObject x : friends()) if (x.optString("number").startsWith(n) && !x.optBoolean("left")) return true; return false; }
        synchronized boolean blocked(String k) { return (" " + o.optString("blocked") + " ").contains(" " + k + " "); }
        synchronized void block(String k, boolean yes) { String s = (" " + o.optString("blocked") + " ").replace(" " + k + " ", " ").trim(); if (yes) s = (k + " " + s).trim(); if (s.length() > 26200) s = s.substring(0, 26199); Core.put(o, "blocked", s); save(); }
    }

    private final File incoming; private final Lan.Listener out; private final Handler main = new Handler(Looper.getMainLooper()); private final String dev; final Book book; volatile JSONObject me = new JSONObject(); // me: id, name and hue, for who I call
    private volatile Run run; private final Map<String, Peer> up = new ConcurrentHashMap<String, Peer>();
    Far(File incoming, String dev, Book book, Lan.Listener out) { this.book = book; this.incoming = incoming; this.dev = dev; this.out = out; }
    private void event(final Run r, final String what, final String a, final String b, final double n) { main.post(() -> { if (run == r) out.event(what, a, b, n); }); }
    boolean has(String ep) { return up.containsKey(ep); }
    void start() { if (run != null) return; final Run r = run = new Run(); r.begin(); }
    void dial(String number) { Run r = run; if (r != null) r.go(() -> r.dial(number)); }
    void hang() { Run r = run; if (r != null) r.go(() -> r.hang(false)); }
    void answer(String id, String say) { Run r = run; if (r != null) r.go(() -> r.answer(id, say)); }
    void forget(String id) { List<String> k = new ArrayList<String>(); for (JSONObject f : book.friends()) if (f.optString("id").equals(id)) k.add(f.optString("k")); book.drop(id); Run r = run; if (r != null) r.go(() -> { for (String s : k) { Room m = r.rooms.remove(s); if (m != null) m.close(); } }); }
    void renumber(String n) { book.number(n); Run r = run; if (r != null) r.go(() -> r.listen()); }
    void stop() { Run r = run; if (r == null) return; run = null; r.close(); List<String> all = new ArrayList<String>(up.keySet()); up.clear(); for (String s : all) out.event("down", s, null, 0); }
    void allow(String ep, boolean yes) { Peer p = up.get(ep); if (p != null) p.ok = yes; }
    void send(final String ep, final String text) { final Run r = run; if (r != null) r.go(() -> { Peer p = up.get(ep); if (p != null && p.up) p.home.word(p, "m" + text); }); }
    String sendFile(final String ep, final File f) {
        final Run r = run; final String id = Util.hex(Curve.random(8)); if (r == null) return id; final InputStream in; final long size = f.length();
        try { in = size > MOST ? null : new FileInputStream(f); } catch (IOException e) { return id; } // opened now, as the file may be thrown away meanwhile
        r.go(() -> {
            Peer p = up.get(ep); if (p == null || !p.up) { shut(in); return; } if (in == null) { p.home.word(p, "s{\"nofile\":\"" + id + "\"}"); event(r, "toobig", String.valueOf(MOST / 1048576), null, 0); return; }
            byte[] head = new byte[12]; System.arraycopy(unhex(id), 0, head, 0, 8); put(head, 8, (int) size); p.files.send(new SequenceInputStream(new ByteArrayInputStream(head), in), size + 12);
        }); return id;
    }

    private static void shut(Closeable c) { try { if (c != null) c.close(); } catch (IOException ignored) {} }
    private static byte[] unhex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16); return b; }
    private static void put(byte[] b, int at, int n) { b[at] = (byte) (n >>> 24); b[at + 1] = (byte) (n >>> 16); b[at + 2] = (byte) (n >>> 8); b[at + 3] = (byte) n; }
    private static int get(byte[] b, int at) { return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255; }
    private static byte[] join(byte[]... all) { int n = 0; for (byte[] b : all) n += b.length; byte[] o = new byte[n]; n = 0; for (byte[] b : all) { System.arraycopy(b, 0, o, n, b.length); n += b.length; } return o; }
    private static byte[] cut(byte[] b, int from, int to) { byte[] o = new byte[to - from]; System.arraycopy(b, from, o, 0, o.length); return o; }

    private static class Peer { Room home; String sid, dev, mine = Util.hex(Curve.random(8)), theirs; boolean up; volatile boolean ok; long heard; Relay via; Lane words, files; }

    /** Puts pieces back in order and sends lost ones again. Messages and files each have their own. */
    private abstract class Lane {
        final int n; private final Peer p; private final LinkedList<Object[]> queue = new LinkedList<Object[]>(); private final TreeMap<Integer, Object[]> wait = new TreeMap<Integer, Object[]>(); private final Map<Integer, byte[]> held = new HashMap<Integer, byte[]>(); private int seq, next;
        Lane(int n, Peer p) { this.n = n; this.p = p; }
        abstract void piece(byte[] b, boolean last);
        void send(InputStream in, long size) { queue.add(new Object[]{in, size}); pump(); }
        /** Read a little at a time, so a video never has to fit in an old phone's memory. */
        void pump() {
            while (!queue.isEmpty() && wait.size() < WINDOW) {
                Object[] q = queue.getFirst(); InputStream in = (InputStream) q[0]; long left = (Long) q[1]; int k = (int) Math.min(PIECE, left), at = 0; byte[] b = new byte[6 + k];
                try { for (int got; at < k && (got = in.read(b, 6 + at, k - at)) > 0; ) at += got; } catch (IOException e) { Log.w("zero", "read", e); } // what can't be read arrives as zeros rather than never
                b[0] = (byte) n; put(b, 1, seq); q[1] = left -= k; if (left <= 0) { b[5] = 1; queue.removeFirst(); shut(in); } wait.put(seq++, new Object[]{b, System.currentTimeMillis()}); p.home.put(p, b);
            }
        }
        void ack(int to) { while (!wait.isEmpty() && wait.firstKey() < to) wait.remove(wait.firstKey()); pump(); }
        void nudge() { int k = 0; long now = System.currentTimeMillis(); for (Object[] o : wait.values()) if (now - (Long) o[1] > 4000) { o[1] = now; p.home.put(p, (byte[]) o[0]); if (++k > 5) break; } }
        void hear(byte[] b) {
            if (b.length < 6) return; int s = get(b, 1); if (s >= next && s < next + 100) held.put(s, b); for (byte[] h; (h = held.remove(next)) != null; next++) piece(cut(h, 6, h.length), h[5] == 1);
            byte[] a = new byte[5]; a[0] = (byte) (n | 128); put(a, 1, next); p.home.put(p, a);
        }
        void close() { for (Object[] q : queue) shut((InputStream) q[0]); queue.clear(); }
    }

    private static byte[] sha(byte[]... all) { try { return MessageDigest.getInstance("SHA-256").digest(join(all)); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    private static boolean hex(String s, int n) { return s.length() == n && s.matches("[0-9a-f]+"); }
    /** What's sealed with the same secret words can only be opened, or changed, by someone who has them. */
    private static class Lock {
        private final Gcm key; Lock(String words) { try { key = new Gcm(unhex(Util.sha(words))); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
        byte[] seal(byte[] b) { try { byte[] iv = Curve.random(12); return join(iv, key.seal(iv, b)); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
        byte[] open(byte[] d) { if (d.length < 28) return null; try { return key.unseal(cut(d, 0, 12), cut(d, 12, d.length)); } catch (GeneralSecurityException e) { return null; } }
        JSONObject read(byte[] d) { byte[] b = open(d); try { return b == null ? null : new JSONObject(new String(b, "UTF-8")); } catch (Exception e) { return null; } }
    }
    /** Where a number rings. */
    private static class Door extends Lock { final String topic; Door(String n) { super("number:" + n + ":key"); topic = "shk/n/" + Util.sha("number:" + n + ":topic").substring(0, 32); } }
    /** What two keys make together: see between() in line.js. */
    private static class Both {
        final String room, secret; final Lock box; final JSONArray pics = new JSONArray();
        Both(Curve mine, String k, boolean calling, String n1, String n2) throws GeneralSecurityException {
            byte[] both = mine.shared(unhex(k)); String me = Util.hex(mine.pub), pair = me.compareTo(k) < 0 ? me + ":" + k : k + ":" + me; room = Util.hex(sha(both, Util.bytes(pair + ":room"))).substring(0, 32); secret = Util.hex(sha(both, Util.bytes(pair + ":friend"))); box = new Lock(Util.hex(sha(both, Util.bytes(pair + ":who"))));
            byte[] s = sha(both, Util.bytes((calling ? me + ":" + k : k + ":" + me) + ":" + n1 + ":" + n2 + ":stickers")); for (int i = 0; i < 3; i++) pics.put(Thing.STICKERS.get((int) ((get(s, i * 4) & 0xffffffffL) % 18)));
        }
    }
    private static class Ring { String id, number, promise, n = Util.hex(Curve.random(8)), k, x, said, step = "ring"; Door door; Both s; JSONObject who; long at, heard; boolean shown, busy; }
    private interface Heard { void got(byte[] d, Relay r); }

    /** From being switched on to being switched off. Everything happens on its one thread. */
    private class Run {
        final List<Relay> relays = new ArrayList<Relay>(); final Map<String, Heard> topics = new ConcurrentHashMap<String, Heard>(); final Map<String, Room> rooms = new HashMap<String, Room>(); // friend's key -> our room
        private final ScheduledExecutorService work = Executors.newSingleThreadScheduledExecutor(); private int n; private Boolean told; volatile boolean closed; private Curve mine; private String pub; private Door door; private Ring call; private final LinkedHashMap<String, Ring> calls = new LinkedHashMap<String, Ring>(); private final Map<String, Long> refused = new HashMap<String, Long>();
        void begin() {
            topics.put("shk/" + Util.hex(Curve.random(16)), (d, r) -> {}); for (String h : HOSTS) { Relay r = new Relay(this, h); relays.add(r); new Thread(r, "relay").start(); }
            go(() -> { mine = book.key(); pub = Util.hex(mine.pub); for (JSONObject f : book.friends()) join(f); listen(); }); work.scheduleWithFixedDelay(safe(() -> tick()), 1000, 1000, TimeUnit.MILLISECONDS);
        }
        private Runnable safe(Runnable r) { return () -> { try { r.run(); } catch (RuntimeException e) { Log.w("zero", "far", e); } }; }
        void go(Runnable r) { try { work.execute(safe(r)); } catch (RejectedExecutionException ignored) {} }
        void close() { go(() -> { hang(true); for (Room m : rooms.values()) m.close(); closed = true; for (Relay r : relays) r.end(); }); work.shutdown(); }
        void lines() { boolean on = false; for (Relay r : relays) on |= r.on; if (told == null || told != on) { told = on; event(this, "online", on ? "yes" : null, null, 0); } }
        void upped(Relay r) { lines(); for (Room m : rooms.values()) m.tell("here", null, r, null); if (call != null) again(r); }
        void listen(Heard h, String... all) { for (String t : all) { topics.put(t, h); for (Relay r : relays) r.listen(t, true); } }
        void quiet(String... all) { for (String t : all) { topics.remove(t); for (Relay r : relays) r.listen(t, false); } }
        void say(String topic, byte[] d, Relay only) { for (Relay r : relays) if (r.on && (only == null || r == only)) r.say(topic, d); }
        void join(JSONObject f) { String k = f.optString("k"); if (!rooms.containsKey(k)) rooms.put(k, new Room(this, f.optString("room"))); }
        void tick() {
            n++; int every = Math.min(16, Math.max(8, rooms.size() * 2)); for (Room m : rooms.values()) m.tick(n % every == 0); long now = System.currentTimeMillis(); if (call != null && now - call.at >= 3000) { call.at = now; again(null); }
            for (Ring c : new ArrayList<Ring>(calls.values())) if (now - c.heard > 20000) { calls.remove(c.id); if (c.shown) event(this, "unring", c.id, null, 0); }
        }

        // ---------- numbers ----------
        void listen() { String n = book.number(); if (door != null) quiet(door.topic); door = null; if (n.length() == 0) return; final Door d = door = new Door(n); listen((b, r) -> rung(d, b, r), d.topic); }
        private void put(Door d, String topic, JSONObject o, Relay r) { say(topic, d.seal(Util.bytes(o.toString())), r); }
        private String who(Both s, String id, String side) { JSONObject m = me; return Util.hex(s.box.seal(Util.bytes(Mesh.o("call", id, "side", side, "id", m.optString("id"), "name", m.optString("name"), "hue", m.optInt("hue"), "number", book.number() + "1").toString()))); }
        private JSONObject reveal(Both s, String x, String id, String side) {
            if (x.length() > 2000 || x.length() % 2 != 0 || !hex(x, x.length())) return null; JSONObject w = s.box.read(unhex(x)); if (w == null || !w.optString("call").equals(id) || !w.optString("side").equals(side) || !hex(w.optString("id"), 16) || w.optString("id").equals(me.optString("id"))) return null;
            String n = Mesh.name(w.optString("name")); return Mesh.o("id", w.optString("id"), "name", n.length() == 0 ? "Someone" : n, "hue", Math.abs(w.optInt("hue") % 6), "number", cleanNumber(w.optString("number")));
        }
        private void befriend(String k, Both s, JSONObject w) { JSONObject f = Mesh.o("k", k, "room", s.room, "id", w.optString("id"), "name", w.optString("name"), "number", w.optString("number")); book.add(f); event(this, "friend", Mesh.o("id", w.optString("id"), "name", w.optString("name"), "hue", w.optInt("hue"), "secret", s.secret).toString(), null, 0); join(f); }
        private void calling(String at, Ring c, JSONObject w) { event(this, "calling", Mesh.o("at", at, "number", c.number, "pics", c.s == null ? null : c.s.pics, "id", w == null ? null : w.optString("id"), "name", w == null ? null : w.optString("name")).toString(), null, 0); }
        void dial(String number) { hang(true); final Ring c = call = new Ring(); c.id = Util.hex(Curve.random(8)); c.number = number; c.at = System.currentTimeMillis(); c.door = new Door(number.substring(0, 13)); c.promise = Util.sha(pub + ":" + c.n); calling("ring", c, null); listen((d, r) -> replied(c, d), c.door.topic + "/" + c.id); again(null); }
        private void again(Relay r) { Ring c = call; put(c.door, c.door.topic, c.step.equals("ring") ? Mesh.o("t", "ring", "id", c.id, "c", c.promise) : Mesh.o("t", "open", "id", c.id, "k", pub, "n", c.n, "x", c.x), r); }
        void hang(boolean quiet) { Ring c = call; if (c == null) return; call = null; put(c.door, c.door.topic, Mesh.o("t", "hang", "id", c.id), null); quiet(c.door.topic + "/" + c.id); if (!quiet) calling("", c, null); }
        private void replied(Ring c, byte[] d) {
            JSONObject m = c.door.read(d); if (m == null || call != c || !c.id.equals(m.optString("id"))) return; String t = m.optString("t"), k = m.optString("k");
            if (t.equals("pick") && c.s == null && hex(k, 130) && hex(m.optString("n"), 16) && !k.equals(pub)) { try { c.s = new Both(mine, k, true, c.n, m.optString("n")); } catch (GeneralSecurityException e) { return; } c.k = k; c.x = who(c.s, c.id, "caller"); c.step = "open"; c.at = System.currentTimeMillis(); again(null); calling("wait", c, null); }
            else if (c.s != null && t.equals("yes")) { JSONObject w = reveal(c.s, m.optString("x"), c.id, "callee"); if (w == null) return; over(c); if (w.optString("number").length() == 0) Core.put(w, "number", c.number); befriend(c.k, c.s, w); calling("yes", c, w); }
            else if (c.s != null && t.equals("no")) { over(c); calling("no", c, null); }
        }
        private void over(Ring c) { call = null; quiet(c.door.topic + "/" + c.id); }
        private void back(Door d, String id, Relay r, String t, Ring c) { put(d, d.topic + "/" + id, t.equals("pick") ? Mesh.o("t", t, "id", id, "k", pub, "n", c.n) : Mesh.o("t", t, "id", id, "x", t.equals("yes") ? c.x : null), r); }
        private void rung(Door d, byte[] b, Relay r) {
            JSONObject m = d.read(b); if (m == null || d != door) return; String id = m.optString("id"), t = m.optString("t"), k = m.optString("k"); if (!hex(id, 16)) return; Ring c = calls.get(id); long now = System.currentTimeMillis();
            if (t.equals("ring") && hex(m.optString("c"), 64)) {
                if (c == null) { if (calls.size() >= 40) { String old = null; for (Ring o : calls.values()) if (!o.shown) { old = o.id; break; } if (old == null) return; calls.remove(old); } c = new Ring(); c.id = id; c.promise = m.optString("c"); calls.put(id, c); }
                c.heard = now; if (c.promise.equals(m.optString("c"))) back(d, id, r, "pick", c);
            } else if (c == null) return;
            else if (t.equals("hang")) { calls.remove(id); if (c.shown) event(this, "unring", id, null, 0); }
            else if (t.equals("open")) {
                c.heard = now; if (c.said != null) { if (!c.said.equals("block")) back(d, id, r, c.said, c); return; } if (c.shown || c.busy || !hex(k, 130) || !hex(m.optString("n"), 16) || k.equals(pub)) return;
                if (!Util.sha(k + ":" + m.optString("n")).equals(c.promise)) { calls.remove(id); return; }
                if (c.s == null) { c.busy = true; try { c.s = new Both(mine, k, false, m.optString("n"), c.n); } catch (GeneralSecurityException e) { return; } JSONObject w = reveal(c.s, m.optString("x"), id, "caller"); if (w == null) return; c.busy = false; c.x = who(c.s, id, "callee"); c.who = w; c.k = k; c.door = d; }
                int asking = 0; for (Ring o : calls.values()) if (o.shown) asking++; Long no = refused.get(k);
                if (book.blocked(k)) c.said = "block"; // they're never told
                else if (book.friend(k)) { c.said = "yes"; back(d, id, null, "yes", c); } // already a friend, who lost me
                else if (no != null && now - no < 60000) { c.said = "no"; back(d, id, null, "no", c); }
                else if (asking < 3) { c.shown = true; event(this, "ring", Mesh.o("id", id, "name", c.who.optString("name"), "hue", c.who.optInt("hue"), "number", c.who.optString("number"), "pics", c.s.pics).toString(), null, 0); } // or else they ask again in a moment
            }
        }
        void answer(String id, String say) {
            Ring c = calls.get(id); if (c == null || !c.shown) return; c.shown = false; c.said = say; if (!say.equals("block")) back(c.door, id, null, say, c);
            if (say.equals("yes")) { String n = c.who.optString("number"); if (call != null && n.length() > 0 && call.number.startsWith(n.substring(0, 13))) hang(false); befriend(c.k, c.s, c.who); } else { refused.put(c.k, System.currentTimeMillis()); if (say.equals("block")) book.block(c.k, true); }
        }
    }

    /** One friend's room, as in far.js. */
    private class Room {
        final Run home; final Lock key; final String topic, sid = Util.hex(Curve.random(8)); final Map<String, Peer> peers = new HashMap<String, Peer>(); final Set<String> dead = new HashSet<String>();
        Room(Run home, String room) { this.home = home; key = new Lock(room + ":key"); topic = "shk/" + Util.sha(room + ":topic").substring(0, 32); home.listen((d, r) -> opened(d, r), topic, topic + "/" + sid); tell("here", null, null, null); }
        void close() { tell("bye", null, null, null); for (Peer p : new ArrayList<Peer>(peers.values())) lose(p); home.quiet(topic, topic + "/" + sid); }
        void tick(boolean here) { if (here) tell("here", null, null, null); long now = System.currentTimeMillis(); for (Peer p : new ArrayList<Peer>(peers.values())) if (now - p.heard > 40000) lose(p); else if (p.up) { p.words.nudge(); p.files.nudge(); } }
        void tell(String t, String to, Relay only, Peer p) { home.say(to == null ? topic : topic + "/" + to, key.seal(join(new byte[1], Util.bytes(Mesh.o("t", t, "mine", p == null ? null : p.mine, "theirs", p == null ? null : p.theirs, "up", p == null ? null : p.up, "sid", sid, "dev", dev).toString()))), only); }
        void opened(byte[] d, Relay r) {
            byte[] b = key.open(d); if (b == null || b.length == 0) return; // not from this room
            if (b[0] == 1) { if (b.length < 22) return; Peer p = peers.get(Util.hex(cut(b, 1, 9))); if (p == null || !p.up || !p.mine.equals(Util.hex(cut(b, 9, 17)))) return; p.heard = System.currentTimeMillis(); byte[] k = cut(b, 17, b.length); Lane l = (k[0] & 127) == 1 ? p.files : p.words; if ((k[0] & 128) != 0) l.ack(get(k, 1)); else l.hear(k); return; }
            JSONObject m; try { m = new JSONObject(new String(b, 1, b.length - 1, "UTF-8")); } catch (Exception e) { return; } String s = m.optString("sid"), t = m.optString("t"), mine = m.optString("mine"); if (!s.matches("[0-9a-f]{16}") || s.equals(sid) || dead.contains(s)) return;
            Peer p = peers.get(s); if (t.equals("bye")) { dead.add(s); if (p != null) lose(p); return; }
            if (t.equals("hi") && !mine.matches("[0-9a-f]{16}")) return; if (p != null && t.equals("hi") && p.theirs != null && !p.theirs.equals(mine)) { lose(p); p = null; } // they started over
            if (p == null) { for (Peer o : new ArrayList<Peer>(peers.values())) if (o.dev.equals(m.optString("dev"))) { dead.add(o.sid); lose(o); } p = new Peer(); p.home = this; p.sid = s; p.dev = m.optString("dev"); peers.put(s, p); }
            p.heard = System.currentTimeMillis(); if (p.via == null || !p.via.on) p.via = r; if (t.equals("here")) { if (!p.up) tell("hi", s, r, p); return; }
            p.theirs = mine; boolean same = p.mine.equals(m.optString("theirs")), first = !p.up && same; boolean deaf = p.up && m.has("up") && !m.optBoolean("up"); if (first) ready(p); if (first || !same || deaf) tell("hi", s, r, p); // also when they missed my last one
        }
        void ready(final Peer p) {
            p.up = true;
            p.words = new Lane(0, p) { private ByteArrayOutputStream all = new ByteArrayOutputStream(); void piece(byte[] b, boolean last) {
                if (all.size() < 4 * 1048576) all.write(b, 0, b.length); if (!last) return; String s; try { s = new String(all.toByteArray(), "UTF-8"); } catch (UnsupportedEncodingException e) { return; } all = new ByteArrayOutputStream();
                if (s.startsWith("m")) event(home, "msg", p.sid, s.substring(1), 0); else try { String f = new JSONObject(s.substring(1)).optString("nofile"); if (f.length() > 0) event(home, "file", f, null, 0); } catch (Exception ignored) {} // the rest is about going browser to browser
            } };
            p.files = new Lane(1, p) { private OutputStream o; private String id; private long size, got, told; void piece(byte[] b, boolean last) {
                int from = 0; if (id == null) { if (b.length < 12) return; id = Util.hex(cut(b, 0, 8)); size = get(b, 8) & 0xffffffffL; got = 0; from = 12; try { o = size > Lan.MAX_FILE ? null : new FileOutputStream(new File(incoming, id)); } catch (IOException e) { o = null; } }
                got += b.length - from; if (o != null) try { if (got > size) throw new IOException("more than it said"); o.write(b, from, b.length - from); } catch (IOException e) { shut(o); o = null; }
                if (last) { shut(o); boolean ok = o != null && got == size && p.ok; if (!ok) new File(incoming, id).delete(); event(home, "file", id, null, ok ? 1 : 0); id = null; o = null; } else { long now = System.currentTimeMillis(); if (now - told > 300) { told = now; event(home, "progress", id, null, Math.min(.99, (double) got / size)); } }
            } void close() { super.close(); shut(o); } };
            up.put(p.sid, p); event(home, "up", p.sid, null, 0);
        }
        void lose(Peer p) { peers.remove(p.sid); if (!p.up) return; p.up = false; p.words.close(); p.files.close(); main.post(() -> { if (run == home && up.remove(p.sid) != null) out.event("down", p.sid, null, 0); }); }
        void word(Peer p, String s) { byte[] b = Util.bytes(s); p.words.send(new ByteArrayInputStream(b), b.length); }
        void put(Peer p, byte[] b) { Relay r = p.via != null && p.via.on ? p.via : null; if (r == null) for (Relay o : home.relays) if (o.on) { r = o; break; } if (r != null) r.say(topic + "/" + p.sid, key.seal(join(new byte[]{1}, unhex(sid), unhex(p.theirs), b))); }
    }

    /** Just enough MQTT 3.1.1: join, listen, say. Comes back by itself when the line drops. */
    private class Relay implements Runnable {
        final Run home; final String host; volatile boolean on; private volatile Socket sock; private final BlockingQueue<byte[]> mail = new LinkedBlockingQueue<byte[]>(400);
        Relay(Run home, String host) { this.home = home; this.host = host; }
        private byte[] frame(int head, byte[] body) { ByteArrayOutputStream o = new ByteArrayOutputStream(body.length + 5); o.write(head); int n = body.length; do { o.write(n & 127 | (n > 127 ? 128 : 0)); n >>= 7; } while (n > 0); o.write(body, 0, body.length); return o.toByteArray(); }
        private byte[] str(String s) { byte[] b = Util.bytes(s); return join(new byte[]{(byte) (b.length >> 8), (byte) b.length}, b); }
        void say(String topic, byte[] d) { mail.offer(frame(0x30, join(str(topic), d))); } // when it's too full, the lanes send it again later
        void listen(String t, boolean yes) { mail.offer(frame(yes ? 0x82 : 0xa2, join(new byte[]{0, 1}, str(t), new byte[yes ? 1 : 0]))); } // before the line is there, run() asks for everything anyway
        void end() { mail.offer(new byte[0]); main.postDelayed(() -> drop(), 1500); }
        private void drop() { Socket s = sock; if (s != null) new Thread(() -> { try { s.close(); } catch (IOException ignored) {} }).start(); }
        @Override public void run() {
            int tries = 0;
            while (!home.closed) {
                final Socket s = sock = new Socket(); Thread pen = null; final boolean[] over = {false};
                try {
                    s.connect(new InetSocketAddress(InetAddress.getByName(host), PORT), 12000); s.setTcpNoDelay(true); s.setSoTimeout(60000); final DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 16384)); final OutputStream o = s.getOutputStream();
                    o.write(frame(0x10, join(str("MQTT"), new byte[]{4, 2, 0, 40}, str("s" + Util.hex(Curve.random(10)))))); o.flush(); mail.clear();
                    while (!home.closed) {
                        int type = in.readUnsignedByte() >> 4, n = 0, k = 0, b; do { b = in.readUnsignedByte(); n |= (b & 127) << k; k += 7; } while ((b & 128) != 0 && k < 28); if (n > 65536) throw new IOException("big"); final byte[] d = new byte[n]; in.readFully(d);
                        if (type == 2) { if (n < 2 || d[1] != 0) throw new IOException("refused"); for (String t : home.topics.keySet()) o.write(frame(0x82, join(new byte[]{0, 1}, str(t), new byte[1]))); o.flush(); }
                        else if (type == 9 && !on) {
                            on = true; tries = 0; home.go(() -> home.upped(Relay.this));
                            pen = new Thread(() -> { try { while (!over[0]) { byte[] m = mail.poll(25, TimeUnit.SECONDS); if (m != null && m.length == 0) break; o.write(m == null ? new byte[]{(byte) 0xc0, 0} : m); if (mail.isEmpty()) o.flush(); } } catch (Exception ignored) {} try { s.close(); } catch (IOException ignored) {} }, "pen"); pen.start();
                        } else if (type == 3 && n > 2) { final int t = 2 + ((d[0] & 255) << 8 | d[1] & 255); if (t < n) { final Heard h = home.topics.get(new String(d, 2, t - 2, "UTF-8")); if (h != null) home.go(() -> h.got(cut(d, t, d.length), this)); } }
                    }
                } catch (IOException e) { Log.i("zero", "relay " + host + ": " + e); } catch (RuntimeException e) { Log.w("zero", "relay", e); }
                over[0] = true; if (pen != null) pen.interrupt(); boolean was = on; on = false; try { s.close(); } catch (IOException ignored) {} if (was || tries == 0) home.go(() -> home.lines());
                if (!home.closed) try { Thread.sleep(Math.min(30000, 1000 << Math.min(5, tries++))); } catch (InterruptedException e) { return; }
            }
        }
    }
}
