package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.world.World;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Zoom, Lighting, Time Changer, Toggle Sneak, CPS y ocultar el scoreboard vanilla. */
final class Features {
    private final NocturMod m;

    Features(NocturMod m) { this.m = m; }

    // zoom
    boolean zoomToggled;
    boolean zoomActive;
    float zoomCur = 1f;
    float zoomTarget = 1f;
    float savedFov, savedSens;
    boolean savedSmooth;
    boolean zoomSaved;

    // lighting
    boolean gammaChanged;
    boolean gammaInit;

    // sneak
    boolean sneakOn, sneakApplied;

    // scoreboard
    ScoreObjective hiddenObj;
    int hiddenSlot = -1;
    ScoreObjective removedObj;

    // cps
    private final List<Long> lc = new ArrayList<Long>(), rc = new ArrayList<Long>();

    int cps(boolean left) {
        List<Long> l = left ? lc : rc;
        long now = System.currentTimeMillis();
        synchronized (l) {
            while (!l.isEmpty() && now - l.get(0) > 1000) l.remove(0);
            return l.size();
        }
    }

    // ------------------------------------------------------------------ mouse
    @SubscribeEvent
    public void mouse(MouseEvent e) {
        if (e.buttonstate) {
            List<Long> l = e.button == 0 ? lc : e.button == 1 ? rc : null;
            if (l != null) synchronized (l) { l.add(System.currentTimeMillis()); }
        }
        if (e.dwheel != 0 && zoomActive && m.getB("zoom") && m.getB("zoomScroll")) {
            float step = m.getF("zoomScrollSpeed") * 0.5f * (e.dwheel > 0 ? 1 : -1);
            float lv = m.getF("zoomLevel") + step;
            lv = Math.max(1.1f, Math.min(10f, lv));
            m.setF("zoomLevel", lv);
            e.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ ticks
    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) return;
        boolean noScreen = mc.currentScreen == null;

        // Toggle Sneak
        if (noScreen && m.kSneak.isPressed() && m.getB("toggleSneak")) sneakOn = !sneakOn;
        if (m.getB("toggleSneak") && sneakOn) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
            sneakApplied = true;
        } else if (sneakApplied) {
            sneakApplied = false;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
        }

        // Zoom (toggle)
        if (noScreen && m.kZoom.isPressed() && m.getB("zoomToggle")) zoomToggled = !zoomToggled;

        // Full Bright (tecla)
        if (noScreen && m.kFullBright.isPressed()) {
            m.setB("fullBright", !m.getB("fullBright"));
            m.save();
        }

