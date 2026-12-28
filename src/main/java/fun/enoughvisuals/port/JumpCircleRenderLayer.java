package fun.enoughvisuals.port;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/**
 * The old custom GLSL render layer was tied to the immediate 1.21 pipeline.
 * Use the deferred entity-translucent pipeline and the existing radial texture
 * while a dedicated 26.3 RenderPearl shader is being implemented.
 */
public final class JumpCircleRenderLayer {
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
      "enoughfx", "textures/world/jump.png");
   private static final RenderType RENDER_LAYER = RenderTypes.entityTranslucent(TEXTURE, false);

   private JumpCircleRenderLayer() { }

   public static void invoke() {
      if (RENDER_LAYER == null) throw new IllegalStateException("JumpCircle pipeline failed");
   }

   public static RenderType getRENDER_LAYER() { return RENDER_LAYER; }
   public static RenderType getRENDER_LAYER2() { return RENDER_LAYER; }
}
