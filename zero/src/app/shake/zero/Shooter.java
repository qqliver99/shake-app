package app.shake.zero;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.hardware.Camera;
import android.media.MediaRecorder;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** SHAKE ZERO!!'s own camera, in the look of the one in Android 2.2: with its bar: cancel, a zoom switch and the shutter (press for a picture, hold for a video, swipe up to turn the camera), and the little bar of settings. Leaves what it took as "shot" in the app's own folder. */
public class Shooter extends Activity implements SurfaceHolder.Callback {
    private static boolean front; // stays the same for a retake
    private static final int MOST = 30, BAR = 76; // seconds of video, and how wide the bar is
    private final Handler hand = new Handler(); private SharedPreferences prefs; private Camera cam; private MediaRecorder rec; private SurfaceHolder top; private boolean ready, busy, gone, zoomed; private int held = 270, tries, zoom; private long since; private String type;
    private Frame frame; private SurfaceView glass; private ImageView focus; private Turn shutter, cancel; private final Turn[] bars = new Turn[3]; private LinearLayout bar, pop, rows; private Switch sw; private Ring ring; private Doors doors; private Clock clock; private OrientationEventListener tilt; private Toast toast;

    /** A picture that stays upright however the phone is held. */
    private static class Turn extends ImageView {
        int deg; float slide; boolean dragged; private long flip; Turn(Context c, int pic, String name) { super(c); setImageResource(pic); setContentDescription(name); setScaleType(ScaleType.CENTER); setFocusable(true); }
        void flip() { flip = SystemClock.uptimeMillis(); dragged = false; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float t = flip == 0 ? 1 : (SystemClock.uptimeMillis() - flip) / 380f, x = getWidth() / 2f, y = getHeight() / 2f; c.save(); c.rotate(-deg, x, y); c.translate(0, -slide); if (t < 1) c.scale(Math.max(.04f, Math.abs((float) Math.cos(Math.PI * t))), 1, x, y); super.onDraw(c); c.restore();
            if (!dragged && slide > 0) { slide = slide < 1 ? 0 : slide * .8f; postInvalidateDelayed(15); } if (t < 1) postInvalidateDelayed(15); else flip = 0;
        }
    }
    /** The switch that used to be for pictures and videos, now for zooming in. Its knob slides. */
    private static class Switch extends View {
        boolean on; private float at; private final Drawable back, knob, in, out; int deg;
        Switch(Context c) { super(c); back = c.getResources().getDrawable(R.drawable.btn_mode_switch_bg); knob = c.getResources().getDrawable(R.drawable.btn_mode_switch_knob); in = c.getResources().getDrawable(R.drawable.zoom_in); out = c.getResources().getDrawable(R.drawable.zoom_out); setFocusable(true); }
        void set(boolean yes) { on = yes; setContentDescription(yes ? "Zoom out" : "Zoom in"); invalidate(); }
        private void put(Canvas c, Drawable d, float y) { int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight(); c.save(); c.translate(getWidth() / 2f, y); if (d != knob) c.rotate(-deg); d.setBounds(-w / 2, -h / 2, w - w / 2, h - h / 2); d.draw(c); c.restore(); }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); knob.setState(getDrawableState()); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float want = on ? 1 : 0; at += (want - at) * .3f; if (Math.abs(want - at) < .02f) at = want; else postInvalidateDelayed(15); int w = back.getIntrinsicWidth(), x = (getWidth() - w) / 2, i = in.getIntrinsicHeight() + Look.dp(getContext(), 3), H = getHeight(); float k = knob.getIntrinsicHeight() / 2f;
            put(c, in, in.getIntrinsicHeight() / 2f); put(c, out, H - out.getIntrinsicHeight() / 2f); back.setBounds(x, i, x + w, H - i); back.draw(c); put(c, knob, H - i - k - at * (H - 2 * i - 2 * k));
        }
    }
    /** Grows out of the shutter while you hold it, and fills up as the video gets longer. */
    private static class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private long from, off; boolean full; Ring(Context c) { super(c); p.setStyle(Paint.Style.STROKE); }
        void start() { from = SystemClock.uptimeMillis(); off = 0; full = false; invalidate(); } void time() { full = true; from = SystemClock.uptimeMillis() - 260; invalidate(); } void stop() { if (from > 0 && off == 0) off = SystemClock.uptimeMillis(); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (from == 0) return; long now = SystemClock.uptimeMillis(); float d = getResources().getDisplayMetrics().density, t = Math.min(1, (now - from) / 260f), u = t - 1, s = 1 + 2.7f * u * u * u + 1.7f * u * u, away = off == 0 ? 1 : 1 - (now - off) / 200f; if (away <= 0) { from = 0; return; }
            float x = getWidth() / 2f, y = getHeight() / 2f, r = (x - 9 * d) + 5 * d * s * away; p.setStrokeWidth(4 * d); p.setColor(0xffe5133f); p.setAlpha((int) (away * (full ? 120 + 50 * Math.sin(now / 160.0) : 170))); c.drawCircle(x, y, r, p);
            if (full) { p.setColor(0xffff3048); p.setAlpha((int) (255 * away)); c.drawArc(new RectF(x - r, y - r, x + r, y + r), -90, Math.min(360, 360f * (now - from - 260) / (MOST * 1000)), false, p); } postInvalidateDelayed(15);
        }
    }
    /** Two doors that shut over the picture while the camera turns around, with a camera spinning on them. */
    private static class Doors extends View {
        private final Paint p = new Paint(); private final Drawable pic; private long from; private boolean open = true; private Runnable then; int deg; Doors(Context c) { super(c); pic = c.getResources().getDrawable(R.drawable.ic_shoot_camera).mutate(); }
        void shut(Runnable then) { this.then = then; open = false; from = SystemClock.uptimeMillis(); invalidate(); } void open() { if (open) return; open = true; from = SystemClock.uptimeMillis(); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (from == 0) return; long now = SystemClock.uptimeMillis(); float t = Math.min(1, (now - from) / 200f), e = t * t * (3 - 2 * t), s = open ? 1 - e : e; int w = getWidth(), h = getHeight(), y = Math.round(h * s / 2); p.setColor(0xff141414); c.drawRect(0, 0, w, y, p); c.drawRect(0, h - y, w, h, p); p.setColor(0xff4a4a4a); int l = Look.dp(getContext(), 1); c.drawRect(0, y - l, w, y, p); c.drawRect(0, h - y, w, h - y + l, p);
            int a = pic.getIntrinsicWidth(), b = pic.getIntrinsicHeight(); c.save(); c.translate(w / 2f, h / 2f); c.rotate(-deg); c.scale((float) Math.cos(now % 700 / 700.0 * 2 * Math.PI) * 1.5f, 1.5f); pic.setAlpha((int) (255 * Math.max(0, s * 2 - 1))); pic.setBounds(-a / 2, -b / 2, a - a / 2, b - b / 2); pic.draw(c); c.restore();
            if (open && t >= 1) { from = 0; return; } if (t >= 1 && then != null) { Runnable r = then; then = null; post(r); } postInvalidateDelayed(15);
        }
    }
    /** How long the video is, upright however the phone is held. */
    private static class Clock extends View {
        int deg, secs; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Drawable dot; Clock(Context c) { super(c); dot = c.getResources().getDrawable(R.drawable.ic_recording_indicator); p.setTextSize(Look.dp(c, 23)); p.setTypeface(Typeface.DEFAULT_BOLD); p.setShadowLayer(2, 1, 1, 0xc0000000); }
        @Override protected void onDraw(Canvas c) { String s = "0:" + (secs < 10 ? "0" : "") + secs; int w = dot.getIntrinsicWidth(), h = dot.getIntrinsicHeight(), g = Look.dp(getContext(), 7); float x = getWidth() / 2f, y = getHeight() / 2f, a = (w + g + p.measureText(s)) / 2; c.rotate(-deg, x, y); dot.setBounds((int) (x - a), (int) (y - h / 2f), (int) (x - a) + w, (int) (y - h / 2f) + h); if (SystemClock.uptimeMillis() / 500 % 2 == 0) dot.draw(c); p.setColor(secs >= MOST - 5 ? 0xffff5050 : -1); c.drawText(s, x - a + w + g, y + p.getTextSize() * .36f, p); }
    }
    /** Fills the screen without stretching: what doesn't fit hangs over the edge. */
    private static class Frame extends FrameLayout {
        float shape = 4f / 3; Frame(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) { int W = MeasureSpec.getSize(w), H = MeasureSpec.getSize(h); setMeasuredDimension(W, H); int x = Math.max(W, Math.round(H * shape)), y = Math.max(H, Math.round(W / shape)); getChildAt(0).measure(MeasureSpec.makeMeasureSpec(x, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(y, MeasureSpec.EXACTLY)); }
        @Override protected void onLayout(boolean c, int l, int t, int r, int b) { View v = getChildAt(0); int x = (r - l - v.getMeasuredWidth()) / 2, y = (b - t - v.getMeasuredHeight()) / 2; v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight()); }
    }
    private static FrameLayout.LayoutParams in(int w, int h, int g) { return new FrameLayout.LayoutParams(w, h, g); }

    @SuppressWarnings("deprecation") @Override protected void onCreate(Bundle b) {
        super.onCreate(b); prefs = Core.get(this).prefs; int full = WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; getWindow().setFlags(full, full);
        frame = new Frame(this); glass = new SurfaceView(this); frame.addView(glass, in(Look.FILL, Look.FILL, Gravity.CENTER)); glass.getHolder().addCallback(this); glass.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        focus = new ImageView(this); focus.setVisibility(View.GONE); FrameLayout left = new FrameLayout(this); left.addView(frame, in(Look.FILL, Look.FILL, Gravity.CENTER)); left.addView(focus, in(dp(90), dp(72), Gravity.CENTER)); left.addView(clock = new Clock(this), in(dp(100), dp(100), Gravity.BOTTOM | Gravity.LEFT));
        bar = Look.box(this, true); bar.setBackgroundResource(R.drawable.ic_viewfinder_iconbar); bar.setGravity(Gravity.CENTER); FrameLayout.LayoutParams k = in(dp(44), Look.WRAP, Gravity.RIGHT | Gravity.CENTER_VERTICAL); k.rightMargin = dp(6); left.addView(bar, k);
        pop = Look.box(this, true); pop.setBackgroundResource(R.drawable.menu_popup); pop.setVisibility(View.GONE); k = in(dp(200), Look.WRAP, Gravity.RIGHT | Gravity.CENTER_VERTICAL); k.rightMargin = dp(52); left.addView(pop, k); left.addView(doors = new Doors(this), in(Look.FILL, Look.FILL, Gravity.CENTER)); left.setOnClickListener(v -> unpop());
        shutter = new Turn(this, R.drawable.ic_shoot_camera, "Press for a picture, hold for a video"); shutter.setBackgroundResource(R.drawable.btn_shutter); shutter.setOnClickListener(v -> press()); shutter.setOnLongClickListener(v -> hold()); shutter.setOnTouchListener(new Swipe());
        cancel = new Turn(this, R.drawable.btn_ic_review_cancel, "Cancel"); cancel.setBackgroundResource(R.drawable.btn_camera_review); cancel.setOnClickListener(v -> finish()); sw = new Switch(this); sw.set(false); sw.setOnClickListener(v -> zoom());
        FrameLayout side = Look.pad(new FrameLayout(this), 0, 10, 0, 0); side.setBackgroundResource(R.drawable.camera_background); side.addView(cancel, in(dp(52), dp(40), Gravity.TOP | Gravity.CENTER_HORIZONTAL)); k = in(dp(60), dp(132), Gravity.TOP | Gravity.CENTER_HORIZONTAL); k.topMargin = dp(66); side.addView(sw, k);
        FrameLayout low = new FrameLayout(this); low.addView(ring = new Ring(this), in(dp(BAR), dp(BAR), Gravity.CENTER)); low.addView(shutter, in(Look.WRAP, Look.WRAP, Gravity.CENTER)); side.addView(low, in(Look.FILL, dp(86), Gravity.BOTTOM));
        LinearLayout all = Look.box(this, false, Look.size(left, 0, Look.FILL, 1), Look.size(side, BAR, Look.FILL, 0)); all.setBackgroundColor(0xff000000); setContentView(all); draw(); upright();
        tilt = new OrientationEventListener(this) { @Override public void onOrientationChanged(int o) { if (o < 0) return; int n = (o + 45) / 90 % 4 * 90, d = Math.abs(o - held); if (n == held || Math.min(d, 360 - d) < 55) return; held = n; upright(); } };
    }
    /** held is how far the phone is turned clockwise from standing up; this screen is drawn for lying on its left side, 270. */
    private void upright() { int d = (held + 90) % 360; for (Turn t : new Turn[]{shutter, cancel, bars[0], bars[1], bars[2]}) if (t != null) { t.deg = d; t.invalidate(); } sw.deg = doors.deg = clock.deg = d; sw.invalidate(); clock.invalidate(); }
    private int dp(float n) { return Look.dp(this, n); }
    private static void show(View v, boolean yes) { v.setVisibility(yes ? View.VISIBLE : View.INVISIBLE); }
    private void draw() { boolean on = rec != null; show(cancel, !on); show(sw, !on); show(clock, on); show(bar, !on && cam != null && bar.getChildCount() > 0); if (on) unpop(); }
    private void unpop() { pop.setVisibility(View.GONE); for (Turn t : bars) if (t != null) t.setBackgroundDrawable(null); }
    private void say(String s) { if (toast == null) toast = Toast.makeText(this, s, Toast.LENGTH_SHORT); toast.setText(s); toast.show(); }

    /** Up on the shutter, whichever way the phone is held: its camera comes along with your finger. Anything less is still a press, or a hold. */
    private class Swipe implements View.OnTouchListener {
        private float x, y; private boolean done;
        private void off(View v, MotionEvent e) { MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); v.onTouchEvent(c); c.recycle(); }
        @Override public boolean onTouch(View v, MotionEvent e) {
            int a = e.getAction(); boolean up = a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL; if (a == MotionEvent.ACTION_DOWN) { x = e.getX(); y = e.getY(); done = false; return false; }
            if (holding) { if (up) { off(v, e); letGo(); } return true; } if (done) return true; double d = Math.toRadians(shutter.deg); float far = (float) (-Math.sin(d) * (e.getX() - x) - Math.cos(d) * (e.getY() - y)); shutter.dragged = !up; shutter.slide = Math.max(0, Math.min(far, dp(32))) * .7f; shutter.invalidate();
            if (a == MotionEvent.ACTION_CANCEL || far < dp(32)) { if (far > dp(8)) v.cancelLongPress(); return false; }
            done = true; off(v, e); shutter.flip(); around(); return true;
        }
    }
    private void around() { if (cam == null || busy || rec != null) return; if (!New.pair()) { say("This phone has one camera."); return; } busy = true; unpop(); doors.shut(() -> { front = !front; zoom = 0; zoomed = false; sw.set(false); busy = false; again(); }); } // the doors open again when there's something to see

    // ---------- zooming in ----------
    private static int number(Camera.Parameters p, String k) { try { return Integer.parseInt(p.get(k)); } catch (RuntimeException e) { return 0; } } // asked for by name, because Android 2.0 has no other way
    /** Which step makes things twice as big, or the biggest one there is. */
    private static int twice(Camera.Parameters p) { int most = "true".equals(p.get("zoom-supported")) ? number(p, "max-zoom") : 0; String s = p.get("zoom-ratios"); if (most > 0 && s != null) { String[] all = s.split(","); for (int i = 0; i < all.length && i < most; i++) try { if (Integer.parseInt(all[i].trim()) >= 200) return i; } catch (NumberFormatException e) { return most; } } return most; }
    private void zoom() {
        if (cam == null || !ready || busy || rec != null) return; int most = 0; try { most = twice(cam.getParameters()); } catch (RuntimeException ignored) {} zoomed = !zoomed; sw.set(zoomed);
        if (most == 0) { say("This phone can't zoom."); hand.postDelayed(() -> { zoomed = false; sw.set(false); }, 350); return; } hand.removeCallbacks(glide); goal = zoomed ? most : 0; step = Math.max(1, (most + 7) / 8); glide.run();
    }
    private int goal, step;
    /** A few steps, so it glides in. */
    private final Runnable glide = new Runnable() { @Override public void run() { if (cam == null || !ready || rec != null || zoom == goal) return; zoom = zoom < goal ? Math.min(goal, zoom + step) : Math.max(goal, zoom - step); try { Camera.Parameters p = cam.getParameters(); p.set("zoom", zoom); cam.setParameters(p); } catch (RuntimeException e) { Log.w("zero", "zoom", e); return; } hand.postDelayed(this, 30); } };

    // ---------- the little bar of settings ----------
    private static final String[][] FLASH = {{"auto", "Auto"}, {"on", "On"}, {"off", "Off"}}, WB = {{"auto", "Auto"}, {"incandescent", "Incandescent"}, {"daylight", "Daylight"}, {"fluorescent", "Fluorescent"}, {"cloudy-daylight", "Cloudy"}}, EFFECT = {{"none", "None"}, {"mono", "Mono"}, {"sepia", "Sepia"}, {"negative", "Negative"}, {"solarize", "Solarize"}, {"posterize", "Posterize"}, {"aqua", "Aqua"}};
    private void icons(Camera.Parameters p) {
        bar.removeAllViews(); bars[0] = bars[1] = bars[2] = null; String f = prefs.getString("flash", "auto"), w = prefs.getString("cam_wb", "auto"); final List<String> fl = p.getSupportedFlashModes(), wb = p.getSupportedWhiteBalance(), ef = p.getSupportedColorEffects(); final boolean some = ef != null && ef.size() > 1, two = New.pair();
        if (some || two) icon(0, R.drawable.ic_viewfinder_settings, "Settings", () -> { if (two) { head("Camera"); option("Back", !front, () -> { if (front) around(); }); option("Front", front, () -> { if (!front) around(); }); } if (some) list("Color effect", "cam_effect", "none", EFFECT, ef); });
        if (wb != null && wb.size() > 1) icon(1, w.equals("incandescent") ? R.drawable.ic_viewfinder_wb_incandescent : w.equals("daylight") ? R.drawable.ic_viewfinder_wb_daylight : w.equals("fluorescent") ? R.drawable.ic_viewfinder_wb_fluorescent : w.equals("cloudy-daylight") ? R.drawable.ic_viewfinder_wb_cloudy : R.drawable.ic_viewfinder_wb_auto, "White balance", () -> list("White balance", "cam_wb", "auto", WB, wb));
        if (fl != null && fl.size() > 1) icon(2, f.equals("on") ? R.drawable.ic_viewfinder_flash_on : f.equals("off") ? R.drawable.ic_viewfinder_flash_off : R.drawable.ic_viewfinder_flash_auto, "Flash mode", () -> list("Flash mode", "flash", "auto", FLASH, fl)); upright();
    }
    private void icon(int n, int pic, final String name, final Runnable fill) {
        final Turn t = bars[n] = new Turn(this, pic, name); bar.addView(t, Look.at(dp(36), dp(46), 0));
        t.setOnClickListener(v -> { boolean same = pop.getVisibility() == View.VISIBLE && name.equals(pop.getTag()); unpop(); if (same || busy || rec != null) return; rows = Look.box(this, true); fill.run(); pop.removeAllViews(); ScrollView s = new ScrollView(this); s.addView(rows); pop.addView(s, Look.at(Look.FILL, Look.WRAP, 0)); pop.setTag(name); pop.setVisibility(View.VISIBLE); t.setBackgroundResource(R.drawable.ic_viewfinder_iconbar_highlight); });
    }
    private void head(String s) { TextView t = Look.text(this, s, 14, -1, true); t.setBackgroundResource(R.drawable.optionheader_background); Look.pad(t, 9, 3, 8, 3); rows.addView(t, Look.at(Look.FILL, Look.WRAP, 0)); }
    private void option(String s, boolean on, Runnable go) { ImageView i = new ImageView(this); i.setImageResource(on ? R.drawable.ic_menuselect_on : R.drawable.ic_menuselect_off); LinearLayout l = Look.box(this, false, Look.size(Look.text(this, s, 17, -1, false), 0, Look.WRAP, 1), Look.size(i, Look.WRAP, Look.WRAP, 0)); l.setGravity(Gravity.CENTER_VERTICAL); l.setMinimumHeight(dp(40)); l.setFocusable(true); l.setBackgroundResource(R.drawable.list_selector_background); Look.pad(l, 11, 0, 7, 0); l.setOnClickListener(v -> { unpop(); go.run(); }); rows.addView(l, Look.at(Look.FILL, Look.WRAP, 0)); rows.addView(Look.line(this)); }
    private void list(String name, final String key, String normal, String[][] all, List<String> can) { head(name); String now = prefs.getString(key, normal); if (!can.contains(now)) now = normal; for (final String[] o : all) if (can.contains(o[0])) option(o[1], o[0].equals(now), () -> { prefs.edit().putString(key, o[0]).commit(); if (cam == null || busy) return; try { Camera.Parameters p = cam.getParameters(); wishes(p); cam.setParameters(p); } catch (RuntimeException e) { Log.w("zero", "setting", e); } icons(cam.getParameters()); draw(); }); }
    private String wish(List<String> can, String key, String normal) { String v = prefs.getString(key, normal); return can == null ? null : can.contains(v) ? v : can.contains(normal) ? normal : null; }
    private void wishes(Camera.Parameters p) { String f = wish(p.getSupportedFlashModes(), "flash", "auto"), w = wish(p.getSupportedWhiteBalance(), "cam_wb", "auto"), e = wish(p.getSupportedColorEffects(), "cam_effect", "none"); if (f != null) p.setFlashMode(f); if (w != null) p.setWhiteBalance(w); if (e != null) p.setColorEffect(e); }

    // ---------- the camera itself ----------
    @Override protected void onResume() { super.onResume(); New.whole(this); gone = false; Core.get(this).away(false); tilt.enable(); open(); }
    @Override protected void onPause() { super.onPause(); gone = true; Core.get(this).away(true); tilt.disable(); hand.removeCallbacksAndMessages(null); if (rec != null) { stop(); shot().delete(); } holding = false; ring.stop(); close(); busy = false; focus.setVisibility(View.GONE); draw(); }
    private File shot() { return new File(getFilesDir(), "shot"); }
    public void onRequestPermissionsResult(int why, String[] what, int[] said) { if (why == 9) { if (said.length > 0) say(said[0] == 0 ? "Now hold it to record." : "SHAKE ZERO!! needs the microphone for videos. You can allow it in your phone's settings."); return; } for (int s : said) if (s != 0) { Toast.makeText(this, "SHAKE ZERO!! needs the camera for this. You can allow it in your phone's settings.", Toast.LENGTH_LONG).show(); finish(); return; } }
    public void surfaceCreated(SurfaceHolder h) {} public void surfaceDestroyed(SurfaceHolder h) { top = null; if (rec != null) { stop(); shot().delete(); } close(); }
    public void surfaceChanged(SurfaceHolder h, int f, int w, int y) { top = h; if (gone) return; if (cam == null) open(); else if (!busy && rec == null) preview(); }
    private void open() {
        if (cam != null || top == null || gone || !New.mayShoot(this)) return;
        try { cam = New.camera(front); if (cam == null) throw new RuntimeException("none"); } catch (RuntimeException e) { Log.w("zero", "camera " + e); cam = null; if (++tries < 4) hand.postDelayed(() -> open(), 500); else fail(); return; } // it may still be busy with another app
        tries = 0; preview(); if (cam != null && !prefs.getBoolean("hold", false)) { prefs.edit().putBoolean("hold", true).commit(); say("Hold the button to record." + (New.pair() ? " Swipe it up to turn the camera." : "")); }
    }
    private void fail() { say(broke ? "This phone couldn't record a video." : "Can't connect to the camera."); finish(); } // in Android 2.2's words
    private void close() { Camera c = cam; cam = null; ready = false; if (c != null) try { c.stopPreview(); c.release(); } catch (RuntimeException ignored) {} }
    /** With a new surface too: old Androids show nothing when one is used twice. */
    private void again() { close(); draw(); glass.setVisibility(View.GONE); hand.post(() -> glass.setVisibility(View.VISIBLE)); }
    private void preview() {
        try {
            if (ready) cam.stopPreview(); ready = false; Camera.Parameters p = cam.getParameters(); Camera.Size pic = null, best = null; List<Camera.Size> all = p.getSupportedPreviewSizes(); float shape = frame.getWidth() > frame.getHeight() && frame.getHeight() > 0 ? (float) frame.getWidth() / frame.getHeight() : 1.5f;
            if (all != null) for (Camera.Size s : all) if (best == null || off(s, shape) * 5000 + Math.abs(s.height - 600) < off(best, shape) * 5000 + Math.abs(best.height - 600)) best = s; if (best != null) { p.setPreviewSize(best.width, best.height); shape = (float) best.width / best.height; }
            all = p.getSupportedPictureSizes(); if (all != null) for (Camera.Size s : all) if (pic == null || cost(s, shape) < cost(pic, shape)) pic = s; if (pic != null) p.setPictureSize(pic.width, pic.height);
            p.setPictureFormat(PixelFormat.JPEG); p.setJpegQuality(90); wishes(p); if (zoom > 0) p.set("zoom", zoom); if (p.getSupportedFocusModes() != null && p.getSupportedFocusModes().contains("auto")) p.setFocusMode("auto");
            try { cam.setParameters(p); } catch (RuntimeException e) { Log.w("zero", "settings", e); } Camera.Size now = cam.getParameters().getPreviewSize(); if (now != null) { frame.shape = (float) now.width / now.height; frame.requestLayout(); }
            New.straight(cam, this, front); cam.setPreviewDisplay(top); cam.startPreview(); ready = true; icons(p); draw(); hand.postDelayed(() -> doors.open(), 150);
        } catch (Exception e) { Log.w("zero", "preview", e); close(); fail(); }
    }
    /** The same shape as what you saw, and about 1280 wide, because that's the most that is sent. */
    private static float cost(Camera.Size s, float shape) { return off(s, shape) * 6000 + (s.width < 1280 ? (1280 - s.width) * 2 : (s.width - 1280) * .5f); }
    private static float off(Camera.Size s, float shape) { return Math.abs((float) s.width / s.height - shape); }

    // ---------- taking it ----------
    private void press() {
        unpop(); if (cam == null || !ready || busy || rec != null) return; busy = true; String m = null; try { m = cam.getParameters().getFocusMode(); } catch (RuntimeException ignored) {} final boolean[] over = {false}; final Runnable go = () -> { if (over[0]) return; over[0] = true; shoot(); };
        if (!"auto".equals(m)) { go.run(); return; } box(R.drawable.focus_focusing); hand.postDelayed(go, 3500); // some phones never answer
        try { cam.autoFocus((yes, c) -> { if (over[0]) return; box(yes ? R.drawable.focus_focused : R.drawable.focus_focus_failed); hand.postDelayed(go, 150); }); } catch (RuntimeException e) { go.run(); }
    }
    private void box(int pic) { focus.setBackgroundResource(pic); focus.setVisibility(View.VISIBLE); }
    private void shoot() {
        if (cam == null || gone) { busy = false; return; }
        try { Camera.Parameters p = cam.getParameters(); p.setRotation(New.turn(held, front)); try { cam.setParameters(p); } catch (RuntimeException ignored) {} ready = false; cam.takePicture(() -> {}, null, (b, c) -> { if (gone || b == null) return; if (write(b)) { setResult(RESULT_OK); finish(); } else { say("Your phone is full."); busy = false; focus.setVisibility(View.GONE); preview(); } }); } // the callback that does nothing is what makes old phones click
        catch (RuntimeException e) { Log.w("zero", "shoot", e); focus.setVisibility(View.GONE); busy = false; say("That didn't work. Try again."); if (cam != null) preview(); }
    }
    // ---------- hold it: a video ----------
    private boolean holding, broke;
    private boolean hold() {
        if (cam == null || !ready || busy || rec != null) return false; if (!New.mayHear(this)) return true; holding = busy = true; unpop(); ring.start(); hand.postDelayed(() -> film(), 300); return true; // the ring gets to grow first, because starting can keep the phone busy
    }
    private void letGo() { holding = false; if (rec == null) { ring.stop(); return; } long left = 1000 - (SystemClock.uptimeMillis() - since); if (left > 0) hand.postDelayed(() -> made(), left); else made(); } // less than a second makes some phones choke
    /** Videos everyone's SHAKE!! can play if this phone can make them, and otherwise the ones phones made in 2009. */
    private void film() {
        if (cam == null || gone || !holding) { busy = false; ring.stop(); return; } try { Camera.Parameters p = cam.getParameters(); List<String> f = p.getSupportedFocusModes(); if (f != null && f.contains("continuous-video")) { p.setFocusMode("continuous-video"); cam.setParameters(p); } } catch (RuntimeException ignored) {}
        for (int go = Build.VERSION.SDK_INT >= 11 ? 0 : Build.VERSION.SDK_INT >= 10 ? 1 : 2; go < 6 && rec == null; go++) {
            MediaRecorder r = new MediaRecorder(); FileOutputStream o = null;
            try {
                cam.unlock(); r.setCamera(cam); r.setAudioSource(MediaRecorder.AudioSource.MIC); r.setVideoSource(MediaRecorder.VideoSource.CAMERA);
                if (go == 0) New.film(r, front); else { r.setOutputFormat(go == 1 ? MediaRecorder.OutputFormat.MPEG_4 : MediaRecorder.OutputFormat.THREE_GPP); int w = go < 3 ? 640 : go == 5 ? 176 : go == 3 ? 320 : 352, h = go < 3 ? 480 : go == 5 ? 144 : go == 3 ? 240 : 288; r.setVideoSize(w, h); r.setVideoFrameRate(go == 5 ? 15 : 20); New.rates(r, w > 400 ? 1500000 : w > 200 ? 500000 : 192000, go == 1); r.setVideoEncoder(go > 3 ? MediaRecorder.VideoEncoder.H263 : MediaRecorder.VideoEncoder.H264); r.setAudioEncoder(go == 1 ? 3 : MediaRecorder.AudioEncoder.AMR_NB); }
                New.hint(r, held, front); o = new FileOutputStream(shot()); r.setOutputFile(o.getFD()); r.setMaxDuration(MOST * 1000); r.setPreviewDisplay(top.getSurface()); r.setOnInfoListener((m, what, x) -> { if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED && rec == m) made(); }); r.setOnErrorListener((m, what, x) -> { if (rec == m) made(); });
                r.prepare(); r.start(); rec = r; type = go < 2 ? "video/mp4" : "video/3gpp";
            } catch (Exception e) { Log.w("zero", "film " + go + " " + e); try { r.release(); } catch (RuntimeException ignored) {} try { cam.lock(); } catch (Exception ignored) {} if (top != null && go < 5) try { cam.setPreviewDisplay(top); cam.startPreview(); } catch (Exception ignored) {} }
            finally { if (o != null) try { o.close(); } catch (IOException ignored) {} }
        }
        busy = false; if (rec == null) { shot().delete(); holding = false; ring.stop(); final Camera c = cam; cam = null; ready = false; broke = true; new Thread(() -> { try { c.stopPreview(); } catch (RuntimeException ignored) {} c.release(); }).start(); say("This phone couldn't record a video."); again(); return; } /* on its own, because some cameras get stuck here */
        since = SystemClock.uptimeMillis(); ring.time(); tick.run(); draw(); if (!holding) letGo();
    }
    private final Runnable tick = new Runnable() { @Override public void run() { if (rec == null) return; clock.secs = (int) ((SystemClock.uptimeMillis() - since) / 1000); clock.invalidate(); hand.postDelayed(this, 250); } };
    /** False if nothing was recorded. */
    private boolean stop() { MediaRecorder r = rec; if (r == null) return false; rec = null; boolean ok = true; try { r.stop(); } catch (RuntimeException e) { ok = false; } r.release(); if (cam != null) try { cam.lock(); } catch (Exception ignored) {} return ok && shot().length() > 0; }
    private void made() { if (rec == null) return; holding = false; boolean ok = stop(); ring.stop(); close(); draw(); if (ok) { setResult(RESULT_OK, new Intent().putExtra("type", type)); finish(); } else { shot().delete(); say("That was too short."); again(); } }

    private boolean write(byte[] b) { File f = shot(); try { FileOutputStream o = new FileOutputStream(f); try { o.write(b); } finally { o.close(); } return true; } catch (IOException e) { f.delete(); return false; } }
    @Override public boolean onKeyDown(int k, KeyEvent e) { if (k == KeyEvent.KEYCODE_CAMERA) { if (e.getRepeatCount() == 0) press(); return true; } if (k == KeyEvent.KEYCODE_BACK && pop.getVisibility() == View.VISIBLE) { unpop(); return true; } return super.onKeyDown(k, e); } // phones had a button for it
}
