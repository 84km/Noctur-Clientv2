package com.noctur.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;

/** Cuentas dentro del juego: no premium (solo el nombre) y premium (Microsoft, con codigo de dispositivo). */
public class Accounts {
    static class Acc {
        String type;      // "offline" | "ms"
        String name, uuid, refresh;
        Acc() { }
        Acc(String t, String n, String u) { type = t; name = n; uuid = u; }
        String key() { return type + ":" + name.toLowerCase(); }
    }

    static class Store {
        String sel, launcherName;
        List<Acc> accs = new ArrayList<Acc>();
    }

    static final String BASE = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    static final String SCOPE = "XboxLive.signin offline_access";

    static Store st = new Store();
    static Session base;      // la sesion con la que el launcher abrio el juego
    static File file;
    static String clientId = "";
    static String relay = "";
    static volatile String status = "";
    static volatile String msCode, msUrl;
    static volatile boolean msBusy;
    static final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    // ------------------------------------------------------------------ inicio
    static void init(File configDir) {
        try {
            file = new File(configDir, "noctur_accounts.json");
            if (file.exists()) {
                FileReader r = new FileReader(file);
                Store s = gson.fromJson(r, Store.class);
                r.close();
                if (s != null) st = s;
                if (st.accs == null) st.accs = new ArrayList<Acc>();
            }
            File af = new File(configDir, "noctur_auth.json");
            if (af.exists()) {
                FileReader r = new FileReader(af);
                JsonObject o = new JsonParser().parse(r).getAsJsonObject();
                r.close();
                if (o.has("clientId")) clientId = o.get("clientId").getAsString().trim();
                if (o.has("relay")) relay = o.get("relay").getAsString().trim();
            }
            Session cur = Minecraft.getMinecraft().getSession();
            base = cur;
            String curName = cur.getUsername();
            boolean prem = cur.getToken() != null && cur.getToken().length() > 40;
            if (st.launcherName == null || !st.launcherName.equalsIgnoreCase(curName)) {
                // el launcher entro con otra cuenta: manda el launcher
                st.launcherName = curName;
                Acc a = find((prem ? "ms" : "offline") + ":" + curName.toLowerCase());
                if (a == null) {
                    a = new Acc(prem ? "ms" : "offline", curName, cur.getPlayerID());
                    st.accs.add(a);
                }
                st.sel = a.key();
            } else if (st.sel != null) {
                Acc a = find(st.sel);
                if (a != null && !a.name.equalsIgnoreCase(curName)) select(a);
            }
            save();
        } catch (Throwable e) {
            Apollo.log("Cuentas: " + e);
        }
    }

    static Acc find(String key) {
        for (Acc a : st.accs) if (a.key().equals(key)) return a;
        return null;
    }

    static Acc current() {
        Acc a = st.sel == null ? null : find(st.sel);
        if (a != null) return a;
        Session s = Minecraft.getMinecraft().getSession();
        return new Acc("offline", s.getUsername(), s.getPlayerID());
    }

    static void save() {
        try {
            if (file == null) return;
            FileWriter w = new FileWriter(file);
            gson.toJson(st, w);
            w.close();
        } catch (Throwable e) { }
    }

