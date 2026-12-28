package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;

/**
 * Glow and smoke passes of the Shader Player module, ported from RivalVisuals.
 *
 * <p>Input is the entity mask captured by {@link ShaderEspRenderer} (color and
 * depth of the target models only). Glow is a three-level dual-Kawase blur of
 * that mask composited around the silhouette; smoke is a half-resolution
 * feedback trail that drifts upward from the silhouette edge.
 */
public final class ShaderPlayerRenderer {
    private static final String ROOT = "/assets/enough/shaders/shader_player/";
    private static final int LEVELS = 3;

    private static RawShaderProgram blurDown;
    private static RawShaderProgram blurUp;
    private static RawShaderProgram composite;
    private static RawShaderProgram smoke;
    private static boolean broken;

    private static TextureTarget sceneDepth;
    private static final TextureTarget[] levels = new TextureTarget[LEVELS];
    private static TextureTarget smokeTrail;
    private static TextureTarget smokeScratch;
    private static boolean smokeFresh = true;

    private ShaderPlayerRenderer() {
    }

    public record Settings(boolean glow, boolean smoke, boolean thinOutline, float glowStrength,
                           float intensity, float speed, int primary, int secondary, boolean gradient,
                           float alpha) {
    }

    /** Draws the effects onto {@code target}; the caller restores GL state afterwards. */
    public static void render(TextureTarget mask, RenderTarget target, Settings settings) {
        if (broken || mask == null || target == null) return;
        try {
            ensurePrograms();
        } catch (RuntimeException error) {
            broken = true;
            org.slf4j.LoggerFactory.getLogger("EnoughVisuals/ShaderPlayer").error("Shader Player disabled", error);
            return;
        }

        float time = (System.currentTimeMillis() % 120_000L) / 1000.0F;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        if (settings.smoke()) {
            renderSmoke(mask, target, settings, time * settings.speed());
        } else {
            smokeFresh = true;
        }

        if (settings.glow() || settings.thinOutline()) {
            ensureSceneDepth(target);
            sceneDepth.copyDepthFrom(target);
            TextureTarget glow = settings.glow() ? blur(mask, settings.glowStrength()) : mask;
            composite(mask, glow, target, settings, time);
        }
        RenderSystem.activeTexture(GL13_TEXTURE0);
    }

    private static final int GL13_TEXTURE0 = 0x84C0;

    private static TextureTarget blur(TextureTarget mask, float strength) {
        ensureLevels(mask.width, mask.height);
        RenderSystem.disableBlend();

        int source = mask.getColorTextureId();
        int width = mask.width;
        int height = mask.height;
        blurDown.bind();
        blurDown.set("CurrentInput", 0);
        blurDown.set("DepthTexture", 1);
        for (int i = 0; i < LEVELS; i++) {
            levels[i].bindWrite(true);
            bindTexture(0, source, true);
            bindTexture(1, mask.getDepthTextureId(), false);
            blurDown.set("HalfPixel", 0.5F / width, 0.5F / height);
            blurDown.set("FirstPass", i == 0 ? 1 : 0);
            blurDown.drawFullscreen();
            source = levels[i].getColorTextureId();
            width = levels[i].width;
            height = levels[i].height;
        }

        float offset = Math.min(Math.max(0.5F, strength / 4.0F), 4.0F);
        blurUp.bind();
        blurUp.set("CurrentInput", 0);
        blurUp.set("Offset", offset);
        for (int i = LEVELS - 1; i > 0; i--) {
            levels[i - 1].bindWrite(true);
            bindTexture(0, levels[i].getColorTextureId(), true);
            blurUp.set("HalfPixel", 0.5F / levels[i].width, 0.5F / levels[i].height);
            blurUp.drawFullscreen();
        }
        blurUp.unbind();
        return levels[0];
    }

    private static void composite(TextureTarget mask, TextureTarget glow, RenderTarget target,
                                  Settings settings, float time) {
        target.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        bindTexture(0, glow.getColorTextureId(), true);
        bindTexture(1, mask.getColorTextureId(), true);
        bindTexture(2, sceneDepth.getDepthTextureId(), false);
        bindTexture(3, mask.getDepthTextureId(), false);
        composite.bind();
        composite.set("glowSampler", 0);
        composite.set("entitySampler", 1);
        composite.set("sceneDepthSampler", 2);
        composite.set("entityDepthSampler", 3);
        composite.setColor("primaryColor", settings.primary(), settings.alpha());
        composite.setColor("secondaryColor", settings.secondary(), settings.alpha());
        composite.set("gradient", settings.gradient() ? 1 : 0);
        composite.set("time", time * settings.speed());
        composite.set("glowAlphaMult", settings.alpha());
        composite.set("intensity", settings.intensity());
        composite.set("glowEnabled", settings.glow() ? 1 : 0);
        composite.set("thinOutline", settings.thinOutline() ? 1 : 0);
        composite.set("uTexelSize", 1.0F / mask.width, 1.0F / mask.height);
        composite.drawFullscreen();
        composite.unbind();
        RenderSystem.defaultBlendFunc();
    }

