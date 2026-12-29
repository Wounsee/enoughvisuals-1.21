package fun.enoughvisuals.utils.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Small GUI-only primitives implemented through Minecraft 26.3's deferred
 * GUI extractor. These intentionally avoid immediate OpenGL draws.
 */
public final class GuiRenderUtil26 {
    private GuiRenderUtil26() {
    }

    public static void drawCircle(GuiGraphicsExtractor graphics, float centerX, float centerY,
                                  float radius, int color) {
        if (graphics == null || radius <= 0.0f || (color >>> 24) == 0) return;

        int top = (int) Math.floor(centerY - radius);
        int bottom = (int) Math.ceil(centerY + radius);
        float radiusSquared = radius * radius;
        for (int y = top; y < bottom; y++) {
            float dy = y + 0.5f - centerY;
            float remaining = radiusSquared - dy * dy;
            if (remaining <= 0.0f) continue;
            float halfWidth = (float) Math.sqrt(remaining);
            int left = (int) Math.floor(centerX - halfWidth);
            int right = (int) Math.ceil(centerX + halfWidth);
            if (right > left) graphics.fill(left, y, right, y + 1, color);
        }
    }

    /**
     * Emits a ring sector as thin radial quads. Small angular slices keep the
     * curved edge smooth enough for a GUI wheel while remaining in the
     * deferred GUI render-state pipeline.
     */
    public static void drawRingSector(GuiGraphicsExtractor graphics, float centerX, float centerY,
                                      float innerRadius, float outerRadius,
                                      float startDegrees, float endDegrees, int color) {
        if (graphics == null || (color >>> 24) == 0 || outerRadius <= innerRadius
                || innerRadius < 0.0f || endDegrees <= startDegrees) return;

        float sweep = endDegrees - startDegrees;
        int slices = Math.max(1, (int) Math.ceil(sweep / 1.15f));
        float sliceDegrees = sweep / slices;
        float halfThickness = Math.max(0.75f,
                outerRadius * (float) Math.toRadians(sliceDegrees) * 0.56f);

        for (int i = 0; i < slices; i++) {
            float angle = (float) Math.toRadians(startDegrees + (i + 0.5f) * sliceDegrees);
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(centerX, centerY);
                graphics.pose().rotate(angle);
                graphics.fill(
                        (int) Math.floor(innerRadius),
                        (int) Math.floor(-halfThickness),
                        (int) Math.ceil(outerRadius),
                        (int) Math.ceil(halfThickness),
                        color
                );
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }
}
