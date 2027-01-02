package app.shake.zero;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** When two people keep answering each other, all of it stays together on one line in Stuff. public/chain.js in SHAKE!! does the same: a card is the first thing that came in, and links holds what was said after it. */
class Chain {
    private static final int MOST = 300;
    private static JSONObject link(JSONObject l) { return Mesh.o("id", Thing.str(l, "id"), "mine", l.optBoolean("mine") ? true : null, "kind", l.optString("kind"), "text", l.optString("text"), "font", Thing.str(l, "font"), "color", Thing.str(l, "color"), "size", Thing.str(l, "size"), "ts", l.optLong("ts")); }
    static List<JSONObject> links(JSONObject r) {
        List<JSONObject> l = new ArrayList<JSONObject>(); JSONArray a = r.optJSONArray("links"); if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optJSONObject(i));
        else if (r.has("said")) { JSONObject s = link(r.optJSONObject("said")); Core.put(s, "mine", true); l.add(s); } return l; // said: the one answer that older versions kept
    }
    /** From the very first thing to the newest. What a card answers was mine, and only a little of it travelled along. */
    static List<JSONObject> history(JSONObject r) {
        List<JSONObject> l = new ArrayList<JSONObject>(); JSONObject re = r.optJSONObject("re"); if (re != null) l.add(Mesh.o("mine", true, "kind", re.optString("kind"), "text", re.optString("text"), "thumb", Thing.str(re, "thumb"))); l.add(r); l.addAll(links(r)); return l;
    }
    /** One thing and an answer is just a reply. Once that gets answered too, it's a chain. */
    static boolean is(JSONObject r) { return (r.has("re") ? 1 : 0) + 1 + links(r).size() > 2; }
    static boolean holds(JSONObject r, String id) { if (id.equals(r.optString("id"))) return true; for (JSONObject l : links(r)) if (id.equals(l.optString("id"))) return true; return false; }
    /** Where something new belongs: with the thing it answers, or with an earlier answer to the same thing. */
    static JSONObject cardFor(List<JSONObject> all, String from, JSONObject n) {
        String of = Thing.str(n, "of"); if (of == null || !n.optString("kind").matches("status|sticker")) return null;
        for (JSONObject r : all) { if (!from.equals(r.optJSONObject("from").optString("id"))) continue; if (of.equals(r.optString("of"))) return r; for (JSONObject l : links(r)) if (l.optBoolean("mine") && of.equals(l.optString("id"))) return r; } return null;
    }
    static void grow(JSONObject r, JSONObject n) {
        List<JSONObject> l = links(r); l.add(link(n)); JSONArray a = new JSONArray(); for (int i = Math.max(0, l.size() - MOST); i < l.size(); i++) a.put(l.get(i)); Core.put(r, "links", a); r.remove("said"); Core.put(r, "ts", n.optLong("ts"));
    }
    /** What you answer: the newest thing they said. */
    static JSONObject newest(JSONObject r) {
        List<JSONObject> l = links(r); for (int i = l.size() - 1; i >= 0; i--) if (!l.get(i).optBoolean("mine")) try { JSONObject m = new JSONObject(l.get(i).toString()); m.put("from", r.optJSONObject("from")); return m; } catch (JSONException e) { return r; } return r;
    }
}
