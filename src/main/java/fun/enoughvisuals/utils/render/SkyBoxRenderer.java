package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.systems.RenderSystem;
import fun.enoughvisuals.mixins.accessors.GameRendererAccessor;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.SkyBox;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Procedural sky overlays rendered through the raw GLSL path used by the other
 * fullscreen effects. Minecraft 26.3 no longer exposes the old compiled shader
 * and Uniform wrappers, so this renderer owns and caches its GL programs.
 */
public final class SkyBoxRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/SkyBox");
    private static final String SKY_SHADER_ROOT = "/assets/enough/shaders/core/sky/";
    private static final String VERTEX_SHADER = SKY_SHADER_ROOT + "sky_box.vsh";

    private static RawShaderProgram causticShader;
    private static RawShaderProgram cloudsShader;
    private static RawShaderProgram proceduralShader;
    private static boolean shaderLoadFailed;
    private static long startMillis = -1L;

    private SkyBoxRenderer() {
    }

    public static void reset() {
        startMillis = -1L;
    }

    public static void drawOverlay(WorldRenderContext context) {
        SkyBox module = SkyBox.active();
        Minecraft mc = Minecraft.getInstance();
        if (module == null || mc.player == null || mc.level == null) {
            return;
        }

        RawShaderProgram shader;
        try {
            shader = shaderFor(module);
        } catch (RuntimeException error) {
            if (!shaderLoadFailed) {
                LOGGER.error("Failed to initialize the 26.3 sky shader", error);
                shaderLoadFailed = true;
            }
            return;
        }
        if (shader == null) {
            return;
        }

        if (startMillis < 0L) {
            startMillis = System.currentTimeMillis();
        }

        float time = (System.currentTimeMillis() - startMillis) / 1000.0f;
        float width = mc.getWindow().getWidth();
        float height = mc.getWindow().getHeight();
        if (width <= 0.0f || height <= 0.0f) {
            return;
        }

        float yawRad = (float) Math.toRadians(-mc.gameRenderer.getMainCamera().getYRot());
        float pitchRad = (float) Math.toRadians(mc.gameRenderer.getMainCamera().getXRot());
        float tickDelta = context == null || context.tickCounter() == null
                ? 1.0f
                : context.tickCounter().getGameTimeDeltaPartialTick(true);
        float fov = ((GameRendererAccessor) mc.gameRenderer)
                .invokeGetFov(mc.gameRenderer.getMainCamera(), tickDelta, true);

        int color1 = module.getSkyColor1();
        int color2 = module.getSkyColor2();
        int accent = CustomTheme.hudAccent();

        RenderStateSnapshot snapshot = RenderStateSnapshot.capture();
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(
                    GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_CULL_FACE);

            shader.bind();
            shader.set("uTime", time);
            shader.set("uResolution", width, height);
            shader.set("uAlpha", module.alpha.get().floatValue());
            shader.set("uSpeed", module.speed.get().floatValue());
            shader.set("uScale", module.scale.get().floatValue());
            shader.set("uIntensity", module.intensity.get().floatValue());
            shader.set("uCameraDir", yawRad, pitchRad);
            shader.set("uFov", fov);

            if (shader == proceduralShader) {
                shader.set("uMode", (float) module.getModeIndex());
                shader.set("uStars", module.stars.get().floatValue());
                shader.set("uVanillaBlend", module.vanillaBlend.get() ? 1.0f : 0.0f);
                shader.set("uColor1", red(color1), green(color1), blue(color1), 1.0f);
                shader.set("uColor2", red(color2), green(color2), blue(color2), 1.0f);
                shader.set("uAccent", red(accent), green(accent), blue(accent), 1.0f);
            } else {
                shader.set("uColor", red(color1), green(color1), blue(color1));
            }

            shader.drawFullscreen();
        } finally {
            shader.unbind();
            GL20.glUseProgram(previousProgram);
            snapshot.restore();
        }
    }

    private static RawShaderProgram shaderFor(SkyBox module) {
        if (shaderLoadFailed) {
            return null;
        }

        RenderSystem.assertOnRenderThread();
        if (module.mode.is("Clouds")) {
            if (cloudsShader == null) {
                cloudsShader = new RawShaderProgram(VERTEX_SHADER, SKY_SHADER_ROOT + "sky_clouds.fsh");
            }
            return cloudsShader;
        }
        if (module.mode.is("Caustic")) {
            if (causticShader == null) {
                causticShader = new RawShaderProgram(VERTEX_SHADER, SKY_SHADER_ROOT + "sky_caustic.fsh");
            }
            return causticShader;
        }
        if (proceduralShader == null) {
            proceduralShader = new RawShaderProgram(VERTEX_SHADER, SKY_SHADER_ROOT + "sky_procedural.fsh");
        }
        return proceduralShader;
    }

    private static float red(int color) {
        return ((color >> 16) & 0xFF) / 255.0f;
    }

    private static float green(int color) {
        return ((color >> 8) & 0xFF) / 255.0f;
    }

    private static float blue(int color) {
        return (color & 0xFF) / 255.0f;
    }

    private record RenderStateSnapshot(
            boolean blendEnabled,
            boolean depthTestEnabled,
            boolean cullEnabled,
            boolean depthMask,
            int depthFunction,
            int blendSrcRgb,
            int blendDstRgb,
            int blendSrcAlpha,
            int blendDstAlpha,
            int blendEquationRgb,
            int blendEquationAlpha
    ) {
        private static RenderStateSnapshot capture() {
            return new RenderStateSnapshot(
                    GL11.glIsEnabled(GL11.GL_BLEND),
                    GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                    GL11.glIsEnabled(GL11.GL_CULL_FACE),
                    GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                    GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                    GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB),
                    GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA)
            );
        }

        private void restore() {
            setEnabled(GL11.GL_BLEND, blendEnabled);
            setEnabled(GL11.GL_DEPTH_TEST, depthTestEnabled);
            setEnabled(GL11.GL_CULL_FACE, cullEnabled);
            GL11.glDepthMask(depthMask);
            GL11.glDepthFunc(depthFunction);
            GL14.glBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
            GL20.glBlendEquationSeparate(blendEquationRgb, blendEquationAlpha);
        }

        private static void setEnabled(int capability, boolean enabled) {
            if (enabled) {
                GL11.glEnable(capability);
            } else {
                GL11.glDisable(capability);
            }
        }
    }
}
