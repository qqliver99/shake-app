package app.shake.phone;

import android.content.Context;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.core.location.LocationManagerCompat;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps a direct link open to every phone close by that has SHAKE!! open. Main thread only. */
class Radio {
    interface Listener { void event(Object... args); }
    private static final String SERVICE = "app.shake.phone.v2";
    private static final Strategy STRATEGY = Strategy.P2P_CLUSTER; // any phone can link to any other
    private final ConnectionsClient client;
    private final Context context;
    private final File incoming;
    private final Listener out;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService disk = Executors.newSingleThreadExecutor();
    private final String tag = Long.toHexString(new java.security.SecureRandom().nextLong() | Long.MIN_VALUE); // new every launch, so it can't be used to follow anyone
    private final Map<String, String> found = new HashMap<>();  // endpoint -> its tag
    private final Map<String, Long> foundAt = new HashMap<>();
    private final Set<String> linked = new HashSet<>(), trying = new HashSet<>(), allowed = new HashSet<>();
    private final Map<Long, Payload> files = new HashMap<>();
    private final Set<Long> moving = new HashSet<>();
    private final Map<String, String> tags = new HashMap<>(); // linked endpoint -> its tag
    private final Range range;
    private boolean on, advertising, discovering, quiet, seek;

    Radio(Context c, File incoming, Listener out) { context = c.getApplicationContext(); client = Nearby.getConnectionsClient(context); this.incoming = incoming; this.out = out;
        range = new Range(context, tag, (who, strength) -> { for (String ep : linked) if (who.equals(tags.get(ep))) out.event("range", ep, strength); }); }

    void quiet(boolean yes) { quiet = yes; }
    void seek(boolean yes) { seek = yes; }
    boolean seeking() { return seek; }
    void start() { if (on) return; on = true; main.post(tick); }
    void stop() {
        on = false; main.removeCallbacks(tick); range.stop(); tags.clear();
        client.stopAllEndpoints(); client.stopAdvertising(); client.stopDiscovery();
        advertising = discovering = false; found.clear(); foundAt.clear(); trying.clear(); moving.clear(); files.clear();
        for (String ep : linked) out.event("down", ep);
        linked.clear(); allowed.clear();
    }

    /** Runs every 2 seconds: restarts anything that stopped and links to phones we aren't linked to. */
    private final Runnable tick = new Runnable() { @Override public void run() {
        if (!on) return;
        // With the app closed we only listen, to spare the battery, unless something is waiting to go out.
        boolean look = !quiet || seek;
        if (quiet) range.stop(); else range.start();
        if (!look && discovering) { discovering = false; client.stopDiscovery(); found.clear(); foundAt.clear(); }
        if (!advertising) {
            advertising = true;
            client.startAdvertising(tag, SERVICE, links, new AdvertisingOptions.Builder().setStrategy(STRATEGY).build())
                .addOnSuccessListener(v -> out.event("state", true, ""))
                .addOnFailureListener(e -> { advertising = false; problem(e); });
        }
        if (look && !discovering && moving.isEmpty()) {
            discovering = true;
            client.startDiscovery(SERVICE, seen, new DiscoveryOptions.Builder().setStrategy(STRATEGY).build())
                .addOnSuccessListener(v -> out.event("state", true, ""))
                .addOnFailureListener(e -> { discovering = false; problem(e); });
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<String, String> f : new ArrayList<>(found.entrySet())) {
            String ep = f.getKey();
            if (linked.contains(ep) || trying.contains(ep)) continue;
            // One side asks first so both don't collide; the other steps in if that hasn't worked.
            if (tag.compareTo(f.getValue()) > 0 && now - foundAt.get(ep) < 5000) continue;
            trying.add(ep);
            client.requestConnection(tag, ep, links).addOnFailureListener(e -> { trying.remove(ep); Log.w("shake", "request: " + e.getMessage()); });
            main.postDelayed(() -> trying.remove(ep), 20000);
        }
        main.postDelayed(this, 2000);
    } };

    /** The phone's Location switch, which some Android versions need on before they will look for other phones. */
    boolean locationOn() { LocationManager l = context.getSystemService(LocationManager.class); return l == null || LocationManagerCompat.isLocationEnabled(l); }
    private void problem(Exception e) {
        Log.w("shake", "radio", e);
        String m = String.valueOf(e.getMessage());
        if (m.contains("ALREADY")) return;
        if (m.contains("LOCATION") && !locationOn()) { out.event("location"); return; }
        java.util.regex.Matcher p = java.util.regex.Pattern.compile("PERMISSION_([A-Z_]+)").matcher(m);
        if (p.find()) { out.event("permission", "android.permission." + p.group(1)); return; }
        out.event("state", false, "Turn on Bluetooth and Wi-Fi");
    }

