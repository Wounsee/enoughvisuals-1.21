package fun.enoughvisuals.port;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;

/** 1.21.4 adapter for Ported's two ChinaHat render pipelines. */
public final class ChinaHatRenderLayer {
   private static final int BUFFER_SIZE = 2097152;
   private static final ShaderProgram SHADER_KEY = new ShaderProgram(
      ResourceLocation.fromNamespaceAndPath("enoughfx", "core/chinahat"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, ShaderDefines.EMPTY
   );
   private static final RenderStateShard.ShaderStateShard PROGRAM = new RenderStateShard.ShaderStateShard(SHADER_KEY);
   private static final RenderType RENDER_LAYER = RenderType.create(
      "ported/chinahat_glass",
      DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
      VertexFormat.Mode.TRIANGLES,
      BUFFER_SIZE,
      false,
      true,
      RenderType.CompositeState.builder()
         .setShaderState(PROGRAM)
         .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
         .setCullState(RenderStateShard.NO_CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
         .createCompositeState(false)
   );
   private static final RenderType RENDER_LAYER_2 = RenderType.create(
      "ported/chinahat_bloom",
      DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
      VertexFormat.Mode.TRIANGLES,
      BUFFER_SIZE,
      false,
      true,
      RenderType.CompositeState.builder()
         .setShaderState(PROGRAM)
         .setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
         .setCullState(RenderStateShard.NO_CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(RenderStateShard.COLOR_WRITE)
         .createCompositeState(false)
   );

   private ChinaHatRenderLayer() {
   }

   public static void invoke() {
      if (RENDER_LAYER == null || RENDER_LAYER_2 == null) {
         throw new IllegalStateException("ChinaHat shader registry failed");
      }
   }

   public static RenderType getRENDER_LAYER() {
      return RENDER_LAYER;
   }

   public static RenderType getRENDER_LAYER_2() {
      return RENDER_LAYER_2;
   }
}
