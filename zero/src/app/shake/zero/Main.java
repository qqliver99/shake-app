package app.shake.zero;

import android.app.Activity;
import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.DateFormat;
import java.util.*;
import org.json.*;

/** Everything you see. Five tabs, and pages that open over them. */
public class Main extends Activity implements Core.Screen {
    static final String VERSION = "1.2.1", AT = "@shake!!.apk"; private static final int PICK = 1, SHOT = 2, FACE = 3, CLIP = 4;
    Core core; private Shaker shaker; private FrameLayout body; private LinearLayout tabs; private TextView title; private int tab; private View page; private Runnable leave; private ScrollView[] scroll = new ScrollView[5]; private FrameLayout root; private Over over; private Line line; private boolean posting; // posting: what you make goes on the Timeline, not in the envelope
    private Dialog open, menu; private String wanted, showing; private final List<JSONObject> shown = new ArrayList<JSONObject>(); private MediaPlayer sound; private Bitmap newFace;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); core = Core.get(this); if (b != null) { tab = b.getInt("tab"); wanted = b.getString("wanted"); }
        title = Look.pad(Look.text(this, "SHAKE ZERO!!", 14, -1, true), 6, 0, 6, 1); title.setShadowLayer(3, 0, 0, 0xbb000000); title.setGravity(Gravity.CENTER_VERTICAL); Look.size(title, 0, Look.FILL, 1); LinearLayout top = Look.box(this, false, title); top.setBackgroundResource(R.drawable.title_bar);
        if (!New.menuKey(this)) { TextView m = Look.pad(Look.text(this, "Menu", 14, -1, true), 14, 0, 14, 1); m.setGravity(Gravity.CENTER); m.setBackgroundResource(R.drawable.list_selector_background); m.setOnClickListener(v -> menu()); top.addView(m, Look.at(Look.WRAP, Look.FILL, 0)); }
        tabs = Look.box(this, false); body = new FrameLayout(this); LinearLayout all = Look.box(this, true, Look.size(top, Look.FILL, New.menuKey(this) ? 25 : 40, 0), Look.size(tabs, Look.FILL, 64, 0), Look.size(body, Look.FILL, 0, 1)); all.setBackgroundResource(R.drawable.background_dark); root = new FrameLayout(this); root.addView(all); setContentView(root); if (b != null) posting = b.getBoolean("posting");
        for (int i = 0; i < 5; i++) { final int n = i; FrameLayout t = new FrameLayout(this); t.setBackgroundResource(R.drawable.tab_indicator); t.setFocusable(true); t.setClickable(true); t.setOnClickListener(v -> go(n)); tabs.addView(t, Look.at(0, Look.FILL, 1)); }
        shaker = new Shaker(() -> { if (over != null) over.jolt(); }, () -> { if (!core.ready()) return; boolean asks = open != null && open.isShowing(); if (asks) { if (line != null && line.liking != null) line.like(line.liking); } else if (over != null) over.shake(); else core.shake(); }); force(); came(getIntent());
        if (b == null && !Intro.NUMBER.equals(core.prefs.getString("intro", ""))) startActivity(new Intent(this, Intro.class)); // once after an update, over whatever is next
        if (core.prefs.getInt("terms", 0) < 1) terms(true); else if (!core.ready()) hello(); else { if (shown.isEmpty()) go(tab); }
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); b.putString("wanted", wanted); b.putBoolean("posting", posting); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); came(i); if (core.ready()) go(tab); }
    private void came(Intent i) { if (i != null && i.hasExtra("tab")) { tab = i.getIntExtra("tab", 1); i.removeExtra("tab"); } }
    @Override protected void onResume() { super.onResume(); core.shown(this, true); SensorManager s = (SensorManager) getSystemService(SENSOR_SERVICE); Sensor a = s.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); if (a != null) s.registerListener(shaker, a, SensorManager.SENSOR_DELAY_GAME); if (over != null) over.rest(false); redraw(); }
    @Override protected void onPause() { super.onPause(); core.shown(this, false); ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(shaker); hush(); if (over != null) over.rest(true); }
    @Override protected void onDestroy() { super.onDestroy(); if (over instanceof Play) over.back(); else if (over != null) over.stop(); Film.stop(); if (open != null) open.dismiss(); if (menu != null) menu.dismiss(); if (core.screen == this) core.screen = null; }
    private void force() { shaker.force = core.prefs.getFloat("force", 12); }

    // ---------- finding your way ----------
    private void go(int n) { tab = n; drop(); if (n == 1) core.unseen(0); if (n == 2) core.posts(0); redraw(); }
    /** Puts something over the whole screen, or takes it away. */
    void over(Over o) {
        if (over != null) { root.removeView(over); Over was = over; over = null; was.stop(); } int f = WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON; getWindow().setFlags(o == null ? 0 : f, f); if (o != null) { over = o; root.addView(o, new FrameLayout.LayoutParams(Look.FILL, Look.FILL)); } else redraw();
    }
    /** Something that jumps up and is gone again. x and y are on the screen; -1 is the middle. */
    void pop(final View v, int side, float x, float y) {
        int n = Look.dp(this, side); int[] at = new int[2]; root.getLocationOnScreen(at); if (x < 0) { x = at[0] + root.getWidth() / 2f; y = at[1] + root.getHeight() / 2f; } FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(n, n, Gravity.TOP | Gravity.LEFT); p.leftMargin = Math.round(x - at[0] - n / 2f); p.topMargin = Math.max(0, Math.round(y - at[1] - n / 2f)); final FrameLayout f = new FrameLayout(this); f.addView(v, p); root.addView(f);
        android.view.animation.AnimationSet s = new android.view.animation.AnimationSet(false); android.view.animation.Animation a = new android.view.animation.ScaleAnimation(.2f, 1, .2f, 1, n / 2f, n / 2f), b = new android.view.animation.TranslateAnimation(0, 0, 0, -n * .7f), c = new android.view.animation.AlphaAnimation(1, 0); a.setDuration(260); a.setInterpolator(new android.view.animation.OvershootInterpolator(3)); b.setStartOffset(420); b.setDuration(380); c.setStartOffset(480); c.setDuration(300); s.addAnimation(a); s.addAnimation(b); s.addAnimation(c); s.setFillAfter(true); v.startAnimation(s); root.postDelayed(() -> root.removeView(f), 820);
    }
    private void drop() { if (page == null) return; hush(); body.removeView(page); page = null; showing = null; shown.clear(); tabs.setVisibility(View.VISIBLE); title.setText("SHAKE ZERO!!"); Runnable l = leave; leave = null; View f = getCurrentFocus(); if (f != null) keys(f, false); }
    private void page(String name, View v, Runnable back) { drop(); page = v; leave = back; title.setText(name); tabs.setVisibility(View.GONE); body.removeAllViews(); v.setBackgroundResource(R.drawable.background_dark); body.addView(v); }
    void keys(View v, boolean yes) { android.view.inputmethod.InputMethodManager m = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (yes) m.showSoftInput(v, 0); else m.hideSoftInputFromWindow(v.getWindowToken(), 0); }
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (over != null && (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU)) { if (k == KeyEvent.KEYCODE_BACK && e.getRepeatCount() == 0) over.back(); return true; }
        if (k == KeyEvent.KEYCODE_BACK && e.getRepeatCount() == 0 && page != null) { if (say != null && say.isShown() && say.open()) { say.open(false); return true; } Runnable l = leave; if (l != null) l.run(); else go(tab); return true; }
        if (k == KeyEvent.KEYCODE_MENU && e.getRepeatCount() == 0) { menu(); return true; } return super.onKeyDown(k, e);
    }
    Dialog ask(Look.Ask a) { if (open != null) open.dismiss(); return open = a.show(); }
    private Look.Ask asking(String t) { return new Look.Ask(this, R.drawable.ic_dialog_info, t); }
    private void menu() {
        if (!core.ready()) return; if (menu != null && menu.isShowing()) { menu.dismiss(); return; }
        menu = new Dialog(this, R.style.Ask); LinearLayout l = Look.box(this, false); Object[][] all = {{"Profile", R.drawable.ic_menu_myplaces, (Runnable) () -> profile()}, {"Settings", R.drawable.ic_menu_preferences, (Runnable) () -> settings()}, {"Help", R.drawable.ic_menu_help, (Runnable) () -> help()}, {"About", R.drawable.ic_menu_info_details, (Runnable) () -> about()}};
        for (int i = 0; i < all.length; i++) {
            if (i > 0) { View d = new View(this); d.setBackgroundResource(R.drawable.divider_vertical_bright); l.addView(d, Look.at(1, Look.FILL, 0)); } final Runnable go = (Runnable) all[i][2]; TextView t = Look.text(this, (String) all[i][0], 14, 0xff303030, false); t.setGravity(Gravity.CENTER);
            ImageView p = Look.size(Look.image(this, (Integer) all[i][1]), Look.FILL, 42, 0); LinearLayout c = Look.box(this, true, p, t); c.setGravity(Gravity.CENTER); c.setBackgroundResource(R.drawable.menu_selector); c.setClickable(true); c.setFocusable(true); c.setOnClickListener(v -> { menu.dismiss(); go.run(); }); l.addView(c, Look.at(0, Look.FILL, 1));
        }
        l.setBackgroundResource(R.drawable.menu_background_fill_parent_width); menu.setContentView(l, new ViewGroup.LayoutParams(getResources().getDisplayMetrics().widthPixels, Look.dp(this, 76))); menu.setCanceledOnTouchOutside(true);
        menu.setOnKeyListener((d, k, e) -> { if (k == KeyEvent.KEYCODE_MENU && e.getAction() == KeyEvent.ACTION_DOWN) { d.dismiss(); return true; } return false; }); Window w = menu.getWindow(); w.setGravity(Gravity.BOTTOM); w.setWindowAnimations(R.style.Menu); w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND); menu.show();
    }

    // ---------- what the core tells us ----------
    @Override public void say(String s) { Look.toast(this, s); }
    @Override public void home() { if (tab != 0 || page != null) go(0); }
    @Override public void close() { if (open != null) open.dismiss(); }
    @Override public void dual(JSONObject m) {
        if (m.optString("ev").equals("left")) { if (over instanceof Play) { over(null); say("They left the Dual."); } return; } if (m.optString("ev").equals("count") && !(over instanceof Play)) { if (menu != null) menu.dismiss(); close(); go(0); over(new Play(this)); } if (over instanceof Play) ((Play) over).hear(m);
    }
    @Override public void meet(JSONObject who) {
        if (menu != null) menu.dismiss(); LinearLayout l = Look.pad(Look.box(this, false, Look.face(this, who, 56), Look.gap(Look.size(Look.text(this, android.text.TextUtils.concat(Look.name(who, who.optString("name") + AT.replace("shake!!", who.optString("addr").equals("shake") ? "shake!!" : who.optString("addr"))), "\n\nYou only check once. After that, shakes go straight through."), 16, -1, false), 0, Look.WRAP, 1), 12, 0, 0, 0)), 14, 10, 14, 12);
        ask(asking("Is this " + who.optString("name") + "?").view(l).button("Yes!", false, () -> { core.mesh.answer(true); core.tell("Waiting for them..."); }).button("No", () -> core.mesh.answer(false)).firm());
    }
    @Override public void arrived(JSONObject r) {
        if (over != null || open != null && open.isShowing() || page != null && showing == null) { if (r.has("part")) return; core.unseen(core.unseen + 1); say("Something new from " + r.optJSONObject("from").optString("name") + ". It's in Stuff."); return; }
        if (!r.optString("g").equals(showing)) { look(r, () -> go(tab)); return; } if (!shown.contains(r)) shown.add(r); fill();
    }
    private boolean finger, late;
    /** Nothing moves under a finger: a button replaced halfway through a press would miss it. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) finger = true; boolean r = super.dispatchTouchEvent(e); if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) { finger = false; if (late) body.postDelayed(() -> redraw(), 60); } return r;
    }
    @Override public void redraw() {
        if (finger) { late = true; return; } late = false; if (!core.ready()) return; if (over != null) { over.redraw(); return; } tabs(); if (page != null) { if (showing != null) fill(); return; }
        int y = scroll[tab] == null ? 0 : scroll[tab].getScrollY(); if (tab == 2) { if (line == null) line = new Line(this); line.draw(); if (line.getParent() == null) { body.removeAllViews(); body.addView(line); } if (core.posts > 0 && core.shown()) core.posts(0); return; } View v = tab == 0 ? shake() : tab == 1 ? stuff() : tab == 3 ? duals() : people(); body.removeAllViews(); body.addView(v); final ScrollView s = scroll[tab]; if (s != null && y > 0) s.post(() -> s.scrollTo(0, y));
    }
    private void tabs() {
        boolean asks = false; for (Iterator<?> i = core.pals.keys(); i.hasNext(); ) asks |= core.pal((String) i.next()).optBoolean("asks"); String[] n = {"Shake", "Stuff", "Timeline", "Duals", "People"}, k = {"", core.unseen > 0 ? "" + core.unseen : "", core.posts > 0 ? "" + core.posts : "", "", asks ? "!" : ""}; int[] p = {R.drawable.ic_menu_send, R.drawable.ic_menu_archive, R.drawable.ic_menu_friendslist, R.drawable.ic_menu_star, R.drawable.ic_menu_allfriends};
        for (int i = 0; i < 5; i++) {
            FrameLayout t = (FrameLayout) tabs.getChildAt(i); t.setSelected(i == tab); if (t.getChildCount() == 0) {
                ImageView m = Look.image(this, p[i]); int side = Look.dp(this, 34); FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(side, side, Gravity.CENTER_HORIZONTAL | Gravity.TOP); l.topMargin = Look.dp(this, 5); t.addView(m, l); TextView s = Look.text(this, n[i], 13, -1, false); s.setGravity(Gravity.CENTER); t.addView(s, new FrameLayout.LayoutParams(Look.FILL, Look.WRAP, Gravity.BOTTOM)); ((FrameLayout.LayoutParams) s.getLayoutParams()).bottomMargin = Look.dp(this, 5);
                TextView d = Look.pad(Look.text(this, "", 12, -1, true), 5, 0, 5, 1); d.setGravity(Gravity.CENTER); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xffff6a5a, 0xffc4160a}); g.setCornerRadius(Look.dp(this, 9)); g.setStroke(Look.dp(this, 1), -1); d.setBackgroundDrawable(g); d.setMinWidth(Look.dp(this, 18)); l = new FrameLayout.LayoutParams(Look.WRAP, Look.dp(this, 18), Gravity.RIGHT | Gravity.TOP); l.topMargin = l.rightMargin = Look.dp(this, 5); t.addView(d, l); Look.pad(d, 5, 0, 5, 1); }
            ((ImageView) t.getChildAt(0)).setColorFilter(i == tab ? 0xff505050 : 0xffdddddd, PorterDuff.Mode.SRC_ATOP); ((TextView) t.getChildAt(1)).setTextColor(i == tab ? 0xff000000 : -1); ((TextView) t.getChildAt(2)).setText(k[i]); t.getChildAt(2).setVisibility(k[i].length() > 0 ? View.VISIBLE : View.GONE); t.setContentDescription(n[i] + (k[i].length() > 0 ? ", " + k[i] : ""));
        }
    }
    private ScrollView scroll(int n, View v) { ScrollView s = new ScrollView(this); s.addView(v); if (n >= 0) scroll[n] = s; return s; }

    // ---------- Shake ----------
    private View shake() {
        List<JSONObject> near = core.mesh.near(); StringBuilder who = new StringBuilder(); for (JSONObject w : near) who.append(who.length() > 0 ? ", " : "").append(w.optString("name")); List<Thing> items = core.mesh.items;
        String s = near.isEmpty() ? core.looking() : (core.net() ? "Connected: " : "Nearby: ") + who; int cut = near.isEmpty() ? s.indexOf('\n') : -1; final String fix = cut < 0 ? null : s.substring(cut + 1); if (cut >= 0) s = s.substring(0, cut); TextView t = Look.gap(Look.size(Look.text(this, s, 14, -1, false), 0, Look.WRAP, 1), 6, 0, 0, 0); t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout top = Look.pad(Look.size(Look.box(this, false, Look.image(this, near.isEmpty() ? R.drawable.presence_offline : R.drawable.presence_online), t), Look.FILL, 32, 0), 8, 0, 8, 0); final List<String> mates = new ArrayList<String>(); for (String id : core.mesh.close()) if (core.pal(id) != null) mates.add(id);
        if (!mates.isEmpty()) { Button x = Look.button(this, "Leave", () -> leaving(mates)); x.setTextSize(14); top.addView(x, Look.at(Look.WRAP, Look.WRAP, 0)); top.getLayoutParams().height = Look.WRAP; } if (fix != null) top.setOnClickListener(v -> fix(fix));
        ImageView env = new ImageView(this); env.setImageBitmap(Look.art(this, items.isEmpty() ? R.drawable.envelope : R.drawable.envelope_full, 260, items.isEmpty() ? 132 : 92)); env.setScaleType(ImageView.ScaleType.FIT_CENTER); env.setOnClickListener(v -> core.shake()); env.setFocusable(true); env.setContentDescription("Shake");
        final String pick = core.mesh.pick; String hint = core.say != null ? core.say : pick != null ? Play.ABOUT.get(pick)[1] + " is loaded. Shake together to start!" : items.isEmpty() ? "Put something in the envelope, or just shake to receive." : "Loaded! Now shake both phones."; TextView say = Look.pad(Look.text(this, hint, 16, -1, false), 14, 2, 14, 8); say.setGravity(Gravity.CENTER); say.setMinLines(items.isEmpty() ? 2 : 1);
        LinearLayout l = Look.box(this, true, top, Look.line(this), Look.gap(Look.size(env, Look.FILL, items.isEmpty() ? 132 : 92, 0), 0, 10, 0, 4), say);
        if (pick != null) { Button x = Look.button(this, "Take out", () -> core.pick(null)); x.setTextSize(14); l.addView(Look.header(this, "Dual")); l.addView(Look.row(this, Play.picture(this, pick), Play.ABOUT.get(pick)[1], null, x, null)); l.addView(Look.line(this)); }
        if (!items.isEmpty()) {
            l.addView(Look.header(this, "In your envelope (" + items.size() + " of 3)")); String only = null; for (final Thing i : items) { if (i.to != null) only = i.to; Button x = Look.button(this, "Take out", () -> core.takeOut(i)); x.setTextSize(14); l.addView(Look.row(this, small(i.kind, i.text, i.thumb), i.kind.equals("sticker") || i.text == null ? Look.kind(i.kind) : i.text, i.toName != null ? "Reply to " + i.toName : i.cap, x, null)); ((TextView) ((LinearLayout) ((LinearLayout) l.getChildAt(l.getChildCount() - 1)).getChildAt(1)).getChildAt(0)).setSingleLine(); l.addView(Look.line(this)); }
            for (Iterator<?> k = core.pals.keys(); k.hasNext(); ) { final String id = (String) k.next(); JSONObject p = core.pal(id); if ("yes".equals(p.optString("buddy")) && (only == null || only.equals(id))) l.addView(Look.gap(Look.size(Look.button(this, "Send to " + p.optString("name") + ", no shake", () -> core.sendDirect(id)), Look.FILL, Look.WRAP, 0), 6, 4, 6, 0)); }
        }
        Button a = Look.button(this, "Put something in", () -> put(false)), b = Look.button(this, "Can't shake? Press", () -> core.shake()); LinearLayout low = Look.pad(Look.box(this, false, Look.size(a, 0, Look.WRAP, 1), Look.size(b, 0, Look.WRAP, 1)), 4, 5, 4, 1); low.setBackgroundResource(R.drawable.bottom_bar); Look.pad(low, 4, 5, 4, 1);
        return Look.box(this, true, Look.size(scroll(0, l), Look.FILL, 0, 1), Look.size(low, Look.FILL, Look.WRAP, 0));
    }
    private View duals() {
        LinearLayout l = Look.box(this, true, Look.header(this, "With a friend")); for (final String g : Dual.GAMES) l.addView(game(g, () -> { core.pick(g); })); l.addView(Look.header(this, "On your own")); for (final String g : Dual.SOLOS) l.addView(game(g, () -> { Play p = new Play(this); over(p); p.alone(g); })); return scroll(3, l);
    }
    private View game(String g, Runnable go) { String[] a = Play.ABOUT.get(g); int best = core.prefs.getInt("best_" + g, 0); LinearLayout r = (LinearLayout) Look.row(this, Play.picture(this, g), a[1], a[2] + (best > 0 ? " Best: " + best : ""), null, go); ((TextView) ((LinearLayout) r.getChildAt(1)).getChildAt(0)).setTextSize(19); return Look.box(this, true, r, Look.line(this)); }
    private View small(String kind, String text, String thumb) { if (kind.equals("sticker")) return Look.sticker(this, text, 48); Bitmap b = Pics.data(thumb); ImageView i; if (b != null) { i = new ImageView(this); i.setImageBitmap(b); i.setScaleType(ImageView.ScaleType.CENTER_CROP); } else { i = Look.image(this, Look.icon(kind)); i.setScaleType(ImageView.ScaleType.CENTER); } return Look.size(i, 48, 48, 0); }
    void put(boolean posts) {
        posting = posts; Look.Ask a = new Look.Ask(this, R.drawable.ic_dialog_menu_generic, posts ? "Post something" : "Put in the envelope").item(Look.icon("text"), "Text", () -> write(null, false)).item(Look.icon("status"), "Status", () -> write(null, true)).item(Look.icon("sticker"), "Sticker", () -> stickers(null))
            .item(R.drawable.ic_menu_camera, "Camera", () -> shoot()).item(Look.icon("photo"), "Picture", () -> pick("image/*", PICK)).item(Look.icon("video"), "Video", () -> pick("video/*", PICK)); if (!posts) a.item(R.drawable.ic_btn_speak_now, "Record audio", () -> record()).item(Look.icon("audio"), "Sound", () -> pick("audio/*", PICK)); ask(a);
    }
    private void send(JSONObject rec, Thing t) { if (rec != null) core.reply(rec, t); else if (posting) { core.feed.add(t); say(core.mesh.close().isEmpty() ? "Posted! Friends get it when you're near them." : "Posted!"); } else core.putIn(t); }
    private void write(final JSONObject rec, final boolean status) {
        final EditText e = Look.edit(this, status && rec == null ? core.me.optString("status") : "", rec != null ? "Your reply" : status ? "What are you up to?" : "Say something", status ? 30 : 600, !status); final String[] look = {Mesh.font(core.me.optString("font")), Mesh.color(core.me.optString("color"))};
        LinearLayout l = Look.pad(Look.box(this, true), 10, 6, 10, 10); if (rec != null) l.addView(Look.gap((LinearLayout) Look.quote(this, Pics.re(rec), rec.optJSONObject("from").optString("name"), -1), 0, 0, 0, 8)); l.addView(e, Look.at(Look.FILL, Look.WRAP, 0));
        if (status) {
            final TextView b = Look.text(this, "", 18, 0, true); final Runnable draw = () -> { b.setText(e.getText().length() == 0 ? "..." : e.getText()); Look.bubble(this, b, look[0], look[1]); }; e.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int c, int d) {} public void onTextChanged(CharSequence s, int a, int c, int d) {} public void afterTextChanged(android.text.Editable s) { draw.run(); } }); draw.run();
            LinearLayout f = Edit.fonts(this, n -> { look[0] = n; draw.run(); }), c = Edit.colors(this, n -> { look[1] = n; draw.run(); });
            LinearLayout w = Look.box(this, true, Look.size(b, Look.WRAP, Look.WRAP, 0)); w.setGravity(Gravity.CENTER_HORIZONTAL); l.addView(Look.gap(Look.size(w, Look.FILL, Look.WRAP, 0), 0, 8, 0, 8)); l.addView(f); l.addView(Look.gap(Look.size(c, Look.FILL, Look.WRAP, 0), 0, 6, 0, 0));
        }
        ScrollView s = new ScrollView(this); s.addView(l); Look.Ask a = new Look.Ask(this, R.drawable.ic_dialog_email, rec != null ? "Reply to " + rec.optJSONObject("from").optString("name") : status ? "Your status" : "Text").view(s);
        a.button(rec != null ? "Send" : posting ? "Post" : "Put in", false, () -> { String t = e.getText().toString().trim(); if (t.length() == 0) return; keys(e, false); open.dismiss(); Thing i = new Thing(status ? "status" : "text", t); if (status) { i.font = look[0]; i.color = look[1]; if (rec == null) core.setMe(Mesh.o("status", t, "font", look[0], "color", look[1])); } send(rec, i); });
        if (rec != null) a.button("Sticker", () -> stickers(rec)); a.button("Cancel", null); ask(a).getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); e.requestFocus();
    }
    private void stickers(final JSONObject rec) { ask(grid(R.drawable.ic_dialog_email, rec != null ? "Reply to " + rec.optJSONObject("from").optString("name") : "Stickers", rec == null ? null : Look.quote(this, Pics.re(rec), rec.optJSONObject("from").optString("name"), -1), id -> send(rec, new Thing("sticker", id)))); }
    Look.Ask grid(int icon, String title, View above, final Edit.Pick go) {
        LinearLayout l = Look.pad(Look.box(this, true, above), 6, 6, 6, 6), r = null; int n = 0;
        for (final String id : Thing.STICKERS) { if (n++ % 4 == 0) l.addView(r = Look.box(this, false), Look.at(Look.FILL, Look.WRAP, 0)); ImageView i = Look.sticker(this, id, 64); i.setBackgroundResource(R.drawable.list_selector_background); Look.pad(i, 3, 3, 3, 3); i.setFocusable(true); i.setContentDescription(id); i.setOnClickListener(v -> { open.dismiss(); go.pick(id); }); r.addView(i, Look.at(0, Look.dp(this, 64), 1)); }
        while (n++ % 4 != 0) r.addView(new View(this), Look.at(0, 1, 1)); ScrollView s = new ScrollView(this); s.addView(l); return new Look.Ask(this, icon, title).view(s);
    }

    // ---------- pictures, videos and sounds ----------
    private void pick(String type, int why) { wanted = type; try { startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE), null), why); } catch (ActivityNotFoundException e) { say("There's no app to pick that with."); } }
    private File shot() { return new File(getFilesDir(), "shot"); }
    private void record() { if (core.mesh.items.size() >= Mesh.MAX_THINGS) { say("The envelope is full. It holds 3 things."); return; } final File to = new File(core.out, Util.hex(Curve.random(8))); over(new Record(this, to, f -> { Thing t = new Thing("audio", null); t.type = "audio/wav"; t.file = f; if (!core.putIn(t)) f.delete(); })); }
    public void onRequestPermissionsResult(int why, String[] what, int[] said) { if (why == 9 && said.length > 0) say(said[0] == 0 ? "Now press the circle to record." : "SHAKE ZERO!! needs the microphone for this. You can allow it in your phone's settings."); }
    private void shoot() { shot().delete(); startActivityForResult(new Intent(this, Shooter.class), SHOT); }
    @Override protected void onActivityResult(final int why, int ok, Intent i) {
        super.onActivityResult(why, ok, i); if (ok != RESULT_OK) return; final Uri u = why == SHOT ? null : i == null ? null : i.getData(); if (u == null && why != SHOT) return; final String made = why == SHOT && i != null ? i.getStringExtra("type") : null, kind = made != null ? "video" : wanted != null && why == PICK ? wanted.startsWith("video") ? "video" : wanted.startsWith("audio") ? "audio" : "photo" : "photo";
        final Dialog wait = ask(asking("One moment...").text("Getting it ready.").firm());
        new Thread(() -> {
            File raw = new File(core.out, "raw"), to = new File(core.out, Util.hex(Curve.random(8))); String bad = null, was = null; Thing t = null; Bitmap face = null, edit = null; Film.Start film = null;
            try {
                String type = u == null ? made != null ? made : "image/jpeg" : getContentResolver().getType(u); InputStream in = u == null ? new FileInputStream(shot()) : getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(raw); try { if (!Util.copy(in, o, 50L * 1048576)) bad = "Too big. The limit is 50 MB."; } finally { in.close(); o.close(); } if (u == null) shot().delete();
                if (bad == null && why == FACE) { Bitmap b = Pics.open(raw.getPath(), 480); if (b == null) bad = "Couldn't open that picture."; else face = Pics.square(b, 160); }
                else if (bad == null && kind.equals("photo")) { was = Pics.made(raw); edit = Pics.upright(raw); if (edit == null) bad = "Couldn't open that picture."; }
                else if (bad == null) { if (type == null || !type.startsWith(kind + "/")) type = type != null && type.equals("application/ogg") ? "audio/ogg" : kind.equals("video") ? "video/3gpp" : "audio/mpeg"; if (!raw.renameTo(to)) throw new IOException(); t = new Thing(kind, null); t.type = type; if (kind.equals("video")) { film = Film.open(to.getPath()); Bitmap f = film != null ? film.pic : New.frame(to.getPath()); if (f == null && u != null) try { f = MediaStore.Video.Thumbnails.getThumbnail(getContentResolver(), ContentUris.parseId(u), MediaStore.Video.Thumbnails.MINI_KIND, null); } catch (RuntimeException none) {} t.thumb = Pics.url(f, 320, 24000); } }
                if (t != null) t.file = to;
            } catch (Exception e) { bad = "Couldn't open that one."; } catch (OutOfMemoryError e) { bad = "That's too much for this phone's memory."; } finally { raw.delete(); }
            final String b = bad; final Thing got = t; final Bitmap f = face, pic = edit; final Film.Start v = film; final String had = was; runOnUiThread(() -> { wait.dismiss(); if (b != null) { to.delete(); say(b); } else if (why == FACE) { newFace = f; profile(); } else if (pic != null) over(new Edit(this, pic, false, (q, x) -> bake(x, to, u == null, had), () -> {})); else if (v != null) film(got, v); else caption(got, u == null); });
        }).start();
    }
    /** A video gets the same tools as a picture. */
    private void film(final Thing t, Film.Start v) {
        if (v.ms > Film.LONGEST * 1000) { say("Editing works on videos up to " + Film.LONGEST + " seconds."); film(t, null, null); } else over(new Edit(this, v.pic, true, (e, b) -> film(t, e, b), () -> t.file.delete()));
    }
    private void film(final Thing t, final Edit e, Bitmap little) {
        final String was = Pics.made(t.file); final boolean mark = !posting && was == null, some = e != null && e.some(); if (!mark && !some) { caption(t, false); return; } if (little != null) t.thumb = Pics.url(little, 320, 24000);
        final String who = core.me.optString("name") + AT; final File to = new File(core.out, Util.hex(Curve.random(8))); Film.make(this, t.file, to, e == null ? 0 : e.filter, e == null ? 0 : e.amount, (c, w, h) -> { if (e != null) { c.save(); c.scale((float) w / e.pic.getWidth(), (float) h / e.pic.getHeight()); e.top(c); c.restore(); } if (mark) Pics.stamp(this, c, w, h, who, true); }, mark ? R.raw.end_zero : 0, "Making your video", some ? "Cancel" : "Skip", (made, skipped) -> {
            if (made) { Pics.sign(to, was != null ? was : mark ? Pics.label(true) : null); t.file.delete(); t.file = to; t.type = "video/mp4"; } else if (some && skipped) { t.file.delete(); return; } else if (!skipped) say(some ? "This phone can't edit that video, so it goes as it was." : "Couldn't put the watermark on this one."); caption(t, false);
        });
    }
    /** The edited picture becomes a file. In the envelope it has the watermark; a post only gets one when somebody saves it. */
    private void bake(final Bitmap b, final File to, final boolean shot, final String was) {
        final boolean mark = !posting && was == null; final String who = core.me.optString("name") + AT; new Thread(() -> { Thing t = null; if (b != null) try { Pics.write(this, b, to, mark ? who : null, true); Pics.sign(to, was != null ? was : mark ? Pics.label(true) : null); t = new Thing("photo", null); t.type = "image/jpeg"; t.thumb = Pics.url(Pics.open(to.getPath(), 320), 320, 24000); t.file = to; } catch (IOException e) { t = null; } catch (OutOfMemoryError e) { t = null; } final Thing got = t; runOnUiThread(() -> { close(); if (got != null) caption(got, shot); else { to.delete(); say("That's too much for this phone's memory."); } }); }).start();
    }
    private void caption(final Thing t, boolean shot) {
        final EditText e = Look.edit(this, "", "Add a caption (if you want)", 150, false); Bitmap b = Pics.data(t.thumb); ImageView i = b == null ? Look.image(this, Look.icon(t.kind)) : new ImageView(this); if (b != null) { i.setImageBitmap(b); i.setScaleType(ImageView.ScaleType.FIT_CENTER); }
        Look.Ask a = new Look.Ask(this, R.drawable.ic_dialog_email, Look.kind(t.kind)).view(Look.pad(Look.box(this, true, Look.gap(Look.size(i, Look.FILL, 130, 0), 0, 0, 0, 8), e), 10, 6, 10, 10)).button(posting ? "Post" : "Put in", () -> { String c = e.getText().toString().trim(); t.cap = c.length() == 0 ? null : c; keys(e, false); if (posting) send(null, t); else if (!core.putIn(t)) t.file.delete(); }); if (shot) a.button("Retake", () -> { t.file.delete(); shoot(); }); ask(a.button("Cancel", () -> t.file.delete()).firm());
    }

    // ---------- Stuff ----------
    private static String when(Context c, long t) { Date d = new Date(t); return System.currentTimeMillis() - t < 86400000 ? android.text.format.DateFormat.getTimeFormat(c).format(d) : DateFormat.getDateInstance(DateFormat.SHORT).format(d); }
    private View stuff() {
        scroll[1] = null; if (core.stuff.isEmpty()) return empty("Nothing yet. Everything friends shake to you is kept here, on this phone.");
        ListView l = new ListView(this); l.setDivider(getResources().getDrawable(R.drawable.divider_horizontal_dark)); l.setDividerHeight(Look.dp(this, 1)); l.setSelector(R.drawable.list_selector_background); l.setCacheColorHint(0); final List<JSONObject> all = new ArrayList<JSONObject>(core.stuff);
        l.setAdapter(new BaseAdapter() {
            public int getCount() { return all.size(); } public Object getItem(int i) { return all.get(i); } public long getItemId(int i) { return i; }
            public View getView(int n, View old, ViewGroup p) {
                JSONObject r = all.get(n), f = r.optJSONObject("from"); String k = r.optString("kind"), s = k.equals("sticker") || !r.has("text") ? Look.kind(k) + (r.has("cap") ? ": " + r.optString("cap") : "") : r.optString("text"); if (r.has("re")) s = "Reply: " + s; Context c = Main.this;
                TextView name = Look.size(Look.text(c, Look.name(f, f.optString("name")), 18, -1, true), 0, Look.WRAP, 1), sub = Look.text(c, s, 14, Look.GREY, false); name.setSingleLine(); sub.setSingleLine(); sub.setEllipsize(android.text.TextUtils.TruncateAt.END); LinearLayout mid = Look.gap(Look.size(Look.box(c, true, Look.size(Look.box(c, false, name, Look.text(c, when(c, r.optLong("ts")), 14, Look.GREY, false)), Look.FILL, Look.WRAP, 0), sub), 0, Look.WRAP, 1), 10, 0, 6, 0);
                final boolean chain = Chain.is(r); if (chain) { List<JSONObject> h = Chain.history(r); JSONObject m = h.get(h.size() - 1); sub.setText("Chain of " + h.size() + ": " + (m.optBoolean("mine") ? "You: " : "") + (m.optString("kind").equals("sticker") ? "Sticker" : m.optString("text"))); }
                View right = chain ? Look.size(Look.image(c, R.drawable.ic_chain), 40, 40, 0) : k.matches("text|status") ? null : small(k, r.optString("text"), r.optString("thumb")); LinearLayout row = Look.pad(Look.box(c, false, Look.face(c, f, 48), mid, right), 8, 6, 8, 6); row.setMinimumHeight(Look.dp(c, 64)); return row;
            }
        });
        l.setOnItemClickListener((a, v, n, x) -> look(all.get(n), () -> go(1))); return l;
    }
    private View empty(String s) { TextView t = Look.pad(Look.text(this, s, 18, Look.GREY, false), 24, 0, 24, 40); t.setGravity(Gravity.CENTER); return t; }
    private void look(JSONObject r, Runnable back) { page("From " + r.optJSONObject("from").optString("name"), new FrameLayout(this), back); showing = r.optString("g"); shown.add(r); fill(); }
    private void again(List<JSONObject> all, Runnable back) { look(all.get(0), back); shown.clear(); shown.addAll(all); fill(); }
    private String drawn;
    /** One thing, or everything that came in one envelope. */
    private void fill() {
        FrameLayout at = (FrameLayout) page; String now = ""; for (JSONObject r : shown) now += r.optString("id") + (r.has("part") ? (int) (r.optDouble("part") * 20) : r.has("lost") ? "l" : "") + Chain.links(r).size(); if (at.getChildCount() > 0 && now.equals(drawn)) return; drawn = now; if (sound != null) return; // don't redraw while something plays
        if (shown.size() == 1 && Chain.is(shown.get(0))) { chain(at, shown.get(0)); return; }
        LinearLayout l = Look.box(this, true); JSONObject f = shown.get(0).optJSONObject("from"); l.addView(Look.row(this, Look.face(this, f, 48), Look.name(f, f.optString("name")), when(this, shown.get(0).optLong("ts")), null, null));
        for (final JSONObject r : shown) {
            l.addView(Look.line(this)); String k = r.optString("kind"); LinearLayout b = Look.pad(Look.box(this, true), 10, 10, 10, 10); b.setGravity(Gravity.CENTER_HORIZONTAL); if (r.has("re")) b.addView(Look.gap((LinearLayout) Look.quote(this, r.optJSONObject("re"), "You", -1), 0, 0, 0, 10)); boolean here = !r.has("part") && !r.has("lost");
            if (k.equals("text")) { TextView t = Look.text(this, r.optString("text"), 20, -1, false); b.addView(t, Look.at(Look.FILL, Look.WRAP, 0)); } else if (k.equals("status")) b.addView(Look.bubble(this, r, 24)); else if (k.equals("sticker")) b.addView(Look.sticker(this, r.optString("text"), 180));
            else {
                Bitmap p = here && k.equals("photo") ? Pics.open(r.optString("file"), 640) : Pics.data(Thing.str(r, "thumb")); ImageView i = p == null ? Look.image(this, Look.icon(k)) : new ImageView(this); if (p != null) { i.setImageBitmap(p); i.setScaleType(ImageView.ScaleType.FIT_CENTER); i.setAdjustViewBounds(true); i.setBackgroundResource(R.drawable.panel_picture_frame_bg_normal); i.setLayoutParams(Look.at(Look.FILL, Math.min((getResources().getDisplayMetrics().widthPixels - Look.dp(this, 40)) * p.getHeight() / p.getWidth(), Look.dp(this, 330)) + Look.dp(this, 20), 0)); } b.addView(i);
                if (r.has("part")) { ProgressBar g = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); g.setProgressDrawable(getResources().getDrawable(R.drawable.progress_horizontal)); g.setMax(100); g.setProgress((int) (r.optDouble("part") * 100)); b.addView(Look.gap(Look.size(g, Look.FILL, 20, 0), 20, 10, 20, 0)); b.addView(center("Arriving...")); } else if (r.has("lost")) b.addView(center("It dropped on the way."));
                else if (!k.equals("photo")) b.addView(Look.size(Look.button(this, k.equals("video") ? "Play video" : "Play sound", () -> play(r)), 180, Look.WRAP, 0));
            }
            if (r.has("cap")) b.addView(center(r.optString("cap"))); List<JSONObject> more = Chain.links(r); JSONObject said = more.isEmpty() ? null : more.get(0); if (Chain.is(r)) b.addView(Look.gap(Look.size(Look.button(this, "See the chain", () -> look(r, () -> go(1))), 180, Look.WRAP, 0), 0, 10, 0, 0)); else if (said != null && said.optBoolean("mine")) { LinearLayout y = Look.box(this, false, Look.gap(Look.size(Look.text(this, "You replied", 14, Look.GREY, false), Look.WRAP, Look.WRAP, 0), 0, 0, 8, 0), said.optString("kind").equals("sticker") ? Look.sticker(this, said.optString("text"), 48) : Look.bubble(this, said, 16)); y.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL); b.addView(Look.gap(Look.size(y, Look.FILL, Look.WRAP, 0), 0, 10, 0, 0)); }
            l.addView(b); if (!here) continue; LinearLayout w = Look.box(this, false); if (core.pal(f.optString("id")) != null) w.addView(Look.button(this, "Reply", () -> write(Chain.newest(r), true)), Look.at(0, Look.WRAP, 1)); if (r.has("file")) w.addView(Look.button(this, "Save", () -> save(r)), Look.at(0, Look.WRAP, 1));
            w.addView(Look.button(this, "Delete", () -> bin(r)), Look.at(0, Look.WRAP, 1)); l.addView(Look.pad(w, 6, 0, 6, 8));
        }
        at.removeAllViews(); at.addView(scroll(-1, l));
    }
    private void bin(final JSONObject r) { final Runnable back = leave; ask(new Look.Ask(this, R.drawable.ic_dialog_alert, Chain.is(r) ? "Delete this chain?" : "Delete this?").text("It will be gone from this phone.").button("Delete", () -> { core.delete(r); back.run(); }).button("Cancel", null)); }
    /** Everything the two of you said, first to last, each thing hooked onto the one before. */
    private Say say;
    private void chain(FrameLayout at, final JSONObject r) {
        JSONObject f = r.optJSONObject("from"); title.setText("Chain with " + f.optString("name")); LinearLayout l = Look.pad(new Clips(this), 6, 10, 6, 10); List<JSONObject> all = Chain.history(r); int wide = getResources().getDisplayMetrics().widthPixels;
        for (JSONObject m : all) {
            boolean mine = m.optBoolean("mine"); String k = m.optString("kind"); View v; Bitmap p = k.equals("photo") && m.has("file") ? Pics.open(m.optString("file"), 480) : Pics.data(Thing.str(m, "thumb"));
            if (k.equals("sticker")) v = Look.sticker(this, m.optString("text"), 104); else if (k.matches("status|text")) { TextView t = Look.text(this, m.optString("text"), 18 * Say.times(m.optString("size")), -1, k.equals("status")); if (k.equals("status")) Say.font(t, m.optString("font")); v = Look.size(t, Look.WRAP, Look.WRAP, 0); }
            else if (p != null) { ImageView i = new ImageView(this); i.setImageBitmap(p); i.setScaleType(ImageView.ScaleType.FIT_CENTER); int h = Look.dp(this, m.has("file") ? 170 : 96), w = Math.min(h * p.getWidth() / p.getHeight(), wide - Look.dp(this, 120)); i.setLayoutParams(Look.at(w, w * p.getHeight() / p.getWidth(), 0)); v = i; } else { ImageView i = Look.size(Look.image(this, Look.icon(k)), 48, 48, 0); v = i; }
            LinearLayout b = Look.box(this, true, v); b.setGravity(Gravity.CENTER); if (m.has("cap")) b.addView(Look.size(Look.text(this, m.optString("cap"), 14, -1, false), Look.WRAP, Look.WRAP, 0)); if (m.has("file") && !k.equals("photo")) b.addView(Look.size(Look.button(this, k.equals("video") ? "Play video" : "Play sound", () -> play(r)), 140, Look.WRAP, 0));
            boolean bare = k.equals("sticker"); if (bare) b.setGravity(mine ? Gravity.LEFT : Gravity.RIGHT); else b.setBackgroundDrawable(new Look.Chat(this, mine, k.equals("status") && m.has("color") ? Color.parseColor(Mesh.color(m.optString("color"))) : Look.Chat.GREEN)); if (!bare) Look.pad(b, 14, 10, 14, 10); b.setMinimumWidth(Look.dp(this, 76)); b.setTag(Clips.BUBBLE); Look.size(b, Look.WRAP, Look.WRAP, 0);
            View face = mine ? null : Look.face(this, f, 32); LinearLayout row = Look.box(this, false, face, face == null ? b : Look.gap(b, 5, 0, 0, 0)); if (face != null) Look.gap(face, 0, 0, 0, bare ? 8 : 4); Look.pad(row, mine ? 30 : 0, 0, 0, 0); row.setGravity(Gravity.BOTTOM | (mine ? Gravity.RIGHT : Gravity.LEFT));
            l.addView(Look.gap(Look.size(row, Look.FILL, Look.WRAP, 0), 0, l.getChildCount() == 0 ? 0 : 42, 0, 0));
        }
        final ScrollView s = scroll(-1, l); s.setBackgroundColor(0xff000000); s.setFillViewport(true); TextView who = Look.text(this, f.optString("name"), 18, -1, true), n = Look.text(this, "Chain of " + all.size(), 13, Look.GREY, false); for (TextView t : new TextView[]{who, n}) { t.setShadowLayer(1, 0, -1, 0xcc000000); Look.size(t, Look.WRAP, Look.WRAP, 0); }
        LinearLayout top = Look.box(this, false, Look.face(this, f, 40), Look.gap(Look.size(Look.box(this, true, who, n), 0, Look.WRAP, 1), 9, 0, 0, 0), r.has("file") ? Look.size(Say.icon(this, R.drawable.ic_menu_save, "Save", () -> save(r)), 44, 40, 0) : null, Look.size(Say.icon(this, R.drawable.ic_menu_delete, "Delete", () -> bin(r)), 44, 40, 0)); top.setGravity(Gravity.CENTER_VERTICAL);
        LayerDrawable bar = new LayerDrawable(new Drawable[]{new ColorDrawable(0xff5a5a5a), new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xff4c4c4c, 0xff303030, 0xff1c1c1c})}); bar.setLayerInset(1, 0, 0, 0, Look.dp(this, 1)); top.setBackgroundDrawable(bar); Look.pad(top, 7, 5, 9, 6);
        Look.size(top, Look.FILL, Look.WRAP, 0); Look.size(s, Look.FILL, 0, 1); final String id = r.optString("id"); final Runnable end = () -> s.post(() -> s.scrollTo(0, l.getHeight()));
        LinearLayout whole = id.equals(at.getTag()) && at.getChildCount() > 0 ? (LinearLayout) at.getChildAt(0) : null; // the bar stays as it is, so nothing you're writing gets lost
        if (whole != null) { whole.removeViews(0, 2); whole.addView(top, 0); whole.addView(s, 1); } else { at.removeAllViews(); at.setTag(id); at.addView(whole = Look.box(this, true, top, s)); say = null; if (core.pal(f.optString("id")) != null) whole.addView(say = new Say(this, t -> send(Chain.newest(shown.get(0)), t), () -> stickers(Chain.newest(shown.get(0)))), Look.at(Look.FILL, Look.WRAP, 0)); }
        if (say != null) { final boolean tiny = getResources().getDisplayMetrics().heightPixels < Look.dp(this, 600); final Runnable fit = () -> { top.setVisibility(tiny && say.open() ? View.GONE : View.VISIBLE); end.run(); }; say.tell(fit); fit.run(); } end.run();
        s.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_DOWN && say != null) say.open(false); return false; });
    }
    private TextView center(String s) { TextView t = Look.pad(Look.text(this, s, 16, -1, false), 4, 6, 4, 4); t.setGravity(Gravity.CENTER); return t; }
    void save(JSONObject r) {
        if (!New.maySave(this)) return; if (r.optBoolean("clean") && Pics.made(new File(r.optString("file"))) != null) { keep(r); return; } // it was marked before it got posted
        if (r.optBoolean("clean") && r.optString("kind").equals("video") && Film.OK) {
            final JSONObject p = r; final File f = new File(core.out, "mark" + Util.hex(Curve.random(2))); final String who = maker(r); final boolean zero = onZero(r); if (over != null) over.rest(true); Film.make(this, new File(r.optString("file")), f, 0, 0, (c, w, h) -> Pics.stamp(this, c, w, h, who, zero), zero ? R.raw.end_zero : R.raw.end_shake, "Saving with the watermark", "Cancel", (made, skipped) -> { if (made) { Pics.sign(f, Pics.label(zero)); keep(Mesh.o("id", p.optString("id"), "type", "video/mp4", "file", f.getPath())); } else if (!skipped) say("Couldn't save it."); f.delete(); if (over != null) over.rest(false); }); return;
        }
        if (r.optBoolean("clean") && r.optString("kind").equals("photo")) { // a post has no watermark until somebody saves it
            final JSONObject p = r; final File f = new File(core.out, "mark"); final String who = maker(r); final boolean zero = onZero(r); say("Saving...");
            new Thread(() -> { boolean ok = false; try { Bitmap b = Pics.open(p.optString("file"), 1280); if (b != null) { Pics.write(this, b, f, who, zero); Pics.sign(f, Pics.label(zero)); ok = true; } } catch (IOException e) {} catch (OutOfMemoryError e) {} final boolean y = ok; runOnUiThread(() -> { if (y) keep(Mesh.o("id", p.optString("id"), "type", "image/jpeg", "file", f.getPath())); else say("Couldn't save it."); f.delete(); }); }).start(); return;
        } keep(r);
    }
    /** What's saved gets the mark, the ending and the jingle of the app it was made on. */
    private boolean onZero(JSONObject p) { JSONObject w = core.feed.person(p); return w == core.me || w.optBoolean("zero"); }
    private String maker(JSONObject p) { JSONObject w = core.feed.person(p); return w.optString("name") + "@" + (w.optString("addr").matches("hotlive|experience") ? w.optString("addr") : "shake!!") + ".apk"; }
    private void keep(JSONObject r) { String t = r.optString("type"), e = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(t); say(New.save(this, new File(r.optString("file")), t, "shake-" + r.optString("id").substring(0, 6) + (t.equals("image/jpeg") ? ".jpg" : e == null ? "" : "." + e)) ? "Saved to your phone" : "Couldn't save it. Is there an SD card in?"); }
    private void hush() { if (sound != null) { sound.release(); sound = null; } }
    private void play(final JSONObject r) {
        if (r.optString("kind").equals("audio")) {
            if (sound != null) { hush(); return; }
            try { sound = new MediaPlayer(); FileInputStream f = new FileInputStream(r.optString("file")); try { sound.setDataSource(f.getFD()); } finally { f.close(); } sound.setOnCompletionListener(m -> hush()); sound.prepare(); sound.start(); say("Playing. Press again to stop."); } catch (Exception e) { hush(); cant(r); } return;
        }
        final Runnable back = leave; final List<JSONObject> all = new ArrayList<JSONObject>(shown); final VideoView v = new VideoView(this); FrameLayout f = new FrameLayout(this); f.addView(v, new FrameLayout.LayoutParams(Look.FILL, Look.WRAP, Gravity.CENTER)); page("Video from " + r.optJSONObject("from").optString("name"), f, () -> { v.stopPlayback(); again(all, back); }); f.setBackgroundColor(0xff000000);
        v.setMediaController(new MediaController(this)); v.setOnErrorListener((m, a, b) -> { again(all, back); cant(r); return true; }); v.setOnCompletionListener(m -> v.start()); v.setVideoURI(Files.of(r.optString("id"), r.optString("type"))); v.start();
    }
    void cant(final JSONObject r) { ask(new Look.Ask(this, R.drawable.ic_dialog_alert, "Can't play this here").text("This phone is too old for this kind of " + (r.optString("kind").equals("video") ? "video" : "sound") + ". Another app might know it, or you can save it.").button("Other app", () -> { try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Files.of(r.optString("id"), r.optString("type")), r.optString("type")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); } catch (ActivityNotFoundException e) { say("No app on this phone can open it."); } }).button("Save", () -> save(r)).button("Cancel", null)); }

    // ---------- People ----------
    private View people() {
        final List<String> ids = new ArrayList<String>(); for (Iterator<?> i = core.pals.keys(); i.hasNext(); ) ids.add((String) i.next()); Collections.sort(ids, (a, b) -> { JSONObject p = core.pal(a), q = core.pal(b); int k = (q.optBoolean("asks") ? 1 : 0) - (p.optBoolean("asks") ? 1 : 0); long t = q.optLong("ts") - p.optLong("ts"); return k != 0 ? k : t > 0 ? 1 : t < 0 ? -1 : 0; });
        LinearLayout l = Look.box(this, true, Look.header(this, "You"), Look.row(this, Look.face(this, core.me, 48), Look.name(Mesh.o("zero", true), core.me.optString("name")), AT, null, () -> profile()), Look.header(this, "No-shake buddies (" + core.buddies() + " of 3)")); for (final String id : ids) if (core.pal(id).has("name") && core.pal(id).optBoolean("asks")) asks(l, id); for (final String id : ids) if (core.pal(id).has("name") && core.pal(id).has("buddy")) person(l, id);
        if (core.buddies() < 3) { ImageView plus = Look.size(Look.image(this, R.drawable.ic_menu_invite), 48, 48, 0); plus.setScaleType(ImageView.ScaleType.CENTER); plus.setColorFilter(Play.LIGHT); LinearLayout r = (LinearLayout) Look.row(this, plus, "Add a buddy", "Send them stuff without shaking", null, () -> choose(ids)); ((TextView) ((LinearLayout) r.getChildAt(1)).getChildAt(0)).setTextSize(19); l.addView(r); }
        l.addView(Look.header(this, "Friends")); if (ids.isEmpty()) l.addView(Look.pad(Look.text(this, "Nobody yet. Go shake someone's phone!", 16, Look.GREY, false), 10, 14, 10, 10));
        for (final String id : ids) if (core.pal(id).has("name") && !core.pal(id).has("buddy")) person(l, id);
        return scroll(4, l);
    }
    /** Someone who wants to be able to send you stuff. */
    private void asks(LinearLayout l, final String id) { JSONObject p = core.pal(id); l.addView(Look.row(this, Look.face(this, p, 48), Look.name(p, p.optString("name")), "Wants to send you stuff without shaking", null, () -> friend(id))); l.addView(Look.pad(Look.box(this, false, Look.size(Look.button(this, "Allow", () -> core.letIn(id, true)), 0, Look.WRAP, 1), Look.size(Look.button(this, "No", () -> core.letIn(id, false)), 0, Look.WRAP, 1)), 6, 0, 6, 6)); l.addView(Look.line(this)); }
    private void choose(List<String> ids) {
        Look.Ask a = new Look.Ask(this, R.drawable.ic_dialog_menu_generic, "Who's your buddy?"); int n = 0; for (final String id : ids) { JSONObject p = core.pal(id); if (!p.has("name") || p.has("buddy")) continue; n++; a.item(Look.face(this, p, 40), p.optString("name"), () -> core.askBuddy(id)); }
        ask(n > 0 ? a : asking("No-shake buddies").text("Shake with a friend first. Then you can pick them here, and once they say yes you can send them stuff without shaking.").button("OK", null));
    }
    private void person(LinearLayout l, final String id) {
            JSONObject p = core.pal(id); boolean here = core.mesh.linkTo(id) != null; String b = p.optString("buddy"), s = b.equals("yes") ? "Put something in, then press Send" : b.equals("asked") ? "Waiting for a yes" : "@" + (p.optString("addr").equals("shake") ? "shake!!" : p.optString("addr")) + ".apk";
            LinearLayout r = (LinearLayout) Look.row(this, Look.face(this, p, 48), Look.name(p, p.optString("name")), s, Look.image(this, here ? R.drawable.presence_online : R.drawable.presence_offline), () -> friend(id)); if (p.optString("status").length() > 0) { LinearLayout m = (LinearLayout) r.getChildAt(1); m.addView(Look.gap(Look.bubble(this, Mesh.o("text", p.optString("status"), "font", p.optString("font"), "color", p.optString("color")), 16), 0, 4, 0, 2)); } l.addView(r); l.addView(Look.line(this));
    }
    private void friend(final String id) {
        final JSONObject p = core.pal(id); if (p == null) return; final String n = p.optString("name"); if (p.optBoolean("asks")) { ask(asking(n).text(n + " wants to send you stuff without shaking.").button("Allow", () -> core.letIn(id, true)).button("No", () -> core.letIn(id, false))); return; }
        Look.Ask a = new Look.Ask(this, R.drawable.ic_dialog_menu_generic, n); if (p.has("buddy")) a.item(R.drawable.ic_menu_blocked_user, "Remove buddy", () -> core.endBuddy(id)); else a.item(R.drawable.ic_menu_invite, "Make no-shake buddy", () -> core.askBuddy(id)); if (p.optBoolean("letIn")) a.item(R.drawable.ic_menu_block, "Stop their no-shake stuff", () -> core.letIn(id, false));
        a.item(R.drawable.ic_menu_delete, "Leave " + n, () -> leave(id)); ask(a);
    }
    private void leave(final String id) { final JSONObject p = core.pal(id); if (p == null) return; final String n = p.optString("name"); ask(new Look.Ask(this, R.drawable.ic_dialog_alert, "Leave " + n + "?").text(n + " will be told that you left. You can connect again later.").button("Leave", () -> { core.leave(id, true); say("You left " + n + "."); }).button("Stay", null)); }
    private void leaving(final List<String> ids) { if (ids.size() == 1) { leave(ids.get(0)); return; } Look.Ask a = asking("Leave who?"); for (final String id : ids) a.item(Look.face(this, core.pal(id), 36), core.pal(id).optString("name"), () -> leave(id)); ask(a); }
    @Override public boolean left(String s) { if (!free()) return false; ask(asking(s).text("You're not connected any more.").button("OK", null)); return true; }

    // ---------- you, settings and the rest ----------
    private void hello() { page("Welcome to SHAKE ZERO!!", who(true), () -> finish()); }
    private void profile() { page("Profile", who(false), null); }
    private View who(final boolean first) {
        String typed = core.me.optString("name"); final EditText e = Look.edit(this, typed, "Your name", 20, false); final Bitmap f = newFace; ImageView p; if (f != null) { p = new ImageView(this); p.setImageBitmap(f); Look.size(p, 72, 72, 0); } else p = Look.face(this, core.ready() ? core.me : Mesh.o("name", "?", "hue", 1), 72);
        Button change = Look.size(Look.button(this, "Choose a picture", () -> { if (first && Mesh.name(e.getText().toString()).length() == 0) { say("Type your name first."); return; } String n = Mesh.name(e.getText().toString()); if (n.length() > 0) Core.put(core.me, "name", n); pick("image/*", FACE); }), 0, Look.WRAP, 1);
        LinearLayout l = Look.pad(Look.box(this, true, first ? Look.pad(Look.text(this, "Shake phones with a friend and your stuff lands on theirs. They can have SHAKE!! or SHAKE ZERO!!, on the same Wi-Fi.", 16, -1, false), 0, 0, 0, 12) : null, Look.text(this, "Username", 18, -1, false), e, Look.pad(Look.text(this, "Letters, numbers, . and _ only. People see it with " + AT + " after it.", 14, Look.GREY, false), 0, 0, 0, 12), Look.size(Look.box(this, false, p, Look.gap(change, 10, 0, 0, 0)), Look.FILL, Look.WRAP, 0)), 12, 12, 12, 12);
        Button ok = Look.button(this, first ? "Start shaking" : "Save", () -> { String n = Mesh.name(e.getText().toString()); if (n.length() == 0) { say("Type your name first."); return; } JSONObject m = Mesh.o("name", n); if (f != null) Core.put(m, "pic", Pics.url(f, 160, 15900)); newFace = null; core.setMe(m); go(first ? 0 : tab); }); LinearLayout low = Look.box(this, false, Look.size(ok, 0, Look.WRAP, 1)); low.setBackgroundResource(R.drawable.bottom_bar); Look.pad(low, 4, 5, 4, 1);
        return Look.box(this, true, Look.size(scroll(-1, l), Look.FILL, 0, 1), Look.size(low, Look.FILL, Look.WRAP, 0));
    }
    private void settings() {
        final boolean buzz = core.prefs.getBoolean("buzz", true); final float f = core.prefs.getFloat("force", 12); final String how = core.how(); LinearLayout l = Look.box(this, true, Look.header(this, "Connection"), Look.row(this, null, "Connect with", how.equals("wifi") ? "Wi-Fi" : how.equals("blue") ? "Bluetooth" : "Wi-Fi and Bluetooth", Look.image(this, R.drawable.ic_btn_round_more), () -> connect()), Look.line(this), Look.row(this, null, "Internet (TESTING)", core.net() ? core.number().length() == 0 ? "On. Pick your country" : "On. " + Far.showNumber(core.number()) : "Connect with friends far away", Look.image(this, R.drawable.ic_btn_round_more), () -> net()), how.equals("wifi") ? null : Look.line(this), how.equals("wifi") ? null : Look.row(this, null, "Pair a phone", New.calls(this) ? "Only for friends whose phone is older than Android 4.3" : "For friends with SHAKE ZERO!!", Look.image(this, R.drawable.ic_btn_round_more), () -> open(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)), Look.header(this, "Shaking"), Look.row(this, null, "How hard to shake", f < 12 ? "Light" : f > 12 ? "Hard" : "Normal", Look.image(this, R.drawable.ic_btn_round_more), () -> hard(f)), Look.line(this),
            Look.row(this, null, "Vibration", "Buzz when things happen", Look.check(this, buzz), () -> { core.prefs.edit().putBoolean("buzz", !buzz).commit(); settings(); }), Look.line(this), Look.row(this, null, "Buttons in games", "For when you can't shake", Look.check(this, core.prefs.getBoolean("keys", false)), () -> { core.prefs.edit().putBoolean("keys", !core.prefs.getBoolean("keys", false)).commit(); settings(); }), Look.header(this, "About"), Look.row(this, null, "Update video", "Watch it again", null, () -> startActivity(new Intent(this, Intro.class))), Look.line(this), Look.row(this, null, "Terms and conditions", "Read them again", null, () -> terms(false)), Look.line(this), Look.row(this, null, "SHAKE ZERO!!", "Version " + VERSION, null, () -> about()));
        page("Settings", scroll(-1, l), null);
    }
    private void connect() {
        final String now = core.how(); Look.Ask a = asking("Connect with"); String[][] all = {{"wifi", "Wi-Fi"}, {"blue", "Bluetooth"}, {"both", "Wi-Fi and Bluetooth"}};
        for (final String[] o : all) a.item(Look.image(this, o[0].equals(now) ? R.drawable.btn_radio_on : R.drawable.btn_radio_off), o[1], () -> { if (o[0].equals("wifi")) { core.how("wifi"); settings(); } else blue(o[0]); }); ask(a);
    }
    private View number(String n, int size) { TextView t = Look.text(this, Far.showNumber(n), size, -1, true); t.setGravity(Gravity.CENTER); return Look.gap(Look.size(t, Look.FILL, Look.WRAP, 0), 0, 8, 0, 6); }
    private View pics(JSONArray p) { LinearLayout l = Look.box(this, false); l.setGravity(Gravity.CENTER); for (int i = 0; p != null && i < p.length(); i++) l.addView(Look.gap(Look.sticker(this, p.optString(i), 72), 4, 4, 4, 4)); return Look.size(l, Look.FILL, Look.WRAP, 0); }
    private View words(String s) { return Look.size(Look.text(this, s, 16, -1, false), Look.FILL, Look.WRAP, 0); }
    private View tall(View... v) { ScrollView s = new ScrollView(this); s.addView(Look.pad(Look.box(this, true, v), 14, 8, 14, 10)); return s; }
    private void net() {
        if (!core.net()) { ask(asking("Internet (TESTING)").text("Connect with friends far away. You both switch this on, and both keep SHAKE!! open.\n\nYou get an Internet Share Number. It shows your country and time zone, and whoever has it can ask to connect, so only give it to people you know. Your things go through public relays, scrambled so only the two of you can read them. Mobile data may cost money.").button("Switch on", () -> { core.net(true); settings(); net(); }).button("Cancel", null)); return; }
        final String n = core.number(); if (n.length() == 0) { country(); return; } final EditText box = new EditText(this); box.setHint("A friend's number"); box.setSingleLine(); box.setInputType(android.text.InputType.TYPE_CLASS_PHONE); final int c = Far.countryOf(n);
        final Runnable go = () -> { String f = Far.cleanNumber(box.getText().toString()); if (f.length() == 0) { say("That number doesn't look right. It has 14 digits."); return; } if (f.startsWith(n.substring(0, 13))) { say("That's your own number."); return; } if (core.book.knows(f)) { say("You're already connected."); return; } close(); core.dial(f); calling(Mesh.o("at", "ring", "number", f)); };
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE); box.setOnEditorActionListener((v, k, e) -> { if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) go.run(); return true; }); // the keyboard covers the button
        LinearLayout two = Look.box(this, false, Look.size(Look.button(this, "Copy", () -> { ((android.text.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setText(Far.showNumber(n)); say("Copied. Only give it to people you know."); }), 0, Look.WRAP, 1), Look.size(Look.button(this, "New number", () -> { close(); core.newNumber(); settings(); net(); say("You have a new number. Your friends stay connected."); }), 0, Look.WRAP, 1));
        ask(asking("Internet (TESTING)").view(tall(words("Your Internet Share Number:"), number(n, 19), Look.size(Look.button(this, Far.countries.get(c - 1)[1] + " (" + Far.three(c) + ")", () -> { close(); country(); }), Look.FILL, Look.WRAP, 0), Look.size(two, Look.FILL, Look.WRAP, 0), Look.gap((TextView) words(core.calling != null ? "Calling " + Far.showNumber(core.calling.optString("number")) + "..." : "Or type in a friend's:"), 0, 8, 0, 2), Look.size(box, Look.FILL, Look.WRAP, 0)))
            .button("Connect", false, go)
            .button("Switch off", () -> { core.net(false); settings(); }).button("Close", null));
    }
    private void country() { Look.Ask a = asking("Your country"); for (int i = 1; i <= 200; i++) { final int c = i; a.item(null, Far.countries.get(i - 1)[1] + " (" + Far.three(i) + ")", () -> { core.country(c); if (page != null) settings(); net(); }); } ask(a); }
    private boolean free() { return over == null && (menu == null || !menu.isShowing()) && (open == null || !open.isShowing()) && page == null; }
    private String ringing; private boolean onCall;
    @Override public boolean ring(JSONObject r) {
        if (!free()) return false; final String id = ringing = r.optString("id"), n = r.optString("number"); onCall = false;
        ask(asking(r.optString("name") + " wants to connect").view(tall(n.length() > 0 ? number(n, 18) : words(""), pics(r.optJSONArray("pics")), words("Ask your friend which three stickers they see. Only say yes if they're the same as these."))).button("Yes!", () -> core.answer(id, "yes")).button("No", () -> core.answer(id, "no")).button("Block", () -> core.answer(id, "block")).firm()); return true;
    }
    @Override public void unring(String id) { if (id.equals(ringing)) { ringing = null; close(); } }
    /** How my own call is going. False when there's no room for it on the screen right now. */
    @Override public boolean calling(JSONObject c) {
        boolean mine = onCall && open != null && open.isShowing(); if (!mine && !free() && !c.optString("at").equals("ring")) return false; if (mine) close(); String at = c.optString("at"); if (at.equals("no")) { say("They said no."); return true; } onCall = true; final String id = c.optString("id"); View p = pics(c.optJSONArray("pics"));
        if (at.equals("yes")) ask(asking("Connected with " + c.optString("name") + "!").view(tall(p, words("Did your friend see the same three stickers? If not, press Not them."))).button("Yes, same", null).button("Not them", () -> core.leave(id, false)).firm());
        else ask(asking(at.equals("wait") ? "Waiting for a yes..." : "Calling...").view(tall(number(c.optString("number"), 18), p, words(at.equals("wait") ? "Your friend should see these three stickers too." : "Your friend needs SHAKE!! open, with Internet switched on. It keeps trying while SHAKE ZERO!! is open."))).button("Stop", () -> core.hang()).button("Hide", null)); return true;
    }
    /** What Bluetooth needs on this phone before it can work. */
    private void blue(String how) {
        android.bluetooth.BluetoothAdapter r = android.bluetooth.BluetoothAdapter.getDefaultAdapter(); if (r == null) { ask(asking("Bluetooth").text("This phone has no Bluetooth, so it stays on Wi-Fi.").button("OK", null)); return; }
        core.how(how); settings();
        final Runnable on = () -> { boolean off = false; try { off = !r.isEnabled(); } catch (RuntimeException ignored) {} if (off) fix("off"); else if (New.look(this).equals("ask")) fix("ask"); };
        if (New.calls(this)) { if (New.look(this).equals("ask")) ask(asking("Bluetooth").text("Android only lets apps look around with Bluetooth if Location is allowed. SHAKE ZERO!! never uses or keeps where you are.").button("OK", on)); else on.run(); }
        else ask(asking("Bluetooth").text("This phone is too old to find SHAKE!! with Bluetooth. Use Wi-Fi for that.\n\nBluetooth does work with friends who have SHAKE ZERO!! too. Pair your phones once, then pick Bluetooth on both.").button("Pair a phone", () -> open(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)).button("OK", on));
    }
    private void open(String page) { try { startActivity(new Intent(page)); } catch (RuntimeException e) { say("Open your phone's settings to do that."); } }
    private void fix(String what) {
        if (what.equals("wifi")) open(android.provider.Settings.ACTION_WIFI_SETTINGS); else if (what.equals("off")) open(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE); else if (what.equals("place")) open(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        else { boolean before = core.prefs.getBoolean("askedLook", false); core.prefs.edit().putBoolean("askedLook", true).commit(); New.askLook(this, before); }
    }
    private void hard(float now) { Look.Ask a = asking("How hard to shake"); Object[][] all = {{"Light", 8f}, {"Normal", 12f}, {"Hard", 18f}}; for (final Object[] o : all) a.item(Look.image(this, now == (Float) o[1] ? R.drawable.btn_radio_on : R.drawable.btn_radio_off), (String) o[0], () -> { core.prefs.edit().putFloat("force", (Float) o[1]).commit(); force(); settings(); }); ask(a); }
    private void help() { ask(new Look.Ask(this, R.drawable.ic_dialog_info, "Help").text("1. Both phones join the same Wi-Fi. No Wi-Fi? One phone can share its own, or pick Bluetooth in Settings.\n\n2. Both open SHAKE!! or SHAKE ZERO!!. You'll see your friend's name under Nearby.\n\n3. Put something in the envelope and shake both phones.\n\nDuals: touch a game in Duals, then shake together. Timeline: your posts go to friends when your phones are near each other. Double tap a post to upvote it.\n\nReplies need no shake. To skip shaking for a friend, open People and press Add a buddy. Once they say yes, a Send button shows up under your envelope.\n\nChains: when you keep answering each other, it all turns into one chain in Stuff. Touch it to see the whole thing.").button("OK", null)); }
    private void about() { ask(new Look.Ask(this, R.drawable.icon, "SHAKE ZERO!! " + VERSION).text("SHAKE!! for phones from 2009 and up. It sends and receives with everyone who has SHAKE!! on a phone or a Mac.\n\nButtons, icons and letters from Android 2.2 (Apache License 2.0). Videos are made with FFmpeg (LGPL 2.1, ffmpeg.org) and OpenH264 by Cisco (BSD).").button("OK", null)); }
    private void terms(final boolean first) {
        String s; try { InputStream i = getAssets().open("terms.txt"); s = Util.read(i); i.close(); } catch (IOException e) { throw new IllegalStateException(e); } Look.Ask a = asking("Terms and conditions"); ScrollView v = new ScrollView(this); v.addView(Look.pad(Look.text(this, s, 14, -1, false), 14, 8, 14, 12)); v.setLayoutParams(Look.at(Look.FILL, Look.WRAP, 0)); a.view(v);
        if (first) ask(a.button("I agree", () -> { core.prefs.edit().putInt("terms", 1).commit(); if (core.ready()) go(tab); else hello(); }).button("No, close", () -> finish()).firm()); else ask(a.button("OK", null));
    }
}
