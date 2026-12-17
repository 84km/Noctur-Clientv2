package com.noctur.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.event.ClickEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mod(modid = "nocturclient", name = "Noctur Client", version = "0.4.22", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public class NocturMod {

    static NocturMod I;

    static class Waypoint {
        String name;
        int x, y, z, color;
        boolean visible = true;
        Waypoint() { }
        Waypoint(String n, int x, int y, int z, int c) { name = n; this.x = x; this.y = y; this.z = z; color = c; }
    }

    static class Data {
        // mods (los 4 principales)
        boolean sprint = true, coords = true, waypoints = true, teams = true, apollo = true;
        // opciones de Waypoints (igual que Lunar)
        boolean addFromChat = true, confirmDelete = true, deathWp = false, beams = true, boxBorders = true,
                textShadow = false, highlightBlock = true, showDistance = true, onlyNear = false;
        float boxPadding = 4f, labelScale = 1f, lineWidth = 4f;
        // coordenadas
        boolean coordDir = true, coordBg = true;
        // teams
        boolean teamDist = true, teamChevron = true;
        // coordenadas de Apollo en ZigZag (formato que usa el servidor)
        boolean zigzag = true;
        // posicion y tamano de cada elemento del HUD, y ajustes de los mods nuevos
        Map<String, Hud.Pos> hud = new HashMap<String, Hud.Pos>();
        Map<String, Boolean> nb = new HashMap<String, Boolean>();
        Map<String, Float> nf = new HashMap<String, Float>();
        Map<String, Integer> ni = new HashMap<String, Integer>();
        Map<String, String> ns = new HashMap<String, String>();
        Map<String, List<Waypoint>> wps = new HashMap<String, List<Waypoint>>();
        List<String> team = new ArrayList<String>();
    }

    static final Map<String, Boolean> DB = new HashMap<String, Boolean>();
    static final Map<String, Float> DF = new HashMap<String, Float>();
    static final Map<String, Integer> DI = new HashMap<String, Integer>();

    static {
        Crosshair.defaults();
        Nametags.defaults();
        Visuals17.defaults();
        // mods nuevos (activado por defecto?)
        DB.put("coordBiome", true); DB.put("fps", false); DB.put("cps", false); DB.put("potions", true); DB.put("scoreboard", false);
        DB.put("keystrokes", false); DB.put("ksMove", true); DB.put("ksClicks", true); DB.put("ksSpace", true); DB.put("ksShadow", false); DB.put("ksBorder", false); DB.put("ksAnimate", true);
        DF.put("ksBox", 22f); DI.put("ksText", 0xFFFFFFFF); DI.put("ksTextP", 0xFF000000); DI.put("ksBg", 0x6F000000); DI.put("ksBgP", 0x6FFFFFFF); DI.put("ksBorderC", 0xFFFFFFFF);
        DB.put("armor", false); DB.put("armHelm", true); DB.put("armChest", true); DB.put("armLegs", true); DB.put("armBoots", true); DB.put("armHeld", true); DB.put("armBar", true); DB.put("armCount", true); DB.put("armShadow", true); DB.put("armBg", false);
        DI.put("armMode", 0); DI.put("armDmg", 0); DI.put("armHigh", 0xFF55FF55); DI.put("armMid", 0xFFFFFF55); DI.put("armLow", 0xFFFF5555);
        DB.put("clock", false); DB.put("cl24", false); DB.put("clAmPm", true); DB.put("clShadow", true); DB.put("clBg", true); DI.put("clColor", 0xFFFFFFFF);
        DB.put("potcount", false); DB.put("pcShadow", true); DB.put("pcBg", true); DI.put("pcType", 0); DI.put("pcColor", 0xFFFFFFFF);
        DB.put("autotext", true);
        DB.put("freelook", true); DB.put("flInvPitch", false); DB.put("flInvYaw", false); DB.put("flToggle", false); DI.put("flMode", 1);
        DB.put("cooldowns", true); DB.put("zoom", true); DB.put("lighting", false); DB.put("time", false);
        // hud
        DB.put("bg_fps", true); DB.put("bg_cps", true); DB.put("bg_potions", true);
        // sneak / sprint
        DB.put("toggleSneak", false);
        // scoreboard
        DB.put("sbHideNums", false); DB.put("sbHide", false); DB.put("sbShadow", false); DB.put("sbBorder", false);
        DI.put("sbBg", 0x50000000); DI.put("sbHeader", 0x60000000); DI.put("sbBorderCol", 0x9F000000);
        // cooldowns
        DI.put("cdMode", 0);
        DI.put("cdStart", 0x99595959); DI.put("cdEnd", 0xFFE5E5E5); DI.put("cdEdge", 0xFF404040); DI.put("cdText", 0xFFFFFFFF);
        // zoom
        DB.put("zoomToggle", false); DB.put("zoomSmoothCam", true); DB.put("zoomSmooth", true); DB.put("zoomScroll", false);
        DF.put("zoomScrollSpeed", 1f); DF.put("zoomLevel", 4f); DF.put("zoomSens", 1f);
        // lighting
        DB.put("fullBright", true); DF.put("boost", 1f);
        // time changer
        DB.put("timeReal", false); DB.put("timePassage", false); DF.put("timeValue", 6000f);
    }

    private static final int[] PAL = {0xFF55FF, 0x55FFFF, 0xFFAA00, 0x55FF55, 0xFF5555, 0xFFFF55};
    private static final Pattern CH1 = Pattern.compile("\\[\\s*(-?\\d{1,7})\\s*,\\s*(-?\\d{1,4})\\s*,\\s*(-?\\d{1,7})\\s*\\]");
    private static final Pattern CH2 = Pattern.compile("X:\\s*(-?\\d{1,7})[, ]+Y:\\s*(-?\\d{1,4})[, ]+Z:\\s*(-?\\d{1,7})", Pattern.CASE_INSENSITIVE);

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    Data d = new Data();
    private File file;
    boolean sprintOn = true;
    KeyBinding kMenu, kSprint, kWpMenu, kWpCreate, kWpToggle, kZoom, kFullBright, kTimeUp, kTimeDown, kSneak, kFreelook, kEmote, kAt1, kAt2, kAt3, kAt4, kAt5, kNtAll, kNtPl;
    KeyBinding[] keys;
    Features feat;
    private volatile boolean needReg = false;
    private int regTimer = 0;
    private boolean dead = false;

    // ---------------------------------------------------------------- inicio
    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        I = this;
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        dir.mkdirs();
        file = new File(dir, "noctur_client.json");
        Apollo.logFile = new File(dir, "noctur_apollo.log");
        load();
        Apollo.zigzag = d.zigzag;
        Accounts.init(dir);

        kMenu = new KeyBinding("Menu de Noctur", Keyboard.KEY_RSHIFT, "Noctur Client");
        kSprint = new KeyBinding("Alternar sprint", Keyboard.KEY_R, "Noctur Client");
        kWpMenu = new KeyBinding("Menu de waypoints", Keyboard.KEY_M, "Noctur Client");
        kWpCreate = new KeyBinding("Crear waypoint", Keyboard.KEY_N, "Noctur Client");
        kWpToggle = new KeyBinding("Mostrar/ocultar waypoints", Keyboard.KEY_NONE, "Noctur Client");
        kZoom = new KeyBinding("Zoom", Keyboard.KEY_V, "Noctur Client");
        kFullBright = new KeyBinding("Full Bright", Keyboard.KEY_NONE, "Noctur Client");
        kTimeUp = new KeyBinding("Subir la hora", Keyboard.KEY_RBRACKET, "Noctur Client");
        kTimeDown = new KeyBinding("Bajar la hora", Keyboard.KEY_LBRACKET, "Noctur Client");
        kSneak = new KeyBinding("Toggle Sneak", Keyboard.KEY_NONE, "Noctur Client");
        kFreelook = new KeyBinding("Freelook", Keyboard.KEY_LMENU, "Noctur Client");
        kEmote = new KeyBinding("Emotes", Keyboard.KEY_B, "Noctur Client");
        kAt1 = new KeyBinding("Auto Text 1", Keyboard.KEY_NONE, "Noctur Client");
        kAt2 = new KeyBinding("Auto Text 2", Keyboard.KEY_NONE, "Noctur Client");
        kAt3 = new KeyBinding("Auto Text 3", Keyboard.KEY_NONE, "Noctur Client");
        kAt4 = new KeyBinding("Auto Text 4", Keyboard.KEY_NONE, "Noctur Client");
        kAt5 = new KeyBinding("Auto Text 5", Keyboard.KEY_NONE, "Noctur Client");
        kNtAll = new KeyBinding("Toggle All Nametags", Keyboard.KEY_NONE, "Noctur Client");
        kNtPl = new KeyBinding("Toggle Player Nametags", Keyboard.KEY_NONE, "Noctur Client");
        keys = new KeyBinding[]{kMenu, kSprint, kWpMenu, kWpCreate, kWpToggle, kZoom, kFullBright, kTimeUp, kTimeDown, kSneak, kFreelook, kEmote, kAt1, kAt2, kAt3, kAt4, kAt5, kNtAll, kNtPl};
        for (int i = 5; i < keys.length; i++) ClientRegistry.registerKeyBinding(keys[i]);
        ClientRegistry.registerKeyBinding(kMenu);
        ClientRegistry.registerKeyBinding(kSprint);
        ClientRegistry.registerKeyBinding(kWpMenu);
        ClientRegistry.registerKeyBinding(kWpCreate);
        ClientRegistry.registerKeyBinding(kWpToggle);

        ClientCommandHandler.instance.registerCommand(new Cmd("wp"));
        ClientCommandHandler.instance.registerCommand(new Cmd("team"));
        ClientCommandHandler.instance.registerCommand(new Cmd("noctur"));

        // Respaldo: canales FML (se usan solo si no pude engancharme a la red).
        FMLEventChannel lunar = NetworkRegistry.INSTANCE.newEventDrivenChannel("lunar:apollo");
        lunar.register(this);
        FMLEventChannel json = NetworkRegistry.INSTANCE.newEventDrivenChannel("apollo:json");
        json.register(this);

        try { org.lwjgl.opengl.Display.setTitle("Noctur Client 1.8.9"); } catch (Throwable t) { }
        FMLCommonHandler.instance().bus().register(new Freelook());
        FMLCommonHandler.instance().bus().register(new AutoText());
        MinecraftForge.EVENT_BUS.register(new Crosshair());
        FMLCommonHandler.instance().bus().register(new Sync());
        MinecraftForge.EVENT_BUS.register(new Nametags());
        FMLCommonHandler.instance().bus().register(new Nametags.Tick());
        FMLCommonHandler.instance().bus().register(new Visuals17());
        Cosmetics cos = new Cosmetics();
        FMLCommonHandler.instance().bus().register(cos);
        MinecraftForge.EVENT_BUS.register(cos);
        feat = new Features(this);
        MinecraftForge.EVENT_BUS.register(feat);
        FMLCommonHandler.instance().bus().register(feat);
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
        Apollo.log("Noctur Client 0.4.22 cargado.");
    }

    private void load() {
        try {
            if (file.exists()) {
                FileReader r = new FileReader(file);
                Data x = gson.fromJson(r, Data.class);
                r.close();
                if (x != null) {
                    d = x;
                    if (d.wps == null) d.wps = new HashMap<String, List<Waypoint>>();
                    if (d.team == null) d.team = new ArrayList<String>();
                    if (d.ns == null) d.ns = new HashMap<String, String>();
                    d.nb.put("cosVamp", false); d.nb.put("cosShark", false);   // outfits eliminados
                }
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    void save() {
        try {
            FileWriter w = new FileWriter(file);
            gson.toJson(d, w);
            w.close();
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    private String key() {
        ServerData sd = Minecraft.getMinecraft().getCurrentServerData();
        return sd == null ? "singleplayer" : sd.serverIP.toLowerCase();
    }

    List<Waypoint> wps() {
        List<Waypoint> l = d.wps.get(key());
        if (l == null) {
            l = new ArrayList<Waypoint>();
            d.wps.put(key(), l);
        }
        return l;
    }

    void addWp(String name, int x, int y, int z) {
        List<Waypoint> l = wps();
        if (name.equalsIgnoreCase("chat")) name = "Chat" + (l.size() + 1);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).name.equalsIgnoreCase(name)) l.remove(i);
        l.add(new Waypoint(name, x, y, z, PAL[l.size() % PAL.length]));
        save();
    }

    void addHere() {
        EntityPlayerSP p = Minecraft.getMinecraft().thePlayer;
        if (p == null) return;
        int n = wps().size() + 1;
        addWp("WP" + n, (int) Math.floor(p.posX), (int) Math.floor(p.posY), (int) Math.floor(p.posZ));
        msg(p, "Waypoint WP" + n + " creado.");
    }

    // ---------------------------------------------------------------- opciones (para el menu)
    boolean getB(String k) {
        if (k.equals("sprint")) return d.sprint;
        if (k.equals("coords")) return d.coords;
        if (k.equals("waypoints")) return d.waypoints;
        if (k.equals("teams")) return d.teams;
        if (k.equals("apollo")) return d.apollo;
        if (k.equals("addFromChat")) return d.addFromChat;
        if (k.equals("confirmDelete")) return d.confirmDelete;
        if (k.equals("deathWp")) return d.deathWp;
        if (k.equals("beams")) return d.beams;
        if (k.equals("boxBorders")) return d.boxBorders;
        if (k.equals("textShadow")) return d.textShadow;
        if (k.equals("highlightBlock")) return d.highlightBlock;
        if (k.equals("showDistance")) return d.showDistance;
        if (k.equals("onlyNear")) return d.onlyNear;
        if (k.equals("coordDir")) return d.coordDir;
        if (k.equals("coordBg")) return d.coordBg;
        if (k.equals("teamDist")) return d.teamDist;
        if (k.equals("teamChevron")) return d.teamChevron;
        if (k.equals("zigzag")) return d.zigzag;
        Boolean b = d.nb.get(k);
        if (b == null) b = DB.get(k);
        return b != null && b;
    }

    void setB(String k, boolean v) {
        if (k.equals("sprint")) d.sprint = v;
        else if (k.equals("coords")) d.coords = v;
        else if (k.equals("waypoints")) d.waypoints = v;
        else if (k.equals("teams")) d.teams = v;
        else if (k.equals("apollo")) d.apollo = v;
        else if (k.equals("addFromChat")) d.addFromChat = v;
        else if (k.equals("confirmDelete")) d.confirmDelete = v;
        else if (k.equals("deathWp")) d.deathWp = v;
        else if (k.equals("beams")) d.beams = v;
        else if (k.equals("boxBorders")) d.boxBorders = v;
        else if (k.equals("textShadow")) d.textShadow = v;
        else if (k.equals("highlightBlock")) d.highlightBlock = v;
        else if (k.equals("showDistance")) d.showDistance = v;
        else if (k.equals("onlyNear")) d.onlyNear = v;
        else if (k.equals("coordDir")) d.coordDir = v;
        else if (k.equals("coordBg")) d.coordBg = v;
        else if (k.equals("teamDist")) d.teamDist = v;
        else if (k.equals("teamChevron")) d.teamChevron = v;
        else if (k.equals("zigzag")) { d.zigzag = v; Apollo.zigzag = v; }
        else d.nb.put(k, v);
    }

    int getI(String k) {
        Integer v = d.ni.get(k);
        if (v == null) v = DI.get(k);
        return v == null ? 0 : v;
    }

    void setI(String k, int v) { d.ni.put(k, v); }

    String getS(String k) { String v = d.ns.get(k); return v == null ? (k.equals("at1") ? "gg" : "") : v; }

    void setS(String k, String v) { d.ns.put(k, v); }

    float getF(String k) {
        if (k.equals("boxPadding")) return d.boxPadding;
        if (k.equals("labelScale")) return d.labelScale;
        if (k.equals("lineWidth")) return d.lineWidth;
        if (k.startsWith("s_")) return Hud.pos(k.substring(2)).s;
        Float f = d.nf.get(k);
        if (f == null) f = DF.get(k);
        return f == null ? 0f : f;
    }

    void setF(String k, float v) {
        if (k.equals("boxPadding")) d.boxPadding = v;
        else if (k.equals("labelScale")) d.labelScale = v;
        else if (k.equals("lineWidth")) d.lineWidth = v;
        else if (k.startsWith("s_")) Hud.pos(k.substring(2)).s = v;
        else d.nf.put(k, v);
    }

    // ---------------------------------------------------------------- Apollo (red)
    /** Todo paquete "plugin message" que llega del servidor pasa por aca. */
    void onPayload(String ch, byte[] b) {
        if (ch == null) return;
        Apollo.count(ch);
        if (!d.apollo) return;
        if ("lunar:apollo".equals(ch)) Apollo.handleProto(b);
        else if ("apollo:json".equals(ch)) Apollo.handleJson(b);
    }

    /** Se engancha al pipeline de Netty: ve cada paquete del servidor, sin depender de Forge. */
    private static class ApolloHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            try {
                String ch = null;
                byte[] b = null;
                if (msg instanceof S3FPacketCustomPayload) {
                    S3FPacketCustomPayload p = (S3FPacketCustomPayload) msg;
                    PacketBuffer pb = p.getBufferData();
                    ch = p.getChannelName();
                    b = new byte[pb.readableBytes()];
                    pb.getBytes(pb.readerIndex(), b);
                } else if (msg instanceof FMLProxyPacket) {
                    FMLProxyPacket p = (FMLProxyPacket) msg;
                    ByteBuf pb = p.payload();
                    ch = p.channel();
                    b = new byte[pb.readableBytes()];
                    pb.getBytes(pb.readerIndex(), b);
                }
                if (ch != null && I != null) I.onPayload(ch, b);
            } catch (Throwable t) {
                Apollo.log("Error en el enganche de red: " + t);
            }
            ctx.fireChannelRead(msg);
        }
    }

    @SubscribeEvent
    public void apolloPacket(FMLNetworkEvent.ClientCustomPacketEvent e) {
        try {
            if (Apollo.hooked) return;
            ByteBuf buf = e.packet.payload();
            byte[] b = new byte[buf.readableBytes()];
            buf.getBytes(buf.readerIndex(), b);
            onPayload(e.packet.channel(), b);
        } catch (Exception ex) {
            Apollo.log("Error en paquete: " + ex);
        }
    }

    @SubscribeEvent
    public void connected(FMLNetworkEvent.ClientConnectedToServerEvent e) {
        Apollo.reset();
        needReg = true;
        regTimer = 0;
        try {
            ChannelPipeline pl = e.manager.channel().pipeline();
            if (pl.get("noctur_apollo") == null) {
                ApolloHandler h = new ApolloHandler();
                try {
                    pl.addAfter("decoder", "noctur_apollo", h);
                } catch (Exception ex) {
                    pl.addBefore("packet_handler", "noctur_apollo", h);
                }
            }
            Apollo.hooked = true;
            Apollo.log("Enganchado a la red. Pipeline: " + pl.names());
        } catch (Throwable t) {
            Apollo.hooked = false;
            Apollo.log("No pude engancharme a la red (uso canales FML): " + t);
        }
    }

    @SubscribeEvent
    public void disconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        Apollo.reset();
        Apollo.hooked = false;
        needReg = false;
    }

    /** Le avisa al servidor que este cliente entiende Apollo (igual que Lunar Client). */
    void registerChannels() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.getNetHandler() == null) return;
            byte[] payload = "lunar:apollo\u0000apollo:json".getBytes(Apollo.UTF8);
            mc.getNetHandler().addToSendQueue(new C17PacketCustomPayload("REGISTER", new PacketBuffer(Unpooled.wrappedBuffer(payload))));
            Apollo.regSent++;
            Apollo.log("Registro de canales enviado (" + Apollo.regSent + ").");
        } catch (Exception ex) {
            Apollo.log("No pude registrar los canales: " + ex);
        }
    }

    List<String> diag() {
        List<String> l = new ArrayList<String>();
        l.add("Apollo: " + (d.apollo ? "activado" : "DESACTIVADO"));
        l.add("Enganche de red: " + (Apollo.hooked ? "ok" : "no instalado (uso canal de Forge)"));
        l.add("Registro enviado al servidor: " + Apollo.regSent + " vez/veces");
        Integer a = Apollo.channels.get("lunar:apollo"), j = Apollo.channels.get("apollo:json");
        l.add("Paquetes recibidos  lunar:apollo=" + (a == null ? 0 : a) + "  apollo:json=" + (j == null ? 0 : j));
        l.add("Ultimo mensaje: " + Apollo.last);
        l.add("Waypoints del servidor: " + Apollo.waypoints.size() + "   Miembros de team: " + Apollo.team.size());
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> en : Apollo.channels.entrySet()) {
            String k = en.getKey();
            if (k.equals("lunar:apollo") || k.equals("apollo:json")) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(k).append(" x").append(en.getValue());
        }
        int n = 0;
        for (Apollo.Wp w : Apollo.waypoints.values()) {
            if (n++ >= 5) break;
            l.add("  - " + w.name + " en " + (int) w.X() + ", " + (int) w.Y() + ", " + (int) w.Z());
        }
        l.add("Otros canales del servidor: " + (sb.length() == 0 ? "(ninguno)" : sb.toString()));
        return l;
    }

    // ---------------------------------------------------------------- teclas y sprint
    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null) return;
        if (needReg && mc.getNetHandler() != null) {
            regTimer++;
            // a los 20 ticks (1 s) y otra vez a los 10 s por si el plugin del servidor cargo tarde
            if (regTimer == 20 || regTimer == 200) {
                if (d.apollo) registerChannels();
            }
            if (regTimer > 200) needReg = false;
        }
        if (mc.currentScreen instanceof GuiGameOver) {
            if (!dead) {
                dead = true;
                if (d.deathWp && d.waypoints) {
                    addWp("Muerte", (int) Math.floor(p.posX), (int) Math.floor(p.posY), (int) Math.floor(p.posZ));
                }
            }
        } else {
            dead = false;
        }
        if (mc.currentScreen == null) {
            if (kMenu.isPressed()) mc.displayGuiScreen(new LunarGui(0, null));
            if (kEmote.isPressed()) mc.displayGuiScreen(new EmoteWheel());
            if (Emotes.active() && Emotes.fromWorld && (p.isSneaking() || Math.abs(p.posX - p.prevPosX) + Math.abs(p.posZ - p.prevPosZ) > 0.02 || p.motionY > 0.1)) Emotes.stop();
            if (kWpMenu.isPressed()) mc.displayGuiScreen(new LunarGui(2, null));
            if (kSprint.isPressed() && d.sprint) sprintOn = !sprintOn;
            if (kWpCreate.isPressed() && d.waypoints) addHere();
            if (kWpToggle.isPressed()) {
                d.waypoints = !d.waypoints;
                save();
                msg(p, "Waypoints " + (d.waypoints ? "activados" : "ocultos") + ".");
            }
        }
        if (d.sprint && sprintOn && mc.gameSettings.keyBindForward.isKeyDown() && !p.isSneaking()
                && !p.isUsingItem() && !p.isCollidedHorizontally && p.getFoodStats().getFoodLevel() > 6) {
            p.setSprinting(true);
        }
    }

    // ---------------------------------------------------------------- pantalla de inicio
    @SubscribeEvent
    public void openGui(GuiOpenEvent e) {
        if (e.gui != null && e.gui.getClass() == GuiMainMenu.class) {
            e.gui = new NocturMenu();
            closeSplash();
        }
    }

    /** Cierra la pantalla de carga de Noctur (la crea NocturSplash.jar, si esta). */
    static void closeSplash() {
        try {
            Class.forName("com.noctur.splash.SplashCore").getMethod("close").invoke(null);
        } catch (Throwable t) {
            // sin pantalla de carga: nada que cerrar
        }
    }

    /** Pausa: "Mod Options..." pasa a ser "Noctur Options..." y abre el menu de Noctur (HUD). */
    @SubscribeEvent
    public void pauseInit(GuiScreenEvent.InitGuiEvent.Post e) {
        if (!(e.gui instanceof GuiIngameMenu)) return;
        for (Object o : e.buttonList) {
            GuiButton b = (GuiButton) o;
            if (b.id == 12 || "Mod Options...".equals(b.displayString)) b.displayString = "Noctur Options...";
        }
    }

    @SubscribeEvent
    public void pauseClick(GuiScreenEvent.ActionPerformedEvent.Pre e) {
        if (e.gui instanceof GuiIngameMenu && e.button != null && (e.button.id == 12 || "Noctur Options...".equals(e.button.displayString))) {
            e.setCanceled(true);
            Minecraft.getMinecraft().displayGuiScreen(new LunarGui(0, null));
        }
    }

    // ---------------------------------------------------------------- chat -> waypoint
    @SubscribeEvent
    public void chat(ClientChatReceivedEvent e) {
        try {
            if (!d.addFromChat || !d.waypoints || e.message == null || e.type == 2) return;
            String t = EnumChatFormatting.getTextWithoutFormattingCodes(e.message.getUnformattedText());
            if (t == null) return;
            Matcher m = CH1.matcher(t);
            if (!m.find()) {
                m = CH2.matcher(t);
                if (!m.find()) return;
            }
            String cmd = "/wp add chat " + m.group(1) + " " + m.group(2) + " " + m.group(3);
            ChatComponentText btn = new ChatComponentText(" [+ Waypoint]");
            btn.setChatStyle(new ChatStyle().setColor(EnumChatFormatting.LIGHT_PURPLE)
                    .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
            e.message.appendSibling(btn);
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- HUD
    private static String dirLetter(EnumFacing f) {
        switch (f) {
            case NORTH: return "N";
            case SOUTH: return "S";
            case EAST: return "E";
            default: return "O";
        }
    }

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.TEXT) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null || mc.gameSettings.showDebugInfo) return;
        if (mc.currentScreen instanceof LunarGui.HudEditor) return;
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
        Hud.renderAll(sr.getScaledWidth(), sr.getScaledHeight());
    }

    // ---------------------------------------------------------------- mundo: waypoints y teams
    @SubscribeEvent
    public void world(RenderWorldLastEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity v = mc.getRenderViewEntity();
        if (mc.theWorld == null || mc.thePlayer == null || v == null) return;
        float pt = e.partialTicks;
        double px = v.lastTickPosX + (v.posX - v.lastTickPosX) * pt;
        double py = v.lastTickPosY + (v.posY - v.lastTickPosY) * pt;
        double pz = v.lastTickPosZ + (v.posZ - v.lastTickPosZ) * pt;

        if (d.waypoints) {
            for (Waypoint w : new ArrayList<Waypoint>(wps())) {
                if (w.visible) drawWaypoint(w.name, w.x, w.y, w.z, w.color, px, py, pz);
            }
            if (d.apollo) {
                for (Apollo.Wp w : new ArrayList<Apollo.Wp>(Apollo.waypoints.values())) {
                    if (Apollo.hidden.contains(w.name)) continue;
                    String ww = w.world, cw = Apollo.world;
                    if (ww != null && ww.length() > 0 && cw != null && cw.length() > 0 && !ww.equalsIgnoreCase(cw)) continue;
                    drawWaypoint(w.name, Math.floor(w.X()), Math.floor(w.Y()), Math.floor(w.Z()), w.color, px, py, pz);
                }
            }
        }

        if (d.teams) {
            for (EntityPlayer o : new ArrayList<EntityPlayer>(mc.theWorld.playerEntities)) {
                if (o == mc.thePlayer || !d.team.contains(o.getName().toLowerCase())) continue;
                drawMarker(o, 0x55FFFF, pt, px, py, pz);
            }
            if (d.apollo) {
                for (Apollo.Member m : new ArrayList<Apollo.Member>(Apollo.team.values())) {
                    EntityPlayer ep = mc.theWorld.getPlayerEntityByUUID(m.id);
                    if (ep == mc.thePlayer) continue;
                    if (ep != null) {
                        drawMarker(ep, m.color, pt, px, py, pz);
                    } else if (m.hasLoc) {
                        double dx = m.x - px, dy = m.y + 2.4 - py, dz = m.z - pz;
                        String nm = m.name != null ? m.name : "Compa\u00f1ero";
                        if (d.teamDist) nm += " [" + (int) Math.sqrt(dx * dx + dy * dy + dz * dz) + "m]";
                        label(dx, dy, dz, nm, m.color, d.teamChevron, false);
                    }
                }
            }
        }
    }

    private boolean lookingNear(double dx, double dy, double dz) {
        EntityPlayerSP p = Minecraft.getMinecraft().thePlayer;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-3) return true;
        Vec3 l = p.getLook(1.0F);
        double dot = (l.xCoord * dx + l.yCoord * dy + l.zCoord * dz) / len;
        return dot > 0.985;
    }

    private void drawWaypoint(String name, double bx, double by, double bz, int color, double px, double py, double pz) {
        double dx = bx + 0.5 - px, dy = by - py, dz = bz + 0.5 - pz;
        int dist = (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d.beams) beam(dx, dy, dz, color);
        if (d.highlightBlock) outline(dx - 0.5, dy, dz - 0.5, color, d.lineWidth);
        if (d.onlyNear && !lookingNear(dx, dy + 1, dz)) return;
        String t = d.showDistance ? name + " [" + dist + "m]" : name;
        label(dx, dy + 1.8, dz, t, color, false, true);
    }

    private void drawMarker(EntityPlayer o, int color, float pt, double px, double py, double pz) {
        double dx = o.lastTickPosX + (o.posX - o.lastTickPosX) * pt - px;
        double dy = o.lastTickPosY + (o.posY - o.lastTickPosY) * pt - py + o.height + 0.7;
        double dz = o.lastTickPosZ + (o.posZ - o.lastTickPosZ) * pt - pz;
        String t = o.getName();
        if (d.teamDist) t += " [" + (int) o.getDistanceToEntity(Minecraft.getMinecraft().thePlayer) + "m]";
        label(dx, dy, dz, t, color, d.teamChevron, false);
    }

    private static void vert(WorldRenderer wr, double x, double y, double z, int r, int g, int b, int a) {
        wr.pos(x, y, z).color(r, g, b, a).endVertex();
    }

    /** Haz de luz vertical. */
    private void beam(double x, double y, double z, int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        double h = 256, w = 0.12;
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.depthMask(false);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        vert(wr, x - w, y, z, r, g, b, 150); vert(wr, x + w, y, z, r, g, b, 150);
        vert(wr, x + w, y + h, z, r, g, b, 60); vert(wr, x - w, y + h, z, r, g, b, 60);
        vert(wr, x, y, z - w, r, g, b, 150); vert(wr, x, y, z + w, r, g, b, 150);
        vert(wr, x, y + h, z + w, r, g, b, 60); vert(wr, x, y + h, z - w, r, g, b, 60);
        t.draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    /** Contorno del bloque del waypoint. */
    private void outline(double x, double y, double z, int rgb, float width) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        double x2 = x + 1, y2 = y + 1, z2 = z + 1;
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GL11.glLineWidth(width);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        double[][] c = {{x, y, z}, {x2, y, z}, {x2, y, z2}, {x, y, z2}, {x, y2, z}, {x2, y2, z}, {x2, y2, z2}, {x, y2, z2}};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] ed : edges) {
            vert(wr, c[ed[0]][0], c[ed[0]][1], c[ed[0]][2], r, g, b, 230);
            vert(wr, c[ed[1]][0], c[ed[1]][1], c[ed[1]][2], r, g, b, 230);
        }
        t.draw();
        GL11.glLineWidth(1f);
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    private static void frame(int x1, int y1, int x2, int y2, int argb) {
        Gui.drawRect(x1, y1, x2, y1 + 1, argb);
        Gui.drawRect(x1, y2 - 1, x2, y2, argb);
        Gui.drawRect(x1, y1, x1 + 1, y2, argb);
        Gui.drawRect(x2 - 1, y1, x2, y2, argb);
    }

    /** Cartel de texto que siempre mira a la camara, visible a traves de paredes. */
    private void label(double dx, double dy, double dz, String text, int color, boolean chevron, boolean wpStyle) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderManager rm = mc.getRenderManager();
        FontRenderer fr = mc.fontRendererObj;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double lim = 48;
        if (dist > lim) {
            double k = lim / dist;
            dx *= k; dy *= k; dz *= k;
            dist = lim;
        }
        float scale = wpStyle ? d.labelScale : 1f;
        float s = 0.0034f * (float) Math.max(dist, 2.0) * scale;
        int pad = wpStyle ? Math.max(1, Math.round(d.boxPadding / 2f)) : 2;
        GlStateManager.pushMatrix();
        GlStateManager.translate(dx, dy, dz);
        GlStateManager.rotate(-rm.playerViewY, 0f, 1f, 0f);
        GlStateManager.rotate(rm.playerViewX, 1f, 0f, 0f);
        GlStateManager.scale(-s, -s, s);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int w = fr.getStringWidth(text) / 2;
        Gui.drawRect(-w - pad - 1, -pad - 1, w + pad + 1, 8 + pad, 0x90000000);
        if (!wpStyle || d.boxBorders) frame(-w - pad - 1, -pad - 1, w + pad + 1, 8 + pad, 0xFF000000 | color);
        if (!wpStyle || d.textShadow) fr.drawStringWithShadow(text, -w, 0, 0xFF000000 | color);
        else fr.drawString(text, -w, 0, 0xFF000000 | color);
        if (chevron) {
            for (int i = 0; i < 5; i++) Gui.drawRect(-5 + i, 14 + i * 2, 6 - i, 16 + i * 2, 0xFF000000 | color);
        }
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    // ---------------------------------------------------------------- comandos
    static void msg(ICommandSender s, String t) {
        s.addChatMessage(new ChatComponentText(EnumChatFormatting.LIGHT_PURPLE + "[Noctur] " + EnumChatFormatting.WHITE + t));
    }

    private class Cmd extends CommandBase {
        private final String name;

        Cmd(String n) { name = n; }

        public String getCommandName() { return name; }

        public String getCommandUsage(ICommandSender s) {
            if (name.equals("wp")) return "/wp add <nombre> [x y z] | del <nombre> | toggle <nombre> | list";
            if (name.equals("team")) return "/team add <jugador> | remove <jugador> | list | clear";
            return "/noctur apollo | /noctur register";
        }

        public int getRequiredPermissionLevel() { return 0; }

        public boolean canCommandSenderUseCommand(ICommandSender s) { return true; }

        public void processCommand(ICommandSender s, String[] a) throws CommandException {
            if (a.length == 0) {
                if (name.equals("noctur")) {
                    Minecraft.getMinecraft().displayGuiScreen(new LunarGui(0, null));
                } else {
                    msg(s, getCommandUsage(s));
                }
                return;
            }
            String sub = a[0].toLowerCase();
            EntityPlayerSP p = Minecraft.getMinecraft().thePlayer;
            if (name.equals("noctur")) {
                if (sub.equals("register")) {
                    registerChannels();
                    msg(s, "Registro de Apollo reenviado.");
                } else {
                    for (String l : diag()) msg(s, l);
                }
                return;
            }
            if (name.equals("wp")) {
                List<Waypoint> l = wps();
                if (sub.equals("add") && a.length >= 2) {
                    int x = (int) Math.floor(p.posX), y = (int) Math.floor(p.posY), z = (int) Math.floor(p.posZ);
                    if (a.length >= 5) {
                        try {
                            x = Integer.parseInt(a[2]);
                            y = Integer.parseInt(a[3]);
                            z = Integer.parseInt(a[4]);
                        } catch (NumberFormatException ex) {
                            msg(s, "Las coordenadas deben ser numeros.");
                            return;
                        }
                    }
                    addWp(a[1], x, y, z);
                    msg(s, "Waypoint " + a[1] + " en " + x + " " + y + " " + z);
                } else if ((sub.equals("del") || sub.equals("toggle")) && a.length >= 2) {
                    for (int i = 0; i < l.size(); i++) {
                        if (l.get(i).name.equalsIgnoreCase(a[1])) {
                            if (sub.equals("del")) {
                                l.remove(i);
                                msg(s, "Waypoint borrado.");
                            } else {
                                l.get(i).visible = !l.get(i).visible;
                                msg(s, l.get(i).visible ? "Visible." : "Oculto.");
                            }
                            save();
                            return;
                        }
                    }
                    msg(s, "No existe ese waypoint.");
                } else if (sub.equals("list")) {
                    if (l.isEmpty()) msg(s, "No tenes waypoints aca.");
                    for (Waypoint w : l) msg(s, w.name + ": " + w.x + " " + w.y + " " + w.z + (w.visible ? "" : " (oculto)"));
                } else {
                    msg(s, getCommandUsage(s));
                }
            } else {
                if (sub.equals("add") && a.length >= 2) {
                    String n = a[1].toLowerCase();
                    if (!d.team.contains(n)) d.team.add(n);
                    save();
                    msg(s, a[1] + " agregado al team.");
                } else if (sub.equals("remove") && a.length >= 2) {
                    d.team.remove(a[1].toLowerCase());
                    save();
                    msg(s, a[1] + " quitado del team.");
                } else if (sub.equals("clear")) {
                    d.team.clear();
                    save();
                    msg(s, "Team vaciado.");
                } else if (sub.equals("list")) {
                    msg(s, d.team.isEmpty() ? "El team esta vacio." : "Team: " + d.team);
                } else {
                    msg(s, getCommandUsage(s));
                }
            }
        }
    }
}
