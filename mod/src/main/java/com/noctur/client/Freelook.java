package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Freelook: mira alrededor sin girar a tu personaje (mantene la tecla; por defecto ALT izquierdo). */
public class Freelook {
    static boolean active, toggled, wasDown;
    static float camYaw, camPitch, lockYaw, lockPitch;
    static int prevView;

    private static void lock(EntityPlayerSP p) {
        p.rotationYaw = p.prevRotationYaw = lockYaw;
        p.rotationPitch = p.prevRotationPitch = lockPitch;
    }

    private static void cam(EntityPlayerSP p) {
        p.rotationYaw = p.prevRotationYaw = camYaw;
        p.rotationPitch = p.prevRotationPitch = camPitch;
    }

    private static void begin(Minecraft mc, EntityPlayerSP p, NocturMod m) {
        active = true;
        camYaw = lockYaw = p.rotationYaw;
        camPitch = lockPitch = p.rotationPitch;
        prevView = mc.gameSettings.thirdPersonView;
        int mode = m.getI("flMode");
        mc.gameSettings.thirdPersonView = mode == 0 ? 0 : (mode == 1 ? 1 : 2);
    }

    static void end(Minecraft mc) {
        if (!active) return;
        active = false;
        EntityPlayerSP p = mc.thePlayer;
        if (p != null) lock(p);
        mc.gameSettings.thirdPersonView = prevView;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            EntityPlayerSP p = mc.thePlayer;
            if (m == null || p == null || mc.theWorld == null) { active = false; return; }
            boolean can = m.getB("freelook") && mc.currentScreen == null;
            boolean down = m.kFreelook.isKeyDown();
            boolean want;
            if (m.getB("flToggle")) {
                if (down && !wasDown) toggled = !toggled;
                want = can && toggled;
            } else {
                toggled = false;
                want = can && down;
            }
            wasDown = down;
            if (want && !active) begin(mc, p, m);
            else if (!want && active) end(mc);
            if (active) lock(p);
        } catch (Throwable t) { active = false; }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent e) {
        if (!active) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            EntityPlayerSP p = mc.thePlayer;
            if (p == null || m == null) return;
            if (e.phase == TickEvent.Phase.START) {
                cam(p);
            } else {
                float dy = p.rotationYaw - camYaw, dp = p.rotationPitch - camPitch;
                camYaw += m.getB("flInvYaw") ? -dy : dy;
                camPitch += m.getB("flInvPitch") ? -dp : dp;
                if (camPitch > 90f) camPitch = 90f;
                if (camPitch < -90f) camPitch = -90f;
                lock(p);
            }
        } catch (Throwable t) { active = false; }
    }
}
