package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Auto Text: envia un mensaje o comando al chat al apretar una tecla (hasta 5 atajos). */
public class AutoText {
    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            if (m == null) return;
            KeyBinding[] ks = {m.kAt1, m.kAt2, m.kAt3, m.kAt4, m.kAt5};
            for (int i = 0; i < ks.length; i++) {
                if (ks[i] == null) continue;
                boolean hit = false;
                while (ks[i].isPressed()) hit = true;   // vacia siempre la cola de pulsaciones
                if (!hit || mc.thePlayer == null || mc.currentScreen != null || !m.getB("autotext")) continue;
                String s = m.getS("at" + (i + 1)).trim();
                if (s.length() > 0) mc.thePlayer.sendChatMessage(s);
            }
        } catch (Throwable t) { }
    }
}