    private static void renderSmoke(TextureTarget mask, RenderTarget target, Settings settings, float time) {
        ensureSmoke(mask.width, mask.height);
        if (smokeFresh) {
            smokeTrail.clear();
            smokeScratch.clear();
            smokeFresh = false;
        }

        // Pass 0: advect the previous trail and add smoke born at the current silhouette.
        smokeScratch.clear();
        smokeScratch.bindWrite(true);
        RenderSystem.disableBlend();
        bindTexture(0, mask.getColorTextureId(), true);
        bindTexture(1, smokeTrail.getColorTextureId(), true);
        smoke.bind();
        setSmokeUniforms(mask, settings, time, 0);
        smoke.drawFullscreen();
        TextureTarget swap = smokeTrail;
        smokeTrail = smokeScratch;
        smokeScratch = swap;

        // Pass 1: blend the trail over the world.
        target.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        bindTexture(0, mask.getColorTextureId(), true);
        bindTexture(1, smokeTrail.getColorTextureId(), true);
        smoke.bind();
        setSmokeUniforms(mask, settings, time, 1);
        smoke.drawFullscreen();
        smoke.unbind();
        RenderSystem.defaultBlendFunc();
    }

    private static void setSmokeUniforms(TextureTarget mask, Settings settings, float time, int pass) {
        smoke.set("MaskTexture", 0);
        smoke.set("TrailTexture", 1);
        smoke.set("time", time);
        smoke.setColor("baseColor", settings.primary(), 1.0F);
        smoke.set("effectAlpha", Math.max(0.0F, Math.min(1.0F, settings.alpha() * settings.intensity())));
        smoke.set("resolution", mask.width, mask.height);
        smoke.set("useTextureColor", 0);
        smoke.set("outlineOnly", 0);
        smoke.set("composeMode", pass);
    }

    /** Called when the module is switched off so the next enable starts with a clean trail. */
    public static void resetTrail() {
        smokeFresh = true;
    }

    public static void close() {
        if (sceneDepth != null) sceneDepth.destroyBuffers();
        sceneDepth = null;
        for (int i = 0; i < LEVELS; i++) {
            if (levels[i] != null) levels[i].destroyBuffers();
            levels[i] = null;
        }
        if (smokeTrail != null) smokeTrail.destroyBuffers();
        if (smokeScratch != null) smokeScratch.destroyBuffers();
        smokeTrail = null;
        smokeScratch = null;
        smokeFresh = true;
    }

    private static void ensurePrograms() {
        if (composite != null) return;
        String vertex = ROOT + "fullscreen.vsh";
        blurDown = new RawShaderProgram(vertex, ROOT + "blur_down.fsh");
        blurUp = new RawShaderProgram(vertex, ROOT + "blur_up.fsh");
        smoke = new RawShaderProgram(vertex, ROOT + "smoke.fsh");
        composite = new RawShaderProgram(vertex, ROOT + "glow_composite.fsh");
    }

    private static void ensureSceneDepth(RenderTarget target) {
        if (sceneDepth != null && sceneDepth.width == target.width
                && sceneDepth.height == target.height) return;
        if (sceneDepth != null) sceneDepth.destroyBuffers();
        sceneDepth = new TextureTarget(target.width, target.height, true);
    }

    private static void ensureLevels(int width, int height) {
        int w = width;
        int h = height;
        for (int i = 0; i < LEVELS; i++) {
            w = Math.max(2, w / 2);
            h = Math.max(2, h / 2);
            if (levels[i] != null && levels[i].width == w && levels[i].height == h) continue;
            if (levels[i] != null) levels[i].destroyBuffers();
            levels[i] = new TextureTarget(w, h, false);
            levels[i].setFilterMode(GL11.GL_LINEAR);
            levels[i].setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        }
    }

    private static void ensureSmoke(int width, int height) {
        int w = Math.max(1, width / 2);
        int h = Math.max(1, height / 2);
        if (smokeTrail != null && smokeTrail.width == w && smokeTrail.height == h) return;
        if (smokeTrail != null) smokeTrail.destroyBuffers();
        if (smokeScratch != null) smokeScratch.destroyBuffers();
        smokeTrail = new TextureTarget(w, h, false);
        smokeScratch = new TextureTarget(w, h, false);
        for (TextureTarget framebuffer : new TextureTarget[]{smokeTrail, smokeScratch}) {
            framebuffer.setFilterMode(GL11.GL_LINEAR);
            framebuffer.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        }
        smokeFresh = true;
    }

    private static void bindTexture(int unit, int texture, boolean linear) {
        RenderSystem.activeTexture(GL13_TEXTURE0 + unit);
        RenderSystem.bindTexture(texture);
        int filter = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 0x812F);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 0x812F);
    }
}
