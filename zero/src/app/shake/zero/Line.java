package app.shake.zero;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.lang.ref.SoftReference;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** The Timeline tab, and what you can do with a post there or full screen. */
class Line extends LinearLayout {
    static final int ON = 0xffff9a1f; private static final Map<String, SoftReference<Bitmap>> seen = new HashMap<String, SoftReference<Bitmap>>(); private static final ExecutorService opener = Executors.newSingleThreadExecutor();
    private final Main m; private final Feed feed; private final ListView list; private final TextView near, none; private final ImageView dot; private List<JSONObject> all = new ArrayList<JSONObject>(); private final BaseAdapter cards;
    private Dialog talk; private Runnable refill; JSONObject liking; // the comments that are open, and the post waiting for a shake

    Line(Main m) {
        super(m); this.m = m; feed = m.core.feed; setOrientation(VERTICAL); near = Look.gap(Look.size(Look.text(m, "", 14, -1, false), 0, Look.WRAP, 1), 6, 0, 0, 0); near.setSingleLine(); near.setEllipsize(android.text.TextUtils.TruncateAt.END); dot = new ImageView(m);
        addView(Look.pad(Look.size(Look.box(m, false, Look.size(dot, Look.WRAP, Look.WRAP, 0), near), Look.FILL, 32, 0), 8, 0, 8, 0)); addView(Look.line(m));
        list = new ListView(m); list.setDivider(null); list.setCacheColorHint(0); list.setSelector(android.R.color.transparent); none = Look.pad(Look.text(m, "Nothing here yet. Post something, or get near a friend to see their posts.", 18, Look.GREY, false), 24, 0, 24, 30); none.setGravity(Gravity.CENTER);
        FrameLayout f = new FrameLayout(m); f.addView(list); f.addView(none, new FrameLayout.LayoutParams(Look.FILL, Look.FILL)); addView(f, Look.at(Look.FILL, 0, 1));
        LinearLayout low = Look.box(m, false, Look.size(Look.button(m, "Post something", () -> m.put(true)), 0, Look.WRAP, 1), Look.size(Look.button(m, "Update", () -> update()), 0, Look.WRAP, 1)); low.setBackgroundResource(R.drawable.bottom_bar); addView(Look.pad(low, 4, 5, 4, 1), Look.at(Look.FILL, Look.WRAP, 0));
        list.setAdapter(cards = new BaseAdapter() { public int getCount() { return all.size(); } public Object getItem(int i) { return all.get(i); } public long getItemId(int i) { return i; } @Override public boolean areAllItemsEnabled() { return false; } @Override public boolean isEnabled(int i) { return false; } public View getView(int i, View old, ViewGroup g) { return card(all.get(i)); } });
    }
    private String name(JSONObject p) { String n = feed.person(p).optString("name"); return n.length() == 0 ? "them" : n; }
    String title(JSONObject p) { return Feed.mine(p) ? "You" : name(p); }
    CharSequence tagged(JSONObject p) { return Feed.mine(p) ? "You" : Look.name(feed.person(p), name(p)); }
    private void update() { List<String> n = m.core.mesh.close(); if (n.isEmpty()) { m.say("No friend nearby. Get close, with SHAKE!! open on both phones."); return; } for (String id : n) feed.sync(id, true); feed.pull(); }
    private String drawn = "";
    void draw() {
        if (refill != null && talk.isShowing()) refill.run(); StringBuilder s = new StringBuilder(); for (String id : m.core.mesh.close()) { JSONObject p = m.core.pal(id); if (p != null) s.append(s.length() > 0 ? ", " : "").append(p.optString("name")); }
        near.setText(s.length() > 0 ? "Near " + s : "Get near a friend to get their posts"); dot.setImageResource(s.length() > 0 ? R.drawable.presence_online : R.drawable.presence_offline);
        all = feed.all(); none.setVisibility(all.isEmpty() ? VISIBLE : GONE); StringBuilder now = new StringBuilder(s); for (JSONObject p : all) now.append(p.optString("id")).append(p.has("file")).append(feed.view(p)).append(feed.my(p)).append(name(p)).append(feed.person(p).opt("zero")).append(ago(p)); if (!now.toString().equals(drawn)) { drawn = now.toString(); cards.notifyDataSetChanged(); }
    }
    static String ago(JSONObject p) { long t = (System.currentTimeMillis() - p.optLong("ts")) / 60000; return t < 1 ? "now" : t < 60 ? t + "m" : t < 1440 ? t / 60 + "h" : t / 1440 + "d"; }

