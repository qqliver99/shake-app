package app.shake.zero;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Text, drawing and filters on a picture or a video, before it goes anywhere. */
class Edit extends Over {
    interface Done { void done(Edit e, Bitmap b); }
    private static String[] names;
    static final String[] COLORS = {"#ffffff", "#1a1208", "#e5133f", "#ff7a00", "#ffd400", "#19b35a", "#19c5d1", "#0a5bd6", "#8a3ffc", "#ff5fa8"};
    private static class Stroke { Path p = new Path(); int color; float x, y; boolean dot = true; } private static class Words { String s, font = "system", color = "#ffffff"; float x = .5f, y = .5f, size = 1; StaticLayout l; }

    final Bitmap pic; private final int W, H; private final Done done; private final Runnable quit; private final boolean film; int filter, amount = 100; private Bitmap shown; private Bitmap[] chips; private String mode = ""; private int pen = Color.parseColor(COLORS[2]); private final List<Stroke> strokes = new ArrayList<Stroke>(); private final List<Words> words = new ArrayList<Words>(); private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Board board; private final FrameLayout tools; private final List<Button> tabs = new ArrayList<Button>();

    /** film: the picture is the first frame of a video, and what's made here goes on all of it. */
    Edit(Main m, Bitmap pic, boolean film, Done done, Runnable quit) {
        super(m); if (names == null) names = Film.names(); this.film = film; this.pic = pic; this.done = done; this.quit = quit; W = pic.getWidth(); H = pic.getHeight(); board = new Board(); tools = new FrameLayout(m); TextView t = Look.pad(Look.text(m, film ? "Edit video" : "Edit picture", 14, -1, true), 6, 0, 6, 1); t.setShadowLayer(3, 0, 0, 0xbb000000); t.setGravity(Gravity.CENTER_VERTICAL); t.setBackgroundResource(R.drawable.title_bar); Look.pad(t, 6, 0, 6, 1);
        LinearLayout low = Look.box(m, false); String[] n = {"Text", "Draw", "Filters", "Next"}; Runnable[] go = {() -> { mode(""); write(null); }, () -> mode(mode.equals("draw") ? "" : "draw"), () -> mode(mode.equals("filter") ? "" : "filter"), () -> finish()}; for (int i = 0; i < 4; i++) { Button b = Look.button(m, n[i], go[i]); tabs.add(b); low.addView(b, Look.at(0, Look.WRAP, 1)); } low.setBackgroundResource(R.drawable.bottom_bar); Look.pad(low, 4, 5, 4, 1);
        addView(Look.box(m, true, Look.size(t, Look.FILL, 25, 0), Look.size(board, Look.FILL, 0, 1), Look.size(tools, Look.FILL, Look.WRAP, 0), Look.size(low, Look.FILL, Look.WRAP, 0)), new LayoutParams(Look.FILL, Look.FILL));
    }
    @Override void back() { if (mode.length() > 0) { mode(""); return; } m.ask(new Look.Ask(m, R.drawable.ic_dialog_alert, film ? "Throw this video away?" : "Throw this picture away?").button("Throw away", () -> { m.over(null); quit.run(); }).button("Keep editing", null)); }

