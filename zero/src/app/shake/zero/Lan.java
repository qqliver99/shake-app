package app.shake.zero;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Finds everyone with SHAKE!! open on the same Wi-Fi, by Bluetooth (Blue.java), or both, and links to them. Speaks exactly like a Mac does (mac/app/lan.js), because phones with SHAKE!! listen for Macs. */
class Lan {
    interface Listener { void event(String what, String a, String b, double n); }
    private static final int PORT = 53117, DOOR = 7425, TEXT = 1, START = 2, CHUNK = 3, END = 4, CANCEL = 5, PING = 0, BIG = 4 * 1048576;
    static final long MAX_FILE = 60L * 1048576;
    private final Context context; private final File incoming; private final Listener out; private final Handler main = new Handler(Looper.getMainLooper());
    private final String tag = Util.hex(Curve.random(8));
    private final Map<String, Link> links = new ConcurrentHashMap<String, Link>(); private final Map<String, Object> trying = new ConcurrentHashMap<String, Object>(), allowed = new ConcurrentHashMap<String, Object>();
    private volatile Run run; private WifiManager.MulticastLock lock;

    final Far far; // friends far away, next to everyone who's close by
    Lan(Context c, File incoming, String dev, Far.Book book, Listener out) { context = c.getApplicationContext(); this.incoming = incoming; this.out = out; far = new Far(incoming, dev, book, out); }
    private void event(final Run r, final String what, final String a, final String b, final double n) { main.post(() -> { if (run == r) out.event(what, a, b, n); }); }
    boolean on() { return run != null; }
    void start(String how) {
        if (run != null) return; final Run r = run = new Run(!how.equals("blue"), !how.equals("wifi")); r.begin(); if (!r.wifi) return;
        try { lock = ((WifiManager) context.getSystemService(Context.WIFI_SERVICE)).createMulticastLock("shake"); lock.setReferenceCounted(false); lock.acquire(); } catch (RuntimeException e) { Log.w("zero", "lock", e); }
        r.go(() -> r.listen());
    }
    void stop() {
        Run r = run; if (r == null) return; run = null; r.close();
        for (Link l : new ArrayList<Link>(links.values())) { l.close(); out.event("down", l.who, null, 0); }
        links.clear(); trying.clear(); allowed.clear(); try { if (lock != null) lock.release(); } catch (RuntimeException ignored) {} lock = null;
    }
    void allow(String ep, boolean yes) { if (far.has(ep)) { far.allow(ep, yes); return; } if (yes && links.containsKey(ep)) allowed.put(ep, ep); else allowed.remove(ep); }
    void send(String ep, String text) { if (far.has(ep)) { far.send(ep, text); return; } Link l = links.get(ep); if (l != null) { byte[] b = Util.bytes(text); l.write(TEXT, b, b.length, null); } }
    String sendFile(String ep, File f) {
        if (far.has(ep)) return far.sendFile(ep, f);
        final Link l = links.get(ep); if (l == null) return "0"; final long size = f.length(); long n = 0; for (byte b : Curve.random(6)) n = n << 8 | b & 255; final long id = n + 1;
        try { final InputStream in = new FileInputStream(f); l.sending.put(String.valueOf(id), ""); l.files.execute(() -> l.pump(id, in, size)); return String.valueOf(id); } catch (Exception e) { return "0"; }
    }

