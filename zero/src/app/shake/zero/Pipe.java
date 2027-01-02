package app.shake.zero;

import java.io.*;
import java.net.SocketTimeoutException;
import java.util.*;
import java.util.concurrent.*;

/** Turns small Bluetooth packets into a stream, the way SHAKE!! does (its Blue.java, and mac/app/blue.js). Streams are used from Lan's threads, the rest from the main one.
 *  Packets: 1 number bytes... = data; 2 number = got everything up to that one; 3 size = hello, and how big a packet may be; 4 = bye. */
abstract class Pipe implements Wire {
    volatile int size = 20; volatile boolean shut; final LinkedList<byte[]> going = new LinkedList<byte[]>(); private final BlockingQueue<byte[]> came = new LinkedBlockingQueue<byte[]>(); private volatile int patience = 15000; private int heard, said;
    abstract void soon(); abstract void bye(); // pump on the main thread; say goodbye and let go
    /** A data packet came in. False if one went missing: then it links and sends again. */
    boolean data(byte[] b) { if (b.length < 2 || (b[1] & 255) != heard) { close(); return false; } heard = heard + 1 & 255; byte[] k = new byte[b.length - 2]; System.arraycopy(b, 2, k, 0, k.length); if (k.length > 0) came.add(k); return true; }
    int heard() { return heard; } int said() { return said; }
    byte[] next() { byte[] b; synchronized (going) { if (going.isEmpty()) return null; b = going.removeFirst(); going.notifyAll(); } byte[] k = new byte[b.length + 2]; k[0] = 1; k[1] = (byte) said; said = said + 1 & 255; System.arraycopy(b, 0, k, 2, b.length); return k; }
    public boolean slow() { return true; }
    public void timeout(int ms) { patience = Math.max(12000, ms); }
    public void close() { synchronized (going) { if (shut) return; shut = true; going.clear(); going.notifyAll(); } came.add(new byte[0]); bye(); }
    public InputStream in() { return new InputStream() {
        private byte[] now = new byte[0]; private int at;
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
        @Override public int available() { return now.length - at; }
        @Override public int read(byte[] b, int off, int n) throws IOException {
            if (n == 0) return 0;
            while (at == now.length) { if (shut && came.isEmpty()) return -1; try { byte[] x = came.poll(patience, TimeUnit.MILLISECONDS); if (x == null) throw new SocketTimeoutException(); now = x; at = 0; if (x.length == 0) return -1; } catch (InterruptedException e) { throw new InterruptedIOException(); } }
            int k = Math.min(n, now.length - at); System.arraycopy(now, at, b, off, k); at += k; return k;
        }
    }; }
    public OutputStream out() { return new OutputStream() {
        @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }
        @Override public void write(byte[] b, int off, int n) throws IOException {
            while (n > 0) {
                int k = Math.min(n, size - 2); byte[] x = new byte[k]; System.arraycopy(b, off, x, 0, k);
                synchronized (going) { while (going.size() >= 24 && !shut) try { going.wait(); } catch (InterruptedException e) { throw new InterruptedIOException(); } if (shut) throw new IOException("shut"); going.add(x); }
                off += k; n -= k; soon();
            }
        }
    }; }
}
