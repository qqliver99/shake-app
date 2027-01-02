package app.shake.zero;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** SHAKE ZERO!!'s own camera, in the look of the one in Android 2.2: the whole screen, with two buttons: shutter (swipe it up to turn the camera) and flash. Leaves the picture as "shot" in the app's own folder. */
public class Shooter extends Activity implements SurfaceHolder.Callback {
    private static boolean front; // stays the same for a retake
    private static final String[] FLASH = {"auto", "on", "off"}, SAYS = {"Flash: auto", "Flash: on", "Flash: off"}; private static final int[] BOLTS = {R.drawable.ic_viewfinder_flash_auto, R.drawable.ic_viewfinder_flash_on, R.drawable.ic_viewfinder_flash_off};
    private final Handler hand = new Handler(); private SharedPreferences prefs; private Camera cam; private SurfaceHolder top; private boolean ready, busy, gone; private int held = 270, tries; private List<String> can;
    private Frame frame; private ImageView focus; private Turn shutter, flash; private OrientationEventListener tilt; private Toast toast;

    /** A picture that stays upright however the phone is held. */
    private static class Turn extends ImageView { int deg; Turn(Activity c) { super(c); setScaleType(ScaleType.CENTER); setFocusable(true); } @Override protected void onDraw(Canvas c) { c.save(); c.rotate(-deg, getWidth() / 2f, getHeight() / 2f); super.onDraw(c); c.restore(); } }
    /** Fills the screen without stretching: what doesn't fit hangs over the edge. */
    private static class Frame extends FrameLayout {
        float shape = 4f / 3; Frame(Activity c) { super(c); }
        @Override protected void onMeasure(int w, int h) { int W = MeasureSpec.getSize(w), H = MeasureSpec.getSize(h); setMeasuredDimension(W, H); int x = Math.max(W, Math.round(H * shape)), y = Math.max(H, Math.round(W / shape)); getChildAt(0).measure(MeasureSpec.makeMeasureSpec(x, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(y, MeasureSpec.EXACTLY)); }
        @Override protected void onLayout(boolean c, int l, int t, int r, int b) { View v = getChildAt(0); int x = (r - l - v.getMeasuredWidth()) / 2, y = (b - t - v.getMeasuredHeight()) / 2; v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight()); }
    }
    private static FrameLayout.LayoutParams in(int w, int h, int g) { return new FrameLayout.LayoutParams(w, h, g); }

    @SuppressWarnings("deprecation") @Override protected void onCreate(Bundle b) {
        super.onCreate(b); prefs = Core.get(this).prefs; int full = WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; getWindow().setFlags(full, full);
        frame = new Frame(this); SurfaceView s = new SurfaceView(this); frame.addView(s, in(Look.FILL, Look.FILL, Gravity.CENTER)); s.getHolder().addCallback(this); s.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        focus = new ImageView(this); focus.setVisibility(View.GONE); FrameLayout all = new FrameLayout(this); all.setBackgroundColor(0xff000000); all.addView(frame, in(Look.FILL, Look.FILL, Gravity.CENTER)); all.addView(focus, in(Look.dp(this, 90), Look.dp(this, 72), Gravity.CENTER));
        shutter = new Turn(this); shutter.setImageResource(R.drawable.ic_shoot_camera); shutter.setBackgroundResource(R.drawable.btn_shutter); shutter.setContentDescription("Take a picture"); shutter.setOnClickListener(v -> press()); shutter.setOnTouchListener(new Swipe());
        flash = new Turn(this); flash.setBackgroundResource(R.drawable.btn_camera_review); flash.setOnClickListener(v -> flash());
        FrameLayout side = Look.pad(new FrameLayout(this), 0, 12, 0, 12); side.addView(flash, in(Look.dp(this, 52), Look.dp(this, 46), Gravity.TOP | Gravity.CENTER_HORIZONTAL)); side.addView(shutter, in(Look.WRAP, Look.WRAP, Gravity.CENTER));
        all.addView(side, in(Look.dp(this, 88), Look.FILL, Gravity.RIGHT)); setContentView(all); bolt(); upright();
        tilt = new OrientationEventListener(this) { @Override public void onOrientationChanged(int o) { if (o < 0) return; int n = (o + 45) / 90 % 4 * 90, d = Math.abs(o - held); if (n == held || Math.min(d, 360 - d) < 55) return; held = n; upright(); } };
    }
    /** held is how far the phone is turned clockwise from standing up; this screen is drawn for lying on its left side, 270. */
    private void upright() { for (Turn t : new Turn[]{shutter, flash}) { t.deg = (held + 90) % 360; t.invalidate(); } }
    private void say(String s) { if (toast == null) toast = Toast.makeText(this, s, Toast.LENGTH_SHORT); toast.setText(s); toast.show(); }

