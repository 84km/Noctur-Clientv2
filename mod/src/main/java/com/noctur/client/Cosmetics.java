package com.noctur.client;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Cosmeticos y vestimenta: cambian la skin y la capa de TU jugador (se ven en cualquier servidor, solo para vos). */
public class Cosmetics {
    static Field fSkin, fCape, fType;
    static boolean fieldsDone;
    // originales
    ResourceLocation origSkin, origCape;
    String origType;
    NetworkPlayerInfo lastInfo;
    boolean applied;

    static final java.util.Map<String, ResourceLocation> TEX = new java.util.HashMap<String, ResourceLocation>();
    static final java.util.Set<String> TRIED = new java.util.HashSet<String>();

    static ResourceLocation tex(String file) {
        if (TEX.containsKey(file)) return TEX.get(file);
        if (TRIED.contains(file)) return null;
        TRIED.add(file);
        try {
            Minecraft mc = Minecraft.getMinecraft();
            BufferedImage img = ImageIO.read(mc.getResourceManager().getResource(new ResourceLocation("nocturclient", "cosmetics/" + file + ".png")).getInputStream());
            ResourceLocation r = mc.getTextureManager().getDynamicTextureLocation("noctur_" + file, new DynamicTexture(img));
            TEX.put(file, r);
            return r;
        } catch (Throwable e) { Apollo.log("No se pudo cargar " + file + ": " + e); return null; }
    }

    static ResourceLocation shark() { return tex("shark"); }
    static ResourceLocation vamp() { return tex("vampire"); }
    static ResourceLocation cape() { return tex("cape"); }
    static ResourceLocation wings() { return tex("wings"); }

