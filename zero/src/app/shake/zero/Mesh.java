package app.shake.zero;

import android.os.Handler;
import java.util.*;
import org.json.*;

/** What phones say to each other: who's here, matching two shakes, and handing things over. The same words as public/mesh.js, without Duals and the Timeline. Main thread only. */
class Mesh {
    static final int WINDOW = 2000, MAX_THINGS = 3;
    static class Peer { String ep, nonce = Util.hex(Curve.random(16)), id; JSONObject who; boolean trusted, replies; long shookAt; int open; }
    private static class Pair { Peer l; String mine, theirs; boolean asking, done, ready; JSONObject go; long at; Runnable timer; }
    private static class Sent { Peer l; boolean direct; long at; }
    interface On {
        void near(); void meet(JSONObject who); void nomeet(String why); void miss(String why); void match(JSONObject who, int sending, int getting, boolean held);
        void unloaded(List<Thing> went); void landed(String x, String id, JSONObject who, boolean direct, long ms); void gone(String id, boolean lost);
        void trusted(String id); void buddy(JSONObject who, String say); void noreply(String x); void receive(JSONObject from, String x, String g, boolean direct, JSONObject item); void dual(JSONObject who);
        JSONObject card(); String secret(String id); void secret(String id, String s); boolean lets(String id); boolean gave(String id, String x);
    }
    private final Lan lan; private final On on; private final Handler main = new Handler(); final String id;
    final Map<String, Peer> links = new LinkedHashMap<String, Peer>(); private final Map<String, Sent> sent = new HashMap<String, Sent>();
    List<Thing> items = new ArrayList<Thing>(); private boolean shaking; private Pair pair; private Runnable calm;

    Mesh(Lan lan, String id, On on) { this.lan = lan; this.id = id; this.on = on; }
    /** Android's JSON can throw on every put, but never does for these. */
    static JSONObject o(Object... kv) { JSONObject o = new JSONObject(); try { for (int i = 0; i < kv.length; i += 2) if (kv[i + 1] != null) o.put((String) kv[i], kv[i + 1]); } catch (JSONException e) { throw new IllegalStateException(e); } return o; }
    private void tell(Peer l, JSONObject m) { lan.send(l.ep, m.toString()); }
    private JSONObject card(String t) { JSONObject c = on.card(); try { c.put("t", t); c.put("id", id); } catch (JSONException ignored) {} return c; }
    private void trust(Peer l, boolean yes) { l.trusted = yes; lan.allow(l.ep, yes); if (yes) on.trusted(l.id); }
    Peer linkTo(String id) { for (Peer l : links.values()) if (l.trusted && id.equals(l.id)) return l; return null; }
    List<JSONObject> near() { List<JSONObject> n = new ArrayList<JSONObject>(); for (Peer l : links.values()) if (l.who != null) n.add(l.who); return n; }