    /** Up on the shutter, whichever way the phone is held. Anything less is still a press. */
    private class Swipe implements View.OnTouchListener {
        private float x, y; private boolean done;
        @Override public boolean onTouch(View v, MotionEvent e) {
            int a = e.getAction(); if (a == MotionEvent.ACTION_DOWN) { x = e.getX(); y = e.getY(); done = false; return false; } if (done) return true; if (a != MotionEvent.ACTION_MOVE && a != MotionEvent.ACTION_UP) return false;
            double d = Math.toRadians(shutter.deg); if (-Math.sin(d) * (e.getX() - x) - Math.cos(d) * (e.getY() - y) < Look.dp(Shooter.this, 32)) return false;
            done = true; MotionEvent off = MotionEvent.obtain(e); off.setAction(MotionEvent.ACTION_CANCEL); v.onTouchEvent(off); off.recycle(); around(); return true;
        }
    }
    private void around() { if (cam == null || busy) return; if (!New.pair()) { say("This phone has one camera."); return; } front = !front; close(); frame.post(() -> open()); }

    // ---------- flash ----------
    private int mode() { String s = prefs.getString("flash", "auto"); for (int i = 0; i < 3; i++) if (FLASH[i].equals(s) && (can == null || can.contains(s))) return i; return 2; }
    private void bolt() { int m = mode(); flash.setImageResource(BOLTS[m]); flash.setContentDescription(SAYS[m]); }
    private void flash() {
        if (cam == null || busy) return; if (can.size() < 2) { say("This phone has no flash."); return; }
        int m = mode(); do m = (m + 1) % 3; while (!can.contains(FLASH[m])); prefs.edit().putString("flash", FLASH[m]).commit(); bolt(); say(SAYS[m]); try { Camera.Parameters p = cam.getParameters(); p.setFlashMode(FLASH[m]); cam.setParameters(p); } catch (RuntimeException e) { Log.w("zero", "flash", e); }
    }

