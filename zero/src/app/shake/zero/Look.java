package app.shake.zero;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

/** Android 2.2's look, with its own pictures (res/), so it's the same on a phone from 2009 and one from today. */
final class Look {
    static final int FILL = ViewGroup.LayoutParams.FILL_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT, GREY = 0xffbebebe; private static Typeface plain, bold;
    static int dp(Context c, float n) { return Math.round(n * c.getResources().getDisplayMetrics().density); }
    static Typeface font(Context c, boolean b) { if (plain == null) { plain = Typeface.createFromAsset(c.getAssets(), "DroidSans.ttf"); bold = Typeface.createFromAsset(c.getAssets(), "DroidSans-Bold.ttf"); } return b ? bold : plain; }
    static TextView text(Context c, CharSequence s, float size, int color, boolean bold) { TextView t = new TextView(c); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setTypeface(font(c, bold)); return t; }
    static LinearLayout.LayoutParams at(int w, int h, float grow) { return new LinearLayout.LayoutParams(w, h, grow); }
    static LinearLayout box(Context c, boolean down, View... in) { LinearLayout l = new LinearLayout(c); l.setOrientation(down ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); if (!down) l.setGravity(Gravity.CENTER_VERTICAL); for (View v : in) if (v != null) { if (v.getLayoutParams() == null) v.setLayoutParams(at(down ? FILL : WRAP, WRAP, 0)); l.addView(v); } return l; }
    static <V extends View> V pad(V v, int l, int t, int r, int b) { Context c = v.getContext(); v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b)); return v; }
    static <V extends View> V size(V v, int w, int h, float grow) { Context c = v.getContext(); v.setLayoutParams(at(w < 0 ? w : dp(c, w), h < 0 ? h : dp(c, h), grow)); return v; }
    static <V extends View> V gap(V v, int l, int t, int r, int b) { Context c = v.getContext(); LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) v.getLayoutParams(); p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b)); return v; }
    static Button button(Context c, String s, Runnable go) { Button b = new Button(c); b.setText(s); b.setTextSize(16); b.setTextColor(0xff000000); b.setTypeface(font(c, false)); plain(b); b.setBackgroundResource(R.drawable.btn_default); b.setMinHeight(dp(c, 48)); b.setOnClickListener(v -> go.run()); return b; }
    /** Newer phones shout their buttons and lift them off the page. */
    private static void plain(Button b) { b.setTransformationMethod(null); b.setGravity(Gravity.CENTER); }
    static EditText edit(Context c, String s, String hint, int most, boolean big) { EditText e = new EditText(c); e.setText(s); e.setHint(hint); e.setTextSize(18); e.setTextColor(0xff000000); e.setHintTextColor(0xff808080); e.setTypeface(font(c, false)); e.setBackgroundResource(R.drawable.edit_text); e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(most)}); e.setSingleLine(!big); if (big) { e.setMinLines(3); e.setMaxLines(6); e.setGravity(Gravity.TOP); } return e; }
    static ImageView image(Context c, int id) { ImageView i = new ImageView(c); i.setImageResource(id); return i; }
    static View line(Context c) { View v = new View(c); v.setBackgroundResource(R.drawable.divider_horizontal_dark); v.setLayoutParams(at(FILL, Math.max(1, dp(c, 1)), 0)); return v; }
    static TextView header(Context c, String s) { TextView t = text(c, s, 14, GREY, true); t.setBackgroundResource(R.drawable.dark_header); pad(t, 8, 0, 8, 0); t.setGravity(Gravity.CENTER_VERTICAL); return size(t, FILL, 25, 0); }
    /** A name, with a tiny tag when they're on SHAKE ZERO!! too. */
    static CharSequence name(JSONObject who, String name) { if (!who.optBoolean("zero")) return name; android.text.SpannableString s = new android.text.SpannableString(name + " a zero user"); s.setSpan(new Tag(), name.length() + 1, s.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); return s; }
    private static class Tag extends android.text.style.ReplacementSpan {
        private final float d = android.content.res.Resources.getSystem().getDisplayMetrics().density; private final Paint k = new Paint(Paint.ANTI_ALIAS_FLAG); { k.setTextSize(10 * d); k.setTypeface(Typeface.DEFAULT_BOLD); }
        @Override public int getSize(Paint p, CharSequence s, int a, int b, Paint.FontMetricsInt m) { if (m != null) p.getFontMetricsInt(m); return Math.round(k.measureText(s, a, b) + 8 * d); }
        @Override public void draw(Canvas c, CharSequence s, int a, int b, float x, int top, int y, int low, Paint p) { float w = k.measureText(s, a, b) + 8 * d, at = y - 1 * d; k.setColor(0xffa4c639); c.drawRoundRect(new RectF(x, at - 11.5f * d, x + w, at + 2.5f * d), 3 * d, 3 * d, k); k.setColor(0xff14200a); c.drawText(s, a, b, x + 4 * d, at - 1 * d, k); }
    }
    static View row(Context c, View left, CharSequence title, String small, View right, Runnable go) {
        LinearLayout mid = box(c, true, text(c, title, 22, -1, false)); if (small != null) mid.addView(text(c, small, 14, GREY, false)); size(mid, 0, WRAP, 1); LinearLayout l = pad(box(c, false, left, mid, right), 8, 4, 8, 4); if (left != null) gap(mid, 10, 0, 6, 0);
        l.setMinimumHeight(dp(c, 64)); l.setLayoutParams(at(FILL, WRAP, 0)); if (go != null) { l.setBackgroundResource(R.drawable.list_selector_background); pad(l, 8, 4, 8, 4); l.setClickable(true); l.setFocusable(true); l.setOnClickListener(v -> go.run()); } return l;
    }
    static CheckBox check(Context c, boolean on) { CheckBox b = new CheckBox(c); b.setChecked(on); b.setButtonDrawable(R.drawable.btn_check); b.setBackgroundDrawable(null); b.setClickable(false); b.setFocusable(false); return b; }
    private static Toast said; private static TextView words;
    /** One message that changes, so a slow phone never shows them late and one by one. */
    static void toast(Context c, String s) {
        if (said == null) { c = c.getApplicationContext(); words = text(c, "", 14, -1, false); words.setShadowLayer(2.75f, 0, 0, 0xbb000000); words.setGravity(Gravity.CENTER); LinearLayout l = box(c, true, words); l.setBackgroundResource(R.drawable.toast_frame); said = new Toast(c); said.setView(l); said.setDuration(Toast.LENGTH_LONG); }
        words.setText(s); said.show();
    }

    /** Someone's picture, or the first letter of their name on their colour. */
    static ImageView face(Context c, JSONObject who, int side) { ImageView i = new ImageView(c); i.setImageBitmap(portrait(c, who, dp(c, side))); return size(i, side, side, 0); }
    static Bitmap portrait(Context c, JSONObject who, int n) {
        Bitmap p = Pics.data(who.optString("pic")), b = Bitmap.createBitmap(n, n, Bitmap.Config.RGB_565); Canvas v = new Canvas(b); Paint k = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (p != null) v.drawBitmap(p, null, new Rect(0, 0, n, n), k); else {
            v.drawColor(Color.parseColor(Core.HUES[Math.abs(who.optInt("hue")) % Core.HUES.length])); k.setShader(new LinearGradient(0, 0, 0, n * .5f, 0x66ffffff, 0x11ffffff, Shader.TileMode.CLAMP)); v.drawRect(0, 0, n, n * .5f, k); k.setShader(null);
            k.setColor(-1); k.setTypeface(font(c, true)); k.setTextSize(n * .62f); k.setTextAlign(Paint.Align.CENTER); String s = who.optString("name"); v.drawText(s.length() == 0 ? "?" : s.substring(0, 1).toUpperCase(), n / 2f, n * .72f, k);
        }
        k.setStyle(Paint.Style.STROKE); k.setColor(0xff8c8c8c); k.setStrokeWidth(2); v.drawRect(0, 0, n, n, k); return b;
    }
    static ImageView sticker(Context c, String id, int side) { ImageView i = new ImageView(c); i.setImageBitmap(art(c, c.getResources().getIdentifier("st_" + id, "drawable", c.getPackageName()), 240, side)); return size(i, side, side, 0); }
    /** One of our own drawings, opened about as big as it will be: old phones make jagged little ones out of big ones. */
    static Bitmap art(Context c, int id, int full, int side) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; o.inSampleSize = 1; while (full / (o.inSampleSize * 2) >= dp(c, side)) o.inSampleSize *= 2; return BitmapFactory.decodeResource(c.getResources(), id, o); }
    /** A status in its bubble, in the font and colour it was written in. Pale colours get a dark one, so every status can be read. */
    static TextView bubble(Context c, TextView t, String font, String color) {
        int k = Color.parseColor(Mesh.color(color)); boolean pale = Color.red(k) * .3 + Color.green(k) * .59 + Color.blue(k) * .11 > 125; GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, pale ? new int[]{0xff4a4a4a, 0xff1a1208} : new int[]{-1, 0xffd5dcef}); g.setCornerRadius(dp(c, 14)); g.setStroke(1, 0xff8c8c8c);
        t.setTextColor(k); t.setTypeface("wide".equals(font) ? Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) : Look.font(c, true)); t.setTextScaleX("classic".equals(font) ? .8f : 1); t.setBackgroundDrawable(g); return pad(t, 14, 7, 14, 8);
    }
    /** A chat bubble with a tail that hangs down: yours is solid green, theirs only an outline. A status outlines it in its own colour. */
    static class Chat extends Drawable {
        static final int TAIL = 13; static final int GREEN = 0xff3fa673;
        private final Paint k = new Paint(Paint.ANTI_ALIAS_FLAG); private final float d; private final boolean mine; private final int rim;
        Chat(Context c, boolean mine, int rim) { this.rim = rim; d = c.getResources().getDisplayMetrics().density; this.mine = mine; }
        private Path shape(float in, float w, float h) { // in: how far inside the edge
            float e = 1.5f * d + in, r = Math.min(13 * d, h / 2) - in, x = w - e, y = h - in, t = 20 * d; Path p = new Path(); p.moveTo(e + r, e); p.lineTo(x - r, e); p.arcTo(new RectF(x - 2 * r, e, x, e + 2 * r), -90, 90); p.lineTo(x, y - r); p.arcTo(new RectF(x - 2 * r, y - 2 * r, x, y), 0, 90);
            p.lineTo(t + 14 * d - in, y); p.lineTo(t + in * .6f, h + (TAIL - 3) * d - in * 2); p.lineTo(t + in * .6f, y); p.lineTo(e + r, y); p.arcTo(new RectF(e, y - 2 * r, e + 2 * r, y), 90, 90); p.lineTo(e, e + r); p.arcTo(new RectF(e, e, e + 2 * r, e + 2 * r), 180, 90); p.close(); return p;
        }
        private void line(Canvas c, Path p, float wide, int color) { k.setStyle(Paint.Style.STROKE); k.setStrokeJoin(Paint.Join.ROUND); k.setStrokeWidth(wide * d); k.setColor(color); c.drawPath(p, k); }
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); float w = b.width(), h = b.height() - TAIL * d; Path p = shape(0, w, h); c.save(); c.translate(b.left, b.top); if (mine) c.scale(-1, 1, w / 2, 0);
            k.setStyle(Paint.Style.FILL); k.setShader(new LinearGradient(0, 0, 0, h, mine ? new int[]{0xff23764f, 0xff115238, 0xff0a3b28} : new int[]{0xff424242, 0xff262626, 0xff161616}, null, Shader.TileMode.CLAMP)); c.drawPath(p, k); k.setShader(null);
            line(c, shape(2 * d, w, h), 1, 0x30ffffff); if (Color.red(rim) + Color.green(rim) + Color.blue(rim) < 120) line(c, p, 3.5f, 0xff9a9a9a); line(c, p, 2, rim); c.restore();
        }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter f) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
    static TextView bubble(Context c, JSONObject s, float size) { return size(bubble(c, text(c, s.optString("text"), size, 0, true), s.optString("font"), s.optString("color")), WRAP, WRAP, 0); }
    static String kind(String k) { return k.equals("photo") ? "Picture" : k.equals("video") ? "Video" : k.equals("audio") ? "Sound" : k.equals("sticker") ? "Sticker" : k.equals("status") ? "Status" : "Text"; }
    static int icon(String k) { return k.equals("photo") ? R.drawable.ic_menu_gallery : k.equals("video") ? R.drawable.ic_menu_slideshow : k.equals("audio") ? R.drawable.ic_menu_play_clip : k.equals("sticker") ? R.drawable.ic_menu_emoticons : k.equals("status") ? R.drawable.ic_menu_start_conversation : R.drawable.ic_menu_compose; }
    /** What a reply answers. */
    static View quote(Context c, JSONObject re, String who, int color) {
        Bitmap b = Pics.data(Thing.str(re, "thumb")); ImageView i; if (re.optString("kind").equals("sticker")) i = sticker(c, re.optString("text"), 40); else if (b != null) { i = new ImageView(c); i.setImageBitmap(b); i.setScaleType(ImageView.ScaleType.CENTER_CROP); size(i, 40, 40, 0); } else i = size(image(c, icon(re.optString("kind"))), 32, 32, 0);
        String t = re.optString("kind").equals("sticker") || re.optString("text").length() == 0 ? kind(re.optString("kind")) : re.optString("text"); LinearLayout m = gap(size(box(c, true, text(c, who, 12, color, true), text(c, t, 14, color, false)), 0, WRAP, 1), 8, 0, 0, 0), l = box(c, false, i, m);
        GradientDrawable g = new GradientDrawable(); g.setColor(0x33808080); g.setCornerRadius(dp(c, 4)); g.setStroke(1, 0x66808080); l.setBackgroundDrawable(g); return pad(size(l, FILL, WRAP, 0), 6, 6, 6, 6);
    }

    /** A dialog the way 2.2 drew them. */
    static class Ask {
        final Activity c; final Dialog d; private final LinearLayout all, low; private final String title; private View body; private boolean list;
        Ask(Activity c, int icon, String title) { this.c = c; this.title = title; d = new Dialog(c, R.style.Ask); all = box(c, true); low = box(c, false); if (title != null) { TextView t = gap(size(Look.text(c, title, 22, -1, false), 0, WRAP, 1), 10, 0, 0, 0); t.setMaxLines(2); LinearLayout h = pad(box(c, false, size(image(c, icon), 32, 32, 0), t), 12, 4, 10, 4); h.setMinimumHeight(dp(c, 58)); all.addView(h, at(FILL, WRAP, 0)); } }
        Ask text(String s) { ScrollView v = new ScrollView(c); v.addView(pad(Look.text(c, s, 18, -1, false), 14, 8, 14, 12)); return view(v); }
        Ask view(View v) { body = v; return this; }
        Ask item(View left, String s, Runnable go) {
            if (body == null) { list = true; ScrollView v = new ScrollView(c); v.addView(box(c, true)); body = v; } LinearLayout l = (LinearLayout) ((ScrollView) body).getChildAt(0); if (l.getChildCount() > 0) { View n = new View(c); n.setBackgroundResource(R.drawable.divider_horizontal_bright); l.addView(n, at(FILL, Math.max(1, dp(c, 1)), 0)); }
            TextView t = gap(size(Look.text(c, s, 20, 0xff000000, false), 0, WRAP, 1), 10, 0, 0, 0); LinearLayout r = box(c, false, left, t); r.setBackgroundResource(R.drawable.list_selector_background); pad(r, 12, 6, 12, 6); r.setMinimumHeight(dp(c, 56)); r.setClickable(true); r.setFocusable(true); r.setOnClickListener(v -> { d.dismiss(); go.run(); }); l.addView(r, at(FILL, WRAP, 0)); return this;
        }
        Ask item(int icon, String s, Runnable go) { ImageView i = size(image(c, icon), 36, 36, 0); i.setColorFilter(0xff5a5a5a, PorterDuff.Mode.SRC_ATOP); return item(i, s, go); }
        Ask button(String s, Runnable go) { return button(s, true, go); }
        Ask button(String s, boolean close, Runnable go) { low.addView(Look.button(c, s, () -> { if (close) d.dismiss(); if (go != null) go.run(); }), at(0, WRAP, 1)); return this; }
        Ask firm() { d.setCancelable(false); return this; }
        Dialog show() {
            boolean top = title != null, end = low.getChildCount() > 0; if (top) all.getChildAt(0).setBackgroundResource(body == null && !end ? R.drawable.popup_full_dark : R.drawable.popup_top_dark); if (top) pad(all.getChildAt(0), 16, 10, 14, 6);
            if (body != null) { LinearLayout f = box(c, true); f.setBackgroundResource(list ? end ? R.drawable.popup_center_bright : top ? R.drawable.popup_bottom_bright : R.drawable.popup_full_bright : end ? top ? R.drawable.popup_center_dark : R.drawable.popup_top_dark : top ? R.drawable.popup_bottom_dark : R.drawable.popup_full_dark); f.addView(body, at(FILL, WRAP, 0)); all.addView(f, at(FILL, WRAP, 1)); }
            if (end) { low.setBackgroundResource(R.drawable.popup_bottom_medium); low.setPadding(low.getPaddingLeft() + dp(c, 2), low.getPaddingTop() + dp(c, 4), low.getPaddingRight() + dp(c, 2), low.getPaddingBottom()); all.addView(low, at(FILL, WRAP, 0)); }
            d.setContentView(all, new ViewGroup.LayoutParams(Math.min(c.getResources().getDisplayMetrics().widthPixels - dp(c, 16), dp(c, 380)), WRAP)); d.show(); return d;
        }
    }
}
