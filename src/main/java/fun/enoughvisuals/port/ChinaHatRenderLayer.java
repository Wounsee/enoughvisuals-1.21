package fun.enoughvisuals.port;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Deferred vanilla pipelines used by the ChinaHat geometry submissions. */
public final class ChinaHatRenderLayer {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "minecraft", "textures/misc/white.png");
    private static final RenderType RENDER_LAYER = RenderTypes.entityTranslucent(TEXTURE);
    private static final RenderType RENDER_LAYER_2 = RenderTypes.entityTranslucent(TEXTURE);

    private ChinaHatRenderLayer() {
    }

    public static void invoke() {
        // RenderTypes owns the deferred pipeline lifecycle.
    }

    public static RenderType getRENDER_LAYER() {
        return RENDER_LAYER;
    }

    public static RenderType getRENDER_LAYER_2() {
        return RENDER_LAYER_2;
    }
}
