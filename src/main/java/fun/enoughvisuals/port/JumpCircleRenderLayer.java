package fun.enoughvisuals.port;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;

public final class JumpCircleRenderLayer {
   private static final ShaderProgram SHADER_KEY = new ShaderProgram(
      ResourceLocation.fromNamespaceAndPath("enoughfx", "core/jump_circle"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, ShaderDefines.EMPTY
   );
   private static final RenderStateShard.ShaderStateShard PROGRAM = new RenderStateShard.ShaderStateShard(SHADER_KEY);
   private static final RenderType RENDER_LAYER = RenderType.create(
      "ported/jump_circle_lens", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS,
      262144, false, true, RenderType.CompositeState.builder()
         .setShaderState(PROGRAM).setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
         .setCullState(RenderStateShard.NO_CULL).setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false)
   );
   private JumpCircleRenderLayer() { }
   public static void invoke() { if (RENDER_LAYER == null) throw new IllegalStateException("JumpCircle shader registry failed"); }
   public static RenderType getRENDER_LAYER() { return RENDER_LAYER; }
   public static RenderType getRENDER_LAYER2() { return RENDER_LAYER; }
}
