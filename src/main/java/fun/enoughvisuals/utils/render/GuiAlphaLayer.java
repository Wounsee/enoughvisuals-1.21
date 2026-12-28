package fun.enoughvisuals.utils.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Alpha scope for renderers that submit their own GUI nodes.
 *
 * <p>The former framebuffer interception depended on a synchronous GUI flush.
 * Minecraft 26.3 records nodes first and renders them later, so that technique
 * would redirect unrelated GUI work into the temporary target. This safe
 * compatibility implementation skips fully transparent content and otherwise
 * submits it normally. Per-node item opacity can be added when the item render
 * state exposes a supported tint parameter.</p>
 */
public final class GuiAlphaLayer {
    private static final float MIN_ALPHA = 0.003f;

    private GuiAlphaLayer() {
    }

    public static void render(GuiGraphicsExtractor context, float alpha, Runnable renderer) {
        if (context == null || renderer == null) return;
        if (alpha <= MIN_ALPHA) return;
        renderer.run();
    }
}
