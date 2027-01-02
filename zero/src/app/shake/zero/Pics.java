package app.shake.zero;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import java.io.*;
import org.json.JSONObject;

/** Pictures: opening them without filling a small phone's memory, and making little ones. */
final class Pics {
    static Bitmap open(String path, int most) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(path, o); if (o.outWidth <= 0) return null;
        int k = 1; while (Math.max(o.outWidth, o.outHeight) / (k * 2) >= most) k *= 2; o = new BitmapFactory.Options(); o.inSampleSize = k; o.inPreferredConfig = Bitmap.Config.RGB_565;
        for (int go = 0; go < 3; go++, o.inSampleSize *= 2) try { return fit(BitmapFactory.decodeFile(path, o), most); } catch (OutOfMemoryError e) { System.gc(); } return null;
    }
    static Bitmap fit(Bitmap b, int most) { if (b == null) return null; int m = Math.max(b.getWidth(), b.getHeight()); return m <= most ? b : Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() * most / m), Math.max(1, b.getHeight() * most / m), true); }
    static Bitmap data(String url) { if (url == null || url.length() < 30) return null; try { byte[] b = Util.from64(url.substring(url.indexOf(',') + 1)); return BitmapFactory.decodeByteArray(b, 0, b.length); } catch (OutOfMemoryError e) { return null; } }
    static byte[] jpeg(Bitmap b, int q) { ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o); return o.toByteArray(); }
    /** As text small enough to travel with a message. */
    static String url(Bitmap b, int side, int most) { if (b == null) return null; b = fit(b, side); for (int q = 70; q > 10; q -= 15) { String s = "data:image/jpeg;base64," + Util.to64(jpeg(b, q)); if (s.length() < most) return s; } return null; }
    static Bitmap square(Bitmap b, int side) { int n = Math.min(b.getWidth(), b.getHeight()); Bitmap o = Bitmap.createBitmap(side, side, Bitmap.Config.RGB_565); Canvas c = new Canvas(o); c.drawColor(-1); c.drawBitmap(b, new Rect((b.getWidth() - n) / 2, (b.getHeight() - n) / 2, (b.getWidth() + n) / 2, (b.getHeight() + n) / 2), new Rect(0, 0, side, side), new Paint(Paint.FILTER_BITMAP_FLAG)); return o; }
    /** The thing a reply answers, small enough to travel with it. */
    static JSONObject re(JSONObject r) { String k = r.optString("kind"); Bitmap b = k.equals("photo") ? open(r.optString("file"), 140) : data(Thing.str(r, "thumb")); return Mesh.o("kind", k, "text", Util.cut(r.optString("text"), 80), "thumb", url(b, 140, 9000)); }
    private static int turn(File f) { try { int o = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); return o == 6 ? 90 : o == 3 ? 180 : o == 8 ? 270 : 0; } catch (Exception e) { return 0; } }
    /** The right way up and not huge. */
    static Bitmap upright(File from) {
        Bitmap b = open(from.getPath(), Runtime.getRuntime().maxMemory() < 20L * 1048576 ? 1024 : 1280); if (b == null) return null; int turn = turn(from), w = b.getWidth(), h = b.getHeight(); boolean side = turn % 180 != 0; if (turn == 0 && !b.hasAlpha()) return b; Bitmap o = Bitmap.createBitmap(side ? h : w, side ? w : h, Bitmap.Config.RGB_565); Canvas v = new Canvas(o); v.drawColor(-1); v.translate(o.getWidth() / 2f, o.getHeight() / 2f); v.rotate(turn); v.drawBitmap(b, -w / 2f, -h / 2f, new Paint(Paint.FILTER_BITMAP_FLAG)); b.recycle(); return o;
    }
    /** Who made it, in the corner. */
    static void stamp(Context c, Canvas v, int w, int h, String who, boolean zero) {
        if (!zero) { // SHAKE!!'s own mark, the way camera.js there draws it
            float u = Math.min(w, h) / 100f; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); v.drawBitmap(BitmapFactory.decodeResource(c.getResources(), R.drawable.mark_shake), null, new RectF(w - 72 * u, h - 22.5f * u, w - 2 * u, h - 7.5f * u), p);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); p.setTextAlign(Paint.Align.RIGHT); p.setTextSize(4 * u); p.setTextSize(4 * u * Math.min(1, (w - 8 * u) / p.measureText(who))); p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeWidth(p.getTextSize() * .22f); p.setColor(0xff1a1208); v.drawText(who, w - 4 * u, h - 4 * u, p); p.setStyle(Paint.Style.FILL); p.setColor(-1); v.drawText(who, w - 4 * u, h - 4 * u, p); return;
        }
        float u = Math.min(w, h) / 100f; Bitmap i = BitmapFactory.decodeResource(c.getResources(), R.drawable.logo); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD)); p.setShadowLayer(u * .6f, 0, u * .3f, 0xcc000000); p.setColor(-1); p.setTextAlign(Paint.Align.RIGHT);
        float x = w - 3 * u, y = h - 3 * u; p.setTextSize(3.6f * u); v.drawText(who, x, y, p); p.setTextSize(6 * u); v.drawText("SHAKE ZERO!!", x, y - 5 * u, p); float l = x - p.measureText("SHAKE ZERO!!") - 11 * u; v.drawBitmap(i, null, new RectF(l, y - 12 * u, l + 10 * u, y - 2 * u), p);
    }
    /** The label nobody sees at the end of everything with a mark: which app it was made on. made.js in SHAKE!! has the same. It keeps that app's mark and ending, and never gets a second one. */
    private static final String SHAKE = "made on SHAKE!!", ZERO = "made on SHAKE ZERO!!";
    static String made(File f) {
        try { RandomAccessFile r = new RandomAccessFile(f, "r"); try { byte[] b = new byte[(int) Math.min(40, r.length())]; r.seek(r.length() - b.length); r.readFully(b); String s = new String(b, "ISO-8859-1"); return s.endsWith(ZERO) ? ZERO : s.endsWith(SHAKE) ? SHAKE : null; } finally { r.close(); } } catch (IOException e) { return null; }
    }
    static String label(boolean zero) { return zero ? ZERO : SHAKE; }
    static void sign(File f, String label) { if (label == null) return; try { DataOutputStream o = new DataOutputStream(new FileOutputStream(f, true)); try { o.writeInt(8 + label.length()); o.writeBytes("free" + label); } finally { o.close(); } } catch (IOException e) { android.util.Log.w("zero", "label", e); } }
    /** As a file, with who made it in the corner if it leaves the app. */
    static void write(Context c, Bitmap b, File to, String who, boolean zero) throws IOException {
        if (who != null) { if (!b.isMutable()) b = b.copy(Bitmap.Config.RGB_565, true); stamp(c, new Canvas(b), b.getWidth(), b.getHeight(), who, zero); }
        OutputStream s = new FileOutputStream(to); try { b.compress(Bitmap.CompressFormat.JPEG, 82, s); } finally { s.close(); }
    }
}
