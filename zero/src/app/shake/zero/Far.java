package app.shake.zero;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/**
 * Friends far away, over the internet. Speaks exactly like public/far.js, but always through the relays: old phones can't go browser to browser.
 * The relays are public (MQTT) and only see scrambled pieces. The lines to them are plain, as Android 2 is too old for today's secure ones, so the scrambling with the room's code is all there is, and all that's needed.
 */
final class Far {
    private static final String[] HOSTS = {"mqtt.eclipseprojects.io", "broker.hivemq.com", "broker.emqx.io"}; private static final int PORT = 1883, PIECE = 16000, WINDOW = 12; static final long MOST = 12L * 1048576;
    private static final String ABC = "abcdefghjkmnpqrstuvwxyz23456789";
    static String newCode() { StringBuilder s = new StringBuilder(); while (s.length() < 16) for (byte b : Curve.random(16)) if ((b & 255) < 248 && s.length() < 16) s.append(ABC.charAt((b & 255) % 31)); return s.toString(); }
    static String cleanCode(String s) { s = s.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", ""); return s.matches("[a-z0-9]{16}|[0-9a-f]{32}") ? s : ""; }
    static String showCode(String s) { return s.toUpperCase(Locale.US).replaceAll("(.{4})(?=.)", "$1-"); }

    private final File incoming; private final Lan.Listener out; private final Handler main = new Handler(Looper.getMainLooper()); private final String dev;
    private volatile Run run; private final Map<String, Peer> up = new ConcurrentHashMap<String, Peer>();
    Far(File incoming, String dev, Lan.Listener out) { this.incoming = incoming; this.dev = dev; this.out = out; }
    private void event(final Run r, final String what, final String a, final String b, final double n) { main.post(() -> { if (run == r) out.event(what, a, b, n); }); }
    boolean has(String ep) { return up.containsKey(ep); }
    void start(String room) { if (run != null) return; try { final Run r = run = new Run(room); r.begin(); } catch (GeneralSecurityException e) { Log.w("zero", "far", e); } }
    void stop() { Run r = run; if (r == null) return; run = null; r.close(); List<String> all = new ArrayList<String>(up.keySet()); up.clear(); for (String s : all) out.event("down", s, null, 0); }
    void allow(String ep, boolean yes) { Peer p = up.get(ep); if (p != null) p.ok = yes; }
    void send(final String ep, final String text) { final Run r = run; if (r != null) r.go(() -> { Peer p = r.peers.get(ep); if (p != null && p.up) r.word(p, "m" + text); }); }
    String sendFile(final String ep, final File f) {
        final Run r = run; final String id = Util.hex(Curve.random(8)); if (r == null) return id; final InputStream in; final long size = f.length();
        try { in = size > MOST ? null : new FileInputStream(f); } catch (IOException e) { return id; } // opened now, as the file may be thrown away meanwhile
        r.go(() -> {
            Peer p = r.peers.get(ep); if (p == null || !p.up) { shut(in); return; } if (in == null) { r.word(p, "s{\"nofile\":\"" + id + "\"}"); event(r, "toobig", String.valueOf(MOST / 1048576), null, 0); return; }
            byte[] head = new byte[12]; System.arraycopy(unhex(id), 0, head, 0, 8); put(head, 8, (int) size); p.files.send(new SequenceInputStream(new ByteArrayInputStream(head), in), size + 12);
        }); return id;
    }

    private static void shut(Closeable c) { try { if (c != null) c.close(); } catch (IOException ignored) {} }
    private static byte[] unhex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16); return b; }
    private static void put(byte[] b, int at, int n) { b[at] = (byte) (n >>> 24); b[at + 1] = (byte) (n >>> 16); b[at + 2] = (byte) (n >>> 8); b[at + 3] = (byte) n; }
    private static int get(byte[] b, int at) { return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255; }
    private static byte[] join(byte[]... all) { int n = 0; for (byte[] b : all) n += b.length; byte[] o = new byte[n]; n = 0; for (byte[] b : all) { System.arraycopy(b, 0, o, n, b.length); n += b.length; } return o; }
    private static byte[] cut(byte[] b, int from, int to) { byte[] o = new byte[to - from]; System.arraycopy(b, from, o, 0, o.length); return o; }

    private static class Peer { String sid, dev, mine = Util.hex(Curve.random(8)), theirs; boolean up; volatile boolean ok; long heard; Relay via; Lane words, files; }

    /** Puts pieces back in order and sends lost ones again. Messages and files each have their own. */
    private abstract class Lane {
        final int n; private final Run r; private final Peer p; private final LinkedList<Object[]> queue = new LinkedList<Object[]>(); private final TreeMap<Integer, Object[]> wait = new TreeMap<Integer, Object[]>(); private final Map<Integer, byte[]> held = new HashMap<Integer, byte[]>(); private int seq, next;
        Lane(int n, Run r, Peer p) { this.n = n; this.r = r; this.p = p; }
        abstract void piece(byte[] b, boolean last);
        void send(InputStream in, long size) { queue.add(new Object[]{in, size}); pump(); }
        /** Read a little at a time, so a video never has to fit in an old phone's memory. */
        void pump() {
            while (!queue.isEmpty() && wait.size() < WINDOW) {
                Object[] q = queue.getFirst(); InputStream in = (InputStream) q[0]; long left = (Long) q[1]; int k = (int) Math.min(PIECE, left), at = 0; byte[] b = new byte[6 + k];
                try { for (int got; at < k && (got = in.read(b, 6 + at, k - at)) > 0; ) at += got; } catch (IOException e) { Log.w("zero", "read", e); } // what can't be read arrives as zeros rather than never
                b[0] = (byte) n; put(b, 1, seq); q[1] = left -= k; if (left <= 0) { b[5] = 1; queue.removeFirst(); shut(in); } wait.put(seq++, new Object[]{b, System.currentTimeMillis()}); r.put(p, b);
            }
        }
        void ack(int to) { while (!wait.isEmpty() && wait.firstKey() < to) wait.remove(wait.firstKey()); pump(); }
        void nudge() { int k = 0; long now = System.currentTimeMillis(); for (Object[] o : wait.values()) if (now - (Long) o[1] > 4000) { o[1] = now; r.put(p, (byte[]) o[0]); if (++k > 5) break; } }
        void hear(byte[] b) {
            if (b.length < 6) return; int s = get(b, 1); if (s >= next && s < next + 100) held.put(s, b); for (byte[] h; (h = held.remove(next)) != null; next++) piece(cut(h, 6, h.length), h[5] == 1);
            byte[] a = new byte[5]; a[0] = (byte) (n | 128); put(a, 1, next); r.put(p, a);
        }
        void close() { for (Object[] q : queue) shut((InputStream) q[0]); queue.clear(); }
    }

    private class Run {
        final Gcm key; final String topic, sid = Util.hex(Curve.random(8)); final Map<String, Peer> peers = new HashMap<String, Peer>(); final Set<String> dead = new HashSet<String>(); final List<Relay> relays = new ArrayList<Relay>();
        private final ScheduledExecutorService work = Executors.newSingleThreadScheduledExecutor(); private int n; private Boolean told; volatile boolean closed; // everything about peers happens on this one thread
        Run(String room) throws GeneralSecurityException { key = new Gcm(unhex(Util.sha(room + ":key"))); topic = "shk/" + Util.sha(room + ":topic").substring(0, 32); }
        void begin() { for (String h : HOSTS) { Relay r = new Relay(this, h); relays.add(r); new Thread(r, "relay").start(); } work.scheduleWithFixedDelay(safe(() -> tick()), 1000, 1000, TimeUnit.MILLISECONDS); }
        private Runnable safe(Runnable r) { return () -> { try { r.run(); } catch (RuntimeException e) { Log.w("zero", "far", e); } }; }
        void go(Runnable r) { try { work.execute(safe(r)); } catch (RejectedExecutionException ignored) {} }
        void close() { go(() -> { tell("bye", null, null, null); for (Peer p : peers.values()) if (p.up) { p.words.close(); p.files.close(); } closed = true; for (Relay r : relays) r.end(); }); work.shutdown(); }
        void lines() { boolean on = false; for (Relay r : relays) on |= r.on; if (told == null || told != on) { told = on; event(this, "online", on ? "yes" : null, null, 0); } }
        void tick() {
            if (++n % 8 == 0) tell("here", null, null, null); long now = System.currentTimeMillis();
            for (Peer p : new ArrayList<Peer>(peers.values())) if (now - p.heard > 40000) lose(p); else if (p.up) { p.words.nudge(); p.files.nudge(); }
        }
        byte[] seal(byte[] b) { try { byte[] iv = Curve.random(12); return join(iv, key.seal(iv, b)); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
        void tell(String t, String to, Relay only, Peer p) {
            byte[] d = seal(join(new byte[1], Util.bytes(Mesh.o("t", t, "mine", p == null ? null : p.mine, "theirs", p == null ? null : p.theirs, "up", p == null ? null : p.up, "sid", sid, "dev", dev).toString())));
            for (Relay r : relays) if (r.on && (only == null || r == only)) r.say(to == null ? topic : topic + "/" + to, d);
        }
        void opened(byte[] d, Relay r) {
            if (d.length < 29) return; byte[] b; try { b = key.unseal(cut(d, 0, 12), cut(d, 12, d.length)); } catch (GeneralSecurityException e) { return; } // not from this room
            if (b[0] == 1) { if (b.length < 22) return; Peer p = peers.get(Util.hex(cut(b, 1, 9))); if (p == null || !p.up || !p.mine.equals(Util.hex(cut(b, 9, 17)))) return; p.heard = System.currentTimeMillis(); byte[] k = cut(b, 17, b.length); Lane l = (k[0] & 127) == 1 ? p.files : p.words; if ((k[0] & 128) != 0) l.ack(get(k, 1)); else l.hear(k); return; }
            JSONObject m; try { m = new JSONObject(new String(b, 1, b.length - 1, "UTF-8")); } catch (Exception e) { return; } String s = m.optString("sid"), t = m.optString("t"), mine = m.optString("mine"); if (!s.matches("[0-9a-f]{16}") || s.equals(sid) || dead.contains(s)) return;
            Peer p = peers.get(s); if (t.equals("bye")) { dead.add(s); if (p != null) lose(p); return; }
            if (t.equals("hi") && !mine.matches("[0-9a-f]{16}")) return; if (p != null && t.equals("hi") && p.theirs != null && !p.theirs.equals(mine)) { lose(p); p = null; } // they started over
            if (p == null) { for (Peer o : new ArrayList<Peer>(peers.values())) if (o.dev.equals(m.optString("dev"))) { dead.add(o.sid); lose(o); } p = new Peer(); p.sid = s; p.dev = m.optString("dev"); peers.put(s, p); }
            p.heard = System.currentTimeMillis(); if (p.via == null || !p.via.on) p.via = r; if (t.equals("here")) { if (!p.up) tell("hi", s, r, p); return; }
            p.theirs = mine; boolean same = p.mine.equals(m.optString("theirs")), first = !p.up && same; boolean deaf = p.up && m.has("up") && !m.optBoolean("up"); if (first) ready(p); if (first || !same || deaf) tell("hi", s, r, p); // also when they missed my last one
        }
        void ready(final Peer p) {
            p.up = true;
            p.words = new Lane(0, this, p) { private ByteArrayOutputStream all = new ByteArrayOutputStream(); void piece(byte[] b, boolean last) {
                if (all.size() < 4 * 1048576) all.write(b, 0, b.length); if (!last) return; String s; try { s = new String(all.toByteArray(), "UTF-8"); } catch (UnsupportedEncodingException e) { return; } all = new ByteArrayOutputStream();
                if (s.startsWith("m")) event(Run.this, "msg", p.sid, s.substring(1), 0); else try { String f = new JSONObject(s.substring(1)).optString("nofile"); if (f.length() > 0) event(Run.this, "file", f, null, 0); } catch (Exception ignored) {} // the rest is about going browser to browser
            } };
            p.files = new Lane(1, this, p) { private OutputStream o; private String id; private long size, got, told; void piece(byte[] b, boolean last) {
                int from = 0; if (id == null) { if (b.length < 12) return; id = Util.hex(cut(b, 0, 8)); size = get(b, 8) & 0xffffffffL; got = 0; from = 12; try { o = size > Lan.MAX_FILE ? null : new FileOutputStream(new File(incoming, id)); } catch (IOException e) { o = null; } }
                got += b.length - from; if (o != null) try { if (got > size) throw new IOException("more than it said"); o.write(b, from, b.length - from); } catch (IOException e) { shut(o); o = null; }
                if (last) { shut(o); boolean ok = o != null && got == size && p.ok; if (!ok) new File(incoming, id).delete(); event(Run.this, "file", id, null, ok ? 1 : 0); id = null; o = null; } else { long now = System.currentTimeMillis(); if (now - told > 300) { told = now; event(Run.this, "progress", id, null, Math.min(.99, (double) got / size)); } }
            } void close() { super.close(); shut(o); } };
            up.put(p.sid, p); event(this, "up", p.sid, null, 0);
        }
        void lose(Peer p) { peers.remove(p.sid); if (!p.up) return; p.up = false; p.words.close(); p.files.close(); main.post(() -> { if (run == Run.this && up.remove(p.sid) != null) out.event("down", p.sid, null, 0); }); }
        void word(Peer p, String s) { byte[] b = Util.bytes(s); p.words.send(new ByteArrayInputStream(b), b.length); }
        void put(Peer p, byte[] b) { Relay r = p.via != null && p.via.on ? p.via : null; if (r == null) for (Relay o : relays) if (o.on) { r = o; break; } if (r != null) r.say(topic + "/" + p.sid, seal(join(new byte[]{1}, unhex(sid), unhex(p.theirs), b))); }
    }

    /** Just enough MQTT 3.1.1: join, listen, say. Comes back by itself when the line drops. */
    private class Relay implements Runnable {
        final Run home; final String host; volatile boolean on; private volatile Socket sock; private final BlockingQueue<byte[]> mail = new LinkedBlockingQueue<byte[]>(400);
        Relay(Run home, String host) { this.home = home; this.host = host; }
        private byte[] frame(int head, byte[] body) { ByteArrayOutputStream o = new ByteArrayOutputStream(body.length + 5); o.write(head); int n = body.length; do { o.write(n & 127 | (n > 127 ? 128 : 0)); n >>= 7; } while (n > 0); o.write(body, 0, body.length); return o.toByteArray(); }
        private byte[] str(String s) { byte[] b = Util.bytes(s); return join(new byte[]{(byte) (b.length >> 8), (byte) b.length}, b); }
        void say(String topic, byte[] d) { mail.offer(frame(0x30, join(str(topic), d))); } // when it's too full, the lanes send it again later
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
                        if (type == 2) { if (n < 2 || d[1] != 0) throw new IOException("refused"); o.write(frame(0x82, join(new byte[]{0, 1}, str(home.topic), new byte[1], str(home.topic + "/" + home.sid), new byte[1]))); o.flush(); }
                        else if (type == 9 && !on) {
                            on = true; tries = 0; home.go(() -> { home.lines(); home.tell("here", null, Relay.this, null); });
                            pen = new Thread(() -> { try { while (!over[0]) { byte[] m = mail.poll(25, TimeUnit.SECONDS); if (m != null && m.length == 0) break; o.write(m == null ? new byte[]{(byte) 0xc0, 0} : m); if (mail.isEmpty()) o.flush(); } } catch (Exception ignored) {} try { s.close(); } catch (IOException ignored) {} }, "pen"); pen.start();
                        } else if (type == 3 && n > 2) { final int t = 2 + ((d[0] & 255) << 8 | d[1] & 255); if (t < n) home.go(() -> home.opened(cut(d, t, d.length), this)); }
                    }
                } catch (IOException e) { Log.i("zero", "relay " + host + ": " + e); } catch (RuntimeException e) { Log.w("zero", "relay", e); }
                over[0] = true; if (pen != null) pen.interrupt(); boolean was = on; on = false; try { s.close(); } catch (IOException ignored) {} if (was || tries == 0) home.go(() -> home.lines());
                if (!home.closed) try { Thread.sleep(Math.min(30000, 1000 << Math.min(5, tries++))); } catch (InterruptedException e) { return; }
            }
        }
    }
}