    void up(String ep) { Peer l = new Peer(); l.ep = ep; links.put(ep, l); JSONObject c = card("hello"); try { c.put("nonce", l.nonce); c.put("replies", 1); } catch (JSONException ignored) {} tell(l, c); }
    void down(String ep) {
        Peer l = links.remove(ep); if (l == null) return; boolean lost = false;
        for (Iterator<Sent> i = sent.values().iterator(); i.hasNext(); ) { Sent s = i.next(); if (s.l == l) { i.remove(); lost |= !s.direct; } }
        if (l.id != null) on.gone(l.id, lost); if (pair != null && pair.l == l) endPair("no"); on.near();
    }
    static final String[] FONTS = {"classic", "wide", "system"};
    static String color(String c) { return c != null && c.matches("#[0-9a-fA-F]{6}") ? c : "#1a1208"; }
    static String font(String f) { return Arrays.asList(FONTS).contains(f) ? f : "system"; }
    static String name(String s) { s = s.replaceAll("[^A-Za-z0-9._]", ""); return s.length() > 20 ? s.substring(0, 20) : s; }
    static String jpeg(String s, int most) { return s != null && s.length() < most && s.startsWith("data:image/jpeg;base64,") ? s : ""; }
    private static JSONObject clean(JSONObject m, String id) {
        String n = name(m.optString("name")), a = m.optString("addr");
        return o("id", id, "name", n.length() == 0 ? "Someone" : n, "addr", a.matches("hotlive|experience") ? a : "shake", "pic", jpeg(m.optString("pic"), 16000), "hue", Math.abs(m.optInt("hue") % 6), "status", Util.cut(m.optString("status"), 30), "font", font(m.optString("font")), "color", color(m.optString("color")));
    }
    void hear(String ep, String text) { Peer l = links.get(ep); if (l != null) try { hear(l, new JSONObject(text)); } catch (JSONException ignored) {} }
    private void hear(Peer l, JSONObject m) throws JSONException {
        String t = m.optString("t");
        if (t.equals("hello") || t.equals("profile")) {
            String who = t.equals("hello") ? m.optString("id") : l.id; if (who == null || !who.matches("[0-9a-f]{16}") || who.equals(id)) return;
            l.id = who; l.who = clean(m, who); on.near(); if (t.equals("profile")) return; l.replies = m.optInt("replies") == 1;
            String s = on.secret(who); if (s != null) tell(l, o("t", "proof", "mac", Util.mac(s, m.optString("nonce") + id))); return;
        }
        if (l.who == null) return;
        // Anyone could claim to be your friend, so friends prove it with the secret made when you both said yes.
        if (t.equals("proof")) { String s = on.secret(l.id); trust(l, s != null && m.optString("mac").equals(Util.mac(s, l.nonce + l.id))); }
        else if (t.equals("bye")) trust(l, false);
        else if (t.equals("shake")) { l.shookAt = System.currentTimeMillis(); seek(); }
        else if (t.equals("crowd")) { if (shaking && pair == null) { calm(); on.miss("crowd"); } }
        else if (t.equals("pair")) { if (!shaking || pair != null) tell(l, o("t", "pairno")); else { tell(l, o("t", "pairok")); paired(l); } }
        else if (t.equals("got")) { Sent s = sent.get(m.optString("x")); if (s != null && s.l == l) { sent.remove(m.optString("x")); on.landed(m.optString("x"), l.id, l.who, s.direct, System.currentTimeMillis() - s.at); } }
        else if (t.equals("noreply")) { Sent s = sent.get(m.optString("x")); if (s != null && s.l == l) { sent.remove(m.optString("x")); on.noreply(m.optString("x")); } }
        else if (t.equals("item")) receive(l, m);
        else if (t.equals("buddy")) { String say = m.optString("say"); if (l.trusted && say.matches("ask|yes|no")) on.buddy(l.who, say); }
        else if (pair != null && pair.l == l) {
            Pair p = pair;
            if (t.equals("pairok") && p.asking) paired(l);
            else if (t.equals("pairno") && p.asking) { endPair(null); on.miss(m.optBoolean("far") ? "far" : "nobody"); }
            else if (t.equals("no")) endPair("no");
            else if (t.equals("yes") && p.theirs == null) { p.theirs = m.optString("share"); agreed(p); }
            else if (t.equals("go")) { p.go = m; swap(p); }
        }
    }

