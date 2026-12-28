package fun.enoughvisuals.utils.render.images;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;

public class Draw {

    private static final Set<ResourceLocation> CONFIGURED = new HashSet<>();

    public static void image(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, int texW, int texH, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, alpha);
    }

    public static void image(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, alpha);
    }

    public static void imageTinted(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, int color, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, color, alpha);
    }

    private static void imageInternal(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, float alpha) {
        imageInternal(ctx, texture, x, y, w, h, 0xFFFFFFFF, alpha);
    }

    private static void imageInternal(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, int color, float alpha) {
        if (alpha <= 0.005f) return;
        alpha = Math.min(1f, alpha);
        ensureTexture(texture);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(CoreShaders.POSITION_TEX);
        RenderSystem.setShaderTexture(0, texture);
        float a = ((color >> 24) & 0xFF) / 255f * alpha;
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        RenderSystem.setShaderColor(r, g, b, a);

        Matrix4f mat = ctx.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(mat, x, y, 0).setUv(0f, 0f);
        buffer.addVertex(mat, x, y + h, 0).setUv(0f, 1f);
        buffer.addVertex(mat, x + w, y + h, 0).setUv(1f, 1f);
        buffer.addVertex(mat, x + w, y, 0).setUv(1f, 0f);
        BufferUploader.drawWithShader(buffer.buildOrThrow());

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }

    public static void imageCentered(GuiGraphics ctx, ResourceLocation texture, float cx, float cy, float size, float alpha) {
        image(ctx, texture, cx - size / 2f, cy - size / 2f, size, size, alpha);
    }

    public static void imageCenteredRevealUp(GuiGraphics ctx, ResourceLocation texture, float cx, float cy, float size, float progress, float alpha) {
        if (alpha <= 0.005f || progress <= 0.005f) return;
        progress = Math.max(0f, Math.min(1f, progress));
        float half = size / 2f;
        float x = cx - half, y = cy - half;
        float visible = size * progress;
        float clipY = y + size - visible;

        StencilUtil.enableScissor(x, clipY, size, visible);
        image(ctx, texture, x, y, size, size, alpha);
        StencilUtil.disableScissor();
    }

    // НОВЫЙ МЕТОД: Отрисовка любой картинки с закруглениями по краям
    public static void imageRounded(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, float radius, float alpha) {
        if (alpha <= 0.005f) return;
        ctx.flush();

        StencilUtil.beginStencil();
        // Принудительно отключаем запись цвета (лечит белый фон)
        RenderSystem.colorMask(false, false, false, false);
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, 0xFFFFFFFF);
        ctx.flush();

        StencilUtil.applyStencil();
        RenderSystem.colorMask(true, true, true, true);

        image(ctx, texture, x, y, w, h, alpha);

        ctx.flush();
        StencilUtil.endStencil();
    }

    // НОВЫЙ МЕТОД: Специально для головы игрока (берет кусок скина)
    public static void imagePlayerHeadRounded(GuiGraphics ctx, ResourceLocation skin, float x, float y, float size, float radius, float alpha) {
        if (alpha <= 0.005f) return;
        float safeRadius = Math.min(radius, size * 0.5f);
        // Use the SDF mask directly with zero geometry/UV padding. Atlas padding
        // would otherwise sample neighbouring skin tiles and create corner halos.
        RenderUtil.drawRoundedTextureShaderExact(ctx, skin, x, y, size, size,
                safeRadius, alpha, 8f, 8f, 8f, 8f, 64f, 64f);
        RenderUtil.drawRoundedTextureShaderExact(ctx, skin, x, y, size, size,
                safeRadius, alpha, 40f, 8f, 8f, 8f, 64f, 64f);
    }

    private static void drawTextureUV(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h,
                                       float u, float v, float uW, float vH, float tW, float tH, float alpha) {
        if (alpha <= 0.005f) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(CoreShaders.POSITION_TEX);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);

        float u0 = u / tW;
        float u1 = (u + uW) / tW;
        float v0 = v / tH;
        float v1 = (v + vH) / tH;

        Matrix4f mat = ctx.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(mat, x, y, 0).setUv(u0, v0);
        buffer.addVertex(mat, x, y + h, 0).setUv(u0, v1);
        buffer.addVertex(mat, x + w, y + h, 0).setUv(u1, v1);
        buffer.addVertex(mat, x + w, y, 0).setUv(u1, v0);
        BufferUploader.drawWithShader(buffer.buildOrThrow());

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }

    private static void ensureTexture(ResourceLocation id) {
        if (CONFIGURED.contains(id)) return;
        try {
            AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(id);
            if (tex != null) {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex.getId());
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            }
        } catch (Exception ignored) {}
        CONFIGURED.add(id);
    }
}
