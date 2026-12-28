package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.mixins.accessors.GameRendererAccessor;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.SkyBox;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import org.lwjgl.opengl.GL11;

public final class SkyBoxRenderer {

    private static final ShaderProgram CAUSTIC_SHADER = new ShaderProgram(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("enough", "core/sky/sky_caustic"),
            DefaultVertexFormat.POSITION,
            ShaderDefines.EMPTY
    );
    private static final ShaderProgram CLOUDS_SHADER = new ShaderProgram(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("enough", "core/sky/sky_clouds"),
            DefaultVertexFormat.POSITION,
            ShaderDefines.EMPTY
    );
    private static final ShaderProgram PROCEDURAL_SHADER = new ShaderProgram(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("enough", "core/sky/sky_procedural"),
            DefaultVertexFormat.POSITION,
            ShaderDefines.EMPTY
    );

    private static long startMillis = -1L;

    private SkyBoxRenderer() {
    }

    public static void reset() {
        startMillis = -1L;
    }

    public static void drawOverlay(WorldRenderContext context) {
        SkyBox module = SkyBox.active();
        Minecraft mc = Minecraft.getInstance();
        if (module == null || mc.player == null || mc.level == null) return;

        if (startMillis < 0L) {
            startMillis = System.currentTimeMillis();
        }

        ShaderProgram key;
        if (module.mode.is("Clouds")) {
            key = CLOUDS_SHADER;
        } else if (module.mode.is("Caustic")) {
            key = CAUSTIC_SHADER;
        } else {
            key = PROCEDURAL_SHADER;
        }

        CompiledShaderProgram shader = RenderSystem.setShader(key);
        if (shader == null) return;

        float time = (System.currentTimeMillis() - startMillis) / 1000.0f;
        float width = mc.getWindow().getWidth();
        float height = mc.getWindow().getHeight();

        float yawRad = (float) Math.toRadians(-mc.gameRenderer.getMainCamera().getYRot());
        float pitchRad = (float) Math.toRadians(mc.gameRenderer.getMainCamera().getXRot());
        float tickDelta = context.tickCounter() == null ? 1.0f : context.tickCounter().getGameTimeDeltaPartialTick(true);
        float fov = ((GameRendererAccessor) mc.gameRenderer).invokeGetFov(mc.gameRenderer.getMainCamera(), tickDelta, true);

        setUniform(shader, "uTime", time);
        setUniform(shader, "uResolution", width, height);
        setUniform(shader, "uAlpha", module.alpha.get().floatValue());
        setUniform(shader, "uSpeed", module.speed.get().floatValue());
        setUniform(shader, "uScale", module.scale.get().floatValue());
        setUniform(shader, "uIntensity", module.intensity.get().floatValue());
        setUniform(shader, "uCameraDir", yawRad, pitchRad);
        setUniform(shader, "uFov", fov);

        if (key == PROCEDURAL_SHADER) {
            setUniform(shader, "uMode", module.getModeIndex());
            setUniform(shader, "uStars", module.stars.get().floatValue());
            setUniform(shader, "uVanillaBlend", module.vanillaBlend.get() ? 1.0f : 0.0f);

            int c1 = module.getSkyColor1();
            int c2 = module.getSkyColor2();
            int accent = CustomTheme.hudAccent();

            setUniform(shader, "uColor1", ((c1 >> 16) & 0xFF) / 255f, ((c1 >> 8) & 0xFF) / 255f, (c1 & 0xFF) / 255f, 1f);
            setUniform(shader, "uColor2", ((c2 >> 16) & 0xFF) / 255f, ((c2 >> 8) & 0xFF) / 255f, (c2 & 0xFF) / 255f, 1f);
            setUniform(shader, "uAccent", ((accent >> 16) & 0xFF) / 255f, ((accent >> 8) & 0xFF) / 255f, (accent & 0xFF) / 255f, 1f);
        } else {
            int rgb = module.getSkyColor1();
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;
            setUniform(shader, "uColor", r, g, b);
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1f, -1f, 1f);
        buffer.addVertex(1f, -1f, 1f);
        buffer.addVertex(1f, 1f, 1f);
        buffer.addVertex(-1f, 1f, 1f);
        BufferUploader.drawWithShader(buffer.buildOrThrow());

        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void setUniform(CompiledShaderProgram shader, String name, float... values) {
        Uniform uniform = shader.getUniform(name);
        if (uniform == null) return;

        switch (values.length) {
            case 1 -> uniform.set(values[0]);
            case 2 -> uniform.set(values[0], values[1]);
            case 3 -> uniform.set(values[0], values[1], values[2]);
            case 4 -> uniform.setMat2x2(values[0], values[1], values[2], values[3]);
            default -> {
            }
        }
    }
}
