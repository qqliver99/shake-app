package app.shake.zero;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.hardware.Camera;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.ViewConfiguration;
import java.io.*;
import java.net.*;
import java.util.*;

/** With Call and Answer, the only place that uses anything newer than Android 2.0, each time after checking the phone has it. Built against the newest Android; everything else is built against 2.0, so nothing newer can slip in. */
final class New {
    private static UUID id(int n) { return UUID.fromString("5a4b7e10-2d3c-4f61-9a0e-51a8e0a9b00" + n); }
    static final UUID SERVICE = id(2), TO = id(3), FROM = id(4), LISTEN = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"); // SHAKE!!'s own
    /** Can this phone find SHAKE!! by Bluetooth? Only Android 4.3 and up, with a new enough radio. */
    static boolean calls(Context c) { return Build.VERSION.SDK_INT >= 18 && c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE); }
    /** Since Android 6, looking around with Bluetooth needs Location: "ask" for permission, "place" if it's switched off, or "ok". */
    static String look(Context c) {
        if (Build.VERSION.SDK_INT < 23 || !calls(c)) return "ok"; if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return "ask";
        android.location.LocationManager m = (android.location.LocationManager) c.getSystemService(Context.LOCATION_SERVICE); boolean on = m != null && (Build.VERSION.SDK_INT >= 28 ? m.isLocationEnabled() : m.isProviderEnabled("gps") || m.isProviderEnabled("network")); return on ? "ok" : "place";
    }
    /** Asks for it; the app's settings page if the phone won't ask any more. */
    static void askLook(Activity a, boolean before) {
        if (before && !a.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) { a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); return; }
        a.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 8);
    }
    // ---------- the camera ----------
    /** Puts away the buttons newer phones have on the screen, and uses all of it, next to the front camera too. */
    static void whole(Activity a) { if (Build.VERSION.SDK_INT >= 28) { android.view.WindowManager.LayoutParams l = a.getWindow().getAttributes(); l.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; a.getWindow().setAttributes(l); } if (Build.VERSION.SDK_INT >= 19) a.getWindow().getDecorView().setSystemUiVisibility(0x1000 | 4 | 2 | 0x100 | 0x200 | 0x400); }
    /** True when it may use the camera already; otherwise the phone asks. */
    static boolean mayHear(Activity a) { if (Build.VERSION.SDK_INT < 23 || a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true; a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 9); return false; }
    static boolean mayShoot(Activity a) { if (Build.VERSION.SDK_INT < 23 || a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) return true; a.requestPermissions(new String[]{Manifest.permission.CAMERA}, 7); return false; }
    /** The camera on the back or the front, or the other one if the phone has just that. -1 before Android 2.3, which knows only one. */
    private static int which(boolean front) { if (Build.VERSION.SDK_INT < 9) return -1; Camera.CameraInfo i = new Camera.CameraInfo(); int all = Camera.getNumberOfCameras(); for (int n = 0; n < all; n++) { Camera.getCameraInfo(n, i); if (i.facing == (front ? Camera.CameraInfo.CAMERA_FACING_FRONT : Camera.CameraInfo.CAMERA_FACING_BACK)) return n; } return all > 0 ? 0 : -1; }
    static boolean pair() { return which(true) != which(false); }
    static Camera camera(boolean front) { int n = which(front); return n < 0 ? Camera.open() : Camera.open(n); }
    static void straight(Camera c, Activity a, boolean front) { int n = which(front); if (n < 0) return; Camera.CameraInfo i = new Camera.CameraInfo(); Camera.getCameraInfo(n, i); int r = a.getWindowManager().getDefaultDisplay().getRotation() * 90; c.setDisplayOrientation(i.facing == Camera.CameraInfo.CAMERA_FACING_FRONT ? (720 - i.orientation - r) % 360 : (i.orientation - r + 360) % 360); } // the front one is shown as a mirror
    /** How far to turn a picture, for a phone held this many degrees clockwise from standing up. */
    static int turn(int held, boolean front) { int n = which(front); if (n < 0) return (90 + held) % 360; Camera.CameraInfo i = new Camera.CameraInfo(); Camera.getCameraInfo(n, i); return (i.facing == Camera.CameraInfo.CAMERA_FACING_FRONT ? i.orientation - held + 360 : i.orientation + held) % 360; }
    // ---------- videos ----------
    static void hint(MediaRecorder r, int held, boolean front) { if (Build.VERSION.SDK_INT >= 9) r.setOrientationHint((turn(held, front) + 360) % 360); }
    static void rates(MediaRecorder r, int video, boolean aac) { if (Build.VERSION.SDK_INT < 8) return; r.setVideoEncodingBitRate(video); if (aac) { r.setAudioEncodingBitRate(64000); r.setAudioSamplingRate(44100); r.setAudioChannels(1); } }
    /** Android 3 and up: the phone's own 480p, kept small enough to send. */
    static void film(MediaRecorder r, boolean front) {
        int n = Math.max(0, which(front)), q = CamcorderProfile.hasProfile(n, CamcorderProfile.QUALITY_480P) ? CamcorderProfile.QUALITY_480P : CamcorderProfile.QUALITY_LOW; CamcorderProfile p = CamcorderProfile.get(n, q); p.fileFormat = MediaRecorder.OutputFormat.MPEG_4; p.videoCodec = MediaRecorder.VideoEncoder.H264; p.audioCodec = MediaRecorder.AudioEncoder.AAC; p.videoBitRate = Math.min(Math.max(p.videoBitRate, 400000), 2500000); p.audioSampleRate = 44100; p.audioBitRate = 96000; p.audioChannels = 1; r.setProfile(p);
    }
    static void broadcasts(Set<String> to) {
        try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) { if (!n.isUp() || n.isLoopback() || n.isPointToPoint() || n.getName().matches("(rmnet|ccmni|pdp|ppp).*")) continue; for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast().getHostAddress()); } } catch (Exception ignored) {}
    }
    static boolean menuKey(Context c) { return Build.VERSION.SDK_INT < 14 || ViewConfiguration.get(c).hasPermanentMenuKey(); }
    static Bitmap frame(String path) { return Build.VERSION.SDK_INT < 8 ? null : ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND); }
    private static int notes = 1;
    static void note(Context c, String title, String text, int tab) {
        NotificationManager n = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); Intent i = new Intent().setClassName(c, "app.shake.zero.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab", tab);
        PendingIntent p = PendingIntent.getActivity(c, tab, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)); int icon = c.getResources().getIdentifier(Build.VERSION.SDK_INT < 11 ? "stat_old" : "stat_new", "drawable", c.getPackageName());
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
