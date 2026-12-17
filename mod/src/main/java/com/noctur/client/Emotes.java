package com.noctur.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;

/** Emotes animados: se dibuja tu personaje con una pose propia mientras dura el emote. */
public class Emotes {
    static final String[] NAMES = {"Saludo", "Baile", "Aplauso", "Giro", "Victoria", "Dab"};
    static final String[] DESC = {"Saluda con la mano.", "Mueve todo el cuerpo.", "Aplaude al ritmo.", "Gira con los brazos abiertos.", "Salta con los brazos en V.", "El clasico dab."};

    static int cur = -1;
    static long start;
    static boolean fromWorld;
    static int prevView;

    static boolean active() { return cur >= 0; }

    static float time() { return (System.nanoTime() - start) / 1e9f; }

    static void play(int id, boolean world) {
        Minecraft mc = Minecraft.getMinecraft();
        if (cur < 0 && world) prevView = mc.gameSettings.thirdPersonView;
        cur = id;
        start = System.nanoTime();
        fromWorld = world;
        if (world) mc.gameSettings.thirdPersonView = 2;   // para verte de frente
    }

    static void stop() {
        if (cur < 0) return;
        cur = -1;
        if (fromWorld) Minecraft.getMinecraft().gameSettings.thirdPersonView = prevView;
        fromWorld = false;
    }

    static final float NA = Float.NaN;

    /** Angulos objetivo {cabeza, brazo der, brazo izq, pierna der, pierna izq} x {X,Y,Z} (NaN = no tocar) y extras {rebote, giro, inclinacion}. */
    static float[][] target(int id, float t) {
        float[][] a = new float[5][3];
        for (float[] r : a) { r[0] = NA; r[1] = NA; r[2] = NA; }
        float bounce = 0, yaw = 0, roll = 0;
        float[] hd = a[0], ra = a[1], la = a[2], rl = a[3], ll = a[4];
        switch (id) {
            case 0:   // saludo
                ra[0] = 0; ra[1] = 0; ra[2] = 2.75f + (float) Math.sin(t * 10) * 0.4f;
                hd[0] = 0; hd[1] = 0; hd[2] = (float) Math.sin(t * 3) * 0.06f;
                bounce = 0.01f * (float) Math.sin(t * 3);
                break;
            case 1: {   // baile
                float s = (float) Math.sin(t * 8), s2 = (float) Math.sin(t * 8 + Math.PI);
                ra[0] = 0; ra[1] = 0; ra[2] = 2.0f + s * 0.7f;
                la[0] = 0; la[1] = 0; la[2] = -(2.0f + s2 * 0.7f);
                rl[0] = s * 0.55f; rl[1] = 0; rl[2] = 0.08f;
                ll[0] = -s * 0.55f; ll[1] = 0; ll[2] = -0.08f;
                hd[0] = 0; hd[1] = 0; hd[2] = (float) Math.sin(t * 4) * 0.15f;
                bounce = Math.abs(s) * 0.07f;
                yaw = (float) Math.sin(t * 4) * 18f;
                roll = (float) Math.sin(t * 4) * 4f;
                break;
            }
            case 2: {   // aplauso
                float c = 0.5f + 0.5f * (float) Math.sin(t * 14);
                ra[0] = -1.35f; ra[1] = -(0.1f + 0.45f * c); ra[2] = 0;
                la[0] = -1.35f; la[1] = 0.1f + 0.45f * c; la[2] = 0;
                hd[0] = 0.12f; hd[1] = 0; hd[2] = 0;
                bounce = 0.02f * c;
                break;
            }
            case 3:   // giro
                ra[0] = 0; ra[1] = 0; ra[2] = 1.5f;
                la[0] = 0; la[1] = 0; la[2] = -1.5f;
                yaw = t * 360f / 1.4f;
                bounce = 0.04f * (float) Math.sin(t * 10);
                break;
            case 4: {   // victoria
                float j = Math.abs((float) Math.sin(t * 5));
                ra[0] = -0.15f; ra[1] = 0; ra[2] = 2.55f;
                la[0] = -0.15f; la[1] = 0; la[2] = -2.55f;
                rl[0] = 0; rl[1] = 0; rl[2] = 0.15f;
                ll[0] = 0; ll[1] = 0; ll[2] = -0.15f;
                hd[0] = -0.25f; hd[1] = 0; hd[2] = 0;
                bounce = j * 0.28f;
                break;
            }
            default:  // dab
                ra[0] = -0.25f; ra[1] = 0; ra[2] = 2.35f;
                la[0] = -1.75f; la[1] = 0.95f; la[2] = -0.15f;
                hd[0] = 0.55f; hd[1] = 0.5f; hd[2] = 0;
                roll = 4f;
                break;
        }
        float[][] out = new float[6][];
        for (int i = 0; i < 5; i++) out[i] = a[i];
        out[5] = new float[]{bounce, yaw, roll};
        return out;
    }

    private static void apply(ModelRenderer r, float[] v, float w) {
        if (v[0] == v[0]) r.rotateAngleX += (v[0] - r.rotateAngleX) * w;
        if (v[1] == v[1]) r.rotateAngleY += (v[1] - r.rotateAngleY) * w;
        if (v[2] == v[2]) r.rotateAngleZ += (v[2] - r.rotateAngleZ) * w;
    }

    /** Aplica la pose sobre los angulos base del modelo. Devuelve {rebote (bloques), giro (grados), inclinacion (grados)}. */
    static float[] pose(int id, float t, ModelPlayer m) {
        float w = Math.min(1f, t / 0.22f);
        w = w * w * (3 - 2 * w);
        float[][] tg = target(id, t);
        apply(m.bipedHead, tg[0], w);
        apply(m.bipedRightArm, tg[1], w);
        apply(m.bipedLeftArm, tg[2], w);
        apply(m.bipedRightLeg, tg[3], w);
        apply(m.bipedLeftLeg, tg[4], w);
        return new float[]{tg[5][0] * w, tg[5][1], tg[5][2] * w};
    }
}
