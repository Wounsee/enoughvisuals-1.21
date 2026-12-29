package fun.enoughvisuals.port;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public final class PlasmaPinchRenderer {
   public static final int INT_VALUE = 12;
   private static final String ASSETS_PORTED_SHADERS_WORLD_PLASMA_PINCH_VSH = "assets/enoughfx/shaders/world/plasma_pinch.vsh";
   private static final String ASSETS_PORTED_SHADERS_WORLD_PLASMA_PINCH_FRAG = "assets/enoughfx/shaders/world/plasma_pinch.frag";
   private static final PlasmaPinchRenderer INSTANCE = new PlasmaPinchRenderer();
   private GlShaderProgram glShaderProgram;
   private int intValue = -1;
   private int intValue2 = -1;
   private int intValue3 = -1;
   private int intValue4 = -1;
   private int intValue5 = -1;
   private int intValue6 = -1;
   private int intValue7 = -1;
   private int intValue8 = -1;
   private int intValue9 = -1;
   private int intValue10 = -1;
   private int intValue11 = -1;
   private int intValue12;
   private int intValue13;
   private int intValue14;
   private final FloatBuffer floatBuffer = BufferUtils.createFloatBuffer(16);
   private final FloatBuffer floatBuffer2 = BufferUtils.createFloatBuffer(16);
   private final FloatBuffer floatBuffer3 = BufferUtils.createFloatBuffer(36);
   private final FloatBuffer floatBuffer4 = BufferUtils.createFloatBuffer(12);
   private final FloatBuffer floatBuffer5 = BufferUtils.createFloatBuffer(48);
   private final FloatBuffer floatBuffer6 = BufferUtils.createFloatBuffer(36);
   private final Matrix4f matrix4f = new Matrix4f();
   private final Vector4f vector4f = new Vector4f();

   private PlasmaPinchRenderer() {
   }

   public static PlasmaPinchRenderer getINSTANCE() {
      return INSTANCE;
   }

   public void invoke(Minecraft minecraftClient, List<PlasmaPinchEffect> list, Matrix4f matrix4f, Matrix4f matrix4f2, Vec3 vec3d, float f, boolean depthOcclusion) {
      // This effect still depends on direct OpenGL framebuffer handles. The 26.3
      // RenderPearl backend exposes GPU textures rather than GL texture IDs, so
      // defer the effect instead of binding invalid handles.
   }

   private int compute(Minecraft minecraftClient) {
      return 0;
   }

   private int compute2(Minecraft minecraftClient) {
      return 0;
   }

   private void invoke2() {
      if (this.intValue13 == 0) {
         FramebufferUtils.GlStateSnapshot glStateSnapshot2 = FramebufferUtils.captureGlState();

         try {
            this.intValue13 = GL30.glGenVertexArrays();
            this.intValue14 = GL15.glGenBuffers();
            GL30.glBindVertexArray(this.intValue13);
            GL15.glBindBuffer(34962, this.intValue14);
            float[] floatValues = new float[]{
               -1.0F,
               -1.0F,
               0.0F,
               0.0F,
               1.0F,
               -1.0F,
               1.0F,
               0.0F,
               1.0F,
               1.0F,
               1.0F,
               1.0F,
               -1.0F,
               -1.0F,
               0.0F,
               0.0F,
               1.0F,
               1.0F,
               1.0F,
               1.0F,
               -1.0F,
               1.0F,
               0.0F,
               1.0F
            };
            GL15.glBufferData(34962, floatValues, 35044);
            byte byteValue = 16;
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, 5126, false, byteValue, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, 5126, false, byteValue, 8L);
         } finally {
            FramebufferUtils.restoreGlState(glStateSnapshot2);
         }
      }

      if (this.glShaderProgram == null) {
         try {
            this.glShaderProgram = GlShaderProgram.resolve("assets/enoughfx/shaders/world/plasma_pinch.vsh", "assets/enoughfx/shaders/world/plasma_pinch.frag");
            this.intValue = this.glShaderProgram.compute2("u_DepthTexture");
            this.intValue2 = this.glShaderProgram.compute2("u_Proj");
            this.intValue3 = this.glShaderProgram.compute2("u_InvProj");
            this.intValue4 = this.glShaderProgram.compute2("u_Resolution");
            this.intValue5 = this.glShaderProgram.compute2("u_Time");
            this.intValue6 = this.glShaderProgram.compute2("u_Count");
            this.intValue7 = this.glShaderProgram.compute2("u_DepthAvailable");
            this.intValue8 = this.glShaderProgram.compute2("u_Center[0]");
            this.intValue9 = this.glShaderProgram.compute2("u_LifeTime[0]");
            this.intValue10 = this.glShaderProgram.compute2("u_Params[0]");
            this.intValue11 = this.glShaderProgram.compute2("u_CoreTint[0]");
         } catch (Throwable exception) {
            this.glShaderProgram = null;
         }
      }
   }

   public void invoke3() {
      if (RenderSystem.isOnRenderThread()) {
         if (this.intValue12 != 0) {
            GL30.glDeleteFramebuffers(this.intValue12);
            this.intValue12 = 0;
         }

         if (this.intValue14 != 0) {
            GL15.glDeleteBuffers(this.intValue14);
            this.intValue14 = 0;
         }

         if (this.intValue13 != 0) {
            GL30.glDeleteVertexArrays(this.intValue13);
            this.intValue13 = 0;
         }

         if (this.glShaderProgram != null) {
            this.glShaderProgram.invoke2();
            this.glShaderProgram = null;
         }
      }
   }
}
