package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Menu de Noctur Client con el estilo de Lunar: MODS / SETTINGS / WAYPOINTS. */
public class LunarGui extends GuiScreen {

    // colores
    private static final int PANEL = 0xF2101018, EDGE = 0xFF2C2C3E, SOFT = 0xFF1B1B28, SOFT2 = 0xFF262637;
    private static final int PURPLE = 0xFFB86BFF, BLUE = 0xFF3F8CFF, BLUE_D = 0xFF223A66;
    private static final int GREEN = 0xFF1FAE6B, RED = 0xFFD2365A, TXT = 0xFFFFFFFF, DIM = 0xFF9A9AB0;
    private static final ResourceLocation LOGO = new ResourceLocation("nocturclient", "textures/logo.png");

    // acciones
    private static final int A_TAB = 1, A_CLOSE = 2, A_FILTER = 3, A_OPEN = 4, A_TOGGLE_MOD = 5, A_BACK = 6, A_TGL = 7,
            A_KEY = 8, A_CREATE = 9, A_WP_VIS = 10, A_WP_DEL = 11, A_SRV_VIS = 12, A_HUD = 13, A_REG = 14, A_TEAM_DEL = 15,
            A_SEARCH = 16, A_COL = 17, A_CYC = 18, A_COS = 19, A_VIEW = 20, A_EMO = 21, A_CAT = 22, A_TXT = 23;

    private static class Hit {
        int x, y, w, h, id;
        String s;
        int n;
        // slider
        boolean slider;
        float min, max;
    }

    private static final String[][] MODS = {
            // id, nombre, categoria
            {"sprint", "Toggle Sprint", "MECHANIC"},
            {"coords", "Coordinates", "HUD"},
            {"waypoints", "Waypoints", "SERVER"},
            {"teams", "Teams", "SERVER"},
            {"fps", "FPS", "HUD"},
            {"cps", "CPS", "HUD"},
            {"keystrokes", "Keystrokes", "HUD"},
            {"armor", "Armor Status", "HUD"},
            {"potcount", "Potion Counter", "HUD"},
            {"potions", "Potion Effects", "HUD"},
            {"scoreboard", "Scoreboard", "HUD"},
            {"cooldowns", "Cooldowns", "SERVER"},
            {"zoom", "Zoom", "MECHANIC"},
            {"crosshair", "Crosshair", "HUD"},
            {"nametags", "Nametags", "HUD"},
            {"visuals17", "1.7 Visuals", "MECHANIC"},
            {"clock", "Clock", "HUD"},
            {"autotext", "Auto Text", "MECHANIC"},
            {"freelook", "Freelook", "MECHANIC"},
            {"lighting", "Lighting", "MECHANIC"},
            {"time", "Time Changer", "MECHANIC"},
    };

    private static final int[] PRESETS = {0x50000000, 0x60000000, 0x9F000000, 0xFF000000, 0xFFFFFFFF, 0xFFE5E5E5, 0x99595959,
            0xFF404040, 0xFFB86BFF, 0xFF3F8CFF, 0xFF1FAE6B, 0xFFD2365A, 0xFFFFC857, 0xFFFF8A00};
    private static final String[] CDMODES = {"Vertical", "Horizontal"};

    private final NocturMod m = NocturMod.I;
    private int tab;
    private String page;
    private String filter = "ALL";
    private int scroll, contentH;
    private String q = "";
    private boolean qFocus;
    private final List<Hit> hits = new ArrayList<Hit>();
    private Hit dragging;
    private KeyBinding listening;
    private String confirmDel;
    private int px, py, pw, ph, cx, cy, cw, ch;
    private int clipX, clipY, clipW, clipH;
    private boolean clipOn;
    private float yaw = 160f;
    private boolean prevDrag;
    private int prevX0, prevY0, prevW0, prevH0, lastMx;