    // ---------- a post ----------
    private View card(final JSONObject p) {
        String k = p.optString("kind"); TextView n = Look.size(Look.text(m, tagged(p), 18, -1, true), 0, Look.WRAP, 1); n.setSingleLine(); ImageView more = Look.image(m, R.drawable.ic_btn_round_more); more.setContentDescription("More"); more.setScaleType(ImageView.ScaleType.CENTER); more.setBackgroundResource(R.drawable.list_selector_background); more.setOnClickListener(v -> more(p));
        LinearLayout head = Look.box(m, false, Look.face(m, feed.person(p), 36), Look.gap(n, 8, 0, 4, 0), Look.text(m, ago(p), 14, Look.GREY, false), Look.size(more, 44, 44, 0)); head.setBackgroundResource(R.drawable.dark_header); Look.pad(head, 6, 3, 2, 3); LinearLayout l = Look.box(m, true, head);
        View b; if (k.equals("text")) b = Look.size(Look.pad(Look.text(m, p.optString("text"), 18, -1, false), 10, 10, 10, 6), Look.FILL, Look.WRAP, 0); else if (k.equals("status") || k.equals("sticker")) { LinearLayout c = Look.box(m, true, k.equals("status") ? Look.bubble(m, p, 22) : Look.sticker(m, p.optString("text"), 130)); c.setGravity(Gravity.CENTER_HORIZONTAL); b = Look.pad(c, 10, 12, 10, 8); } else b = picture(p);
        b.setOnTouchListener(taps(p, k.equals("photo") || k.equals("video") ? () -> watch(p) : null)); l.addView(b); if (p.has("cap")) l.addView(Look.pad(Look.text(m, p.optString("cap"), 16, -1, false), 10, 6, 10, 2)); JSONObject st = Feed.sub(feed.view(p), "stickers");
        if (st.length() > 0) { LinearLayout c = Look.pad(Look.box(m, false), 8, 4, 8, 0); for (Iterator<?> i = st.keys(); i.hasNext(); ) { String s = (String) i.next(); c.addView(Look.sticker(m, s, 28)); c.addView(Look.pad(Look.text(m, "" + st.optInt(s), 14, Look.GREY, false), 2, 0, 10, 0)); } l.addView(c); }
        l.addView(Look.pad(acts(p, false), 2, 0, 2, 4)); return l;
    }
    private View picture(JSONObject p) {
        FrameLayout f = new FrameLayout(m); ImageView i = new ImageView(m); i.setScaleType(ImageView.ScaleType.FIT_CENTER); Bitmap t = Pics.data(Thing.str(p, "thumb")); int w = getResources().getDisplayMetrics().widthPixels, h = t == null ? Look.dp(m, 140) : Math.min(w * t.getHeight() / t.getWidth(), Look.dp(m, 220)); show(i, p, t); f.addView(i, new FrameLayout.LayoutParams(Look.FILL, h));
        if (!p.has("file")) { TextView s = Look.pad(Look.text(m, feed.can(p) ? "Getting it..." : "Get near " + name(p) + " to load it", 14, -1, false), 8, 4, 8, 5); s.setBackgroundColor(0xaa000000); f.addView(s, new FrameLayout.LayoutParams(Look.WRAP, Look.WRAP, Gravity.CENTER)); }
        else if (p.optString("kind").equals("video")) { ImageView go = Look.image(m, R.drawable.ic_media_play); go.setBackgroundDrawable(round(0x99000000)); f.addView(Look.pad(go, 12, 12, 12, 12), new FrameLayout.LayoutParams(Look.dp(m, 60), Look.dp(m, 60), Gravity.CENTER)); }
        f.setContentDescription((p.optString("kind").equals("video") ? "Video from " : "Picture from ") + title(p)); f.setLayoutParams(Look.at(Look.FILL, Look.WRAP, 0)); return f;
    }
    static GradientDrawable round(int color) { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(color); return g; }
    /** The small one straight away, and the sharp one as soon as it's open. */
    void show(final ImageView i, JSONObject p, Bitmap thumb) {
        final String id = p.optString("id"), file = Thing.str(p, "file"); SoftReference<Bitmap> r = seen.get(id); Bitmap b = r == null ? null : r.get(); if (b != null) { i.setImageBitmap(b); return; } if (thumb != null) i.setImageBitmap(thumb); if (file == null || !p.optString("kind").equals("photo")) return;
        opener.execute(() -> { final Bitmap n = Pics.open(file, 640); if (n != null) m.runOnUiThread(() -> { seen.put(id, new SoftReference<Bitmap>(n)); i.setImageBitmap(n); }); });
    }
    /** side: see-through, on top of a picture, with the number under it. Otherwise flat, under a post. */
    private View act(int icon, String label, String count, boolean on, boolean side, Runnable go) {
        int k = on ? ON : side ? -1 : 0xffdddddd; ImageView i; if (side) { i = Look.size(new ImageView(m), 33, 33, 0); i.setImageBitmap(shade(BitmapFactory.decodeResource(getResources(), icon), k)); } else { i = Look.size(Look.image(m, icon), 30, 30, 0); i.setColorFilter(k, PorterDuff.Mode.SRC_ATOP); }
        TextView t = Look.text(m, count, side ? 12 : 14, on ? ON : -1, side); if (side) t.setShadowLayer(3, 0, 0, 0xff000000); return press(i, t, label, side, go);
    }
    /** An icon with a shadow around it, so it can be seen on a bright picture too. */
    private Bitmap shade(Bitmap b, int color) {
        int n = Look.dp(m, 33), in = Look.dp(m, 3); Bitmap o = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888), s = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG); p.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_ATOP)); float k = (n - 2f * in) / Math.max(b.getWidth(), b.getHeight()), w = b.getWidth() * k / 2, h = b.getHeight() * k / 2; new Canvas(s).drawBitmap(b, null, new RectF(n / 2f - w, n / 2f - h, n / 2f + w, n / 2f + h), p);
        Canvas c = new Canvas(o); Paint q = new Paint(); q.setMaskFilter(new BlurMaskFilter(in, BlurMaskFilter.Blur.NORMAL)); int[] at = new int[2]; Bitmap a = s.extractAlpha(q, at); q = new Paint(); q.setColor(0xff000000); c.drawBitmap(a, at[0], at[1], q); c.drawBitmap(a, at[0], at[1], q); c.drawBitmap(s, 0, 0, null); return o;
    }
    private View press(View i, TextView t, String label, boolean side, final Runnable go) {
        LinearLayout l = Look.box(m, side, i, t); l.setGravity(Gravity.CENTER); if (t != null) { t.getLayoutParams().width = Look.WRAP; if (!side) Look.pad(t, 3, 0, 0, 0); else ((LinearLayout.LayoutParams) t.getLayoutParams()).topMargin = Look.dp(m, -4); } l.setBackgroundResource(R.drawable.list_selector_background); Look.pad(l, 0, 0, 0, 0); l.setFocusable(true); l.setContentDescription(label); l.setOnClickListener(v -> go.run()); return side ? Look.size(l, 48, 48, 0) : Look.size(l, 0, 44, 1);
    }
    private static String count(int n) { return n > 0 ? "" + n : ""; }
    /** The buttons under a post, or down the side of the full screen. */
    LinearLayout acts(final JSONObject p, boolean side) {
        final JSONObject v = feed.view(p), my = feed.my(p); final int vote = my.optInt("vote"); String st = my.optString("sticker"); boolean like = my.optBoolean("like"); LinearLayout l = Look.box(m, side); l.setLayoutParams(Look.at(side ? Look.WRAP : Look.FILL, Look.WRAP, 0));
        l.addView(act(R.drawable.ic_menu_move_up, "Upvote", count(v.optInt("up")), vote > 0, side, () -> feed.vote(p, vote > 0 ? 0 : 1))); l.addView(act(R.drawable.ic_menu_move_down, "Downvote", count(v.optInt("down")), vote < 0, side, () -> feed.vote(p, vote < 0 ? 0 : -1)));
        l.addView(st.length() > 0 ? press(Look.sticker(m, st, side ? 27 : 30), null, "Your sticker", side, () -> react(p)) : act(side ? R.drawable.emotion_icon_04 : R.drawable.emotion_icon_00, "React with a sticker", "", false, side, () -> react(p)));
        l.addView(act(R.drawable.ic_menu_start_conversation, "Comments", count(v.optInt("said")), false, side, () -> comments(p))); l.addView(act(R.drawable.ic_vibrate, "SHAKE LIKE!!", count(v.optInt("likes")), like, side, () -> askLike(p))); if (side) l.addView(act(R.drawable.ic_menu_save, "Save", "", false, true, () -> m.save(p))); return l;
    }
    /** Two quick taps upvote. One waits a moment first, to be sure it isn't half of two. */
    OnTouchListener taps(final JSONObject p, final Runnable one) {
        final GestureDetector g = new GestureDetector(m, new GestureDetector.SimpleOnGestureListener() { @Override public boolean onDown(MotionEvent e) { return true; } @Override public boolean onSingleTapConfirmed(MotionEvent e) { if (one != null) one.run(); return true; } @Override public boolean onDoubleTap(MotionEvent e) { up(p, e); return true; } }); return (v, e) -> g.onTouchEvent(e);
    }
    void up(JSONObject p, MotionEvent e) { ImageView i = Look.image(m, R.drawable.ic_menu_move_up); i.setColorFilter(ON, PorterDuff.Mode.SRC_ATOP); m.pop(i, 110, e.getRawX(), e.getRawY()); m.core.buzz(30); if (feed.my(p).optInt("vote") != 1) feed.vote(p, 1); }

    // ---------- what you can do with it ----------
    private void more(final JSONObject p) {
        Look.Ask a = new Look.Ask(m, R.drawable.ic_dialog_menu_generic, title(p)); boolean any = false; if (p.has("file")) { any = true; a.item(R.drawable.ic_menu_gallery, "Full screen", () -> watch(p)); a.item(R.drawable.ic_menu_archive, "Save to my phone", () -> m.save(p)); }
        a.item(R.drawable.emotion_icon_00, "React", () -> react(p)); if (Feed.mine(p)) a.item(R.drawable.ic_menu_delete, "Delete", () -> m.ask(new Look.Ask(m, R.drawable.ic_dialog_alert, "Delete this post?").text("It also goes from your friends' phones the next time you're near them.").button("Delete", () -> feed.erase(p)).button("Cancel", null))); m.ask(a);
    }
    private void watch(JSONObject p) { if (p.has("file")) m.over(new Reels(m, this, p)); else m.say(feed.can(p) ? "Still loading. Give it a moment." : "Get near " + name(p) + " to load it."); }
    private void react(final JSONObject p) { Look.Ask a = m.grid(R.drawable.ic_dialog_menu_generic, "React", null, id -> feed.sticker(p, id)); if (feed.my(p).optString("sticker").length() > 0) a.button("Take my sticker off", () -> feed.sticker(p, "")); m.ask(a); }
    private void locked(JSONObject p, String why) { m.say("Get near " + name(p) + " to " + why); }
    private void askLike(final JSONObject p) {
        if (feed.my(p).optBoolean("like")) { m.say("You already SHAKE LIKED this!!"); return; } if (!feed.can(p)) { locked(p, "SHAKE LIKE!!"); return; }
        LinearLayout l = Look.box(m, true, Look.size(Look.image(m, R.drawable.ic_vibrate), 90, 90, 0)); l.setGravity(Gravity.CENTER_HORIZONTAL); Dialog d = m.ask(new Look.Ask(m, R.drawable.ic_dialog_info, "Shake your phone!!").view(Look.pad(l, 10, 14, 10, 18)).button("Can't shake? Press", () -> like(p)).button("Cancel", null)); liking = p; d.setOnDismissListener(x -> { liking = null; });
    }
    void like(JSONObject p) {
        if (liking != null) { liking = null; m.close(); } if (feed.my(p).optBoolean("like")) { m.say("You already SHAKE LIKED this!!"); return; } if (!feed.like(p)) { locked(p, "SHAKE LIKE!!"); return; }
        m.core.buzz(200); TextView t = Look.text(m, "SHAKE\nLIKE!!", 44, ON, true); t.setGravity(Gravity.CENTER); t.setShadowLayer(6, 0, 2, 0xff000000); m.pop(t, 260, -1, -1);
    }
    private void comments(final JSONObject q) {
        final String id = q.optString("id"); final LinearLayout all = Look.pad(Look.box(m, true), 8, 4, 8, 4); final ScrollView s = new ScrollView(m); s.addView(all); final EditText e = Look.edit(m, "", "Say something", 150, false); final TextView lock = Look.pad(Look.text(m, "Get near " + name(q) + " to comment.", 14, Look.GREY, false), 10, 8, 10, 10); final String[] old = {null};
        Button post = Look.button(m, "Post", () -> { JSONObject p = feed.get(id); if (p == null || e.getText().toString().trim().length() == 0) return; if (feed.comment(p, e.getText().toString())) e.setText(""); else locked(p, "comment."); }); final LinearLayout say = Look.pad(Look.box(m, false, Look.size(e, 0, Look.WRAP, 1), Look.size(post, 76, Look.WRAP, 0)), 6, 2, 6, 6);
        refill = () -> {
            JSONObject p = feed.get(id); if (p == null) { talk.dismiss(); return; } say.setVisibility(feed.can(p) ? VISIBLE : GONE); lock.setVisibility(feed.can(p) ? GONE : VISIBLE); JSONArray a = Feed.list(feed.view(p), "comments"); if (a.toString().equals(old[0])) return; old[0] = a.toString(); all.removeAllViews();
            if (a.length() == 0) all.addView(Look.pad(Look.text(m, "No comments yet. Be first!", 16, Look.GREY, false), 4, 10, 4, 14)); for (int i = 0; i < a.length(); i++) {
                final JSONObject c = a.optJSONObject(i); JSONObject w = c.optString("by").equals(m.core.mesh.id) ? m.core.me : m.core.pal(c.optString("by")); View x = null; if (Feed.mine(p)) { Button b = Look.button(m, "Delete", () -> { JSONObject now = feed.get(id); if (now != null) feed.unsay(now, c.optString("id")); }); b.setTextSize(13); b.setMinHeight(Look.dp(m, 38)); x = Look.size(b, Look.WRAP, 42, 0); }
                all.addView(Look.pad(Look.box(m, false, Look.face(m, w != null && w.has("name") ? w : c, 32), Look.gap(Look.size(Look.box(m, true, Look.text(m, c.optString("name"), 13, Look.GREY, true), Look.text(m, c.optString("text"), 16, -1, false)), 0, Look.WRAP, 1), 8, 0, 4, 0), x), 0, 5, 0, 5)); }
            s.post(() -> s.fullScroll(FOCUS_DOWN));
        };
        Look.Ask k = new Look.Ask(m, R.drawable.ic_dialog_email, "Comments").view(Look.box(m, true, Look.size(s, Look.FILL, 190, 0), say, lock)); k.button("Close", null); talk = k.d; refill.run(); m.ask(k).getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); talk.setOnDismissListener(d -> { refill = null; });
    }
}
