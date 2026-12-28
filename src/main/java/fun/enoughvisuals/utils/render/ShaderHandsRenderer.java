package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.mixins.accessors.FramebufferAccessor;
import fun.enoughvisuals.mixins.accessors.ShaderProgramAccessor;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.ShaderHands;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;

public final class ShaderHandsRenderer {

    private static final boolean FRAMEBUFFER_PASS_ENABLED = true;

    private static final ShaderProgram HAND_SHADER = new ShaderProgram(
            ResourceLocation.fromNamespaceAndPath("enough", "core/hand_blur"),
            DefaultVertexFormat.POSITION_COLOR,
            ShaderDefines.EMPTY
    );
    private static final ShaderProgram GLASS_BLUR_SHADER = new ShaderProgram(
            ResourceLocation.fromNamespaceAndPath("enough", "core/hand_glass_blur"),
            DefaultVertexFormat.POSITION_COLOR,
            ShaderDefines.EMPTY
    );

    private static TextureTarget beforeHands;
    private static TextureTarget afterHands;
    private static TextureTarget glassBlurHorizontal;
    private static TextureTarget glassBlurVertical;
    private static int width;
    private static int height;
    private static boolean beforeCaptured;
    private static boolean afterCaptured;
    private static long lastGlassBlurMs;
    private static float lastGlassBlurRadius = -1.0f;
    private static int cachedGlassBlurTexture;
    private static final long GLASS_BLUR_INTERVAL_MS = 16L;

    private ShaderHandsRenderer() {
    }

    public static void beginHudFrame() {
        beforeCaptured = false;
        afterCaptured = false;
    }

    public static void captureBeforeHands() {
        if (!FRAMEBUFFER_PASS_ENABLED) {
            return;
        }

        if (!handEffectsActive() || beforeCaptured || !isFirstPersonReady()) {
            return;
        }

        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (prepare(main)) {
            copyFramebuffer(main, beforeHands);
            beforeCaptured = true;
        }
    }

    public static void captureAfterHands() {
        if (!FRAMEBUFFER_PASS_ENABLED) {
            return;
        }

        if (!handEffectsActive() || !beforeCaptured || !isFirstPersonReady()) {
            return;
        }

        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (prepare(main)) {
            copyFramebuffer(main, afterHands);
            afterCaptured = true;
        }
    }

