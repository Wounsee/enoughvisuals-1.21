package fun.enoughvisuals.utils.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Compatibility surface for the legacy framebuffer-based hand shader.
 * Minecraft 26.3 removed its CompiledShaderProgram and immediate buffer APIs;
 * the effect is inactive until ported to the deferred first-person pipeline.
 */
public final class ShaderHandsRenderer {
    private ShaderHandsRenderer() {
    }

    public static void beginHudFrame() {
    }

    public static void captureBeforeHands() {
    }

    public static void captureAfterHands() {
    }

    public static void render(GuiGraphicsExtractor context) {
    }

    public static void renderDirect() {
    }

    public static void reset() {
    }
}