    // ---------- the camera itself ----------
    @Override protected void onResume() { super.onResume(); New.whole(this); gone = false; Core.get(this).away(false); tilt.enable(); open(); }
    @Override protected void onPause() { super.onPause(); gone = true; Core.get(this).away(true); tilt.disable(); hand.removeCallbacksAndMessages(null); close(); busy = false; focus.setVisibility(View.GONE); }
    public void onRequestPermissionsResult(int why, String[] what, int[] said) { for (int s : said) if (s != 0) { Toast.makeText(this, "SHAKE ZERO!! needs the camera for this. You can allow it in your phone's settings.", Toast.LENGTH_LONG).show(); finish(); return; } }
    public void surfaceCreated(SurfaceHolder h) {} public void surfaceDestroyed(SurfaceHolder h) { top = null; close(); }
    public void surfaceChanged(SurfaceHolder h, int f, int w, int y) { top = h; if (gone) return; if (cam == null) open(); else if (!busy) preview(); }
    private void open() {
        if (cam != null || top == null || gone || !New.mayShoot(this)) return;
        try { cam = New.camera(front); if (cam == null) throw new RuntimeException("none"); } catch (RuntimeException e) { Log.w("zero", "camera " + e); cam = null; if (++tries < 4) hand.postDelayed(() -> open(), 500); else fail(); return; } // it may still be busy with another app
        tries = 0; preview(); if (cam != null && New.pair() && !prefs.getBoolean("around", false)) { prefs.edit().putBoolean("around", true).commit(); say("Swipe up on the shutter to turn the camera."); }
    }
    private void fail() { say("Can't connect to the camera."); finish(); } // in Android 2.2's words
    private void close() { Camera c = cam; cam = null; ready = false; if (c != null) try { c.stopPreview(); c.release(); } catch (RuntimeException ignored) {} }
    private void preview() {
        try {
            if (ready) cam.stopPreview(); ready = false; Camera.Parameters p = cam.getParameters(); Camera.Size pic = null, best = null; List<Camera.Size> all = p.getSupportedPreviewSizes(); float shape = frame.getWidth() > frame.getHeight() && frame.getHeight() > 0 ? (float) frame.getWidth() / frame.getHeight() : 1.5f;
            if (all != null) for (Camera.Size s : all) if (best == null || off(s, shape) * 5000 + Math.abs(s.height - 600) < off(best, shape) * 5000 + Math.abs(best.height - 600)) best = s; if (best != null) { p.setPreviewSize(best.width, best.height); shape = (float) best.width / best.height; }
            all = p.getSupportedPictureSizes(); if (all != null) for (Camera.Size s : all) if (pic == null || cost(s, shape) < cost(pic, shape)) pic = s; if (pic != null) p.setPictureSize(pic.width, pic.height);
            p.setPictureFormat(PixelFormat.JPEG); p.setJpegQuality(90); can = p.getSupportedFlashModes(); if (can == null) can = new ArrayList<String>(); bolt(); if (can.contains(FLASH[mode()])) p.setFlashMode(FLASH[mode()]); if (p.getSupportedFocusModes() != null && p.getSupportedFocusModes().contains("auto")) p.setFocusMode("auto");
            try { cam.setParameters(p); } catch (RuntimeException e) { Log.w("zero", "settings", e); } Camera.Size now = cam.getParameters().getPreviewSize(); if (now != null) { frame.shape = (float) now.width / now.height; frame.requestLayout(); }
            New.straight(cam, this, front); cam.setPreviewDisplay(top); cam.startPreview(); ready = true;
        } catch (Exception e) { Log.w("zero", "preview", e); close(); fail(); }
    }
    /** The same shape as what you saw, and about 1280 wide, because that's the most that is sent. */
    private static float cost(Camera.Size s, float shape) { return off(s, shape) * 6000 + (s.width < 1280 ? (1280 - s.width) * 2 : (s.width - 1280) * .5f); }
    private static float off(Camera.Size s, float shape) { return Math.abs((float) s.width / s.height - shape); }

    // ---------- taking it ----------
    private void press() {
        if (cam == null || !ready || busy) return; busy = true; String m = null; try { m = cam.getParameters().getFocusMode(); } catch (RuntimeException ignored) {} final boolean[] over = {false}; final Runnable go = () -> { if (over[0]) return; over[0] = true; shoot(); };
        if (!"auto".equals(m)) { go.run(); return; } ring(R.drawable.focus_focusing); hand.postDelayed(go, 3500); // some phones never answer
        try { cam.autoFocus((yes, c) -> { if (over[0]) return; ring(yes ? R.drawable.focus_focused : R.drawable.focus_focus_failed); hand.postDelayed(go, 150); }); } catch (RuntimeException e) { go.run(); }
    }
    private void ring(int pic) { focus.setBackgroundResource(pic); focus.setVisibility(View.VISIBLE); }
    private void shoot() {
        if (cam == null || gone) { busy = false; return; }
        try { Camera.Parameters p = cam.getParameters(); p.setRotation(New.turn(held, front)); try { cam.setParameters(p); } catch (RuntimeException ignored) {} ready = false; cam.takePicture(() -> {}, null, (b, c) -> { if (gone || b == null) return; if (write(b)) { setResult(RESULT_OK); finish(); } else { say("Your phone is full."); busy = false; focus.setVisibility(View.GONE); preview(); } }); } // the callback that does nothing is what makes old phones click
        catch (RuntimeException e) { Log.w("zero", "shoot", e); focus.setVisibility(View.GONE); busy = false; say("That didn't work. Try again."); if (cam != null) preview(); }
    }
    private boolean write(byte[] b) { File f = new File(getFilesDir(), "shot"); try { FileOutputStream o = new FileOutputStream(f); try { o.write(b); } finally { o.close(); } return true; } catch (IOException e) { f.delete(); return false; } }
    @Override public boolean onKeyDown(int k, KeyEvent e) { if (k == KeyEvent.KEYCODE_CAMERA) { if (e.getRepeatCount() == 0) press(); return true; } return super.onKeyDown(k, e); } // phones had a button for it
}
