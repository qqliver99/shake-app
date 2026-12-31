package app.shake.phone;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Log;
import java.nio.ByteBuffer;
import java.util.UUID;

/** Judges distance: each phone broadcasts its random tag over Bluetooth, and the others measure how loud it is. */
class Range {
    interface Listener { void heard(String tag, int strength); }
    private static final ParcelUuid ID = new ParcelUuid(UUID.fromString("5a4b7e10-2d3c-4f61-9a0e-51a8e0a9b001"));
    private final Context context; private final byte[] tag; private final Listener out;
    private final Handler main = new Handler(Looper.getMainLooper());
    private BluetoothLeAdvertiser speaker; private BluetoothLeScanner ear; private long tried;

    Range(Context c, String tag, Listener out) { context = c; this.tag = ByteBuffer.allocate(8).putLong(Long.parseUnsignedLong(tag, 16)).array(); this.out = out; }

    /** Safe to call often; it only does anything while something isn't running, at most every 10 seconds. */
    void start() {
        long now = System.currentTimeMillis();
        if ((speaker != null && ear != null) || now - tried < 10000) return;
        tried = now;
        try {
            BluetoothAdapter a = ((BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE)).getAdapter();
            if (a == null || !a.isEnabled()) return;
            if (speaker == null && (speaker = a.getBluetoothLeAdvertiser()) != null)
                speaker.startAdvertising(new AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(false).build(),
                    new AdvertiseData.Builder().addServiceData(ID, tag).build(), speaking);
            if (ear == null && (ear = a.getBluetoothLeScanner()) != null)
                ear.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build(), hearing);
        } catch (SecurityException | IllegalStateException e) { Log.w("shake", "range", e); }
    }
    void stop() {
        try { if (speaker != null) speaker.stopAdvertising(speaking); if (ear != null) ear.stopScan(hearing); } catch (SecurityException | IllegalStateException ignored) {}
        speaker = null; ear = null; tried = 0;
    }
    private final AdvertiseCallback speaking = new AdvertiseCallback() { @Override public void onStartFailure(int e) { Log.w("shake", "range speak " + e); if (e != ADVERTISE_FAILED_ALREADY_STARTED) main.post(() -> speaker = null); } };
    private final ScanCallback hearing = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            byte[] d = r.getScanRecord() == null ? null : r.getScanRecord().getServiceData(ID);
            if (d == null || d.length != 8) return;
            String who = Long.toHexString(ByteBuffer.wrap(d).getLong()); int strength = r.getRssi();
            main.post(() -> out.heard(who, strength));
        }
        @Override public void onScanFailed(int e) { Log.w("shake", "range hear " + e); main.post(() -> ear = null); }
    };
}
