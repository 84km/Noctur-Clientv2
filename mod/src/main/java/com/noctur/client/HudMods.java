package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.List;

/** Keystrokes, Armor Status y Potion Counter. */
final class HudMods {
    private HudMods() { }

    private static NocturMod M() { return NocturMod.I; }

    static int mix(int a, int b, float t) {
        if (t < 0) t = 0;
        if (t > 1) t = 1;
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 255, cb = (b >>> sh) & 255;
            r |= ((int) (ca + (cb - ca) * t) & 255) << sh;
        }
        return r;
    }

    // ------------------------------------------------------------------ KEYSTROKES
    static final class KeysE extends Hud.Elem {
        private final float[] lvl = new float[7];
        private long last = System.currentTimeMillis();

        KeysE() { super("keystrokes", "Keystrokes"); }

        private boolean down(int i) {
            Minecraft mc = Minecraft.getMinecraft();
            if (Hud.preview || mc.gameSettings == null) return false;
            switch (i) {
                case 0: return mc.gameSettings.keyBindForward.isKeyDown();
                case 1: return mc.gameSettings.keyBindLeft.isKeyDown();
                case 2: return mc.gameSettings.keyBindBack.isKeyDown();
                case 3: return mc.gameSettings.keyBindRight.isKeyDown();
                case 4: return Mouse.isButtonDown(0);
                case 5: return Mouse.isButtonDown(1);
                default: return mc.gameSettings.keyBindJump.isKeyDown();
            }
        }

        private void key(int i, int x, int y, int w, int h, String label, String sub) {
            NocturMod m = M();
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            float t = m.getB("ksAnimate") ? lvl[i] : (down(i) ? 1f : 0f);
            int bg = mix(m.getI("ksBg"), m.getI("ksBgP"), t);
            int tc = mix(m.getI("ksText"), m.getI("ksTextP"), t);
            if (m.getB("ksBorder")) {
                Gui.drawRect(x, y, x + w, y + h, m.getI("ksBorderC"));
                Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, bg);
            } else {
                Gui.drawRect(x, y, x + w, y + h, bg);
            }
            boolean sh = m.getB("ksShadow");
            if (label != null) {
                int ty = sub == null ? y + (h - 8) / 2 : y + h / 2 - 9;
                int tx = x + (w - fr.getStringWidth(label)) / 2;
                if (sh) fr.drawStringWithShadow(label, tx, ty, tc); else fr.drawString(label, tx, ty, tc);
            } else {   // barra espaciadora
                Gui.drawRect(x + w / 2 - w / 4, y + h / 2 - 1, x + w / 2 + w / 4, y + h / 2 + 1, tc);
            }
            if (sub != null) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(x + w / 2f, y + h / 2f + 2, 0);
                GlStateManager.scale(0.75f, 0.75f, 1f);
                int sw = fr.getStringWidth(sub);
                if (sh) fr.drawStringWithShadow(sub, -sw / 2f, 0, tc); else fr.drawString(sub, -sw / 2, 0, tc);
                GlStateManager.popMatrix();
            }
        }

        int[] draw(boolean render) {
            NocturMod m = M();
            int B = Math.max(14, Math.round(m.getF("ksBox")));
            int g = 2;
            boolean move = m.getB("ksMove"), clicks = m.getB("ksClicks"), space = m.getB("ksSpace");
            int W = 3 * B + 2 * g;
            int H = 0;
            if (move) H += 2 * B + g;
            if (clicks) H += (H > 0 ? g : 0) + (int) (B * 0.9f);
            if (space) H += (H > 0 ? g : 0) + (int) (B * 0.6f);
            if (H == 0) return new int[]{W, 4};
            if (render) {
                long now = System.currentTimeMillis();
                float dt = Math.min(0.1f, (now - last) / 1000f);
                last = now;
                for (int i = 0; i < 7; i++) {
                    float tg = down(i) ? 1f : 0f;
                    float step = dt / 0.12f;
                    lvl[i] = lvl[i] < tg ? Math.min(tg, lvl[i] + step) : Math.max(tg, lvl[i] - step);
                }
                Minecraft mc = Minecraft.getMinecraft();
                int y = 0;
                if (move) {
                    key(0, B + g, y, B, B, Keyboard.getKeyName(mc.gameSettings.keyBindForward.getKeyCode()), null);
                    y += B + g;
                    key(1, 0, y, B, B, Keyboard.getKeyName(mc.gameSettings.keyBindLeft.getKeyCode()), null);
                    key(2, B + g, y, B, B, Keyboard.getKeyName(mc.gameSettings.keyBindBack.getKeyCode()), null);
                    key(3, 2 * (B + g), y, B, B, Keyboard.getKeyName(mc.gameSettings.keyBindRight.getKeyCode()), null);
                    y += B + g;
                }
                if (clicks) {
                    int cw = (W - g) / 2, ch = (int) (B * 0.9f);
                    key(4, 0, y, cw, ch, "LMB", m.feat == null ? "0 CPS" : m.feat.cps(true) + " CPS");
                    key(5, cw + g, y, W - cw - g, ch, "RMB", m.feat == null ? "0 CPS" : m.feat.cps(false) + " CPS");
                    y += ch + g;
                }
                if (space) key(6, 0, y, W, (int) (B * 0.6f), null, null);
            }
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ ARMOR STATUS
    static final class ArmorE extends Hud.Elem {
        ArmorE() { super("armor", "Armor Status"); }

        int[] draw(boolean render) {
            NocturMod m = M();
            Minecraft mc = Minecraft.getMinecraft();
            FontRenderer fr = mc.fontRendererObj;
            ItemStack[] st = new ItemStack[5];
            boolean[] want = {m.getB("armHelm"), m.getB("armChest"), m.getB("armLegs"), m.getB("armBoots"), m.getB("armHeld")};
            EntityPlayerSP p = mc.thePlayer;
            if (p != null && p.inventory != null) {
                st[0] = p.inventory.armorItemInSlot(3);
                st[1] = p.inventory.armorItemInSlot(2);
                st[2] = p.inventory.armorItemInSlot(1);
                st[3] = p.inventory.armorItemInSlot(0);
                st[4] = p.inventory.getCurrentItem();
            }
            boolean horiz = m.getI("armMode") == 1;
            int pct = m.getI("armDmg");   // 0 valor, 1 porcentaje
            int n = 0, x = 2, y = 2, W = 4, H = 4;
            boolean shadow = m.getB("armShadow");
            if (render && m.getB("armBg")) { /* el fondo se dibuja al final con el tamano real */ }
            // primero medimos
            String[] txt = new String[5];
            int[] col = new int[5];
            for (int i = 0; i < 5; i++) {
                if (!want[i] || st[i] == null) continue;
                ItemStack s = st[i];
                String t = "";
                int c = 0xFFFFFFFF;
                if (s.isItemStackDamageable()) {
                    int max = s.getMaxDamage(), left = max - s.getItemDamage();
                    float r = max <= 0 ? 1f : left / (float) max;
                    t = pct == 1 ? Math.round(r * 100f) + "%" : String.valueOf(left);
                    c = r > 0.6f ? m.getI("armHigh") : r > 0.3f ? m.getI("armMid") : m.getI("armLow");
                } else if (m.getB("armCount") && s.stackSize > 1) {
                    t = "x" + s.stackSize;
                }
                txt[i] = t;
                col[i] = c;
                n++;
            }
            if (n == 0) {
                if (Hud.preview) return new int[]{72, 20};
                return new int[]{0, 0};
            }
            int cur = 0, maxW = 0;
            int[] px = new int[5], py = new int[5];
            for (int i = 0; i < 5; i++) {
                if (txt[i] == null) continue;
                int tw = fr.getStringWidth(txt[i]);
                px[i] = horiz ? x + cur : x;
                py[i] = horiz ? y : y + cur;
                if (horiz) { cur += Math.max(18, tw + 2) + 4; maxW = 18; }
                else { cur += 18; maxW = Math.max(maxW, 20 + tw); }
            }
            W = horiz ? cur + 2 : maxW + 6;
            H = horiz ? 32 : cur + 4;
            if (render) {
                if (m.getB("armBg")) Gui.drawRect(0, 0, W, H, 0x66000000);
                for (int i = 0; i < 5; i++) {
                    if (txt[i] == null) continue;
                    GlStateManager.enableRescaleNormal();
                    GlStateManager.enableBlend();
                    RenderHelper.enableGUIStandardItemLighting();
                    mc.getRenderItem().renderItemAndEffectIntoGUI(st[i], px[i], py[i]);
                    if (m.getB("armBar")) mc.getRenderItem().renderItemOverlays(fr, st[i], px[i], py[i]);
                    RenderHelper.disableStandardItemLighting();
                    GlStateManager.disableRescaleNormal();
                    GlStateManager.disableLighting();
                    int tx = horiz ? px[i] + Math.max(0, (16 - fr.getStringWidth(txt[i])) / 2) : px[i] + 20;
                    int ty = horiz ? py[i] + 19 : py[i] + 4;
                    if (shadow) fr.drawStringWithShadow(txt[i], tx, ty, col[i]); else fr.drawString(txt[i], tx, ty, col[i]);
                }
                GlStateManager.color(1f, 1f, 1f, 1f);
            }
            return new int[]{W, H};
        }
    }

    // ------------------------------------------------------------------ POTION COUNTER
    static int countHeal(boolean soup) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.thePlayer.inventory == null) return 0;
        int n = 0;
        for (ItemStack s : mc.thePlayer.inventory.mainInventory) {
            if (s == null) continue;
            Item it = s.getItem();
            if (soup) {
                if (it == Items.mushroom_stew) n += s.stackSize;
            } else if (it instanceof ItemPotion && ItemPotion.isSplash(s.getItemDamage())) {
                List<PotionEffect> fx = ((ItemPotion) it).getEffects(s);
                if (fx == null) continue;
                for (PotionEffect e : fx) if (e.getPotionID() == Potion.heal.id) { n += s.stackSize; break; }
            }
        }
        return n;
    }

    static final class PotCountE extends Hud.Elem {
        private ItemStack potIcon, soupIcon;

        PotCountE() { super("potcount", "Potion Counter"); }

        int[] draw(boolean render) {
            NocturMod m = M();
            Minecraft mc = Minecraft.getMinecraft();
            FontRenderer fr = mc.fontRendererObj;
            boolean soup = m.getI("pcType") == 1;
            int n = Hud.preview && mc.thePlayer == null ? 12 : countHeal(soup);
            String t = String.valueOf(n);
            int W = 22 + fr.getStringWidth(t) + 8, H = 22;
            if (render) {
                if (m.getB("pcBg")) Gui.drawRect(0, 0, W, H, 0x66000000);
                if (potIcon == null) potIcon = new ItemStack(Items.potionitem, 1, 16421);
                if (soupIcon == null) soupIcon = new ItemStack(Items.mushroom_stew);
                GlStateManager.enableRescaleNormal();
                GlStateManager.enableBlend();
                RenderHelper.enableGUIStandardItemLighting();
                mc.getRenderItem().renderItemAndEffectIntoGUI(soup ? soupIcon : potIcon, 3, 3);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.disableRescaleNormal();
                GlStateManager.disableLighting();
                int c = m.getI("pcColor");
                if (m.getB("pcShadow")) fr.drawStringWithShadow(t, 24, 7, c); else fr.drawString(t, 24, 7, c);
                GlStateManager.color(1f, 1f, 1f, 1f);
            }
            return new int[]{W, H};
        }
    }

    static final class ClockE extends Hud.Elem {
        ClockE() { super("clock", "Clock"); }

        int[] draw(boolean render) {
            NocturMod m = M();
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            boolean h24 = m.getB("cl24");
            String f = h24 ? "HH:mm" : "hh:mm" + (m.getB("clAmPm") ? " a" : "");
            String t;
            try { t = new java.text.SimpleDateFormat(f, java.util.Locale.ENGLISH).format(new java.util.Date()); }
            catch (Throwable e) { t = "00:00"; }
            String widest = h24 ? "00:00" : "00:00" + (m.getB("clAmPm") ? " PM" : "");
            int W = Math.max(fr.getStringWidth(widest), fr.getStringWidth(t)) + 8, H = 14;
            if (render) {
                if (m.getB("clBg")) Gui.drawRect(0, 0, W, H, 0x66000000);
                int c = m.getI("clColor");
                if (m.getB("clShadow")) fr.drawStringWithShadow(t, 4, 3, c); else fr.drawString(t, 4, 3, c);
            }
            return new int[]{W, H};
        }
    }
}
