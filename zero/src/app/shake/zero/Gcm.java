package app.shake.zero;

import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/** AES-256-GCM in one direction of one link, put together from plain AES because Android only has it since 4.4. Messages are numbered from 0. */
final class Gcm {
    private static final int[] FOLD = new int[256]; // what comes back in at the top when 8 bits fall off the bottom
    static { for (int b = 0; b < 256; b++) { int z = 0, low = b; for (int i = 0; i < 8; i++) { int out = low & 1; low >>>= 1; z >>>= 1; if (out != 0) z ^= 0xe1000000; } FOLD[b] = z; } }
    private final Cipher aes; private final int[] m = new int[1024]; private long count;

    Gcm(byte[] key) throws GeneralSecurityException {
        aes = Cipher.getInstance("AES/ECB/NoPadding"); aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        byte[] h = aes.doFinal(new byte[16]); int a = get(h, 0), b = get(h, 4), c = get(h, 8), d = get(h, 12);
        for (int i = 128; i > 0; i >>= 1) {
            m[i * 4] = a; m[i * 4 + 1] = b; m[i * 4 + 2] = c; m[i * 4 + 3] = d;
            int out = d & 1; d = d >>> 1 | c << 31; c = c >>> 1 | b << 31; b = b >>> 1 | a << 31; a >>>= 1; if (out != 0) a ^= 0xe1000000;
        }
        for (int i = 2; i < 256; i <<= 1) for (int j = 1; j < i; j++) for (int k = 0; k < 4; k++) m[(i + j) * 4 + k] = m[i * 4 + k] ^ m[j * 4 + k];
    }
    private static int get(byte[] b, int at) { return b[at] << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255; }
    private static void put(byte[] b, int at, int n) { b[at] = (byte) (n >>> 24); b[at + 1] = (byte) (n >>> 16); b[at + 2] = (byte) (n >>> 8); b[at + 3] = (byte) n; }

    /** The pad for one message: 16 bytes for its seal, then one for every byte. */
    private byte[] pad(int n) throws GeneralSecurityException { byte[] iv = new byte[12]; put(iv, 4, (int) (count >>> 32)); put(iv, 8, (int) count); count++; return pad(iv, n); }
    private byte[] pad(byte[] iv, int n) throws GeneralSecurityException { byte[] p = new byte[16 + (n + 15) / 16 * 16]; for (int i = 0, k = 1; i < p.length; i += 16, k++) { System.arraycopy(iv, 0, p, i, 12); put(p, i + 12, k); } return aes.doFinal(p); }
    /** One message with a number of its own, as browsers do it: the data, encrypted, and then the seal. */
    byte[] seal(byte[] iv, byte[] b) throws GeneralSecurityException { byte[] p = pad(iv, b.length), o = new byte[b.length + 16]; for (int i = 0; i < b.length; i++) o[i] = (byte) (b[i] ^ p[16 + i]); System.arraycopy(seal(o, b.length, p), 0, o, b.length, 16); return o; }
    byte[] unseal(byte[] iv, byte[] f) throws GeneralSecurityException { int n = f.length - 16; return check(f, n, pad(iv, n)); }
    private byte[] seal(byte[] b, int n, byte[] pad) {
        int z0 = 0, z1 = 0, z2 = 0, z3 = 0; final int[] m = this.m, fold = FOLD; byte[] x = new byte[16];
        for (int at = 0; at < n + 16; at += 16) { // the last round is the length
            boolean last = at >= (n + 15) / 16 * 16;
            if (last) { for (int i = 0; i < 12; i++) x[i] = 0; x[11] = (byte) (n >>> 29); put(x, 12, n << 3); } else { int k = Math.min(16, n - at); System.arraycopy(b, at, x, 0, k); for (int i = k; i < 16; i++) x[i] = 0; }
            z0 ^= get(x, 0); z1 ^= get(x, 4); z2 ^= get(x, 8); z3 ^= get(x, 12);
            int y0 = z0, y1 = z1, y2 = z2, y3 = z3; z0 = z1 = z2 = z3 = 0;
            for (int i = 0; i < 16; i++) {
                int w = i < 4 ? y3 : i < 8 ? y2 : i < 12 ? y1 : y0, t = (w >>> (i & 3) * 8 & 255) << 2, f = fold[z3 & 255];
                z3 = z3 >>> 8 | z2 << 24; z2 = z2 >>> 8 | z1 << 24; z1 = z1 >>> 8 | z0 << 24; z0 = z0 >>> 8 ^ f;
                z0 ^= m[t]; z1 ^= m[t + 1]; z2 ^= m[t + 2]; z3 ^= m[t + 3];
            }
            if (last) break;
        }
        byte[] s = new byte[16]; put(s, 0, z0); put(s, 4, z1); put(s, 8, z2); put(s, 12, z3); for (int i = 0; i < 16; i++) s[i] ^= pad[i]; return s;
    }
    /** A whole frame: 4 bytes of length, what kind it is and the data, encrypted, and the seal. */
    byte[] lock(int type, byte[] data, int from, int n) throws GeneralSecurityException {
        byte[] p = pad(n + 1), body = new byte[n + 1], out = new byte[4 + n + 17]; body[0] = (byte) (type ^ p[16]); for (int i = 0; i < n; i++) body[i + 1] = (byte) (data[from + i] ^ p[17 + i]);
        put(out, 0, n + 17); System.arraycopy(body, 0, out, 4, n + 1); System.arraycopy(seal(body, n + 1, p), 0, out, 5 + n, 16); return out;
    }
    /** The kind and the data again. Anything changed on the way is refused. */
    byte[] open(byte[] f) throws GeneralSecurityException {
        int n = f.length - 16; if (n < 1) throw new GeneralSecurityException("short"); return check(f, n, pad(n));
    }
    private byte[] check(byte[] f, int n, byte[] p) throws GeneralSecurityException {
        byte[] s = seal(f, n, p); int bad = 0; for (int i = 0; i < 16; i++) bad |= s[i] ^ f[n + i];
        if (bad != 0) throw new GeneralSecurityException("seal"); byte[] out = new byte[n]; for (int i = 0; i < n; i++) out[i] = (byte) (f[i] ^ p[16 + i]); return out;
    }
}
