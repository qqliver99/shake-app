package app.shake.zero;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.*;
import android.view.*;

/** The update video: SHAKE!! 7.0's, the way a phone from 2010 would do it. Everything is a function of the time, so it stays in step with the music. It can't be skipped: leave in the middle and it starts again. */
public class Intro extends Activity {
    static final String NUMBER = "1.1"; // raise it to show the next one
    // The music: a drum roll from ROLL to OPEN, a note for each of HITS, and a crash at BOOM.
    private static final float ROLL = .5f, OPEN = 2.14f, WELCOME = 4.08f, BOOM = 5.17f, FADE = 7.35f, END = 7.9f;
    private static final float[] HITS = {2.16f, 2.54f, 2.9f, 3.26f, 3.71f}; private static final String[] WORDS = {"Shake!", "Snap!", "Stickers!", "Replies!", "Bluetooth!"}; private static final int[] SCREENS = {R.drawable.in_shake, R.drawable.in_snap, R.drawable.in_stickers, R.drawable.in_reply, R.drawable.in_blue};
    private static final int[] LIGHTS = {0xffff3b30, 0xff3b8cff, 0xffffc400, 0xff4cd137};
    private Show show; private MediaPlayer tune; private long start; private boolean over;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); setVolumeControlStream(AudioManager.STREAM_MUSIC); setContentView(show = new Show(this)); }
    @Override protected void onResume() {
        super.onResume(); start = 0; int id = getResources().getIdentifier("intro", "raw", getPackageName()); if (id != 0) try { tune = MediaPlayer.create(this, id); } catch (RuntimeException ignored) {} // without music it still goes on
        show.postDelayed(begin, 250);
    }
    private final Runnable begin = new Runnable() { @Override public void run() { if (tune != null) try { tune.start(); } catch (RuntimeException ignored) {} start = SystemClock.uptimeMillis(); show.invalidate(); } };
    @Override protected void onPause() { super.onPause(); show.removeCallbacks(begin); start = 0; if (tune != null) { tune.release(); tune = null; } }
    @Override public boolean onKeyDown(int k, KeyEvent e) { return k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_SEARCH || super.onKeyDown(k, e); }
    private void end() { if (over) return; over = true; Core.get(this).prefs.edit().putString("intro", NUMBER).commit(); finish(); }

    private static float clamp(float x) { return Math.max(0, Math.min(1, x)); }
    private static float out(float x) { x = 1 - clamp(x); return 1 - x * x * x; }
    private static float into(float x) { x = clamp(x); return x * x * x; }
    private static float back(float x) { x = clamp(x) - 1; return 1 + 2.7f * x * x * x + 1.7f * x * x; } // goes a little too far, then settles
    private static float sin(double a) { return (float) Math.sin(a); }

    private class Show extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), fast = new Paint(Paint.FILTER_BITMAP_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG); private final Bitmap[] screens = new Bitmap[5], bits = new Bitmap[9]; private final Bitmap env; private final RectF box = new RectF(); private final Path rays = new Path(); private float W, H, u;
        Show(Context c) {
            super(c); BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565; for (int i = 0; i < 5; i++) screens[i] = BitmapFactory.decodeResource(getResources(), SCREENS[i], o);
            String[] s = {"silly", "party", "love", "cool", "wow", "woohoo", "haha", "smirk", "hi"}; for (int i = 0; i < 9; i++) bits[i] = Look.art(c, getResources().getIdentifier("st_" + s[i], "drawable", c.getPackageName()), 64, 64); env = Look.art(c, R.drawable.envelope, 200, 132); text.setTypeface(Look.font(c, true)); text.setTextAlign(Paint.Align.CENTER);
        }
        @Override protected void onSizeChanged(int w, int h, int a, int b) { W = w; H = h; u = Math.min(W, H * .6f) / 100; float r = (float) Math.hypot(W, H); rays.reset(); for (int i = 0; i < 12; i++) { double x = i * Math.PI / 6, y = x + Math.PI / 12; rays.moveTo(0, 0); rays.lineTo(r * (float) Math.cos(x), r * sin(x)); rays.lineTo(r * (float) Math.cos(y), r * sin(y)); rays.close(); } }
        @Override protected void onDraw(Canvas c) { if (start == 0) { c.drawColor(0xff000000); return; } float t = (SystemClock.uptimeMillis() - start) / 1000f; if (t >= END) { c.drawColor(0xff000000); end(); return; } seek(c, t); invalidate(); }

        private void words(Canvas c, String s, float size, float x, float y, int fill, float line, float seen) {
            if (seen <= .01f) return; text.setShader(null); text.setTextSize(size); float w = text.measureText(s); if (w > W * .92f) text.setTextSize(size * W * .92f / w); int a = Math.round(255 * seen); y += text.getTextSize() * .36f;
            if (line > 0) { text.setStyle(Paint.Style.STROKE); text.setStrokeJoin(Paint.Join.ROUND); text.setStrokeWidth(line); text.setColor(fill == -1 ? 0xff1a1208 : -1); text.setAlpha(a); c.drawText(s, x, y, text); text.setStyle(Paint.Style.FILL); }
            text.setColor(fill); text.setAlpha(a); c.drawText(s, x, y, text);
        }
        private void picture(Canvas c, Bitmap b, float w, float h, int a) { if (b == null || a <= 0) return; if (b.getWidth() > b.getHeight()) { h = w * .96f; w = h * b.getWidth() / b.getHeight(); } box.set(-w / 2, -h / 2, w / 2, h / 2); p.setStyle(Paint.Style.FILL); p.setColor(0xff8a8a8a); p.setAlpha(a); float e = u * .7f; c.drawRect(box.left - e, box.top - e, box.right + e, box.bottom + e, p); fast.setAlpha(a); c.drawBitmap(b, null, box, fast); }
        private void centred(Canvas c, Bitmap b, float w, float h, float seen) { if (b == null || seen <= .01f) return; fast.setAlpha(Math.round(255 * clamp(seen))); box.set(-w / 2, -h / 2, w / 2, h / 2); c.drawBitmap(b, null, box, fast); }

        private void seek(Canvas c, float t) {
            float roll = clamp((t - ROLL) / (OPEN - ROLL)), boom = t - BOOM, jolt = boom > 0 ? (float) Math.exp(-boom * 6) * 3.2f * u : 0, mx = W / 2, my = H / 2; boolean bright = t >= OPEN && t < WELCOME + .3f || boom > 0;
            c.save(); c.translate(sin(t * 71) * jolt, sin(t * 83 + 1.5) * jolt); c.drawColor(bright ? 0xffff8a00 : 0xff000000);
            if (bright) { c.save(); c.translate(mx, my); c.rotate(t * 14); p.setStyle(Paint.Style.FILL); p.setColor(0xffffab1a); c.drawPath(rays, p); c.restore(); }
            if (t < OPEN + .1f || t > WELCOME && boom < 0) lights(c, t, t < OPEN ? clamp(t / .4f) : clamp((t - WELCOME) / .35f) * .5f);
            float dark = t < WELCOME ? 0 : boom < 0 ? out((t - WELCOME) / .3f) : 0; if (dark > 0) { c.drawColor(Math.round(255 * dark) << 24); lights(c, t, dark * .5f); }
            // ZERO's own screens rushing past, faster and faster
            if (t > ROLL - .1f && t < OPEN + .1f) for (int i = 0; i < 8; i++) {
                float run = i / 8f + roll * .9f + roll * roll * 1.9f, k = run % 1, z = k * k * 1.5f + .06f, a = i * 2.4f, seen = clamp((t - ROLL + .1f) / .3f) * clamp(k / .25f) * clamp((1 - k) / .1f) * (1 - clamp((t - OPEN) / .1f));
                c.save(); c.translate(mx + (float) Math.cos(a) * 62 * u * z * 1.5f, my + sin(a) * 80 * u * z * 1.5f); c.rotate(sin(a * 3) * 9); picture(c, screens[i % 5], 64 * u * z, 96 * u * z, Math.round(255 * seen)); c.restore();
            }
            // the envelope shakes harder and harder until it bursts
            float burst = clamp((t - OPEN + .03f) / .22f), w = (float) Math.pow(roll, 1.3); if (burst < 1) { float s = .55f + .15f * out(t / .5f) + .4f * roll + burst * 2.2f; c.save(); c.translate(mx + sin(t * 47) * 7 * u * w, my + sin(t * 39 + 1.5) * 2 * u * w); c.rotate(sin(t * 47 + .6) * 13 * w); c.scale(s, s); centred(c, env, 62 * u, 62 * u * env.getHeight() / env.getWidth(), out(t / .35f) * (1 - burst)); c.restore(); }
            // one screen for every note
            for (int i = 0; i < 5; i++) {
                float on = t - HITS[i], off = t - (i < 4 ? HITS[i + 1] : WELCOME), l = into((off + .07f) / .26f), a = back((on + .05f) / .24f); int side = i % 2 == 1 ? 1 : -1; if (on < -.05f || l >= 1) continue;
                float s = .35f + .65f * a + l * .5f + on * .05f, seen = clamp((on + .05f) / .07f) * (1 - clamp((l - .6f) / .4f)); c.save(); c.translate(mx + side * l * W, my + 7 * u + (1 - a) * 30 * u); c.rotate(side * (2.5f + l * 12)); c.scale(s, s); picture(c, screens[i], 64 * u, 96 * u, Math.round(255 * seen)); c.restore();
                float q = .3f + .7f * back((on + .02f) / .2f); c.save(); c.translate(mx, my - 56 * u); c.rotate(side * 5); c.scale(q, q); words(c, WORDS[i], 17 * u, 0, 0, -1, 3.2f * u, clamp((on + .02f) / .06f) * (1 - clamp(l / .4f))); c.restore();
            }
            if (boom > 0) { // stickers fly everywhere
                float k = out(boom / 1.1f); for (int i = 0; i < 18; i++) { float a = i / 18f * 6.283f + i % 3 * .2f, far = (38 + i * 37 % 26) * u; c.save(); c.translate(mx + (float) Math.cos(a) * far * k, my + sin(a) * far * 1.6f * k + boom * boom * 7 * u); c.rotate((i % 2 == 1 ? 1 : -1) * boom * 110); float s = .5f + .5f * k; c.scale(s, s); centred(c, bits[i % 9], 20 * u, 20 * u, clamp(boom / .06f) * (1 - clamp((boom - 1.5f) / .5f))); c.restore(); }
                if (boom < .6f) { p.setStyle(Paint.Style.STROKE); p.setColor(-1); p.setAlpha(Math.round(255 * (1 - boom / .6f))); p.setStrokeWidth(2.5f * u); c.drawCircle(mx, my, (.2f + out(boom / .6f) * 2.4f) * 30 * u, p); p.setStyle(Paint.Style.FILL); }
            }
            float hi = clamp((t - WELCOME - .06f) / .18f); words(c, "Welcome to...", 11.5f * u, mx, my - 27 * u + (1 - out((t - WELCOME - .06f) / .4f)) * 8 * u, boom > 0 ? 0xff1a1208 : -1, boom > 0 ? 2.4f * u : 0, hi);
            if (boom > -.09f) { float s = boom < 0 ? 1 - boom * 30 : 1 + sin(boom * 16) * .1f * (float) Math.exp(-boom * 4) + boom * .02f; c.save(); c.translate(mx, my + 2 * u); c.rotate(-5); c.scale(s, s); zero(c, clamp((boom + .09f) / .05f)); c.restore(); }
            c.restore(); float fade = clamp((t - FADE) / (END - FADE)); if (fade > 0) c.drawColor(Math.round(255 * fade) << 24);
        }
        /** Big and shiny, like everything was in 2010. */
        private void zero(Canvas c, float seen) {
            float size = 31 * u; words(c, "ZERO!!", size, 0, 0, -1, 6 * u, seen); if (shine == null) shine = new LinearGradient(0, -size * .4f, 0, size * .4f, new int[]{0xffffffff, 0xffd9ecff, 0xff3f9bff, 0xff0a5bd6}, new float[]{0, .47f, .53f, 1}, Shader.TileMode.CLAMP);
            text.setShader(shine); text.setAlpha(Math.round(255 * seen)); c.drawText("ZERO!!", 0, text.getTextSize() * .36f, text); text.setShader(null);
        }
        private LinearGradient shine;
        /** Coloured lights running along a grid: the wallpaper that moved. */
        private void lights(Canvas c, float t, float seen) {
            if (seen <= .01f) return; float g = 9 * u; p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 16; i++) { boolean flat = i % 2 == 0; float speed = (flat ? W : H) * (.55f + i * 37 % 50 / 100f), all = (flat ? W : H) + 40 * u, at = (speed * t + i * 131 % 100 / 100f * all) % all - 20 * u, row = (i * 53 % 23) * g * .7f % (flat ? H : W); if (i % 4 > 1) at = (flat ? W : H) - at; int dir = i % 4 > 1 ? 1 : -1; p.setColor(LIGHTS[i % 4]);
                for (int k = 0; k < 8; k++) { p.setAlpha(Math.round(255 * seen * (1 - k / 8f) * .9f)); float q = at + dir * k * 2.4f * u, s = 1.1f * u; if (flat) c.drawRect(q - s, row - s, q + s, row + s, p); else c.drawRect(row - s, q - s, row + s, q + s, p); } }
        }
    }
}
