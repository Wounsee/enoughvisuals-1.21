package fun.enoughvisuals.utils.render;

import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 2D rendering helpers for Minecraft 26.3.
 *
 * <p>The old implementation relied on immediate OpenGL calls, Tesselator and
 * RenderType. 26.3 records GUI draw commands in GuiGraphicsExtractor. This
 * implementation keeps the UI-facing helper surface and emits extraction
 * commands. A few world-space helpers remain no-ops until their dedicated
 * RenderPearl/SubmitNodeCollector port is completed.
 */
public final class RenderUtil {
    private static final float EDGE_SMOOTHING = 0.65f;
    private static float activeSquircleExponent = 3.35f;
    private static long lastFrameTimeNs = System.nanoTime();
    private static float cachedFrameDelta = 1.0f;
    private static GuiGraphicsExtractor currentContext;

    private RenderUtil() {
    }

    /** Binds the current extraction context for the legacy scissor helper calls. */
    public static void bindContext(GuiGraphicsExtractor context) {
        currentContext = context;
    }

    public static void beginFrame() {
        beginFrame(null);
    }

    public static void beginFrame(GuiGraphicsExtractor context) {
        if (context != null) currentContext = context;
        long now = System.nanoTime();
        float dt = (now - lastFrameTimeNs) / 1_000_000_000f;
        lastFrameTimeNs = now;
        cachedFrameDelta = Math.max(0.05f, Math.min(2.5f, dt * 60f));
    }

    public static float getFrameDelta() {
        return cachedFrameDelta;
    }

    private static int ix(float value) {
        return (int) Math.floor(value);
    }

    private static int iy(float value) {
        return (int) Math.floor(value);
    }

    private static int ir(float value) {
        return (int) Math.ceil(value);
    }

    private static void fill(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int color) {
        if (ctx == null || w <= 0f || h <= 0f || (color >>> 24) == 0) return;
        int x0 = ix(x), y0 = iy(y), x1 = ir(x + w), y1 = ir(y + h);
        if (x1 > x0 && y1 > y0) ctx.fill(x0, y0, x1, y1, color);
    }

    private static float radiusAt(float py, float height, float tl, float tr, float br, float bl) {
        float top = Math.max(tl, tr);
        float bottom = Math.max(br, bl);
        return Math.min(Math.max(0f, py), Math.max(0f, height - py)) < top
                ? top : bottom;
    }

    private static float cornerInset(float py, float width, float height,
                                     float tl, float tr, float br, float bl) {
        float inset = 0f;
        if (py < tl && tl > 0f) {
            float dy = tl - py;
            inset = Math.max(inset, tl - (float) Math.sqrt(Math.max(0f, tl * tl - dy * dy)));
        }
        if (py < tr && tr > 0f) {
            float dy = tr - py;
            inset = Math.max(inset, tr - (float) Math.sqrt(Math.max(0f, tr * tr - dy * dy)));
        }
        float fromBottom = height - py;
        if (fromBottom < bl && bl > 0f) {
            float dy = bl - fromBottom;
            inset = Math.max(inset, bl - (float) Math.sqrt(Math.max(0f, bl * bl - dy * dy)));
        }
        if (fromBottom < br && br > 0f) {
            float dy = br - fromBottom;
            inset = Math.max(inset, br - (float) Math.sqrt(Math.max(0f, br * br - dy * dy)));
        }
        return Math.min(width * 0.5f, inset);
    }

    public static void drawRoundedRect(GuiGraphicsExtractor ctx, float x, float y, float width, float height,
                                       float radius, int color) {
        drawRoundedRect(ctx, x, y, width, height, radius, radius, radius, radius, color);
    }

    public static void drawRoundedMask(GuiGraphicsExtractor ctx, float x, float y,
                                       float width, float height, float radius) {
        drawRoundedRect(ctx, x, y, width, height, radius, 0xFFFFFFFF);
    }

