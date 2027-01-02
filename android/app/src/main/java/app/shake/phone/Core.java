package app.shake.phone;

import android.Manifest;
import android.app.*;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.*;
import com.google.android.gms.nearby.connection.Payload;
import java.io.*;
import java.util.*;
import org.json.JSONException;
import org.json.JSONObject;

/** The running app: the page and the radio. It can outlive the screen, so no-shake buddies still get through (see Stay). Main thread only. */
class Core {
    private static final String HOST = "shake.localhost", HOME = "https://" + HOST + "/";
    private static Core one;
    static Core get(Context c) { if (one == null) one = new Core(c.getApplicationContext()); return one; }
    static Core running() { return one; }

    private final Context app; private final Handler main = new Handler(Looper.getMainLooper());
    private final Radio radio; private final Lan lan; private final File out, in;
    boolean dancing;
    private MutableContextWrapper holder; WebView web; private MainActivity screen;
    private boolean wanted, keep, askedBluetooth, askedNotify, askedNearby; private int notes = 10; private String openAt;

    private Core(Context c) {
        app = c; out = fresh("out"); in = fresh("in"); radio = new Radio(app, in, this::heard); lan = new Lan(app, in, this::heard);
        channels(); page();
    }
    private void channels() { // doing this again only changes the names
        if (Build.VERSION.SDK_INT < 26) return; NotificationManager n = app.getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel("stuff", say(app, "Stuff from buddies"), NotificationManager.IMPORTANCE_HIGH));
        n.createNotificationChannel(new NotificationChannel("timeline", say(app, "Timeline"), NotificationManager.IMPORTANCE_DEFAULT));
        n.createNotificationChannel(new NotificationChannel("people", say(app, "People"), NotificationManager.IMPORTANCE_HIGH));
        n.createNotificationChannel(new NotificationChannel("stay", say(app, "Ready for buddies"), NotificationManager.IMPORTANCE_MIN));
    }
    /** The sentence in the language picked in Settings. The page sends these words; until then it's English. */
    static String say(Context c, String s) { return c.getSharedPreferences("words", 0).getString(s, s); }
    private void page() {
        holder = new MutableContextWrapper(screen != null ? screen : app);
        web = new WebView(holder); web.setBackgroundColor(0xFFFFD400);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new Files()); web.setWebChromeClient(new Chrome());
        web.loadUrl(HOME);
    }
    private void crashed() { // Android stopped the page (usually low memory): start it again
        WebView old = web; web = null; wanted = false; radio.stop(); lan.stop();
        if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
        old.destroy();
        main.postDelayed(() -> { if (one != this) return; page(); if (screen != null) screen.show(web); }, 1000);
    }
    private File fresh(String name) {
        File d = new File(app.getCacheDir(), name); d.mkdirs();
        File[] old = d.listFiles(); if (old != null) for (File f : old) f.delete();
        return d;
    }

    // ---------- the screen comes and goes ----------
    void attach(MainActivity a) { screen = a; if (web == null) return; holder.setBaseContext(a); if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web); a.show(web); }
    void detach(MainActivity a) {
        if (screen != a) return; screen = null;
        if (web != null) { if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web); holder.setBaseContext(app); }
        if (!keep) end();
    }
    private void end() { main.removeCallbacksAndMessages(null); radio.stop(); lan.stop(); if (web != null) web.destroy(); web = null; if (one == this) one = null; }
    private void sleep() { if (!keep) { radio.stop(); lan.stop(); } }
    private final Runnable sleep = this::sleep;
    void shown(boolean yes) {
        main.removeCallbacks(sleep); tell("shown", yes); radio.quiet(!yes);
        if (yes) seen();
        if (yes) { if (screen != null && !screen.asking()) askedLocation = askedNearby = false; if (wanted) permit(true); } // asks again each time the app is opened
        else if (!keep) main.postDelayed(sleep, 60000); // picking a photo also leaves the screen, so links stay up for a minute
    }
    private volatile int low;
    void low(int px) { if (px == low) return; low = px; tell("inset", px); }
    private boolean askedLocation; private final Set<String> extra = new TreeSet<>();
    private void heard(Object... what) {
        if ("permission".equals(what[0])) { // the phone wants one more permission than expected: ask for exactly that one
            String p = (String) what[1]; if (has(p)) return;
            if (extra.add(p)) askedNearby = false;
            permit(true); return;
        }
        if (!"location".equals(what[0])) { tell(what); return; }
        if (screen == null || screen.asking()) return;
        if (askedLocation) tell("state", false, "Location is off. Tap to turn it on", "location");
        else { askedLocation = true; screen.askLocation(); }
    }
    boolean ready() { return wanted && web != null; }
    void open(String tab) { openAt = tab; if (wanted) { tell("open", tab); openAt = null; } }

    /** Calls window.fromNative(...) with safely quoted values. */
    void tell(Object... args) {
        StringBuilder js = new StringBuilder("window.fromNative&&fromNative(");
        for (int i = 0; i < args.length; i++) { if (i > 0) js.append(','); js.append(args[i] instanceof String ? JSONObject.quote((String) args[i]).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") : String.valueOf(args[i])); }
        main.post(() -> { if (web != null) web.evaluateJavascript(js.append(')').toString(), null); });
    }

    // ---------- the page may call these ----------
    private class Bridge {
        @JavascriptInterface public void start() { main.post(() -> { wanted = true; if (screen == null) tell("shown", false); permit(true); if (openAt != null) open(openAt); }); }
        @JavascriptInterface public void sendBytes(String ep, String text) { main.post(() -> { if (ep.startsWith(Lan.MARK)) lan.send(ep, text); else radio.send(ep, text); }); }
        @JavascriptInterface public boolean writeFile(String id, String base64) {
            try (OutputStream o = new FileOutputStream(safe(out, id), true)) { o.write(Base64.decode(base64, Base64.DEFAULT)); return true; } catch (Exception e) { return false; }
        }
        @JavascriptInterface public String sendFile(String ep, String id) {
            try { if (ep.startsWith(Lan.MARK)) return lan.sendFile(ep, safe(out, id)); Payload p = Payload.fromFile(safe(out, id)); main.post(() -> radio.sendFile(ep, p)); return String.valueOf(p.getId()); } catch (Exception e) { return "0"; }
        }
        @JavascriptInterface public void allowFiles(String ep, boolean yes) { main.post(() -> { if (ep.startsWith(Lan.MARK)) lan.allow(ep, yes); else radio.allow(ep, yes); }); }
        @JavascriptInterface public void dropFile(String id) { safe(out, id).delete(); }
        @JavascriptInterface public void dropIncoming(String id) { safe(in, id).delete(); }
        @JavascriptInterface public boolean saveFile(String id, String type, String name) { return save(safe(out, id), type, name); }
        @JavascriptInterface public void fullscreen(boolean yes) { main.post(() -> { if (screen != null) screen.fullscreen(yes); }); }
        /** Height of the phone's own bottom bar, in page pixels. */
        @JavascriptInterface public void dance(boolean yes) { main.post(() -> { dancing = yes; if (screen != null) screen.dance(yes); }); }
        @JavascriptInterface public void words(String json) {
            SharedPreferences.Editor e = app.getSharedPreferences("words", 0).edit().clear();
            try { JSONObject o = new JSONObject(json); for (Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); e.putString(k, o.getString(k)); } } catch (JSONException x) { return; }
            e.commit(); main.post(Core.this::channels);
        }
        @JavascriptInterface public int inset() { return low; }
        @JavascriptInterface public void locate() { main.post(() -> { if (screen != null && !screen.asking()) { askedLocation = true; screen.askLocation(); } }); }
        @JavascriptInterface public void allow() { main.post(() -> { if (screen != null) screen.insist(missing()); }); }
        @JavascriptInterface public void leave() { main.post(() -> { if (screen != null) screen.moveTaskToBack(true); }); }
        /** Stay reachable with the app closed; seek: also look for phones, because something is waiting to go out. */
        @JavascriptInterface public void keep(boolean yes, boolean seek) { main.post(() -> stay(yes, seek)); }
        /** more, as JSON: who (their id), face and image (pictures as data: URLs), item (what Reply and React answer) and those two words. */
        @JavascriptInterface public void notify(String title, String text, String tab, String more) { // not on the main thread, so pictures are opened here
            JSONObject m; try { m = new JSONObject(more); } catch (JSONException e) { m = new JSONObject(); }
            Notification.Builder b = build(title, text, tab, m, picture(m.optString("face")), picture(m.optString("image"))); main.post(() -> note(b, tab));
        }
        @JavascriptInterface public boolean alertsOn() { NotificationManager n = app.getSystemService(NotificationManager.class); return n.areNotificationsEnabled(); }
        /** The phone's own page for SHAKE!! notifications. */
        @JavascriptInterface public void alerts() { main.post(() -> { if (screen == null) return;
            Intent i = Build.VERSION.SDK_INT >= 26 ? new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app.getPackageName()) : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.getPackageName(), null));
            try { screen.startActivity(i); } catch (ActivityNotFoundException ignored) {} }); }
    }
    private void stay(boolean yes, boolean seek) {
        keep = yes; radio.seek(seek);
        if (!yes) { app.stopService(new Intent(app, Stay.class)); return; }
        askNotify();
        if (screen != null && missing().isEmpty()) try { if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(new Intent(app, Stay.class)); else app.startService(new Intent(app, Stay.class)); } catch (RuntimeException e) { Log.w("shake", "stay", e); }
    }
    /** Android shows this at most twice ever, and never again after a no. */
    private void askNotify() { if (Build.VERSION.SDK_INT >= 33 && screen != null && !askedNotify && !has(Manifest.permission.POST_NOTIFICATIONS)) { askedNotify = true; screen.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, MainActivity.NOTIFY); } }
    static Notification.Builder card(Context c, String channel, String tab) {
        return (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, channel) : new Notification.Builder(c)).setSmallIcon(R.drawable.envelope).setColor(0xFFE5133F).setContentIntent(opens(c, tab));
    }
    private static PendingIntent opens(Context c, String what) { return PendingIntent.getActivity(c, what.hashCode(), new Intent(c, MainActivity.class).putExtra("tab", what), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }
    private static Bitmap picture(String url) {
        if (!url.startsWith("data:image/") || url.length() > 900000) return null;
        try { byte[] b = Base64.decode(url.substring(url.indexOf(',') + 1), Base64.DEFAULT); return BitmapFactory.decodeByteArray(b, 0, b.length); } catch (RuntimeException e) { return null; }
    }
    /** Who it's from with their picture, what it says or looks like, and ways to answer. */
    private Notification.Builder build(String title, String text, String tab, JSONObject m, Bitmap face, Bitmap image) {
        Notification.Builder b = card(app, tab, tab).setContentTitle(title).setContentText(text).setAutoCancel(true).setShowWhen(true).setGroup(tab).setCategory("timeline".equals(tab) ? Notification.CATEGORY_SOCIAL : Notification.CATEGORY_MESSAGE);
        if (face != null) b.setLargeIcon(face);
        if (image != null) b.setStyle(new Notification.BigPictureStyle().bigPicture(image).setSummaryText(text)); else b.setStyle(new Notification.BigTextStyle().bigText(text));
        String item = m.optString("item"); if (item.matches("[0-9a-f]{16}")) for (String way : new String[]{"reply", "react"}) { String word = m.optString(way); if (!word.isEmpty()) b.addAction(new Notification.Action.Builder(Icon.createWithResource(app, R.drawable.envelope), word, opens(app, way + ":" + item)).build()); }
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL); else b.setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN);
        return b;
    }
    private void note(Notification.Builder b, String tab) {
        NotificationManager n = app.getSystemService(NotificationManager.class); n.notify(++notes, b.build());
        Notification.Builder all = card(app, tab, tab).setGroup(tab).setGroupSummary(true).setAutoCancel(true); // the heading when there are several
        if (Build.VERSION.SDK_INT >= 26) all.setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN); n.notify("stuff".equals(tab) ? 2 : "timeline".equals(tab) ? 3 : 4, all.build());
    }
    /** SHAKE!! is open now, so they've done their job. Number 1 is the one that says it's listening. */
    private void seen() { NotificationManager n = app.getSystemService(NotificationManager.class); for (android.service.notification.StatusBarNotification s : n.getActiveNotifications()) if (s.getId() != 1) n.cancel(s.getId()); }
    private static File safe(File dir, String id) { return new File(dir, id.replaceAll("[^0-9a-zA-Z-]", "_")); }

    private boolean save(File f, String type, String name) {
        try {
            boolean video = type.startsWith("video/"), audio = type.startsWith("audio/");
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name + (ext == null ? "" : "." + ext)); v.put(MediaStore.MediaColumns.MIME_TYPE, type);
            if (Build.VERSION.SDK_INT >= 29) v.put(MediaStore.MediaColumns.RELATIVE_PATH, (video ? Environment.DIRECTORY_MOVIES : audio ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_PICTURES) + "/SHAKE");
            else if (!has(Manifest.permission.WRITE_EXTERNAL_STORAGE)) { main.post(() -> { if (screen != null) screen.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 5); }); return false; }
            Uri u = app.getContentResolver().insert(video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : audio ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return false;
            try (InputStream i = new FileInputStream(f); OutputStream o = app.getContentResolver().openOutputStream(u)) { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); }
            return true;
        } catch (Exception e) { Log.w("shake", "save", e); return false; } finally { f.delete(); }
    }

    // ---------- the page itself, from inside the app; the web is never loaded ----------
    private class Files extends WebViewClient {
        private final Map<String, String> types = Map.of("html", "text/html", "js", "text/javascript", "css", "text/css", "png", "image/png", "webp", "image/webp", "mp3", "audio/mpeg", "woff2", "font/woff2", "webmanifest", "application/manifest+json");
        @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return !HOST.equals(r.getUrl().getHost()); }
        @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
            Uri u = r.getUrl(); String path = u.getPath() == null || u.getPath().equals("/") ? "index.html" : u.getPath().substring(1);
            Map<String, String> h = new HashMap<>(); h.put("Cache-Control", "no-store"); h.put("X-Content-Type-Options", "nosniff");
            h.put("Content-Security-Policy", "default-src 'self'; img-src 'self' blob: data:; media-src 'self' blob:; style-src 'self' 'unsafe-inline'; connect-src 'self' blob: data: wss:");
            if (HOST.equals(u.getHost())) try {
                if (path.startsWith("in/")) return new WebResourceResponse("application/octet-stream", null, 200, "OK", h, new FileInputStream(safe(in, path.substring(3))));
                String type = types.get(path.substring(path.lastIndexOf('.') + 1));
                if (type != null) return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null, 200, "OK", h, app.getAssets().open(path));
            } catch (IOException ignored) {}
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", h, new ByteArrayInputStream(new byte[0]));
        }
        @Override public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) { crashed(); return true; }
    }
    private class Chrome extends WebChromeClient {
        @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (screen == null) return false;
            List<String> types = new ArrayList<>();
            for (String a : p.getAcceptTypes()) for (String t : a.split(",")) if (!t.trim().isEmpty()) types.add(t.trim());
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(types.size() == 1 ? types.get(0) : "*/*");
            if (types.size() > 1) pick.putExtra(Intent.EXTRA_MIME_TYPES, types.toArray(new String[0]));
            return screen.pick(pick, cb);
        }
        @Override public void onPermissionRequest(PermissionRequest r) { if (screen == null || !HOST.equals(r.getOrigin().getHost())) r.deny(); else screen.media(r); }
    }

    // ---------- permissions ----------
    boolean has(String p) { return app.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    void retry() { main.postDelayed(() -> { askedNearby = false; if (wanted) permit(true); }, 1500); }
    List<String> missing() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) need.addAll(List.of(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT));
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        else need.addAll(List.of(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION));
        need.addAll(extra); if (extra.contains(Manifest.permission.ACCESS_FINE_LOCATION)) need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        need = new ArrayList<>(new LinkedHashSet<>(need)); need.removeIf(this::has); return need;
    }
    void permit(boolean ask) {
        List<String> need = missing();
        if (!need.isEmpty()) {
            if (ask && screen != null && !askedNearby) { askedNearby = true; screen.requestPermissions(need.toArray(new String[0]), MainActivity.NEARBY); }
            else tell("state", false, "", "allow");
            return;
        }
        BluetoothAdapter a = app.getSystemService(BluetoothManager.class).getAdapter();
        if (screen != null && a != null && !a.isEnabled() && !askedBluetooth) { askedBluetooth = true; try { screen.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); } catch (SecurityException | ActivityNotFoundException ignored) {} }
        radio.start(); lan.start(); if (a == null || a.isEnabled()) askNotify(); if (keep) stay(true, radio.seeking());
    }
}
