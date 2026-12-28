package fun.enoughvisuals.port;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fun.enoughvisuals.port.api.Module;
import fun.enoughvisuals.port.api.ModuleRegister;

@ModuleRegister(
   name = "JumpCircle",
   description = "Тонкая гравитационная линза у ног при прыжке",
   category = Category.Visuals
)
public class JumpCircle extends Module {
   private static final long TIMESTAMP = 250L;
   private static final long TIMESTAMP_2 = 1500L;
   private static final long TIMESTAMP_3 = 850L;
   private static final float FLOAT_VALUE = 1.95F;
   private static final float FLOAT_VALUE_2 = 0.04F;
   private final List<JumpCircle.JumpCircleState> items = new ArrayList<>();
   private long timestamp;

   public JumpCircle() {
      JumpCircleRenderLayer.invoke();
   }

   @EventHandler
   public void onLivingEntityTick(LivingEntityTickEvent livingEntityTickEvent) {
   }

   public void onJump() {
      if (CLIENT.player != null) {
         long longValue = System.currentTimeMillis();
         if (longValue - this.timestamp >= 180L) {
            this.timestamp = longValue;
            Vec3 vec3d2 = CLIENT.player.position().add(0.0, 0.04F, 0.0);
            this.items.add(new JumpCircle.JumpCircleState(vec3d2, longValue));
         }
      }
   }

   public void clear() {
      this.items.clear();
      this.timestamp = 0L;
   }

   @EventHandler
   public void onRender3D(Render3DEvent render3DEvent) {
      if (this.items.isEmpty()) return;
      PoseStack matrices = render3DEvent.getMatrixStack();
      SubmitNodeCollector collector = render3DEvent.getSubmitNodeCollector();
      if (matrices == null || collector == null) return;

      long now = System.currentTimeMillis();
      this.items.removeIf(state -> now - state.timestamp > TIMESTAMP_2);
      if (this.items.isEmpty()) return;

      int rgb = fun.enoughvisuals.systems.modules.modules.client.CustomTheme.hudAccent() & 0x00FFFFFF;
      int red = (rgb >> 16) & 0xFF;
      int green = (rgb >> 8) & 0xFF;
      int blue = rgb & 0xFF;
      Vec3 cameraPosition = CLIENT.gameRenderer.mainCamera().position();

      for (JumpCircle.JumpCircleState state : this.items) {
         long age = now - state.timestamp;
         if (age >= TIMESTAMP_3 && !state.flag) {
            state.flexibleAnimation3.resolve2(0.0, 0.65, Easings.EASING_FUNCTION_6);
            state.flexibleAnimation2.resolve2(1.35, 0.65, Easings.EASING_FUNCTION_6);
            state.flag = true;
         }

         state.flexibleAnimation.check();
         state.flexibleAnimation2.check();
         state.flexibleAnimation3.check();
         float animation = measure((float) state.flexibleAnimation.getDoubleValue4());
         float expansion = (float) state.flexibleAnimation2.getDoubleValue4();
         float opacity = measure((float) state.flexibleAnimation3.getDoubleValue4());
         if (opacity <= 0.002F || expansion <= 0.001F) continue;

         int alpha = Math.max(0, Math.min(255, Math.round(opacity * animation * 255.0F)));
         float diameter = FLOAT_VALUE * expansion * animation;
         float left = -diameter * 0.5F;
         float top = -diameter * 0.5F;
         matrices.pushPose();
         try {
            matrices.translate(
               state.vec3d.x - cameraPosition.x,
               state.vec3d.y - cameraPosition.y,
               state.vec3d.z - cameraPosition.z);
            matrices.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(90.0F)));
            collector.submitCustomGeometry(matrices, JumpCircleRenderLayer.getRENDER_LAYER(),
               (pose, vertexConsumer) -> this.invoke(vertexConsumer, pose.pose(),
                  left, top, diameter, diameter, red, green, blue, alpha));
         } finally {
            matrices.popPose();
         }
      }
   }

   private void invoke(VertexConsumer vertexConsumer, Matrix4f matrix4f, float f, float g, float h, float i, int j, int k, int l, int m) {
      float floatValue5 = f + h;
      float floatValue6 = g + i;
      vertexConsumer.addVertex(matrix4f, f, g, 0.0F).setUv(0.0F, 0.0F).setColor(j, k, l, m).setNormal(0.0F, 0.0F, 1.0F);
      vertexConsumer.addVertex(matrix4f, floatValue5, g, 0.0F).setUv(1.0F, 0.0F).setColor(j, k, l, m).setNormal(0.0F, 0.0F, 1.0F);
      vertexConsumer.addVertex(matrix4f, floatValue5, floatValue6, 0.0F).setUv(1.0F, 1.0F).setColor(j, k, l, m).setNormal(0.0F, 0.0F, 1.0F);
      vertexConsumer.addVertex(matrix4f, f, floatValue6, 0.0F).setUv(0.0F, 1.0F).setColor(j, k, l, m).setNormal(0.0F, 0.0F, 1.0F);
   }

   private static float measure(float f) {
      return f < 0.0F ? 0.0F : (f > 1.0F ? 1.0F : f);
   }

   static final class JumpCircleState {
      final Vec3 vec3d;
      final long timestamp;
      final FlexibleAnimation flexibleAnimation = new FlexibleAnimation();
      final FlexibleAnimation flexibleAnimation2 = new FlexibleAnimation();
      final FlexibleAnimation flexibleAnimation3 = new FlexibleAnimation();
      boolean flag;

      JumpCircleState(Vec3 vec3d, long l) {
         this.vec3d = vec3d;
         this.timestamp = l;
         this.flexibleAnimation.resolve2(1.0, 0.28, Easings.EASING_FUNCTION_6);
         this.flexibleAnimation2.resolve2(1.0, 0.4, Easings.EASE_OUT_QUART);
         this.flexibleAnimation3.resolve2(1.0, 0.18, Easings.EASE_OUT_QUART);
      }
   }
}