    public static void drawRoundedRect(GuiGraphicsExtractor ctx, float x, float y, float width, float height,
                                       float topLeft, float topRight, float bottomRight, float bottomLeft,
                                       int color) {
        if (ctx == null || width <= 0f || height <= 0f || (color >>> 24) == 0) return;
        float max = Math.min(width, height) * 0.5f;
        float tl = clampRadius(topLeft, max), tr = clampRadius(topRight, max);
        float br = clampRadius(bottomRight, max), bl = clampRadius(bottomLeft, max);
        int rows = Math.max(1, Math.min(1024, (int) Math.ceil(height)));
        for (int row = 0; row < rows; row++) {
            float py = Math.min(height, row + 0.5f);
            float inset = cornerInset(py, width, height, tl, tr, br, bl);
            fill(ctx, x + inset, y + row, Math.max(0f, width - inset * 2f), 1.05f, color);
        }
    }

    public static void drawRoundedOutline(GuiGraphicsExtractor ctx, float x, float y,
                                          float width, float height, float radius,
                                          float lineWidth, int color) {
        drawRoundedOutline(ctx, x, y, width, height, radius, radius, radius, radius, lineWidth, color);
    }

    public static void drawRoundedOutline(GuiGraphicsExtractor ctx, float x, float y, float width, float height,
                                          float tl, float tr, float br, float bl,
                                          float lineWidth, int color) {
        if (lineWidth <= 0f) return;
        drawRoundedRect(ctx, x, y, width, lineWidth, Math.min(tl, width * 0.5f), color);
        drawRoundedRect(ctx, x, y + height - lineWidth, width, lineWidth,
                Math.min(bl, width * 0.5f), color);
        drawRect(ctx, x, y + tl, lineWidth, Math.max(0f, height - tl - bl), color);
        drawRect(ctx, x + width - lineWidth, y + tr, lineWidth,
                Math.max(0f, height - tr - br), color);
    }

    public static void drawSquircleProgressOutline(GuiGraphicsExtractor ctx, float x, float y,
                                                    float width, float height, float radius,
                                                    float lineWidth, float progress, int color) {
        drawArcInternal(ctx, x + width * 0.5f, y + height * 0.5f,
                Math.min(width, height) * 0.5f - lineWidth, lineWidth, color, progress, EDGE_SMOOTHING);
    }

    public static void drawCrispSquircleProgressOutline(GuiGraphicsExtractor ctx, float x, float y,
                                                         float width, float height, float radius,
                                                         float lineWidth, float progress, int color) {
        drawSquircleProgressOutline(ctx, x, y, width, height, radius, lineWidth, progress, color);
    }

    public static void drawRoundedGradient(GuiGraphicsExtractor ctx, float x, float y,
                                           float width, float height, float radius,
                                           int topLeft, int topRight, int bottomRight, int bottomLeft) {
        drawRoundedGradient(ctx, x, y, width, height, radius, radius, radius, radius,
                topLeft, topRight, bottomRight, bottomLeft);
    }

    public static void drawRoundedGradient(GuiGraphicsExtractor ctx, float x, float y,
                                           float width, float height,
                                           float rtl, float rtr, float rbr, float rbl,
                                           int colorTL, int colorTR, int colorBR, int colorBL) {
        if (ctx == null || width <= 0f || height <= 0f) return;
        int rows = Math.max(1, Math.min(512, (int) Math.ceil(height)));
        for (int row = 0; row < rows; row++) {
            float t = rows == 1 ? 0f : row / (float) (rows - 1);
            int color = lerpColor(lerpColor(colorTL, colorTR, 0.5f),
                    lerpColor(colorBL, colorBR, 0.5f), t);
            float py = row + 0.5f;
            float inset = cornerInset(py, width, height,
                    clampRadius(rtl, height * 0.5f), clampRadius(rtr, height * 0.5f),
                    clampRadius(rbr, height * 0.5f), clampRadius(rbl, height * 0.5f));
            fill(ctx, x + inset, y + row, width - inset * 2f, 1.05f, color);
        }
    }

    public static void drawRoundedGradientV(GuiGraphicsExtractor ctx, float x, float y,
                                            float width, float height, float radius,
                                            int colorTop, int colorBottom) {
        drawRoundedGradient(ctx, x, y, width, height, radius,
                colorTop, colorTop, colorBottom, colorBottom);
    }

