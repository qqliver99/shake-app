package app.shake.zero;

import android.app.Dialog;
import android.graphics.*;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;

/** The filters, and videos made again with things on top. The work is done in native/, because Android couldn't do this until years after 2.0. */
final class Film {
    static final boolean OK; static { boolean ok = false; try { System.loadLibrary("film"); ok = true; } catch (Throwable e) { android.util.Log.w("zero", "film", e); } OK = ok; }
    static final int LONGEST = 60; private static boolean busy;
    private static native int count(); private static native String name(int i); private static native int done(); static native void halt();
    private static native boolean look(int[] px, int w, int h, int filter, int amount, int ms); private static native int[] first(String path, int most); private static native int film(String from, String to, int most, int fps, int filter, int amount, int[] over, int w, int h, boolean fancy, String clip);

    static void stop() { if (busy) halt(); }
    static String[] names() { if (!OK) return new String[]{"None"}; String[] n = new String[count()]; for (int i = 0; i < n.length; i++) n[i] = name(i); return n; }
    /** A picture this big, through a filter. */
    static Bitmap look(Bitmap b, int filter, int amount, int w, int h) {
        Bitmap o = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565); new Canvas(o).drawBitmap(b, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG)); if (filter == 0 || !OK) return o;
        int[] px = new int[w * h]; o.getPixels(px, 0, w, 0, 0, w, h); if (look(px, w, h, filter, amount, 1000)) o.setPixels(px, 0, w, 0, 0, w, h); return o;
    }
    /** How big videos get: small on the phones from back then, or one would take all day. */
    private static int most() { int n = Runtime.getRuntime().availableProcessors(); return Build.VERSION.SDK_INT < 9 ? 320 : Build.VERSION.SDK_INT < 14 ? 480 : n < 4 ? 640 : 1280; }

    /** A video that's about to be edited: its first frame, and how long it is. */
    static class Start { Bitmap pic; int ms; }
    static Start open(String path) { if (!OK) return null; int[] n = first(path, most()); if (n == null) return null; Start s = new Start(); s.ms = n[2]; s.pic = Bitmap.createBitmap(n, 3, n[0], n[0], n[1], Bitmap.Config.RGB_565); return s; }

    private static boolean copy(Main m, int from, File to) { try { InputStream i = m.getResources().openRawResource(from); OutputStream o = new FileOutputStream(to); try { byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); } finally { o.close(); i.close(); } return true; } catch (IOException e) { to.delete(); return false; } }

    interface Paint2 { void paint(Canvas c, int w, int h); } interface Done { void done(boolean made, boolean skipped); }
    /** Makes the video again while the person watches the numbers go up. top: draws what goes on it. skip: what the button says. end: the clip that goes after it, R.raw.end_zero or R.raw.end_shake, or 0. */
    static void make(final Main m, final File from, final File to, final int filter, final int amount, final Paint2 top, final int end, String title, String skip, final Done done) {
        if (busy) { m.say("Still working on the last video. Try again in a moment."); done.done(false, true); return; } busy = true; final boolean[] out = {false}; final TextView t = Look.text(m, "0%", 40, -1, false); t.setGravity(android.view.Gravity.CENTER); final ProgressBar bar = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        final Dialog d = m.ask(new Look.Ask(m, R.drawable.ic_dialog_info, title).view(Look.pad(Look.box(m, true, t, Look.size(bar, Look.FILL, 18, 0), Look.gap(Look.size(Look.text(m, Build.VERSION.SDK_INT < 14 ? "This takes a while on an old phone. Keep this open." : "Keep this open.", 14, Look.GREY, false), Look.FILL, Look.WRAP, 0), 0, 8, 0, 0)), 14, 4, 14, 12)).button(skip, () -> { out[0] = true; halt(); }).firm()); d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final Handler h = new Handler(); final Runnable look = new Runnable() { public void run() { int n = done(); t.setText(n / 10 + "%"); bar.setProgress(n); h.postDelayed(this, 300); } }; h.postDelayed(look, 400);
        Thread w = new Thread(() -> {
            int r = -1; File z = end == 0 ? null : new File(to.getPath() + ".end"); if (z != null && !copy(m, end, z)) z = null; try { int[] s = first(from.getPath(), most()); if (s != null && !out[0]) { int a = s[0], b = s[1]; s = null; Bitmap o = Bitmap.createBitmap(a, b, Bitmap.Config.ARGB_8888); top.paint(new Canvas(o), a, b); int[] px = new int[a * b]; o.getPixels(px, 0, a, 0, 0, a, b); o.recycle(); if (!out[0]) r = film(from.getPath(), to.getPath(), most(), Build.VERSION.SDK_INT < 14 ? 15 : 30, filter, amount, px, a, b, Build.VERSION.SDK_INT >= 14, z == null ? null : z.getPath()); } } catch (OutOfMemoryError e) { r = -3; } if (z != null) z.delete();
            final boolean ok = r == 0 && !out[0]; if (!ok) to.delete(); h.post(() -> { busy = false; h.removeCallbacks(look); if (d.isShowing()) try { d.dismiss(); } catch (RuntimeException gone) {} done.done(ok, out[0]); });
        }, "film"); w.setPriority(Thread.NORM_PRIORITY - 1); w.start();
    }
}
