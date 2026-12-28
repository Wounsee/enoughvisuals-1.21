package fun.enoughvisuals.utils.render.blur;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.mixins.accessors.ShaderProgramAccessor;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gl.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.render.*;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

public class GlassUtil {

    private static final Logger LOGGER = LoggerFactory.getLogger("blurnishiy");

    private static boolean initialized = false;
    private static boolean initFailed = false;

    private static ShaderProgram kawaseDownKey = null;
    private static ShaderProgram kawaseUpKey = null;

    private static ShaderProgram glassPanelKey = null;

    private static TextureTarget[] fboChain = null;

    private static int resultTexture = 0;
    private static boolean frameReady = false;

    public static float BLUR_OFFSET = 1.0f;
    public static int CHAIN_LENGTH = 2;

    private static int lastWidth = 0;
    private static int lastHeight = 0;
    private static int lastChainLength = 0;
    private static void init() {
        if (initialized || initFailed) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.getShaderManager() == null) return;

        try {
            kawaseDownKey = new ShaderProgram(
                    ResourceLocation.fromNamespaceAndPath("enough", "core/blur/kawase_down"),
                    DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
            kawaseUpKey = new ShaderProgram(
                    ResourceLocation.fromNamespaceAndPath("enough", "core/blur/kawase_up"),
                    DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
            glassPanelKey = new ShaderProgram(
                    ResourceLocation.fromNamespaceAndPath("enough", "core/blur/glass_panel"),
                    DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);

            ShaderManager loader = mc.getShaderManager();
            CompiledShaderProgram down = loader.getProgramForLoading(kawaseDownKey);
            CompiledShaderProgram up = loader.getProgramForLoading(kawaseUpKey);
            CompiledShaderProgram panel = loader.getProgramForLoading(glassPanelKey);

            if (down == null || up == null) {
                LOGGER.error("blur shaders null! down={}, up={}", down, up);
                initFailed = true;
                return;
            }

            if (panel == null) {
                LOGGER.warn("shader panel not found");
            }

            initialized = true;
        } catch (Exception e) {
            LOGGER.error("failed to init blur", e);
            initFailed = true;
        }
    }

    public static boolean isReady() {
        return initialized && frameReady;
    }

    public static int getResultTexture() {
        return resultTexture;
    }

    public static void skipFrame() {
        frameReady = false;
    }

    public static void beginFrame() {
        if (CustomTheme.blurDisabled() || BLUR_OFFSET <= 0.01f) {
            frameReady = false;
            cleanup();
            return;
        }

        if (!initialized) init();
        if (!initialized) return;

        try {
            Minecraft mc = Minecraft.getInstance();
            RenderTarget mainFbo = mc.getMainRenderTarget();
            if (mainFbo == null) return;

            int w = mainFbo.width;
            int h = mainFbo.height;
            if (w <= 0 || h <= 0) return;

            int screenTex = mainFbo.getColorTextureId();
            if (screenTex <= 0) {
                frameReady = false;
                return;
            }

            ensureFBOs(w, h);

            boolean wasDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);

            RenderSystem.disableDepthTest();
            RenderSystem.disableBlend();

            int sourceTexture = screenTex;
            int sourceWidth = w;
            int sourceHeight = h;
            int scaledWidth = mc.getWindow().getGuiScaledWidth();
            int scaledHeight = mc.getWindow().getGuiScaledHeight();
            int passes = Math.max(1, CHAIN_LENGTH);
            for (int i = 0; i < passes; i++) {
                fboChain[0].bindWrite(true);
                CompiledShaderProgram horizontal = RenderSystem.setShader(kawaseDownKey);
                if (horizontal == null) {
                    restoreState(mainFbo, wasDepthTest, wasBlend);
                    return;
                }
                setUniform2f(horizontal, "Resolution", 1.0f / sourceWidth, 1.0f / sourceHeight);
                if (i == 0) setUniform1f(horizontal, "Offset", BLUR_OFFSET);
                RenderSystem.setShaderTexture(0, sourceTexture);
                drawFullscreenQuad(scaledWidth, scaledHeight);

                fboChain[1].bindWrite(true);
                CompiledShaderProgram vertical = RenderSystem.setShader(kawaseUpKey);
                if (vertical == null) {
                    restoreState(mainFbo, wasDepthTest, wasBlend);
                    return;
                }
                if (i == 0) {
                    setUniform2f(vertical, "Resolution", 1.0f / fboChain[0].width, 1.0f / fboChain[0].height);
                    setUniform1f(vertical, "Offset", BLUR_OFFSET);
                }
                RenderSystem.setShaderTexture(0, fboChain[0].getColorTextureId());
                drawFullscreenQuad(scaledWidth, scaledHeight);

                sourceTexture = fboChain[1].getColorTextureId();
                sourceWidth = fboChain[1].width;
                sourceHeight = fboChain[1].height;
            }

            resultTexture = fboChain[1].getColorTextureId();
            frameReady = true;

            restoreState(mainFbo, wasDepthTest, wasBlend);
        } catch (Exception e) {
            LOGGER.error("beginFrame() failed", e);
            frameReady = false;
            initFailed = true;
            initialized = false;
            cleanup();
        }
    }

