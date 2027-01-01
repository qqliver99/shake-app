package app.shake.phone;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

/** Keeps SHAKE!! reachable for no-shake buddies while it isn't open. Only runs for people who use them. */
public class Stay extends Service {
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        Notification n = Core.card(this, "stay", "shake").setContentTitle(Core.say(this, "Ready for no-shake buddies")).setContentText(Core.say(this, "Friends close by can send you stuff")).setOngoing(true).build();
        try { Core.get(this); if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE); else startForeground(1, n); }
        catch (RuntimeException e) { Log.w("shake", "stay", e); stopSelf(); return START_NOT_STICKY; }
        return START_STICKY;
    }
}