    // ---------- matching two shakes ----------
    private void calm() { if (calm != null) main.removeCallbacks(calm); shaking = false; }
    void shake() {
        if (pair != null) return; calm(); shaking = true;
        calm = () -> { shaking = false; on.miss(near().isEmpty() ? "alone" : "nobody"); }; main.postDelayed(calm, WINDOW);
        for (Peer l : links.values()) if (l.who != null) tell(l, o("t", "shake")); seek();
    }
    private void seek() {
        if (!shaking || pair != null) return; long now = System.currentTimeMillis(); List<Peer> all = new ArrayList<Peer>(), pals = new ArrayList<Peer>();
        for (Peer l : links.values()) if (l.who != null && now - l.shookAt < WINDOW) { all.add(l); if (l.trusted) pals.add(l); }
        List<Peer> found = pals.isEmpty() ? all : pals;
        if (found.size() > 1) { calm(); for (Peer l : found) { l.shookAt = 0; tell(l, o("t", "crowd")); } on.miss("crowd"); return; }
        if (found.isEmpty() || id.compareTo(found.get(0).id) > 0) return; // the lower id decides, so two phones never both decide
        calm(); setPair(found.get(0), 1500, "lost").asking = true; tell(found.get(0), o("t", "pair"));
    }
    private Pair setPair(Peer l, int ms, String why) {
        if (pair != null) main.removeCallbacks(pair.timer); final Pair p = pair = new Pair(); p.l = l; final boolean late = why.equals("timeout");
        p.timer = () -> { if (pair != p) return; if (late) tell(l, o("t", "no")); endPair(late ? why : null); if (!late) on.miss("nobody"); }; main.postDelayed(p.timer, ms); return p;
    }
    private void endPair(String why) { if (pair != null) main.removeCallbacks(pair.timer); pair = null; if (why != null) on.nomeet(why); }
    private void paired(Peer l) { calm(); l.shookAt = 0; if (l.trusted) { go(setPair(l, 5000, "lost")); return; } setPair(l, 30000, "timeout"); on.meet(l.who); }
    void answer(boolean yes) {
        Pair p = pair; if (p == null || p.mine != null) return; if (!yes) { tell(p.l, o("t", "no")); endPair("no"); return; }
        p.mine = Util.hex(Curve.random(16)); tell(p.l, o("t", "yes", "share", p.mine)); agreed(p);
    }
    private void agreed(Pair p) {
        if (p.mine == null || p.theirs == null || p.done || pair != p) return; p.done = true; boolean first = p.mine.compareTo(p.theirs) < 0;
        on.secret(p.l.id, Util.sha(first ? p.mine + ":" + p.theirs : p.theirs + ":" + p.mine)); trust(p.l, true); if (pair == p) go(p);
    }
    private List<Thing> forWho(Peer l) { List<Thing> n = new ArrayList<Thing>(); for (Thing i : items) if (i.to == null || i.to.equals(l.id)) n.add(i); return n; } // a reply only ever goes to the person it answers
    private void go(Pair p) { p.at = System.currentTimeMillis(); p.ready = true; tell(p.l, o("t", "go", "n", forWho(p.l).size(), "dual", JSONObject.NULL, "plays", new JSONArray())); swap(p); }
    private void swap(Pair p) {
        if (!p.ready || p.go == null || pair != p) return; Peer l = p.l; endPair(null); String dual = p.go.isNull("dual") ? "" : p.go.optString("dual");
        if (dual.matches("tug|draw|bomb|rps")) { // the oldest Duals start without asking whether we know them: bow out, whichever phone is the referee
            tell(l, o("t", "dual", "m", o("t", "dual", "ev", "left"))); tell(l, o("t", "leave")); on.dual(l.who); return;
        }
        List<Thing> mine = forWho(l); l.open = Math.min(MAX_THINGS, p.go.optInt("n")); on.match(l.who, mine.size(), l.open, items.size() > mine.size());
        if (!mine.isEmpty()) { items.removeAll(mine); deliver(l, mine, p.at, false); on.unloaded(mine); }
    }
    private void deliver(Peer l, List<Thing> things, long at, boolean direct) {
        String g = Util.hex(Curve.random(4));
        for (Thing i : things) {
            if (i.x == null) i.x = Util.hex(Curve.random(8)); JSONObject item = i.item(); if (i.file != null) try { item.put("file", lan.sendFile(l.ep, i.file)); } catch (JSONException ignored) {}
            Sent s = new Sent(); s.l = l; s.at = at; s.direct = direct; sent.put(i.x, s); tell(l, o("t", "item", "x", i.x, "g", g, "n", things.size(), "direct", direct, "of", i.of, "item", item));
        }
    }
    /** Without a shake. False when they aren't close enough to reach. */
    boolean direct(String id, List<Thing> things) { Peer l = linkTo(id); if (l == null) return false; deliver(l, things, System.currentTimeMillis(), true); return true; }
    private void receive(Peer l, JSONObject m) throws JSONException {
        String x = m.optString("x"); JSONObject i = m.optJSONObject("item"); if (i == null || !x.matches("[0-9a-f]{16}")) return; boolean direct = m.optBoolean("direct"), answer = direct && m.has("of"); String kind = i.optString("kind");
        // Things only come in right after a shake, from someone you made a no-shake buddy, or as an answer to something you sent them.
        boolean ok = l.trusted && (direct ? on.lets(l.id) || answer && kind.matches("status|sticker") && on.gave(l.id, m.optString("of")) : l.open > 0);
        if (!ok) { if (i.has("file")) on.receive(null, x, null, true, i); if (l.trusted && direct) tell(l, answer ? o("t", "noreply", "x", x) : o("t", "buddy", "say", "no")); return; }
        if (!direct) l.open--; JSONObject c = Thing.clean(i); if (c != null) on.receive(l.who, x, l.id + Util.cut(m.optString("g"), 8), direct, c);
    }
    // ---------- from the app ----------
    void got(String id, String x) { for (Peer l : links.values()) if (id.equals(l.id)) tell(l, o("t", "got", "x", x)); }
    void buddy(String id, String say) { Peer l = linkTo(id); if (l != null) tell(l, o("t", "buddy", "say", say)); }
    void profile() { for (Peer l : links.values()) tell(l, card("profile")); }
    void unfriend(String id) { for (Peer l : links.values()) if (id.equals(l.id)) { trust(l, false); tell(l, o("t", "bye")); } }
}
