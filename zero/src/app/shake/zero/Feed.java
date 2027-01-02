package app.shake.zero;

import android.os.Handler;
import java.io.File;
import java.util.*;
import org.json.*;

/** The Timeline. Everyone keeps their own posts, and friends copy them when their phones are close. The phone that made a post keeps the real count of votes, stickers, likes and comments. The same words as public/feed.js. Main thread only. */
class Feed {
    static final int MAX = 20, KEEP = 100, SHOW = 30; static final String ID = "[0-9a-f]{16}"; // comments kept on the poster's phone, and how many travel
    private final Core core; private final File dir; private final Handler main = new Handler(); private final Map<String, JSONObject> posts = new HashMap<String, JSONObject>(); private final Map<String, String> coming = new HashMap<String, String>(); private final Set<String> skip = new HashSet<String>(); private String getting, from, file;
    Feed(Core c, File dir) {
        core = c; this.dir = dir; for (File f : dir.listFiles()) if (f.getName().endsWith(".json")) try { JSONObject p = new JSONObject(Util.read(f)); posts.put(p.getString("id"), p); } catch (Exception e) { f.delete(); }
        for (File f : dir.listFiles()) if (!posts.containsKey(f.getName().replaceAll("\\..*", ""))) f.delete();
    }
    private File at(String id) { return new File(dir, id); }
    static boolean mine(JSONObject p) { return p.optBoolean("mine"); }
    static JSONObject sub(JSONObject o, String k) { JSONObject s = o.optJSONObject(k); return s == null ? new JSONObject() : s; }
    static JSONArray list(JSONObject o, String k) { JSONArray a = o.optJSONArray(k); return a == null ? new JSONArray() : a; }
    static File media(JSONObject p) { String f = Thing.str(p, "file"); return f == null ? null : new File(f); }
    JSONObject get(String id) { return posts.get(id); }
    List<JSONObject> all() { List<JSONObject> l = new ArrayList<JSONObject>(posts.values()); Collections.sort(l, (a, b) -> { long d = b.optLong("ts") - a.optLong("ts"); return d > 0 ? 1 : d < 0 ? -1 : a.optString("id").compareTo(b.optString("id")); }); return l; }
    /** Someone's posts, or your own for null. */
    private List<JSONObject> by(String id) { List<JSONObject> l = all(); for (Iterator<JSONObject> i = l.iterator(); i.hasNext(); ) { JSONObject p = i.next(); if (id == null ? !mine(p) : mine(p) || !id.equals(p.optString("by"))) i.remove(); } return l; }
    JSONObject person(JSONObject p) { if (mine(p) || core.mesh.id.equals(p.optString("by"))) return core.me; JSONObject w = core.pal(p.optString("by")); return w != null && w.has("name") ? w : sub(p, "from"); }
    boolean can(JSONObject p) { return mine(p) || core.mesh.close().contains(p.optString("by")); } // comments and SHAKE LIKE!! need the poster close by
    private void save(JSONObject p) { posts.put(p.optString("id"), p); if (!Util.write(at(p.optString("id") + ".json"), p.toString())) core.hint("Your phone is full, so that won't be kept."); core.redraw(); }
    private void remove(JSONObject p) { String id = p.optString("id"); posts.remove(id); at(id + ".json").delete(); at(id).delete(); core.redraw(); }
    private boolean send(String id, JSONObject m) { return core.mesh.tl(id, m); }

