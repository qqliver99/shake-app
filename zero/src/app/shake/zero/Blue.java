package app.shake.zero;

import android.bluetooth.*;
import android.content.Context;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.util.*;

/** Everything Bluetooth. Any phone can link to paired phones with SHAKE ZERO!!, the way 2009 phones do it. Newer ones also find SHAKE!! without pairing (Call.java), and can be found (Answer.java). */
class Blue {
    private static final UUID ID = UUID.fromString("5a4b7e10-2d3c-4f61-9a0e-51a8e0a9b005");
    private final Context context; private final Wire.Door door; private final BluetoothAdapter radio; private final Handler main = new Handler(Looper.getMainLooper()); private Call call; private Answer answer;
    private volatile boolean on, closed; private volatile BluetoothServerSocket server; private volatile BluetoothSocket ringing; private final Set<String> busy = Collections.synchronizedSet(new HashSet<String>()); private final Map<String, Long> rest = Collections.synchronizedMap(new HashMap<String, Long>());

    /** On the main thread: old Androids only give out the radio there. */
    Blue(Context c, Wire.Door door) { context = c; this.door = door; BluetoothAdapter a = null; try { a = BluetoothAdapter.getDefaultAdapter(); } catch (RuntimeException ignored) {} radio = a; if (New.calls(c)) { call = new Call(c, door); if (Build.VERSION.SDK_INT >= 21) answer = new Answer(c, door); } }
    void start() { if (radio == null) return; thread(() -> listen()); thread(() -> ring()); }
    void stop() { closed = true; if (call != null) call.stop(); if (answer != null) answer.stop(); final BluetoothServerSocket s = server; final BluetoothSocket r = ringing; thread(() -> { try { if (s != null) s.close(); } catch (IOException ignored) {} try { if (r != null) r.close(); } catch (IOException ignored) {} }); }
    void wake() { rest.clear(); main.post(() -> { if (call != null && !closed) call.wake(); }); }
    /** Every 2 seconds, on any thread. Tells what's in the way, or "ok". */
    String check() {
        if (radio == null) return "none"; boolean yes = false; try { yes = radio.isEnabled(); } catch (RuntimeException ignored) {} final boolean now = yes, was = on; on = now; final String may = New.look(context);
        main.post(() -> { if (closed) return; if (now) { if (answer != null) answer.check(); if (call != null && may.equals("ok")) call.check(); } else if (was) { if (answer != null) answer.stop(); if (call != null) call.stop(); } }); return now ? may : "off";
    }
    private void thread(Runnable r) { Thread t = new Thread(r); t.setDaemon(true); t.start(); }
    private void nap(int ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

    // ---------- paired phones ----------
    private void listen() {
        while (!closed) {
            if (!on) { nap(1000); continue; }
            try { server = radio.listenUsingRfcommWithServiceRecord("SHAKE ZERO!!", ID); if (closed) server.close(); while (!closed) { final BluetoothSocket s = server.accept(); thread(() -> door.meet(wire(s))); } } catch (Exception e) { if (!closed) Log.w("zero", "blue listen " + e); }
            try { if (server != null) server.close(); } catch (IOException ignored) {} server = null; if (!closed) nap(3000);
        }
    }
    private void ring() {
        Random random = new Random();
        while (!closed) {
            nap(2000 + random.nextInt(4000)); if (!on || closed) continue; Set<BluetoothDevice> all = null; try { all = radio.getBondedDevices(); } catch (RuntimeException ignored) {} if (all == null) continue;
            for (final BluetoothDevice d : all) {
                final String a = d.getAddress(); Long r = rest.get(a); if (closed || !on || busy.contains(a) || r != null && r > System.currentTimeMillis()) continue;
                try { BluetoothClass c = d.getBluetoothClass(); int k = c == null ? 0 : c.getMajorDeviceClass(); if (k != 0 && k != BluetoothClass.Device.Major.PHONE && k != BluetoothClass.Device.Major.COMPUTER && k != BluetoothClass.Device.Major.UNCATEGORIZED) continue; } catch (RuntimeException e) { continue; } // not headphones and such
                BluetoothSocket s = null;
                try { s = ringing = d.createRfcommSocketToServiceRecord(ID); s.connect(); } catch (Exception e) { try { if (s != null) s.close(); } catch (IOException ignored) {} rest.put(a, System.currentTimeMillis() + 6000); continue; } finally { ringing = null; }
                final Wire w = wire(s); if (closed) { w.close(); return; } busy.add(a); thread(() -> { boolean twin = door.meet(w); rest.put(a, System.currentTimeMillis() + (twin ? 60000 : 2000)); busy.remove(a); });
            }
        }
    }
    private static Wire wire(final BluetoothSocket s) { return new Wire() {
        public InputStream in() throws IOException { return s.getInputStream(); } public OutputStream out() throws IOException { return s.getOutputStream(); }
        public void timeout(int ms) {} public void close() { try { s.close(); } catch (IOException ignored) {} } public boolean slow() { return true; } // these never time out by themselves; Lan hangs up when it's quiet
    }; }
}
