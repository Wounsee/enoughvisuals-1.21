package fun.enoughvisuals.utils.font;

import fun.enoughvisuals.systems.modules.modules.utils.NameProtect;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix4f;
import net.minecraft.world.phys.Vec3;

/**
 * Minecraft 26.3 text adapter.
 *
 * The previous implementation issued immediate OpenGL draws through the
 * removed ShaderProgram/Tesselator/BufferUploader APIs. 26.3 records GUI
 * commands into GuiRenderState, so all 2D text now goes through the
 * GuiGraphicsExtractor. Spatial MSDF text is intentionally left unavailable
 * until its renderer is rebuilt on the RenderPearl feature pipeline.
 */
public final class CustomFontRenderer {
    public enum FontWeight {
        REGULAR("regular"),
        MEDIUM("medium"),
        SEMIBOLD("semibold"),
        BOLD("bold"),
        EXTRABOLD("extrabold"),
        SOLAR_ICONS("solar_icons"),
        HUD_ICONS("hud_icons"),
        LOGO("logo"),
        MENU("menu"),
        CLICK_GUI("click_gui");

        final String atlasName;

        FontWeight(String atlasName) {
            this.atlasName = atlasName;
        }
    }

    private static boolean initialized;

    private CustomFontRenderer() {
    }

    public static void init() {
        initialized = true;
    }

    private static String prepare(String text) {
        if (text == null || text.isEmpty()) return "";
        return NameProtect.protect(ClientLanguage.localizeLiteral(text));
    }

    private static float scale(float size) {
        return Math.max(0.01f, size / 9.0f);
    }

    private static int widthPixels(String text) {
        if (text == null || text.isEmpty()) return 0;
        return Minecraft.getInstance().font.width(text);
    }

    private static void draw(GuiGraphicsExtractor ctx, String text, float x, float y,
                             float size, int color, boolean shadow) {
        if (ctx == null) return;
        String value = prepare(text);
        if (value.isEmpty()) return;

        float scale = scale(size);
        ctx.pose().pushMatrix();
        try {
            ctx.pose().translate(x, y);
            ctx.pose().scale(scale, scale);
            ctx.text(Minecraft.getInstance().font, value, 0, 0, color, shadow);
        } finally {
            ctx.pose().popMatrix();
        }
    }

    public static void drawText(GuiGraphicsExtractor ctx, String text, float x, float y,
                                float size, int color, FontWeight weight) {
        draw(ctx, text, x, y, size, color, false);
    }

    /**
     * Spatial text previously used a private immediate OpenGL MSDF renderer.
     * That renderer cannot be called safely from the 26.3 deferred submit
     * pipeline; no-op rather than submit invalid GPU work.
     */
    public static void drawWorldText(Matrix4f matrix, Vec3 origin, Vec3 right, Vec3 up, Vec3 normal,
                                     String text, double anchorU, double centerV, double size, double depth,
                                     int color, FontWeight weight, boolean centered) {
        // TODO: rebuild using RenderPearl and SubmitNodeCollector.
    }

    public static void drawCurvedWorldText(Matrix4f matrix, Vec3 origin, Vec3 right, Vec3 up, Vec3 normal,
                                           double halfWidth, double curveAngle,
                                           String text, double anchorU, double centerV, double size, double depth,
                                           int color, FontWeight weight, boolean centered) {
        // TODO: rebuild using RenderPearl and SubmitNodeCollector.
    }

    public static void drawCurvedWorldGlyph(Matrix4f matrix, Vec3 origin, Vec3 right, Vec3 up, Vec3 normal,
                                            double halfWidth, double curveAngle,
                                            String glyph, double centerU, double centerV, double size, double depth,
                                            int color, FontWeight weight) {
        // TODO: rebuild using RenderPearl and SubmitNodeCollector.
    }

