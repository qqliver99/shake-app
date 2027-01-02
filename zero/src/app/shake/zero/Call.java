package app.shake.zero;

import android.bluetooth.*;
import android.content.Context;
import android.os.*;
import android.util.Log;
import java.util.*;

/** Android 4.3 and up: finds phones with SHAKE!! open by Bluetooth and links to them without pairing, just like a Mac set to Bluetooth does. Main thread only. */
@SuppressWarnings("deprecation") class Call {
    private static final int AHEAD = 12; // packets on their way before the other phone has to say it got some
    private final Context context; private final Wire.Door door; private final Handler main = new Handler(Looper.getMainLooper()); private final Random random = new Random();
    private final Map<String, Line> lines = new HashMap<String, Line>(); private final Map<String, Long> rest = new HashMap<String, Long>(); private boolean on, looking; private long turn;
    Call(Context c, Wire.Door door) { context = c; this.door = door; }

    private BluetoothAdapter radio() { return ((BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE)).getAdapter(); }
    void stop() { on = false; quiet(); for (Line p : new ArrayList<Line>(lines.values())) p.close(); lines.clear(); rest.clear(); turn = 0; }
    private void quiet() { if (!looking) return; looking = false; turn = System.currentTimeMillis() + (lines.isEmpty() ? 2000 : 12000); try { radio().stopLeScan(seen); } catch (RuntimeException ignored) {} }
    /** Someone dropped out: whoever was left alone for being linked already may be called again. */
    void wake() { rest.clear(); turn = Math.min(turn, System.currentTimeMillis() + 1000); }
    /** Called every 2 seconds while Bluetooth is on: looks for a while, then rests a little. Androids ignore apps that start looking too often. */
    void check() {
        on = true; long now = System.currentTimeMillis(); if (looking) { if (now > turn) quiet(); return; } if (now < turn || lines.size() >= 4) return; for (Line l : lines.values()) if (!l.up) return; // one call at a time
        try { if (radio().startLeScan(seen)) { looking = true; turn = now + 8000; } else turn = now + 8000; } catch (RuntimeException e) { Log.w("zero", "look", e); turn = now + 10000; }
    }
    private final BluetoothAdapter.LeScanCallback seen = new BluetoothAdapter.LeScanCallback() { @Override public void onLeScan(final BluetoothDevice d, int strength, byte[] says) { if (ours(says)) main.post(() -> found(d)); } };
    /** Looks for SHAKE!!'s number in what it says; asking the phone to do that fails on some Androids. */
    private static boolean ours(byte[] b) {
        for (int i = 0; i + 1 < b.length; ) { int n = b[i] & 255, kind = b[i + 1]; if (n == 0) return false; if (kind == 6 || kind == 7) for (int k = i + 2; k + 16 <= Math.min(b.length, i + 1 + n); k += 16) { long low = 0, high = 0; for (int j = 7; j >= 0; j--) { low = low << 8 | b[k + j] & 255; high = high << 8 | b[k + 8 + j] & 255; } if (low == New.SERVICE.getLeastSignificantBits() && high == New.SERVICE.getMostSignificantBits()) return true; } i += n + 1; }
        return false;
    }
    private void found(BluetoothDevice d) {
        String a = d.getAddress(); Long r = rest.get(a); if (!on || !looking || lines.containsKey(a) || r != null && r > System.currentTimeMillis()) return;
        quiet(); Line l = new Line(d); lines.put(a, l); l.ring();
    }
    private static BluetoothGatt connect(Context c, BluetoothDevice d, BluetoothGattCallback b) { try { return Build.VERSION.SDK_INT >= 23 ? d.connectGatt(c, false, b, BluetoothDevice.TRANSPORT_LE) : d.connectGatt(c, false, b); } catch (RuntimeException e) { return null; } }
    /** Bigger packets, much faster. Android 4 can't. */
    private static boolean bigger(BluetoothGatt g) { if (Build.VERSION.SDK_INT < 21) return false; g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH); return g.requestMtu(517); }

    private class Line extends Pipe {
        final BluetoothDevice to; boolean up; private BluetoothGatt line; private BluetoothGattCharacteristic out; private int most = 20, acked, sizeSaid; private boolean hello = true, busy, asked; private long since, moved;
        Line(BluetoothDevice to) { this.to = to; }
        void ring() { line = connect(context, to, heard); if (line == null) { close(); return; } main.postDelayed(() -> { if (!up) close(); }, 20000); }
        void soon() { main.post(() -> pump()); }
        private final BluetoothGattCallback heard = new BluetoothGattCallback() {
            @Override public void onConnectionStateChange(BluetoothGatt g, int status, final int now) { main.post(() -> { if (now == BluetoothProfile.STATE_DISCONNECTED) { close(); return; } if (now == BluetoothProfile.STATE_CONNECTED && !shut && !asked) { asked = true; if (!bigger(line)) line.discoverServices(); } }); }
            @Override public void onMtuChanged(BluetoothGatt g, final int mtu, final int status) { main.post(() -> { if (shut) return; if (status == 0) most = Math.max(20, Math.min(512, mtu - 3)); if (sizeSaid > 0) size = Math.min(most, sizeSaid); if (out == null && !up) line.discoverServices(); }); }
            @Override public void onServicesDiscovered(BluetoothGatt g, int status) { main.post(() -> {
                if (shut || out != null) return; BluetoothGattService s = line.getService(New.SERVICE); BluetoothGattCharacteristic from = s == null ? null : s.getCharacteristic(New.FROM); BluetoothGattDescriptor x = from == null ? null : from.getDescriptor(New.LISTEN); out = s == null ? null : s.getCharacteristic(New.TO); if (x == null || out == null) { close(); return; }
                out.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE); line.setCharacteristicNotification(from, true); x.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE); if (!line.writeDescriptor(x)) close();
            }); }
            @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, final int status) { main.post(() -> { if (shut || up) return; if (status != 0) { close(); return; } up = true; moved = System.currentTimeMillis(); pump(); new Thread(() -> { final boolean twin = door.meet(Line.this); main.post(() -> rest.put(to.getAddress(), System.currentTimeMillis() + (twin ? 300000 : 2000 + random.nextInt(5000)))); close(); }).start(); main.postDelayed(watch, 1000); }); }
            @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, final int status) { main.post(() -> { busy = false; if (status != 0) close(); else pump(); }); }
            @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) { final byte[] b = c.getValue().clone(); main.post(() -> hear(b)); }
        };
        private final Runnable watch = new Runnable() { @Override public void run() { if (shut) return; if (said() != acked && System.currentTimeMillis() - moved > 8000) close(); else main.postDelayed(this, 1000); } };
        private void hear(byte[] b) {
            if (shut || b.length == 0) return;
            if (b[0] == 3 && b.length > 2) { sizeSaid = Math.max(20, (b[1] & 255) << 8 | b[2] & 255); size = Math.min(most, sizeSaid); } else if (b[0] == 1) data(b); else if (b[0] == 4) close();
            else if (b[0] == 2 && b.length > 1) { int n = b[1] + 1 - acked & 255; if (n <= (said() - acked & 255)) { acked = acked + n & 255; moved = System.currentTimeMillis(); } pump(); }
        }
        private void pump() {
            if (busy || shut || !up) return; byte[] b; if (hello) { hello = false; b = new byte[]{3, 1}; } else { if ((said() - acked & 255) >= AHEAD) return; if (said() == acked) moved = System.currentTimeMillis(); b = next(); if (b == null) return; }
            busy = true; final long mine = since = System.nanoTime(); say(b, 0); main.postDelayed(() -> { if (busy && since == mine) close(); }, 6000);
        }
        private void say(final byte[] b, final int again) { if (shut) return; boolean ok; try { out.setValue(b); ok = line.writeCharacteristic(out); } catch (RuntimeException e) { close(); return; } if (!ok) { if (again > 100) close(); else main.postDelayed(() -> say(b, again + 1), 20); } }
        void bye() { main.post(() -> {
            if (lines.get(to.getAddress()) == this) { lines.remove(to.getAddress()); if (!rest.containsKey(to.getAddress()) || rest.get(to.getAddress()) < System.currentTimeMillis()) rest.put(to.getAddress(), System.currentTimeMillis() + 2000 + random.nextInt(5000)); }
            final BluetoothGatt g = line; line = null; if (g == null) return; try { if (up) { out.setValue(new byte[]{4}); g.writeCharacteristic(out); } } catch (RuntimeException ignored) {} main.postDelayed(() -> { try { g.disconnect(); g.close(); } catch (RuntimeException ignored) {} }, up ? 150 : 0);
        }); }
    }
}
