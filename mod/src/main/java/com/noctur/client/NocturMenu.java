package com.noctur.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiLanguage;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.DefaultPlayerSkin;
import org.lwjgl.input.Keyboard;
import net.minecraft.util.ResourceLocation;

import java.io.IOException;

/** Pantalla de inicio de Noctur Client (estilo Lunar, con el logo del dragon). */
public class NocturMenu extends GuiScreen {
    private static final ResourceLocation LOGO = new ResourceLocation("nocturclient", "textures/logo_big.png");
    private static final int A_SINGLE = 1, A_MULTI = 2, A_OPT = 3, A_LANG = 4, A_MODS = 5, A_QUIT = 6,
            A_ACC = 10, A_ADDMODE = 11, A_SEL = 12, A_DEL = 13, A_ADDOFF = 14, A_MS = 15, A_COPY = 16, A_FIELD = 17, A_PANEL = 18;

    private static class Btn { int x, y, w, h, id, n; }
    private final java.util.List<Btn> btns = new java.util.ArrayList<Btn>();
    private final long t0 = System.currentTimeMillis();
    boolean accOpen, addMode, fieldFocus;
    private String nameField = "";
    private ModelPlayer model;

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private Btn add(int x, int y, int w, int h, int id) {
        Btn b = new Btn();
        b.x = x; b.y = y; b.w = w; b.h = h; b.id = id;
        btns.add(b);
        return b;
    }

