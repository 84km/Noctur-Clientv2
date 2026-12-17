package com.noctur.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileWriter;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cliente de Apollo (el protocolo de Lunar Client).
 * Lee los waypoints y teams que manda el plugin Apollo del servidor por los canales
 * "lunar:apollo" (protobuf) y "apollo:json" (JSON).
 */
final class Apollo {
    static final Charset UTF8 = Charset.forName("UTF-8");

    static class Wp {
        String name, world; int color = 0xFFFFFF; Loc loc;
        double X() { return loc == null ? 0 : loc.X(); }
        double Y() { return loc == null ? 0 : loc.Y(); }
        double Z() { return loc == null ? 0 : loc.Z(); }
    }
    static class Member { UUID id; String name; int color = 0xFFFFFF; boolean hasLoc; double x, y, z; }
    /** Posicion. Los enteros (BlockLocation) llegan en ZigZag (sint32); los decimales (Location) son doubles. */
    static class Loc {
        String world; boolean var; long rx, ry, rz; double x, y, z;
        double X() { return var ? dec(rx) : x; }
        double Y() { return var ? dec(ry) : y; }
        double Z() { return var ? dec(rz) : z; }
    }
    static volatile boolean zigzag = true;

    /** Cooldown que manda el servidor (ej. el timer de la perla). */
    static class Cd { String name, item; long start, dur; }
    static final Map<String, Cd> cooldowns = new ConcurrentHashMap<String, Cd>();
    static double dec(long u) { return zigzag ? (int) ((u >>> 1) ^ -(u & 1)) : (int) u; }
    private static class F { int num, wt; long n; int s, e; }

    static final Map<String, Wp> waypoints = new ConcurrentHashMap<String, Wp>();
    static volatile Map<UUID, Member> team = new HashMap<UUID, Member>();
    static volatile String world = null;
    static volatile boolean seen = false;
    static volatile boolean hooked = false;
    static volatile int regSent = 0;
    static volatile int parsed = 0;
    static volatile String last = "(nada todavia)";
    static final Map<String, Integer> channels = new ConcurrentHashMap<String, Integer>();
    static final java.util.Set<String> hidden = java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    static File logFile;

    static void count(String ch) {
        Integer n = channels.get(ch);
        channels.put(ch, n == null ? 1 : n + 1);
    }

    static synchronized void log(String s) {
        try {
            if (logFile == null) return;
            FileWriter w = new FileWriter(logFile, true);
            w.write(new java.util.Date() + " " + s + "\n");
            w.close();
        } catch (Exception ignored) { }
    }