    public LunarGui(int tab, String page) {
        this.tab = tab;
        if (tab == 4) { this.tab = 3; lockCat = 0; }
        if (tab == 5) { this.tab = 3; lockCat = 2; }
        this.page = page;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        layout();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (!Emotes.fromWorld) Emotes.stop();
        m.save();
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private int top;

    private void layout() {
        top = height >= 270 ? 70 : 0;           // espacio para el logo grande arriba (estilo Lunar)
        pw = Math.min(width - 16, tab == 3 ? 800 : 720);
        ph = Math.min(height - top - 10, 400);
        px = (width - pw) / 2;
        py = top + Math.max(2, (height - top - ph) / 2);
        int sb = tab == 3 ? 12 : 134;   // cosmeticos y vestimenta usan todo el ancho
        cx = px + sb;
        cy = py + 48;
        cw = pw - sb - 12;
        ch = ph - 48 - 10;
    }

    // ------------------------------------------------------------------ helpers de dibujo
    private void box(int x, int y, int w, int h, int fill, int border) {
        Gui.drawRect(x, y, x + w, y + h, border);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private boolean over(int x, int y, int w, int h, int mx, int my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private Hit hit(int x, int y, int w, int h, int id, String s, int n) {
        // recorto contra la zona visible para que no se pueda clickear lo que esta tapado
        int x1 = x, y1 = y, x2 = x + w, y2 = y + h;
        if (clipOn) {
            x1 = Math.max(x1, clipX);
            y1 = Math.max(y1, clipY);
            x2 = Math.min(x2, clipX + clipW);
            y2 = Math.min(y2, clipY + clipH);
            if (x2 <= x1 || y2 <= y1) return null;
        }
        Hit hh = new Hit();
        hh.x = x1; hh.y = y1; hh.w = x2 - x1; hh.h = y2 - y1;
        hh.id = id; hh.s = s; hh.n = n;
        hits.add(hh);
        return hh;
    }

    private void clip(int x, int y, int w, int h) {
        ScaledResolution sr = new ScaledResolution(mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * f, mc.displayHeight - (y + h) * f, Math.max(0, w * f), Math.max(0, h * f));
        clipX = x; clipY = y; clipW = w; clipH = h; clipOn = true;
    }

    private void unclip() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        clipOn = false;
    }

    private void spaced(String s, int x, int y, int color, boolean center) {
        FontRenderer fr = fontRendererObj;
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += fr.getCharWidth(s.charAt(i)) + 1;
        int xx = center ? x - w / 2 : x;
        for (int i = 0; i < s.length(); i++) {
            String c = String.valueOf(s.charAt(i));
            fr.drawStringWithShadow(c, xx, y, color);
            xx += fr.getCharWidth(s.charAt(i)) + 1;
        }
    }

    private void button(int x, int y, int w, int h, String text, int fill, int id, String s, int n, int mx, int my) {
        boolean hov = over(x, y, w, h, mx, my) && (!clipOn || over(clipX, clipY, clipW, clipH, mx, my));
        box(x, y, w, h, hov ? lighten(fill) : fill, 0xFF000000 | (fill & 0xFFFFFF));
        if (hov) frame(x, y, w, h, 0x66FFFFFF);
        spaced(text, x + w / 2, y + (h - 8) / 2, TXT, true);
        hit(x, y, w, h, id, s, n);
    }

    private void frame(int x, int y, int w, int h, int c) {
        Gui.drawRect(x, y, x + w, y + 1, c);
        Gui.drawRect(x, y + h - 1, x + w, y + h, c);
        Gui.drawRect(x, y, x + 1, y + h, c);
        Gui.drawRect(x + w - 1, y, x + w, y + h, c);
    }

    private static int lighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 28), g = Math.min(255, ((c >> 8) & 255) + 28), b = Math.min(255, (c & 255) + 28);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void pixels(String[] bmp, int x, int y, int sc, int color) {
        for (int r = 0; r < bmp.length; r++) {
            for (int c = 0; c < bmp[r].length(); c++) {
                if (bmp[r].charAt(c) == '#') Gui.drawRect(x + c * sc, y + r * sc, x + (c + 1) * sc, y + (r + 1) * sc, color);
            }
        }
    }

    private static final String[] ICO_PIN = {
            "....####....",
            "..########..",
            ".####..####.",
            ".###....###.",
            ".###....###.",
            ".####..####.",
            "..########..",
            "...######...",
            "....####....",
            ".....##.....",
            ".....##....."};
    private static final String[] ICO_SPRINT = {
            "###.....###.",
            ".###.....###",
            "..###.....##",
            "...###.....#",
            "..###.....##",
            ".###.....###",
            "###.....###."};
    private static final String[] ICO_COORD = {
            ".....##.....",
            ".....##.....",
            "..########..",
            "..#......#..",
            "###..##..###",
            "###..##..###",
            "..#......#..",
            "..########..",
            ".....##.....",
            ".....##....."};
    private static final String[] ICO_TEAM = {
            "...##..##...",
            "..####.####.",
            "..####.####.",
            "...##..##...",
            ".##########.",
            "############",
            "############",
            "###..##..###"};
    static final String[] ICO_GEAR = {
            "....##....",
            ".#.####.#.",
            "..######..",
            ".###..###.",
            "####..####",
            ".###..###.",
            "..######..",
            ".#.####.#.",
            "....##...."};
    private static final String[] ICO_BACK = {
            "...#...",
            "..##...",
            ".#######",
            "..##...",
            "...#..."};

    private static final String[] ICO_FPS = {
            "............",
            "..#.#.###...",
            ".###.#.#.#..",
            "..#..#.###..",
            "............",
            "#.#.#.#.#.#.",
            "############"};
    private static final String[] ICO_CPS = {
            "..#.........",
            "..##........",
            "..###.......",
            "..####......",
            "..#####.....",
            "..###.......",
            "..#.##......",
            ".....##.....",
            "......##...."};
    private static final String[] ICO_POT = {
            "....####....",
            ".....##.....",
            ".....##.....",
            "....####....",
            "...######...",
            "..########..",
            "..########..",
            "...######..."};
    private static final String[] ICO_SB = {
            ".##########.",
            ".#........#.",
            ".#.######.#.",
            ".#........#.",
            ".#.####...#.",
            ".#........#.",
            ".#.#####..#.",
            ".##########."};
    private static final String[] ICO_CD = {
            "...######...",
            "..##....##..",
            ".##..#...##.",
            ".#...#....#.",
            ".#...###..#.",
            ".##......##.",
            "..##....##..",
            "...######..."};
    private static final String[] ICO_KEYS = {
            "...####.....",
            "...#..#.....",
            "...####.....",
            ".####.####..",
            ".#..#.#..#..",
            ".####.####..",
            "............",
            ".##########.",
            ".##########."};
    private static final String[] ICO_ARMOR = {
            ".##......##.",
            "####....####",
            "############",
            ".##########.",
            "..########..",
            "..########..",
            "...######...",
            "...######...",
            "....####...."};
    private static final String[] ICO_CROSS = {
            ".....##.....",
            ".....##.....",
            ".....##.....",
            "............",
            "###......###",
            "###......###",
            "............",
            ".....##.....",
            ".....##.....",
            ".....##....."};
    private static final String[] ICO_TAG = {
            "............",
            ".##########.",
            "#..........#",
            "#.########.#",
            "#..........#",
            "#.######...#",
            "#..........#",
            ".##########.",
            "............",
            "............"};
    private static final String[] ICO_17 = {
            "..#..#####..",
            ".##.....#...",
            "..#....#....",
            "..#...#.....",
            "..#..#......",
            "..#..#......",
            "............",
            "............",
            "............",
            "............"};
    private static final String[] ICO_EYE = {
            "............",
            "...######...",
            ".##......##.",
            "#...####...#",
            "#..######..#",
            "#...####...#",
            ".##......##.",
            "...######...",
            "............"};
    private static final String[] ICO_ZOOM = {
            "...####.....",
            "..#....#....",
            ".#......#...",
            ".#......#...",
            ".#......#...",
            "..#....#....",
            "...####.....",
            "......###...",
            ".......###.."};
    private static final String[] ICO_SUN = {
            ".....##.....",
            ".#..####..#.",
            "..########..",
            "###.####.###",
            "###.####.###",
            "..########..",
            ".#..####..#.",
            ".....##....."};
    private static final String[] ICO_CLOCK = {
            "...######...",
            "..#..#...#..",
            ".#...#....#.",
            ".#...#....#.",
            ".#...####.#.",
            ".#........#.",
            "..#......#..",
            "...######..."};

    private String[] iconFor(String id) {
        if (id.equals("fps")) return ICO_FPS;
        if (id.equals("cps")) return ICO_CPS;
        if (id.equals("keystrokes")) return ICO_KEYS;
        if (id.equals("armor")) return ICO_ARMOR;
        if (id.equals("potcount")) return ICO_POT;
        if (id.equals("potions")) return ICO_POT;
        if (id.equals("scoreboard")) return ICO_SB;
        if (id.equals("cooldowns")) return ICO_CD;
        if (id.equals("zoom")) return ICO_ZOOM;
        if (id.equals("freelook")) return ICO_EYE;
        if (id.equals("autotext")) return ICO_KEYS;
        if (id.equals("clock")) return ICO_CLOCK;
        if (id.equals("crosshair")) return ICO_CROSS;
        if (id.equals("nametags")) return ICO_TAG;
        if (id.equals("visuals17")) return ICO_17;
        if (id.equals("lighting")) return ICO_SUN;
        if (id.equals("time")) return ICO_CLOCK;
        if (id.equals("sprint")) return ICO_SPRINT;
        if (id.equals("coords")) return ICO_COORD;
        if (id.equals("waypoints")) return ICO_PIN;
        return ICO_TEAM;
    }

    // ------------------------------------------------------------------ pantalla
    @Override
    public void drawScreen(int mx, int my, float pt) {
        hits.clear();
        layout();
        Gui.drawRect(0, 0, width, height, 0x88000000);
        box(px, py, pw, ph, PANEL, EDGE);
        header(mx, my);
        if (tab != 3) sidebar(mx, my);
        if (page != null) options(mx, my);
        else if (tab == 0) mods(mx, my);
        else if (tab == 1) settings(mx, my);
        else if (tab == 3) locker(mx, my);
        else waypoints(mx, my);
        unclip();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - ch)));
    }

    private void header(int mx, int my) {
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        mc.getTextureManager().bindTexture(LOGO);
        if (top > 0) {
            Gui.drawScaledCustomSizeModalRect(width / 2 - 25, 4, 0, 0, 128, 128, 50, 50, 128, 128);
            String t = "\u00a7l\u00a7dNOCTUR \u00a7r\u00a7l\u00a7fCLIENT";
            fontRendererObj.drawStringWithShadow(t, width / 2 - fontRendererObj.getStringWidth(t) / 2, 56, TXT);
        } else {
            Gui.drawScaledCustomSizeModalRect(px + 10, py + 7, 0, 0, 128, 128, 26, 26, 128, 128);
            fontRendererObj.drawStringWithShadow("\u00a7l\u00a7dNOCTUR \u00a7r\u00a7fCLIENT", px + 40, py + 15, TXT);
        }
        // Cosmeticos | MODS (al medio) | Vestimenta, y despues los ajustes
        int[] order = {3, 0, 1, 2};
        String[] names = {"MODS", "SETTINGS", "WAYPOINTS", "LOCKER", "VESTIMENTA", "EMOTES"};
        int[] ws = {58, 76, 90, 84, 84, 62};
        int total = 0;
        for (int i = 0; i < order.length; i++) total += ws[order[i]] + 4;
        int x = top > 0 ? px + (pw - 36 - total) / 2 + 4 : px + 146 + Math.max(0, (pw - 146 - 36 - total) / 2);
        for (int k = 0; k < order.length; k++) {
            int i = order[k];
            boolean act = tab == i;
            boolean hov = over(x, py + 9, ws[i], 22, mx, my);
            boolean main = i == 0;
            box(x, py + 9, ws[i], 22, act ? 0xFF34344C : (hov ? SOFT2 : SOFT), act ? PURPLE : EDGE);
            spaced(names[i], x + ws[i] / 2, py + 16, act ? TXT : DIM, true);
            hit(x, py + 9, ws[i], 22, A_TAB, null, i);
            x += ws[i] + 4;
        }
        box(px + pw - 30, py + 9, 22, 22, 0xFF3A3A52, EDGE);
        fontRendererObj.drawStringWithShadow("x", px + pw - 22, py + 16, TXT);
        hit(px + pw - 30, py + 9, 22, 22, A_CLOSE, null, 0);
        Gui.drawRect(px + 1, py + 40, px + pw - 1, py + 41, EDGE);
    }

    private void sidebar(int mx, int my) {
        int x = px + 8, y = py + 50, w = 114;
        box(x, y, w, 20, 0xFF2A2A3E, EDGE);
        spaced("Default", x + w / 2, y + 6, TXT, true);
        // estado de Apollo
        int sy = py + ph - 78;
        boolean ok = Apollo.channels.get("lunar:apollo") != null || Apollo.channels.get("apollo:json") != null;
        Gui.drawRect(x, sy, x + w, sy + 1, EDGE);
        fontRendererObj.drawStringWithShadow("Apollo", x + 2, sy + 6, DIM);
        Gui.drawRect(x + 2, sy + 19, x + 8, sy + 25, ok ? 0xFF2EE58A : (Apollo.regSent > 0 ? 0xFFFFC857 : 0xFFE5484D));
        String st = ok ? "recibiendo datos" : (Apollo.regSent > 0 ? "registrado, esperando" : "sin registrar");
        fontRendererObj.drawStringWithShadow(st, x + 12, sy + 18, TXT);
        button(x, py + ph - 38, w, 24, "EDIT HUD LAYOUT", BLUE, A_HUD, null, 0, mx, my);
    }

    /** Muestra miniatura: muneco de palitos animado con la misma pose del emote. */
    private void stick(int cx0, int y0, int id, float t) {
        float[][] g = Emotes.target(id, t);
        float bounce = g[5][0] * 40f;
        int by = y0 + 8 - Math.round(bounce);
        int c = 0xFFB68CFF;
        int hx = cx0, hy = by + 4;
        Gui.drawRect(hx - 4, hy - 4, hx + 4, hy + 4, c);
        Gui.drawRect(cx0 - 4, by + 10, cx0 + 4, by + 30, c);
        limb(cx0 - 5, by + 12, g[1], c, true);
        limb(cx0 + 5, by + 12, g[2], c, false);
        float[] rl = g[3], ll = g[4];
        float rx = rl[0] == rl[0] ? rl[0] : 0, lx = ll[0] == ll[0] ? ll[0] : 0;
        Gui.drawRect(cx0 - 4, by + 30, cx0 - 0, by + 46 - Math.round(Math.abs(rx) * 4), c);
        Gui.drawRect(cx0, by + 30, cx0 + 4, by + 46 - Math.round(Math.abs(lx) * 4), c);
    }

    private void limb(int sx, int sy, float[] a, int c, boolean right) {
        float z = a[2] == a[2] ? a[2] : 0.1f;
        float x = a[0] == a[0] ? a[0] : 0f;
        // vista frontal: Z>0 en el brazo derecho (izq. de pantalla) y Z<0 en el izquierdo abren hacia afuera
        float len = 16f;
        float ex = sx - (float) Math.sin(z) * len;
        float ey = sy + (float) Math.cos(z) * len * (1f - Math.min(0.6f, Math.abs(x) * 0.3f));
        // trazo en pasos de rect
        int steps = 8;
        for (int k = 0; k <= steps; k++) {
            float f = k / (float) steps;
            int px2 = Math.round(sx + (ex - sx) * f), py2 = Math.round(sy + (ey - sy) * f);
            Gui.drawRect(px2 - 1, py2 - 1, px2 + 2, py2 + 2, c);
        }
    }

    /** Miniatura de un cosmetico centrada en bx, con su borde superior en by. */
    private void thumb(String k, int bx, int by) {
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        try {
                if (k.equals("cosCape")) {
                    ResourceLocation r = Cosmetics.cape();
                    if (r != null) { mc.getTextureManager().bindTexture(r); Gui.drawScaledCustomSizeModalRect(bx - 22, by + 3, 1, 1, 10, 16, 44, 64, 64, 32); }
                } else if (k.equals("cosWings")) {
                    ResourceLocation r = Cosmetics.wings();
                    if (r != null) { mc.getTextureManager().bindTexture(r); Gui.drawScaledCustomSizeModalRect(bx - 32, by + 3, 0, 0, 1, 1, 64, 64, 1, 1); }
                } else if (k.equals("cosDragon")) {
                    ResourceLocation r = Cosmetics.tex("dragonwings");
                    if (r != null) { mc.getTextureManager().bindTexture(r); Gui.drawScaledCustomSizeModalRect(bx - 32, by + 3, 0, 0, 1, 1, 64, 60, 1, 1); }
                } else if (k.equals("cosDemon")) {
                    ResourceLocation r = Cosmetics.tex("demonwing");
                    if (r != null) { mc.getTextureManager().bindTexture(r); Gui.drawScaledCustomSizeModalRect(bx - 31, by + 6, 0, 0, 1, 1, 31, 28, 1, 1); Gui.drawScaledCustomSizeModalRect(bx + 31, by + 6, 1, 0, -1, 1, 31, 28, 1, 1); }
                } else if (k.equals("cosHalo")) {
                    for (int dg = 0; dg < 360; dg += 5) {
                        double ar = Math.toRadians(dg);
                        int hx = bx + (int) (Math.cos(ar) * 28), hy = by + 30 + (int) (Math.sin(ar) * 9);
                        Gui.drawRect(hx - 1, hy - 1, hx + 2, hy + 2, 0x66B86BFF);
                        Gui.drawRect(hx, hy, hx + 1, hy + 1, 0xFFF0D7FF);
                    }
                } else if (k.equals("cosSnow")) {
                    int[][] f = {{-40, 6}, {-16, 30}, {14, 12}, {34, 38}, {-30, 48}, {2, 54}, {26, 4}};
                    for (int q = 0; q < f.length; q++) {
                        int fx = bx + f[q][0], fy = by + f[q][1];
                        Gui.drawRect(fx + 2, fy, fx + 4, fy + 6, 0xFFD6F0FF);
                        Gui.drawRect(fx, fy + 2, fx + 6, fy + 4, 0xFFD6F0FF);
                        Gui.drawRect(fx + 1, fy + 1, fx + 5, fy + 5, 0x88D6F0FF);
                    }
                } else {
                    ResourceLocation r = k.equals("cosVamp") ? Cosmetics.vamp() : Cosmetics.shark();
                    if (r != null) {
                        mc.getTextureManager().bindTexture(r);
                        int s = 2, ox = bx - 16, oy = by + 3;
                        Gui.drawScaledCustomSizeModalRect(ox + 4 * s, oy + 8 * s, 20, 20, 8, 12, 8 * s, 12 * s, 64, 64);   // torso
                        Gui.drawScaledCustomSizeModalRect(ox, oy + 8 * s, 44, 20, 4, 12, 4 * s, 12 * s, 64, 64);          // brazo
                        Gui.drawScaledCustomSizeModalRect(ox + 12 * s, oy + 8 * s, 36, 52, 4, 12, 4 * s, 12 * s, 64, 64);
                        Gui.drawScaledCustomSizeModalRect(ox + 4 * s, oy + 20 * s, 4, 20, 4, 12, 4 * s, 12 * s, 64, 64);  // piernas
                        Gui.drawScaledCustomSizeModalRect(ox + 8 * s, oy + 20 * s, 20, 52, 4, 12, 4 * s, 12 * s, 64, 64);
                        Gui.drawScaledCustomSizeModalRect(ox + 4 * s, oy, 8, 8, 8, 8, 8 * s, 8 * s, 64, 64);              // cabeza
                        Gui.drawScaledCustomSizeModalRect(ox + 4 * s, oy, 40, 8, 8, 8, 8 * s, 8 * s, 64, 64);
                    }
                }
        } catch (Throwable t) { }
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    // ------------------------------------------------------------------ LOCKER (cosmeticos / vestimenta / emotes)
    private int lockCat;

    private static final String[][] L_COS = {
            {"cosCape", "Capa Noctur", "Dragon y eclipse en violeta."},
            {"cosWings", "Alas de angel", "Plumas rosadas con aleteo."},
            {"cosDragon", "Alas de dragon", "Neon violeta del eclipse."},
            {"cosDemon", "Alas de demonio", "Alas rojas de murcielago, grandes."},
            {"cosHalo", "Halo eclipse", "Anillo violeta sobre tu cabeza."},
            {"cosSnow", "Nieve", "Copos que caen a tu alrededor."}};
    private static final String[][] L_FIT = {
            {"cosVamp", "Vampira", "Vampira con pelo largo y pollera."},
            {"cosShark", "Tiburon furry", "Tiburon con aletas y dientes."}};

    private String[][] lockItems() {
        if (lockCat == 0) return L_COS;
        if (lockCat == 1) return L_FIT;
        String[][] r = new String[Emotes.NAMES.length][];
        for (int i = 0; i < r.length; i++) r[i] = new String[]{"emote" + i, Emotes.NAMES[i], Emotes.DESC[i]};
        return r;
    }

    private void locker(int mx, int my) {
        FontRenderer fr = fontRendererObj;
        int sbw = 124, lw = 176, gap = 10;
        int mxl = cx + sbw + gap, mw = cw - sbw - lw - 2 * gap;
        int rx = cx + cw - lw;
        // ---- columna izquierda: categorias
        String[] cats = {"Cosmeticos", "Fits", "Emotes"};
        int[] counts = {L_COS.length, L_FIT.length, Emotes.NAMES.length};
        int slot = 0;
        for (int i = 0; i < 3; i++) {
            if (i == 1) continue;   // "Fits" eliminado
            int y = cy + (slot++) * 28;
            boolean act = lockCat == i, hov = over(cx, y, sbw, 24, mx, my);
            box(cx, y, sbw, 24, act ? 0xFF2A2A3E : (hov ? SOFT2 : PANEL), act ? PURPLE : PANEL);
            fr.drawStringWithShadow(cats[i], cx + 10, y + 8, act ? TXT : DIM);
            String n = "(" + counts[i] + ")";
            fr.drawStringWithShadow(n, cx + sbw - 8 - fr.getStringWidth(n), y + 8, DIM);
            hit(cx, y, sbw, 24, A_CAT, null, i);
        }
        fr.drawSplitString("Los demas usuarios de Noctur ven tus cosmeticos si hay un servidor de cosmeticos configurado en el launcher (Ajustes).", cx + 2, cy + ch - 56, sbw - 4, 0xFF777790);
        fr.drawStringWithShadow("Sync: " + Sync.status, cx + 2, cy + ch - 12, Sync.status.equals("conectado") ? 0xFF4EE08A : 0xFFB0B0C0);

        // ---- centro: buscador + grilla
        box(mxl, cy, mw, 18, 0xFF14141E, qFocus ? BLUE : EDGE);
        if (q.length() == 0 && !qFocus) fr.drawStringWithShadow("Buscar...", mxl + 6, cy + 5, 0xFF666680);
        else fr.drawStringWithShadow(q + (qFocus && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : ""), mxl + 6, cy + 5, TXT);
        hit(mxl, cy, mw, 18, A_SEARCH, null, 0);

        String[][] all = lockItems();
        java.util.List<String[]> items = new java.util.ArrayList<String[]>();
        String ql = q.toLowerCase();
        for (String[] it : all) if (ql.length() == 0 || it[1].toLowerCase().contains(ql)) items.add(it);
        int cwid = 96, chei = 118, g = 8, col = Math.max(1, (mw + g) / (cwid + g));
        int rowsN = (items.size() + col - 1) / col;
        contentH = 24 + rowsN * (chei + g);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - ch)));
        clip(mxl - 2, cy + 24, mw + 4, ch - 24);
        for (int i = 0; i < items.size(); i++) {
            String[] it = items.get(i);
            int x = mxl + (i % col) * (cwid + g), y = cy + 26 + (i / col) * (chei + g) - scroll;
            boolean emo = lockCat == 2;
            int idx = emo ? Integer.parseInt(it[0].substring(5)) : -1;
            boolean on = emo ? (Emotes.active() && Emotes.cur == idx && !Emotes.fromWorld) : m.getB(it[0]);
            boolean hov = over(x, y, cwid, chei, mx, my);
            box(x, y, cwid, chei, on ? 0xFF123D22 : (hov ? SOFT2 : SOFT), on ? GREEN : EDGE);
            box(x + 4, y + 4, cwid - 8, 72, on ? 0xFF0E2E19 : 0xFF12121C, on ? 0xFF1D5C3D : EDGE);
            if (emo) {
                float t = on ? Emotes.time() : (System.currentTimeMillis() % 100000) / 1000f;
                stick(x + cwid / 2, y + 12, idx, t);
            } else {
                thumb(it[0], x + cwid / 2, y + 4);
            }
            String nm = it[1];
            fr.drawStringWithShadow(nm, x + (cwid - fr.getStringWidth(nm)) / 2, y + 80, TXT);
            int bc = on ? 0xFF14803C : (hov ? 0xFF3A3A55 : 0xFF2A2A3E);
            Gui.drawRect(x + 1, y + chei - 22, x + cwid - 1, y + chei - 1, bc);
            String lb = emo ? (on ? "DETENER" : "REPRODUCIR") : (on ? "EQUIPADO" : "EQUIPAR");
            spaced(lb, x + cwid / 2, y + chei - 15, TXT, true);
            if (emo) hit(x, y, cwid, chei, A_EMO, null, idx); else hit(x, y, cwid, chei, A_COS, it[0], 0);
        }
        if (items.isEmpty()) fr.drawStringWithShadow("Sin resultados.", mxl + 4, cy + 32, DIM);
        unclip();

        // ---- derecha: loadout con vista previa
        box(rx, cy, lw, ch, SOFT, EDGE);
        fr.drawStringWithShadow("\u00a7lTU LOADOUT", rx + 10, cy + 8, TXT);
        Gui.drawRect(rx + 6, cy + 22, rx + lw - 6, cy + 23, EDGE);
        prevX0 = rx; prevY0 = cy + 24; prevW0 = lw; prevH0 = ch - 24 - 62;
        try {
            if (mc.thePlayer != null) {
                int ex = rx + lw / 2, ey = cy + ch - 90;
                GlStateManager.pushMatrix();
                GlStateManager.translate(ex, ey, 50f);
                GlStateManager.rotate(yaw, 0f, 1f, 0f);
                GlStateManager.translate(-ex, -ey, -50f);
                Cosmetics.previewing = true;
                try { GuiInventory.drawEntityOnScreen(ex, ey, Math.max(28, Math.min(56, ch / 4)), 0f, -30f, mc.thePlayer); }
                finally { Cosmetics.previewing = false; }
                GlStateManager.popMatrix();
            }
        } catch (Throwable t) { }
        GlStateManager.color(1f, 1f, 1f, 1f);
        // equipados
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String[] it : L_COS) if (m.getB(it[0])) { n++; sb.append(it[1]).append(", "); }
        String eq = n == 0 ? "Nada equipado" : sb.substring(0, sb.length() - 2);
        fr.drawSplitString(eq, rx + 10, cy + ch - 60, lw - 20, n == 0 ? DIM : TXT);
        int bw = (lw - 24) / 2;
        button(rx + 8, cy + ch - 26, bw, 18, "FRENTE", SOFT2, A_VIEW, null, 160, mx, my);
        button(rx + 16 + bw, cy + ch - 26, bw, 18, "ESPALDA", SOFT2, A_VIEW, null, 340, mx, my);
    }

    // ------------------------------------------------------------------ MODS
    private boolean modOn(String id) { return m.getB(id); }

    private void mods(int mx, int my) {
        FontRenderer fr = fontRendererObj;
        // chips de filtro
        String[] chips = {"ALL", "HUD", "SERVER", "MECHANIC"};
        int x = cx;
        for (int i = 0; i < chips.length; i++) {
            int w = fr.getStringWidth(chips[i]) + chips[i].length() + 16;
            boolean act = filter.equals(chips[i]);
            box(x, cy, w, 16, act ? BLUE : BLUE_D, act ? 0xFF6AA8FF : 0xFF34508A);
            spaced(chips[i], x + w / 2, cy + 4, TXT, true);
            hit(x, cy, w, 16, A_FILTER, chips[i], 0);
            x += w + 6;
        }
        int sx = cx + cw - 120;
        box(sx, cy, 120, 16, 0xFF14141E, qFocus ? BLUE : EDGE);
        if (q.length() == 0 && !qFocus) fr.drawStringWithShadow("buscar...", sx + 5, cy + 4, 0xFF666680);
        else fr.drawStringWithShadow(q + (qFocus && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : ""), sx + 5, cy + 4, TXT);
        hit(sx, cy, 120, 16, A_SEARCH, null, 0);

        int top = cy + 24, hgt = ch - 24;
        clip(cx, top, cw, hgt);
        int cols = cw >= 360 ? 3 : 2, gap = 8;
        int cwid = (cw - gap * (cols - 1)) / cols, chgt = 104;
        int i = 0;
        String ql = q.toLowerCase();
        for (String[] md : MODS) {
            if (!filter.equals("ALL") && !filter.equals(md[2])) continue;
            if (ql.length() > 0 && !md[1].toLowerCase().contains(ql)) continue;
            int col = i % cols, row = i / cols;
            int x0 = cx + col * (cwid + gap), y0 = top + row * (chgt + gap) - scroll;
            card(md, x0, y0, cwid, chgt, mx, my);
            i++;
        }
        int rows = (i + cols - 1) / cols;
        contentH = 24 + rows * (chgt + gap);
        unclip();
    }

    private void card(String[] md, int x, int y, int w, int h, int mx, int my) {
        FontRenderer fr = fontRendererObj;
        boolean on = modOn(md[0]);
        box(x, y, w, h, SOFT, EDGE);
        String[] ico = iconFor(md[0]);
        int sc = 3, iw = ico[0].length() * sc;
        pixels(ico, x + (w - iw) / 2, y + 10, sc, on ? 0xFFE8E8F5 : 0xFF8C8CA2);
        fr.drawStringWithShadow(md[1], x + (w - fr.getStringWidth(md[1])) / 2, y + 52, on ? TXT : DIM);
        // OPTIONS + engranaje
        int ry = y + 66;
        boolean ho = over(x + 1, ry, w - 2 - 24, 16, mx, my) && over(clipX, clipY, clipW, clipH, mx, my);
        Gui.drawRect(x + 1, ry, x + w - 25, ry + 16, ho ? 0xFF3A3A54 : 0xFF2E2E44);
        spaced("OPTIONS", x + (w - 24) / 2, ry + 4, TXT, true);
        hit(x + 1, ry, w - 2 - 24, 16, A_OPEN, md[0], 0);
        Gui.drawRect(x + w - 24, ry, x + w - 1, ry + 16, 0xFF3A3A54);
        pixels(ICO_GEAR, x + w - 24 + 7, ry + 3, 1, TXT);
        hit(x + w - 24, ry, 23, 16, A_OPEN, md[0], 0);
        // ENABLED / DISABLED
        int ey = y + 84;
        boolean he = over(x + 1, ey, w - 2, 19, mx, my) && over(clipX, clipY, clipW, clipH, mx, my);
        int col = on ? GREEN : RED;
        Gui.drawRect(x + 1, ey, x + w - 1, ey + 19, he ? lighten(col) : col);
        spaced(on ? "ENABLED" : "DISABLED", x + w / 2, ey + 6, TXT, true);
        hit(x + 1, ey, w - 2, 19, A_TOGGLE_MOD, md[0], 0);
    }

    // ------------------------------------------------------------------ opciones de un mod
    private int rowY, colIdx;

    private void secTitle(String t) {
        if (colIdx != 0) { rowY += 22; colIdx = 0; }
        fontRendererObj.drawStringWithShadow(t, cx + 4, rowY - scroll + 2, 0xFFB9B9D0);
        rowY += 14;
    }

    private void tgl(String key, String label, int mx, int my) {
        int colW = (cw - 14) / 2;
        int x = cx + 4 + colIdx * (colW + 6), y = rowY - scroll;
        boolean on = m.getB(key);
        int w = 30;
        box(x, y, w, 13, on ? GREEN : RED, on ? 0xFF2EE58A : 0xFFFF6B8B);
        spaced(on ? "ON" : "OFF", x + w / 2, y + 3, TXT, true);
        fontRendererObj.drawStringWithShadow(label, x + w + 6, y + 3, TXT);
        hit(x, y, colW, 14, A_TGL, key, 0);
        colIdx++;
        if (colIdx == 2) { colIdx = 0; rowY += 20; }
    }

    private void tglLbl(String key, String label, String onT, String offT, int mx, int my) {
        int colW = (cw - 14) / 2;
        int x = cx + 4 + colIdx * (colW + 6), y = rowY - scroll;
        boolean on = m.getB(key);
        int w = 30;
        box(x, y, w, 13, on ? GREEN : RED, on ? 0xFF2EE58A : 0xFFFF6B8B);
        spaced(on ? onT : offT, x + w / 2, y + 3, TXT, true);
        fontRendererObj.drawStringWithShadow(label, x + w + 6, y + 3, TXT);
        hit(x, y, colW, 14, A_TGL, key, 0);
        colIdx++;
        if (colIdx == 2) { colIdx = 0; rowY += 20; }
    }

    private void tglGear(String key, String label, String sub, int mx, int my) {
        int colW = (cw - 14) / 2;
        int x = cx + 4 + colIdx * (colW + 6), y = rowY - scroll;
        boolean on = m.getB(key);
        int w = 30;
        box(x, y, w, 13, on ? GREEN : RED, on ? 0xFF2EE58A : 0xFFFF6B8B);
        spaced(on ? "ON" : "OFF", x + w / 2, y + 3, TXT, true);
        fontRendererObj.drawStringWithShadow(label, x + w + 6, y + 3, TXT);
        hit(x, y, w, 14, A_TGL, key, 0);
        int gx = x + w + 6 + fontRendererObj.getStringWidth(label) + 8;
        boolean hv = over(gx - 2, y - 2, 14, 15, mx, my);
        pixels(ICO_GEAR, gx, y + 1, 1, hv ? 0xFFFFFFFF : 0xFFB0B0C8);
        hit(gx - 2, y - 2, 14, 15, A_OPEN, sub, 0);
        colIdx++;
        if (colIdx == 2) { colIdx = 0; rowY += 20; }
    }

    private void sld(String key, String label, float min, float max, int mx, int my) {
        sld(key, label, min, max, "%.2f", mx, my);
    }

    private void cyc(String key, String label, String[] opts, int mx, int my) {
        if (colIdx != 0) { rowY += 20; colIdx = 0; }
        int y = rowY - scroll;
        fontRendererObj.drawStringWithShadow(label, cx + 4, y + 4, TXT);
        int bx = cx + cw - 120;
        int v = Math.max(0, Math.min(opts.length - 1, m.getI(key)));
        box(bx, y, 100, 15, 0xFF2E2E44, EDGE);
        spaced(opts[v].toUpperCase(), bx + 50, y + 4, TXT, true);
        hit(bx, y, 100, 15, A_CYC, key, opts.length);
        rowY += 22;
    }

    private void col(String key, String label, int mx, int my) {
        if (colIdx != 0) { rowY += 20; colIdx = 0; }
        int y = rowY - scroll;
        fontRendererObj.drawStringWithShadow(label, cx + 4, y + 4, TXT);
        int bx = cx + cw - 120;
        int c = m.getI(key);
        box(bx, y, 100, 15, 0xFF2E2E44, EDGE);
        Gui.drawRect(bx + 3, y + 3, bx + 97, y + 12, 0xFF555566);
        Gui.drawRect(bx + 3, y + 3, bx + 50, y + 12, 0xFF000000 | (c & 0xFFFFFF));
        Gui.drawRect(bx + 50, y + 3, bx + 97, y + 12, c);
        hit(bx, y, 100, 15, A_COL, key, 0);
        rowY += 22;
    }

    private void sld(String key, String label, float min, float max, String fmt, int mx, int my) {
        if (colIdx != 0) { rowY += 20; colIdx = 0; }
        int y = rowY - scroll;
        fontRendererObj.drawStringWithShadow(label, cx + 4, y + 2, TXT);
        int tx = cx + 190, tw = cw - 190 - 50;
        float v = m.getF(key);
        fontRendererObj.drawStringWithShadow(String.format(fmt, v), tx + tw + 10, y + 2, 0xFFC8C8D8);
        Gui.drawRect(tx, y + 5, tx + tw, y + 7, 0xFF3A3A4E);
        int kx = tx + Math.round((v - min) / (max - min) * tw);
        Gui.drawRect(kx - 4, y, kx + 4, y + 12, BLUE);
        Hit h = hit(tx - 4, y, tw + 8, 12, A_TGL, key, 0);
        if (h != null) { h.slider = true; h.min = min; h.max = max; h.x = tx; h.w = tw; }
        rowY += 20;
    }

    private String editS;

    private void txtRow(String key, String label, int mx, int my) {
        if (colIdx != 0) { rowY += 20; colIdx = 0; }
        int y = rowY - scroll;
        fontRendererObj.drawStringWithShadow(label, cx + 4, y + 4, TXT);
        int bx = cx + 90, bw = cw - 100;
        boolean ed = key.equals(editS);
        box(bx, y, bw, 15, ed ? 0xFF1A1A2A : 0xFF2E2E44, ed ? BLUE : EDGE);
        String t = m.getS(key);
        String shown = fontRendererObj.trimStringToWidth(t, bw - 10, true);
        if (t.length() == 0 && !ed) fontRendererObj.drawStringWithShadow("(vacio)", bx + 5, y + 4, 0xFF666680);
        else fontRendererObj.drawStringWithShadow(shown + (ed && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : ""), bx + 5, y + 4, TXT);
        hit(bx, y, bw, 15, A_TXT, key, 0);
        rowY += 22;
    }

    private void keyRow(KeyBinding kb, String label, int mx, int my) {
        if (colIdx != 0) { rowY += 20; colIdx = 0; }
        int y = rowY - scroll;
        fontRendererObj.drawStringWithShadow(label, cx + 4, y + 4, TXT);
        int bx = cx + cw - 120;
        boolean lis = listening == kb;
        String nm = lis ? "> presiona una tecla <" : (kb.getKeyCode() == 0 ? "NONE" : Keyboard.getKeyName(kb.getKeyCode()));
        box(bx, y, 100, 15, lis ? 0xFF3A3A6A : 0xFF2E2E44, lis ? PURPLE : EDGE);
        spaced(nm.toUpperCase(), bx + 50, y + 4, TXT, true);
        Hit h = hit(bx, y, 100, 15, A_KEY, null, keyIndex(kb));
        rowY += 22;
    }

    private int keyIndex(KeyBinding kb) {
        for (int i = 0; i < m.keys.length; i++) if (m.keys[i] == kb) return i;
        return 0;
    }

    private KeyBinding keyByIndex(int i) {
        return m.keys[Math.max(0, Math.min(m.keys.length - 1, i))];
    }

    private void options(int mx, int my) {
        FontRenderer fr = fontRendererObj;
        // cabecera de la pagina
        box(cx, cy, 20, 20, 0xFF2E2E44, EDGE);
        pixels(ICO_BACK, cx + 5, cy + 7, 1, TXT);
        hit(cx, cy, 20, 20, A_BACK, null, 0);
        String title = "Waypoints";
        String desc = "";
        if (page.equals("waypoints")) {
            title = "WAYPOINTS";
            desc = "Crea un waypoint en cualquier parte del mundo: muestra a que distancia estas, y opcionalmente el nombre y un haz de luz. Los servidores con Apollo tambien pueden enviarte waypoints.";
        } else if (page.equals("coords")) {
            title = "COORDINATES";
            desc = "Muestra tu posicion actual en pantalla. Mueve el cuadro con EDIT HUD LAYOUT.";
        } else if (page.equals("sprint")) {
            title = "TOGGLE SPRINT";
            desc = "Mantiene el sprint activado mientras caminas hacia adelante. Se activa y desactiva con una tecla.";
        } else if (page.equals("fps")) {
            title = "FPS";
            desc = "Muestra tus cuadros por segundo.";
        } else if (page.equals("cps")) {
            title = "CPS";
            desc = "Muestra tus clicks por segundo (izquierdo | derecho).";
        } else if (page.equals("potions")) {
            title = "POTION EFFECTS";
            desc = "Lista los efectos de pociones activos con su nivel y duracion.";
        } else if (page.equals("scoreboard")) {
            title = "SCOREBOARD";
            desc = "Reemplaza el scoreboard del juego por uno movible y con tamano propio.";
        } else if (page.equals("cooldowns")) {
            title = "COOLDOWNS";
            desc = "Muestra los cooldowns que manda el servidor con Apollo (pearl, gapple, etc).";
        } else if (page.equals("keystrokes")) {
            title = "KEY STROKES";
            desc = "Muestra cuando apretas las teclas de movimiento, el mouse o la barra espaciadora.";
        } else if (page.equals("armor")) {
            title = "ARMOR STATUS";
            desc = "Muestra tu armadura y el item en mano con su durabilidad.";
        } else if (page.equals("potcount")) {
            title = "POTION COUNTER";
            desc = "Cuenta las pociones de vida (splash) o sopas que tenes en el inventario.";
        } else if (page.equals("crosshair")) {
            title = "CROSSHAIR";
            desc = "Reemplaza la mira de Minecraft por una mira personalizable. Con el engranaje editas cada una.";
        } else if (page.startsWith("crosshair:")) {
            char c0 = page.charAt(10);
            title = "CROSSHAIR  -  " + (c0 == 'n' ? "NORMAL" : c0 == 'f' ? "FRIENDLY" : "ENEMY");
            desc = "Personaliza esta mira. La vista previa se actualiza sola.";
        } else if (page.equals("nametags")) {
            title = "NAMETAGS";
            desc = "Modifica los nametags de los jugadores: sombra, opacidad, tu propio nametag en tercera persona y mas.";
        } else if (page.equals("nametags:own")) {
            title = "NAMETAGS  -  COLOR PROPIO";
            desc = "Color del texto de tu propio nametag (se ve en tercera persona).";
        } else if (page.equals("visuals17")) {
            title = "1.7 VISUALS";
            desc = "Devuelve comportamientos de 1.7. Nota: la pose del bloqueo y la posicion de los items en primera persona no se pueden cambiar desde un mod de Forge.";
        } else if (page.equals("visuals17:anim")) {
            title = "1.7 VISUALS  -  ANIMATIONS";
            desc = "Ajustes de animacion que se pueden aplicar desde el mod.";
        } else if (page.equals("visuals17:items")) {
            title = "1.7 VISUALS  -  ITEMS";
            desc = "Con que items se aplican Use Item While Digging y Always Swing.";
        } else if (page.equals("clock")) {
            title = "CLOCK";
            desc = "Muestra la hora actual en el HUD.";
        } else if (page.equals("autotext")) {
            title = "AUTO TEXT";
            desc = "Envia un mensaje o comando (por ejemplo /f home o gg) al chat cuando apretas una tecla. Hace click en el texto para escribirlo y asignale una tecla.";
        } else if (page.equals("freelook")) {
            title = "FREELOOK";
            desc = "Mira alrededor de tu personaje sin cambiar hacia donde apuntas.";
        } else if (page.equals("zoom")) {
            title = "ZOOM";
            desc = "Acerca la vista manteniendo una tecla.";
        } else if (page.equals("lighting")) {
            title = "LIGHTING";
            desc = "Full Bright o brillo aumentado para ver en la oscuridad.";
        } else if (page.equals("time")) {
            title = "TIME CHANGER";
            desc = "Cambia la hora del dia solo en tu cliente.";
        } else if (page.equals("teams")) {
            title = "TEAMS";
            desc = "Marca a tus companeros con su nombre y distancia, incluso a traves de paredes. Con Apollo, el servidor te manda tu team automaticamente.";
        }
        spaced(title, cx + 30, cy + 6, TXT, false);
        int dy = cy + 26;
        List<String> lines = fr.listFormattedStringToWidth(desc, cw - 8);
        for (int i = 0; i < lines.size() && i < 3; i++) fr.drawStringWithShadow(lines.get(i), cx + 4, dy + i * 10, 0xFFB0B0C4);
        int top = dy + Math.min(3, lines.size()) * 10 + 4;
        Gui.drawRect(cx, top - 2, cx + cw, top - 1, EDGE);
        clip(cx, top, cw, ch - (top - cy));
        rowY = top + 4;
        colIdx = 0;
        int start = rowY;
        if (page.equals("waypoints")) {
            secTitle("GENERAL");
            tgl("addFromChat", "Add from chat", mx, my);
            tgl("confirmDelete", "Confirm Waypoint Deletion", mx, my);
            tgl("deathWp", "Death Waypoints", mx, my);
            secTitle("RENDER");
            tgl("beams", "Beams", mx, my);
            tgl("boxBorders", "Box Borders", mx, my);
            tgl("textShadow", "Text Shadow", mx, my);
            tgl("highlightBlock", "Highlight Block", mx, my);
            tgl("showDistance", "Show Distance", mx, my);
            tgl("onlyNear", "Only Show When Looking Near", mx, my);
            sld("boxPadding", "Box Padding", 1f, 8f, mx, my);
            sld("labelScale", "Label Scale", 0.1f, 2f, mx, my);
            sld("lineWidth", "Block Highlight Line Width", 1.5f, 7.5f, mx, my);
            secTitle("CONTROLS");
            keyRow(m.kWpMenu, "Waypoint Menu", mx, my);
            keyRow(m.kWpToggle, "Toggle Display of Waypoints", mx, my);
            keyRow(m.kWpCreate, "Create Waypoint", mx, my);
        } else if (page.equals("coords")) {
            secTitle("GENERAL");
            tgl("coordDir", "Show Direction", mx, my);
            tgl("coordBiome", "Show Biome", mx, my);
            tgl("coordBg", "Background", mx, my);
            sld("s_coords", "Scale", 0.5f, 3f, mx, my);
        } else if (page.equals("sprint")) {
            secTitle("GENERAL");
            tgl("toggleSneak", "Toggle Sneak", mx, my);
            sld("s_sprint", "Scale", 0.5f, 3f, mx, my);
            secTitle("CONTROLS");
            keyRow(m.kSprint, "Toggle Sprint", mx, my);
            keyRow(m.kSneak, "Toggle Sneak", mx, my);
        } else if (page.equals("fps") || page.equals("cps") || page.equals("potions")) {
            secTitle("GENERAL");
            tgl("bg_" + page, "Background", mx, my);
            sld("s_" + page, "Scale", 0.5f, 3f, mx, my);
        } else if (page.equals("scoreboard")) {
            secTitle("GENERAL");
            tgl("sbHideNums", "Hide Numbers", mx, my);
            tgl("sbHide", "Hide Scoreboard", mx, my);
            tgl("sbShadow", "Text Shadow", mx, my);
            tgl("sbBorder", "Border", mx, my);
            sld("s_scoreboard", "Scale", 0.5f, 3f, mx, my);
            secTitle("COLORS");
            col("sbBg", "Background Color", mx, my);
            col("sbHeader", "Header Color", mx, my);
            col("sbBorderCol", "Border Color", mx, my);
        } else if (page.equals("cooldowns")) {
            secTitle("GENERAL");
            sld("s_cooldowns", "Scale", 0.5f, 3f, mx, my);
            cyc("cdMode", "Display Mode", CDMODES, mx, my);
            secTitle("COLORS");
            col("cdStart", "Circle Start Color", mx, my);
            col("cdEnd", "Circle End Color", mx, my);
            col("cdEdge", "Circle Edge Color", mx, my);
            col("cdText", "Text Color", mx, my);
        } else if (page.equals("keystrokes")) {
            secTitle("GENERAL");
            sld("s_keystrokes", "Scale", 0.5f, 3f, mx, my);
            tgl("ksClicks", "Show Clicks", mx, my);
            tgl("ksMove", "Show Movement Keys", mx, my);
            tgl("ksSpace", "Show Space Bar", mx, my);
            tgl("ksShadow", "Text Shadow", mx, my);
            tgl("ksBorder", "Border", mx, my);
            tgl("ksAnimate", "Animate", mx, my);
            sld("ksBox", "Box Size", 14f, 40f, "%.0f", mx, my);
            secTitle("COLOR");
            col("ksText", "Text Color", mx, my);
            col("ksTextP", "Text Color (Pressed)", mx, my);
            col("ksBg", "Background Color", mx, my);
            col("ksBgP", "Background Color (Pressed)", mx, my);
            col("ksBorderC", "Border Color", mx, my);
        } else if (page.equals("armor")) {
            secTitle("GENERAL");
            sld("s_armor", "Scale", 0.5f, 3f, mx, my);
            cyc("armMode", "List Mode", new String[]{"Vertical", "Horizontal"}, mx, my);
            cyc("armDmg", "Damage Display Type", new String[]{"Value", "Percentage"}, mx, my);
            secTitle("HUD OPTIONS");
            tgl("armHeld", "Show Held Item", mx, my);
            tgl("armHelm", "Show Helmet", mx, my);
            tgl("armChest", "Show Chestplate", mx, my);
            tgl("armLegs", "Show Leggings", mx, my);
            tgl("armBoots", "Show Boots", mx, my);
            tgl("armBar", "Show Durability Bar", mx, my);
            tgl("armCount", "Item Count", mx, my);
            tgl("armShadow", "Text Shadow", mx, my);
            tgl("armBg", "Show Background", mx, my);
            secTitle("COLOR");
            col("armHigh", "High Damage Value", mx, my);
            col("armMid", "Medium Damage Value", mx, my);
            col("armLow", "Low Damage Value", mx, my);
        } else if (page.equals("potcount")) {
            secTitle("GENERAL");
            sld("s_potcount", "Scale", 0.5f, 3f, mx, my);
            cyc("pcType", "Healing Type", new String[]{"Potion", "Soup"}, mx, my);
            tgl("pcShadow", "Text Shadow", mx, my);
            tgl("pcBg", "Show Background", mx, my);
            secTitle("COLOR");
            col("pcColor", "Text Color", mx, my);
        } else if (page.equals("crosshair")) {
            tglGear("chNormal", "Normal Crosshair", "crosshair:n", mx, my);
            tglGear("chFriend", "Custom Friendly Crosshair", "crosshair:f", mx, my);
            tglGear("chEnemy", "Custom Enemy Crosshair", "crosshair:e", mx, my);
            tgl("chThird", "Show Crosshair In Third Person", mx, my);
        } else if (page.startsWith("crosshair:")) {
            String p = page.substring(10);
            // vista previa
            int pw = 120, ph = 60, px = cx + 4, py = rowY - scroll;
            box(px, py, pw, ph, 0xFF2B3A2B, EDGE);
            Gui.drawRect(px + 1, py + 1, px + pw - 1, py + ph - 1, 0xFF3C4F3C);
            Crosshair.draw(m, p, px + pw / 2, py + ph / 2);
            fontRendererObj.drawStringWithShadow("Vista previa", px + pw + 10, py + 4, DIM);
            rowY += ph + 12;
            col("ch" + p + "Col", "Color", mx, my);
            sld("ch" + p + "Size", "Size", 1f, 12f, "%.0f", mx, my);
            sld("ch" + p + "Thick", "Thickness", 1f, 4f, "%.0f", mx, my);
            sld("ch" + p + "Gap", "Gap", 0f, 8f, "%.0f", mx, my);
            tgl("ch" + p + "Dot", "Center Dot", mx, my);
            tgl("ch" + p + "Outline", "Outline", mx, my);
            tgl("ch" + p + "T", "T-Style", mx, my);
        } else if (page.equals("nametags")) {
            tgl("ntShadow", "Nametag Text Shadow", mx, my);
            tgl("ntThird", "Third Person Nametag", mx, my);
            tgl("ntMsg", "Display Toggle Nametags Message", mx, my);
            keyRow(m.kNtAll, "Toggle All Nametags", mx, my);
            keyRow(m.kNtPl, "Toggle Player Nametags Only", mx, my);
            tgl("ntHideF1", "Hide Nametags in F1", mx, my);
            sld("ntOpacity", "Nametag Opacity", 0f, 1f, mx, my);
            tglGear("ntOwnRep", "Replace Own Nametag Color", "nametags:own", mx, my);
        } else if (page.equals("nametags:own")) {
            col("ntOwnCol", "Color", mx, my);
        } else if (page.equals("visuals17")) {
            tglGear("uvAnim", "Animations", "visuals17:anim", mx, my);
            tglGear("uvItems", "Items", "visuals17:items", mx, my);
            tglLbl("uvDig", "Use Item While Digging", "1.7", "1.8", mx, my);
            tgl("uvSwing", "Always Swing", mx, my);
        } else if (page.equals("visuals17:anim")) {
            tgl("uvNoEquip", "Disable Equip Animation", mx, my);
            tgl("uvParticles", "Block Hit Particles While Digging", mx, my);
        } else if (page.equals("visuals17:items")) {
            tgl("uvSword", "Swords (Block)", mx, my);
            tgl("uvBow", "Bow", mx, my);
            tgl("uvFood", "Food and Potions", mx, my);
        } else if (page.equals("clock")) {
            sld("s_clock", "Scale", 0.5f, 3f, mx, my);
            secTitle("SETTINGS");
            tgl("cl24", "24 Hour Format", mx, my);
            tgl("clAmPm", "Show AM/PM", mx, my);
            secTitle("GENERAL");
            tgl("clShadow", "Text Shadow", mx, my);
            tgl("clBg", "Show Background", mx, my);
            secTitle("COLOR");
            col("clColor", "Text Color", mx, my);
        } else if (page.equals("autotext")) {
            secTitle("MENSAJES (click para escribir, ENTER para terminar)");
            for (int i = 1; i <= 5; i++) {
                txtRow("at" + i, "Mensaje " + i, mx, my);
                keyRow(new KeyBinding[]{m.kAt1, m.kAt2, m.kAt3, m.kAt4, m.kAt5}[i - 1], "Tecla " + i, mx, my);
            }
        } else if (page.equals("freelook")) {
            secTitle("GENERAL");
            cyc("flMode", "List Mode", new String[]{"First", "Third", "Third front"}, mx, my);
            tgl("flInvPitch", "Invert Pitch (Up and Down)", mx, my);
            tgl("flInvYaw", "Invert Yaw (Left and Right)", mx, my);
            tgl("flToggle", "Toggle Freelook", mx, my);
            secTitle("CONTROLS");
            keyRow(m.kFreelook, "Freelook", mx, my);
            keyRow(m.kEmote, "Emotes", mx, my);
        } else if (page.equals("zoom")) {
            secTitle("GENERAL");
            tgl("zoomToggle", "Toggle Zoom", mx, my);
            tgl("zoomSmoothCam", "Smooth Camera", mx, my);
            tgl("zoomSmooth", "Smooth Zoom", mx, my);
            tgl("zoomScroll", "Scroll Zoom", mx, my);
            sld("zoomScrollSpeed", "Scroll Zoom Speed", 0.1f, 3f, mx, my);
            sld("zoomLevel", "Zoom Level", 1.1f, 10f, mx, my);
            sld("zoomSens", "Zoom Sensitivity", 0.1f, 2f, mx, my);
            secTitle("CONTROLS");
            keyRow(m.kZoom, "Zoom", mx, my);
        } else if (page.equals("lighting")) {
            secTitle("GENERAL");
            tgl("fullBright", "Full Bright", mx, my);
            sld("boost", "Lighting Boost", 1f, 10f, mx, my);
            secTitle("CONTROLS");
            keyRow(m.kFullBright, "Toggle Full Bright", mx, my);
        } else if (page.equals("time")) {
            secTitle("GENERAL");
            sld("timeValue", "Time", 0f, 24000f, "%.0f", mx, my);
            tgl("timeReal", "Real Time", mx, my);
            tgl("timePassage", "Time Passage", mx, my);
            secTitle("CONTROLS");
            keyRow(m.kTimeUp, "Increase Time", mx, my);
            keyRow(m.kTimeDown, "Decrease Time", mx, my);
        } else {
            secTitle("RENDER");
            tgl("teamDist", "Show Distance", mx, my);
            tgl("teamChevron", "Show Chevron", mx, my);
            secTitle("TEAM LOCAL");
            if (m.d.team.isEmpty()) {
                fr.drawStringWithShadow("Vacio. Agrega gente con /team add <jugador>", cx + 4, rowY - scroll + 2, DIM);
                rowY += 16;
            }
            for (int i = 0; i < m.d.team.size(); i++) {
                int y = rowY - scroll;
                fr.drawStringWithShadow(m.d.team.get(i), cx + 8, y + 3, TXT);
                box(cx + cw - 30, y, 18, 14, RED, 0xFFFF6B8B);
                fr.drawStringWithShadow("x", cx + cw - 23, y + 3, TXT);
                hit(cx + cw - 30, y, 18, 14, A_TEAM_DEL, null, i);
                rowY += 18;
            }
        }
        contentH = rowY - start + (top - cy) + 8;
        contentH = Math.max(contentH, 0);
        unclip();
    }

    // ------------------------------------------------------------------ SETTINGS
    private void settings(int mx, int my) {
        FontRenderer fr = fontRendererObj;
        clip(cx, cy, cw, ch);
        rowY = cy + 2;
        colIdx = 0;
        int start = rowY;
        secTitle("GENERAL");
        tgl("apollo", "Apollo (waypoints y teams del servidor)", mx, my);
        tgl("zigzag", "Coordenadas Apollo en ZigZag (probar si un waypoint marca lejos)", mx, my);
        if (colIdx != 0) { rowY += 20; colIdx = 0; }
        rowY += 4;
        button(cx + 4, rowY - scroll, 170, 20, "REENVIAR REGISTRO", BLUE, A_REG, null, 0, mx, my);
        button(cx + 182, rowY - scroll, 150, 20, "EDIT HUD LAYOUT", BLUE_D, A_HUD, null, 0, mx, my);
        rowY += 32;
        secTitle("DIAGNOSTICO DE APOLLO");
        for (String l : m.diag()) {
            for (Object o : fr.listFormattedStringToWidth(l, cw - 12)) {
                fr.drawStringWithShadow((String) o, cx + 6, rowY - scroll, 0xFFD0D0E0);
                rowY += 11;
            }
        }
        rowY += 4;
        fr.drawStringWithShadow("Log completo: .noctur/instances/1.8.9/config/noctur_apollo.log", cx + 6, rowY - scroll, DIM);
        rowY += 14;
        contentH = rowY - start;
        unclip();
    }

    // ------------------------------------------------------------------ WAYPOINTS
    private void waypoints(int mx, int my) {
        FontRenderer fr = fontRendererObj;
        clip(cx, cy, cw, ch);
        int y = cy - scroll;
        int start = y;
        button(cx + 4, y, 190, 20, "+ CREAR WAYPOINT AQUI", GREEN, A_CREATE, null, 0, mx, my);
        button(cx + 202, y, 120, 20, "OPCIONES", BLUE_D, A_OPEN, "waypoints", 0, mx, my);
        y += 30;
        fr.drawStringWithShadow("TUS WAYPOINTS (este servidor)", cx + 4, y, 0xFFB9B9D0);
        y += 13;
        List<NocturMod.Waypoint> l = m.wps();
        if (l.isEmpty()) {
            fr.drawStringWithShadow("No tenes waypoints. Usa N o el boton de arriba.", cx + 8, y + 2, DIM);
            y += 18;
        }
        EntityPlayer p = mc.thePlayer;
        for (int i = 0; i < l.size(); i++) {
            NocturMod.Waypoint w = l.get(i);
            box(cx + 4, y, cw - 8, 20, SOFT, EDGE);
            Gui.drawRect(cx + 8, y + 5, cx + 18, y + 15, 0xFF000000 | w.color);
            fr.drawStringWithShadow(w.name, cx + 24, y + 6, w.visible ? TXT : DIM);
            int dist = p == null ? 0 : (int) Math.sqrt(p.getDistanceSq(w.x + 0.5, w.y, w.z + 0.5));
            String info = w.x + ", " + w.y + ", " + w.z + "  [" + dist + "m]";
            fr.drawStringWithShadow(info, cx + cw - 8 - 64 - fr.getStringWidth(info), y + 6, 0xFFB0B0C4);
            int bx = cx + cw - 8 - 58;
            box(bx, y + 3, 26, 14, w.visible ? GREEN : 0xFF55556B, 0xFF000000);
            spaced(w.visible ? "ON" : "OFF", bx + 13, y + 6, TXT, true);
            hit(bx, y + 3, 26, 14, A_WP_VIS, null, i);
            boolean conf = w.name.equals(confirmDel);
            box(bx + 30, y + 3, 24, 14, conf ? 0xFFFF8A00 : RED, 0xFF000000);
            fr.drawStringWithShadow(conf ? "?" : "x", bx + 40, y + 6, TXT);
            hit(bx + 30, y + 3, 24, 14, A_WP_DEL, null, i);
            y += 24;
        }
        y += 6;
        fr.drawStringWithShadow("DEL SERVIDOR (Apollo)", cx + 4, y, 0xFFB9B9D0);
        y += 13;
        if (Apollo.waypoints.isEmpty()) {
            fr.drawStringWithShadow("Todavia no llego ninguno. Mira SETTINGS > diagnostico.", cx + 8, y + 2, DIM);
            y += 18;
        }
        for (Apollo.Wp w : new ArrayList<Apollo.Wp>(Apollo.waypoints.values())) {
            box(cx + 4, y, cw - 8, 20, SOFT, EDGE);
            Gui.drawRect(cx + 8, y + 5, cx + 18, y + 15, 0xFF000000 | w.color);
            boolean hid = Apollo.hidden.contains(w.name);
            fr.drawStringWithShadow(w.name, cx + 24, y + 6, hid ? DIM : TXT);
            int dist = p == null ? 0 : (int) Math.sqrt(p.getDistanceSq(w.X() + 0.5, w.Y(), w.Z() + 0.5));
            String info = (int) w.X() + ", " + (int) w.Y() + ", " + (int) w.Z() + "  [" + dist + "m]";
            fr.drawStringWithShadow(info, cx + cw - 8 - 34 - fr.getStringWidth(info), y + 6, 0xFFB0B0C4);
            int bx = cx + cw - 8 - 28;
            box(bx, y + 3, 26, 14, hid ? 0xFF55556B : GREEN, 0xFF000000);
            spaced(hid ? "OFF" : "ON", bx + 13, y + 6, TXT, true);
            hit(bx, y + 3, 26, 14, A_SRV_VIS, w.name, 0);
            y += 24;
        }
        contentH = y - start + 4;
        unclip();
    }

    // ------------------------------------------------------------------ entrada
    private void slide(Hit h, int mx) {
        float t = (mx - h.x) / (float) h.w;
        t = Math.max(0f, Math.min(1f, t));
        float v = h.min + t * (h.max - h.min);
        v = Math.round(v * 100f) / 100f;
        m.setF(h.s, v);
    }

    @Override
    protected void mouseClicked(int mx, int my, int btn) throws IOException {
        KeyBinding was = listening;
        listening = null;
        qFocus = false;
        editS = null;
        if (btn != 0) return;
        prevDrag = tab == 3 && page == null && over(prevX0, prevY0, prevW0, prevH0, mx, my);
        lastMx = mx;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!over(h.x, h.y, h.w, h.h, mx, my)) continue;
            if (h.slider) {
                dragging = h;
                slide(h, mx);
            } else {
                if (h.id == A_KEY && keyByIndex(h.n) == was) return;
                act(h);
            }
            return;
        }
    }

    @Override
    protected void mouseClickMove(int mx, int my, int btn, long t) {
        if (dragging != null) slide(dragging, mx);
        else if (prevDrag) { yaw += (mx - lastMx) * 1.5f; lastMx = mx; }
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        if (dragging != null) m.save();
        dragging = null;
        prevDrag = false;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int w = Mouse.getEventDWheel();
        if (w != 0) {
            scroll -= (w > 0 ? 1 : -1) * 20;
            scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - ch)));
        }
    }

    @Override
    protected void keyTyped(char c, int k) throws IOException {
        if (editS != null) {
            String t = m.getS(editS);
            if (k == Keyboard.KEY_ESCAPE || k == Keyboard.KEY_RETURN) { editS = null; m.save(); }
            else if (k == Keyboard.KEY_BACK) { if (t.length() > 0) m.setS(editS, t.substring(0, t.length() - 1)); }
            else if (ChatAllowedCharacters.isAllowedCharacter(c) && t.length() < 100) m.setS(editS, t + c);
            return;
        }
        if (listening != null) {
            if (k != Keyboard.KEY_ESCAPE) listening.setKeyCode(k);
            else listening.setKeyCode(Keyboard.KEY_NONE);
            KeyBinding.resetKeyBindingArrayAndHash();
            mc.gameSettings.saveOptions();
            listening = null;
            return;
        }
        if (qFocus && page == null && (tab == 0 || tab == 3)) {
            if (k == Keyboard.KEY_ESCAPE || k == Keyboard.KEY_RETURN) qFocus = false;
            else if (k == Keyboard.KEY_BACK) { if (q.length() > 0) q = q.substring(0, q.length() - 1); }
            else if (ChatAllowedCharacters.isAllowedCharacter(c) && q.length() < 20) q += c;
            return;
        }
        if (k == Keyboard.KEY_ESCAPE) {
            if (page != null) { page = parentPage(page); scroll = 0; }
            else mc.displayGuiScreen(null);
        }
    }

    private static String parentPage(String p) {
        if (p == null) return null;
        int i = p.indexOf(':');
        return i > 0 ? p.substring(0, i) : null;
    }

    private void act(Hit h) {
        switch (h.id) {
            case A_TAB:
                tab = h.n; page = null; scroll = 0; q = "";
                break;
            case A_CLOSE:
                mc.displayGuiScreen(null);
                break;
            case A_VIEW:
                yaw = h.n;
                break;
            case A_CAT:
                lockCat = h.n; scroll = 0; q = "";
                break;
            case A_EMO:
                if (h.n < 0 || (Emotes.active() && Emotes.cur == h.n && !Emotes.fromWorld)) Emotes.stop();
                else Emotes.play(h.n, false);
                break;
            case A_COS:
                {
                    boolean nv = !m.getB(h.s);
                    m.setB(h.s, nv);
                    if (nv) {   // un solo cosmetico por lugar
                        if (h.s.equals("cosCape") || h.s.equals("cosWings") || h.s.equals("cosDragon") || h.s.equals("cosDemon")) {
                            if (!h.s.equals("cosCape")) m.setB("cosCape", false);
                            if (!h.s.equals("cosWings")) m.setB("cosWings", false);
                            if (!h.s.equals("cosDragon")) m.setB("cosDragon", false);
                            if (!h.s.equals("cosDemon")) m.setB("cosDemon", false);
                        }
                        if (h.s.equals("cosVamp")) m.setB("cosShark", false);
                        if (h.s.equals("cosShark")) m.setB("cosVamp", false);
                    }
                    m.save();
                }
                break;
            case A_FILTER:
                filter = h.s; scroll = 0;
                break;
            case A_OPEN:
                page = h.s; scroll = 0;
                break;
            case A_COL: {
                int cur = m.getI(h.s), ni = 0;
                for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i] == cur) { ni = (i + 1) % PRESETS.length; break; }
                m.setI(h.s, PRESETS[ni]);
                m.save();
                break;
            }
            case A_CYC:
                m.setI(h.s, (m.getI(h.s) + 1) % h.n);
                m.save();
                break;
            case A_TOGGLE_MOD:
                {
                    boolean nv = !m.getB(h.s);
                    m.setB(h.s, nv);
                    if (nv) {   // un solo cosmetico por lugar
                        if (h.s.equals("cosCape") || h.s.equals("cosWings") || h.s.equals("cosDragon") || h.s.equals("cosDemon")) {
                            if (!h.s.equals("cosCape")) m.setB("cosCape", false);
                            if (!h.s.equals("cosWings")) m.setB("cosWings", false);
                            if (!h.s.equals("cosDragon")) m.setB("cosDragon", false);
                            if (!h.s.equals("cosDemon")) m.setB("cosDemon", false);
                        }
                        if (h.s.equals("cosVamp")) m.setB("cosShark", false);
                        if (h.s.equals("cosShark")) m.setB("cosVamp", false);
                    }
                    m.save();
                }
                break;
            case A_BACK:
                page = parentPage(page); scroll = 0;
                break;
            case A_TGL:
                {
                    boolean nv = !m.getB(h.s);
                    m.setB(h.s, nv);
                    if (nv) {   // un solo cosmetico por lugar
                        if (h.s.equals("cosCape") || h.s.equals("cosWings") || h.s.equals("cosDragon") || h.s.equals("cosDemon")) {
                            if (!h.s.equals("cosCape")) m.setB("cosCape", false);
                            if (!h.s.equals("cosWings")) m.setB("cosWings", false);
                            if (!h.s.equals("cosDragon")) m.setB("cosDragon", false);
                            if (!h.s.equals("cosDemon")) m.setB("cosDemon", false);
                        }
                        if (h.s.equals("cosVamp")) m.setB("cosShark", false);
                        if (h.s.equals("cosShark")) m.setB("cosVamp", false);
                    }
                    m.save();
                }
                break;
            case A_TXT:
                editS = h.s;
                break;
            case A_KEY:
                listening = keyByIndex(h.n);
                break;
            case A_CREATE:
                m.addHere();
                break;
            case A_WP_VIS: {
                List<NocturMod.Waypoint> l = m.wps();
                if (h.n < l.size()) { l.get(h.n).visible = !l.get(h.n).visible; m.save(); }
                break;
            }
            case A_WP_DEL: {
                List<NocturMod.Waypoint> l = m.wps();
                if (h.n < l.size()) {
                    String nm = l.get(h.n).name;
                    if (m.d.confirmDelete && !nm.equals(confirmDel)) {
                        confirmDel = nm;
                    } else {
                        l.remove(h.n);
                        confirmDel = null;
                        m.save();
                    }
                }
                break;
            }
            case A_SRV_VIS:
                if (Apollo.hidden.contains(h.s)) Apollo.hidden.remove(h.s);
                else Apollo.hidden.add(h.s);
                break;
            case A_HUD:
                mc.displayGuiScreen(new HudEditor(tab));
                break;
            case A_REG:
                m.registerChannels();
                break;
            case A_SEARCH:
                qFocus = true;
                break;
            case A_TEAM_DEL:
                if (h.n < m.d.team.size()) { m.d.team.remove(h.n); m.save(); }
                break;
            default:
                break;
        }
    }

    // ================================================================== editor de HUD
    public static class HudEditor extends GuiScreen {
        private final int backTab;
        private Hud.Elem sel;
        private Hud.Elem dragE;
        private boolean resizing;
        private int offX, offY;
        private int baseW = 1;

        HudEditor(int backTab) { this.backTab = backTab; }

        @Override
        public boolean doesGuiPauseGame() { return false; }

        @Override
        public void initGui() { Hud.preview = true; }

        @Override
        public void onGuiClosed() { Hud.preview = false; NocturMod.I.save(); }

        private boolean visible(Hud.Elem e) { return NocturMod.I.getB(e.id); }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            Hud.preview = true;
            Gui.drawRect(0, 0, width, height, 0x88000000);
            drawCenteredString(fontRendererObj, "Arrastra para mover  -  esquina o rueda para cambiar el tamano  -  R: reiniciar  -  ESC: volver", width / 2, 8, 0xFFFFFFFF);
            for (Hud.Elem e : Hud.ELEMS) {
                if (!visible(e)) continue;
                int[] r = Hud.rect(e, width, height);
                if (r[2] <= 0 || r[3] <= 0) continue;
                GlStateManager.pushMatrix();
                GlStateManager.translate(r[0], r[1], 0);
                float s = Hud.pos(e.id).s;
                GlStateManager.scale(s, s, 1f);
                e.draw(true);
                GlStateManager.popMatrix();
                GlStateManager.enableBlend();
                boolean isSel = e == sel;
                boolean hov = mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
                int c = isSel ? 0xFF3F8CFF : (hov ? 0xFFFFFFFF : 0x88FFFFFF);
                Gui.drawRect(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1], c);
                Gui.drawRect(r[0] - 1, r[1] + r[3], r[0] + r[2] + 1, r[1] + r[3] + 1, c);
                Gui.drawRect(r[0] - 1, r[1], r[0], r[1] + r[3], c);
                Gui.drawRect(r[0] + r[2], r[1], r[0] + r[2] + 1, r[1] + r[3], c);
                if (isSel || hov) {
                    Gui.drawRect(r[0] + r[2] - 5, r[1] + r[3] - 5, r[0] + r[2] + 2, r[1] + r[3] + 2, 0xFF3F8CFF);
                    String t = e.title + "  " + Math.round(Hud.pos(e.id).s * 100) + "%";
                    int ty = r[1] > 12 ? r[1] - 10 : r[1] + r[3] + 3;
                    fontRendererObj.drawStringWithShadow(t, r[0], ty, 0xFFFFFFFF);
                }
            }
        }

        private Hud.Elem at(int mx, int my) {
            for (int i = Hud.ELEMS.size() - 1; i >= 0; i--) {
                Hud.Elem e = Hud.ELEMS.get(i);
                if (!visible(e)) continue;
                int[] r = Hud.rect(e, width, height);
                if (r[2] > 0 && mx >= r[0] - 2 && mx < r[0] + r[2] + 3 && my >= r[1] - 2 && my < r[1] + r[3] + 3) return e;
            }
            return null;
        }

        @Override
        protected void mouseClicked(int mx, int my, int btn) throws IOException {
            if (btn != 0) return;
            Hud.Elem e = at(mx, my);
            sel = e;
            if (e == null) return;
            int[] r = Hud.rect(e, width, height);
            Hud.Pos p = Hud.pos(e.id);
            dragE = e;
            if (mx >= r[0] + r[2] - 7 && my >= r[1] + r[3] - 7) {
                resizing = true;
                baseW = Math.max(1, Math.round(r[2] / p.s));
                offX = r[0];
            } else {
                resizing = false;
                offX = mx - r[0];
                offY = my - r[1];
            }
        }

        @Override
        protected void mouseClickMove(int mx, int my, int btn, long t) {
            if (dragE == null) return;
            Hud.Pos p = Hud.pos(dragE.id);
            int[] r = Hud.rect(dragE, width, height);
            if (resizing) {
                float ns = (mx - r[0]) / (float) baseW;
                p.s = Math.max(0.5f, Math.min(4f, Math.round(ns * 20f) / 20f));
                // al escalar un elemento anclado a la derecha, lo paso a coordenadas normales
                if (p.right) { p.right = false; p.fx = r[0] / (float) width; p.fy = r[1] / (float) height; }
            } else {
                int nx = Math.max(0, Math.min(width - r[2], mx - offX));
                int ny = Math.max(0, Math.min(height - r[3], my - offY));
                p.right = false;
                p.fx = nx / (float) width;
                p.fy = ny / (float) height;
            }
        }

        @Override
        protected void mouseReleased(int mx, int my, int state) {
            if (dragE != null) NocturMod.I.save();
            dragE = null;
            resizing = false;
        }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int w = Mouse.getEventDWheel();
            if (w == 0) return;
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            Hud.Elem e = at(mx, my);
            if (e == null) e = sel;
            if (e == null) return;
            Hud.Pos p = Hud.pos(e.id);
            int[] r = Hud.rect(e, width, height);
            if (p.right) { p.right = false; p.fx = r[0] / (float) width; p.fy = r[1] / (float) height; }
            p.s = Math.max(0.5f, Math.min(4f, Math.round((p.s + (w > 0 ? 0.1f : -0.1f)) * 20f) / 20f));
            sel = e;
        }

        @Override
        protected void keyTyped(char c, int k) throws IOException {
            if (k == Keyboard.KEY_ESCAPE) {
                NocturMod.I.save();
                Hud.preview = false;
                mc.displayGuiScreen(new LunarGui(backTab, null));
            } else if (k == Keyboard.KEY_R && sel != null) {
                NocturMod.I.d.hud.remove(sel.id);
            }
        }
    }
}