    private static void restoreState(RenderTarget mainFbo,
                                     boolean depthTest, boolean blend) {
        mainFbo.bindWrite(true);
        if (depthTest) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        if (blend) RenderSystem.enableBlend();
        else RenderSystem.disableBlend();
    }

    public static void drawBlurPanel(GuiGraphics ctx, float x, float y, float w, float h, float radius) {
        drawBlurPanel(ctx, x, y, w, h, radius, 1f);
    }

    public static void drawBlurPanel(GuiGraphics ctx, float x, float y, float w, float h,
                                     float radius, float blurAlpha) {
        drawGlassPanel(ctx, x, y, w, h, radius, 0x000000, 0f, blurAlpha);
    }

    public static void drawScreenBackgroundBlur(GuiGraphics ctx, float width, float height) {
        if (width <= 0f || height <= 0f) return;

        float blurOffset = screenBackgroundBlurLevel();
        boolean blurEnabled = !CustomTheme.blurDisabled() && blurOffset > 0.01f;
        BLUR_OFFSET = blurOffset;

        if (blurEnabled) {
            beginFrame();
        } else {
            skipFrame();
        }

        float tintAlpha = 0.12f * CustomTheme.clickGuiOpacity();
        drawGlassPanel(ctx, 0f, 0f, width, height, 0f,
                0x000000, tintAlpha, blurEnabled ? 1f : 0f);
    }

    private static float screenBackgroundBlurLevel() {
        CustomTheme theme = ModuleManager.getInstance().get(CustomTheme.class);
        if (theme == null || !theme.isEnabled()) {
            return 1.25f;
        }
        return CustomTheme.clickGuiBlurLevel();
    }

    public static void drawGlassPanel(GuiGraphics ctx, float x, float y, float w, float h,
                                      float radius, int tintColor, float tintAlpha) {
        drawGlassPanel(ctx, x, y, w, h, radius, tintColor, tintAlpha, 1f);
    }

