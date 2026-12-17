package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Crosshair personalizable (normal / aliado / enemigo), como el mod Crosshair de Lunar. */
public class Crosshair {
    static void defaults() {
        NocturMod.DB.put("crosshair", false);
        NocturMod.DB.put("chNormal", true); NocturMod.DB.put("chFriend", false); NocturMod.DB.put("chEnemy", false); NocturMod.DB.put("chThird", true);
        String[] p = {"n", "f", "e"};
        int[] col = {0xFFFFFFFF, 0xFF55FF55, 0xFFFF5555};
        for (int i = 0; i < 3; i++) {
            NocturMod.DF.put("ch" + p[i] + "Size", 5f); NocturMod.DF.put("ch" + p[i] + "Thick", 1f); NocturMod.DF.put("ch" + p[i] + "Gap", 2f);
            NocturMod.DB.put("ch" + p[i] + "Dot", false); NocturMod.DB.put("ch" + p[i] + "Outline", true); NocturMod.DB.put("ch" + p[i] + "T", false);
            NocturMod.DI.put("ch" + p[i] + "Col", col[i]); NocturMod.DI.put("ch" + p[i] + "OutCol", 0xFF000000);
        }
    }

    private static boolean friend(Entity e) {
        NocturMod m = NocturMod.I;
        String n = e.getName();
        for (String t : m.d.team) if (t.equalsIgnoreCase(n)) return true;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (e instanceof net.minecraft.entity.EntityLivingBase) {
                net.minecraft.entity.EntityLivingBase le = (net.minecraft.entity.EntityLivingBase) e;
                if (le.getTeam() != null && mc.thePlayer.getTeam() != null && le.isOnSameTeam(mc.thePlayer)) return true;
            }
        } catch (Throwable t) { }
        return false;
    }

    @SubscribeEvent
    public void pre(RenderGameOverlayEvent.Pre e) {
        if (e.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        try {
            NocturMod m = NocturMod.I;
            Minecraft mc = Minecraft.getMinecraft();
            if (m == null || !m.getB("crosshair") || mc.thePlayer == null) return;
            if (mc.gameSettings.thirdPersonView != 0 && !m.getB("chThird")) { e.setCanceled(true); return; }
            String p = "n";
            MovingObjectPosition mop = mc.objectMouseOver;
            if (mop != null && mop.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY && mop.entityHit instanceof EntityPlayer) {
                if (friend(mop.entityHit)) { if (m.getB("chFriend")) p = "f"; }
                else if (m.getB("chEnemy")) p = "e";
            }
            if (p.equals("n") && !m.getB("chNormal")) return;   // se deja el crosshair de Minecraft
            e.setCanceled(true);
            draw(m, p, mc);
        } catch (Throwable t) { }
    }

    static void draw(NocturMod m, String p, Minecraft mc) {
        ScaledResolution sr = new ScaledResolution(mc);
        draw(m, p, sr.getScaledWidth() / 2, sr.getScaledHeight() / 2);
    }

    static void draw(NocturMod m, String p, int cx, int cy) {
        int size = Math.max(1, Math.round(m.getF("ch" + p + "Size")));
        int th = Math.max(1, Math.round(m.getF("ch" + p + "Thick")));
        int gap = Math.max(0, Math.round(m.getF("ch" + p + "Gap")));
        int col = m.getI("ch" + p + "Col"), oc = m.getI("ch" + p + "OutCol");
        boolean outline = m.getB("ch" + p + "Outline"), dot = m.getB("ch" + p + "Dot"), tstyle = m.getB("ch" + p + "T");
        int h0 = -(th / 2), h1 = h0 + th;   // eje central
        // cada brazo como rectangulo [x0,y0,x1,y1]
        int[][] arms = {
                {cx + h0, cy - gap - size, cx + h1, cy - gap},   // arriba
                {cx + h0, cy + gap, cx + h1, cy + gap + size},   // abajo
                {cx - gap - size, cy + h0, cx - gap, cy + h1},   // izquierda
                {cx + gap, cy + h0, cx + gap + size, cy + h1}};  // derecha
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 0 && !outline) continue;
            int o = pass == 0 ? 1 : 0;
            int c = pass == 0 ? oc : col;
            for (int i = 0; i < 4; i++) {
                if (tstyle && i == 0) continue;
                Gui.drawRect(arms[i][0] - o, arms[i][1] - o, arms[i][2] + o, arms[i][3] + o, c);
            }
            if (dot) Gui.drawRect(cx + h0 - o, cy + h0 - o, cx + h1 + o, cy + h1 + o, c);
        }
    }
}
