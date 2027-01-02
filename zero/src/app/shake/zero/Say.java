package app.shake.zero;

import android.graphics.*;
import android.graphics.drawable.*;
import android.text.InputFilter;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

/** The bar under a chain: write and send. Fonts, sizes and colours only show up once it's in use. All of it flat and square. */
final class Say extends LinearLayout {
    interface Go { void send(Thing t); }
    private static final String[] SIZES = {"s", "", "l"}; private static final int GOLD = 0xffffc928;
    private final Main m; private final EditText box; private final LinearLayout looks; private final String[] look; private Runnable changed;
    Say(final Main m, final Go go, Runnable stickers) {
        super(m); this.m = m; setOrientation(VERTICAL); setBackgroundColor(0xff2b2b2b); look = new String[]{Mesh.font(m.core.me.optString("font")), Mesh.color(m.core.me.optString("color")), ""};
        box = Look.edit(m, "", "Your reply", 30, false); box.setBackgroundDrawable(flat(-1, 0xff8c8c8c)); Look.pad(box, 9, 0, 9, 0); box.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        final Runnable send = () -> { String s = box.getText().toString().trim(); if (s.length() == 0) { box.requestFocus(); m.keys(box, true); return; } Thing t = new Thing("status", s); t.font = look[0]; t.color = look[1]; t.size = look[2].length() > 0 ? look[2] : null; box.setText(""); go.send(t); };
        box.setOnEditorActionListener((v, what, e) -> { if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) send.run(); return true; }); box.setOnFocusChangeListener((v, yes) -> { if (yes) open(true); }); box.setOnClickListener(v -> open(true));
        Button b = Look.button(m, "Send", send); b.setTypeface(Look.font(m, true)); StateListDrawable s = new StateListDrawable(); s.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(0xffff8a00)); s.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(0xffffa726)); s.addState(new int[0], new ColorDrawable(GOLD)); b.setBackgroundDrawable(s); b.setPadding(0, 0, 0, 0);
        ImageView i = icon(m, R.drawable.ic_menu_emoticons, "Stickers", stickers);
        LinearLayout row = Look.pad(Look.box(m, false, Look.size(i, 42, 44, 0), Look.size(box, 0, 44, 1), Look.gap(Look.size(b, 72, 44, 0), 6, 0, 0, 0)), 2, 6, 6, 6);
        LinearLayout fonts = Look.box(m, false), sizes = Look.box(m, false), colors = Look.box(m, false); for (final String f : Mesh.FONTS) { TextView t = chip(f.substring(0, 1).toUpperCase() + f.substring(1), 14, () -> look[0] = f); font(t, f); t.setTag("f" + f); fonts.addView(t, Look.at(0, Look.dp(m, 34), 1)); }
        for (int n = 0; n < 3; n++) { final String k = SIZES[n]; TextView t = chip("A", new int[]{12, 17, 23}[n], () -> look[2] = k); t.setContentDescription("Text size " + (n + 1)); t.setTag("s" + k); sizes.addView(t, Look.at(0, Look.dp(m, 34), 1)); }
        for (final String c : Edit.COLORS) { View v = new View(m); v.setTag("c" + c); v.setContentDescription(c); v.setOnClickListener(x -> { look[1] = c; show(); }); colors.addView(Look.gap(Look.size(v, 0, 28, 1), 2, 0, 2, 0)); }
        looks = Look.pad(Look.box(m, true, Look.box(m, false, Look.size(fonts, 0, 34, 5), Look.gap(Look.size(sizes, 0, 34, 3), 6, 0, 0, 0)), Look.gap(Look.size(colors, Look.FILL, 28, 0), -2, 6, -2, 0)), 6, 6, 6, 0); looks.setVisibility(GONE);
        View line = new View(m); line.setBackgroundColor(0xff5a5a5a); addView(line, Look.at(Look.FILL, Math.max(1, Look.dp(m, 1)), 0)); addView(looks); addView(row); show();
    }
    /** What else changes when the bar opens: on a small screen everything that can go makes room. */
    void tell(Runnable r) { changed = r; }
    boolean open() { return looks.getVisibility() == VISIBLE; }
    void open(boolean yes) { if (open() == yes) return; looks.setVisibility(yes ? VISIBLE : GONE); if (!yes) m.keys(box, false); if (changed != null) changed.run(); }
    static ImageView icon(Main m, int id, String name, final Runnable go) { ImageView i = Look.image(m, id); i.setColorFilter(0xffd0d0d0, PorterDuff.Mode.SRC_ATOP); i.setScaleType(ImageView.ScaleType.FIT_CENTER); i.setBackgroundResource(R.drawable.list_selector_background); Look.pad(i, 5, 5, 5, 5); i.setContentDescription(name); i.setFocusable(true); i.setOnClickListener(v -> go.run()); return i; }
    private static GradientDrawable flat(int fill, int rim) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setStroke(2, rim); return g; }
    private TextView chip(String s, int size, final Runnable pick) { TextView t = Look.text(m, s, size, -1, true); t.setGravity(Gravity.CENTER); t.setSingleLine(); t.setOnClickListener(v -> { pick.run(); show(); }); return t; }
    static void font(TextView t, String f) { t.setTypeface("wide".equals(f) ? Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) : Look.font(t.getContext(), true)); t.setTextScaleX("classic".equals(f) ? .8f : 1); }
    static float times(String size) { return "s".equals(size) ? .8f : "l".equals(size) ? 1.5f : 1; }
    private void show() {
        font(box, look[0]); box.setTextSize(Math.min(24, 18 * times(look[2]))); // what's picked is white, the rest dark
        for (String f : Mesh.FONTS) on("f" + f, f.equals(look[0])); for (String s : SIZES) on("s" + s, s.equals(look[2]));
        for (String c : Edit.COLORS) { int k = Color.parseColor(c); GradientDrawable g = new GradientDrawable(); g.setColor(k); boolean yes = c.equalsIgnoreCase(look[1]); g.setStroke(Look.dp(m, yes ? 4 : 1), yes ? c.equals("#ffffff") ? GOLD : -1 : 0xff8c8c8c); looks.findViewWithTag("c" + c).setBackgroundDrawable(g); }
    }
    private void on(String tag, boolean yes) { TextView t = (TextView) looks.findViewWithTag(tag); t.setBackgroundColor(yes ? 0xfff0f0f0 : 0xff454545); t.setTextColor(yes ? 0xff000000 : 0xffe0e0e0); }
}
