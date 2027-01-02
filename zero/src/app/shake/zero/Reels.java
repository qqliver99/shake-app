package app.shake.zero;

import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

/** Pictures and videos from the Timeline, one per screen. Swipe up for the next one, two taps upvote, a shake is a SHAKE LIKE!! */
class Reels extends Over {
    private final Line line; private final Feed feed; private final List<String> ids = new ArrayList<String>(); private final Strip strip; private final Map<Integer, Page> pages = new HashMap<Integer, Page>(); private int at; private VideoView video; private boolean paused, resting; private final Scroller run; private final TextView title; private static final int TOP = 32;

    private static class Page extends FrameLayout { FrameLayout media, bar; ImageView go; Page(Main m) { super(m); } }
    /** All pages above each other, of which the screen shows one. */
    private class Strip extends ViewGroup {
        private float y; private int from; private long when; private boolean pulled; private final GestureDetector taps = new GestureDetector(m, new GestureDetector.SimpleOnGestureListener() { @Override public boolean onDown(MotionEvent e) { return true; } @Override public boolean onSingleTapConfirmed(MotionEvent e) { tap(); return true; } @Override public boolean onDoubleTap(MotionEvent e) { if (now() != null) line.up(now(), e); return true; } });
        Strip() { super(m); }
        @Override protected void onMeasure(int w, int h) { w = MeasureSpec.getSize(w); h = MeasureSpec.getSize(h); setMeasuredDimension(w, h); for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)); }
        @Override protected void onLayout(boolean c, int l, int t, int r, int b) { int h = b - t; for (int i = 0; i < getChildCount(); i++) { View v = getChildAt(i); int n = (Integer) v.getTag(); v.layout(0, n * h, r - l, n * h + h); } if (run.isFinished() && !pulled) scrollTo(0, at * h); }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_DOWN) { start(e); return false; } return e.getAction() == MotionEvent.ACTION_MOVE && Math.abs(e.getY() - y) > Look.dp(m, 12); }
        private void start(MotionEvent e) { if (!run.isFinished()) { run.abortAnimation(); } y = e.getY(); from = getScrollY(); when = e.getEventTime(); pulled = false; }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getAction(); if (!pulled) taps.onTouchEvent(e); if (a == MotionEvent.ACTION_DOWN) return true; float d = y - e.getY();
            if (a == MotionEvent.ACTION_MOVE && (pulled || Math.abs(d) > Look.dp(m, 12))) { if (!pulled) { pulled = true; quiet(); MotionEvent x = MotionEvent.obtain(e); x.setAction(MotionEvent.ACTION_CANCEL); taps.onTouchEvent(x); x.recycle(); } boolean end = from + d < 0 || from + d > (ids.size() - 1) * getHeight(); scrollTo(0, Math.round(from + (end ? d / 4 : d))); }
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { if (!pulled) return true; pulled = false; boolean far = Math.abs(d) > getHeight() / 5 || Math.abs(d) > Look.dp(m, 30) && e.getEventTime() - when < 300; at = Math.max(0, Math.min(ids.size() - 1, at + (far && a == MotionEvent.ACTION_UP ? d > 0 ? 1 : -1 : 0))); run.startScroll(0, getScrollY(), 0, at * getHeight() - getScrollY(), 260); invalidate(); } return true;
        }
        @Override public void computeScroll() { if (run.computeScrollOffset()) { scrollTo(0, run.getCurrY()); postInvalidate(); if (run.isFinished()) post(() -> settle()); } }
    }
    Reels(Main m, Line line, JSONObject first) {
        super(m); this.line = line; feed = m.core.feed; run = new Scroller(m); for (JSONObject p : feed.all()) if (p.has("file")) { if (p == first) at = ids.size(); ids.add(p.optString("id")); } strip = new Strip(); addView(strip);
        ImageView x = Look.image(m, R.drawable.btn_close_window); x.setScaleType(ImageView.ScaleType.CENTER); x.setContentDescription("Close"); x.setBackgroundResource(R.drawable.list_selector_background); x.setOnClickListener(v -> back()); title = Look.gap(Look.size(Look.text(m, "", 14, -1, true), 0, Look.WRAP, 1), 6, 0, 0, 0); title.setShadowLayer(3, 0, 0, 0xbb000000); LinearLayout top = Look.box(m, false, title, Look.size(x, 48, TOP, 0)); top.setBackgroundResource(R.drawable.title_bar); addView(top, new LayoutParams(Look.FILL, Look.dp(m, TOP), Gravity.TOP)); settle();
    }
    private JSONObject now() { return ids.isEmpty() ? null : feed.get(ids.get(at)); }
    @Override void back() { m.over(null); }
    @Override void stop() { quiet(); }
    @Override void rest(boolean yes) { resting = yes; if (yes) quiet(); else settle(); }
    @Override void shake() { if (now() != null) line.like(now()); }
    // Old phones work out where the video shows through before the title bar has gone, and then it covers a button. So the video starts again once the page stops moving.
    private int top = -1, looks; private final Runnable settle = new Runnable() { public void run() { int[] w = new int[2]; getLocationOnScreen(w); if (w[1] != top) { if (top >= 0 && video != null) play(); top = w[1]; } if (looks++ < 30) postDelayed(this, 300); } };
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if (android.os.Build.VERSION.SDK_INT < 11) post(settle); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(settle); }
    private void quiet() { VideoView v = video; video = null; if (v != null) { v.stopPlayback(); ((ViewGroup) v.getParent()).removeView(v); } }
    /** Only this page and the ones next to it exist, to spare the phone. */
    private void settle() {
        for (Iterator<Map.Entry<Integer, Page>> i = pages.entrySet().iterator(); i.hasNext(); ) { Map.Entry<Integer, Page> e = i.next(); if (Math.abs(e.getKey() - at) > 1) { strip.removeView(e.getValue()); i.remove(); } } for (int i = Math.max(0, at - 1); i <= Math.min(ids.size() - 1, at + 1); i++) if (!pages.containsKey(i)) { Page f = new Page(m); f.setTag(i); pages.put(i, f); fill(f, feed.get(ids.get(i))); strip.addView(f); }
        strip.requestLayout(); title.setText("Timeline (" + (at + 1) + " of " + ids.size() + ")"); paused = false; play();
    }
    private void fill(Page f, JSONObject p) {
        f.setBackgroundColor(0xff000000); f.media = new FrameLayout(m); f.bar = new FrameLayout(m); f.go = Look.image(m, R.drawable.ic_media_play); LayoutParams l = new LayoutParams(Look.FILL, Look.FILL); l.topMargin = Look.dp(m, TOP); f.addView(f.media, l); if (p == null) return; ImageView i = new ImageView(m); i.setScaleType(ImageView.ScaleType.FIT_CENTER); line.show(i, p, Pics.data(Thing.str(p, "thumb"))); f.media.addView(i, new LayoutParams(Look.FILL, Look.FILL));
        f.go.setScaleType(ImageView.ScaleType.CENTER); f.go.setBackgroundDrawable(Line.round(0x99000000)); f.go.setVisibility(GONE); f.media.addView(f.go, new LayoutParams(Look.dp(m, 64), Look.dp(m, 64), Gravity.CENTER));
        TextView n = Look.text(m, android.text.TextUtils.concat(line.tagged(p), "  " + Line.ago(p)), 16, -1, true), c = p.has("cap") ? Look.text(m, p.optString("cap"), 14, -1, false) : null; if (c != null) c.setMaxLines(4); LinearLayout who = Look.pad(Look.box(m, false, Look.face(m, feed.person(p), 36), Look.gap(Look.size(Look.box(m, true, n, c), 0, Look.WRAP, 1), 8, 0, 0, 0)), 8, 5, 8, 5); Look.pad(who, 8, 24, 52, 8); who.setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0, 0xbb000000})); n.setShadowLayer(3, 0, 0, 0xff000000); if (c != null) c.setShadowLayer(3, 0, 0, 0xff000000);
        f.addView(who, new LayoutParams(Look.FILL, Look.WRAP, Gravity.BOTTOM)); LayoutParams r = new LayoutParams(Look.WRAP, Look.WRAP, Gravity.BOTTOM | Gravity.RIGHT); r.bottomMargin = Look.dp(m, 8); r.rightMargin = Look.dp(m, 2); f.addView(f.bar, r); side(f, p);
    }
    private void side(Page f, JSONObject p) { String look = "" + feed.view(p) + feed.my(p); if (look.equals(f.bar.getTag())) return; f.bar.setTag(look); f.bar.removeAllViews(); f.bar.addView(line.acts(p, true), new LayoutParams(Look.WRAP, Look.WRAP)); }
    @Override void redraw() { line.draw(); for (Map.Entry<Integer, Page> e : pages.entrySet()) { JSONObject p = feed.get(ids.get(e.getKey())); if (p != null) side(e.getValue(), p); } if (now() == null) back(); }
    private void sign(boolean yes) { Page f = pages.get(at); if (f != null) f.go.setVisibility(yes ? VISIBLE : GONE); }
    private void play() {
        quiet(); final JSONObject p = now(); sign(false); if (p == null || resting || !p.optString("kind").equals("video")) return; final VideoView v = video = new VideoView(m); pages.get(at).media.addView(v, 1, new LayoutParams(Look.WRAP, Look.WRAP, Gravity.CENTER));
        v.setOnCompletionListener(x -> v.start()); v.setOnErrorListener((x, a, b) -> { if (video == v) { quiet(); paused = true; sign(true); m.say("This phone is too old for this video. Touch it for more."); } return true; }); v.setVideoURI(Files.of(p.optString("id"), p.optString("type"))); v.start();
    }
    private void tap() { JSONObject p = now(); if (p == null || !p.optString("kind").equals("video")) return; if (video == null) { m.cant(p); return; } paused = !paused; sign(paused); if (paused) video.pause(); else video.start(); }
}
