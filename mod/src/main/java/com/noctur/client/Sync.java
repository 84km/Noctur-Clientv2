package com.noctur.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sincroniza los cosmeticos con un servidor de Noctur (relay): cada cliente sube lo que lleva puesto
 * y descarga lo de los jugadores que tiene cerca, asi los usuarios de Noctur se ven entre si.
 */
public class Sync {
    static final String[] KEYS = {"cosCape", "cosWings", "cosDragon", "cosDemon", "cosHalo", "cosSnow"};
    static final Map<String, Set<String>> others = new ConcurrentHashMap<String, Set<String>>();
    static volatile String status = "sin servidor";
    private static volatile List<String> want = new ArrayList<String>();
    private static volatile String own = "";
    private static volatile String myName = "";
    private static volatile boolean inWorld;
    private static Thread th;
    private int t;

    static boolean has(String name, String key) {
        if (name == null) return false;
        Set<String> s = others.get(name.toLowerCase());
        return s != null && s.contains(key);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            if (m == null) return;
            inWorld = mc.theWorld != null && mc.thePlayer != null;
            if (!inWorld) { others.clear(); return; }
            if (++t % 40 != 1) return;
            if (Accounts.relay == null || Accounts.relay.length() < 8) { status = "sin servidor"; return; }
            if (th == null) { th = new Thread(new Runnable() { public void run() { loop(); } }, "Noctur-Sync"); th.setDaemon(true); th.start(); }
            myName = mc.thePlayer.getName();
            StringBuilder sb = new StringBuilder();
            for (String k : KEYS) if (m.getB(k)) { if (sb.length() > 0) sb.append(','); sb.append('"').append(k).append('"'); }
            own = sb.toString();
            List<String> w = new ArrayList<String>();
            for (Object o : mc.theWorld.playerEntities) {
                EntityPlayer p = (EntityPlayer) o;
                if (p != mc.thePlayer && w.size() < 60) w.add(p.getName());
            }
            want = w;
        } catch (Throwable ex) { }
    }

    private static String key() {
        NocturMod m = NocturMod.I;
        String k = m.getS("syncKey");
        if (k.length() < 16) {
            StringBuilder sb = new StringBuilder();
            java.util.Random r = new java.security.SecureRandom();
            for (int i = 0; i < 32; i++) sb.append("0123456789abcdef".charAt(r.nextInt(16)));
            k = sb.toString();
            m.setS("syncKey", k);
            m.save();
        }
        return k;
    }

    private static String http(String url, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setRequestProperty("User-Agent", "NocturClient");
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
        }
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[4096];
        int n;
        while ((n = in.read(b)) > 0 && bo.size() < 200000) bo.write(b, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    private static void loop() {
        long lastPost = 0, lastGet = 0;
        String lastOwn = null;
        while (true) {
            try {
                Thread.sleep(2000);
                if (!inWorld || Accounts.relay == null || Accounts.relay.length() < 8 || myName.length() == 0) continue;
                String base = Accounts.relay.replaceAll("/+$", "");
                long now = System.currentTimeMillis();
                String o = own;
                if (!o.equals(lastOwn) || now - lastPost > 60000) {
                    String res = http(base + "/set", "{\"name\":\"" + myName + "\",\"key\":\"" + key() + "\",\"c\":[" + o + "]}");
                    JsonObject r = new JsonParser().parse(res).getAsJsonObject();
                    if (r.has("ok") && r.get("ok").getAsBoolean()) { lastPost = now; lastOwn = o; status = "conectado"; }
                    else status = r.has("error") ? r.get("error").getAsString() : "error";
                }
                List<String> w = want;
                if (!w.isEmpty() && now - lastGet > 15000) {
                    StringBuilder q = new StringBuilder();
                    for (String s : w) { if (q.length() > 0) q.append(','); q.append(URLEncoder.encode(s, "UTF-8")); }
                    String res = http(base + "/get?names=" + q, null);
                    JsonObject r = new JsonParser().parse(res).getAsJsonObject();
                    Map<String, Set<String>> nw = new HashMap<String, Set<String>>();
                    for (Map.Entry<String, com.google.gson.JsonElement> en : r.entrySet()) {
                        if (!en.getValue().isJsonArray()) continue;
                        Set<String> s = new HashSet<String>();
                        for (com.google.gson.JsonElement x : en.getValue().getAsJsonArray()) {
                            String k = x.getAsString();
                            for (String ok : KEYS) if (ok.equals(k)) s.add(k);
                        }
                        nw.put(en.getKey().toLowerCase(), s);
                    }
                    others.clear();
                    others.putAll(nw);
                    lastGet = now;
                }
            } catch (InterruptedException ie) {
                return;
            } catch (Throwable ex) {
                status = "error de red";
                try { Thread.sleep(8000); } catch (InterruptedException ie) { return; }
            }
        }
    }
}
