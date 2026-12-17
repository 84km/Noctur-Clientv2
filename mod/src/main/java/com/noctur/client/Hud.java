package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Elementos del HUD: cada uno se puede mover y cambiar de tamano (editor: EDIT HUD LAYOUT). */
final class Hud {

    static class Pos {
        float fx, fy, s = 1f;
        boolean right;
        Pos() { }
        Pos(float fx, float fy, float s, boolean right) { this.fx = fx; this.fy = fy; this.s = s; this.right = right; }
    }

    /** true mientras el editor esta abierto: los elementos muestran datos de ejemplo. */
    static boolean preview = false;

    static abstract class Elem {
        final String id, title;
        Elem(String id, String title) { this.id = id; this.title = title; }
        /** Dibuja en (0,0) a escala 1 (si render) y devuelve {ancho, alto}. */
        abstract int[] draw(boolean render);
    }

    static final List<Elem> ELEMS = new ArrayList<Elem>();

    static {
        ELEMS.add(new CoordsE());
        ELEMS.add(new SprintE());
        ELEMS.add(new FpsE());
        ELEMS.add(new CpsE());
        ELEMS.add(new HudMods.ClockE());
        ELEMS.add(new PotionsE());
        ELEMS.add(new ScoreboardE());
        ELEMS.add(new CooldownsE());
        ELEMS.add(new HudMods.KeysE());
        ELEMS.add(new HudMods.ArmorE());
        ELEMS.add(new HudMods.PotCountE());
    }

    private static Pos def(String id) {
        if (id.equals("coords")) return new Pos(0.004f, 0.008f, 1f, false);
        if (id.equals("sprint")) return new Pos(0.004f, 0.10f, 1f, false);
        if (id.equals("fps")) return new Pos(0.004f, 0.16f, 1f, false);
        if (id.equals("cps")) return new Pos(0.004f, 0.21f, 1f, false);
        if (id.equals("clock")) return new Pos(0.004f, 0.26f, 1f, false);
        if (id.equals("potions")) return new Pos(0.004f, 0.78f, 1f, false);
        if (id.equals("keystrokes")) return new Pos(0.03f, 0.55f, 1f, false);
        if (id.equals("armor")) return new Pos(0.004f, 0.35f, 1f, false);
        if (id.equals("potcount")) return new Pos(0.004f, 0.70f, 1f, false);
        if (id.equals("scoreboard")) return new Pos(0f, 0.30f, 1f, true);
        return new Pos(0.88f, 0.70f, 1f, false);
    }

    static Pos pos(String id) {
        Map<String, Pos> m = NocturMod.I.d.hud;
        Pos p = m.get(id);
        if (p == null) {
            p = def(id);
            m.put(id, p);
        }
        if (p.s < 0.3f) p.s = 0.3f;
        if (p.s > 4f) p.s = 4f;
        return p;
    }

    /** Rectangulo en pantalla {x, y, ancho, alto} ya escalado. */
    static int[] rect(Elem e, int sw, int sh) {
        int[] sz = e.draw(false);
        Pos p = pos(e.id);
        int w = Math.round(sz[0] * p.s), h = Math.round(sz[1] * p.s);
        int x = p.right ? sw - w - 1 : Math.round(p.fx * sw);
        int y = Math.round(p.fy * sh);
        x = Math.max(0, Math.min(x, Math.max(0, sw - w)));
        y = Math.max(0, Math.min(y, Math.max(0, sh - h)));
        return new int[]{x, y, w, h};
    }

    static void renderAll(int sw, int sh) {
        NocturMod m = NocturMod.I;
        for (Elem e : ELEMS) {
            if (!m.getB(e.id)) continue;
            int[] r = rect(e, sw, sh);
            if (r[2] <= 0 || r[3] <= 0) continue;
            GlStateManager.pushMatrix();
            GlStateManager.translate(r[0], r[1], 0);
            float s = pos(e.id).s;
            GlStateManager.scale(s, s, 1f);
            e.draw(true);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    // ------------------------------------------------------------------ utilidades
    private static boolean on(String k) { return NocturMod.I.getB(k); }

    private static void box(boolean render, int w, int h, String bgKey) {
        if (render && (bgKey == null || on(bgKey))) Gui.drawRect(0, 0, w, h, 0x66000000);
    }

    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private static String roman(int n) { return n >= 1 && n <= 10 ? ROMAN[n] : String.valueOf(n); }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 255, cb = (b >>> sh) & 255;
            r |= ((int) (ca + (cb - ca) * t) & 255) << sh;
        }
        return r;
    }

    // ------------------------------------------------------------------ coordenadas (estilo Lunar)
    static final class CoordsE extends Elem {
        CoordsE() { super("coords", "Coordinates"); }