        // Time Changer
        if (noScreen && m.getB("time")) {
            boolean ch = false;
            if (m.kTimeUp.isPressed()) { m.setF("timeValue", (m.getF("timeValue") + 1000f) % 24000f); ch = true; }
            if (m.kTimeDown.isPressed()) { m.setF("timeValue", (m.getF("timeValue") + 23000f) % 24000f); ch = true; }
            if (ch) m.save();
        }
    }

    // ------------------------------------------------------------------ render tick
    @SubscribeEvent
    public void renderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        GameSettings gs = mc.gameSettings;
        if (gs == null) return;
        applyLighting(mc, gs);
        applyZoom(mc, gs);
        applyTime(mc);
    }

    private void applyLighting(Minecraft mc, GameSettings gs) {
        if (!gammaInit) {
            gammaInit = true;
            Float og = m.d.nf.get("origGamma");
            // si el juego se cerro con Full Bright activo, recuperar el brillo normal
            if (og != null) gs.gammaSetting = og;
            else if (gs.gammaSetting > 1.5f) gs.gammaSetting = 1f;
        }
        boolean want = m.getB("lighting");
        if (want) {
            float target = m.getB("fullBright") ? 1000f : m.getF("boost");
            if (!gammaChanged) {
                if (gs.gammaSetting <= 1.5f) {
                    m.d.nf.put("origGamma", gs.gammaSetting);
                    m.save();
                }
                gammaChanged = true;
            }
            if (!m.getB("fullBright") && target < 1f) target = 1f;
            gs.gammaSetting = target;
        } else if (gammaChanged) {
            gammaChanged = false;
            Float og = m.d.nf.get("origGamma");
            gs.gammaSetting = og == null ? 1f : og;
        }
    }

    private void applyZoom(Minecraft mc, GameSettings gs) {
        boolean can = m.getB("zoom") && mc.currentScreen == null && mc.thePlayer != null;
        boolean want = can && (m.getB("zoomToggle") ? zoomToggled : m.kZoom.isKeyDown());
        if (!can) zoomToggled = false;
        zoomActive = want;
        float lvl = Math.max(1.05f, m.getF("zoomLevel"));
        zoomTarget = want ? lvl : 1f;
        if (m.getB("zoomSmooth")) zoomCur += (zoomTarget - zoomCur) * 0.35f;
        else zoomCur = zoomTarget;
        if (Math.abs(zoomCur - zoomTarget) < 0.01f) zoomCur = zoomTarget;

        boolean zooming = zoomCur > 1.001f || want;
        if (zooming) {
            if (!zoomSaved) {
                zoomSaved = true;
                savedFov = gs.fovSetting;
                savedSens = gs.mouseSensitivity;
                savedSmooth = gs.smoothCamera;
            }
            gs.fovSetting = Math.max(1f, savedFov / zoomCur);
            float k = Math.max(0.1f, m.getF("zoomSens"));
            gs.mouseSensitivity = Math.max(0f, savedSens / zoomCur * k);
            gs.smoothCamera = m.getB("zoomSmoothCam") ? true : savedSmooth;
        } else if (zoomSaved) {
            zoomSaved = false;
            gs.fovSetting = savedFov;
            gs.mouseSensitivity = savedSens;
            gs.smoothCamera = savedSmooth;
        }
    }

    private void applyTime(Minecraft mc) {
        World w = mc.theWorld;
        if (w == null || !m.getB("time")) return;
        long t;
        if (m.getB("timeReal")) {
            Calendar c = Calendar.getInstance();
            double h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0;
            t = (long) (((h - 6 + 24) % 24) * 1000);
        } else if (m.getB("timePassage")) {
            return; // deja que el tiempo del servidor avance normal
        } else {
            t = (long) m.getF("timeValue");
        }
        w.setWorldTime(t);
    }

    // ------------------------------------------------------------------ scoreboard
    @SubscribeEvent
    public void overlayPre(RenderGameOverlayEvent.Pre e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        hiddenSlot = -1;
        if (mc.theWorld == null || mc.thePlayer == null) { hiddenObj = null; return; }
        if (!m.getB("scoreboard")) { hiddenObj = null; return; }
        Scoreboard sb = mc.theWorld.getScoreboard();
        ScorePlayerTeam t = sb.getPlayersTeam(mc.thePlayer.getName());
        int slot = 1;
        ScoreObjective o = null;
        if (t != null) {
            int ci = t.getChatFormat().getColorIndex();
            if (ci >= 0) {
                o = sb.getObjectiveInDisplaySlot(3 + ci);
                if (o != null) slot = 3 + ci;
            }
        }
        if (o == null) o = sb.getObjectiveInDisplaySlot(1);
        hiddenObj = o;
        if (o != null) {
            hiddenSlot = slot;
            removedObj = o;
            sb.setObjectiveInDisplaySlot(slot, null);
        }
    }

    @SubscribeEvent
    public void overlayPost(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.ALL) return;
        restoreSb();
    }

    void restoreSb() {
        Minecraft mc = Minecraft.getMinecraft();
        if (hiddenSlot >= 0 && removedObj != null && mc.theWorld != null) {
            mc.theWorld.getScoreboard().setObjectiveInDisplaySlot(hiddenSlot, removedObj);
        }
        hiddenSlot = -1;
        removedObj = null;
    }
}