    // ---------- the tools ----------
    private void mode(String s) {
        mode = s; tools.removeAllViews(); tabs.get(1).setTypeface(Look.font(m, s.equals("draw"))); tabs.get(2).setTypeface(Look.font(m, s.equals("filter")));
        if (s.equals("draw")) { LinearLayout l = colors(m, c -> { pen = Color.parseColor(c); }); Button u = Look.button(m, "Undo", () -> { if (!strokes.isEmpty()) { strokes.remove(strokes.size() - 1); board.invalidate(); } }); u.setTextSize(14); tools.addView(Look.pad(Look.box(m, false, Look.size(l, 0, Look.WRAP, 1), Look.size(u, 64, 44, 0)), 4, 2, 4, 2)); }
        if (s.equals("filter")) {
            HorizontalScrollView h = new HorizontalScrollView(m); h.setHorizontalScrollBarEnabled(false); LinearLayout l = Look.pad(Look.box(m, false), 2, 4, 2, 2); int side = Look.dp(m, 54); Bitmap small = Pics.square(pic, side);
            if (chips == null) chips = new Bitmap[names.length];
            for (int i = 0; i < names.length; i++) { final int n = i; if (chips[i] == null) chips[i] = Film.look(small, i, 100, side, side); Bitmap b = chips[i]; ImageView v = Look.image(m, 0); v.setImageBitmap(b); TextView t = Look.text(m, names[i], 12, i == filter ? Line.ON : -1, i == filter); t.setGravity(Gravity.CENTER); LinearLayout c = Look.pad(Look.box(m, true, Look.size(v, 54, 54, 0), t), 4, 4, 4, 2); c.setBackgroundResource(R.drawable.list_selector_background); Look.pad(c, 4, 4, 4, 2); c.setContentDescription(names[i]); c.setOnClickListener(x -> { filter = n; shown = null; board.invalidate(); final int at = h.getScrollX(); mode("filter"); final View z = ((LinearLayout) tools.getChildAt(0)).getChildAt(0); z.post(() -> z.scrollTo(at, 0)); }); l.addView(c, Look.at(Look.dp(m, 64), Look.WRAP, 0)); } h.addView(l); LinearLayout all = Look.box(m, true, h); if (filter > 0) { SeekBar k = new SeekBar(m); k.setMax(90); k.setProgress(amount - 10); k.setContentDescription("How much"); k.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { public void onProgressChanged(SeekBar x, int v, boolean me) {} public void onStartTrackingTouch(SeekBar x) {} public void onStopTrackingTouch(SeekBar x) { amount = x.getProgress() + 10; shown = null; board.invalidate(); } }); all.addView(Look.pad(Look.box(m, false, Look.text(m, "Less", 12, -1, false), Look.size(k, 0, Look.WRAP, 1), Look.text(m, "More", 12, -1, false)), 10, 2, 10, 4)); } tools.addView(all);
        }
    }
    interface Pick { void pick(String s); }
    static LinearLayout colors(Context c, final Pick go) { LinearLayout l = Look.box(c, false); for (final String n : COLORS) { View v = new View(c); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(Color.parseColor(n)); g.setStroke(Look.dp(c, 1), 0xffaaaaaa); v.setBackgroundDrawable(g); v.setOnClickListener(x -> go.pick(n)); v.setContentDescription(n); l.addView(Look.gap(Look.size(v, 0, 30, 1), 2, 0, 2, 0)); } return l; }
    static LinearLayout fonts(Context c, final Pick go) { LinearLayout f = Look.box(c, false); for (final String n : Mesh.FONTS) { Button k = Look.button(c, n.substring(0, 1).toUpperCase() + n.substring(1), () -> go.pick(n)); k.setTextSize(14); f.addView(k, Look.at(0, Look.WRAP, 1)); } return f; }
    private void write(final Words old) {
        final Words w = old != null ? old : new Words(); final String[] look = {w.font, w.color}; final float[] size = {w.size}; final EditText e = Look.edit(m, w.s == null ? "" : w.s, "Say something", 100, false); final TextView b = Look.text(m, "", 22, 0, true); b.setGravity(Gravity.CENTER); b.setMaxLines(2);
        final Runnable draw = () -> { b.setText(e.getText().length() == 0 ? "..." : e.getText()); type(b.getPaint(), look[0]); b.setTypeface(b.getPaint().getTypeface()); b.setTextColor(Color.parseColor(look[1])); b.setTextSize(22 * size[0]); b.setBackgroundColor(0xff707070); }; e.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int c, int d) {} public void onTextChanged(CharSequence s, int x, int c, int d) {} public void afterTextChanged(Editable s) { draw.run(); } }); draw.run();
        LinearLayout sizes = Look.box(m, false); Object[][] all = {{"Small", .65f}, {"Normal", 1f}, {"Big", 1.6f}}; for (final Object[] o : all) { Button k = Look.button(m, (String) o[0], () -> { size[0] = (Float) o[1]; draw.run(); }); k.setTextSize(14); sizes.addView(k, Look.at(0, Look.WRAP, 1)); }
        LinearLayout l = Look.pad(Look.box(m, true, e, Look.gap(Look.size(b, Look.FILL, Look.WRAP, 0), 0, 6, 0, 6), fonts(m, n -> { look[0] = n; draw.run(); }), sizes, Look.gap(Look.size(colors(m, c -> { look[1] = c; draw.run(); }), Look.FILL, Look.WRAP, 0), 0, 6, 0, 0)), 10, 6, 10, 10); ScrollView s = new ScrollView(m); s.addView(l);
        Look.Ask a = new Look.Ask(m, R.drawable.ic_dialog_email, "Text").view(s).button("OK", () -> { m.keys(e, false); String t = e.getText().toString().trim(); words.remove(w); if (t.length() > 0) { w.s = t; w.font = look[0]; w.color = look[1]; w.size = size[0]; w.l = null; words.add(w); if (old == null) { w.y = Math.min(.85f, .5f + .12f * (words.size() - 1)); m.say("Drag it where you want. Touch it to change it."); } } board.invalidate(); }); if (old != null) a.button("Delete", () -> { words.remove(w); board.invalidate(); }); a.button("Cancel", () -> m.keys(e, false));
        m.ask(a).getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); e.requestFocus();
    }
    private void type(TextPaint t, String font) { t.setTypeface(font.equals("wide") ? Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) : Look.font(m, true)); t.setTextScaleX(font.equals("classic") ? .8f : 1); }

    // ---------- drawing it all ----------
    /** Is there anything to add? */
    boolean some() { return filter > 0 || !strokes.isEmpty() || !words.isEmpty(); }
    /** Drawings and text, in the picture's own measures. */
    void top(Canvas c) {
        float u = Math.min(W, H); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeWidth(u * .022f); for (Stroke s : strokes) { p.setColor(s.color); if (s.dot) c.drawPoint(s.x, s.y, p); else c.drawPath(s.p, p); }
        for (Words w : words) { layout(w); c.save(); c.translate(w.x * W - w.l.getWidth() / 2f, w.y * H - w.l.getHeight() / 2f); w.l.draw(c); c.restore(); }
    }
    private void layout(Words w) { if (w.l != null) return; float u = Math.min(W, H); TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG); type(t, w.font); t.setColor(Color.parseColor(w.color)); t.setTextSize(u * .1f * w.size); t.setShadowLayer(u * .008f, 0, u * .004f, w.color.equals("#1a1208") ? 0x99ffffff : 0xcc000000); w.l = new StaticLayout(w.s, t, Math.round(W * .94f), Layout.Alignment.ALIGN_CENTER, 1, 0, false); }
    private void finish() {
        m.ask(new Look.Ask(m, R.drawable.ic_dialog_info, "One moment...").text("Getting it ready.").firm());
        final boolean half = film; new Thread(() -> { Bitmap o; try { int w = half ? Math.min(W, 320) : W, h = Math.max(1, H * w / W); o = Film.look(pic, filter, amount, w, h); Canvas c = new Canvas(o); c.scale((float) w / W, (float) h / H); top(c); } catch (OutOfMemoryError e) { o = null; } final Bitmap b = o; m.runOnUiThread(() -> { m.over(null); done.done(this, b); }); }).start(); // for a video, this is its little picture
    }
    private class Board extends View {
        private float k = 1, ox, oy, sx, sy; private Stroke now; private Words held; private boolean moved;
        Board() { super(m); }
        @Override protected void onSizeChanged(int w, int h, int a, int b) { shown = null; }
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight(); k = Math.min((float) w / W, (float) h / H); int a = Math.max(1, Math.round(W * k)), b = Math.max(1, Math.round(H * k)); ox = (w - a) / 2f; oy = (h - b) / 2f; if (shown == null) { shown = Film.look(pic, filter, amount, a, b); }
            c.drawBitmap(shown, ox, oy, null); c.save(); c.translate(ox, oy); c.clipRect(0, 0, a, b); c.scale(k, k); top(c); c.restore();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = (e.getX() - ox) / k, y = (e.getY() - oy) / k; int a = e.getAction(); boolean draw = mode.equals("draw");
            if (a == MotionEvent.ACTION_DOWN) { sx = e.getX(); sy = e.getY(); moved = false; held = null; now = null; if (draw) { now = new Stroke(); now.color = pen; now.x = x; now.y = y; now.p.moveTo(x, y); strokes.add(now); } else for (Words w : words) if (Math.abs(y - w.y * H) < w.l.getHeight() / 2f + 14 / k) held = w; }
            else if (a == MotionEvent.ACTION_MOVE) { if (Math.abs(e.getX() - sx) + Math.abs(e.getY() - sy) > Look.dp(m, 6)) moved = true; if (now != null) for (int i = 0; i <= e.getHistorySize(); i++) { float q = i < e.getHistorySize() ? (e.getHistoricalX(i) - ox) / k : x, r = i < e.getHistorySize() ? (e.getHistoricalY(i) - oy) / k : y; if (Math.abs(q - now.x) + Math.abs(r - now.y) < 3) continue; now.p.quadTo(now.x, now.y, (now.x + q) / 2, (now.y + r) / 2); now.x = q; now.y = r; now.dot = false; } else if (held != null && moved) { held.x = Math.max(.05f, Math.min(.95f, held.x + (e.getX() - sx) / k / W)); held.y = Math.max(.05f, Math.min(.95f, held.y + (e.getY() - sy) / k / H)); sx = e.getX(); sy = e.getY(); } }
            else if (a == MotionEvent.ACTION_UP) { if (held != null && !moved) write(held); held = null; now = null; } invalidate(); return true;
        }
    }
}