    public static void render(GuiGraphics context) {
        Minecraft mc = Minecraft.getInstance();
        renderInternal(context.pose().last().pose(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    public static void renderDirect() {
        if (!FRAMEBUFFER_PASS_ENABLED) {
            reset();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Matrix4f matrix = new Matrix4f().ortho(0.0f, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), 0.0f, 1000.0f, 3000.0f);
        renderInternal(matrix, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    private static void renderInternal(Matrix4f matrix, int screenWidth, int screenHeight) {
        ShaderHands module = ShaderHands.active();
        if (module == null || !beforeCaptured || !afterCaptured || beforeHands == null || afterHands == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (!isFirstPersonReady()) {
            return;
        }

        if (module != null) {
            renderShaderHands(matrix, screenWidth, screenHeight, module);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        mc.getMainRenderTarget().bindWrite(true);
        beginHudFrame();
    }

    private static void renderShaderHands(Matrix4f matrix, int screenWidth, int screenHeight, ShaderHands module) {
        int blurredBackground = module.isGlassMode()
                ? renderGlassBackgroundBlur(matrix, screenWidth, screenHeight, module.glassBlur.get().floatValue())
                : beforeHands.getColorTextureId();

        CompiledShaderProgram shader = RenderSystem.setShader(HAND_SHADER);
        if (shader == null) {
            return;
        }

        int color = module.color.get();
        float a = 1.0f;
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        int glassColor = module.glassColor.get();
        float glassR = ((glassColor >> 16) & 0xFF) / 255.0f;
        float glassG = ((glassColor >> 8) & 0xFF) / 255.0f;
        float glassB = (glassColor & 0xFF) / 255.0f;
        float glassA = Math.min(0.65f, ((glassColor >> 24) & 0xFF) / 255.0f);
        float glowStrength = Math.min(1.0f, Math.max(0.0f, module.glowStrength.get().floatValue()));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderTexture(0, afterHands.getColorTextureId());
        RenderSystem.setShaderTexture(1, blurredBackground);
        RenderSystem.setShaderTexture(2, beforeHands.getColorTextureId());

        setUniform(shader, "BlurRadius", ShaderHands.RADIUS);
        setUniform(shader, "Threshold", ShaderHands.THRESHOLD);
        setUniform(shader, "TintColor", r, g, b, a);
        setUniform(shader, "GlassColor", glassR, glassG, glassB, glassA);
        setUniform(shader, "Mode", module.modeIndex());
        setUniform(shader, "GlassBlur", module.glassBlur.get().floatValue());
        setUniform(shader, "GlassZoom", module.glassZoom.get().floatValue());
        setUniform(shader, "GlowStrength", glowStrength);
        setUniform(shader, "UseItemColor", module.itemColor.get() ? 1 : 0);
        setUniform(shader, "Time", (System.currentTimeMillis() % 100_000L) / 1000.0f);
        setUniform(shader, "WebOpacity", module.webOpacity.get().floatValue());
        setUniform(shader, "WebGlow", module.webGlow.get().floatValue());

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        builder.addVertex(matrix, 0.0f, screenHeight, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(matrix, screenWidth, 0.0f, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(matrix, screenWidth, screenHeight, 0.0f).setColor(0xFFFFFFFF);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static int renderGlassBackgroundBlur(Matrix4f matrix, int screenWidth, int screenHeight, float radius) {
        if (CustomTheme.blurDisabled() || radius < 0.01f || glassBlurHorizontal == null || glassBlurVertical == null) {
            return beforeHands.getColorTextureId();
        }

        long now = System.currentTimeMillis();
        if (cachedGlassBlurTexture != 0
                && Math.abs(lastGlassBlurRadius - radius) < 0.01f
                && now - lastGlassBlurMs < GLASS_BLUR_INTERVAL_MS) {
            return cachedGlassBlurTexture;
        }

        CompiledShaderProgram shader = RenderSystem.setShader(GLASS_BLUR_SHADER);
        if (shader == null) {
            return beforeHands.getColorTextureId();
        }

        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);

        glassBlurHorizontal.bindWrite(true);
        setUniform(shader, "TexelSize", 1.0f / beforeHands.width, 1.0f / beforeHands.height);
        setUniform(shader, "Direction", 1.0f, 0.0f);
        setUniform(shader, "Radius", radius);
        RenderSystem.setShaderTexture(0, beforeHands.getColorTextureId());
        drawFullscreenQuad(matrix, screenWidth, screenHeight);

        glassBlurVertical.bindWrite(true);
        shader = RenderSystem.setShader(GLASS_BLUR_SHADER);
        if (shader == null) {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            return beforeHands.getColorTextureId();
        }
        setUniform(shader, "TexelSize", 1.0f / glassBlurHorizontal.width, 1.0f / glassBlurHorizontal.height);
        setUniform(shader, "Direction", 0.0f, 1.0f);
        setUniform(shader, "Radius", radius * 0.5f);
        RenderSystem.setShaderTexture(0, glassBlurHorizontal.getColorTextureId());
        drawFullscreenQuad(matrix, screenWidth, screenHeight);

        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        cachedGlassBlurTexture = glassBlurVertical.getColorTextureId();
        lastGlassBlurRadius = radius;
        lastGlassBlurMs = now;
        return cachedGlassBlurTexture;
    }

    private static void drawFullscreenQuad(Matrix4f matrix, int screenWidth, int screenHeight) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        builder.addVertex(matrix, 0.0f, screenHeight, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(matrix, 0.0f, 0.0f, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(matrix, screenWidth, 0.0f, 0.0f).setColor(0xFFFFFFFF);
        builder.addVertex(matrix, screenWidth, screenHeight, 0.0f).setColor(0xFFFFFFFF);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    public static void reset() {
        if (beforeHands != null) {
            beforeHands.destroyBuffers();
            beforeHands = null;
        }
        if (afterHands != null) {
            afterHands.destroyBuffers();
            afterHands = null;
        }
        if (glassBlurHorizontal != null) {
            glassBlurHorizontal.destroyBuffers();
            glassBlurHorizontal = null;
        }
        if (glassBlurVertical != null) {
            glassBlurVertical.destroyBuffers();
            glassBlurVertical = null;
        }
        width = 0;
        height = 0;
        beforeCaptured = false;
        afterCaptured = false;
        lastGlassBlurMs = 0L;
        lastGlassBlurRadius = -1.0f;
        cachedGlassBlurTexture = 0;
    }

    private static boolean handEffectsActive() {
        return ShaderHands.active() != null;
    }

    private static boolean isFirstPersonReady() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null
                && mc.level != null
                && mc.getMainRenderTarget() != null
                && mc.options.getCameraType() == CameraType.FIRST_PERSON;
    }

    private static boolean prepare(RenderTarget main) {
        if (main == null || main.width <= 0 || main.height <= 0) {
            return false;
        }

        if (beforeHands != null && afterHands != null && glassBlurHorizontal != null && glassBlurVertical != null
                && width == main.width && height == main.height) {
            return true;
        }

        reset();
        width = main.width;
        height = main.height;
        beforeHands = new TextureTarget(width, height, false);
        afterHands = new TextureTarget(width, height, false);
        glassBlurHorizontal = new TextureTarget(width, height, false);
        glassBlurVertical = new TextureTarget(width, height, false);
        beforeHands.setFilterMode(GL11.GL_LINEAR);
        afterHands.setFilterMode(GL11.GL_LINEAR);
        glassBlurHorizontal.setFilterMode(GL11.GL_LINEAR);
        glassBlurVertical.setFilterMode(GL11.GL_LINEAR);
        return true;
    }

    private static void copyFramebuffer(RenderTarget from, RenderTarget to) {
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, ((FramebufferAccessor) from).getFbo());
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, ((FramebufferAccessor) to).getFbo());
        GL30.glBlitFramebuffer(
                0, 0, from.width, from.height,
                0, 0, to.width, to.height,
                GL11.GL_COLOR_BUFFER_BIT,
                GL11.GL_NEAREST
        );

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        from.bindWrite(true);
    }

    private static void setUniform(CompiledShaderProgram shader, String name, float... values) {
        Uniform uniform = getUniform(shader, name);
        if (uniform == null) return;

        switch (values.length) {
            case 1 -> uniform.set(values[0]);
            case 2 -> uniform.set(values[0], values[1]);
            case 3 -> uniform.set(values[0], values[1], values[2]);
            case 4 -> uniform.setMat2x2(values[0], values[1], values[2], values[3]);
        }
    }

    private static void setUniform(CompiledShaderProgram shader, String name, int value) {
        Uniform uniform = getUniform(shader, name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private static Uniform getUniform(CompiledShaderProgram shader, String name) {
        try {
            Map<String, Uniform> map = ((ShaderProgramAccessor) shader).getUniformsByName();
            if (map != null && map.containsKey(name)) {
                return map.get(name);
            }
        } catch (Exception ignored) {
        }
        return shader.getUniform(name);
    }
}
