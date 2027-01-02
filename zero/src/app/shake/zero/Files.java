package app.shake.zero;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

/** Lends one thing you received to the video player or to another app you open it with. */
public class Files extends ContentProvider {
    static Uri of(String id, String type) { return Uri.parse("content://app.shake.zero.files/" + id + "/" + type); }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { String p = u.getPath(); return p.substring(p.indexOf('/', 1) + 1); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        String id = u.getPathSegments().get(0); if (id.equals("shot") && mode.startsWith("w") || id.matches("[0-9a-f]{16}") && mode.equals("r")) { File d = getContext().getFilesDir(); return id.equals("shot") ? ParcelFileDescriptor.open(new File(d, "shot"), ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE) : ParcelFileDescriptor.open(new File(d, "stuff/" + id), ParcelFileDescriptor.MODE_READ_ONLY); }
        throw new FileNotFoundException();
    }
    @Override public Cursor query(Uri u, String[] a, String b, String[] c, String d) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String a, String[] b) { return 0; }
    @Override public int update(Uri u, ContentValues v, String a, String[] b) { return 0; }
}
