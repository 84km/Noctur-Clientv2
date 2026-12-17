package com.noctur.client;

import java.util.ArrayList;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.GL11;

/**
 * Nametags (como el mod de Lunar): sombra, opacidad, nametag propio en tercera persona,
 * color propio, ocultar en F1 y teclas para ocultar todos / solo jugadores.
 * Cancelamos el nametag de vanilla de los jugadores y lo dibujamos nosotros.
 */
public class Nametags {
    static boolean allHidden, playersHidden;

    static void defaults() {
        NocturMod.DB.put("nametags", false);
        NocturMod.DB.put("ntShadow", false); NocturMod.DB.put("ntThird", true); NocturMod.DB.put("ntMsg", true);
        NocturMod.DB.put("ntHideF1", false); NocturMod.DB.put("ntOwnRep", false);
        NocturMod.DF.put("ntOpacity", 1f);
        NocturMod.DI.put("ntOwnCol", 0xFF55FFFF);
    }

    // ---------------------------------------------------------------- cancelar el de vanilla
    @SubscribeEvent
    @SuppressWarnings("rawtypes")
    public void specials(RenderLivingEvent.Specials.Pre e) {
        try {
            if (!NocturMod.I.getB("nametags")) return;
            if (allHidden) { e.setCanceled(true); return; }
            if (e.entity instanceof EntityPlayer) e.setCanceled(true);   // lo dibujamos nosotros
        } catch (Throwable t) { }
    }

    // ---------------------------------------------------------------- dibujar
    @SubscribeEvent
    public void world(RenderWorldLastEvent e) {
        try {
            NocturMod m = NocturMod.I;
            if (!m.getB("nametags") || allHidden || playersHidden) return;
            Minecraft mc = Minecraft.getMinecraft();
            Entity v = mc.getRenderViewEntity();
            if (mc.theWorld == null || mc.thePlayer == null || v == null) return;
            if (mc.gameSettings.hideGUI && m.getB("ntHideF1")) return;
            float op = Math.max(0f, Math.min(1f, m.getF("ntOpacity")));
            if (op <= 0.02f) return;
            float pt = e.partialTicks;
            double vx = v.lastTickPosX + (v.posX - v.lastTickPosX) * pt;
            double vy = v.lastTickPosY + (v.posY - v.lastTickPosY) * pt;
            double vz = v.lastTickPosZ + (v.posZ - v.lastTickPosZ) * pt;
            boolean third = mc.gameSettings.thirdPersonView != 0;
            for (EntityPlayer p : new ArrayList<EntityPlayer>(mc.theWorld.playerEntities)) {
                boolean self = p == mc.thePlayer;
                if (self && !(third && m.getB("ntThird"))) continue;
                if (!self && !visible(p, mc.thePlayer)) continue;
                if (p.riddenByEntity != null) continue;
                double dsq = p.getDistanceSqToEntity(v);
                boolean sneak = p.isSneaking();
                double lim = sneak ? 32 : 64;
                if (!self && dsq >= lim * lim) continue;
                double x = p.lastTickPosX + (p.posX - p.lastTickPosX) * pt - vx;
                double y = p.lastTickPosY + (p.posY - p.lastTickPosY) * pt - vy + p.height + 0.5;
                double z = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * pt - vz;
                String name = p.getDisplayName().getFormattedText();
                boolean force = false;
                int col = 0xFFFFFF;
                if (self && m.getB("ntOwnRep")) {
                    name = EnumChatFormatting.getTextWithoutFormattingCodes(name);
                    col = m.getI("ntOwnCol");
                    force = true;
                }
                FontRenderer fr = mc.fontRendererObj;
                if (!sneak && dsq < 100 * 100) {
                    Scoreboard sb = p.getWorldScoreboard();
                    ScoreObjective ob = sb == null ? null : sb.getObjectiveInDisplaySlot(2);
                    if (ob != null) {
                        Score sc = sb.getValueFromObjective(p.getName(), ob);
                        draw(sc.getScorePoints() + " " + ob.getDisplayName(), x, y, z, false, 0xFFFFFF, false, op);
                        y += fr.FONT_HEIGHT * 1.15f * 0.02666667f;
                    }
                }
                draw(name, x, y, z, sneak, col, force, op);
            }
        } catch (Throwable t) { }
    }

    /** Mismas reglas de visibilidad que vanilla (invisibles y equipos con nametag oculto). */
    private static boolean visible(EntityPlayer p, EntityPlayer me) {
        if (p.isInvisibleToPlayer(me)) return false;
        Team t = p.getTeam();
        if (t == null) return true;
        Team mine = me.getTeam();
        String vis = t.getNameTagVisibility().name();
        if (vis.equals("NEVER")) return false;
        if (vis.equals("HIDE_FOR_OTHER_TEAMS")) return mine == null || t.isSameTeam(mine);
        if (vis.equals("HIDE_FOR_OWN_TEAM")) return mine == null || !t.isSameTeam(mine);
        return true;
    }

    private static int alpha(float f) {
        return Math.max(5, Math.min(255, Math.round(f * 255f)));
    }

    private void draw(String text, double x, double y, double z, boolean sneak, int rgb, boolean force, float op) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderManager rm = mc.getRenderManager();
        FontRenderer fr = mc.fontRendererObj;
        boolean sh = NocturMod.I.getB("ntShadow");
        float s = 0.02666667f;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y, (float) z);
        GL11.glNormal3f(0f, 1f, 0f);
        GlStateManager.rotate(-rm.playerViewY, 0f, 1f, 0f);
        GlStateManager.rotate(rm.playerViewX, 1f, 0f, 0f);
        GlStateManager.scale(-s, -s, s);
        if (sneak) GlStateManager.translate(0f, 9.374999f, 0f);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        if (!sneak) GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int w = fr.getStringWidth(text) / 2;
        Gui.drawRect(-w - 1, -1, w + 1, 8, alpha(0.25f * op) << 24);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int ghost = (alpha(0.125f * op) << 24) | 0xFFFFFF;
        int full = (alpha(op) << 24) | (force ? (rgb & 0xFFFFFF) : 0xFFFFFF);
        fr.drawString(text, (float) -w, 0f, force ? ((alpha(0.125f * op) << 24) | (rgb & 0xFFFFFF)) : ghost, false);
        if (!sneak) {
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            fr.drawString(text, (float) -w, 0f, full, sh);
        }
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    // ---------------------------------------------------------------- teclas
    public static class Tick {
        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            NocturMod m = NocturMod.I;
            Minecraft mc = Minecraft.getMinecraft();
            boolean a = false, b = false;
            while (m.kNtAll.isPressed()) a = !a;
            while (m.kNtPl.isPressed()) b = !b;
            if (mc.thePlayer == null || mc.currentScreen != null || !m.getB("nametags")) return;
            if (a) {
                allHidden = !allHidden;
                say(mc, "Todos los nametags: " + (allHidden ? EnumChatFormatting.RED + "ocultos" : EnumChatFormatting.GREEN + "visibles"));
            }
            if (b) {
                playersHidden = !playersHidden;
                say(mc, "Nametags de jugadores: " + (playersHidden ? EnumChatFormatting.RED + "ocultos" : EnumChatFormatting.GREEN + "visibles"));
            }
        }

        private void say(Minecraft mc, String t) {
            if (!NocturMod.I.getB("ntMsg")) return;
            mc.thePlayer.addChatMessage(new ChatComponentText(EnumChatFormatting.LIGHT_PURPLE + "[Noctur] " + EnumChatFormatting.WHITE + t));
        }
    }
}