    public static void drawGlassPanel(GuiGraphics ctx, float x, float y, float w, float h,
                                      float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float blur = Math.max(0f, Math.min(1f, blurAlpha));
        if (blur <= 0.001f && tintAlpha <= 0.001f) return;

        if (CustomTheme.blurDisabled()) {
            drawStaticPanel(ctx, x, y, w, h, radius, tintColor, tintAlpha, blur);
            return;
        }

        if (!frameReady || resultTexture == 0) {
            drawFallbackPanel(ctx, x, y, w, h, radius, tintColor, tintAlpha, blur);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        float guiScale = (float) mc.getWindow().getGuiScale();

        float texW = lastWidth;
        float texH = lastHeight;

        Matrix4f mat = ctx.pose().last().pose();
        float x1 = x + w;
        float y1 = y + h;
        float p0x = mat.m00() * x + mat.m10() * y + mat.m30();
        float p0y = mat.m01() * x + mat.m11() * y + mat.m31();
        float p1x = mat.m00() * x1 + mat.m10() * y + mat.m30();
        float p1y = mat.m01() * x1 + mat.m11() * y + mat.m31();
        float p2x = mat.m00() * x1 + mat.m10() * y1 + mat.m30();
        float p2y = mat.m01() * x1 + mat.m11() * y1 + mat.m31();
        float p3x = mat.m00() * x + mat.m10() * y1 + mat.m30();
        float p3y = mat.m01() * x + mat.m11() * y1 + mat.m31();
        float minX = Math.min(Math.min(p0x, p1x), Math.min(p2x, p3x));
        float minY = Math.min(Math.min(p0y, p1y), Math.min(p2y, p3y));
        float maxX = Math.max(Math.max(p0x, p1x), Math.max(p2x, p3x));
        float maxY = Math.max(Math.max(p0y, p1y), Math.max(p2y, p3y));
        float px = minX * guiScale;
        float py = minY * guiScale;
        float pw = (maxX - minX) * guiScale;
        float ph = (maxY - minY) * guiScale;

        float u0 = px / texW;
        float u1 = (px + pw) / texW;
        float v0 = 1.0f - py / texH;
        float v1 = 1.0f - (py + ph) / texH;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        if (radius > 0.5f && glassPanelKey != null) {
            CompiledShaderProgram panelShader = RenderSystem.setShader(glassPanelKey);
            if (panelShader != null) {
                setUniform2f(panelShader, "PanelSize", w, h);
                setUniform1f(panelShader, "Radius", radius);
                setUniform1f(panelShader, "BlurAlpha", blur);
                setUniform1f(panelShader, "SquircleExponent", RenderUtil.squircleExponent());
                float cr = ((tintColor >> 16) & 0xFF) / 255f;
                float cg = ((tintColor >> 8) & 0xFF) / 255f;
                float cb = (tintColor & 0xFF) / 255f;
                setUniform4f(panelShader, "TintColor", cr, cg, cb, tintAlpha);

                RenderSystem.setShaderTexture(0, resultTexture);
                if (blur > 0.001f) {
                    drawPanelQuad(mat, x, y, w, h, u0, v0, u1, v1);
                }
                if (tintAlpha > 0.001f) {
                    RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius,
                            RenderUtil.withAlpha(tintColor, tintAlpha));
                }
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                return;
            }
        }

        if (radius > 0.5f) {
            StencilUtil.beginStencil();
            RenderUtil.drawRoundedMask(ctx, x, y, w, h, radius);
            StencilUtil.applyStencil();
            drawBlurQuad(mat, x, y, w, h, u0, v0, u1, v1);
            StencilUtil.endStencil();
            RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius,
                    RenderUtil.withAlpha(tintColor, tintAlpha));
        } else {
            drawBlurQuad(mat, x, y, w, h, u0, v0, u1, v1);
            drawTintQuad(mat, x, y, w, h, tintColor, tintAlpha);
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /**
     * Draws glass directly as annular-sector geometry.  This deliberately does not use a
     * rectangular quad plus stencil: the game framebuffer is not guaranteed to expose a
     * stencil attachment after the blur FBO pass, which used to leak the sector's bounding
     * square onto the screen.
     */
    public static void drawGlassRingSector(GuiGraphics ctx, float cx, float cy,
                                           float innerRadius, float outerRadius,
                                           float startAngle, float endAngle,
                                           int tintColor, float tintAlpha, float blurAlpha) {
        float blur = Math.max(0f, Math.min(1f, blurAlpha));
        float tint = Math.max(0f, Math.min(1f, tintAlpha));
        if (outerRadius <= innerRadius || endAngle <= startAngle || (blur <= 0.001f && tint <= 0.001f)) {
            return;
        }

        if (!CustomTheme.blurDisabled() && frameReady && resultTexture != 0 && blur > 0.001f) {
            Matrix4f matrix = ctx.pose().last().pose();
            int segments = Math.max(8, (int) Math.ceil((endAngle - startAngle) * outerRadius / 90f));
            Minecraft mc = Minecraft.getInstance();
            float guiScale = (float) mc.getWindow().getGuiScale();
            float uvScaleX = guiScale / Math.max(1f, lastWidth);
            float uvScaleY = guiScale / Math.max(1f, lastHeight);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
            RenderSystem.setShaderTexture(0, resultTexture);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

            BufferBuilder builder = Tesselator.getInstance().begin(
                    VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int i = 0; i <= segments; i++) {
                float angle = (float) Math.toRadians(startAngle + (endAngle - startAngle) * i / segments);
                float cos = (float) Math.cos(angle);
                float sin = (float) Math.sin(angle);
                addScreenSampledVertex(builder, matrix, cx + cos * innerRadius, cy + sin * innerRadius,
                        blur, uvScaleX, uvScaleY);
                addScreenSampledVertex(builder, matrix, cx + cos * outerRadius, cy + sin * outerRadius,
                        blur, uvScaleX, uvScaleY);
            }
            BufferUploader.drawWithShader(builder.buildOrThrow());
        }

        if (tint > 0.001f) {
            RenderUtil.drawRingSector(ctx, cx, cy, innerRadius, outerRadius,
                    startAngle, endAngle, RenderUtil.withAlpha(tintColor, tint));
        }
        restoreOverlayState();
    }

    /** Draws circular glass as circle geometry, never as a square clipped by stencil. */
    public static void drawGlassCircle(GuiGraphics ctx, float cx, float cy, float radius,
                                       int tintColor, float tintAlpha, float blurAlpha) {
        float blur = Math.max(0f, Math.min(1f, blurAlpha));
        float tint = Math.max(0f, Math.min(1f, tintAlpha));
        if (radius <= 0f || (blur <= 0.001f && tint <= 0.001f)) return;

        if (!CustomTheme.blurDisabled() && frameReady && resultTexture != 0 && blur > 0.001f) {
            Matrix4f matrix = ctx.pose().last().pose();
            int segments = Math.max(32, (int) Math.ceil(radius * 1.25f));
            Minecraft mc = Minecraft.getInstance();
            float guiScale = (float) mc.getWindow().getGuiScale();
            float uvScaleX = guiScale / Math.max(1f, lastWidth);
            float uvScaleY = guiScale / Math.max(1f, lastHeight);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
            RenderSystem.setShaderTexture(0, resultTexture);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

            BufferBuilder builder = Tesselator.getInstance().begin(
                    VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX_COLOR);
            addScreenSampledVertex(builder, matrix, cx, cy, blur, uvScaleX, uvScaleY);
            for (int i = 0; i <= segments; i++) {
                float angle = (float) (Math.PI * 2.0 * i / segments);
                addScreenSampledVertex(builder, matrix,
                        cx + (float) Math.cos(angle) * radius,
                        cy + (float) Math.sin(angle) * radius, blur, uvScaleX, uvScaleY);
            }
            BufferUploader.drawWithShader(builder.buildOrThrow());
        }

        if (tint > 0.001f) {
            RenderUtil.drawCrispCircle(ctx, cx, cy, radius, RenderUtil.withAlpha(tintColor, tint));
        }
        restoreOverlayState();
    }

    private static void addScreenSampledVertex(BufferBuilder builder, Matrix4f matrix,
                                                float x, float y, float alpha,
                                                float uvScaleX, float uvScaleY) {
        float screenX = matrix.m00() * x + matrix.m10() * y + matrix.m30();
        float screenY = matrix.m01() * x + matrix.m11() * y + matrix.m31();
        float u = screenX * uvScaleX;
        float v = 1f - screenY * uvScaleY;
        builder.addVertex(matrix, x, y, 0f).setUv(u, v).setColor(1f, 1f, 1f, alpha);
    }

    private static void restoreOverlayState() {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static void drawFallbackPanel(GuiGraphics ctx, float x, float y, float w, float h,
                                          float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float adjustedAlpha = Math.min(1f, (tintAlpha + 0.15f) * blurAlpha);
        if (adjustedAlpha <= 0.001f) return;
        try {
            int color = RenderUtil.withAlpha(tintColor, adjustedAlpha);
            RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, color);
        } catch (Exception e) {
            int a = (int) (adjustedAlpha * 255);
            int r = (tintColor >> 16) & 0xFF;
            int g = (tintColor >> 8) & 0xFF;
            int b = tintColor & 0xFF;
            ctx.fill((int) x, (int) y, (int) (x + w), (int) (y + h),
                    (a << 24) | (r << 16) | (g << 8) | b);
        }
    }

    private static void drawStaticPanel(GuiGraphics ctx, float x, float y, float w, float h,
                                        float radius, int tintColor, float tintAlpha, float blurAlpha) {
        float alpha = tintAlpha > 0.001f ? tintAlpha : Math.min(0.18f, blurAlpha * 0.14f);
        if (alpha <= 0.001f) return;
        RenderUtil.drawRoundedRect(ctx, x, y, w, h, radius, RenderUtil.withAlpha(tintColor, alpha));
    }

    private static void drawPanelQuad(Matrix4f mat, float x, float y, float w, float h,
                                      float u0, float v0, float u1, float v1) {
        BufferBuilder builder = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        // Кодируем LocalCoord (X, Y) от 0.0f до 1.0f в RG каналы цвета
        int c00 = packLocalCoord(0f, 0f); // Левый верхний
        int c01 = packLocalCoord(0f, 1f); // Левый нижний
        int c11 = packLocalCoord(1f, 1f); // Правый нижний
        int c10 = packLocalCoord(1f, 0f); // Правый верхний

        builder.addVertex(mat, x, y, 0)        .setUv(u0, v0).setColor(c00);
        builder.addVertex(mat, x, y + h, 0)    .setUv(u0, v1).setColor(c01);
        builder.addVertex(mat, x + w, y + h, 0).setUv(u1, v1).setColor(c11);
        builder.addVertex(mat, x + w, y, 0)    .setUv(u1, v0).setColor(c10);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static int packLocalCoord(float lx, float ly) {
        int r = (int) (lx * 255f);
        int g = (int) (ly * 255f);
        return 0xFF000000 | (r << 16) | (g << 8) | 0xFF;
    }

    private static void drawBlurQuad(Matrix4f mat, float x, float y, float w, float h,
                                     float u0, float v0, float u1, float v1) {
        RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, resultTexture);

        BufferBuilder builder = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        builder.addVertex(mat, x, y, 0)        .setUv(u0, v0).setColor(0xFFFFFFFF);
        builder.addVertex(mat, x, y + h, 0)    .setUv(u0, v1).setColor(0xFFFFFFFF);
        builder.addVertex(mat, x + w, y + h, 0).setUv(u1, v1).setColor(0xFFFFFFFF);
        builder.addVertex(mat, x + w, y, 0)    .setUv(u1, v0).setColor(0xFFFFFFFF);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static void drawTintQuad(Matrix4f mat, float x, float y, float w, float h,
                                     int tintColor, float tintAlpha) {
        if (tintAlpha <= 0.001f) return;
        float cr = ((tintColor >> 16) & 0xFF) / 255f;
        float cg = ((tintColor >> 8) & 0xFF) / 255f;
        float cb = (tintColor & 0xFF) / 255f;

        RenderSystem.setShader(CoreShaders.POSITION_COLOR);
        BufferBuilder tint = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        tint.addVertex(mat, x, y, 0)        .setColor(cr, cg, cb, tintAlpha);
        tint.addVertex(mat, x, y + h, 0)    .setColor(cr, cg, cb, tintAlpha);
        tint.addVertex(mat, x + w, y + h, 0).setColor(cr, cg, cb, tintAlpha);
        tint.addVertex(mat, x + w, y, 0)    .setColor(cr, cg, cb, tintAlpha);
        BufferUploader.drawWithShader(tint.buildOrThrow());
    }

    private static void drawFullscreenQuad(int sw, int sh) {
        BufferBuilder builder = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        builder.addVertex(0, 0, 0)     .setUv(0.0f, 1.0f).setColor(0xFFFFFFFF);
        builder.addVertex(0, sh, 0)    .setUv(0.0f, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(sw, sh, 0)   .setUv(1.0f, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(sw, 0, 0)    .setUv(1.0f, 1.0f).setColor(0xFFFFFFFF);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static Uniform uniform(CompiledShaderProgram prog, String name) {
        if (prog == null) return null;
        Uniform uniform = null;
        try {
            Map<String, Uniform> map = ((ShaderProgramAccessor) prog).getUniformsByName();
            if (map != null) uniform = map.get(name);
        } catch (Exception ignored) {}
        if (uniform == null) {
            try {
                uniform = prog.getUniform(name);
            } catch (Exception ignored) {}
        }
        return uniform;
    }

    private static void setUniform1f(CompiledShaderProgram program, String name, float value) {
        Uniform uniform = uniform(program, name);
        if (uniform != null) uniform.set(value);
    }

    private static void setUniform2f(CompiledShaderProgram program, String name, float x, float y) {
        Uniform uniform = uniform(program, name);
        if (uniform != null) uniform.set(x, y);
    }

    private static void setUniform4f(CompiledShaderProgram program, String name,
                                     float x, float y, float z, float w) {
        Uniform uniform = uniform(program, name);
        if (uniform != null) uniform.setMat2x2(x, y, z, w);
    }

    private static void ensureFBOs(int w, int h) {
        if (lastWidth == w && lastHeight == h
                && lastChainLength == CHAIN_LENGTH && fboChain != null) return;

        cleanup();
        lastWidth = w;
        lastHeight = h;
        lastChainLength = CHAIN_LENGTH;

        fboChain = new TextureTarget[2];
        int fbW = Math.max(1, w / 2);
        int fbH = Math.max(1, h / 2);
        for (int i = 0; i < fboChain.length; i++) {
            fboChain[i] = new TextureTarget(fbW, fbH, false);
            fboChain[i].setFilterMode(GL11.GL_LINEAR);
        }
    }

    public static void cleanup() {
        if (fboChain != null) {
            for (TextureTarget fbo : fboChain) {
                if (fbo != null) fbo.destroyBuffers();
            }
            fboChain = null;
        }
        resultTexture = 0;
        frameReady = false;
        lastWidth = 0;
        lastHeight = 0;
        lastChainLength = 0;
    }
}