    // ---------- your own posts ----------
    void add(Thing t) {
        String id = Util.hex(Curve.random(8)); JSONObject p = t.item(); p.remove("re"); Core.put(p, "id", id); Core.put(p, "mine", true); Core.put(p, "ts", System.currentTimeMillis()); Core.put(p, "reacts", new JSONObject()); Core.put(p, "comments", new JSONArray());
        if (t.file != null) { if (!t.file.renameTo(at(id))) { core.hint("Your phone is full."); return; } Core.put(p, "file", at(id).getPath()); Core.put(p, "clean", true); }
        save(p); List<JSONObject> l = by(null); for (int i = MAX; i < l.size(); i++) remove(l.get(i)); for (String n : core.mesh.close()) { send(n, Mesh.o("op", "post", "post", pack(p))); ids(n, null); }
    }
    void erase(JSONObject p) { if (!mine(p)) return; remove(p); for (String n : core.mesh.close()) ids(n, null); }
    private JSONObject pack(JSONObject p) { JSONObject o = new JSONObject(); for (String k : new String[]{"id", "kind", "text", "font", "color", "type", "thumb", "ts", "cap", "secs", "clean"}) if (p.has(k)) Core.put(o, k, p.opt(k)); return o; }
    private void ids(String to, Object asked) { JSONArray a = new JSONArray(); for (JSONObject p : by(null)) a.put(p.optString("id")); send(to, Mesh.o("op", "list", "asked", asked, "ids", a)); }
    /** Someone's own reaction is left out of the counts they get, because their phone adds it itself. */
    private JSONObject tally(JSONObject p, String except) {
        int up = 0, down = 0, likes = 0; JSONObject st = new JSONObject(), r = sub(p, "reacts"); JSONArray all = list(p, "comments"), c = new JSONArray(); for (int i = Math.max(0, all.length() - SHOW); i < all.length(); i++) c.put(all.opt(i));
        for (Iterator<?> i = r.keys(); i.hasNext(); ) { String k = (String) i.next(); if (k.equals(except)) continue; JSONObject x = r.optJSONObject(k); int v = x.optInt("vote"); if (v > 0) up++; if (v < 0) down++; if (x.optBoolean("like")) likes++; String s = x.optString("sticker"); if (s.length() > 0) Core.put(st, s, st.optInt(s) + 1); }
        return Mesh.o("up", up, "down", down, "likes", likes, "stickers", st, "comments", c, "said", all.length());
    }
    private void share(JSONObject p) { for (String n : core.mesh.close()) send(n, Mesh.o("op", "sum", "id", p.optString("id"), "sum", tally(p, n))); }
    /** What you did with it: vote, sticker, like. */
    JSONObject my(JSONObject p) { return mine(p) ? sub(sub(p, "reacts"), core.mesh.id) : sub(p, "my"); }
    /** What the screen shows for a post. */
    JSONObject view(JSONObject p) {
        if (mine(p)) return tally(p, null); JSONObject s; try { s = new JSONObject(sub(p, "sum").toString()); } catch (JSONException e) { s = new JSONObject(); } JSONObject m = my(p), st = sub(s, "stickers"); int v = m.optInt("vote"); String k = m.optString("sticker");
        Core.put(s, "up", s.optInt("up") + (v > 0 ? 1 : 0)); Core.put(s, "down", s.optInt("down") + (v < 0 ? 1 : 0)); Core.put(s, "likes", s.optInt("likes") + (m.optBoolean("like") ? 1 : 0)); if (k.length() > 0) Core.put(st, k, st.optInt(k) + 1); Core.put(s, "stickers", st); return s;
    }

    // ---------- reacting ----------
    /** Votes and stickers work anywhere: they wait on this phone until the poster is close. */
    private void change(JSONObject p, String k, Object v) {
        if (mine(p)) { JSONObject r = sub(p, "reacts"), me = sub(r, core.mesh.id); Core.put(me, k, v); Core.put(r, core.mesh.id, me); Core.put(p, "reacts", r); save(p); share(p); return; } // on your own post there is nobody to wait for
        JSONObject m = sub(p, "my"); Core.put(m, k, v); if (!k.equals("like")) Core.put(m, "waiting", true); Core.put(p, "my", m); save(p); if (!k.equals("like")) push(p);
    }
    void vote(JSONObject p, int way) { change(p, "vote", way); }
    void sticker(JSONObject p, String id) { change(p, "sticker", id); }
    private void push(JSONObject p) { JSONObject m = my(p); send(p.optString("by"), Mesh.o("op", "react", "id", p.optString("id"), "vote", m.optInt("vote"), "sticker", m.optString("sticker"))); }
    boolean like(JSONObject p) { if (my(p).optBoolean("like") || !mine(p) && !send(p.optString("by"), Mesh.o("op", "like", "id", p.optString("id")))) return false; change(p, "like", true); return true; }
    boolean comment(JSONObject p, String words) {
        String s = Util.cut(words, 150), c = Util.hex(Curve.random(8)); if (s.length() == 0) return false; if (!mine(p)) return send(p.optString("by"), Mesh.o("op", "comment", "id", p.optString("id"), "cid", c, "text", s));
        return keep(p, core.mesh.id, core.me, c, s);
    }
    private boolean keep(JSONObject p, String id, JSONObject who, String cid, String text) {
        JSONArray a = list(p, "comments"), b = new JSONArray(); for (int i = 0; i < a.length(); i++) if (cid.equals(a.optJSONObject(i).optString("id"))) return false; for (int i = Math.max(0, a.length() - KEEP + 1); i < a.length(); i++) b.put(a.opt(i));
        b.put(Mesh.o("id", cid, "by", id, "name", who.optString("name"), "hue", who.optInt("hue"), "text", text, "ts", System.currentTimeMillis())); Core.put(p, "comments", b); save(p); share(p); return true;
    }
    void unsay(JSONObject p, String cid) { JSONArray a = list(p, "comments"), b = new JSONArray(); for (int i = 0; i < a.length(); i++) if (!cid.equals(a.optJSONObject(i).optString("id"))) b.put(a.opt(i)); Core.put(p, "comments", b); save(p); share(p); }