    static String offUuid(String n) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + n).getBytes()).toString().replace("-", "");
    }

    // ------------------------------------------------------------------ cambiar la sesion de Minecraft
    static void setSession(String name, String uuid, String token, String type) throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        Session s = new Session(name, uuid, token, type);
        for (Field f : Minecraft.class.getDeclaredFields()) {
            if (f.getType() == Session.class) {
                f.setAccessible(true);
                f.set(mc, s);
                return;
            }
        }
        throw new IllegalStateException("no encontre la sesion");
    }

    static void addOffline(String name) {
        name = name.trim();
        if (!name.matches("\\w{3,16}")) { status = "Nombre invalido (3 a 16: letras, numeros y _)."; return; }
        Acc a = find("offline:" + name.toLowerCase());
        if (a == null) { a = new Acc("offline", name, offUuid(name)); st.accs.add(a); }
        select(a);
    }

    static void select(final Acc a) {
        if (!"ms".equals(a.type)) {
            try {
                setSession(a.name, a.uuid != null && a.uuid.length() == 32 ? a.uuid : offUuid(a.name), "0", "legacy");
                st.sel = a.key();
                status = "Cuenta activa: " + a.name;
                save();
            } catch (Throwable e) { status = "No pude cambiar la cuenta: " + e; }
            return;
        }
        if (a.refresh == null && base != null && base.getUsername().equalsIgnoreCase(a.name)) {
            try { Minecraft.getMinecraft(); setSession(base.getUsername(), base.getPlayerID(), base.getToken(), "mojang"); st.sel = a.key(); status = "Cuenta activa: " + a.name; save(); }
            catch (Throwable e) { status = "No pude cambiar la cuenta: " + e; }
            return;
        }
        // premium: renovamos el token (en segundo plano)
        if (a.refresh == null || clientId.isEmpty()) {
            status = clientId.isEmpty() ? "Falta el Client ID de Azure (Ajustes del launcher)." : "Volve a iniciar sesion con Microsoft.";
            return;
        }
        status = "Renovando sesion de " + a.name + "...";
        new Thread(new Runnable() {
            public void run() {
                try {
                    JsonObject t = obj(http(BASE + "token", "POST", "grant_type=refresh_token&client_id=" + enc(clientId) + "&refresh_token=" + enc(a.refresh) + "&scope=" + enc(SCOPE), "application/x-www-form-urlencoded", null));
                    if (!t.has("access_token")) throw new IOException("la sesion caduco, inicia sesion de nuevo");
                    Acc n = mcLogin(t.get("access_token").getAsString());
                    a.name = n.name; a.uuid = n.uuid;
                    a.refresh = t.has("refresh_token") ? t.get("refresh_token").getAsString() : a.refresh;
                    setSession(n.name, n.uuid, n.refresh, "mojang");
                    st.sel = a.key();
                    status = "Cuenta activa: " + a.name + " (premium)";
                    save();
                } catch (Throwable e) { status = "No se pudo entrar: " + msg(e); }
            }
        }, "Noctur-Auth").start();
    }

    static void remove(Acc a) {
        if (a.key().equals(st.sel)) { status = "No podes quitar la cuenta activa."; return; }
        st.accs.remove(a);
        save();
    }

    // ------------------------------------------------------------------ Microsoft (codigo de dispositivo)
    static void startMs() {
        if (msBusy) return;
        if (clientId.isEmpty()) {
            status = "Falta el Client ID de Azure: pegalo en Ajustes del launcher y abri el juego desde ahi.";
            return;
        }
        msBusy = true;
        msCode = null;
        status = "Pidiendo codigo a Microsoft...";
        new Thread(new Runnable() {
            public void run() {
                try {
                    JsonObject d = obj(http(BASE + "devicecode", "POST", "client_id=" + enc(clientId) + "&scope=" + enc(SCOPE), "application/x-www-form-urlencoded", null));
                    if (!d.has("device_code")) throw new IOException(d.has("error_description") ? d.get("error_description").getAsString() : "sin respuesta");
                    msCode = d.get("user_code").getAsString();
                    msUrl = d.get("verification_uri").getAsString();
                    status = "Abri " + msUrl + " e ingresa el codigo.";
                    try { java.awt.Desktop.getDesktop().browse(new java.net.URI(msUrl)); } catch (Throwable t) { }
                    long end = System.currentTimeMillis() + d.get("expires_in").getAsLong() * 1000L;
                    long wait = d.has("interval") ? d.get("interval").getAsLong() : 5;
                    JsonObject tok = null;
                    while (System.currentTimeMillis() < end) {
                        Thread.sleep(wait * 1000L);
                        JsonObject t = obj(http(BASE + "token", "POST", "grant_type=urn:ietf:params:oauth:grant-type:device_code&client_id=" + enc(clientId) + "&device_code=" + enc(d.get("device_code").getAsString()), "application/x-www-form-urlencoded", null));
                        if (t.has("access_token")) { tok = t; break; }
                        String er = t.has("error") ? t.get("error").getAsString() : "";
                        if (!er.equals("authorization_pending") && !er.equals("slow_down")) throw new IOException(t.has("error_description") ? t.get("error_description").getAsString() : er);
                    }
                    if (tok == null) throw new IOException("se agoto el tiempo");
                    status = "Entrando a Minecraft...";
                    Acc n = mcLogin(tok.get("access_token").getAsString());
                    Acc a = find("ms:" + n.name.toLowerCase());
                    if (a == null) { a = new Acc("ms", n.name, n.uuid); st.accs.add(a); }
                    a.name = n.name; a.uuid = n.uuid;
                    a.refresh = tok.has("refresh_token") ? tok.get("refresh_token").getAsString() : null;
                    setSession(n.name, n.uuid, n.refresh, "mojang");
                    st.sel = a.key();
                    status = "Cuenta premium activa: " + a.name;
                    save();
                } catch (Throwable e) {
                    status = "Microsoft: " + msg(e);
                } finally {
                    msBusy = false;
                    msCode = null;
                }
            }
        }, "Noctur-MS").start();
    }

    /** Devuelve una Acc con name, uuid y (en refresh) el token de Minecraft. */
    static Acc mcLogin(String access) throws Exception {
        JsonObject x = obj(http("https://user.auth.xboxlive.com/user/authenticate", "POST",
                "{\"Properties\":{\"AuthMethod\":\"RPS\",\"SiteName\":\"user.auth.xboxlive.com\",\"RpsTicket\":\"d=" + access + "\"},\"RelyingParty\":\"http://auth.xboxlive.com\",\"TokenType\":\"JWT\"}", "application/json", null));
        if (!x.has("Token")) throw new IOException("Xbox Live no respondio");
        JsonObject s = obj(http("https://xsts.auth.xboxlive.com/xsts/authorize", "POST",
                "{\"Properties\":{\"SandboxId\":\"RETAIL\",\"UserTokens\":[\"" + x.get("Token").getAsString() + "\"]},\"RelyingParty\":\"rp://api.minecraftservices.com/\",\"TokenType\":\"JWT\"}", "application/json", null));
        if (!s.has("Token")) throw new IOException("esa cuenta no puede usar Xbox Live (XSTS)");
        String uhs = s.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();
        JsonObject m = obj(http("https://api.minecraftservices.com/authentication/login_with_xbox", "POST",
                "{\"identityToken\":\"XBL3.0 x=" + uhs + ";" + s.get("Token").getAsString() + "\"}", "application/json", null));
        if (!m.has("access_token")) throw new IOException("Minecraft rechazo el login");
        String tok = m.get("access_token").getAsString();
        String pr = http("https://api.minecraftservices.com/minecraft/profile", "GET", null, null, "Bearer " + tok);
        JsonObject p = obj(pr);
        if (!p.has("name")) throw new IOException("esta cuenta no tiene Minecraft Java Edition");
        Acc a = new Acc("ms", p.get("name").getAsString(), p.get("id").getAsString());
        a.refresh = tok;   // aca "refresh" lleva el token de Minecraft (solo en memoria)
        return a;
    }

    // ------------------------------------------------------------------ http
    static String enc(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    static JsonObject obj(String s) {
        try { return new JsonParser().parse(s).getAsJsonObject(); } catch (Throwable e) { return new JsonObject(); }
    }

    static String msg(Throwable e) { String m = e.getMessage(); return m == null ? e.toString() : m; }

    static String http(String url, String method, String body, String ct, String auth) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("Accept", "application/json");
        if (ct != null) c.setRequestProperty("Content-Type", ct);
        if (auth != null) c.setRequestProperty("Authorization", auth);
        if (body != null) {
            c.setDoOutput(true);
            OutputStream o = c.getOutputStream();
            o.write(body.getBytes("UTF-8"));
            o.close();
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return "{}";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
