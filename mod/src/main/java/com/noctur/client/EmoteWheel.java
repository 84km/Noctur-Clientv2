package com.noctur.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

/** Rueda de emotes (tecla B por defecto). */
public class EmoteWheel extends GuiScreen {
    @Override
    public boolean doesGuiPauseGame() { return false; }

    private int[] pos(int i, int n) {
        double a = -Math.PI / 2 + Math.PI * 2 * i / n;
        int r = Math.min(70, Math.min(width, height) / 3);
        return new int[]{width / 2 + (int) (Math.cos(a) * r * 1.35) - 40, height / 2 + (int) (Math.sin(a) * r) - 11};
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        Gui.drawRect(0, 0, width, height, 0x66000000);
        String t = "EMOTES";
        fontRendererObj.drawStringWithShadow("\u00a7l\u00a7d" + t, width / 2 - fontRendererObj.getStringWidth(t) / 2 - 2, height / 2 - 4, 0xFFFFFFFF);
        int n = Emotes.NAMES.length;
        for (int i = 0; i < n; i++) {
            int[] p = pos(i, n);
            boolean hov = mx >= p[0] && mx < p[0] + 80 && my >= p[1] && my < p[1] + 22;
            Gui.drawRect(p[0], p[1], p[0] + 80, p[1] + 22, hov ? 0xFFB86BFF : 0xFF3A2A5E);
            Gui.drawRect(p[0] + 1, p[1] + 1, p[0] + 79, p[1] + 21, hov ? 0xFF4A2F82 : 0xF2140E24);
            String s = Emotes.NAMES[i];
            fontRendererObj.drawStringWithShadow(s, p[0] + 40 - fontRendererObj.getStringWidth(s) / 2, p[1] + 7, 0xFFFFFFFF);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int btn) throws IOException {
        if (btn != 0) return;
        int n = Emotes.NAMES.length;
        for (int i = 0; i < n; i++) {
            int[] p = pos(i, n);
            if (mx >= p[0] && mx < p[0] + 80 && my >= p[1] && my < p[1] + 22) {
                mc.displayGuiScreen(null);
                Emotes.play(i, true);
                return;
            }
        }
    }

    @Override
    protected void keyTyped(char c, int k) throws IOException {
        if (k == Keyboard.KEY_ESCAPE || (NocturMod.I != null && k == NocturMod.I.kEmote.getKeyCode())) mc.displayGuiScreen(null);
    }
}
