package fun.enoughvisuals.port;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public final class HitRefractionRenderer {
   public static final int INT_VALUE = 10;
   private static final String ASSETS_PORTED_SHADERS_WORLD_HIT_REFRACTION_VSH = "assets/enoughfx/shaders/world/hit_refraction.vsh";
   private static final String ASSETS_PORTED_SHADERS_WORLD_HIT_REFRACTION_FRAG = "assets/enoughfx/shaders/world/hit_refraction.frag";
   private static final HitRefractionRenderer INSTANCE = new HitRefractionRenderer();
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
   private int intValue12 = -1;
   private int intValue13 = -1;
   private int intValue14;
   private int intValue15;
   private int intValue16;
   private int intValue17;
   private int intValue18;
   private int intValue19;
   private int intValue20;
   private int intValue21;
   private final FloatBuffer floatBuffer = BufferUtils.createFloatBuffer(16);
   private final FloatBuffer floatBuffer2 = BufferUtils.createFloatBuffer(16);
   private final FloatBuffer floatBuffer3 = BufferUtils.createFloatBuffer(30);
   private final FloatBuffer floatBuffer4 = BufferUtils.createFloatBuffer(30);
   private final FloatBuffer floatBuffer5 = BufferUtils.createFloatBuffer(40);
   private final FloatBuffer floatBuffer6 = BufferUtils.createFloatBuffer(30);
   private final Matrix4f matrix4f = new Matrix4f();
   private final Vector4f vector4f = new Vector4f();
   private final Vector3f vector3f = new Vector3f();

   private HitRefractionRenderer() {
   }

   public static HitRefractionRenderer getINSTANCE() {
      return INSTANCE;
   }

   public void invoke(
      Minecraft minecraftClient, List<HitRefractionEffect> list, Matrix4f matrix4f, Matrix4f matrix4f2, Vec3 vec3d, boolean bl, boolean bl2, float f
   ) {
      // The 1.21 implementation used raw OpenGL framebuffer IDs. Minecraft 26.3
      // uses RenderPearl GPU textures and a deferred post-processing graph; do not
      // submit the obsolete GL pass until it is migrated to that graph.
   }

   private boolean check(int i, int j, int k) {
      FramebufferUtils.GlStateSnapshot glStateSnapshot2 = FramebufferUtils.captureGlState();
      boolean flag2 = false ;

      boolean flag3;
      label70: {
         try {
            flag2 = true;
            if (this.intValue18 == 0) {
               this.intValue18 = GL30.glGenFramebuffers();
            }

            GL11.glDisable(3089);
            GL11.glDisable(3042);
            GL11.glDisable(2884);
            GL11.glDisable(2929);
            GL11.glDisable(36281);
            GL30.glBindFramebuffer(36008, this.intValue18);
            GL30.glFramebufferTexture2D(36008, 36064, 3553, i, 0);
            if (GL30.glCheckFramebufferStatus(36008) != 36053) {
               flag3 = false;
               flag2 = false;
               break label70;
            }

            GL30.glBindFramebuffer(36009, this.intValue14);
            GL11.glReadBuffer(36064);
            GL11.glDrawBuffer(36064);
            GL30.glBlitFramebuffer(0, 0, j, k, 0, 0, j, k, 16384, 9728);
            flag3 = true;
            flag2 = false;
         } finally {
            if (flag2) {
               if (this.intValue18 != 0) {
                  GL30.glBindFramebuffer(36008, this.intValue18);
                  GL30.glFramebufferTexture2D(36008, 36064, 3553, 0, 0);
               }

               FramebufferUtils.restoreGlState(glStateSnapshot2);
            }
         }

         if (this.intValue18 != 0) {
            GL30.glBindFramebuffer(36008, this.intValue18);
            GL30.glFramebufferTexture2D(36008, 36064, 3553, 0, 0);
         }

         FramebufferUtils.restoreGlState(glStateSnapshot2);
         return flag3;
      }

      if (this.intValue18 != 0) {
         GL30.glBindFramebuffer(36008, this.intValue18);
         GL30.glFramebufferTexture2D(36008, 36064, 3553, 0, 0);
      }

      FramebufferUtils.restoreGlState(glStateSnapshot2);
      return flag3;
   }

   private int compute(Minecraft minecraftClient) {
      return 0;
   }

   private int compute2(Minecraft minecraftClient) {
      return 0;
   }

   private boolean check2(int i, int j) {
      if (this.intValue15 != 0 && (this.intValue16 != i || this.intValue17 != j || this.intValue14 == 0)) {
         this.invoke3();
      }

      FramebufferUtils.GlStateSnapshot glStateSnapshot3;
      boolean flag4;
      label70: {
         if (this.intValue15 == 0) {
            glStateSnapshot3 = FramebufferUtils.captureGlState();
            boolean flag5 = false ;

            try {
               flag5 = true;
               this.intValue15 = GL11.glGenTextures();
               GL11.glBindTexture(3553, this.intValue15);
               GL11.glTexParameteri(3553, 10241, 9729);
               GL11.glTexParameteri(3553, 10240, 9729);
               GL11.glTexParameteri(3553, 10242, 33071);
               GL11.glTexParameteri(3553, 10243, 33071);
               RenderCapabilities.invoke(32856, i, j, 6408, 5121);
               this.intValue14 = GL30.glGenFramebuffers();
               GL30.glBindFramebuffer(36160, this.intValue14);
               GL30.glFramebufferTexture2D(36160, 36064, 3553, this.intValue15, 0);
               GL11.glDrawBuffer(36064);
               if (GL30.glCheckFramebufferStatus(36160) != 36053) {
                  this.invoke3();
                  flag4 = false;
                  flag5 = false;
                  break label70;
               }

               flag5 = false;
            } finally {
               if (flag5) {
                  FramebufferUtils.restoreGlState(glStateSnapshot3);
               }
            }

            FramebufferUtils.restoreGlState(glStateSnapshot3);
         }

         this.intValue16 = i;
         this.intValue17 = j;
         return true;
      }

      FramebufferUtils.restoreGlState(glStateSnapshot3);
      return flag4;
   }

   private void invoke2() {
      if (this.intValue20 == 0) {
         FramebufferUtils.GlStateSnapshot glStateSnapshot4 = FramebufferUtils.captureGlState();

         try {
            this.intValue20 = GL30.glGenVertexArrays();
            this.intValue21 = GL15.glGenBuffers();
            GL30.glBindVertexArray(this.intValue20);
            GL15.glBindBuffer(34962, this.intValue21);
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
            FramebufferUtils.restoreGlState(glStateSnapshot4);
         }
      }

      if (this.glShaderProgram == null) {
         try {
            this.glShaderProgram = GlShaderProgram.resolve("assets/enoughfx/shaders/world/hit_refraction.vsh", "assets/enoughfx/shaders/world/hit_refraction.frag");
            this.intValue = this.glShaderProgram.compute2("u_scene");
            this.intValue2 = this.glShaderProgram.compute2("u_depth");
            this.intValue3 = this.glShaderProgram.compute2("u_proj");
            this.intValue4 = this.glShaderProgram.compute2("u_invProj");
            this.intValue5 = this.glShaderProgram.compute2("u_resolution");
            this.intValue6 = this.glShaderProgram.compute2("u_time");
            this.intValue7 = this.glShaderProgram.compute2("u_count");
            this.intValue8 = this.glShaderProgram.compute2("u_chroma");
            this.intValue9 = this.glShaderProgram.compute2("u_depthOcclusion");
            this.intValue10 = this.glShaderProgram.compute2("u_center[0]");
            this.intValue11 = this.glShaderProgram.compute2("u_axis[0]");
            this.intValue12 = this.glShaderProgram.compute2("u_shape[0]");
            this.intValue13 = this.glShaderProgram.compute2("u_glow[0]");
         } catch (Throwable exception) {
            this.glShaderProgram = null;
         }
      }
   }

   private void invoke3() {
      if (this.intValue14 != 0) {
         GL30.glDeleteFramebuffers(this.intValue14);
         this.intValue14 = 0;
      }

      if (this.intValue15 != 0) {
         GL11.glDeleteTextures(this.intValue15);
         this.intValue15 = 0;
      }

      this.intValue16 = 0;
      this.intValue17 = 0;
   }

   public void invoke4() {
      if (RenderSystem.isOnRenderThread()) {
         this.invoke3();
         if (this.intValue18 != 0) {
            GL30.glDeleteFramebuffers(this.intValue18);
            this.intValue18 = 0;
         }

         if (this.intValue19 != 0) {
            GL30.glDeleteFramebuffers(this.intValue19);
            this.intValue19 = 0;
         }

         if (this.intValue21 != 0) {
            GL15.glDeleteBuffers(this.intValue21);
            this.intValue21 = 0;
         }

         if (this.intValue20 != 0) {
            GL30.glDeleteVertexArrays(this.intValue20);
            this.intValue20 = 0;
         }

         if (this.glShaderProgram != null) {
            this.glShaderProgram.invoke2();
            this.glShaderProgram = null;
         }
      }
   }

   private static float measure(float f, float g, float h) {
      if (f == g) {
         return h < f ? 0.0F : 1.0F;
      } else {
         float floatValue13 = measure2((h - f) / (g - f), 0.0F, 1.0F);
         return floatValue13 * floatValue13 * (3.0F - 2.0F * floatValue13);
      }
   }

   private static float measure2(float f, float g, float h) {
      return Math.max(g, Math.min(h, f));
   }
}
