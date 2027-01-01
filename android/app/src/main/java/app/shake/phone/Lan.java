package app.shake.phone;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.JSONObject;

/** Links to Macs with SHAKE!! open, on the same Wi-Fi or by Bluetooth (Blue.java), whichever the Mac is set to. Phones find each other with Radio instead. The other end is mac/app/lan.js, and everything after the first hello is encrypted. */
class Lan {
    static final String MARK = "lan:"; // how these links are told apart from the radio's
    private static final int PORT = 53117, TEXT = 1, START = 2, CHUNK = 3, END = 4, CANCEL = 5, PING = 0, BIG = 4 * 1048576;
    private static final long MAX_FILE = 60L * 1048576; private static final String GROUP = "239.255.83.72";
    private final Context context; private final File incoming; private final Radio.Listener out;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String tag = String.format("%016x", new SecureRandom().nextLong());
    private final Map<String, Link> links = new ConcurrentHashMap<>(); private final Set<String> trying = ConcurrentHashMap.newKeySet(), allowed = ConcurrentHashMap.newKeySet();
    private volatile Run run; // everything that's open right now; a new one each time it starts
    private WifiManager.MulticastLock lock;

    Lan(Context c, File incoming, Radio.Listener out) { context = c.getApplicationContext(); this.incoming = incoming; this.out = out; }
    private void event(Run r, Object... a) { main.post(() -> { if (run == r) out.event(a); }); }

    void start() {
        if (run != null) return; Run r = run = new Run();
        try { WifiManager w = context.getSystemService(WifiManager.class); lock = w.createMulticastLock("shake"); lock.setReferenceCounted(false); lock.acquire(); } catch (RuntimeException e) { Log.w("shake", "lan lock", e); }
        r.go(r::listen);
    }
    void stop() {
        Run r = run; if (r == null) return; run = null; r.close();
        for (Link l : new ArrayList<>(links.values())) { l.close(); out.event("down", l.ep()); }
        links.clear(); trying.clear(); allowed.clear(); try { if (lock != null) lock.release(); } catch (RuntimeException ignored) {} lock = null;
    }
    private Link link(String ep) { return links.get(ep.substring(MARK.length())); }
    void allow(String ep, boolean yes) { if (yes && link(ep) != null) allowed.add(ep); else allowed.remove(ep); }
    void send(String ep, String text) { Link l = link(ep); if (l != null) l.write(TEXT, text.getBytes(StandardCharsets.UTF_8)); }
    /** Opens the file before returning, so the page may delete it once it's on its way. */
    String sendFile(String ep, File f) throws IOException {
        Link l = link(ep); if (l == null) return "0";
        long id = 1 + (new SecureRandom().nextLong() & 0xffffffffffffL) % 0xfffffffffff0L; InputStream in = new FileInputStream(f); long size = f.length();
        l.sending.add(String.valueOf(id)); l.files.execute(() -> l.pump(id, in, size)); return String.valueOf(id);
    }