    public static void drawRoundedGradientH(GuiGraphicsExtractor ctx, float x, float y,
                                            float width, float height, float radius,
                                            int colorLeft, int colorRight) {
        if (ctx == null || width <= 0f || height <= 0f) return;
        int columns = Math.max(1, Math.min(512, (int) Math.ceil(width)));
        for (int col = 0; col < columns; col++) {
            float t = columns == 1 ? 0f : col / (float) (columns - 1);
            fill(ctx, x + col, y, 1.05f, height, lerpColor(colorLeft, colorRight, t));
        }
    }

    public static void drawRect(GuiGraphicsExtractor ctx, float x, float y,
                                float width, float height, int color) {
        fill(ctx, x, y, width, height, color);
    }

    public static void drawRectOutline(GuiGraphicsExtractor ctx, float x, float y,
                                       float width, float height, float lineWidth, int color) {
        if (lineWidth <= 0f) return;
        fill(ctx, x, y, width, lineWidth, color);
        fill(ctx, x, y + height - lineWidth, width, lineWidth, color);
        fill(ctx, x, y + lineWidth, lineWidth, Math.max(0f, height - lineWidth * 2f), color);
        fill(ctx, x + width - lineWidth, y + lineWidth, lineWidth,
                Math.max(0f, height - lineWidth * 2f), color);
    }

    public static void drawGradientRect(GuiGraphicsExtractor ctx, float x, float y,
                                        float width, float height, int colorTop, int colorBottom) {
        if (ctx == null || width <= 0f || height <= 0f) return;
        ctx.fillGradient(ix(x), iy(y), ir(x + width), ir(y + height), colorTop, colorBottom);
    }

    public static void drawHorizontalGradient(GuiGraphicsExtractor ctx, float x, float y,
                                               float width, float height, int colorLeft, int colorRight) {
        drawRoundedGradientH(ctx, x, y, width, height, 0f, colorLeft, colorRight);
    }

    public static void drawQuadGradient(GuiGraphicsExtractor ctx, float x, float y,
                                        float width, float height,
                                        int topLeft, int topRight, int bottomRight, int bottomLeft) {
        drawRoundedGradient(ctx, x, y, width, height, 0f, 0f, 0f, 0f,
                topLeft, topRight, bottomRight, bottomLeft);
    }

    public static void drawCircle(GuiGraphicsExtractor ctx, float cx, float cy, float radius, int color) {
        drawEllipse(ctx, cx, cy, radius, radius, color);
    }

    public static void drawCrispCircle(GuiGraphicsExtractor ctx, float cx, float cy,
                                       float radius, int color) {
        drawCircle(ctx, cx, cy, radius, color);
    }

    public static void drawCrispCircleOutline(GuiGraphicsExtractor ctx, float cx, float cy,
                                              float radius, float lineWidth, int color) {
        drawCircleOutline(ctx, cx, cy, radius, lineWidth, color);
    }

    public static void drawEllipse(GuiGraphicsExtractor ctx, float cx, float cy,
                                   float rx, float ry, int color) {
        if (ctx == null || rx <= 0f || ry <= 0f) return;
        int rows = Math.max(1, Math.min(1024, (int) Math.ceil(ry * 2f)));
        for (int row = 0; row < rows; row++) {
            float dy = (row + 0.5f - ry) / ry;
            float half = rx * (float) Math.sqrt(Math.max(0f, 1f - dy * dy));
            fill(ctx, cx - half, cy - ry + row, half * 2f, 1.05f, color);
        }
    }

    public static void drawCircleOutline(GuiGraphicsExtractor ctx, float cx, float cy,
                                         float radius, float lineWidth, int color) {
        if (ctx == null || radius <= 0f || lineWidth <= 0f) return;
        int rows = Math.max(1, Math.min(1024, (int) Math.ceil(radius * 2f)));
        float inner = Math.max(0f, radius - lineWidth);
        for (int row = 0; row < rows; row++) {
            float dy = row + 0.5f - radius;
            float outerHalf = (float) Math.sqrt(Math.max(0f, radius * radius - dy * dy));
            float innerHalf = Math.abs(dy) < inner
                    ? (float) Math.sqrt(Math.max(0f, inner * inner - dy * dy)) : 0f;
            float x0 = cx - outerHalf;
            float x1 = cx - innerHalf;
            float x2 = cx + innerHalf;
            float x3 = cx + outerHalf;
            fill(ctx, x0, cy - radius + row, Math.max(0f, x1 - x0), 1.05f, color);
            fill(ctx, x2, cy - radius + row, Math.max(0f, x3 - x2), 1.05f, color);
        }
    }