    static void reset() {
        waypoints.clear();
        team = new HashMap<UUID, Member>();
        world = null;
        seen = false;
        regSent = 0;
        parsed = 0;
        last = "(nada todavia)";
        channels.clear();
        hidden.clear();
        cooldowns.clear();
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length && i < 400; i++) sb.append(String.format("%02x", b[i] & 255));
        return sb.toString();
    }

    // ================= protobuf (canal lunar:apollo) =================

    private static long varint(byte[] b, int[] p, int end) {
        long r = 0;
        int sh = 0;
        while (true) {
            if (p[0] >= end || sh > 63) throw new IllegalStateException("varint");
            int x = b[p[0]++];
            r |= (long) (x & 0x7f) << sh;
            if ((x & 0x80) == 0) return r;
            sh += 7;
        }
    }

    private static List<F> parse(byte[] b, int s, int e) {
        List<F> out = new ArrayList<F>();
        int[] p = {s};
        while (p[0] < e) {
            long tag = varint(b, p, e);
            F f = new F();
            f.num = (int) (tag >>> 3);
            f.wt = (int) (tag & 7);
            if (f.num == 0) throw new IllegalStateException("tag");
            switch (f.wt) {
                case 0:
                    f.n = varint(b, p, e);
                    break;
                case 1:
                    if (p[0] + 8 > e) throw new IllegalStateException("f64");
                    for (int i = 0; i < 8; i++) f.n |= (long) (b[p[0] + i] & 255) << (8 * i);
                    p[0] += 8;
                    break;
                case 5:
                    if (p[0] + 4 > e) throw new IllegalStateException("f32");
                    for (int i = 0; i < 4; i++) f.n |= (long) (b[p[0] + i] & 255) << (8 * i);
                    p[0] += 4;
                    break;
                case 2:
                    int len = (int) varint(b, p, e);
                    if (len < 0 || p[0] + len > e) throw new IllegalStateException("len");
                    f.s = p[0];
                    f.e = p[0] + len;
                    p[0] += len;
                    break;
                default:
                    throw new IllegalStateException("wiretype " + f.wt);
            }
            out.add(f);
        }
        return out;
    }

    private static List<F> tryParse(byte[] b, int s, int e) {
        try { return parse(b, s, e); } catch (Exception ex) { return null; }
    }

    /** Texto UTF-8 sin caracteres de control: es un string, no un mensaje anidado. */
    private static boolean printable(byte[] b, F f) {
        if (f.e <= f.s) return false;
        for (int i = f.s; i < f.e; i++) if ((b[i] & 255) < 0x20) return false;
        return true;
    }

    private static String str(byte[] b, F f) { return new String(b, f.s, f.e - f.s, UTF8); }

    private static boolean numeric(F f) { return f.wt == 0 || f.wt == 1 || f.wt == 5; }

    /** Uuid { high64 = 1; low64 = 2 } */
    private static UUID asUuid(byte[] b, F f) {
        if (f.wt != 2 || printable(b, f)) return null;
        List<F> c = tryParse(b, f.s, f.e);
        if (c == null || c.size() != 2 || !numeric(c.get(0)) || !numeric(c.get(1))) return null;
        long hi = 0, lo = 0;
        int got = 0;
        for (F x : c) {
            if (x.num == 1) { hi = x.n; got |= 1; }
            else if (x.num == 2) { lo = x.n; got |= 2; }
        }
        return got == 3 ? new UUID(hi, lo) : null;
    }

    /** Color { color = 1 } */
    private static Integer asColor(byte[] b, F f) {
        if (f.wt != 2 || printable(b, f)) return null;
        List<F> c = tryParse(b, f.s, f.e);
        if (c == null || c.size() != 1 || (c.get(0).wt != 0 && c.get(0).wt != 5)) return null;
        return (int) (c.get(0).n & 0xFFFFFF);
    }

    /** Location { world, x, y, z } (doubles) o BlockLocation { world, x, y, z } (enteros). */
    private static Loc asLoc(byte[] b, F f) {
        if (f.wt != 2 || printable(b, f)) return null;
        List<F> c = tryParse(b, f.s, f.e);
        if (c == null || c.isEmpty()) return null;
        Loc l = new Loc();
        boolean num = false;
        for (F x : c) {
            if (x.wt == 2 && x.num == 1) { l.world = str(b, x); continue; }
            if (x.num < 2 || x.num > 4 || (x.wt != 0 && x.wt != 1)) return null;
            if (x.wt == 1) {
                double v = Double.longBitsToDouble(x.n);
                if (x.num == 2) l.x = v; else if (x.num == 3) l.y = v; else l.z = v;
            } else {
                l.var = true;
                if (x.num == 2) l.rx = x.n; else if (x.num == 3) l.ry = x.n; else l.rz = x.n;
            }
            num = true;
        }
        return num ? l : null;
    }

    /** Un Location/BlockLocation tiene al menos 2 campos y usa los numeros 1..4. */
    private static boolean locLike(byte[] b, F f) {
        List<F> c = tryParse(b, f.s, f.e);
        return c != null && c.size() >= 2;
    }

    /** Duration { seconds = 1; nanos = 2 }: solo numeros, con los campos 1 y/o 2. */
    private static boolean durationLike(List<F> kids) {
        if (kids.isEmpty() || kids.size() > 2) return false;
        for (F k : kids) if (k.wt != 0 || (k.num != 1 && k.num != 2)) return false;
        return true;
    }

    /** Busca el nombre del item (ENDER_PEARL, etc.) en cualquier parte del icono. */
    private static String findItem(byte[] b, int s, int e) {
        List<F> kids = tryParse(b, s, e);
        if (kids == null) return null;
        String any = null;
        for (F k : kids) {
            if (k.wt != 2) continue;
            if (printable(b, k)) {
                String t = str(b, k);
                if (t.matches("[A-Za-z][A-Za-z0-9_]*")) {
                    if (t.equals(t.toUpperCase())) return t;
                    if (any == null) any = t;
                }
            } else {
                String r = findItem(b, k.s, k.e);
                if (r != null) return r;
            }
        }
        return any;
    }

    /** Los nombres de equipo vienen como JSON de Adventure: saco solo el texto. */
    static String plain(String s) {
        if (s == null) return null;
        if (s.indexOf('{') < 0 && s.indexOf('[') < 0) return s;
        Matcher m = Pattern.compile("\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) sb.append(m.group(1));
        return sb.length() > 0 ? sb.toString() : s;
    }

    static void handleProto(byte[] data) {
        try {
            seen = true;
            List<F> top = parse(data, 0, data.length);
            String type = null;
            byte[] v = new byte[0];
            for (F f : top) {
                if (f.num == 1 && f.wt == 2) type = str(data, f);
                else if (f.num == 2 && f.wt == 2) v = Arrays.copyOfRange(data, f.s, f.e);
            }
            if (type == null) { log("Mensaje sin type_url: " + hex(data)); return; }
            String t = type.substring(type.lastIndexOf('.') + 1);
            last = t;
            log("RX " + t + " [" + v.length + " bytes] " + hex(v));
            dispatchProto(t, v);
        } catch (Exception e) {
            log("Error leyendo mensaje Apollo: " + e + " :: " + hex(data));
        }
    }

    private static String firstString(byte[] v, List<F> top) {
        for (F f : top) if (f.wt == 2 && printable(v, f)) return str(v, f);
        return null;
    }

    private static void dispatchProto(String t, byte[] v) {
        List<F> top = tryParse(v, 0, v.length);
        if (top == null) { log("No pude leer " + t); return; }
        if (t.equals("UpdatePlayerWorldMessage")) {
            world = firstString(v, top);
        } else if (t.equals("ResetWaypointsMessage")) {
            waypoints.clear();
        } else if (t.equals("RemoveWaypointMessage")) {
            String n = firstString(v, top);
            if (n != null) waypoints.remove(n);
        } else if (t.equals("DisplayWaypointMessage")) {
            Wp w = new Wp();
            boolean gotColor = false, gotLoc = false;
            for (F f : top) {
                if (f.wt != 2) continue;
                if (printable(v, f)) { if (w.name == null) w.name = str(v, f); continue; }
                // Location y Color van antes que el estilo: me quedo con el primero de cada uno.
                if (!gotLoc) {
                    Loc l = asLoc(v, f);
                    if (l != null && locLike(v, f)) {
                        w.world = l.world; w.loc = l; gotLoc = true; continue;
                    }
                }
                if (!gotColor) {
                    Integer c = asColor(v, f);
                    if (c != null) { w.color = c; gotColor = true; }
                }
            }
            if (w.name != null) { waypoints.put(w.name, w); parsed++; last = "Waypoint " + w.name; }
        } else if (t.equals("ResetCooldownsMessage")) {
            cooldowns.clear();
        } else if (t.equals("RemoveCooldownMessage")) {
            String n = firstString(v, top);
            if (n != null) cooldowns.remove(n);
        } else if (t.equals("DisplayCooldownMessage")) {
            Cd c = new Cd();
            boolean gotDur = false;
            for (F f : top) {
                if (f.wt != 2) continue;
                if (printable(v, f)) { if (c.name == null) c.name = str(v, f); continue; }
                List<F> kids = tryParse(v, f.s, f.e);
                if (kids == null) continue;
                if (!gotDur && durationLike(kids)) {
                    long sec = 0, nanos = 0;
                    for (F k : kids) { if (k.num == 1) sec = k.n; else if (k.num == 2) nanos = k.n; }
                    c.dur = sec * 1000L + nanos / 1000000L;
                    gotDur = true;
                } else if (c.item == null) {
                    c.item = findItem(v, f.s, f.e);
                }
            }
            if (c.name != null && c.dur > 0) {
                c.start = System.currentTimeMillis();
                cooldowns.put(c.name, c);
                parsed++;
                last = "Cooldown " + c.name + " (" + c.dur + " ms, " + c.item + ")";
            }
        } else if (t.equals("ResetTeamMembersMessage")) {
            team = new HashMap<UUID, Member>();
        } else if (t.equals("UpdateTeamMembersMessage")) {
            Map<UUID, Member> map = new HashMap<UUID, Member>();
            for (F f : top) {
                if (f.wt != 2 || printable(v, f)) continue;
                List<F> kids = tryParse(v, f.s, f.e);
                if (kids == null) continue;
                Member m = new Member();
                for (F c : kids) {
                    if (c.wt != 2) continue;
                    if (printable(v, c)) { m.name = plain(str(v, c)); continue; }
                    UUID u = asUuid(v, c);
                    if (u != null) { m.id = u; continue; }
                    Integer col = asColor(v, c);
                    if (col != null) { m.color = col; continue; }
                    Loc l = asLoc(v, c);
                    if (l != null) { m.hasLoc = true; m.x = l.X(); m.y = l.Y(); m.z = l.Z(); }
                }
                if (m.id != null) map.put(m.id, m);
            }
            team = map;
        }
    }

    // ================= JSON (canal apollo:json) =================

    private static JsonElement get(JsonObject o, String a, String b) {
        if (o == null) return null;
        if (o.has(a)) return o.get(a);
        if (b != null && o.has(b)) return o.get(b);
        return null;
    }

    private static String jstr(JsonObject o, String a, String b) {
        JsonElement e = get(o, a, b);
        if (e == null || e.isJsonNull()) return null;
        return e.isJsonPrimitive() ? e.getAsString() : e.toString();
    }

    private static double jnum(JsonObject o, String a) {
        JsonElement e = get(o, a, null);
        try { return e == null ? 0 : e.getAsDouble(); } catch (Exception ex) { return 0; }
    }

    private static JsonObject jobj(JsonObject o, String a, String b) {
        JsonElement e = get(o, a, b);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static int jcolor(JsonObject o) {
        JsonElement e = get(o, "color", null);
        if (e == null) e = get(o, "markerColor", "marker_color");
        try {
            if (e == null) return 0xFFFFFF;
            if (e.isJsonObject()) return (int) e.getAsJsonObject().get("color").getAsLong() & 0xFFFFFF;
            return (int) e.getAsLong() & 0xFFFFFF;
        } catch (Exception ex) { return 0xFFFFFF; }
    }

    /** Duration en JSON: "10s", "3.5s" o { seconds, nanos }. Devuelve milisegundos. */
    private static long jduration(JsonElement e) {
        try {
            if (e == null || e.isJsonNull()) return 0;
            if (e.isJsonPrimitive()) {
                String t = e.getAsString().trim();
                if (t.endsWith("s")) t = t.substring(0, t.length() - 1);
                return (long) (Double.parseDouble(t) * 1000);
            }
            JsonObject o = e.getAsJsonObject();
            long sec = o.has("seconds") ? Long.parseLong(o.get("seconds").getAsString()) : 0;
            long nan = o.has("nanos") ? o.get("nanos").getAsLong() : 0;
            return sec * 1000 + nan / 1000000L;
        } catch (Exception ex) { return 0; }
    }

    private static String jitem(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonPrimitive()) {
            String t = e.getAsString();
            return t.matches("[A-Za-z][A-Za-z0-9_]*") ? t : null;
        }
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (Map.Entry<String, JsonElement> en : o.entrySet()) {
                String k = en.getKey();
                if (k.equals("item_name") || k.equals("itemName")) return en.getValue().getAsString();
            }
            for (Map.Entry<String, JsonElement> en : o.entrySet()) {
                String r = jitem(en.getValue());
                if (r != null) return r;
            }
        }
        return null;
    }

    private static UUID juuid(JsonObject o) {
        JsonObject u = jobj(o, "playerUuid", "player_uuid");
        if (u == null) return null;
        try {
            return new UUID(Long.parseLong(u.get("high64").getAsString()), Long.parseLong(u.get("low64").getAsString()));
        } catch (Exception e) { return null; }
    }

    static void handleJson(byte[] data) {
        try {
            seen = true;
            String text = new String(data, UTF8);
            JsonObject o = new JsonParser().parse(text).getAsJsonObject();
            String type = jstr(o, "@type", null);
            if (type == null) return;
            String t = type.substring(type.lastIndexOf('.') + 1);
            last = t;
            log("RX(json) " + t + " " + (text.length() > 300 ? text.substring(0, 300) : text));
            if (t.equals("UpdatePlayerWorldMessage")) {
                world = jstr(o, "world", null);
            } else if (t.equals("ResetWaypointsMessage")) {
                waypoints.clear();
            } else if (t.equals("RemoveWaypointMessage")) {
                String n = jstr(o, "name", null);
                if (n != null) waypoints.remove(n);
            } else if (t.equals("DisplayWaypointMessage")) {
                Wp w = new Wp();
                w.name = jstr(o, "name", null);
                w.color = jcolor(o);
                JsonObject l = jobj(o, "location", null);
                if (l != null) { w.world = jstr(l, "world", null); Loc q = new Loc(); q.x = jnum(l, "x"); q.y = jnum(l, "y"); q.z = jnum(l, "z"); w.loc = q; }
                if (w.name != null) { waypoints.put(w.name, w); parsed++; last = "Waypoint " + w.name; }
            } else if (t.equals("ResetCooldownsMessage")) {
                cooldowns.clear();
            } else if (t.equals("RemoveCooldownMessage")) {
                String n = jstr(o, "name", null);
                if (n != null) cooldowns.remove(n);
            } else if (t.equals("DisplayCooldownMessage")) {
                Cd c = new Cd();
                c.name = jstr(o, "name", null);
                c.dur = jduration(get(o, "duration", null));
                c.item = jitem(get(o, "icon", null));
                if (c.name != null && c.dur > 0) {
                    c.start = System.currentTimeMillis();
                    cooldowns.put(c.name, c);
                    parsed++;
                    last = "Cooldown " + c.name;
                }
            } else if (t.equals("ResetTeamMembersMessage")) {
                team = new HashMap<UUID, Member>();
            } else if (t.equals("UpdateTeamMembersMessage")) {
                Map<UUID, Member> map = new HashMap<UUID, Member>();
                JsonElement ms = get(o, "members", null);
                if (ms != null && ms.isJsonArray()) {
                    JsonArray arr = ms.getAsJsonArray();
                    for (JsonElement el : arr) {
                        JsonObject mo = el.getAsJsonObject();
                        Member m = new Member();
                        m.id = juuid(mo);
                        m.color = jcolor(mo);
                        m.name = plain(jstr(mo, "adventureJsonPlayerName", "adventure_json_player_name"));
                        JsonObject l = jobj(mo, "location", null);
                        if (l != null) { m.hasLoc = true; m.x = jnum(l, "x"); m.y = jnum(l, "y"); m.z = jnum(l, "z"); }
                        if (m.id != null) map.put(m.id, m);
                    }
                }
                team = map;
            }
        } catch (Exception e) {
            log("Error leyendo JSON Apollo: " + e);
        }
    }
}
