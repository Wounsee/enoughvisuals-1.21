package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;

/**
 * The old Shader Player post-process used immediate OpenGL framebuffer access.
 * That framebuffer path was removed in Minecraft 26.3. Keep the API stable so
 * other modules and mixins can load while the effect is migrated to GPU views.
 */
public final class ShaderPlayerRenderer {
    private static boolean warned;

    private ShaderPlayerRenderer() {
    }

    public record Settings(boolean glow, boolean smoke, boolean thinOutline, float glowStrength,
                           float intensity, float speed, int primary, int secondary, boolean gradient,
                           float alpha) {
    }

    public static void render(TextureTarget mask, RenderTarget target, Settings settings) {
        if (!warned && settings != null && (settings.glow() || settings.smoke() || settings.thinOutline())) {
            warned = true;
            org.slf4j.LoggerFactory.getLogger("EnoughVisuals/ShaderPlayer")
                    .warn("Shader Player glow/smoke is temporarily inactive on Minecraft 26.3; its framebuffer pass needs a GPU-view port.");
        }
    }

    public static void resetTrail() {
    }

    public static void close() {
        warned = false;
    }
}
