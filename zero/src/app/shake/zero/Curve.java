package app.shake.zero;

import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;

/** One-time keys on the P-256 curve, written out because Android only has them since 4.0. Points are {x, y, z} with x/z², y/z³. */
final class Curve {
    private static final BigInteger P = n("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff"), N = n("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551"),
        B = n("5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b"), THREE = BigInteger.valueOf(3);
    private static final BigInteger[] G = {n("6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296"), n("4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5"), BigInteger.ONE};
    private static BigInteger n(String hex) { return new BigInteger(hex, 16); }

    final byte[] pub; private final BigInteger secret;
    /** One at a time, always: on Android 2.0 the big numbers are native code, and two threads in it at once bring the whole app down. */
    Curve() { byte[] r = random(40); synchronized (Curve.class) { secret = new BigInteger(1, r).mod(N.subtract(BigInteger.ONE)).add(BigInteger.ONE); pub = bytes(times(G, secret)); } }

    /** One that was made before. */
    Curve(String secret, byte[] pub) { this.secret = n(secret); this.pub = pub; }
    String secret() { return secret.toString(16); }

    /** What both ends work out from their own secret and the other's public key. */
    byte[] shared(byte[] them) throws GeneralSecurityException { synchronized (Curve.class) { return meet(them); } }
    private byte[] meet(byte[] them) throws GeneralSecurityException {
        if (them.length != 65 || them[0] != 4) throw new GeneralSecurityException("key");
        byte[] a = new byte[32], b = new byte[32]; System.arraycopy(them, 1, a, 0, 32); System.arraycopy(them, 33, b, 0, 32); BigInteger x = new BigInteger(1, a), y = new BigInteger(1, b);
        if (x.compareTo(P) >= 0 || y.compareTo(P) >= 0 || !y.multiply(y).mod(P).equals(x.multiply(x).multiply(x).subtract(x.multiply(THREE)).add(B).mod(P))) throw new GeneralSecurityException("key"); // not on the curve
        byte[] both = bytes(times(new BigInteger[]{x, y, BigInteger.ONE}, secret)), out = new byte[32]; System.arraycopy(both, 1, out, 0, 32); return out;
    }
    /** Straight from the system: the random numbers Java made on old Androids could be guessed. */
    static byte[] random(int n) {
        byte[] b = new byte[n];
        try { DataInputStream i = new DataInputStream(new FileInputStream("/dev/urandom")); try { i.readFully(b); } finally { i.close(); } } catch (IOException e) { throw new IllegalStateException(e); }
        return b;
    }
    private static BigInteger[] times(BigInteger[] p, BigInteger k) {
        BigInteger[] r = null;
        for (int i = k.bitLength() - 1; i >= 0; i--) { if (r != null) r = twice(r); if (k.testBit(i)) r = r == null ? p : plus(r, p); }
        return r;
    }
    private static BigInteger[] twice(BigInteger[] p) {
        BigInteger zz = p[2].multiply(p[2]).mod(P), yy = p[1].multiply(p[1]).mod(P), b = p[0].multiply(yy).mod(P), a = p[0].subtract(zz).multiply(p[0].add(zz)).multiply(THREE).mod(P);
        BigInteger x = a.multiply(a).subtract(b.shiftLeft(3)).mod(P);
        return new BigInteger[]{x, a.multiply(b.shiftLeft(2).subtract(x)).subtract(yy.multiply(yy).shiftLeft(3)).mod(P), p[1].multiply(p[2]).shiftLeft(1).mod(P)};
    }
    private static BigInteger[] plus(BigInteger[] p, BigInteger[] q) { // q's z is 1
        BigInteger zz = p[2].multiply(p[2]).mod(P), u = q[0].multiply(zz).mod(P), s = q[1].multiply(zz).multiply(p[2]).mod(P), h = u.subtract(p[0]).mod(P), r = s.subtract(p[1]).mod(P);
        if (h.signum() == 0) { if (r.signum() == 0) return twice(p); throw new ArithmeticException(); }
        BigInteger hh = h.multiply(h).mod(P), hhh = hh.multiply(h).mod(P), v = p[0].multiply(hh).mod(P), x = r.multiply(r).subtract(hhh).subtract(v.shiftLeft(1)).mod(P);
        return new BigInteger[]{x, r.multiply(v.subtract(x)).subtract(p[1].multiply(hhh)).mod(P), p[2].multiply(h).mod(P)};
    }
    private static byte[] bytes(BigInteger[] p) {
        BigInteger i = p[2].modInverse(P), ii = i.multiply(i).mod(P); byte[] b = new byte[65]; b[0] = 4;
        side(p[0].multiply(ii).mod(P), b, 1); side(p[1].multiply(ii).multiply(i).mod(P), b, 33); return b;
    }
    private static void side(BigInteger n, byte[] to, int at) { byte[] b = n.toByteArray(); int k = Math.min(32, b.length); System.arraycopy(b, b.length - k, to, at + 32 - k, k); }
}
