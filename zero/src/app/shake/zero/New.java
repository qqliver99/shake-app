package app.shake.zero;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.ViewConfiguration;
import java.io.*;
import java.net.*;
import java.util.*;

/** The only place that uses anything newer than Android 2.0, each time after checking the phone has it. Built against the newest Android; everything else is built against 2.0, so nothing newer can slip in. */
final class New {
    static void broadcasts(Set<String> to) {
        try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) { if (!n.isUp() || n.isLoopback() || n.isPointToPoint() || n.getName().matches("(rmnet|ccmni|pdp|ppp).*")) continue; for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast().getHostAddress()); } } catch (Exception ignored) {}
    }
    static boolean menuKey(Context c) { return Build.VERSION.SDK_INT < 14 || ViewConfiguration.get(c).hasPermanentMenuKey(); }
    static Bitmap frame(String path) { return Build.VERSION.SDK_INT < 8 ? null : ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND); }
    private static int notes = 1;
    static void note(Context c, String title, String text) {
        NotificationManager n = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); Intent i = new Intent().setClassName(c, "app.shake.zero.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("stuff", true);
        PendingIntent p = PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)); int icon = c.getResources().getIdentifier(Build.VERSION.SDK_INT < 11 ? "stat_old" : "stat_new", "drawable", c.getPackageName());
        if (Build.VERSION.SDK_INT < 11) { Old.note(c, n, notes++, icon, title, text, p); return; }
        Notification.Builder b; if (Build.VERSION.SDK_INT >= 26) { n.createNotificationChannel(new NotificationChannel("stuff", "Stuff", NotificationManager.IMPORTANCE_HIGH)); b = new Notification.Builder(c, "stuff"); } else b = new Notification.Builder(c).setDefaults(Notification.DEFAULT_ALL);
        b.setSmallIcon(icon).setTicker(title).setContentTitle(title).setContentText(text).setAutoCancel(true).setContentIntent(p); n.notify(notes++, Build.VERSION.SDK_INT >= 16 ? b.build() : b.getNotification());
    }
    static void unnote(Context c) { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancelAll(); }
    /** True when it may save already; otherwise the phone asks. */
    static boolean maySave(Activity a) { if (Build.VERSION.SDK_INT < 23 || Build.VERSION.SDK_INT >= 29 || a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return true; a.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 9); return false; }
    static boolean save(Context c, File f, String type, String name) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                boolean v = type.startsWith("video/"), s = type.startsWith("audio/"); ContentValues k = new ContentValues(); k.put(MediaStore.MediaColumns.DISPLAY_NAME, name); k.put(MediaStore.MediaColumns.MIME_TYPE, type); k.put(MediaStore.MediaColumns.RELATIVE_PATH, (v ? Environment.DIRECTORY_MOVIES : s ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_PICTURES) + "/SHAKE ZERO");
                Uri u = c.getContentResolver().insert(v ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : s ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, k); if (u == null) return false; copy(new FileInputStream(f), c.getContentResolver().openOutputStream(u)); return true;
            }
            File d = new File(Environment.getExternalStorageDirectory(), "SHAKE ZERO"); d.mkdirs(); File to = new File(d, name); copy(new FileInputStream(f), new FileOutputStream(to));
            c.sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(to))); return true;
        } catch (Exception e) { return false; }
    }
    private static void copy(InputStream i, OutputStream o) throws IOException { try { byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); } finally { i.close(); o.close(); } }
}