    // ---------- when phones are close ----------
    boolean sync(String id, boolean asked) {
        skip.clear(); JSONArray have = new JSONArray(); for (JSONObject p : by(id)) have.put(p.optString("id")); boolean ok = send(id, Mesh.o("op", "ask", "asked", asked, "have", have)); if (ok) for (JSONObject p : by(id)) if (my(p).optBoolean("waiting")) push(p); core.redraw(); return ok;
    }
    void gone(String id) { if (id.equals(from)) getting = from = file = null; skip.clear(); core.redraw(); pull(); }
    void forget(String id) { for (JSONObject p : by(id)) remove(p); }

    void hear(JSONObject who, JSONObject m) {
        String op = m.optString("op"), id = m.optString("id"), them = who.optString("id"); JSONObject p = posts.get(id), mine = p != null && mine(p) ? p : null, theirs = p != null && mine == null && them.equals(p.optString("by")) ? p : null;
        if (op.equals("ask")) {
            Set<String> have = new HashSet<String>(); JSONArray h = list(m, "have"); for (int i = 0; i < h.length(); i++) have.add(h.optString(i)); ids(them, m.optBoolean("asked"));
            for (JSONObject x : by(null)) { if (!have.contains(x.optString("id"))) send(them, Mesh.o("op", "post", "post", pack(x))); send(them, Mesh.o("op", "sum", "id", x.optString("id"), "sum", tally(x, them))); }
        } else if (op.equals("list") && m.optJSONArray("ids") != null) {
            JSONArray a = m.optJSONArray("ids"); Set<String> now = new HashSet<String>(); for (int i = 0; i < Math.min(MAX, a.length()); i++) now.add(a.optString(i)); int fresh = now.size();
            for (JSONObject x : by(them)) if (!now.contains(x.optString("id"))) remove(x); else fresh--; if (m.optBoolean("asked")) core.hint(fresh > 0 ? fresh + " new from " + who.optString("name") + "!" : "You're all caught up with " + who.optString("name") + "."); pull();
        } else if (op.equals("post")) take(who, m.optJSONObject("post"));
        else if (op.equals("sum") && theirs != null) count(theirs, m.optJSONObject("sum"));
        else if (op.equals("ok") && theirs != null) { JSONObject y = my(theirs); if (y.optInt("vote") == m.optInt("vote") && y.optString("sticker").equals(m.optString("sticker"))) { y.remove("waiting"); save(theirs); } }
        else if (op.equals("file")) { if (!id.equals(getting) || !them.equals(from) || file != null) return; String f = Thing.str(m, "file"); if (f == null || p == null) { end(false); return; } file = f; coming.put(f, id); core.expect(f); }
        else if (op.equals("gotfile")) {}
        else if (mine == null) { if (op.equals("want")) send(them, Mesh.o("op", "file", "id", id, "file", JSONObject.NULL)); }
        else if (op.equals("want")) give(them, id);
        else if (op.equals("react")) {
            JSONObject all = sub(mine, "reacts"), r = sub(all, them); int v = (int) Math.signum(m.optDouble("vote", 0)); String s = Thing.STICKERS.contains(m.optString("sticker")) ? m.optString("sticker") : ""; if (s.length() > 0 && !s.equals(r.optString("sticker"))) core.reacted(who.optString("name") + " put a sticker on your post");
            Core.put(r, "vote", v); Core.put(r, "sticker", s); Core.put(all, them, r); Core.put(mine, "reacts", all); save(mine); share(mine); send(them, Mesh.o("op", "ok", "id", id, "vote", v, "sticker", s));
        } else if (op.equals("like")) { JSONObject all = sub(mine, "reacts"), r = sub(all, them); if (r.optBoolean("like")) return; Core.put(r, "like", true); Core.put(all, them, r); Core.put(mine, "reacts", all); save(mine); share(mine); core.reacted(who.optString("name") + " SHAKE LIKED your post!!"); }
        else if (op.equals("comment") && m.optString("cid").matches(ID)) { String s = Util.cut(m.optString("text"), 150); if (s.length() > 0 && keep(mine, them, who, m.optString("cid"), s)) core.reacted(who.optString("name") + ": " + s); }
    }
    private static long when(long t) { long n = System.currentTimeMillis(); return t > 0 ? Math.min(n, t) : n; }
    private static int count(JSONObject o, String k) { return Math.min(9999, Math.max(0, o.optInt(k))); }
    private void take(JSONObject who, JSONObject i) {
        if (i == null || !i.optString("id").matches(ID) || posts.containsKey(i.optString("id")) || i.optString("kind").equals("audio")) return; JSONObject p = Thing.clean(i); if (p == null) return; p.remove("file"); p.remove("re"); String by = who.optString("id");
        Core.put(p, "secs", count(i, "secs")); Core.put(p, "clean", i.optBoolean("clean")); Core.put(p, "id", i.optString("id")); Core.put(p, "by", by); Core.put(p, "ts", when(i.optLong("ts"))); Core.put(p, "from", Mesh.o("id", by, "name", who.opt("name"), "addr", who.opt("addr"), "hue", who.opt("hue"), "pic", who.opt("pic"), "zero", who.opt("zero")));
        save(p); List<JSONObject> l = by(by); for (int k = MAX; k < l.size(); k++) remove(l.get(k)); core.fresh(p); pull();
    }
    private void count(JSONObject p, JSONObject s) {
        if (s == null) return; JSONArray a = list(s, "comments"), b = new JSONArray(); JSONObject st = new JSONObject(), had = sub(s, "stickers"); for (String id : Thing.STICKERS) if (count(had, id) > 0) Core.put(st, id, count(had, id));
        for (int i = Math.max(0, a.length() - SHOW); i < a.length(); i++) { JSONObject c = a.optJSONObject(i); if (c == null || !c.optString("id").matches(ID)) continue; String n = Mesh.name(c.optString("name")); b.put(Mesh.o("id", c.optString("id"), "by", Util.cut(c.optString("by"), 16), "name", n.length() == 0 ? "Someone" : n, "hue", count(c, "hue") % 6, "text", Util.cut(c.optString("text"), 150), "ts", when(c.optLong("ts")))); }
        Core.put(p, "sum", Mesh.o("up", count(s, "up"), "down", count(s, "down"), "likes", count(s, "likes"), "comments", b, "said", count(s, "said"), "stickers", st)); save(p);
    }

