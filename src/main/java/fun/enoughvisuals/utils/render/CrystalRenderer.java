package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class CrystalRenderer {

    private CrystalRenderer() {}

    public static void render(
            PoseStack matrices,
            LivingEntity entity,
            float alpha,
            float partialTicks,
            int colorA,
            int colorB,
            float glowStrength,
            int shardCount,
            boolean throughWalls
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameRenderer == null) return;

        net.minecraft.client.Camera camera = mc.gameRenderer.getMainCamera();

        Vec3 targetPos = interpolatePos(entity, partialTicks);
        Vec3 cameraPos = camera.getPosition();
        Vec3 renderPos = targetPos.subtract(cameraPos);

        float time         = (mc.player.tickCount + partialTicks) * 3.5f;
        float entityHeight = entity.getBbHeight();
        float entityWidth  = entity.getBbWidth();
        float halfWidth    = entityWidth * 0.5f;

        int   tiers        = 3;
        int   perTier      = Math.max(1, shardCount);

        float radiusBoost  = 0.40f;
        float crystalScale = 0.22f;

        matrices.pushPose();
        matrices.translate(renderPos.x, renderPos.y, renderPos.z);

        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        if (throughWalls) RenderSystem.disableDepthTest(); else RenderSystem.enableDepthTest();

        RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE
        );

        RenderSystem.setShader(CoreShaders.POSITION_COLOR);

        for (int tier = 0; tier < tiers; tier++) {
            float tierY     = (entityHeight / (tiers + 1)) * (tier + 1);
            float tierSpeed = (1.0f + tier * 0.3f) * (tier % 2 == 0 ? -1f : 1f);

            for (int i = 0; i < perTier; i++) {
                float angleOffset = i * (360f / perTier);
                float angle       = time * tierSpeed + angleOffset;
                float radius      = halfWidth + radiusBoost;
                float x = radius * Mth.cos((float) Math.toRadians(angle));
                float z = radius * Mth.sin((float) Math.toRadians(angle));

                int   glowColor = mixColor(colorA, colorB, 0.5f);
                float glowAlpha = alpha * 0.22f * glowStrength;
                float glowSize  = crystalScale * alpha * 3.5f * (0.8f + glowStrength * 0.5f);

                drawProceduralGlow(
                        matrices, camera,
                        x, tierY, z,
                        glowSize, glowColor, glowAlpha
                );
            }
        }

        RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
        );

        BufferBuilder buffer = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        for (int tier = 0; tier < tiers; tier++) {
            float tierY     = (entityHeight / (tiers + 1)) * (tier + 1);
            float tierSpeed = (1.0f + tier * 0.3f) * (tier % 2 == 0 ? -1f : 1f);

            for (int i = 0; i < perTier; i++) {
                float angleOffset = i * (360f / perTier);
                float angle       = time * tierSpeed + angleOffset;
                float radius      = halfWidth + radiusBoost;
                float x = radius * Mth.cos((float) Math.toRadians(angle));
                float z = radius * Mth.sin((float) Math.toRadians(angle));

                float colorT = (float)(
                        Math.sin(Math.toRadians(i * 30 + tier * 60 + mc.player.tickCount * 3))
                                * 0.5 + 0.5
                );
                int c1 = mixColor(colorA, colorB, colorT);
                int c2 = mixColor(colorB, colorA, colorT);

                drawCrystalMesh(
                        buffer, matrices,
                        x, tierY, z,
                        entityHeight * 0.5f,
                        crystalScale * alpha * (0.9f + glowStrength * 0.1f),
                        angle * 2f,
                        c1, c2,
                        alpha * 0.85f
                );
            }
        }

        BufferUploader.drawWithShader(buffer.buildOrThrow());

        matrices.popPose();

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    public static void renderMarkerAboveHead(
            PoseStack matrices,
            LivingEntity entity,
            float alpha,
            float partialTicks,
            int colorA,
            int colorB,
            float glowStrength,
            float scale
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameRenderer == null) return;

        net.minecraft.client.Camera camera = mc.gameRenderer.getMainCamera();

        Vec3 targetPos = interpolatePos(entity, partialTicks);
        Vec3 cameraPos = camera.getPosition();
        float time = (mc.player.tickCount + partialTicks) * 4.2f;
        double markerY = targetPos.y + entity.getBbHeight() + 0.65;

        matrices.pushPose();
        matrices.translate(targetPos.x - cameraPos.x, markerY - cameraPos.y, targetPos.z - cameraPos.z);

        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE
        );
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);

        int glowColor = mixColor(colorA, colorB, 0.5f);
        float glowAlpha = alpha * 0.28f * glowStrength;
        float glowSize = scale * 2.6f * (0.85f + glowStrength * 0.35f);
        drawProceduralGlow(matrices, camera, 0.0f, 0.0f, 0.0f, glowSize, glowColor, glowAlpha);

        RenderSystem.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
        );

        BufferBuilder buffer = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        drawCrystalMesh(
                buffer,
                matrices,
                0.0f,
                0.0f,
                0.0f,
                1.0f,
                scale,
                time * 1.8f,
                colorA,
                colorB,
                alpha
        );

        BufferUploader.drawWithShader(buffer.buildOrThrow());

        matrices.popPose();

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void drawProceduralGlow(
            PoseStack matrices,
            net.minecraft.client.Camera camera,
            float x, float y, float z,
            float size, int color, float alpha
    ) {
        int a = Mth.clamp((int)(alpha * 255f), 0, 255);
        if (a <= 0) return;

        int centerColor = (a << 24) | (color & 0x00FFFFFF);
        int outerColor  = (0 << 24) | (color & 0x00FFFFFF);
        float r = size * 0.5f;

        matrices.pushPose();
        matrices.translate(x, y, z);
        matrices.mulPose(Axis.YP.rotationDegrees(-camera.getYRot()));
        matrices.mulPose(Axis.XP.rotationDegrees(camera.getXRot()));

        BufferBuilder bb = Tesselator.getInstance()
                .begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        var m = matrices.last().pose();
        int segments = 12;

        for (int i = 0; i < segments; i++) {
            float angle1 = (float) (i * Math.PI * 2.0 / segments);
            float angle2 = (float) ((i + 1) * Math.PI * 2.0 / segments);

            float x1 = Mth.cos(angle1) * r;
            float y1 = Mth.sin(angle1) * r;
            float x2 = Mth.cos(angle2) * r;
            float y2 = Mth.sin(angle2) * r;

            bb.addVertex(m, 0, 0, 0).setColor(centerColor);

            bb.addVertex(m, x1, y1, 0).setColor(outerColor);
            bb.addVertex(m, x2, y2, 0).setColor(outerColor);
        }

        BufferUploader.drawWithShader(bb.buildOrThrow());
        matrices.popPose();
    }

    private static void drawCrystalMesh(
            BufferBuilder buffer,
            PoseStack matrices,
            float x, float y, float z,
            float targetCenterY,
            float scale,
            float rotation,
            int color1, int color2,
            float alpha
    ) {
        matrices.pushPose();
        matrices.translate(x, y, z);

        Vec3 look = new Vec3(-x, targetCenterY - y, -z).normalize();
        float yaw   = (float) Math.toDegrees(Math.atan2(look.x, look.z));
        float pitch = (float) -Math.toDegrees(
                Math.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z))
        );
        matrices.mulPose(Axis.YP.rotationDegrees(yaw));
        matrices.mulPose(Axis.XP.rotationDegrees(pitch));
        matrices.mulPose(Axis.ZP.rotationDegrees(rotation));
        matrices.scale(scale, scale, scale);

        PoseStack.Pose entry = matrices.last();

        int r1 = (color1>>16)&255, g1 = (color1>>8)&255, b1 = color1&255;
        int r2 = (color2>>16)&255, g2 = (color2>>8)&255, b2 = color2&255;
        int rm = (r1+r2)/2,        gm = (g1+g2)/2,        bm = (b1+b2)/2;
        int a  = Mth.clamp((int)(180 * alpha), 0, 255);

        float w = 0.5f, h = 1.0f;

        tri(buffer,entry, 0,0, h,r1,g1,b1,a, -w,0,0,rm,gm,bm,a, 0, w,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0, h,r1,g1,b1,a,  0,w,0,rm,gm,bm,a, w, 0,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0, h,r1,g1,b1,a,  w,0,0,rm,gm,bm,a, 0,-w,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0, h,r1,g1,b1,a,  0,-w,0,rm,gm,bm,a,-w, 0,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0,-h,r2,g2,b2,a,  0,w,0,rm,gm,bm,a,-w, 0,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0,-h,r2,g2,b2,a,  w,0,0,rm,gm,bm,a, 0, w,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0,-h,r2,g2,b2,a,  0,-w,0,rm,gm,bm,a,w, 0,0,rm,gm,bm,a);
        tri(buffer,entry, 0,0,-h,r2,g2,b2,a, -w,0,0,rm,gm,bm,a, 0,-w,0,rm,gm,bm,a);

        matrices.popPose();
    }

    private static void tri(
            BufferBuilder buf, PoseStack.Pose e,
            float x1,float y1,float z1,int r1,int g1,int b1,int a1,
            float x2,float y2,float z2,int r2,int g2,int b2,int a2,
            float x3,float y3,float z3,int r3,int g3,int b3,int a3
    ) {
        var m = e.pose();
        buf.addVertex(m,x1,y1,z1).setColor(r1,g1,b1,a1);
        buf.addVertex(m,x2,y2,z2).setColor(r2,g2,b2,a2);
        buf.addVertex(m,x3,y3,z3).setColor(r3,g3,b3,a3);
    }

    public static Vec3 interpolatePos(LivingEntity e, float td) {
        return new Vec3(
                Mth.lerp(td, e.xo, e.getX()),
                Mth.lerp(td, e.yo, e.getY()),
                Mth.lerp(td, e.zo, e.getZ())
        );
    }

    public static int mixColor(int c1, int c2, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int r = (int)(((c1>>16)&255)+(((c2>>16)&255)-((c1>>16)&255))*t);
        int g = (int)(((c1>> 8)&255)+(((c2>> 8)&255)-((c1>> 8)&255))*t);
        int b = (int)(( c1     &255)+(( c2     &255)-( c1     &255))*t);
        return (r<<16)|(g<<8)|b;
    }
}
