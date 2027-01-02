package app.shake.zero;

import android.app.*;
import android.content.Context;

/** What newer Androids have taken away. */
final class Old {
    static void note(Context c, NotificationManager m, int id, int icon, String title, String text, PendingIntent p) { Notification n = new Notification(icon, title, System.currentTimeMillis()); n.setLatestEventInfo(c, title, text, p); n.flags |= Notification.FLAG_AUTO_CANCEL; n.defaults = Notification.DEFAULT_ALL; m.notify(id, n); }
}