    // ---------- pictures and videos ----------
    private final Runnable later = () -> pull();
    /** One at a time, and never while an envelope is waiting to go: a shake always comes first. */
    void pull() {
        if (getting != null || core.mesh == null) return; List<String> near = core.mesh.close(); JSONObject p = null; for (JSONObject x : all()) if (!mine(x) && x.has("type") && !x.has("file") && !skip.contains(x.optString("id")) && near.contains(x.optString("by"))) { p = x; break; } if (p == null) return;
        main.removeCallbacks(later); if (core.busy()) { main.postDelayed(later, 1200); return; } getting = p.optString("id"); from = p.optString("by"); file = null; if (!send(from, Mesh.o("op", "want", "id", getting))) getting = from = null;
    }
    private void give(final String to, final String id) {
        if (core.busy()) { main.postDelayed(() -> give(to, id), 1200); return; } JSONObject p = posts.get(id); File f = p == null ? null : media(p); String n = f == null ? null : core.mesh.sendFile(to, f); send(to, Mesh.o("op", "file", "id", id, "file", n == null ? JSONObject.NULL : n));
    }
    /** True if this file was one of ours. */
    boolean arrived(String f, File in, boolean ok) {
        String id = coming.remove(f); if (id == null) return false; JSONObject p = posts.get(id); if (ok && p != null && in.renameTo(at(id))) { Core.put(p, "file", at(id).getPath()); save(p); } else { in.delete(); ok = false; } if (f.equals(file)) end(ok); return true;
    }
    private void end(boolean ok) { if (!ok) skip.add(getting); String to = from, id = getting; getting = from = file = null; send(to, Mesh.o("op", "gotfile", "id", id)); pull(); }
}