    public static void drawTextWithFade(GuiGraphicsExtractor ctx, String text, float x, float y,
                                        float size, int color, FontWeight weight,
                                        float clipX, float clipWidth, float leftFade, float rightFade) {
        // The extraction API records a complete text node; retain the same
        // layout and clipping bounds while the gradient mask is ported.
        if (ctx != null && clipWidth > 0.0f) {
            ctx.enableScissor(Math.round(clipX), Math.round(y - 2.0f),
                    Math.round(clipX + clipWidth), Math.round(y + size + 4.0f));
            try {
                draw(ctx, text, x, y, size, color, false);
            } finally {
                ctx.disableScissor();
            }
        }
    }

    public static void drawText(GuiGraphicsExtractor ctx, String text, float x, float y, float size) {
        drawText(ctx, text, x, y, size, 0xFFFFFFFF, FontWeight.REGULAR);
    }

    public static void drawText(GuiGraphicsExtractor ctx, String text, float x, float y,
                                float size, int color) {
        drawText(ctx, text, x, y, size, color, FontWeight.REGULAR);
    }

    public static void drawCenteredText(GuiGraphicsExtractor ctx, String text, float centerX, float y,
                                        float size, int color, FontWeight weight) {
        float width = getTextWidth(text, size, weight);
        drawText(ctx, text, centerX - width / 2.0f, y, size, color, weight);
    }

    public static void drawCenteredText(GuiGraphicsExtractor ctx, String text, float centerX, float y,
                                        float size, int color) {
        drawCenteredText(ctx, text, centerX, y, size, color, FontWeight.REGULAR);
    }

    public static void drawRightText(GuiGraphicsExtractor ctx, String text, float rightX, float y,
                                     float size, int color, FontWeight weight) {
        float width = getTextWidth(text, size, weight);
        drawText(ctx, text, rightX - width, y, size, color, weight);
    }

    public static void drawRightText(GuiGraphicsExtractor ctx, String text, float rightX, float y,
                                     float size, int color) {
        drawRightText(ctx, text, rightX, y, size, color, FontWeight.REGULAR);
    }

    public static void drawTextWithShadow(GuiGraphicsExtractor ctx, String text, float x, float y,
                                          float size, int color, FontWeight weight) {
        draw(ctx, text, x, y, size, color, true);
    }

    public static void drawTextWithShadow(GuiGraphicsExtractor ctx, String text, float x, float y,
                                          float size, int color) {
        drawTextWithShadow(ctx, text, x, y, size, color, FontWeight.REGULAR);
    }

    public static float getTextWidth(String text, float size, FontWeight weight) {
        return widthPixels(prepare(text)) * scale(size);
    }

    public static float getTextWidth(String text, float size) {
        return getTextWidth(text, size, FontWeight.REGULAR);
    }

    public static float getTextHeight(float size, FontWeight weight) {
        return size;
    }

    public static float getTextHeight(float size) {
        return getTextHeight(size, FontWeight.REGULAR);
    }

    public static String trimToWidth(String text, float maxWidth, float size, FontWeight weight) {
        String value = prepare(text);
        if (value.isEmpty() || getTextWidth(value, size, weight) <= maxWidth) return value;

        String suffix = "...";
        float suffixWidth = getTextWidth(suffix, size, weight);
        if (suffixWidth >= maxWidth) return "";
        String candidate = value;
        while (!candidate.isEmpty() && getTextWidth(candidate + suffix, size, weight) > maxWidth) {
            int end = candidate.offsetByCodePoints(candidate.length(), -1);
            candidate = candidate.substring(0, end);
        }
        return candidate + suffix;
    }

    public static String trimToWidth(String text, float maxWidth, float size) {
        return trimToWidth(text, maxWidth, size, FontWeight.REGULAR);
    }

    public static boolean isReady() {
        return initialized;
    }

    public static boolean isMsdfReady() {
        return false;
    }

    public static void cleanup() {
        initialized = false;
    }
}