        int[] draw(boolean render) {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            FontRenderer fr = mc.fontRendererObj;
            EntityPlayerSP p = mc.thePlayer;
            int px = p == null ? 0 : (int) Math.floor(p.posX), py = p == null ? 64 : (int) Math.floor(p.posY),
                    pz = p == null ? 0 : (int) Math.floor(p.posZ);
            List<String> ln = new ArrayList<String>();
            ln.add("X: " + px);
            ln.add("Y: " + py);
            ln.add("Z: " + pz);
            String biome = null;
            if (m.getB("coordBiome")) {
                biome = "Plains";
                if (p != null && mc.theWorld != null) {
                    try { biome = mc.theWorld.getBiomeGenForCoords(new BlockPos(p.posX, 0, p.posZ)).biomeName; }
                    catch (Throwable t) { biome = "?"; }
                }
            }
            String sign = null, dr = null;
            if (m.getB("coordDir")) {
                EnumFacing f = p == null ? EnumFacing.EAST : p.getHorizontalFacing();
                dr = f == EnumFacing.NORTH ? "N" : f == EnumFacing.SOUTH ? "S" : f == EnumFacing.EAST ? "E" : "W";
                sign = (f == EnumFacing.EAST || f == EnumFacing.SOUTH) ? "+" : "-";
            }
            int w = 0;
            for (String s : ln) w = Math.max(w, fr.getStringWidth(s));
            if (biome != null) w = Math.max(w, fr.getStringWidth("Biome: " + biome));
            int W = w + 12 + (dr != null ? 22 : 0);
            int rows = ln.size() + (biome != null ? 1 : 0);
            int H = rows * 11 + 6;
            if (render) {
                if (m.getB("coordBg")) Gui.drawRect(0, 0, W, H, 0x78000000);
                for (int i = 0; i < ln.size(); i++) fr.drawStringWithShadow(ln.get(i), 6, 4 + i * 11, 0xFFFFFF);
                if (biome != null) {
                    fr.drawStringWithShadow("Biome: ", 6, 4 + 3 * 11, 0xFFFFFF);
                    fr.drawStringWithShadow(biome, 6 + fr.getStringWidth("Biome: "), 4 + 3 * 11, 0x55FF55);
                }
                if (dr != null) {
                    fr.drawStringWithShadow(sign, W - 6 - fr.getStringWidth(sign), 4, 0xFFFFFF);
                    fr.drawStringWithShadow(dr, W - 6 - fr.getStringWidth(dr), 4 + 11, 0xFFFFFF);
                }
            }
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ sprint / sneak
    static final class SprintE extends Elem {
        SprintE() { super("sprint", "Toggle Sneak/Sprint"); }

        int[] draw(boolean render) {
            NocturMod m = NocturMod.I;
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            String s;
            int col = 0xFFFFFF;
            if (m.getB("toggleSneak") && m.feat != null && m.feat.sneakOn) s = "[Sneaking (Toggled)]";
            else if (m.sprintOn) s = "[Sprinting (Toggled)]";
            else { s = "[Sprint desactivado]"; col = 0xFF8888; }
            int W = fr.getStringWidth(s) + 8, H = 14;
            if (render) {
                Gui.drawRect(0, 0, W, H, 0x66000000);
                fr.drawStringWithShadow(s, 4, 3, col);
            }
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ FPS
    static final class FpsE extends Elem {
        FpsE() { super("fps", "FPS"); }

        int[] draw(boolean render) {
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            String s = "FPS: " + Minecraft.getDebugFPS();
            int W = Math.max(fr.getStringWidth("FPS: 000"), fr.getStringWidth(s)) + 8, H = 14;
            box(render, W, H, "bg_fps");
            if (render) fr.drawStringWithShadow(s, 4, 3, 0xFFFFFF);
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ CPS
    static final class CpsE extends Elem {
        CpsE() { super("cps", "CPS"); }

        int[] draw(boolean render) {
            NocturMod m = NocturMod.I;
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            int l = m.feat == null ? 0 : m.feat.cps(true), r = m.feat == null ? 0 : m.feat.cps(false);
            String s = "CPS: " + l + " | " + r;
            int W = Math.max(fr.getStringWidth("CPS: 00 | 00"), fr.getStringWidth(s)) + 8, H = 14;
            box(render, W, H, "bg_cps");
            if (render) fr.drawStringWithShadow(s, 4, 3, 0xFFFFFF);
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ efectos de pocion (estilo Lunar)
    private static final ResourceLocation INV = new ResourceLocation("textures/gui/container/inventory.png");
    private static final Gui GUI = new Gui();

    static final class PotionsE extends Elem {
        PotionsE() { super("potions", "Potion Effects"); }

        int[] draw(boolean render) {
            Minecraft mc = Minecraft.getMinecraft();
            FontRenderer fr = mc.fontRendererObj;
            List<String> names = new ArrayList<String>(), times = new ArrayList<String>();
            List<Integer> icons = new ArrayList<Integer>();
            if (preview) {
                names.add("Speed II"); times.add("**:**"); icons.add(Integer.valueOf(0));
                names.add("Fire Resistance"); times.add("**:**"); icons.add(Integer.valueOf(3));
            } else if (mc.thePlayer != null) {
                Collection<?> fx = mc.thePlayer.getActivePotionEffects();
                for (Object o : fx) {
                    PotionEffect pe = (PotionEffect) o;
                    Potion pt = Potion.potionTypes[pe.getPotionID()];
                    names.add(I18n.format(pe.getEffectName(), new Object[0]) + (pe.getAmplifier() > 0 ? " " + roman(pe.getAmplifier() + 1) : ""));
                    times.add(Potion.getDurationString(pe));
                    icons.add(Integer.valueOf(pt != null && pt.hasStatusIcon() ? pt.getStatusIconIndex() : -1));
                }
            }
            if (names.isEmpty()) return new int[]{0, 0};
            int w = 0;
            for (int i = 0; i < names.size(); i++) w = Math.max(w, Math.max(fr.getStringWidth(names.get(i)), fr.getStringWidth(times.get(i))));
            int W = w + 30, H = names.size() * 22 + 4;
            if (render) {
                if (on("bg_potions")) Gui.drawRect(0, 0, W, H, 0x78000000);
                for (int i = 0; i < names.size(); i++) {
                    int y = 2 + i * 22;
                    int ic = icons.get(i).intValue();
                    if (ic >= 0) {
                        GlStateManager.enableBlend();
                        GlStateManager.color(1f, 1f, 1f, 1f);
                        mc.getTextureManager().bindTexture(INV);
                        GUI.drawTexturedModalRect(4, y + 2, ic % 8 * 18, 198 + ic / 8 * 18, 18, 18);
                    }
                    fr.drawStringWithShadow(names.get(i), 26, y + 2, 0xFFFFFF);
                    fr.drawStringWithShadow(times.get(i), 26, y + 12, 0xAAAAAA);
                }
            }
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ scoreboard
    static final class ScoreboardE extends Elem {
        ScoreboardE() { super("scoreboard", "Scoreboard"); }

        int[] draw(boolean render) {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            if (!preview && m.getB("sbHide")) return new int[]{0, 0};
            FontRenderer fr = mc.fontRendererObj;
            String title;
            List<String> names = new ArrayList<String>(), pts = new ArrayList<String>();
            ScoreObjective obj = preview || m.feat == null ? null : m.feat.hiddenObj;
            if (obj == null) {
                if (!preview) return new int[]{0, 0};
                title = "NOCTUR";
                names.add("Kills: 0"); pts.add("0");
                names.add("Deaths: 0"); pts.add("0");
                names.add("Team: Ejemplo"); pts.add("1");
            } else {
                Scoreboard sb = mc.theWorld.getScoreboard();
                title = obj.getDisplayName();
                List<Score> all = new ArrayList<Score>();
                for (Object o : sb.getSortedScores(obj)) {
                    Score sc = (Score) o;
                    if (sc.getPlayerName() != null && !sc.getPlayerName().startsWith("#")) all.add(sc);
                }
                if (all.size() > 15) all = all.subList(all.size() - 15, all.size());
                // el primero de la lista (menor puntaje) va abajo: lo dibujo de arriba hacia abajo al reves
                for (int i = all.size() - 1; i >= 0; i--) {
                    Score sc = all.get(i);
                    ScorePlayerTeam t = sb.getPlayersTeam(sc.getPlayerName());
                    names.add(ScorePlayerTeam.formatPlayerName(t, sc.getPlayerName()));
                    pts.add(String.valueOf(sc.getScorePoints()));
                }
            }
            boolean hideNums = m.getB("sbHideNums");
            int lh = fr.FONT_HEIGHT;
            int w = fr.getStringWidth(title);
            for (int i = 0; i < names.size(); i++) {
                int lw = fr.getStringWidth(names.get(i)) + (hideNums ? 0 : 10 + fr.getStringWidth(pts.get(i)));
                w = Math.max(w, lw);
            }
            int W = w + 8, H = (names.size() + 1) * lh + 3;
            if (render) {
                boolean sh = m.getB("sbShadow");
                Gui.drawRect(0, 0, W, lh + 1, m.getI("sbHeader"));
                Gui.drawRect(0, lh + 1, W, H, m.getI("sbBg"));
                drawS(fr, title, (W - fr.getStringWidth(title)) / 2, 1, 0xFFFFFFFF, sh);
                for (int i = 0; i < names.size(); i++) {
                    int y = lh + 2 + i * lh;
                    drawS(fr, names.get(i), 4, y, 0xFFFFFFFF, sh);
                    if (!hideNums) drawS(fr, pts.get(i), W - 4 - fr.getStringWidth(pts.get(i)), y, 0xFFFF5555, sh);
                }
                if (m.getB("sbBorder")) {
                    int c = m.getI("sbBorderCol");
                    Gui.drawRect(0, 0, W, 1, c);
                    Gui.drawRect(0, H - 1, W, H, c);
                    Gui.drawRect(0, 0, 1, H, c);
                    Gui.drawRect(W - 1, 0, W, H, c);
                }
            }
            return new int[]{W, H};
        }

        private void drawS(FontRenderer fr, String s, int x, int y, int c, boolean shadow) {
            if (shadow) fr.drawStringWithShadow(s, x, y, c);
            else fr.drawString(s, x, y, c);
        }
    }

    // ------------------------------------------------------------------ cooldowns (Apollo)
    private static final Map<String, ItemStack> ICONS = new HashMap<String, ItemStack>();

    private static ItemStack iconFor(String name) {
        if (name == null) return null;
        ItemStack st = ICONS.get(name);
        if (st == null && !ICONS.containsKey(name)) {
            Item it = (Item) Item.itemRegistry.getObject(new ResourceLocation(name.toLowerCase()));
            st = it == null ? null : new ItemStack(it);
            ICONS.put(name, st);
        }
        return st;
    }

    private static void ring(double cx, double cy, double r1, double r2, float frac, int argb) {
        if (frac <= 0f) return;
        int a = argb >>> 24 & 255, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        int segs = Math.max(2, (int) (56 * Math.min(1f, frac)));
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= segs; i++) {
            double ang = -Math.PI / 2 + 2 * Math.PI * Math.min(1f, frac) * i / segs;
            double c = Math.cos(ang), s = Math.sin(ang);
            wr.pos(cx + c * r2, cy + s * r2, 0).color(r, g, b, a).endVertex();
            wr.pos(cx + c * r1, cy + s * r1, 0).color(r, g, b, a).endVertex();
        }
        t.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    static final class CooldownsE extends Elem {
        CooldownsE() { super("cooldowns", "Cooldowns"); }

        int[] draw(boolean render) {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            FontRenderer fr = mc.fontRendererObj;
            List<Apollo.Cd> list = new ArrayList<Apollo.Cd>();
            long now = System.currentTimeMillis();
            if (preview) {
                Apollo.Cd a = new Apollo.Cd(); a.name = "Pearl"; a.item = "ENDER_PEARL"; a.start = now - 1000; a.dur = 16000; list.add(a);
                Apollo.Cd b = new Apollo.Cd(); b.name = "Gapple"; b.item = "GOLDEN_APPLE"; b.start = now - 3000; b.dur = 30000; list.add(b);
            } else {
                for (Apollo.Cd c : new ArrayList<Apollo.Cd>(Apollo.cooldowns.values())) {
                    if (now - c.start >= c.dur) Apollo.cooldowns.remove(c.name);
                    else list.add(c);
                }
            }
            if (list.isEmpty()) return new int[]{0, 0};
            boolean horiz = m.getI("cdMode") == 1;
            int rowW = 34 + fr.getStringWidth("00.0s"), rowH = 30;
            int W = horiz ? rowW * list.size() : rowW, H = horiz ? rowH : rowH * list.size();
            if (render) {
                int start = m.getI("cdStart"), end = m.getI("cdEnd"), edge = m.getI("cdEdge"), txt = m.getI("cdText");
                for (int i = 0; i < list.size(); i++) {
                    Apollo.Cd c = list.get(i);
                    int x = horiz ? i * rowW : 0, y = horiz ? 0 : i * rowH;
                    long left = Math.max(0, c.dur - (now - c.start));
                    float frac = c.dur <= 0 ? 0f : left / (float) c.dur;
                    double cx = x + 15, cy = y + 15;
                    ring(cx, cy, 12.5, 14, 1f, edge);
                    ring(cx, cy, 10.5, 12.5, frac, mix(start, end, 1f - frac));
                    ItemStack st = iconFor(c.item);
                    if (st != null) {
                        RenderHelper.enableGUIStandardItemLighting();
                        mc.getRenderItem().renderItemAndEffectIntoGUI(st, x + 7, y + 7);
                        RenderHelper.disableStandardItemLighting();
                        GlStateManager.disableLighting();
                        GlStateManager.enableBlend();
                    } else {
                        fr.drawStringWithShadow("?", (int) cx - 2, (int) cy - 4, 0xFFFFFFFF);
                    }
                    fr.drawStringWithShadow(String.format("%.1fs", left / 1000.0), x + 34, y + 11, txt | 0xFF000000);
                }
                GlStateManager.color(1f, 1f, 1f, 1f);
            }
            return new int[]{W, H};
        }
    }
}
