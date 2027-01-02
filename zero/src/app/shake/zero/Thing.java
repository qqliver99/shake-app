package app.shake.zero;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;

/** One thing in the envelope, or on its way. */
class Thing {
    static final List<String> STICKERS = Arrays.asList("hi", "haha", "love", "sad", "angry", "cool", "sleepy", "wow", "party", "nice", "nope", "brb", "silly", "sick", "woohoo", "freezing", "sob", "smirk");
    String kind, text, font, color, size, type, thumb, cap, x, to, toName, of; JSONObject re; File file;
    Thing(String kind, String text) { this.kind = kind; this.text = text; }
    JSONObject item() { return Mesh.o("kind", kind, "text", text, "font", font, "color", color, "size", size, "re", re, "type", type, "thumb", thumb, "cap", cap); }
    JSONObject keep() { JSONObject o = item(); return Mesh.o("item", o, "x", x, "of", of, "file", file == null ? null : file.getPath()); }
    static Thing kept(JSONObject o) { JSONObject i = o.optJSONObject("item"); Thing t = new Thing(i.optString("kind"), str(i, "text")); t.font = str(i, "font"); t.color = str(i, "color"); t.size = str(i, "size"); t.type = str(i, "type"); t.thumb = str(i, "thumb"); t.cap = str(i, "cap"); t.re = i.optJSONObject("re"); t.x = str(o, "x"); t.of = str(o, "of"); String f = str(o, "file"); t.file = f == null ? null : new File(f); return t; }
    static String str(JSONObject o, String k) { return o.has(k) && !o.isNull(k) ? o.optString(k) : null; }
    /** Only what we know how to show gets in. */
    static JSONObject clean(JSONObject i) {
        String kind = i.optString("kind"), text = i.optString("text"), type = i.optString("type");
        if (kind.equals("text")) { text = Util.cut(text, 600); return text.length() == 0 ? null : Mesh.o("kind", kind, "text", text); }
        if (kind.matches("status|sticker")) {
            if (kind.equals("sticker") ? !STICKERS.contains(text) : (text = Util.cut(text, 30)).length() == 0) return null; JSONObject r = i.optJSONObject("re"), re = null;
            if (r != null) { String k = r.optString("kind"); if (k.equals("sticker") ? STICKERS.contains(r.optString("text")) : k.matches("text|status|photo|video|audio")) re = Mesh.o("kind", k, "text", Util.cut(r.optString("text"), 80), "thumb", thumb(r, 9000)); }
            return kind.equals("sticker") ? Mesh.o("kind", kind, "text", text, "re", re) : Mesh.o("kind", kind, "text", text, "font", Mesh.font(i.optString("font")), "color", Mesh.color(i.optString("color")), "size", i.optString("size").matches("s|l") ? i.optString("size") : null, "re", re);
        }
        if (!(kind.equals("photo") && type.matches("image/(jpeg|png|webp|gif)") || kind.equals("video") && type.matches("video/[\\w.+-]+") || kind.equals("audio") && type.matches("audio/[\\w.+-]+"))) return null;
        String cap = Util.cut(i.optString("cap"), 150); return Mesh.o("kind", kind, "file", i.optString("file"), "type", type, "thumb", thumb(i, 24000), "cap", cap.length() == 0 ? null : cap);
    }
    private static String thumb(JSONObject o, int most) { String t = Mesh.jpeg(o.optString("thumb"), most); return t.length() == 0 ? null : t; }
}
