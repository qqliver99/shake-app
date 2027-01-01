package app.shake.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.hardware.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.FrameLayout;
import com.google.android.gms.common.api.ResolvableApiException;
import com.google.android.gms.location.*;
import java.util.*;

/** The screen: shows the page, feels the shake, and asks for permissions and files. */
public class MainActivity extends Activity implements SensorEventListener {
    static final int PICK = 1, NEARBY = 3, MEDIA = 4, NOTIFY = 6, LOCATE = 7;
    private Core core; private SensorManager sensors;
    private ValueCallback<Uri[]> picking; private PermissionRequest asked;
    private final float[] gravity = new float[3];

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        core = Core.get(this); core.attach(this); follow(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); follow(i); }
    private void follow(Intent i) { String t = i.getStringExtra("tab"); if (t != null && t.matches("stuff|people|timeline|(reply|react):[0-9a-f]{16}")) { i.removeExtra("tab"); core.open(t); } }

    /** The page reaches down behind the phone's bottom bar; only the status bar and the keyboard take space away. */
    @SuppressWarnings("deprecation") void show(View web) {
        FrameLayout f = new FrameLayout(this); f.addView(web);
        f.setOnApplyWindowInsetsListener((v, in) -> {
            int bar = in.getStableInsetBottom(), now = in.getSystemWindowInsetBottom(); boolean typing = now > bar;
            v.setPadding(in.getSystemWindowInsetLeft(), full ? 0 : in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), typing ? now : 0);
            core.low(typing ? 0 : Math.round(bar / getResources().getDisplayMetrics().density));
            return in.consumeSystemWindowInsets();
        });
        setContentView(f); fullscreen(full); f.requestApplyInsets();
    }
    private boolean full;

    boolean pick(Intent i, ValueCallback<Uri[]> cb) {
        if (picking != null) picking.onReceiveValue(null);
        picking = cb;
        try { startActivityForResult(i, PICK); return true; } catch (ActivityNotFoundException e) { picking = null; return false; }
    }
    private boolean insisting;
    /** Shaking without permission: ask, and if Android no longer shows its pop-up, offer the settings page. */
    void insist(List<String> need) { if (need.isEmpty()) { core.permit(false); return; } insisting = true; requestPermissions(need.toArray(new String[0]), NEARBY); }
    private boolean locating;
    /** True while a file picker or the Location pop-up is open, so coming back from it doesn't count as opening the app. */
    boolean asking() { return locating || picking != null; }
    /** Android's own "turn on Location" pop-up: one tap, without leaving the app. */
    void askLocation() {
        locating = true;
        LocationSettingsRequest r = new LocationSettingsRequest.Builder().addLocationRequest(new LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 10000).build()).setAlwaysShow(true).build();
        LocationServices.getSettingsClient(this).checkLocationSettings(r)
            .addOnSuccessListener(ok -> locating = false)
            .addOnFailureListener(e -> {
                if (isFinishing() || isDestroyed()) { locating = false; return; }
                if (e instanceof ResolvableApiException) try { ((ResolvableApiException) e).startResolutionForResult(this, LOCATE); return; } catch (IntentSender.SendIntentException ignored) {}
                // Phones without that pop-up get ours, which opens the right settings page.
                new AlertDialog.Builder(this).setTitle(Core.say(this, "Turn on Location")).setMessage(Core.say(this, "SHAKE!! needs Location on to find phones near you."))
                    .setPositiveButton(Core.say(this, "Turn on"), (d, w) -> { try { startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); } catch (ActivityNotFoundException ignored) {} })
                    .setNegativeButton(Core.say(this, "Not now"), null).setOnDismissListener(d -> locating = false).show();
            });
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == LOCATE) { locating = false; return; } // the radio tries again by itself every 2 seconds
        if (code != PICK || picking == null) return;
        picking.onReceiveValue(result == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null); picking = null;
    }

    // The page asks for the camera and microphone; pass on whatever the person allows.
    private static final Map<String, String> NEEDS = Map.of(PermissionRequest.RESOURCE_VIDEO_CAPTURE, Manifest.permission.CAMERA, PermissionRequest.RESOURCE_AUDIO_CAPTURE, Manifest.permission.RECORD_AUDIO);
    void media(PermissionRequest r) {
        List<String> need = new ArrayList<>();
        for (String x : r.getResources()) { String p = NEEDS.get(x); if (p == null) { r.deny(); return; } if (!core.has(p)) need.add(p); }
        if (need.isEmpty()) { r.grant(r.getResources()); return; }
        if (asked != null) asked.deny();
        asked = r; requestPermissions(need.toArray(new String[0]), MEDIA);
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] got) {
        if (code == NEARBY) {
            if (got.length == 0) { core.retry(); return; } // another pop-up was in the way
            core.permit(false); List<String> left = core.missing();
            boolean again = insisting; insisting = false;
            if (again && !left.isEmpty() && !shouldShowRequestPermissionRationale(left.get(0)))
                new AlertDialog.Builder(this).setTitle(Core.say(this, "SHAKE!! can’t look for phones")).setMessage(Core.say(this, "Android won’t ask again, so turn it on yourself: tap Open, then Permissions, and allow everything there."))
                    .setPositiveButton(Core.say(this, "Open"), (d, w) -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))))
                    .setNegativeButton(Core.say(this, "Not now"), null).show();
        }
        if (code == MEDIA && asked != null) {
            boolean all = true; for (String x : asked.getResources()) all &= core.has(NEEDS.get(x));
            if (all) asked.grant(asked.getResources()); else asked.deny();
            asked = null;
        }
    }

    // ---------- shaking ----------
    @Override public void onSensorChanged(SensorEvent e) {
        float x = e.values[0], y = e.values[1], z = e.values[2];
        if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) { // older phones: take gravity out ourselves
            for (int i = 0; i < 3; i++) gravity[i] = gravity[i] * .9f + e.values[i] * .1f;
            x -= gravity[0]; y -= gravity[1]; z -= gravity[2];
        }
        if (core.dancing || x * x + y * y + z * z > 49) core.tell("motion", x, y, z);
    }
    /** Disco Moves needs every reading, and the screen mustn't turn while the phone swings around. */
    void dance(boolean yes) { setRequestedOrientation(yes ? ActivityInfo.SCREEN_ORIENTATION_LOCKED : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED); }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    @Override protected void onStart() { super.onStart(); core.shown(true); }
    @Override protected void onStop() { super.onStop(); core.shown(false); }
    @Override protected void onResume() {
        super.onResume();
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION); if (s == null) s = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (s != null) sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
    }
    @Override protected void onPause() { super.onPause(); sensors.unregisterListener(this); }
    @Override protected void onDestroy() { if (picking != null) picking.onReceiveValue(null); picking = null; core.detach(this); super.onDestroy(); }
    @Override public void onBackPressed() { if (core.ready()) core.tell("back"); else moveTaskToBack(true); }
    /** The camera uses the whole screen, under the phone's own bars. */
    @SuppressWarnings("deprecation") void fullscreen(boolean yes) {
        full = yes;
        getWindow().getDecorView().setSystemUiVisibility(yes ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT >= 28) { WindowManager.LayoutParams p = getWindow().getAttributes(); p.layoutInDisplayCutoutMode = yes ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT; getWindow().setAttributes(p); }
    }
}