    /** Busca los campos por tipo, porque en el juego real tienen nombre SRG (field_xxx). */
    static void fields() {
        if (fieldsDone) return;
        fieldsDone = true;
        try {
            List<Field> rl = new ArrayList<Field>();
            for (Field f : NetworkPlayerInfo.class.getDeclaredFields()) {
                f.setAccessible(true);
                if (f.getType() == ResourceLocation.class) rl.add(f);
                else if (f.getType() == String.class) fType = f;
            }
            for (Field f : rl) {
                String n = f.getName();
                if (n.equals("locationSkin") || n.equals("field_178865_e")) fSkin = f;
                if (n.equals("locationCape") || n.equals("field_178862_f")) fCape = f;
            }
            if ((fSkin == null || fCape == null) && rl.size() >= 2) { fSkin = rl.get(0); fCape = rl.get(1); }
            Apollo.log("Cosmeticos: campos " + (fSkin == null ? "?" : fSkin.getName()) + ", " + (fCape == null ? "?" : fCape.getName()) + ", " + (fType == null ? "?" : fType.getName()));
        } catch (Throwable e) { Apollo.log("Cosmeticos: no pude acceder a la skin: " + e); }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            if (m == null || mc.thePlayer == null || mc.getNetHandler() == null) return;
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            if (info == null) return;
            fields();
            if (fSkin == null || fCape == null) return;
            if (info != lastInfo) { lastInfo = info; applied = false; origSkin = origCape = null; origType = null; }
            ResourceLocation a = m.getB("cosVamp") ? vamp() : (m.getB("cosShark") ? shark() : null);
            ResourceLocation c = m.getB("cosCape") ? cape() : null;
            ResourceLocation mine1 = TEX.get("shark"), mine2 = TEX.get("vampire");
            Object curSkin = fSkin.get(info);
            if (a != null) {
                if (curSkin != a) {
                    if (curSkin != null && curSkin != mine1 && curSkin != mine2) origSkin = (ResourceLocation) curSkin;
                    if (origType == null && fType != null) origType = (String) fType.get(info);
                    fSkin.set(info, a);
                    if (fType != null) fType.set(info, "default");
                }
            } else if (curSkin != null && (curSkin == mine1 || curSkin == mine2)) {
                fSkin.set(info, origSkin);
                if (fType != null && origType != null) fType.set(info, origType);
            }
            if (c != null) {
                Object cur = fCape.get(info);
                if (cur != c) {
                    if (cur != null && cur != TEX.get("cape")) origCape = (ResourceLocation) cur;
                    fCape.set(info, c);
                }
            } else if (TEX.get("cape") != null && fCape.get(info) == TEX.get("cape")) {
                fCape.set(info, origCape);
            }
        } catch (Throwable ex) { /* nunca debe romper el juego */ }
        otherCapes();
    }

    private final java.util.Map<java.util.UUID, ResourceLocation> capeBackup = new java.util.HashMap<java.util.UUID, ResourceLocation>();

    /** Capa Noctur de otros jugadores que usan el cliente. */
    private void otherCapes() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.theWorld == null || mc.thePlayer == null || mc.getNetHandler() == null || fCape == null) return;
            ResourceLocation cp = cape();
            for (Object o : mc.theWorld.playerEntities) {
                EntityPlayer p = (EntityPlayer) o;
                if (p == mc.thePlayer) continue;
                NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(p.getUniqueID());
                if (info == null) continue;
                Object cur = fCape.get(info);
                if (Sync.has(p.getName(), "cosCape") && cp != null) {
                    if (cur != cp) { capeBackup.put(p.getUniqueID(), (ResourceLocation) cur); fCape.set(info, cp); }
                } else if (cur == cp && capeBackup.containsKey(p.getUniqueID())) {
                    fCape.set(info, capeBackup.remove(p.getUniqueID()));
                }
            }
        } catch (Throwable ex) { }
    }

    /** Cosmetico activo para este jugador: el tuyo viene de tus ajustes, el de otros de Sync. */
    static boolean on(EntityPlayer p, String key) {
        NocturMod m = NocturMod.I;
        if (m == null || p == null) return false;
        if (p == Minecraft.getMinecraft().thePlayer) return m.getB(key);
        return Sync.has(p.getName(), key);
    }

    static Object fget(Object o, String n) throws Exception { return o.getClass().getField(n).get(o); }

    /** Alas y cuerno: se dibujan despues de renderizar a TU jugador (tambien en la vista previa del menu). */
    static boolean previewing;

    @SubscribeEvent
    public void render(RenderPlayerEvent.Post e) {
        extras(e);
    }

    /** Durante un emote dibujamos nosotros el cuerpo con la pose animada. */
    @SubscribeEvent
    public void pre(RenderPlayerEvent.Pre e) {
        try {
            if (!Emotes.active()) return;
            Minecraft mc = Minecraft.getMinecraft();
            EntityPlayer p = (EntityPlayer) fget(e, "entityPlayer");
            if (p == null || p != mc.thePlayer) return;
            e.setCanceled(true);
            drawEmote(e, p);
            extras(e);
        } catch (Throwable ex) {
            Emotes.stop();
        }
    }

    static ModelPlayer modelA, modelB;

    void drawEmote(Object e, EntityPlayer p) throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        double x = ((Number) fget(e, "x")).doubleValue(), y = ((Number) fget(e, "y")).doubleValue(), z = ((Number) fget(e, "z")).doubleValue();
        float pt = ((Number) fget(e, "partialRenderTick")).floatValue();
        float body = p.prevRenderYawOffset + (p.renderYawOffset - p.prevRenderYawOffset) * pt;
        float head = p.prevRotationYawHead + (p.rotationYawHead - p.prevRotationYawHead) * pt;
        float pitch = p.prevRotationPitch + (p.rotationPitch - p.prevRotationPitch) * pt;
        AbstractClientPlayer ap = (AbstractClientPlayer) p;
        boolean slim = "slim".equals(ap.getSkinType());
        if (modelA == null) { modelA = new ModelPlayer(0f, false); modelB = new ModelPlayer(0f, true); }
        ModelPlayer mdl = slim ? modelB : modelA;
        float t = Emotes.time();
        mdl.setRotationAngles(0f, 0f, p.ticksExisted + pt, head - body, pitch, 0.0625f, p);
        float[] ex = Emotes.pose(Emotes.cur, t, mdl);
        lastEx = ex;
        ModelBase.copyModelAngles(mdl.bipedHead, mdl.bipedHeadwear);
        ModelBase.copyModelAngles(mdl.bipedBody, mdl.bipedBodyWear);
        ModelBase.copyModelAngles(mdl.bipedLeftArm, mdl.bipedLeftArmwear);
        ModelBase.copyModelAngles(mdl.bipedRightArm, mdl.bipedRightArmwear);
        ModelBase.copyModelAngles(mdl.bipedLeftLeg, mdl.bipedLeftLegwear);
        ModelBase.copyModelAngles(mdl.bipedRightLeg, mdl.bipedRightLegwear);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + ex[0], z);
        GlStateManager.rotate(180f - body + ex[1], 0f, 1f, 0f);
        GlStateManager.rotate(ex[2], 0f, 0f, 1f);
        GlStateManager.enableRescaleNormal();
        GlStateManager.disableCull();
        GlStateManager.scale(-1f, -1f, 1f);
        GlStateManager.scale(0.9375f, 0.9375f, 0.9375f);
        GlStateManager.translate(0f, -1.5078125f, 0f);
        GlStateManager.color(1f, 1f, 1f, 1f);
        mc.getTextureManager().bindTexture(ap.getLocationSkin());
        float s = 0.0625f;
        mdl.bipedHead.render(s);
        mdl.bipedHeadwear.render(s);
        mdl.bipedBody.render(s);
        mdl.bipedRightArm.render(s);
        mdl.bipedLeftArm.render(s);
        mdl.bipedRightLeg.render(s);
        mdl.bipedLeftLeg.render(s);
        mdl.bipedBodyWear.render(s);
        mdl.bipedLeftLegwear.render(s);
        mdl.bipedRightLegwear.render(s);
        mdl.bipedLeftArmwear.render(s);
        mdl.bipedRightArmwear.render(s);
        GlStateManager.disableRescaleNormal();
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
    }

    /** Nieve: copos propios (no dependen de la opcion de particulas del juego). ox,oy,oz = pies del jugador relativos a la camara. */
    static void snowAt(double ox, double oy, double oz, float tt) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(ox, oy, oz);
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
        double sz = 0.035;
        for (int i = 0; i < 46; i++) {
            double seed = (i * 0.61803398875) % 1.0;
            double seed2 = (i * 0.7548776662) % 1.0;
            double ang = seed * Math.PI * 2 + tt * (0.004 + seed2 * 0.006);
            double r = 0.45 + seed2 * 1.2;
            double fall = ((tt * (0.012 + seed * 0.012) + seed2 * 7.0) % 1.0);
            double fy = 2.7 - fall * 2.9;
            double fx = Math.cos(ang) * r + Math.sin(tt * 0.05 + i) * 0.06;
            double fz = Math.sin(ang) * r + Math.cos(tt * 0.045 + i) * 0.06;
            int a = (int) (235 * Math.min(1.0, Math.min(fall * 8, (1 - fall) * 8)));
            if (a < 4) continue;
            int cr = 228, cg = 244, cb = 255;
            // tres cuadraditos cruzados
            wr.pos(fx - sz, fy, fz - sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx + sz, fy, fz - sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx + sz, fy, fz + sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx - sz, fy, fz + sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx - sz, fy - sz, fz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx + sz, fy - sz, fz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx + sz, fy + sz, fz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx - sz, fy + sz, fz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx, fy - sz, fz - sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx, fy - sz, fz + sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx, fy + sz, fz + sz).color(cr, cg, cb, a).endVertex();
            wr.pos(fx, fy + sz, fz - sz).color(cr, cg, cb, a).endVertex();
        }
        t.draw();
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    @SubscribeEvent
    public void worldLast(RenderWorldLastEvent e) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            if (m == null || mc.theWorld == null || mc.thePlayer == null) return;
            net.minecraft.entity.Entity v = mc.getRenderViewEntity();
            if (v == null) return;
            float pt = e.partialTicks;
            double ex = v.lastTickPosX + (v.posX - v.lastTickPosX) * pt, ey = v.lastTickPosY + (v.posY - v.lastTickPosY) * pt + v.getEyeHeight(), ez = v.lastTickPosZ + (v.posZ - v.lastTickPosZ) * pt;
            for (Object o : mc.theWorld.playerEntities) {
                EntityPlayer p = (EntityPlayer) o;
                if (!on(p, "cosSnow")) continue;
                if (p != mc.thePlayer && p.getDistanceToEntity(mc.thePlayer) > 40f) continue;
                double px = p.lastTickPosX + (p.posX - p.lastTickPosX) * pt, py = p.lastTickPosY + (p.posY - p.lastTickPosY) * pt, pz = p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * pt;
                snowAt(px - ex, py - ey, pz - ez, p.ticksExisted + pt);
            }
        } catch (Throwable ex) { }
    }

    /** Piezas 3D de la vestimenta (alas, cola, pelo...). */
    private void fit(Object e, EntityPlayer p, NocturMod m) {
        String name = null;
        boolean demon = on(p, "cosDemon");
        if (name == null && !demon) return;
        try {
            FitModel fm = name == null ? null : FitModel.get(name);
            FitModel fd = demon ? FitModel.get("demonio") : null;
            if (fm == null && fd == null) return;
            double x = ((Number) fget(e, "x")).doubleValue(), y = ((Number) fget(e, "y")).doubleValue(), z = ((Number) fget(e, "z")).doubleValue();
            float pt = ((Number) fget(e, "partialRenderTick")).floatValue();
            float body = p.prevRenderYawOffset + (p.renderYawOffset - p.prevRenderYawOffset) * pt;
            float head = p.prevRotationYawHead + (p.rotationYawHead - p.prevRotationYawHead) * pt;
            float pitch = p.prevRotationPitch + (p.rotationPitch - p.prevRotationPitch) * pt;
            float[] ex = Emotes.active() && p == Minecraft.getMinecraft().thePlayer ? lastEx : null;
            float walk = (float) (Math.abs(p.posX - p.prevPosX) + Math.abs(p.posZ - p.prevPosZ)) * 2f;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y + (ex == null ? 0f : ex[0]), z);
            GlStateManager.rotate(180f - body + (ex == null ? 0f : ex[1]), 0f, 1f, 0f);
            if (ex != null) GlStateManager.rotate(ex[2], 0f, 0f, 1f);
            GlStateManager.enableRescaleNormal();
            GlStateManager.scale(-1f, -1f, 1f);
            GlStateManager.scale(0.9375f, 0.9375f, 0.9375f);
            GlStateManager.translate(0f, -1.5078125f, 0f);
            GlStateManager.color(1f, 1f, 1f, 1f);
            if (fm != null) fm.render(p.ticksExisted + pt, (float) Math.toRadians(head - body), (float) Math.toRadians(pitch), p.isSneaking(), walk);
            if (fd != null) fd.render(p.ticksExisted + pt, (float) Math.toRadians(head - body), (float) Math.toRadians(pitch), p.isSneaking(), walk);
            GlStateManager.disableRescaleNormal();
            GlStateManager.popMatrix();
        } catch (Throwable t) { }
    }

    static float[] lastEx;

    void extras(Object e) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            NocturMod m = NocturMod.I;
            if (m == null) return;
            EntityPlayer p = (EntityPlayer) fget(e, "entityPlayer");
            if (p == null) return;
            if (p == mc.thePlayer && previewing && m.getB("cosSnow")) {
                double sx = ((Number) fget(e, "x")).doubleValue(), sy = ((Number) fget(e, "y")).doubleValue(), sz2 = ((Number) fget(e, "z")).doubleValue();
                snowAt(sx, sy, sz2, p.ticksExisted + ((Number) fget(e, "partialRenderTick")).floatValue());
            }
            fit(e, p, m);
            boolean dragon = on(p, "cosDragon"), wings = on(p, "cosWings") || dragon, horn = false, halo = on(p, "cosHalo");
            if (!wings && !horn && !halo) return;
            double x = ((Number) fget(e, "x")).doubleValue(), y = ((Number) fget(e, "y")).doubleValue(), z = ((Number) fget(e, "z")).doubleValue();
            float pt = ((Number) fget(e, "partialRenderTick")).floatValue();
            float body = p.prevRenderYawOffset + (p.renderYawOffset - p.prevRenderYawOffset) * pt;
            float head = p.prevRotationYawHead + (p.rotationYawHead - p.prevRotationYawHead) * pt;
            float pitch = p.prevRotationPitch + (p.rotationPitch - p.prevRotationPitch) * pt;
            double sneak = p.isSneaking() ? 0.15 : 0;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.color(1f, 1f, 1f, 1f);
            if (wings) {
                ResourceLocation wt = dragon ? tex("dragonwings") : wings();
                if (wt != null) {
                    mc.getTextureManager().bindTexture(wt);
                    if (dragon) GlStateManager.color(1f, 1f, 1f, 0.82f + 0.18f * (float) Math.sin((p.ticksExisted + pt) * 0.08));
                    float flap = (float) Math.sin((p.ticksExisted + pt) * (dragon ? 0.09 : 0.12)) * (dragon ? 11f : 7f);
                    for (int side = -1; side <= 1; side += 2) {
                        GlStateManager.pushMatrix();
                        GlStateManager.rotate(-body, 0f, 1f, 0f);
                        GlStateManager.translate(side * 0.08, (dragon ? 0.85 : 0.98) - sneak, -0.15);
                        GlStateManager.rotate(side * ((dragon ? 32f : 38f) + flap), 0f, 1f, 0f);
                        Tessellator t = Tessellator.getInstance();
                        WorldRenderer wr = t.getWorldRenderer();
                        wr.begin(7, DefaultVertexFormats.POSITION_TEX);
                        double w = (dragon ? 1.7 : 1.25) * side, h = dragon ? 1.45 : 1.25;
                        wr.pos(0, 0, 0).tex(0, 1).endVertex();
                        wr.pos(w, 0, 0).tex(1, 1).endVertex();
                        wr.pos(w, h, 0).tex(1, 0).endVertex();
                        wr.pos(0, h, 0).tex(0, 0).endVertex();
                        t.draw();
                        GlStateManager.popMatrix();
                    }
                }
            }
            if (horn) {
                GlStateManager.disableTexture2D();
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, 1.406 - sneak, 0);
                GlStateManager.rotate(-head, 0f, 1f, 0f);
                GlStateManager.rotate(pitch, 1f, 0f, 0f);
                Tessellator t = Tessellator.getInstance();
                WorldRenderer wr = t.getWorldRenderer();
                wr.begin(4, DefaultVertexFormats.POSITION_COLOR);
                double by = 0.46, cz = 0.14, hw = 0.055, ty = 0.82;
                double[][] c = {{-hw, cz - hw}, {hw, cz - hw}, {hw, cz + hw}, {-hw, cz + hw}};
                int[][] col = {{255, 120, 170}, {255, 225, 90}, {110, 210, 255}, {185, 130, 255}};
                for (int i = 0; i < 4; i++) {
                    double[] a = c[i], b = c[(i + 1) % 4];
                    wr.pos(a[0], by, a[1]).color(col[i][0], col[i][1], col[i][2], 255).endVertex();
                    wr.pos(b[0], by, b[1]).color(col[i][0], col[i][1], col[i][2], 255).endVertex();
                    wr.pos(0, ty, cz).color(255, 255, 255, 255).endVertex();
                }
                t.draw();
                GlStateManager.popMatrix();
                GlStateManager.enableTexture2D();
            }
            if (halo) {
                GlStateManager.disableTexture2D();
                GlStateManager.pushMatrix();
                float tt = p.ticksExisted + pt;
                GlStateManager.translate(0, 1.406 - sneak + 0.46 + 0.20 + Math.sin(tt * 0.07) * 0.025, 0);
                GlStateManager.rotate(-head, 0f, 1f, 0f);
                GlStateManager.rotate(pitch * 0.5f, 1f, 0f, 0f);
                GlStateManager.rotate(8f * (float) Math.sin(tt * 0.05), 0f, 0f, 1f);
                Tessellator t = Tessellator.getInstance();
                double[][] rings = {{0.21, 0.39, 60}, {0.25, 0.35, 120}, {0.28, 0.32, 255}};
                int[][] col = {{150, 70, 255}, {185, 120, 255}, {240, 215, 255}};
                for (int k = 0; k < rings.length; k++) {
                    WorldRenderer wr = t.getWorldRenderer();
                    wr.begin(5, DefaultVertexFormats.POSITION_COLOR);
                    for (int i = 0; i <= 40; i++) {
                        double a = Math.PI * 2 * i / 40;
                        wr.pos(Math.cos(a) * rings[k][0], 0, Math.sin(a) * rings[k][0]).color(col[k][0], col[k][1], col[k][2], (int) rings[k][2]).endVertex();
                        wr.pos(Math.cos(a) * rings[k][1], 0, Math.sin(a) * rings[k][1]).color(col[k][0], col[k][1], col[k][2], (int) rings[k][2]).endVertex();
                    }
                    t.draw();
                }
                GlStateManager.popMatrix();
                GlStateManager.enableTexture2D();
            }
            GlStateManager.disableBlend();
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.color(1f, 1f, 1f, 1f);
            GlStateManager.popMatrix();
        } catch (Throwable ex) {
            try { GlStateManager.enableTexture2D(); GlStateManager.enableCull(); GlStateManager.enableLighting(); } catch (Throwable t2) { }
        }
    }
}
