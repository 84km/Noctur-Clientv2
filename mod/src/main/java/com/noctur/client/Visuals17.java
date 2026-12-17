package com.noctur.client;

import java.lang.reflect.Field;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 1.7 Visuals: comportamientos de 1.7 que se pueden reproducir desde un mod de Forge sin tocar el codigo de Minecraft.
 *  - Use Item While Digging: romper bloques mientras bloqueas / comes / tensas el arco.
 *  - Always Swing: el brazo se mueve mientras mantenes el click izquierdo usando un item.
 *  - Sin animacion de equipar (opcional).
 */
public class Visuals17 {
    private boolean digging;
    private Field fItem, fSlot, fCur, fPrev;
    private boolean fieldsTried;

    static void defaults() {
        NocturMod.DB.put("visuals17", false);
        NocturMod.DB.put("uvAnim", true); NocturMod.DB.put("uvItems", true); NocturMod.DB.put("uvDig", true); NocturMod.DB.put("uvSwing", true);
        NocturMod.DB.put("uvParticles", true); NocturMod.DB.put("uvNoEquip", false);
        NocturMod.DB.put("uvSword", true); NocturMod.DB.put("uvBow", true); NocturMod.DB.put("uvFood", true);
    }

    /** El item que se esta usando entra en los filtros de la pagina Items? */
    private static boolean itemOk(NocturMod m, ItemStack s) {
        if (s == null) return false;
        String a = String.valueOf(s.getItemUseAction());
        if (!m.getB("uvItems")) return a.equals("BLOCK") || a.equals("BOW") || a.equals("EAT") || a.equals("DRINK");
        if (a.equals("BLOCK")) return m.getB("uvSword");
        if (a.equals("BOW")) return m.getB("uvBow");
        if (a.equals("EAT") || a.equals("DRINK")) return m.getB("uvFood");
        return false;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        try {
            NocturMod m = NocturMod.I;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer == null || mc.theWorld == null || !m.getB("visuals17")) { digging = false; return; }
            if (m.getB("uvAnim") && m.getB("uvNoEquip")) noEquip(mc);
            boolean att = mc.currentScreen == null && mc.inGameHasFocus && mc.gameSettings.keyBindAttack.isKeyDown();
            boolean use = mc.thePlayer.isUsingItem() && itemOk(m, mc.thePlayer.getHeldItem());
            if (use && att) {
                MovingObjectPosition o = mc.objectMouseOver;
                if (m.getB("uvDig") && o != null && o.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                    BlockPos pos = o.getBlockPos();
                    if (mc.theWorld.getBlockState(pos).getBlock().getMaterial() != net.minecraft.block.material.Material.air) {
                        if (mc.playerController.onPlayerDamageBlock(pos, o.sideHit)) {
                            if (m.getB("uvAnim") && m.getB("uvParticles")) mc.effectRenderer.addBlockHitEffects(pos, o.sideHit);
                            mc.thePlayer.swingItem();
                        }
                        digging = true;
                        return;
                    }
                }
                if (m.getB("uvSwing") && !mc.thePlayer.isSwingInProgress) mc.thePlayer.swingItem();
            }
            if (digging && !(use && att)) {
                digging = false;
                mc.playerController.resetBlockRemoving();
            }
        } catch (Throwable t) { }
    }

    /** Quita la animacion de "subir el item" fijando el item mostrado al actual (campos por tipo: sirve con nombres SRG). */
    private void noEquip(Minecraft mc) {
        try {
            ItemRenderer ir = mc.getItemRenderer();
            if (!fieldsTried) {
                fieldsTried = true;
                for (Field f : ItemRenderer.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    if (f.getType() == ItemStack.class) fItem = f;
                    else if (f.getType() == int.class) fSlot = f;
                    else if (f.getType() == float.class) { if (fPrev == null) fPrev = f; else fCur = f; }
                }
            }
            if (fItem == null || fSlot == null || fPrev == null || fCur == null) return;
            fItem.set(ir, mc.thePlayer.inventory.getCurrentItem());
            fSlot.setInt(ir, mc.thePlayer.inventory.currentItem);
            fPrev.setFloat(ir, 1f);
            fCur.setFloat(ir, 1f);
        } catch (Throwable t) { }
    }
}