    private static Wire wire(final Socket s) { return new Wire() {
        public InputStream in() throws IOException { s.setTcpNoDelay(true); return s.getInputStream(); } public OutputStream out() throws IOException { return s.getOutputStream(); }
        public void timeout(int ms) throws IOException { s.setSoTimeout(ms); } public void close() { try { s.close(); } catch (IOException ignored) {} } public boolean slow() { return false; }
    }; }
    private class Run {
        final boolean wifi; final Blue blue; String told;
        Run(boolean wifi, boolean by) { this.wifi = wifi; blue = by ? new Blue(context, w -> new Link(this, w, null).run()) : null; }
        void begin() {
            go(() -> more()); go(() -> more()); if (blue != null) blue.start();
            go(() -> { while (!closed) { try { if (blue != null) { String s = blue.check(); if (!s.equals(told)) event(this, "blue", told = s, null, 0); } long now = System.currentTimeMillis(); for (Link l : links.values()) { if (now - l.heard > 12000) l.close(); else l.write(PING, new byte[0], 0, null); } } catch (RuntimeException e) { Log.w("zero", "beat", e); } nap(2000); } });
        }
        final ExecutorService pool = Executors.newCachedThreadPool(); volatile boolean closed; ServerSocket server; DatagramSocket udp;
        final Map<String, Object[]> found = new ConcurrentHashMap<String, Object[]>(); // tag -> address, port, last heard, first heard
        private final LinkedList<Curve> keys = new LinkedList<Curve>(); // made ahead: on a 2009 phone one takes a moment
        Curve key() { synchronized (keys) { if (!keys.isEmpty()) { go(() -> more()); return keys.removeFirst(); } } return new Curve(); }
        void more() { Curve c = new Curve(); synchronized (keys) { keys.add(c); } }
        void go(Runnable r) { try { pool.execute(r); } catch (RejectedExecutionException ignored) {} }
        void close() { closed = true; if (blue != null) blue.stop(); try { if (server != null) server.close(); } catch (IOException ignored) {} if (udp != null) udp.close(); pool.shutdownNow(); }
        void nap(int ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { closed = true; } }
        void listen() {
            try {
                try { server = new ServerSocket(DOOR); } catch (IOException taken) { server = new ServerSocket(0); }
                MulticastSocket m = new MulticastSocket(null); m.setReuseAddress(true); m.bind(new InetSocketAddress(PORT)); m.setBroadcast(true); udp = m; // this kind can share the number with SHAKE!! on the same phone
                if (closed) { close(); return; }
            } catch (IOException e) { Log.w("zero", "listen", e); event(this, "offline", null, null, 0); return; }
            go(() -> { while (!closed) try { final Socket s = server.accept(); go(() -> new Link(this, wire(s), null).run()); } catch (IOException e) { if (closed) return; nap(500); } });
            go(() -> { while (!closed) { try { tick(); } catch (Exception e) { Log.w("zero", "tick", e); } nap(2000); } });
            byte[] b = new byte[1024];
            while (!closed) try { DatagramPacket p = new DatagramPacket(b, b.length); udp.receive(p); hear(p); } catch (Exception e) { if (closed) return; nap(200); }
        }
        byte[] hello() throws Exception { return Util.bytes(new JSONObject().put("app", "shake").put("v", 1).put("tag", tag).put("kind", "mac").put("port", server.getLocalPort()).toString()); }
        void shout(byte[] b, InetAddress to, int port) { try { udp.send(new DatagramPacket(b, b.length, to, port)); } catch (IOException ignored) {} }
        void tick() throws Exception {
            byte[] b = hello(); Set<String> to = places(); for (String a : to) shout(b, InetAddress.getByName(a), PORT); // numbers, so nothing is looked up
            event(this, "wifi", to.isEmpty() ? null : "yes", null, 0);
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Object[]> f : found.entrySet()) {
                final String t = f.getKey(); final Object[] v = f.getValue(); if (now - (Long) v[2] > 9000) { found.remove(t); continue; }
                if (links.containsKey(t) || trying.containsKey(t)) continue;
                if (tag.compareTo(t) > 0 && "mac".equals(v[4]) && now - (Long) v[3] < 6000) continue; // phones are rung right away; between Macs and ZEROs the lower tag rings
                trying.put(t, t); go(() -> { Socket s = new Socket(); try { s.connect(new InetSocketAddress((InetAddress) v[0], (Integer) v[1]), 5000); new Link(this, wire(s), t).run(); } catch (Exception e) { try { s.close(); } catch (IOException ignored) {} } finally { trying.remove(t); } });
            }
        }
        void hear(DatagramPacket p) throws Exception {
            JSONObject m = new JSONObject(new String(p.getData(), 0, p.getLength(), "UTF-8")); String t = m.optString("tag"); int port = m.optInt("port");
            if (!"shake".equals(m.optString("app")) || m.optInt("v") != 1 || tag.equals(t) || !t.matches("[0-9a-f]{16}") || port < 1 || port > 65535) return;
            long now = System.currentTimeMillis(); Object[] old = found.get(t); found.put(t, new Object[]{p.getAddress(), port, now, old == null ? now : old[3], m.optString("kind")});
            if (old == null) shout(hello(), p.getAddress(), p.getPort()); // some networks only carry this one way
        }
        /** Everywhere on this network to shout at: everyone at once, and the router, which is the friend's phone when it makes the Wi-Fi. */
        Set<String> places() {
            Set<String> to = new LinkedHashSet<String>();
            try { // works all the way back; newer Androids hide it
                BufferedReader r = new BufferedReader(new FileReader("/proc/net/route"), 4096); String line; r.readLine();
                while ((line = r.readLine()) != null) {
                    String[] c = line.trim().split("\\s+"); if (c.length < 8 || c[0].matches("(rmnet|ppp|pdp|ccmni|tun|lo|ccinet|usb_rmnet).*")) continue; // never over mobile data
                    long net = flip(c[1]), gate = flip(c[2]), mask = flip(c[7]); if (net == 0 && gate != 0) to.add(ip(gate)); else if (net != 0 && mask != 0xffffffffL) to.add(ip(net | ~mask & 0xffffffffL));
                }
                r.close();
            } catch (Exception ignored) {}
            try { int g = ((WifiManager) context.getSystemService(Context.WIFI_SERVICE)).getDhcpInfo().gateway; if (g != 0) to.add(ip(Integer.reverseBytes(g) & 0xffffffffL)); } catch (RuntimeException ignored) {}
            if (Build.VERSION.SDK_INT >= 9) New.broadcasts(to);
            return to;
        }
        private long flip(String hex) { return Integer.reverseBytes((int) Long.parseLong(hex, 16)) & 0xffffffffL; }
        private String ip(long n) { return (n >> 24 & 255) + "." + (n >> 16 & 255) + "." + (n >> 8 & 255) + "." + (n & 255); }
    }

    private class Link {
        final Run home; final Wire sock; final String expect; String who; volatile long heard = System.currentTimeMillis(); private volatile boolean gone;
        private Gcm write, read; private OutputStream o;
        final ExecutorService voice = Executors.newSingleThreadExecutor(), files = Executors.newSingleThreadExecutor(); final Map<String, String> sending = new ConcurrentHashMap<String, String>();
        private final Semaphore room = new Semaphore(4); // pieces waiting at once: messages don't queue behind a whole video, and memory stays small
        private final Map<String, Object[]> arriving = new HashMap<String, Object[]>(); // id -> stream, size, so far, last told
        Link(Run home, Wire s, String expect) { this.home = home; sock = s; this.expect = expect; }
        void close() { gone = true; sock.close(); voice.shutdown(); files.shutdownNow(); }
        /** True when this person was linked already. */
        boolean run() {
            final Runnable late = () -> { if (who == null) home.go(() -> close()); }; main.postDelayed(late, 15000); boolean twin = false;
            try {
                sock.timeout(8000); DataInputStream i = new DataInputStream(new BufferedInputStream(sock.in(), 16384)); o = sock.out();
                Curve mine = home.key(); byte[] hi = Util.bytes(new JSONObject().put("v", 1).put("tag", tag).put("kind", "mac").put("pub", Util.to64(mine.pub)).toString()), all = new byte[hi.length + 4];
                all[2] = (byte) (hi.length >> 8); all[3] = (byte) hi.length; System.arraycopy(hi, 0, all, 4, hi.length); o.write(all); o.flush();
                JSONObject m = new JSONObject(new String(frame(i, 4096), "UTF-8")); String t = m.getString("tag"); byte[] them = Util.from64(m.getString("pub"));
                if (m.getInt("v") != 1 || !t.matches("[0-9a-f]{16}") || t.equals(tag) || expect != null && !expect.equals(t)) return false;
                byte[] shared = mine.shared(them); write = new Gcm(key(shared, mine.pub, them)); read = new Gcm(key(shared, them, mine.pub));
                synchronized (links) { if (home.closed || links.containsKey(t)) return twin = !home.closed; who = t; links.put(t, this); }
                sock.timeout(20000); event(home, "up", t, null, 0);
                while (!gone) { byte[] f = frame(i, BIG); heard = System.currentTimeMillis(); take(read.open(f)); }
            } catch (Exception e) { if (!(e instanceof IOException)) Log.w("zero", "link", e); }
            finally {
                main.removeCallbacks(late); close(); for (String id : new ArrayList<String>(arriving.keySet())) finish(id, false);
                if (who != null) { synchronized (links) { if (links.get(who) == this) links.remove(who); } allowed.remove(who); Object[] f = home.found.get(who); if (f != null) f[3] = System.currentTimeMillis(); event(home, "down", who, null, 0); if (home.blue != null && !home.closed) home.blue.wake(); }
            }
            return twin;
        }
        private byte[] frame(DataInputStream i, int most) throws IOException { int n = i.readInt(); if (n < 0 || n > most) throw new IOException("size"); byte[] b = new byte[n]; for (int at = 0; at < n; ) { int k = i.read(b, at, n - at); if (k < 0) throw new EOFException(); at += k; heard = System.currentTimeMillis(); } return b; }
        private byte[] key(byte[] shared, byte[] from, byte[] to) throws GeneralSecurityException { MessageDigest d = MessageDigest.getInstance("SHA-256"); d.update(Util.bytes("shake-lan-1")); d.update(shared); d.update(from); return d.digest(to); }
        void write(final int type, final byte[] data, final int n, final Runnable after) {
            try { voice.execute(() -> { try { if (!gone) { o.write(write.lock(type, data, 0, n)); o.flush(); } } catch (Exception e) { close(); } finally { if (after != null) after.run(); } }); }
            catch (RejectedExecutionException e) { if (after != null) after.run(); }
        }
        private void id(int type, String id) { byte[] b = Util.bytes(id); write(type, b, b.length, null); }
        void pump(long id, InputStream in, long size) {
            String name = String.valueOf(id); final int most = sock.slow() ? 2048 : 32768; // small pieces over Bluetooth, so messages can slip in
            try {
                try {
                    byte[] s = Util.bytes(new JSONObject().put("id", name).put("size", size).toString()); write(START, s, s.length, null);
                    while (sending.containsKey(name) && !gone) { byte[] b = new byte[8 + most]; int k = in.read(b, 8, most); if (k <= 0) break; for (int i = 0; i < 8; i++) b[i] = (byte) (id >>> 56 - 8 * i); room.acquire(); write(CHUNK, b, 8 + k, () -> room.release()); }
                    if (sending.remove(name) != null) id(END, name);
                } finally { in.close(); }
            } catch (Exception e) { id(CANCEL, name); }
        }
        private void take(byte[] b) throws Exception {
            int type = b[0]; if (type == PING) return; String text = type == CHUNK ? null : new String(b, 1, b.length - 1, "UTF-8");
            if (type == TEXT) event(home, "msg", who, text, 0);
            else if (type == START) {
                JSONObject m = new JSONObject(text); String id = m.getString("id"); long size = m.getLong("size"); if (!id.matches("\\d{1,18}") || arriving.containsKey(id)) return;
                for (int i = 0; i < 40 && !allowed.containsKey(who) && !gone; i++) Thread.sleep(50); // the yes may still be on its way through a slow phone
                File f = new File(incoming, id); if (!allowed.containsKey(who) || size < 0 || size > MAX_FILE || f.exists()) { id(CANCEL, id); return; }
                arriving.put(id, new Object[]{new FileOutputStream(f), size, 0L, 0L});
            } else if (type == CHUNK) {
                long n = 0; for (int i = 1; i < 9; i++) n = n << 8 | b[i] & 255; String id = String.valueOf(n); Object[] w = arriving.get(id); if (w == null) return;
                long so = (Long) w[2] + b.length - 9, now = System.currentTimeMillis(); if (so > (Long) w[1]) { finish(id, false); return; }
                try { ((OutputStream) w[0]).write(b, 9, b.length - 9); } catch (IOException full) { id(CANCEL, id); finish(id, false); return; }
                w[2] = so; if (now - (Long) w[3] > 250) { w[3] = now; event(home, "progress", id, null, (double) so / Math.max(1, (Long) w[1])); }
            } else if (type == END) { Object[] w = arriving.get(text); if (w != null) finish(text, w[1].equals(w[2])); }
            else if (type == CANCEL) { if (sending.remove(text) == null && arriving.containsKey(text)) finish(text, false); }
        }
        private void finish(String id, boolean ok) { Object[] w = arriving.remove(id); try { ((OutputStream) w[0]).close(); } catch (IOException e) { ok = false; } if (!ok) new File(incoming, id).delete(); event(home, "file", id, null, ok ? 1 : 0); }
    }
}