    /** What a link runs over. */
    interface Wire { InputStream in() throws IOException; OutputStream out() throws IOException; void timeout(int ms) throws IOException; void close(); boolean slow(); }
    private static Wire wire(Socket s) { return new Wire() {
        @Override public InputStream in() throws IOException { s.setTcpNoDelay(true); return s.getInputStream(); }
        @Override public OutputStream out() throws IOException { return s.getOutputStream(); }
        @Override public void timeout(int ms) throws IOException { s.setSoTimeout(ms); }
        @Override public void close() { try { s.close(); } catch (IOException ignored) {} }
        @Override public boolean slow() { return false; }
    }; }
    /** From start() to stop(). */
    private class Run {
        final ExecutorService pool = Executors.newCachedThreadPool(); volatile boolean closed; ServerSocket server; MulticastSocket udp; final Blue blue = new Blue(context, w -> go(() -> new Link(this, w, null).run()));
        final Map<String, Object[]> found = new ConcurrentHashMap<>(); // tag -> address, port, last heard, first heard
        void go(Runnable r) { try { pool.execute(r); } catch (RejectedExecutionException ignored) {} }
        void close() { closed = true; blue.stop(); try { if (server != null) server.close(); } catch (IOException ignored) {} if (udp != null) udp.close(); pool.shutdownNow(); }
        void listen() {
            blue.start(); go(() -> { while (!closed) { blue.check(); for (Link l : links.values()) { if (System.currentTimeMillis() - l.heard > 12000) l.close(); else l.write(PING, new byte[0]); } nap(2000); } });
            try {
                server = new ServerSocket(0); udp = new MulticastSocket(null); udp.setReuseAddress(true); udp.bind(new InetSocketAddress(PORT)); udp.setBroadcast(true); udp.setTimeToLive(1);
                if (closed) { close(); return; }
            } catch (IOException e) { Log.w("shake", "lan", e); return; }
            go(() -> { while (!closed) try { Socket s = server.accept(); go(() -> new Link(this, wire(s), null).run()); } catch (IOException e) { if (closed) return; nap(500); } });
            go(() -> { while (!closed) { try { tick(); } catch (Exception e) { Log.w("shake", "lan tick", e); } nap(2000); } });
            byte[] b = new byte[1024];
            while (!closed) try { DatagramPacket p = new DatagramPacket(b, b.length); udp.receive(p); hear(p); } catch (Exception e) { if (closed) return; nap(200); }
        }
        void nap(int ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { closed = true; } }
        byte[] hello() throws Exception { return new JSONObject().put("app", "shake").put("v", 1).put("tag", tag).put("kind", "phone").put("port", server.getLocalPort()).toString().getBytes(StandardCharsets.UTF_8); }
        /** Wi-Fi even when it has no internet and the phone would rather use mobile data. */
        void onWifi(DatagramSocket u, Socket s) throws IOException {
            ConnectivityManager c = context.getSystemService(ConnectivityManager.class);
            for (Network n : c.getAllNetworks()) { NetworkCapabilities k = c.getNetworkCapabilities(n); if (k == null || !k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue; if (u != null) n.bindSocket(u); if (s != null) n.bindSocket(s); return; }
        }
        String joined = ""; DatagramSocket voice;
        void tick() throws Exception {
            List<InterfaceAddress> all = new ArrayList<>(); List<NetworkInterface> on = new ArrayList<>(); StringBuilder key = new StringBuilder();
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || n.isPointToPoint()) continue;
                for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) { all.add(a); on.add(n); key.append(a.getAddress()); }
            }
            if (!key.toString().equals(joined)) { // again after changing Wi-Fi
                joined = key.toString(); for (NetworkInterface n : on) try { udp.joinGroup(new InetSocketAddress(GROUP, PORT), n); } catch (IOException ignored) {}
                if (voice != null) voice.close(); voice = new DatagramSocket(); voice.setBroadcast(true); try { onWifi(voice, null); } catch (Exception ignored) {}
            }
            byte[] b = hello(); if (voice != null) for (InterfaceAddress a : all) try { voice.send(new DatagramPacket(b, b.length, a.getBroadcast(), PORT)); } catch (IOException ignored) {}
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Object[]> f : found.entrySet()) {
                String t = f.getKey(); Object[] v = f.getValue();
                if (now - (Long) v[2] > 9000) { found.remove(t); continue; }
                if (links.containsKey(t) || now - (Long) v[3] < 6000 || !trying.add(t)) continue; // the Mac rings first
                go(() -> { try { Socket s = new Socket(); try { onWifi(null, s); } catch (Exception ignored) {} s.connect(new InetSocketAddress((InetAddress) v[0], (Integer) v[1]), 5000); new Link(this, wire(s), t).run(); } catch (Exception ignored) {} finally { trying.remove(t); } });
            }
            if (closed && voice != null) voice.close();
        }
        void hear(DatagramPacket p) throws Exception {
            JSONObject m = new JSONObject(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8)); String t = m.optString("tag"); int port = m.optInt("port");
            if (!"shake".equals(m.optString("app")) || m.optInt("v") != 1 || !"mac".equals(m.optString("kind")) || !t.matches("[0-9a-f]{16}") || port < 1 || port > 65535) return;
            long now = System.currentTimeMillis(); Object[] old = found.get(t); found.put(t, new Object[]{p.getAddress(), port, now, old == null ? now : old[3]});
            if (old == null) { byte[] b = hello(); DatagramSocket v = voice; if (v != null) v.send(new DatagramPacket(b, b.length, p.getAddress(), PORT)); } // some networks only carry this one way
        }
    }

    private class Link {
        final Run home; final Wire sock; final String expect; String who; volatile long heard = System.currentTimeMillis(); private volatile boolean gone;
        private SecretKeySpec write, read; private long sent, got; private DataOutputStream o;
        final ExecutorService voice = Executors.newSingleThreadExecutor(), files = Executors.newCachedThreadPool(); final Set<String> sending = ConcurrentHashMap.newKeySet();
        private final Semaphore room = new Semaphore(8); // file pieces waiting at once, so messages don't queue behind a whole video
        private final Map<String, Object[]> arriving = new HashMap<>(); // id -> stream, size, so far, last told
        Link(Run home, Wire s, String expect) { this.home = home; sock = s; this.expect = expect; }
        String ep() { return MARK + who; }
        void close() { gone = true; sock.close(); voice.shutdown(); files.shutdownNow(); }

        void run() {
            try {
                sock.timeout(6000); o = new DataOutputStream(new BufferedOutputStream(sock.out(), 1 << 17));
                DataInputStream i = new DataInputStream(new BufferedInputStream(new FilterInputStream(sock.in()) { @Override public int read(byte[] b, int at, int n) throws IOException { int k = super.read(b, at, n); heard = System.currentTimeMillis(); return k; } }, 1 << 17));
                KeyPairGenerator g = KeyPairGenerator.getInstance("EC"); g.initialize(new ECGenParameterSpec("secp256r1")); KeyPair mine = g.generateKeyPair(); byte[] pub = point((ECPublicKey) mine.getPublic());
                byte[] hi = new JSONObject().put("v", 1).put("tag", tag).put("kind", "phone").put("pub", Base64.encodeToString(pub, Base64.NO_WRAP)).toString().getBytes(StandardCharsets.UTF_8);
                o.writeInt(hi.length); o.write(hi); o.flush();
                JSONObject m = new JSONObject(new String(frame(i, 4096), StandardCharsets.UTF_8)); String t = m.getString("tag"); byte[] them = Base64.decode(m.getString("pub"), Base64.DEFAULT);
                if (m.getInt("v") != 1 || !"mac".equals(m.getString("kind")) || !t.matches("[0-9a-f]{16}") || expect != null && !expect.equals(t)) return;
                KeyAgreement k = KeyAgreement.getInstance("ECDH"); k.init(mine.getPrivate()); k.doPhase(KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(at(them), ((ECPublicKey) mine.getPublic()).getParams())), true); byte[] shared = k.generateSecret();
                write = key(shared, pub, them); read = key(shared, them, pub); who = t;
                if (home.closed || links.putIfAbsent(t, this) != null) return;
                sock.timeout(15000); event(home, "up", ep());
                while (!gone) { byte[] f = frame(i, BIG); take(open(f)); }
            } catch (Exception e) { if (!(e instanceof IOException)) Log.w("shake", "lan link", e); }
            finally {
                close(); for (String id : new ArrayList<>(arriving.keySet())) finish(id, false);
                if (who != null && links.remove(who, this)) { allowed.remove(ep()); Object[] f = home.found.get(who); if (f != null) home.found.put(who, new Object[]{f[0], f[1], f[2], System.currentTimeMillis()}); event(home, "down", ep()); }
            }
        }
        private byte[] frame(DataInputStream i, int most) throws IOException { int n = i.readInt(); if (n < 0 || n > most) throw new IOException("size"); byte[] b = new byte[n]; i.readFully(b); return b; }
        private SecretKeySpec key(byte[] shared, byte[] from, byte[] to) throws GeneralSecurityException { MessageDigest d = MessageDigest.getInstance("SHA-256"); d.update("shake-lan-1".getBytes(StandardCharsets.UTF_8)); d.update(shared); d.update(from); return new SecretKeySpec(d.digest(to), "AES"); }
        private Cipher cipher(int mode, SecretKeySpec k, long n) throws GeneralSecurityException { Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(mode, k, new GCMParameterSpec(128, ByteBuffer.allocate(12).putInt(0).putLong(n).array())); return c; }
        private byte[] open(byte[] f) throws GeneralSecurityException { return cipher(Cipher.DECRYPT_MODE, read, got++).doFinal(f); }

        void write(int type, byte[] data) { write(type, data, null); }
        private void write(int type, byte[] data, Runnable after) {
            try { voice.execute(() -> { try { if (gone) return; Cipher c = cipher(Cipher.ENCRYPT_MODE, write, sent++); byte[] a = c.update(new byte[]{(byte) type}), b = c.doFinal(data); int head = a == null ? 0 : a.length; o.writeInt(head + b.length); if (head > 0) o.write(a); o.write(b); o.flush(); } catch (Exception e) { close(); } finally { if (after != null) after.run(); } }); }
            catch (RejectedExecutionException e) { if (after != null) after.run(); }
        }
        void pump(long id, InputStream from, long size) {
            String name = String.valueOf(id); byte[] n = name.getBytes(StandardCharsets.UTF_8);
            try (InputStream in = from) {
                write(START, new JSONObject().put("id", name).put("size", size).toString().getBytes(StandardCharsets.UTF_8)); byte[] b = new byte[sock.slow() ? 2048 : 65536]; int k; // small pieces over Bluetooth, so messages can slip in
                while (sending.contains(name) && !gone && (k = in.read(b)) > 0) { room.acquire(); write(CHUNK, ByteBuffer.allocate(8 + k).putLong(id).put(b, 0, k).array(), room::release); }
                if (sending.remove(name)) write(END, n);
            } catch (Exception e) { write(CANCEL, n); }
        }
        private void take(byte[] b) throws Exception {
            byte[] rest = Arrays.copyOfRange(b, 1, b.length); String text = b[0] == CHUNK ? null : new String(rest, StandardCharsets.UTF_8);
            if (b[0] == TEXT) event(home, "msg", ep(), text);
            else if (b[0] == START) {
                JSONObject m = new JSONObject(text); String id = m.getString("id"); long size = m.getLong("size"); if (!id.matches("\\d{1,18}") || arriving.containsKey(id)) return;
                File f = new File(incoming, id); if (!allowed.contains(ep()) || size < 0 || size > MAX_FILE || f.exists()) { write(CANCEL, rest(id)); return; }
                arriving.put(id, new Object[]{new FileOutputStream(f), size, 0L, 0L});
            } else if (b[0] == CHUNK) {
                String id = String.valueOf(ByteBuffer.wrap(rest).getLong()); Object[] w = arriving.get(id); if (w == null) return; long so = (Long) w[2] + rest.length - 8, now = System.currentTimeMillis();
                if (so > (Long) w[1]) { finish(id, false); return; }
                try { ((OutputStream) w[0]).write(rest, 8, rest.length - 8); } catch (IOException full) { write(CANCEL, rest(id)); finish(id, false); return; }
                w[2] = so; if (now - (Long) w[3] > 80) { w[3] = now; event(home, "progress", id, (double) so / Math.max(1, (Long) w[1])); }
            } else if (b[0] == END) { Object[] w = arriving.get(text); if (w != null) finish(text, w[1].equals(w[2])); }
            else if (b[0] == CANCEL) { if (!sending.remove(text) && arriving.containsKey(text)) finish(text, false); }
        }
        private byte[] rest(String id) { return id.getBytes(StandardCharsets.UTF_8); }
        private void finish(String id, boolean ok) { Object[] w = arriving.remove(id); try { ((OutputStream) w[0]).close(); } catch (IOException e) { ok = false; } if (!ok) new File(incoming, id).delete(); event(home, "file", id, ok); }
    }
    // A public key as 65 bytes: 4, then across and up, 32 each.
    private static byte[] point(ECPublicKey k) { byte[] b = new byte[65]; b[0] = 4; side(k.getW().getAffineX(), b, 1); side(k.getW().getAffineY(), b, 33); return b; }
    private static void side(BigInteger n, byte[] to, int at) { byte[] b = n.toByteArray(); int k = Math.min(32, b.length); System.arraycopy(b, b.length - k, to, at + 32 - k, k); }
    private static ECPoint at(byte[] b) throws GeneralSecurityException { if (b.length != 65 || b[0] != 4) throw new InvalidKeyException(); return new ECPoint(new BigInteger(1, Arrays.copyOfRange(b, 1, 33)), new BigInteger(1, Arrays.copyOfRange(b, 33, 65))); }
}