    public static void drawSemiCircle(GuiGraphicsExtractor ctx, float cx, float cy,
                                      float radius, float startAngle, float endAngle, int color) {
        drawArcInternal(ctx, cx, cy, radius, radius, color,
                Math.max(0f, Math.min(1f, (endAngle - startAngle) / 360f)), 0f);
    }

    public static void drawRingSector(GuiGraphicsExtractor ctx, float cx, float cy,
                                      float innerRadius, float outerRadius,
                                      float startAngle, float endAngle, int color) {
        int steps = Math.max(2, Math.min(180, (int) Math.ceil(Math.abs(endAngle - startAngle) / 4f)));
        for (int i = 0; i < steps; i++) {
            float angle = startAngle + (endAngle - startAngle) * i / steps;
            float next = startAngle + (endAngle - startAngle) * (i + 1) / steps;
            float mid = (angle + next) * 0.5f;
            float rad = (float) Math.toRadians(mid);
            float px = cx + (float) Math.cos(rad) * (innerRadius + outerRadius) * 0.5f;
            float py = cy + (float) Math.sin(rad) * (innerRadius + outerRadius) * 0.5f;
            float size = Math.max(1f, (float) Math.toRadians(Math.abs(next - angle)) * outerRadius);
            drawLine(ctx, px - (float) Math.cos(rad) * size * 0.5f,
                    py - (float) Math.sin(rad) * size * 0.5f,
                    px + (float) Math.cos(rad) * size * 0.5f,
                    py + (float) Math.sin(rad) * size * 0.5f,
                    outerRadius - innerRadius, color);
        }
    }

