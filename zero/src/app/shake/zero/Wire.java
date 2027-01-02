package app.shake.zero;

import java.io.*;

/** What a link runs over: Wi-Fi, or one of two kinds of Bluetooth. */
interface Wire {
    InputStream in() throws IOException; OutputStream out() throws IOException; void timeout(int ms) throws IOException; void close(); boolean slow();
    /** Runs the link until it ends. True when that person turned out to be linked already, some other way. */
    interface Door { boolean meet(Wire w); }
}
