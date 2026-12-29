package fun.enoughvisuals.utils.font;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import fun.enoughvisuals.systems.modules.modules.utils.NameProtect;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * MSDF/MTSDF text renderer adapted to Minecraft 26.3's deferred GUI pipeline.
 *
 * The old implementation submitted immediate OpenGL buffers. This version
 * records atlas quads through GuiGraphicsExtractor.blit(), so glyphs are
 * rendered together with the rest of the GUI by GuiRenderer.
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

    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/Font");
    private static final Map<FontWeight, MsdfAtlas> ATLASES = new EnumMap<>(FontWeight.class);
    private static final int EM_SUBPIXELS = 1024;

    private static boolean initialized;
    private static boolean failedInit;

    private CustomFontRenderer() {
    }

    private record Glyph(
            int unicode,
            float advance,
            boolean hasPlaneBounds,
            float left,
            float bottom,
            float right,
            float top,
            boolean hasAtlasBounds,
            float atlasLeft,
            float atlasBottom,
            float atlasRight,
            float atlasTop
    ) {
    }

    private static final class MsdfAtlas {
        final Identifier textureId;
        final RenderPipeline pipeline;
        final float distanceRange;
        final float ascender;
        final float lineHeight;
        final int width;
        final int height;
        final boolean iconAtlas;
        final Map<Integer, Glyph> glyphs;
        boolean pipelineBroken;

        MsdfAtlas(Identifier textureId, RenderPipeline pipeline, float distanceRange,
                  float ascender, float lineHeight, int width, int height,
                  boolean iconAtlas, Map<Integer, Glyph> glyphs) {
            this.textureId = textureId;
            this.pipeline = pipeline;
            this.distanceRange = distanceRange;
            this.ascender = ascender;
            this.lineHeight = lineHeight;
            this.width = width;
            this.height = height;
            this.iconAtlas = iconAtlas;
            this.glyphs = glyphs;
        }

        Glyph glyph(int codePoint) {
            return glyphs.get(codePoint);
        }

        Glyph glyphOrFallback(int codePoint) {
            Glyph glyph = glyphs.get(codePoint);
            if (glyph == null && !Character.isWhitespace(codePoint)) {
                glyph = glyphs.get((int) '?');
            }
            return glyph;
        }
    }

    public static synchronized void init() {
        if (initialized || failedInit) return;

        Map<FontWeight, MsdfAtlas> loaded = new EnumMap<>(FontWeight.class);
        try {
            for (FontWeight weight : FontWeight.values()) {
                MsdfAtlas atlas = loadAtlas(weight);
                if (atlas == null) {
                    throw new IllegalStateException("Missing MSDF atlas: " + weight.atlasName);
                }
                loaded.put(weight, atlas);
            }

            ATLASES.clear();
            ATLASES.putAll(loaded);
            initialized = true;
            LOGGER.info("Loaded {} MSDF/MTSDF atlases for the 26.3 GUI pipeline", ATLASES.size());
        } catch (Exception exception) {
            ATLASES.clear();
            failedInit = true;
            LOGGER.error("MSDF font initialization failed; vanilla text fallback will be used", exception);
        }
    }

    private static MsdfAtlas loadAtlas(FontWeight weight) {
        String basePath = "/assets/enough/fonts/msdf/" + weight.atlasName;
        try (InputStream input = CustomFontRenderer.class.getResourceAsStream(basePath + ".json")) {
            if (input == null) return null;

            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8)
            ).getAsJsonObject();
            JsonObject atlasObject = root.getAsJsonObject("atlas");
            JsonObject metrics = root.getAsJsonObject("metrics");
            if (atlasObject == null || metrics == null) return null;

            int atlasWidth = getInt(atlasObject, "width", 0);
            int atlasHeight = getInt(atlasObject, "height", 0);
            if (atlasWidth <= 0 || atlasHeight <= 0) return null;

            float distanceRange = getFloat(atlasObject, "distanceRange", 10.0f);
            float ascender = getFloat(metrics, "ascender", 0.8f);
            float lineHeight = getFloat(metrics, "lineHeight", 1.0f);
            boolean isMtsdf = "mtsdf".equalsIgnoreCase(getString(atlasObject, "type", "msdf"));
            boolean iconAtlas = isIconAtlas(weight);

            Map<Integer, Glyph> glyphs = new HashMap<>();
            JsonArray glyphArray = root.getAsJsonArray("glyphs");
            if (glyphArray != null) {
                for (JsonElement element : glyphArray) {
                    if (!element.isJsonObject()) continue;
                    JsonObject glyphObject = element.getAsJsonObject();
                    int unicode = getInt(glyphObject, "unicode", -1);
                    if (unicode < 0 || unicode > Character.MAX_CODE_POINT) continue;

                    float advance = getFloat(glyphObject, "advance", 0.0f);
                    boolean hasPlane = glyphObject.has("planeBounds")
                            && glyphObject.get("planeBounds").isJsonObject();
                    boolean hasAtlas = glyphObject.has("atlasBounds")
                            && glyphObject.get("atlasBounds").isJsonObject();

                    float left = 0.0f, bottom = 0.0f, right = 0.0f, top = 0.0f;
                    if (hasPlane) {
                        JsonObject plane = glyphObject.getAsJsonObject("planeBounds");
                        left = getFloat(plane, "left", 0.0f);
                        bottom = getFloat(plane, "bottom", 0.0f);
                        right = getFloat(plane, "right", 0.0f);
                        top = getFloat(plane, "top", 0.0f);
                    }

                    float atlasLeft = 0.0f, atlasBottom = 0.0f;
                    float atlasRight = 0.0f, atlasTop = 0.0f;
                    if (hasAtlas) {
                        JsonObject bounds = glyphObject.getAsJsonObject("atlasBounds");
                        atlasLeft = getFloat(bounds, "left", 0.0f);
                        atlasBottom = getFloat(bounds, "bottom", 0.0f);
                        atlasRight = getFloat(bounds, "right", 0.0f);
                        atlasTop = getFloat(bounds, "top", 0.0f);
                    }

                    glyphs.put(unicode, new Glyph(
                            unicode, advance, hasPlane, left, bottom, right, top,
                            hasAtlas, atlasLeft, atlasBottom, atlasRight, atlasTop
                    ));
                }
            }

            if (glyphs.isEmpty()) return null;

            Identifier textureId = Identifier.fromNamespaceAndPath("enough", "fonts/msdf/" + weight.atlasName + ".png");
            RenderPipeline pipeline = createPipeline(weight, distanceRange, isMtsdf, iconAtlas);
            return new MsdfAtlas(textureId, pipeline, distanceRange, ascender, lineHeight,
                    atlasWidth, atlasHeight, iconAtlas, glyphs);
        } catch (Exception exception) {
            LOGGER.error("Could not load MSDF atlas '{}'", weight.atlasName, exception);
            return null;
        }
    }

    private static RenderPipeline createPipeline(FontWeight weight, float distanceRange,
                                                   boolean mtsdf, boolean iconAtlas) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("enough", "pipeline/msdf_" + weight.atlasName))
                .withVertexShader(Identifier.fromNamespaceAndPath("enough", "core/enough_msdf"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("enough", "core/enough_msdf"))
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                // Glyphs are extracted as GUI blits and can be mirrored by callers;
                // disable face culling so the quad remains visible in either orientation.
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false);

        builder.withShaderDefine("PX_RANGE", Math.max(1, Math.round(distanceRange)));
        if (mtsdf) builder.withShaderDefine("IS_MTSDF");
        if (iconAtlas) builder.withShaderDefine("IS_ICON_ATLAS");
        return builder.build();
    }

    private static boolean isIconAtlas(FontWeight weight) {
        return weight == FontWeight.SOLAR_ICONS
                || weight == FontWeight.HUD_ICONS
                || weight == FontWeight.LOGO
                || weight == FontWeight.MENU
                || weight == FontWeight.CLICK_GUI;
    }

    private static int getInt(JsonObject object, String name, int fallback) {
        if (object == null || !object.has(name)) return fallback;
        try {
            return object.get(name).getAsInt();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static float getFloat(JsonObject object, String name, float fallback) {
        if (object == null || !object.has(name)) return fallback;
        try {
            return object.get(name).getAsFloat();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static String getString(JsonObject object, String name, String fallback) {
        if (object == null || !object.has(name)) return fallback;
        try {
            return object.get(name).getAsString();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static String prepare(String text) {
        if (text == null || text.isEmpty()) return "";
        return NameProtect.protect(ClientLanguage.localizeLiteral(text));
    }

    private static FontWeight safeWeight(FontWeight weight) {
        return weight == null ? FontWeight.REGULAR : weight;
    }

    private static MsdfAtlas getAtlas(FontWeight weight) {
        if (!initialized && !failedInit) init();
        if (!initialized) return null;

        FontWeight safe = safeWeight(weight);
        MsdfAtlas atlas = ATLASES.get(safe);
        return atlas != null ? atlas : ATLASES.get(FontWeight.REGULAR);
    }

    /**
     * Resolve/compile this atlas pipeline before recording glyph quads.
     * RenderSystem's 26.3 pipeline cache compiles custom pipelines on demand.
     * Doing this during extraction lets us fall back before the GUI frame is
     * submitted if a driver or shader compiler rejects the custom shader.
     */
    private static boolean ensurePipelineReady(MsdfAtlas atlas) {
        if (atlas.pipelineBroken) return false;
        try {
            RenderSystem.getCompiledPipeline(atlas.pipeline);
            return true;
        } catch (RuntimeException exception) {
            atlas.pipelineBroken = true;
            LOGGER.error("MSDF pipeline '{}' failed to compile; this atlas will use vanilla fallback",
                    atlas.pipeline.getLocation(), exception);
            return false;
        }
    }

    public static void drawText(GuiGraphicsExtractor ctx, String text, float x, float y,
                                float size, int color, FontWeight weight) {
        drawTextInternal(ctx, text, x, y, size, color, safeWeight(weight), false);
    }

    private static void drawTextInternal(GuiGraphicsExtractor ctx, String text, float x, float y,
                                         float size, int color, FontWeight weight, boolean shadow) {
        if (ctx == null || text == null || text.isEmpty() || size <= 0.0f || (color >>> 24) == 0) return;

        String value = prepare(text);
        if (value.isEmpty()) return;

        MsdfAtlas atlas = getAtlas(weight);
        if (atlas == null || !ensurePipelineReady(atlas)) {
            drawVanillaFallback(ctx, value, x, y, size, color, shadow);
            return;
        }

        ctx.pose().pushMatrix();
        try {
            ctx.pose().translate(x, y);
            ctx.pose().scale(size / EM_SUBPIXELS, size / EM_SUBPIXELS);

            float penX = 0.0f;
            float baseline = atlas.ascender;
            int previousCodePoint = -1;

            for (int index = 0; index < value.length();) {
                int codePoint = value.codePointAt(index);
                index += Character.charCount(codePoint);

                if (codePoint == '\n') {
                    penX = 0.0f;
                    baseline += atlas.lineHeight;
                    previousCodePoint = -1;
                    continue;
                }

                Glyph glyph = atlas.glyphOrFallback(codePoint);
                if (glyph == null) {
                    penX += missingGlyphAdvance(atlas, codePoint);
                    previousCodePoint = -1;
                    continue;
                }

                if (previousCodePoint >= 0) {
                    penX += atlasKerning(atlas, previousCodePoint, codePoint);
                }

                if (glyph.hasPlaneBounds && glyph.hasAtlasBounds
                        && glyph.right > glyph.left && glyph.top > glyph.bottom
                        && glyph.atlasRight > glyph.atlasLeft && glyph.atlasTop > glyph.atlasBottom) {
                    int destinationX = Math.round((penX + glyph.left) * EM_SUBPIXELS);
                    int destinationY = Math.round((baseline - glyph.top) * EM_SUBPIXELS);
                    int destinationWidth = Math.max(1,
                            Math.round((glyph.right - glyph.left) * EM_SUBPIXELS));
                    int destinationHeight = Math.max(1,
                            Math.round((glyph.top - glyph.bottom) * EM_SUBPIXELS));

                    int sourceX = Math.max(0, (int) Math.floor(glyph.atlasLeft));
                    int sourceY = Math.max(0, (int) Math.floor(atlas.height - glyph.atlasTop));
                    int sourceWidth = Math.max(1, (int) Math.ceil(glyph.atlasRight) - sourceX);
                    int sourceHeight = Math.max(1,
                            (int) Math.ceil(glyph.atlasTop) - (int) Math.floor(glyph.atlasBottom));

                    ctx.blit(atlas.pipeline, atlas.textureId,
                            destinationX, destinationY,
                            sourceX, sourceY,
                            destinationWidth, destinationHeight,
                            sourceWidth, sourceHeight,
                            atlas.width, atlas.height,
                            color);
                }

                penX += glyph.advance;
                previousCodePoint = codePoint;
            }
        } finally {
            ctx.pose().popMatrix();
        }
    }

    private static float atlasKerning(MsdfAtlas atlas, int first, int second) {
        // The shipped MSDF atlases currently contain an empty kerning table.
        // Keep this seam in place so kerning data can be re-enabled without
        // changing the draw path when updated font assets are supplied.
        return 0.0f;
    }

    private static float missingGlyphAdvance(MsdfAtlas atlas, int codePoint) {
        Glyph fallback = atlas.glyph(Character.isWhitespace(codePoint) ? ' ' : '?');
        float advance = fallback != null && fallback.advance > 0.0f
                ? fallback.advance
                : (Character.isWhitespace(codePoint) ? 0.28f : 0.5f);
        return codePoint == '\t' ? advance * 4.0f : advance;
    }

    private static void drawVanillaFallback(GuiGraphicsExtractor ctx, String text, float x, float y,
                                            float size, int color, boolean shadow) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.font == null) return;

        float scale = size / 9.0f;
        ctx.pose().pushMatrix();
        try {
            ctx.pose().translate(x, y);
            ctx.pose().scale(scale, scale);
            ctx.text(minecraft.font, text, 0, 0, color, shadow);
        } finally {
            ctx.pose().popMatrix();
        }
    }

    public static void drawWorldText(Matrix4f matrix, Vec3 origin, Vec3 right, Vec3 up, Vec3 normal,
                                     String text, double anchorU, double centerV, double size, double depth,
                                     int color, FontWeight weight, boolean centered) {
        // Spatial text requires a RenderPearl SubmitNodeCollector path. Do not
        // issue immediate GL work from the 26.3 GUI extraction stage.
    }

    public static void drawCurvedWorldText(Matrix4f matrix, Vec3 origin, Vec3 right, Vec3 up, Vec3 normal,
                                           double halfWidth, double curveAngle,
                                           String text, double anchorU, double centerV, double size, double depth,
                                           int color, FontWeight weight, boolean centered) {
        // Spatial text is intentionally kept separate from the 2D GUI path.
    }

    public static void drawCurvedWorldGlyph(Matrix4f matrix, Vec3 origin, Vec3 right, Vec3 up, Vec3 normal,
                                            double halfWidth, double curveAngle,
                                            String glyph, double centerU, double centerV, double size, double depth,
                                            int color, FontWeight weight) {
        // Spatial text is intentionally kept separate from the 2D GUI path.
    }

    public static void drawTextWithFade(GuiGraphicsExtractor ctx, String text, float x, float y,
                                        float size, int color, FontWeight weight,
                                        float clipX, float clipWidth, float leftFade, float rightFade) {
        if (ctx == null || clipWidth <= 0.0f) {
            drawText(ctx, text, x, y, size, color, weight);
            return;
        }

        ctx.enableScissor(Math.round(clipX), Math.round(y - 2.0f),
                Math.round(clipX + clipWidth), Math.round(y + size + 4.0f));
        try {
            // The clipping bounds are preserved in the 26.3 deferred pipeline.
            // Per-edge alpha gradients can be layered back in as a dedicated
            // render-state once the basic text path is stable.
            drawText(ctx, text, x, y, size, color, weight);
        } finally {
            ctx.disableScissor();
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
        drawTextInternal(ctx, text, x + Math.max(0.5f, size / 18.0f),
                y + Math.max(0.5f, size / 18.0f), size, 0x80000000, safeWeight(weight), false);
        drawText(ctx, text, x, y, size, color, weight);
    }

    public static void drawTextWithShadow(GuiGraphicsExtractor ctx, String text, float x, float y,
                                          float size, int color) {
        drawTextWithShadow(ctx, text, x, y, size, color, FontWeight.REGULAR);
    }

    public static float getTextWidth(String text, float size, FontWeight weight) {
        String value = prepare(text);
        if (value.isEmpty() || size <= 0.0f) return 0.0f;

        MsdfAtlas atlas = getAtlas(weight);
        if (atlas == null) {
            return Minecraft.getInstance().font.width(value) * (size / 9.0f);
        }

        float maxWidth = 0.0f;
        float lineWidth = 0.0f;
        int previousCodePoint = -1;
        for (int index = 0; index < value.length();) {
            int codePoint = value.codePointAt(index);
            index += Character.charCount(codePoint);

            if (codePoint == '\n') {
                maxWidth = Math.max(maxWidth, lineWidth);
                lineWidth = 0.0f;
                previousCodePoint = -1;
                continue;
            }

            Glyph glyph = atlas.glyphOrFallback(codePoint);
            if (glyph == null) {
                lineWidth += missingGlyphAdvance(atlas, codePoint);
                previousCodePoint = -1;
                continue;
            }

            if (previousCodePoint >= 0) {
                lineWidth += atlasKerning(atlas, previousCodePoint, codePoint);
            }
            lineWidth += glyph.advance;
            previousCodePoint = codePoint;
        }

        return Math.max(maxWidth, lineWidth) * size;
    }

    public static float getTextWidth(String text, float size) {
        return getTextWidth(text, size, FontWeight.REGULAR);
    }

    public static float getTextHeight(float size, FontWeight weight) {
        MsdfAtlas atlas = getAtlas(weight);
        return atlas == null ? size : atlas.lineHeight * size;
    }

    public static float getTextHeight(float size) {
        return getTextHeight(size, FontWeight.REGULAR);
    }

    public static String trimToWidth(String text, float maxWidth, float size, FontWeight weight) {
        String value = prepare(text);
        if (value.isEmpty() || maxWidth <= 0.0f) return "";
        if (getTextWidth(value, size, weight) <= maxWidth) return value;

        String suffix = "...";
        float suffixWidth = getTextWidth(suffix, size, weight);
        if (suffixWidth >= maxWidth) return "";

        String candidate = value;
        while (!candidate.isEmpty()
                && getTextWidth(candidate + suffix, size, weight) > maxWidth) {
            int end = candidate.offsetByCodePoints(candidate.length(), -1);
            candidate = candidate.substring(0, end);
        }
        return candidate + suffix;
    }

    public static String trimToWidth(String text, float maxWidth, float size) {
        return trimToWidth(text, maxWidth, size, FontWeight.REGULAR);
    }

    public static boolean isReady() {
        return initialized && ATLASES.size() == FontWeight.values().length;
    }

    public static boolean isMsdfReady() {
        return isReady();
    }

    public static synchronized void cleanup() {
        ATLASES.clear();
        initialized = false;
        failedInit = false;
    }
}
