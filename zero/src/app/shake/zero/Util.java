package app.shake.zero;

import java.io.*;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Small things Android 2.0 doesn't come with. */
final class Util {
    private static final String A64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    static byte[] bytes(String s) { try { return s.getBytes("UTF-8"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); } }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append("0123456789abcdef".charAt(x >> 4 & 15)).append("0123456789abcdef".charAt(x & 15)); return s.toString(); }
    static String sha(String s) { try { return hex(MessageDigest.getInstance("SHA-256").digest(bytes(s))); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    static String mac(String secret, String s) { try { Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(bytes(secret), "HmacSHA256")); return hex(m.doFinal(bytes(s))); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    static String to64(byte[] b) {
        StringBuilder s = new StringBuilder((b.length + 2) / 3 * 4);
        for (int i = 0; i < b.length; i += 3) { int n = (b[i] & 255) << 16 | (i + 1 < b.length ? (b[i + 1] & 255) << 8 : 0) | (i + 2 < b.length ? b[i + 2] & 255 : 0); s.append(A64.charAt(n >> 18)).append(A64.charAt(n >> 12 & 63)).append(i + 1 < b.length ? A64.charAt(n >> 6 & 63) : '=').append(i + 2 < b.length ? A64.charAt(n & 63) : '='); }
        return s.toString();
    }
    static byte[] from64(String s) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(s.length() * 3 / 4); int n = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) { int v = A64.indexOf(s.charAt(i)); if (v < 0) continue; n = n << 6 | v; bits += 6; if (bits >= 8) { bits -= 8; o.write(n >> bits & 255); } }
        return o.toByteArray();
    }
    /** At most so many characters, without cutting an emoji in half. */
    static String cut(String s, int most) { s = s == null ? "" : s.trim(); return s.codePointCount(0, s.length()) <= most ? s : s.substring(0, s.offsetByCodePoints(0, most)); }
    static String read(File f) { try { InputStream i = new FileInputStream(f); try { return read(i); } finally { i.close(); } } catch (IOException e) { return null; } }
    static String read(InputStream i) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(i, o, Long.MAX_VALUE); return new String(o.toByteArray(), "UTF-8"); }
    static boolean copy(InputStream i, OutputStream o, long most) throws IOException { byte[] b = new byte[16384]; int n; long all = 0; while ((n = i.read(b)) > 0) { if ((all += n) > most) return false; o.write(b, 0, n); } return true; }
    /** Written next to the old one and then swapped, so a flat battery never leaves half a file. */
    static boolean write(File f, String s) { File t = new File(f.getPath() + ".new"); try { OutputStream o = new FileOutputStream(t); try { o.write(bytes(s)); } finally { o.close(); } return t.renameTo(f); } catch (IOException e) { return false; } }
}
