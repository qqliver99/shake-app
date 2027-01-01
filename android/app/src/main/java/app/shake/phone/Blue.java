package app.shake.phone;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Log;
import java.io.*;
import java.net.SocketTimeoutException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Lets a Mac set to Bluetooth link to this phone. It only carries bytes; what they mean, and the encryption, is in Lan.java. The other end is mac/app/blue.js.
 *  Packets: 1 number bytes… = data; 2 number = got everything up to that one; 3 size = hello, and how big a packet may be; 4 = bye. */
class Blue {
    private static UUID id(int n) { return UUID.fromString("5a4b7e10-2d3c-4f61-9a0e-51a8e0a9b00" + n); }
    private static final UUID SERVICE = id(2), TO = id(3), FROM = id(4), LISTEN = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Context context; private final Consumer<Lan.Wire> opened; private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Pipe> pipes = new HashMap<>(); private final Map<String, Integer> sizes = new HashMap<>(); // by Bluetooth address; main thread only, like everything here that isn't a stream
    private BluetoothGattServer server; private BluetoothGattCharacteristic from; private BluetoothLeAdvertiser speaker; private boolean on; private long tried;
    Blue(Context c, Consumer<Lan.Wire> opened) { context = c; this.opened = opened; }

    void start() { main.post(() -> { on = true; begin(); }); }
    void stop() { main.post(() -> { on = false; end(); }); }
    private void end() {
        for (Pipe p : new ArrayList<>(pipes.values())) p.close(); pipes.clear(); sizes.clear();
        try { if (speaker != null) speaker.stopAdvertising(speaking); } catch (SecurityException | IllegalStateException ignored) {} speaker = null;
        try { if (server != null) server.close(); } catch (SecurityException | IllegalStateException ignored) {} server = null;
    }
    /** Called every 2 seconds: starts whatever isn't running, for instance after Bluetooth was switched on. */
    void check() { main.post(this::begin); }
    private void begin() {
        if (!on) return;
        try {
            BluetoothManager m = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE); BluetoothAdapter a = m == null ? null : m.getAdapter();
            if (a == null || !a.isEnabled()) { if (server != null) end(); return; }
            long now = System.currentTimeMillis(); if (speaker != null && server != null || now - tried < 10000) return; tried = now;
            if (server == null) {
                server = m.openGattServer(context, events); if (server == null) return;
                BluetoothGattService s = new BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY);
                s.addCharacteristic(new BluetoothGattCharacteristic(TO, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, BluetoothGattCharacteristic.PERMISSION_WRITE));
                from = new BluetoothGattCharacteristic(FROM, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ);
                from.addDescriptor(new BluetoothGattDescriptor(LISTEN, BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE)); s.addCharacteristic(from);
                server.addService(s); // speaks up once that's in place
            } else speak();
        } catch (SecurityException | IllegalStateException e) { Log.w("shake", "blue", e); }
    }
    private void speak() {
        if (!on || server == null || speaker != null) return;
        try {
            BluetoothLeAdvertiser s = ((BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE)).getAdapter().getBluetoothLeAdvertiser(); if (s == null) return;
            speaker = s; s.startAdvertising(new AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(true).build(),
                new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(SERVICE)).build(), speaking);
        } catch (SecurityException | IllegalStateException e) { Log.w("shake", "blue speak", e); speaker = null; }
    }
    private final AdvertiseCallback speaking = new AdvertiseCallback() { @Override public void onStartFailure(int e) { Log.w("shake", "blue speak " + e); if (e != ADVERTISE_FAILED_ALREADY_STARTED) main.post(() -> speaker = null); } };

    private final BluetoothGattServerCallback events = new BluetoothGattServerCallback() {
        @Override public void onServiceAdded(int status, BluetoothGattService s) { main.post(() -> speak()); }
        @Override public void onConnectionStateChange(BluetoothDevice d, int status, int now) { if (now == BluetoothProfile.STATE_DISCONNECTED) main.post(() -> { sizes.remove(d.getAddress()); Pipe p = pipes.remove(d.getAddress()); if (p != null) p.close(); }); }
        @Override public void onMtuChanged(BluetoothDevice d, int mtu) { main.post(() -> { int n = Math.max(20, Math.min(512, mtu - 3)); sizes.put(d.getAddress(), n); Pipe p = pipes.get(d.getAddress()); if (p != null) { p.size = n; p.hello = true; p.pump(); } }); }
        @Override public void onNotificationSent(BluetoothDevice d, int status) { main.post(() -> { Pipe p = pipes.get(d.getAddress()); if (p != null) p.sent(status); }); }
        @Override public void onDescriptorWriteRequest(BluetoothDevice d, int request, BluetoothGattDescriptor x, boolean prepared, boolean reply, int offset, byte[] v) { if (reply) answer(d, request, v); }
        @Override public void onDescriptorReadRequest(BluetoothDevice d, int request, int offset, BluetoothGattDescriptor x) { answer(d, request, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE); }
        @Override public void onCharacteristicWriteRequest(BluetoothDevice d, int request, BluetoothGattCharacteristic c, boolean prepared, boolean reply, int offset, byte[] v) {
            if (reply) answer(d, request, v);
            if (TO.equals(c.getUuid()) && v != null && v.length > 0) main.post(() -> hear(d, v));
        }
        private void answer(BluetoothDevice d, int request, byte[] v) { try { BluetoothGattServer s = server; if (s != null) s.sendResponse(d, request, BluetoothGatt.GATT_SUCCESS, 0, v); } catch (SecurityException ignored) {} }
    };
    private void hear(BluetoothDevice d, byte[] b) {
        String a = d.getAddress(); Pipe p = pipes.get(a);
        if (b[0] == 3) { // a Mac says hello, maybe again after dropping out
            if (p != null) { pipes.remove(a); p.quiet = true; p.close(); } if (pipes.size() >= 4 || !on) return;
            Integer n = sizes.get(a); p = new Pipe(d, n == null ? 20 : n); pipes.put(a, p); p.pump(); opened.accept(p); return;
        }
        if (p != null) p.hear(b);
    }

    /** One Mac. The streams are used from Lan's threads, the rest on the main one. */
    private class Pipe implements Lan.Wire {
        final BluetoothDevice to; volatile int size; boolean hello = true, quiet; private boolean busy; private int heard, unsaid, said; private long since;
        private final Deque<byte[]> going = new ArrayDeque<>(); private final BlockingQueue<byte[]> came = new LinkedBlockingQueue<>(); private volatile boolean shut; private volatile int patience = 15000;
        Pipe(BluetoothDevice to, int size) { this.to = to; this.size = size; }
        void hear(byte[] b) {
            if (b[0] == 4) { close(); return; }
            if (b[0] != 1 || b.length < 2) return;
            if ((b[1] & 255) != heard) { Log.w("shake", "blue: a piece went missing"); close(); return; } // it links again and sends again
            heard = heard + 1 & 255; unsaid++; came.add(Arrays.copyOfRange(b, 2, b.length));
            if (unsaid >= 4) pump(); else if (unsaid == 1) main.postDelayed(this::pump, 50);
        }
        void pump() {
            if (busy || shut) return; byte[] b;
            if (hello) { hello = false; b = new byte[]{3, (byte) (size >> 8), (byte) size}; }
            else if (unsaid > 0) { unsaid = 0; b = new byte[]{2, (byte) (heard - 1)}; }
            else synchronized (going) { b = going.poll(); going.notifyAll(); if (b == null) return; byte[] k = new byte[b.length + 2]; k[0] = 1; k[1] = (byte) said; said = said + 1 & 255; System.arraycopy(b, 0, k, 2, b.length); b = k; }
            busy = true; long mine = since = System.nanoTime(); say(b, 0); main.postDelayed(() -> { if (busy && since == mine) close(); }, 6000);
        }
        @SuppressWarnings("deprecation") private void say(byte[] b, int again) {
            if (shut || server == null) return; boolean ok;
            try { if (Build.VERSION.SDK_INT >= 33) ok = server.notifyCharacteristicChanged(to, from, false, b) == BluetoothStatusCodes.SUCCESS; else { from.setValue(b); ok = server.notifyCharacteristicChanged(to, from, false); } } catch (SecurityException | IllegalArgumentException e) { close(); return; }
            if (!ok) { if (again > 100) close(); else main.postDelayed(() -> say(b, again + 1), 20); } // the phone is busy talking to someone else
        }
        void sent(int status) { busy = false; if (status != BluetoothGatt.GATT_SUCCESS) close(); else pump(); }

        @Override public boolean slow() { return true; }
        @Override public void timeout(int ms) { patience = Math.max(12000, ms); }
        @Override public void close() {
            if (shut) return; shut = true; came.add(new byte[0]); synchronized (going) { going.clear(); going.notifyAll(); }
            main.post(() -> { if (pipes.get(to.getAddress()) == this) pipes.remove(to.getAddress()); if (!quiet && server != null) try { if (Build.VERSION.SDK_INT >= 33) server.notifyCharacteristicChanged(to, from, false, new byte[]{4}); else { from.setValue(new byte[]{4}); server.notifyCharacteristicChanged(to, from, false); } } catch (SecurityException | IllegalArgumentException ignored) {} });
        }
        @Override public InputStream in() { return new InputStream() {
            private byte[] now = new byte[0]; private int at;
            @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
            @Override public int available() { return now.length - at; }
            @Override public int read(byte[] b, int off, int n) throws IOException {
                if (n == 0) return 0;
                while (at == now.length) { if (shut && came.isEmpty()) return -1; try { byte[] x = came.poll(patience, TimeUnit.MILLISECONDS); if (x == null) throw new SocketTimeoutException(); now = x; at = 0; if (shut && x.length == 0) return -1; } catch (InterruptedException e) { throw new InterruptedIOException(); } }
                int k = Math.min(n, now.length - at); System.arraycopy(now, at, b, off, k); at += k; return k;
            }
        }; }
        @Override public OutputStream out() { return new OutputStream() {
            @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }
            @Override public void write(byte[] b, int off, int n) throws IOException {
                while (n > 0) {
                    int k = Math.min(n, size - 2);
                    synchronized (going) { while (going.size() >= 24 && !shut) try { going.wait(); } catch (InterruptedException e) { throw new InterruptedIOException(); } if (shut) throw new IOException("shut"); going.add(Arrays.copyOfRange(b, off, off + k)); }
                    off += k; n -= k; main.post(Pipe.this::pump);
                }
            }
        }; }
    }
}