    public static void drawLine(GuiGraphicsExtractor ctx, float x1, float y1, float x2, float y2,
                                float width, int color) {
        if (ctx == null || width <= 0f) return;
        float dx = x2 - x1, dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length <= 0.001f) {
            fill(ctx, x1 - width * 0.5f, y1 - width * 0.5f, width, width, color);
            return;
        }
        ctx.pose().pushMatrix();
        try {
            ctx.pose().translate(x1, y1);
            ctx.pose().rotate((float) Math.atan2(dy, dx));
            fill(ctx, 0f, -width * 0.5f, length, width, color);
        } finally {
            ctx.pose().popMatrix();
        }
    }

    public static void drawGradientLine(GuiGraphicsExtractor ctx, float x1, float y1, float x2, float y2,
                                        float width, int colorStart, int colorEnd) {
        if (ctx == null) return;
        int steps = Math.max(1, Math.min(128, (int) Math.ceil(
                Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1)) / 4f)));
        for (int i = 0; i < steps; i++) {
            float t0 = i / (float) steps, t1 = (i + 1) / (float) steps;
            drawLine(ctx, lerp(x1, x2, t0), lerp(y1, y2, t0),
                    lerp(x1, x2, t1), lerp(y1, y2, t1), width,
                    lerpColor(colorStart, colorEnd, (t0 + t1) * 0.5f));
        }
    }

    public static void drawRoundedLine(GuiGraphicsExtractor ctx, float x1, float y1, float x2,
                                        float y2, float width, int color) {
        drawLine(ctx, x1, y1, x2, y2, width, color);
        drawCircle(ctx, x1, y1, width * 0.5f, color);
        drawCircle(ctx, x2, y2, width * 0.5f, color);
    }

    public static void drawShadow(GuiGraphicsExtractor ctx, float x, float y, float width,
                                  float height, float radius, float shadowSize, int shadowColor) {
        drawShadowOffset(ctx, x, y, width, height, radius, shadowSize, 0f, 0f, shadowColor);
    }

    public static void drawShadowOffset(GuiGraphicsExtractor ctx, float x, float y, float width,
                                        float height, float radius, float shadowSize,
                                        float offsetX, float offsetY, int shadowColor) {
        int layers = Math.max(1, Math.min(12, (int) Math.ceil(shadowSize)));
        int alpha = shadowColor >>> 24;
        int rgb = shadowColor & 0x00FFFFFF;
        for (int i = layers; i >= 1; i--) {
            float expand = shadowSize * i / layers;
            int a = Math.round(alpha * (1f - i / (float) (layers + 1)) * 0.42f);
            drawRoundedRect(ctx, x + offsetX - expand * 0.4f, y + offsetY - expand * 0.4f,
                    width + expand * 0.8f, height + expand * 0.8f,
                    radius + expand * 0.25f, (a << 24) | rgb);
        }
    }

    public static void drawColorPickerSquare(GuiGraphicsExtractor ctx, float x, float y,
                                              float width, float height, float radius,
                                              int hueColor, float opacity) {
        if (ctx == null) return;
        drawRoundedRect(ctx, x, y, width, height, radius, withAlpha(hueColor, opacity));
        drawGradientRect(ctx, x, y, width, height, withAlpha(0xFFFFFFFF, opacity * 0.9f),
                withAlpha(0xFF000000, opacity * 0.65f));
    }

    public static void drawRoundedCheckerboard(GuiGraphicsExtractor ctx, float x, float y,
                                               float width, float height, float radius,
                                               float cellSize, float opacity) {
        if (ctx == null || cellSize <= 0f) return;
        int c0 = withAlpha(0xFFB8B8B8, opacity);
        int c1 = withAlpha(0xFF777777, opacity);
        int cols = Math.max(1, Math.min(128, (int) Math.ceil(width / cellSize)));
        int rows = Math.max(1, Math.min(128, (int) Math.ceil(height / cellSize)));
        for (int row = 0; row < rows; row++) for (int col = 0; col < cols; col++) {
            fill(ctx, x + col * cellSize, y + row * cellSize,
                    Math.min(cellSize, width - col * cellSize),
                    Math.min(cellSize, height - row * cellSize),
                    ((row + col) & 1) == 0 ? c0 : c1);
        }
    }

    public static void drawTexture(GuiGraphicsExtractor ctx, Identifier texture,
                                   float x, float y, float width, float height) {
        if (ctx == null || texture == null) return;
        ctx.blit(texture, ix(x), iy(y), ir(x + width), ir(y + height), 0f, 1f, 0f, 1f);
    }

    public static void drawTexture(GuiGraphicsExtractor ctx, Identifier texture,
                                   float x, float y, float width, float height, float alpha) {
        drawTextureUV(ctx, texture, x, y, width, height, 0f, 0f, 1f, 1f,
                Math.max(1, ir(width)), Math.max(1, ir(height)), alpha);
    }

    public static void drawTextureTinted(GuiGraphicsExtractor ctx, Identifier texture,
                                         float x, float y, float width, float height, int color) {
        if (ctx == null || texture == null) return;
        ctx.blit(RenderPipelines.GUI_TEXTURED, texture, ix(x), iy(y), 0f, 0f,
                Math.max(1, ir(width)), Math.max(1, ir(height)),
                Math.max(1, ir(width)), Math.max(1, ir(height)), color);
    }

    public static void drawTextureUV(GuiGraphicsExtractor ctx, Identifier texture,
                                     float x, float y, float width, float height,
                                     float u, float v, float uWidth, float vHeight,
                                     int texWidth, int texHeight, float alpha) {
        if (ctx == null || texture == null) return;
        int tint = ((Math.max(0, Math.min(255, Math.round(alpha * 255f))) & 0xFF) << 24) | 0x00FFFFFF;
        ctx.blit(RenderPipelines.GUI_TEXTURED, texture, ix(x), iy(y), u, v,
                Math.max(1, ir(width)), Math.max(1, ir(height)),
                Math.max(1, ir(uWidth)), Math.max(1, ir(vHeight)),
                Math.max(1, texWidth), Math.max(1, texHeight), tint);
    }

    public static void enableScissor(float x, float y, float width, float height) {
        if (currentContext != null) currentContext.enableScissor(ix(x), iy(y), ir(x + width), ir(y + height));
    }

    public static void disableScissor() {
        if (currentContext != null) currentContext.disableScissor();
    }

    public static void drawMarqueeText(GuiGraphicsExtractor ctx, String text, float x, float y,
                                       float maxWidth, float clipHeight, float size, int color,
                                       FontWeight weight, float pixelsPerSecond) {
        if (ctx == null) return;
        float width = CustomFontRenderer.getTextWidth(text, size, weight);
        float offset = width <= maxWidth ? 0f :
                (System.currentTimeMillis() % 4000L) / 4000f * (width - maxWidth);
        CustomFontRenderer.drawTextWithFade(ctx, text, x - offset, y, size, color, weight,
                x, maxWidth, 0f, 0f);
    }

    public static void drawTextWithEdgeFade(GuiGraphicsExtractor ctx, String text, float drawX, float y,
                                            float clipX, float clipWidth, float fadeWidth,
                                            float size, int color, FontWeight weight) {
        if (ctx == null) return;
        CustomFontRenderer.drawTextWithFade(ctx, text, drawX, y, size, color, weight,
                clipX, clipWidth, fadeWidth, fadeWidth);
    }

    public static void drawAnimatedInputText(GuiGraphicsExtractor ctx, String text, float x, float y,
                                             float size, int color, FontWeight weight,
                                             int typedIndex, long typedStartMs) {
        if (ctx == null || text == null) return;
        CustomFontRenderer.drawText(ctx, text, x, y, size, color, weight);
    }

    public static void drawArc(GuiGraphicsExtractor ctx, float cx, float cy, float radius,
                               float lineWidth, int color, float progress) {
        drawArcInternal(ctx, cx, cy, radius, lineWidth, color, progress, EDGE_SMOOTHING);
    }

    public static void drawCrispArc(GuiGraphicsExtractor ctx, float cx, float cy, float radius,
                                    float lineWidth, int color, float progress) {
        drawArcInternal(ctx, cx, cy, radius, lineWidth, color, progress, 0f);
    }

    public static void drawCrispArcSegment(GuiGraphicsExtractor ctx, float cx, float cy,
                                           float radius, float lineWidth,
                                           float startDegrees, float sweepDegrees, int color) {
        int steps = Math.max(1, Math.min(180, (int) Math.ceil(Math.abs(sweepDegrees) / 4f)));
        for (int i = 0; i < steps; i++) {
            float a0 = startDegrees + sweepDegrees * i / steps;
            float a1 = startDegrees + sweepDegrees * (i + 1) / steps;
            float r0 = (float) Math.toRadians(a0), r1 = (float) Math.toRadians(a1);
            drawLine(ctx, cx + (float) Math.cos(r0) * radius, cy + (float) Math.sin(r0) * radius,
                    cx + (float) Math.cos(r1) * radius, cy + (float) Math.sin(r1) * radius,
                    lineWidth, color);
        }
    }

    private static void drawArcInternal(GuiGraphicsExtractor ctx, float cx, float cy,
                                        float radius, float lineWidth, int color,
                                        float progress, float smoothing) {
        drawCrispArcSegment(ctx, cx, cy, radius, lineWidth, -90f,
                360f * Math.max(0f, Math.min(1f, progress)), color);
    }

    public static int rgba(int r, int g, int b, int a) {
        return (clamp255(a) << 24) | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    public static int rgbaF(float r, float g, float b, float a) {
        return rgba(Math.round(r * 255f), Math.round(g * 255f),
                Math.round(b * 255f), Math.round(a * 255f));
    }

    public static int withAlpha(int rgb, float alpha) {
        return (Math.max(0, Math.min(255, Math.round(alpha * 255f))) << 24)
                | (rgb & 0x00FFFFFF);
    }

    public static int withAlphaInt(int color, int alpha) {
        return (clamp255(alpha) << 24) | (color & 0x00FFFFFF);
    }

    public static float getAlpha(int color) {
        return ((color >>> 24) & 0xFF) / 255f;
    }

    public static int lerpColor(int from, int to, float t) {
        t = clamp01(t);
        int a = Math.round(((from >>> 24) & 255) + (((to >>> 24) & 255) - ((from >>> 24) & 255)) * t);
        int r = Math.round(((from >>> 16) & 255) + (((to >>> 16) & 255) - ((from >>> 16) & 255)) * t);
        int g = Math.round(((from >>> 8) & 255) + (((to >>> 8) & 255) - ((from >>> 8) & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int darken(int color, float factor) {
        return lerpColor(color, 0xFF000000 | (color & 0x00FFFFFF), factor);
    }

    public static int lighten(int color, float factor) {
        return lerpColor(color, 0xFFFFFFFF, factor);
    }

    public static int invert(int color) {
        return (color & 0xFF000000) | (~color & 0x00FFFFFF);
    }

    public static int hsv(float h, float s, float v, float a) {
        int rgb = java.awt.Color.HSBtoRGB(h - (float) Math.floor(h), clamp01(s), clamp01(v));
        return ((clamp255(Math.round(a * 255f))) << 24) | (rgb & 0x00FFFFFF);
    }

    public static int rainbow(long time, float speed, float saturation, float brightness, int alpha) {
        float hue = (time % 1_000_000L) / 1_000_000f * speed;
        return hsv(hue, saturation, brightness, alpha / 255f);
    }

    public static int rainbowWave(long time, float speed, float offset,
                                  float saturation, float brightness, int alpha) {
        float hue = ((time % 1_000_000L) / 1_000_000f * speed + offset) % 1f;
        return hsv(hue, saturation, brightness, alpha / 255f);
    }

    public static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    public static double lerp(double from, double to, double t) {
        return from + (to - from) * t;
    }

    public static float animate(float current, float target, float speed, float delta) {
        float factor = 1f - (float) Math.pow(1f - clamp01(speed), Math.max(0f, delta));
        return lerp(current, target, factor);
    }

    public static float animate(float current, float target, float speed) {
        return animate(current, target, speed, getFrameDelta());
    }

    public static float easeInQuad(float t) { return t * t; }
    public static float easeOutQuad(float t) { return 1f - (1f - t) * (1f - t); }
    public static float easeInOutQuad(float t) {
        return t < 0.5f ? 2f * t * t : 1f - (float) Math.pow(-2 * t + 2, 2) / 2f;
    }
    public static float easeInCubic(float t) { return t * t * t; }
    public static float easeOutCubic(float t) { return 1f - (float) Math.pow(1 - t, 3); }
    public static float easeInOutCubic(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2 * t + 2, 3) / 2f;
    }
    public static float easeInQuart(float t) { return t * t * t * t; }
    public static float easeOutQuart(float t) { return 1f - (float) Math.pow(1 - t, 4); }
    public static float easeInQuint(float t) { return t * t * t * t * t; }
    public static float easeOutQuint(float t) { return 1f - (float) Math.pow(1 - t, 5); }
    public static float easeOutExpo(float t) { return t >= 1f ? 1f : 1f - (float) Math.pow(2, -10 * t); }
    public static float easeInExpo(float t) { return t <= 0f ? 0f : (float) Math.pow(2, 10 * t - 10); }
    public static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }
    public static float easeInBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        return c3 * t * t * t - c1 * t * t;
    }
    public static float easeInOutBack(float t) {
        float c1 = 1.70158f, c2 = c1 * 1.525f;
        return t < 0.5f ? (float) (Math.pow(2 * t, 2) * ((c2 + 1) * 2 * t - c2)) / 2f
                : (float) (Math.pow(2 * t - 2, 2) * ((c2 + 1) * (t * 2 - 2) + c2) + 2) / 2f;
    }
    public static float easeOutElastic(float t) {
        float c4 = (float) (2 * Math.PI / 3);
        return t == 0f || t == 1f ? t : (float) (Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75f) * c4) + 1);
    }
    public static float easeOutBounce(float t) {
        float n1 = 7.5625f, d1 = 2.75f;
        if (t < 1f / d1) return n1 * t * t;
        if (t < 2f / d1) { t -= 1.5f / d1; return n1 * t * t + 0.75f; }
        if (t < 2.5f / d1) { t -= 2.25f / d1; return n1 * t * t + 0.9375f; }
        t -= 2.625f / d1; return n1 * t * t + 0.984375f;
    }

    public static float squircleExponent() {
        return activeSquircleExponent;
    }

    public static float pushSquircleExponent(float exponent) {
        float previous = activeSquircleExponent;
        activeSquircleExponent = Math.max(2f, Math.min(8f, exponent));
        return previous;
    }

    public static void restoreSquircleExponent(float exponent) {
        activeSquircleExponent = Math.max(2f, Math.min(8f, exponent));
    }

    public static void drawSmoothFilledCircle(Matrix4f matrix, int colorARGB,
                                              double x, double y, double radius) {
        // World-space geometry is migrated separately to SubmitNodeCollector.
    }

    public static void drawSmoothArcOutline(Matrix4f matrix, int colorARGB,
                                            double x, double y, double radius,
                                            float lineWidth, float startAngleDegrees,
                                            float endAngleDegrees) {
        // World-space geometry is migrated separately to SubmitNodeCollector.
    }

    public static void drawRoundedRectCPU(Matrix4f matrix, float x, float y, float w, float h,
                                          float tl, float tr, float br, float bl,
                                          float r, float g, float b, float a) {
        // Legacy immediate-mode helper; no direct GPU submission in 26.3.
    }

    public static void drawRoundedTexture(Matrix4f matrix, Identifier texture,
                                          float x, float y, float w, float h,
                                          float radius, float alpha) {
        // Use the extraction-context overload for 2D GUI rendering.
    }

    public static void drawRoundedTextureUV(Matrix4f matrix, Identifier texture,
                                            float x, float y, float w, float h,
                                            float radius, float alpha,
                                            float u, float v, float uW, float vH,
                                            float texWidth, float texHeight) {
        // Use the extraction-context overload for 2D GUI rendering.
    }

    public static void drawRoundedTextureUVCPU(Matrix4f matrix, Identifier texture,
                                               float x, float y, float w, float h,
                                               float tl, float tr, float br, float bl,
                                               float u, float v, float uWidth, float vHeight,
                                               int texWidth, int texHeight, float alpha) {
        // Legacy immediate-mode helper.
    }

    public static void drawRoundedTextureShader(GuiGraphicsExtractor ctx, Identifier texture,
                                                float x, float y, float w, float h,
                                                float radius, float alpha,
                                                float u, float v, float uW, float vH,
                                                float texWidth, float texHeight) {
        drawTextureUV(ctx, texture, x, y, w, h, u, v, uW, vH,
                Math.round(texWidth), Math.round(texHeight), alpha);
    }

    public static void drawRoundedTextureShaderExact(GuiGraphicsExtractor ctx, Identifier texture,
                                                     float x, float y, float w, float h,
                                                     float radius, float alpha,
                                                     float u, float v, float uW, float vH,
                                                     float texWidth, float texHeight) {
        drawRoundedTextureShader(ctx, texture, x, y, w, h, radius, alpha,
                u, v, uW, vH, texWidth, texHeight);
    }

    public static void drawMenuPreviewShader(GuiGraphicsExtractor ctx, Identifier texture,
                                             float x, float y, float w, float h,
                                             float radius, float alpha, float shadeStrength,
                                             float u, float v, float uW, float vH,
                                             float texWidth, float texHeight) {
        drawRoundedTextureShader(ctx, texture, x, y, w, h, radius, alpha,
                u, v, uW, vH, texWidth, texHeight);
        if (shadeStrength > 0f) {
            fill(ctx, x, y, w, h, withAlpha(0xFF000000, shadeStrength * alpha));
        }
    }

    public static void drawRoundedOutlineCPU(Matrix4f matrix, float x, float y, float w, float h,
                                             float radius, float lineWidth,
                                             float r, float g, float b, float a) {
        // Legacy immediate-mode helper.
    }

    public static float squircleComponent(float value) {
        float p = Math.max(2f, Math.min(8f, activeSquircleExponent));
        float abs = Math.abs(value);
        return (float) Math.pow(abs, 2f / p) * Math.signum(value);
    }

    private static int clamp255(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private static float clampRadius(float radius, float max) {
        return Math.max(0f, Math.min(max, radius));
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
