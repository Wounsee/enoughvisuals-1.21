package fun.enoughvisuals.utils.render.blur;

import fun.enoughvisuals.utils.render.GuiRenderUtil26;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Compatibility surface for the old glass panels.
 *
 * <p>26.3 GUI extraction is deferred: framebuffer capture and immediate OpenGL
 * compositing cannot be performed safely from an extraction callback. The
 * fallback therefore keeps the panel geometry and tint, but does not attempt
 * the old Kawase blur until it is rebuilt as a GUI render-state node.</p>
 */
public final class GlassUtil {
    public static float BLUR_OFFSET = 1.0f;
    public static int CHAIN_LENGTH = 2;

    private GlassUtil() {
    }

    public static boolean isReady() {
        return false;
    }

    public static int getResultTexture() {
        return 0;
    }

    public static void skipFrame() {
    }

    public static void beginFrame() {
    }

    public static void drawBlurPanel(GuiGraphicsExtractor context, float x, float y,
                                     float width, float height, float radius) {
        drawBlurPanel(context, x, y, width, height, radius, 1f);
    }

    public static void drawBlurPanel(GuiGraphicsExtractor context, float x, float y,
                                     float width, float height, float radius, float blurAlpha) {
        drawGlassPanel(context, x, y, width, height, radius, 0xFF121214, 0f, blurAlpha);
    }

    public static void drawScreenBackgroundBlur(GuiGraphicsExtractor context, float width, float height) {
        if (context == null || width <= 0f || height <= 0f) return;
        drawGlassPanel(context, 0f, 0f, width, height, 0f,
                0xFF121214, 0.22f, 0f);
    }

    public static void drawGlassPanel(GuiGraphicsExtractor context, float x, float y,
                                      float width, float height, float radius,
                                      int tintColor, float tintAlpha) {
        drawGlassPanel(context, x, y, width, height, radius, tintColor, tintAlpha, 1f);
    }

    public static void drawGlassPanel(GuiGraphicsExtractor context, float x, float y,
                                      float width, float height, float radius,
                                      int tintColor, float tintAlpha, float blurAlpha) {
        if (context == null || width <= 0f || height <= 0f) return;
        float effectiveAlpha = Math.max(Math.max(0f, Math.min(1f, tintAlpha)),
                Math.max(0f, Math.min(1f, blurAlpha)) * 0.32f);
        if (effectiveAlpha <= 0.001f) return;
        RenderUtil.drawRoundedRect(context, x, y, width, height, radius,
                RenderUtil.withAlpha(tintColor | 0xFF000000, effectiveAlpha));
    }

    public static void drawGlassRingSector(GuiGraphicsExtractor context, float centerX, float centerY,
                                           float innerRadius, float outerRadius,
                                           float startDegrees, float endDegrees,
                                           int tintColor, float tintAlpha, float blurAlpha) {
        float alpha = Math.max(Math.max(0f, Math.min(1f, tintAlpha)),
                Math.max(0f, Math.min(1f, blurAlpha)) * 0.32f);
        if (alpha <= 0.001f) return;
        GuiRenderUtil26.drawRingSector(context, centerX, centerY, innerRadius, outerRadius,
                startDegrees, endDegrees, RenderUtil.withAlpha(tintColor | 0xFF000000, alpha));
    }

    public static void drawGlassCircle(GuiGraphicsExtractor context, float centerX, float centerY,
                                       float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float alpha = Math.max(Math.max(0f, Math.min(1f, tintAlpha)),
                Math.max(0f, Math.min(1f, blurAlpha)) * 0.32f);
        if (alpha <= 0.001f) return;
        GuiRenderUtil26.drawCircle(context, centerX, centerY, radius,
                RenderUtil.withAlpha(tintColor | 0xFF000000, alpha));
    }

    public static void cleanup() {
    }
}
