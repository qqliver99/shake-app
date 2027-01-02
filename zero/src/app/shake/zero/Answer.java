package app.shake.zero;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.*;
import android.util.Log;
import java.util.*;

/** Android 5 and up: lets Macs set to Bluetooth, and other ZEROs, link to this phone without pairing. The same as Blue.java in SHAKE!!. Main thread only. */
class Answer {
    private final Context context; private final Wire.Door door; private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Line> lines = new HashMap<String, Line>(); private final Map<String, Integer> sizes = new HashMap<String, Integer>();
    private BluetoothGattServer server; private BluetoothGattCharacteristic from; private BluetoothLeAdvertiser speaker; private boolean on; private long tried;
    Answer(Context c, Wire.Door door) { context = c; this.door = door; }

    private BluetoothManager manager() { return (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE); }
    void stop() {
        on = false; for (Line p : new ArrayList<Line>(lines.values())) p.close(); lines.clear(); sizes.clear();
        try { if (speaker != null) speaker.stopAdvertising(speaking); } catch (RuntimeException ignored) {} speaker = null; try { if (server != null) server.close(); } catch (RuntimeException ignored) {} server = null;
    }
    /** Called every 2 seconds while Bluetooth is on: starts whatever isn't running. */
    void check() {
        on = true; long now = System.currentTimeMillis(); if (speaker != null && server != null || now - tried < 10000) return; tried = now;
        try {
            if (server != null) { speak(); return; } server = manager().openGattServer(context, events); if (server == null) return;
            BluetoothGattService s = new BluetoothGattService(New.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY); s.addCharacteristic(new BluetoothGattCharacteristic(New.TO, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, BluetoothGattCharacteristic.PERMISSION_WRITE));
            from = new BluetoothGattCharacteristic(New.FROM, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ); from.addDescriptor(new BluetoothGattDescriptor(New.LISTEN, BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE)); s.addCharacteristic(from);
            server.addService(s); // speaks up once that's in place
        } catch (RuntimeException e) { Log.w("zero", "answer", e); }
    }
    private void speak() {
        if (!on || server == null || speaker != null) return;
        try {
            BluetoothLeAdvertiser s = manager().getAdapter().getBluetoothLeAdvertiser(); if (s == null) return; speaker = s; // not every phone can
            s.startAdvertising(new AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(true).build(), new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(New.SERVICE)).build(), speaking);
        } catch (RuntimeException e) { Log.w("zero", "speak", e); speaker = null; }
    }
    private final AdvertiseCallback speaking = new AdvertiseCallback() { @Override public void onStartFailure(int e) { Log.w("zero", "speak " + e); if (e != ADVERTISE_FAILED_ALREADY_STARTED) main.post(() -> speaker = null); } };
    private final BluetoothGattServerCallback events = new BluetoothGattServerCallback() {
        @Override public void onServiceAdded(int status, BluetoothGattService s) { main.post(() -> speak()); }
        @Override public void onConnectionStateChange(BluetoothDevice d, int status, int now) { if (now == BluetoothProfile.STATE_DISCONNECTED) main.post(() -> { sizes.remove(d.getAddress()); Line p = lines.remove(d.getAddress()); if (p != null) p.close(); }); }
        @Override public void onMtuChanged(BluetoothDevice d, int mtu) { main.post(() -> { int n = Math.max(20, Math.min(512, mtu - 3)); sizes.put(d.getAddress(), n); Line p = lines.get(d.getAddress()); if (p != null) { p.size = n; p.hello = true; p.pump(); } }); }
        @Override public void onNotificationSent(BluetoothDevice d, int status) { main.post(() -> { Line p = lines.get(d.getAddress()); if (p != null) p.sent(status); }); }
        @Override public void onDescriptorWriteRequest(BluetoothDevice d, int request, BluetoothGattDescriptor x, boolean prepared, boolean reply, int offset, byte[] v) { if (reply) answer(d, request, v); }
        @Override public void onDescriptorReadRequest(BluetoothDevice d, int request, int offset, BluetoothGattDescriptor x) { answer(d, request, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE); }
        @Override public void onCharacteristicWriteRequest(BluetoothDevice d, int request, BluetoothGattCharacteristic c, boolean prepared, boolean reply, int offset, byte[] v) { if (reply) answer(d, request, v); if (New.TO.equals(c.getUuid()) && v != null && v.length > 0) main.post(() -> hear(d, v)); }
        private void answer(BluetoothDevice d, int request, byte[] v) { try { BluetoothGattServer s = server; if (s != null) s.sendResponse(d, request, BluetoothGatt.GATT_SUCCESS, 0, v); } catch (RuntimeException ignored) {} }
    };
    private void hear(BluetoothDevice d, byte[] b) {
        String a = d.getAddress(); Line p = lines.get(a);
        if (b[0] == 3) { // hello, maybe again after dropping out
            if (p != null) { lines.remove(a); p.quiet = true; p.close(); } if (lines.size() >= 4 || !on) return; Integer n = sizes.get(a); final Line l = new Line(d, n == null ? 20 : n); lines.put(a, l); l.pump(); new Thread(() -> door.meet(l)).start();
        } else if (p != null && b[0] == 4) p.close(); else if (p != null && b[0] == 1) p.hear(b);
    }
    private class Line extends Pipe {
        final BluetoothDevice to; boolean hello = true, quiet; private boolean busy; private int unsaid; private long since;
        Line(BluetoothDevice to, int n) { this.to = to; size = n; }
        void soon() { main.post(() -> pump()); }
        void hear(byte[] b) { if (!data(b)) return; unsaid++; if (unsaid >= 4) pump(); else if (unsaid == 1) main.postDelayed(() -> pump(), 50); }
        void pump() {
            if (busy || shut) return; final byte[] b; if (hello) { hello = false; b = new byte[]{3, (byte) (size >> 8), (byte) size}; } else if (unsaid > 0) { unsaid = 0; b = new byte[]{2, (byte) (heard() - 1)}; } else { b = next(); if (b == null) return; }
            busy = true; final long mine = since = System.nanoTime(); say(b, 0); main.postDelayed(() -> { if (busy && since == mine) close(); }, 6000);
        }
        @SuppressWarnings("deprecation") private boolean put(byte[] b) { if (Build.VERSION.SDK_INT >= 33) return server.notifyCharacteristicChanged(to, from, false, b) == BluetoothStatusCodes.SUCCESS; from.setValue(b); return server.notifyCharacteristicChanged(to, from, false); }
        private void say(final byte[] b, final int again) { if (shut || server == null) return; boolean ok; try { ok = put(b); } catch (RuntimeException e) { close(); return; } if (!ok) { if (again > 100) close(); else main.postDelayed(() -> say(b, again + 1), 20); } }
        void sent(int status) { busy = false; if (status != BluetoothGatt.GATT_SUCCESS) close(); else pump(); }
        void bye() { main.post(() -> { if (lines.get(to.getAddress()) == this) lines.remove(to.getAddress()); if (!quiet && server != null) try { put(new byte[]{4}); } catch (RuntimeException ignored) {} }); }
    }
}
