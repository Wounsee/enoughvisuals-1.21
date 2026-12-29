package fun.enoughvisuals.utils.render.images;

import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Image drawing helpers for Minecraft 26.3's deferred GUI extraction API.
 *
 * <p>Texture sampling and blending are recorded as GUI commands; no global
 * RenderSystem shader state or immediate Tesselator uploads are used here.
 */
public final class Draw {
    private Draw() {
    }

    public static void image(GuiGraphicsExtractor ctx, Identifier texture,
                             float x, float y, float w, float h,
                             int texW, int texH, float alpha) {
        blit(ctx, texture, x, y, w, h, 0f, 0f,
                Math.max(1, texW), Math.max(1, texH),
                Math.max(1, texW), Math.max(1, texH), 0xFFFFFFFF, alpha);
    }

    public static void image(GuiGraphicsExtractor ctx, Identifier texture,
                             float x, float y, float w, float h, float alpha) {
        if (alpha >= 0.999f) {
            RenderUtil.drawTexture(ctx, texture, x, y, w, h);
        } else {
            // Most UI icons in this helper are square UI atlases. Call the
            // explicit-dimension overload for non-256 textures.
            image(ctx, texture, x, y, w, h, 256, 256, alpha);
        }
    }

    public static void imageTinted(GuiGraphicsExtractor ctx, Identifier texture,
                                   float x, float y, float w, float h,
                                   int color, float alpha) {
        blit(ctx, texture, x, y, w, h, 0f, 0f, 256, 256, 256, 256, color, alpha);
    }

    private static void blit(GuiGraphicsExtractor ctx, Identifier texture,
                             float x, float y, float w, float h,
                             float u, float v, int regionWidth, int regionHeight,
                             int textureWidth, int textureHeight, int color, float alpha) {
        if (ctx == null || texture == null || w <= 0f || h <= 0f || alpha <= 0.005f) return;
        int a = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 0xFF) * Math.min(1f, alpha))));
        int tint = (a << 24) | (color & 0x00FFFFFF);
        ctx.blit(RenderPipelines.GUI_TEXTURED, texture,
                (int) Math.floor(x), (int) Math.floor(y), u, v,
                Math.max(1, (int) Math.ceil(w)), Math.max(1, (int) Math.ceil(h)),
                regionWidth, regionHeight, textureWidth, textureHeight, tint);
    }

    public static void imageCentered(GuiGraphicsExtractor ctx, Identifier texture,
                                      float cx, float cy, float size, float alpha) {
        image(ctx, texture, cx - size / 2f, cy - size / 2f, size, size, alpha);
    }

    public static void imageCenteredRevealUp(GuiGraphicsExtractor ctx, Identifier texture,
                                              float cx, float cy, float size,
                                              float progress, float alpha) {
        if (ctx == null || alpha <= 0.005f || progress <= 0.005f) return;
        progress = Math.max(0f, Math.min(1f, progress));
        float x = cx - size / 2f;
        float y = cy - size / 2f;
        float visible = size * progress;
        float clipY = y + size - visible;

        ctx.enableScissor((int) Math.floor(x), (int) Math.floor(clipY),
                (int) Math.ceil(x + size), (int) Math.ceil(y + size));
        try {
            image(ctx, texture, x, y, size, size, alpha);
        } finally {
            ctx.disableScissor();
        }
    }

    /**
     * Draws the texture through the GUI pipeline. A rounded SDF texture node
     * is not yet available in 26.3, so this compatibility method currently
     * keeps the image visible as a rectangular quad.
     */
    public static void imageRounded(GuiGraphicsExtractor ctx, Identifier texture,
                                    float x, float y, float w, float h,
                                    float radius, float alpha) {
        image(ctx, texture, x, y, w, h, alpha);
    }

    /** Draw the front-face and hat overlay of a player skin head. */
    public static void imagePlayerHeadRounded(GuiGraphicsExtractor ctx, Identifier skin,
                                              float x, float y, float size,
                                              float radius, float alpha) {
        if (ctx == null || skin == null || alpha <= 0.005f) return;
        blit(ctx, skin, x, y, size, size,
                8f, 8f, 8, 8, 64, 64, 0xFFFFFFFF, alpha);
        blit(ctx, skin, x, y, size, size,
                40f, 8f, 8, 8, 64, 64, 0xFFFFFFFF, alpha);
    }

    private static void drawTextureUV(GuiGraphicsExtractor ctx, Identifier texture,
                                      float x, float y, float w, float h,
                                      float u, float v, float uW, float vH,
                                      float tW, float tH, float alpha) {
        blit(ctx, texture, x, y, w, h, u, v,
                Math.max(1, (int) Math.ceil(uW)), Math.max(1, (int) Math.ceil(vH)),
                Math.max(1, (int) Math.ceil(tW)), Math.max(1, (int) Math.ceil(tH)),
                0xFFFFFFFF, alpha);
    }
}