    private final EndpointDiscoveryCallback seen = new EndpointDiscoveryCallback() {
        @Override public void onEndpointFound(String ep, DiscoveredEndpointInfo i) { if (!i.getEndpointName().equals(tag)) { found.put(ep, i.getEndpointName()); foundAt.put(ep, System.currentTimeMillis()); } }
        @Override public void onEndpointLost(String ep) { found.remove(ep); foundAt.remove(ep); }
    };
    private final ConnectionLifecycleCallback links = new ConnectionLifecycleCallback() {
        // Links are open to any nearby SHAKE!! phone; nothing personal but your name moves until both people say yes (see mesh.js).
        @Override public void onConnectionInitiated(String ep, ConnectionInfo i) { tags.put(ep, i.getEndpointName()); if (on) client.acceptConnection(ep, payloads); else client.rejectConnection(ep); }
        @Override public void onConnectionResult(String ep, ConnectionResolution r) {
            trying.remove(ep);
            if (on && r.getStatus().isSuccess() && linked.add(ep)) out.event("up", ep);
        }
        @Override public void onDisconnected(String ep) { trying.remove(ep); if (foundAt.containsKey(ep)) foundAt.put(ep, System.currentTimeMillis()); allowed.remove(ep); if (linked.remove(ep)) out.event("down", ep); }
    };

    void allow(String ep, boolean yes) { if (yes && linked.contains(ep)) allowed.add(ep); else allowed.remove(ep); }
    void send(String ep, String text) { if (linked.contains(ep)) client.sendPayload(ep, Payload.fromBytes(text.getBytes(StandardCharsets.UTF_8))); }
    /** A payload's id is the same on both phones, so it names the file at the other end. */
    void sendFile(String ep, Payload p) { busy(p.getId()); client.sendPayload(ep, p).addOnFailureListener(e -> done(p.getId())); }

    // Searching hogs the radio, so it pauses while a file moves.
    private void busy(long id) { moving.add(id); if (discovering) { discovering = false; client.stopDiscovery(); found.clear(); foundAt.clear(); } }
    private void done(long id) { moving.remove(id); }

    private final PayloadCallback payloads = new PayloadCallback() {
        @Override public void onPayloadReceived(String ep, Payload p) {
            if (p.getType() == Payload.Type.BYTES) out.event("msg", ep, new String(p.asBytes(), StandardCharsets.UTF_8));
            else if (p.getType() == Payload.Type.FILE && allowed.contains(ep)) { files.put(p.getId(), p); busy(p.getId()); }
            else client.cancelPayload(p.getId());
        }
        @Override public void onPayloadTransferUpdate(String ep, PayloadTransferUpdate u) {
            long id = u.getPayloadId(); int s = u.getStatus();
            Payload p = files.get(id);
            if (s == PayloadTransferUpdate.Status.IN_PROGRESS) {
                if (p != null && u.getBytesTransferred() > 60L * 1048576) client.cancelPayload(id);
                else if (p != null && u.getTotalBytes() > 0) out.event("progress", String.valueOf(id), (double) u.getBytesTransferred() / u.getTotalBytes());
                return;
            }
            done(id);
            if (p == null) return;
            files.remove(id);
            boolean arrived = s == PayloadTransferUpdate.Status.SUCCESS;
            disk.execute(() -> { boolean ok = keep(p, id, arrived); main.post(() -> out.event("file", String.valueOf(id), ok)); });
        }
    };
    /** Moves an arrived file out of the shared Downloads folder into the app's own space. */
    private boolean keep(Payload p, long id, boolean arrived) {
        Payload.File f = p.asFile(); boolean ok = false;
        if (arrived) try (InputStream in = new FileInputStream(f.asParcelFileDescriptor().getFileDescriptor()); OutputStream o = new FileOutputStream(new File(incoming, String.valueOf(id)))) {
            byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); ok = true;
        } catch (Exception e) { Log.w("shake", "keep", e); }
        try { f.asParcelFileDescriptor().close(); Uri u = f.asUri(); if (u != null) context.getContentResolver().delete(u, null, null); } catch (Exception ignored) {}
        return ok;
    }
}
