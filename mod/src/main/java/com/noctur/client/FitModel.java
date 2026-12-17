package com.noctur.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Modelo 3D de piezas extra (alas, cola, pelo...) exportado desde Blockbench, que se dibuja pegado al jugador. */
final class FitModel {
    private static final Map<String, FitModel> CACHE = new HashMap<String, FitModel>();

    static FitModel get(String name) {
        if (CACHE.containsKey(name)) return CACHE.get(name);
        FitModel f = null;
        try { f = new FitModel(name); } catch (Throwable t) { Apollo.log("No se pudo cargar el modelo " + name + ": " + t); }
        CACHE.put(name, f);
        return f;
    }

    private final ModelBase base = new ModelBase() { };
    private final String texName;
    private final List<String> names = new ArrayList<String>();
    private final List<ModelRenderer> parts = new ArrayList<ModelRenderer>();
    private final List<float[]> anim = new ArrayList<float[]>();   // ry, flap, speed (NaN = sin animacion propia)

    private FitModel(String name) throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        JsonObject root = new JsonParser().parse(new InputStreamReader(
                mc.getResourceManager().getResource(new ResourceLocation("nocturclient", "models/" + name + ".json")).getInputStream(), "UTF-8")).getAsJsonObject();
        texName = root.get("tex").getAsString();
        base.textureWidth = 128;
        base.textureHeight = 128;
        JsonArray ps = root.getAsJsonArray("parts");
        for (JsonElement pe : ps) {
            JsonObject po = pe.getAsJsonObject();
            JsonArray pv = po.getAsJsonArray("pivot");
            float px = pv.get(0).getAsFloat(), py = pv.get(1).getAsFloat(), pz = pv.get(2).getAsFloat();
            ModelRenderer r = new ModelRenderer(base, 0, 0).setTextureSize(128, 128);
            r.setRotationPoint(px, py, pz);
            for (JsonElement ce : po.getAsJsonArray("cubes")) {
                JsonObject c = ce.getAsJsonObject();
                JsonArray f = c.getAsJsonArray("from"), s = c.getAsJsonArray("size"), uv = c.getAsJsonArray("uv");
                r.setTextureOffset(uv.get(0).getAsInt(), uv.get(1).getAsInt());
                r.addBox(f.get(0).getAsFloat() - px, f.get(1).getAsFloat() - py, f.get(2).getAsFloat() - pz,
                        Math.round(s.get(0).getAsFloat()), Math.round(s.get(1).getAsFloat()), Math.round(s.get(2).getAsFloat()), c.get("inflate").getAsFloat());
            }
            names.add(po.get("name").getAsString());
            anim.add(po.has("flap") ? new float[]{po.get("ry").getAsFloat(), po.get("flap").getAsFloat(), po.get("speed").getAsFloat()} : null);
            parts.add(r);
        }
    }

    /**
     * Dibuja las piezas. Ya debe estar aplicada la transformacion del jugador (como RendererLivingEntity).
     * headYaw/headPitch en radianes (relativos al cuerpo).
     */
    void render(float time, float headYaw, float headPitch, boolean sneak, float walk) {
        Minecraft mc = Minecraft.getMinecraft();
        ResourceLocation t = Cosmetics.tex(texName);
        if (t == null) return;
        mc.getTextureManager().bindTexture(t);
        for (int i = 0; i < parts.size(); i++) {
            String n = names.get(i);
            ModelRenderer r = parts.get(i);
            r.rotateAngleX = 0f;
            r.rotateAngleY = 0f;
            r.rotateAngleZ = 0f;
            if (n.equals("head")) {
                r.rotateAngleY = headYaw;
                r.rotateAngleX = headPitch;
                if (sneak) r.rotationPointY = 1f;
            } else {
                if (sneak) r.rotateAngleX = 0.5f;
                float[] an = anim.get(i);
                if (an != null) {
                    r.rotateAngleY = an[0] + (float) Math.sin(time * an[2]) * an[1];
                } else if (n.equals("cola")) {
                    r.rotateAngleY = (float) Math.sin(time * 0.12f) * (0.25f + Math.min(0.5f, walk));
                    r.rotateAngleX += (float) Math.sin(time * 0.06f) * 0.05f;
                }
            }
            r.render(0.0625f);
            if (n.equals("head")) r.rotationPointY = 0f;
        }
    }
}