    private void logo(int x, int y, int size, float alpha) {
        GlStateManager.enableBlend();
        GlStateManager.color(1f, 1f, 1f, alpha);
        mc.getTextureManager().bindTexture(LOGO);
        Gui.drawScaledCustomSizeModalRect(x, y, 0, 0, 256, 256, size, size, 256, 256);
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private void spaced(String s, int x, int y, int color) {
        FontRenderer fr = fontRendererObj;
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += fr.getCharWidth(s.charAt(i)) + 1;
        int xx = x - w / 2;
        for (int i = 0; i < s.length(); i++) {
            fr.drawStringWithShadow(String.valueOf(s.charAt(i)), xx, y, color);
            xx += fr.getCharWidth(s.charAt(i)) + 1;
        }
    }

    private void button(int x, int y, int w, int h, String text, int id, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        Gui.drawRect(x, y, x + w, y + h, hov ? 0xAAB86BFF : 0x66FFFFFF);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, hov ? 0xCC3A2468 : 0xAA1A1428);
        spaced(text, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        add(x, y, w, h, id);
    }

    // ------------------------------------------------------------------ cuentas y modelo 3D
    private ResourceLocation skinOf(Accounts.Acc a, boolean current) {
        try {
            if (current && NocturMod.I != null) {
                if (NocturMod.I.getB("cosVamp") && Cosmetics.vamp() != null) return Cosmetics.vamp();
                if (NocturMod.I.getB("cosShark") && Cosmetics.shark() != null) return Cosmetics.shark();
            }
            String h = a.uuid != null && a.uuid.length() == 32 ? a.uuid : Accounts.offUuid(a.name);
            java.util.UUID u = java.util.UUID.fromString(h.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
            return DefaultPlayerSkin.getDefaultSkin(u);
        } catch (Throwable t) {
            return DefaultPlayerSkin.getDefaultSkinLegacy();
        }
    }

    private void head(ResourceLocation r, int x, int y, int size) {
        if (r == null) return;
        GlStateManager.color(1f, 1f, 1f, 1f);
        mc.getTextureManager().bindTexture(r);
        Gui.drawScaledCustomSizeModalRect(x, y, 8, 8, 8, 8, size, size, 64, 64);
        Gui.drawScaledCustomSizeModalRect(x, y, 40, 8, 8, 8, size, size, 64, 64);
    }

    private Btn add(int x, int y, int w, int h, int id, int n) {
        Btn b = add(x, y, w, h, id);
        b.n = n;
        return b;
    }

    private void small(String text, int x, int y, int w, int h, int fill, int id, int n, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        Gui.drawRect(x, y, x + w, y + h, hov ? 0xFFB86BFF : 0xFF3A2A5E);
        Gui.drawRect(x + 1, y + 1, x + w - 1, y + h - 1, hov ? 0xFF4A2F82 : fill);
        fontRendererObj.drawStringWithShadow(text, x + (w - fontRendererObj.getStringWidth(text)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        add(x, y, w, h, id, n);
    }

    private void accounts(int mx, int my) {
        Accounts.Acc cur = Accounts.current();
        boolean prem = "ms".equals(cur.type);
        // boton (arriba a la izquierda, como en Lunar)
        int bx = 8, by = 8, bw = 118, bh = 20;
        boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + bh;
        Gui.drawRect(bx, by, bx + bw, by + bh, hov || accOpen ? 0xFFB86BFF : 0x66FFFFFF);
        Gui.drawRect(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0xDD140E24);
        head(skinOf(cur, true), bx + 4, by + 4, 12);
        String nm = cur.name;
        if (fontRendererObj.getStringWidth(nm) > 76) nm = nm.substring(0, Math.min(nm.length(), 11)) + "..";
        fontRendererObj.drawStringWithShadow(nm, bx + 20, by + 6, 0xFFFFFFFF);
        fontRendererObj.drawStringWithShadow(accOpen ? "\u25B2" : "\u25BC", bx + bw - 14, by + 6, 0xFFB0A8C8);
        add(bx, by, bw, bh, A_ACC);
        if (!accOpen) return;

        java.util.List<Accounts.Acc> list = Accounts.st.accs;
        int rows = Math.min(5, list.size());
        int px = 8, py = 32, pw = 196;
        String stt = Accounts.status;
        int stLines = stt == null || stt.isEmpty() ? 0 : Math.max(1, Math.min(3, fontRendererObj.getStringWidth(stt) / (pw - 20) + 1));
        int ph = 96 + rows * 20 + 4 + (addMode ? 86 : 0) + (stLines > 0 ? stLines * 10 + 8 : 0);
        Gui.drawRect(px, py, px + pw, py + ph, 0xFF3A2A5E);
        Gui.drawRect(px + 1, py + 1, px + pw - 1, py + ph - 1, 0xF40F0A1C);
        add(px, py, pw, ph, A_PANEL);

        // cuenta actual
        head(skinOf(cur, true), px + 8, py + 8, 32);
        fontRendererObj.drawStringWithShadow("\u00a7l" + cur.name, px + 48, py + 12, 0xFFFFFFFF);
        fontRendererObj.drawStringWithShadow(prem ? "Premium" : "No premium", px + 48, py + 26, prem ? 0xFF4ADE80 : 0xFFB0A8C8);
        Gui.drawRect(px + 8, py + 48, px + pw - 8, py + 49, 0xFF2C2244);

        fontRendererObj.drawStringWithShadow("CUENTAS", px + 8, py + 58, 0xFFB0A8C8);
        small(addMode ? "CERRAR" : "+ AGREGAR", px + pw - 74, py + 54, 66, 16, 0xFF2E1A52, A_ADDMODE, 0, mx, my);
        int y = py + 78;
        for (int i = 0; i < rows; i++) {
            Accounts.Acc a = list.get(i);
            boolean active = a.key().equals(Accounts.st.sel);
            boolean rh = mx >= px + 6 && mx < px + pw - 26 && my >= y && my < y + 18;
            Gui.drawRect(px + 6, y, px + pw - 6, y + 18, active ? 0xFFB86BFF : (rh ? 0xFF4A2F82 : 0xFF241A3E));
            Gui.drawRect(px + 7, y + 1, px + pw - 7, y + 17, active ? 0xFF2A1850 : (rh ? 0xFF33205E : 0xFF160F28));
            head(skinOf(a, active), px + 10, y + 3, 12);
            fontRendererObj.drawStringWithShadow(a.name, px + 26, y + 5, 0xFFFFFFFF);
            boolean ap = "ms".equals(a.type);
            String tg = active ? "ACTIVA" : (ap ? "PREMIUM" : "NO PREMIUM");
            fontRendererObj.drawStringWithShadow(tg, px + pw - 30 - fontRendererObj.getStringWidth(tg), y + 5, active ? 0xFFB86BFF : (ap ? 0xFF4ADE80 : 0xFF8F86AA));
            add(px + 6, y, pw - 32, 18, A_SEL, i);
            if (!active) {
                boolean xh = mx >= px + pw - 24 && mx < px + pw - 8 && my >= y && my < y + 18;
                fontRendererObj.drawStringWithShadow("x", px + pw - 18, y + 5, xh ? 0xFFFF6B6B : 0xFF8F86AA);
                add(px + pw - 24, y, 16, 18, A_DEL, i);
            }
            y += 20;
        }
        y += 4;
        if (addMode) {
            // barra 1: no premium
            fontRendererObj.drawStringWithShadow("NO PREMIUM", px + 8, y, 0xFFB0A8C8);
            int fy = y + 11;
            Gui.drawRect(px + 8, fy, px + pw - 72, fy + 16, fieldFocus ? 0xFFB86BFF : 0xFF3A2A5E);
            Gui.drawRect(px + 9, fy + 1, px + pw - 73, fy + 15, 0xFF0A0614);
            boolean blink = fieldFocus && (System.currentTimeMillis() / 500) % 2 == 0;
            String shown = nameField.isEmpty() && !fieldFocus ? "\u00a78Nombre de usuario" : nameField + (blink ? "_" : "");
            fontRendererObj.drawStringWithShadow(shown, px + 13, fy + 4, 0xFFFFFFFF);
            add(px + 8, fy, pw - 80, 16, A_FIELD);
            small("AGREGAR", px + pw - 66, fy, 58, 16, 0xFF2E1A52, A_ADDOFF, 0, mx, my);
            // barra 2: premium
            int y2 = fy + 24;
            fontRendererObj.drawStringWithShadow("PREMIUM (MICROSOFT)", px + 8, y2, 0xFFB0A8C8);
            if (Accounts.msCode != null) {
                fontRendererObj.drawStringWithShadow("Codigo: \u00a7l\u00a7d" + Accounts.msCode, px + 8, y2 + 12, 0xFFFFFFFF);
                small("COPIAR", px + pw - 66, y2 + 9, 58, 16, 0xFF2E1A52, A_COPY, 0, mx, my);
            } else {
                small(Accounts.msBusy ? "ESPERANDO..." : "INICIAR SESION CON MICROSOFT", px + 8, y2 + 11, pw - 16, 16, 0xFF1B4D8F, A_MS, 0, mx, my);
            }
            y = y2 + 30;
        }
        if (stLines > 0) {
            fontRendererObj.drawSplitString(stt, px + 10, y + 4, pw - 20, 0xFFFFD27A);
        }
    }

    private void model3d(int mx, int my) {
        try {
            if (model == null) model = new ModelPlayer(0f, false);
            ResourceLocation r = skinOf(Accounts.current(), true);
            if (r == null) return;
            float t = (System.currentTimeMillis() - t0) / 50f;
            float s = Math.min(44f, height / 6.2f);
            int px = width - 84, py = height - 84;
            float sway = (float) Math.sin(t / 30f) * 28f;
            GlStateManager.enableColorMaterial();
            GlStateManager.pushMatrix();
            GlStateManager.translate(px, py, 60f);
            GlStateManager.scale(-s, s, s);
            GlStateManager.rotate(180f, 0f, 0f, 1f);
            GlStateManager.rotate(135f, 0f, 1f, 0f);
            RenderHelper.enableStandardItemLighting();
            GlStateManager.rotate(-135f, 0f, 1f, 0f);
            GlStateManager.rotate(180f - sway, 0f, 1f, 0f);
            GlStateManager.disableCull();
            GlStateManager.enableRescaleNormal();
            GlStateManager.scale(-1f, -1f, 1f);
            GlStateManager.scale(0.9375f, 0.9375f, 0.9375f);
            GlStateManager.translate(0f, -1.5078125f, 0f);
            GlStateManager.color(1f, 1f, 1f, 1f);
            mc.getTextureManager().bindTexture(r);
            model.render(null, 0f, 0f, t, 0f, 0f, 0.0625f);
            GlStateManager.disableRescaleNormal();
            GlStateManager.enableCull();
            GlStateManager.popMatrix();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.color(1f, 1f, 1f, 1f);
        } catch (Throwable e) {
            try { GlStateManager.popMatrix(); } catch (Throwable x) { }
            model = null;
        }
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        btns.clear();
        // fondo: degradado nocturno + el dragon enorme y tenue
        drawGradientRect(0, 0, width, height, 0xFF05030C, 0xFF1C0C38);
        int big = Math.max(width, height);
        logo((width - big) / 2, (height - big) / 2, big, 0.10f);
        // estrellas fijas
        for (int i = 0; i < 60; i++) {
            int sx = (i * 7919) % Math.max(1, width), sy = (i * 104729) % Math.max(1, height);
            Gui.drawRect(sx, sy, sx + 1, sy + 1, 0x55FFFFFF);
        }
        // logo central con brillo suave
        float pulse = 0.88f + 0.12f * (float) Math.sin((System.currentTimeMillis() - t0) / 700.0);
        int ls = Math.min(110, height / 3);
        int cx = width / 2, top = height / 2 - ls / 2 - 52;
        logo(cx - ls / 2 - 6, top - 6, ls + 12, 0.25f * pulse);
        logo(cx - ls / 2, top, ls, 1f);
        spaced("NOCTUR CLIENT", cx, top + ls + 6, 0xFFE9D5FF);

        int by = top + ls + 26;
        button(cx - 100, by, 200, 20, "SINGLEPLAYER", A_SINGLE, mx, my);
        button(cx - 100, by + 26, 200, 20, "MULTIPLAYER", A_MULTI, mx, my);

        int row = height - 34, bw = 64;
        int rx = cx - (bw * 4 + 18) / 2;
        button(rx, row, bw, 20, "OPCIONES", A_OPT, mx, my);
        button(rx + bw + 6, row, bw, 20, "IDIOMA", A_LANG, mx, my);
        button(rx + 2 * (bw + 6), row, bw, 20, "MODS", A_MODS, mx, my);
        button(rx + 3 * (bw + 6), row, bw, 20, "SALIR", A_QUIT, mx, my);

        // tarjeta violeta abajo a la derecha (abre el menu de mods)
        int cw = 140, ch = 62, kx = width - cw - 10, ky = height - ch - 10;
        boolean hov = mx >= kx && mx < kx + cw && my >= ky && my < ky + ch;
        drawGradientRect(kx, ky, kx + cw, ky + ch, hov ? 0xFF4A2A80 : 0xFF2E1A52, hov ? 0xFF150A2A : 0xFF0C0618);
        Gui.drawRect(kx, ky, kx + cw, ky + 1, 0x88B86BFF);
        logo(kx + cw / 2 - 16, ky + 6, 32, 1f);
        spaced("NOCTUR CLIENT", kx + cw / 2, ky + 44, 0xFFFFFFFF);
        add(kx, ky, cw, ch, A_MODS);

        fontRendererObj.drawStringWithShadow("Noctur Client 1.8.9 (0.4.22)", 8, height - 12, 0xFFB0A8C8);
        String c = "Copyright Mojang Studios. Do not distribute!";
        fontRendererObj.drawStringWithShadow(c, width - fontRendererObj.getStringWidth(c) - 8, height - 12 - (ch + 6), 0xFFB0A8C8);
        // X para cerrar el juego, como en Lunar
        Gui.drawRect(width - 28, 8, width - 8, 26, 0x66FFFFFF);
        Gui.drawRect(width - 27, 9, width - 9, 25, 0xAA1A1428);
        fontRendererObj.drawStringWithShadow("x", width - 20, 14, 0xFFFFFFFF);
        add(width - 28, 8, 20, 18, A_QUIT);
        model3d(mx, my);
        accounts(mx, my);
    }

    @Override
    protected void mouseClicked(int mx, int my, int btn) throws IOException {
        if (btn != 0) return;
        fieldFocus = false;
        for (int i = btns.size() - 1; i >= 0; i--) {
            Btn b = btns.get(i);
            if (mx < b.x || mx >= b.x + b.w || my < b.y || my >= b.y + b.h) continue;
            switch (b.id) {
                case A_SINGLE: mc.displayGuiScreen(new GuiSelectWorld(this)); break;
                case A_MULTI: mc.displayGuiScreen(new GuiMultiplayer(this)); break;
                case A_OPT: mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings)); break;
                case A_LANG: mc.displayGuiScreen(new GuiLanguage(this, mc.gameSettings, mc.getLanguageManager())); break;
                case A_MODS: mc.displayGuiScreen(new LunarGui(0, null)); break;
                case A_ACC: accOpen = !accOpen; break;
                case A_PANEL: break;
                case A_ADDMODE: addMode = !addMode; Accounts.status = ""; break;
                case A_FIELD: fieldFocus = true; break;
                case A_ADDOFF:
                    if (!nameField.trim().isEmpty()) { Accounts.addOffline(nameField); if (Accounts.status.startsWith("Cuenta activa")) nameField = ""; }
                    break;
                case A_MS:
                    Accounts.startMs();
                    break;
                case A_COPY:
                    if (Accounts.msCode != null) { setClipboardString(Accounts.msCode); Accounts.status = "Codigo copiado. Pegalo en " + Accounts.msUrl; }
                    break;
                case A_SEL:
                    if (b.n < Accounts.st.accs.size()) Accounts.select(Accounts.st.accs.get(b.n));
                    break;
                case A_DEL:
                    if (b.n < Accounts.st.accs.size()) Accounts.remove(Accounts.st.accs.get(b.n));
                    break;
                default: mc.shutdown(); break;
            }
            return;
        }
        accOpen = false;
    }

    @Override
    protected void keyTyped(char c, int k) throws IOException {
        // sin ESC: en el menu principal no hay a donde volver
        if (accOpen && addMode && fieldFocus) {
            if (k == Keyboard.KEY_RETURN) {
                if (!nameField.trim().isEmpty()) { Accounts.addOffline(nameField); if (Accounts.status.startsWith("Cuenta activa")) nameField = ""; }
            } else if (k == Keyboard.KEY_BACK) {
                if (nameField.length() > 0) nameField = nameField.substring(0, nameField.length() - 1);
            } else if ((Character.isLetterOrDigit(c) || c == '_') && c < 128 && nameField.length() < 16) {
                nameField += c;
            }
        }
    }
}
