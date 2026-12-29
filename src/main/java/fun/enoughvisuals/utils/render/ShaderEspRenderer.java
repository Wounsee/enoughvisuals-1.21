package fun.enoughvisuals.utils.render;

/**
 * The previous shader ESP captured entities through MultiBufferSource and an
 * immediate framebuffer swap. The capture pass is inactive until it is
 * rewritten around Minecraft 26.3 entity render-state submissions.
 */
public final class ShaderEspRenderer {
    private ShaderEspRenderer() {
    }

    public static void beginWorldFrame(Object context) {
    }

    public static void captureLiving(Object... ignored) {
    }

    public static void renderInWorld(Object context) {
    }

    public static void reset() {
    }
}
