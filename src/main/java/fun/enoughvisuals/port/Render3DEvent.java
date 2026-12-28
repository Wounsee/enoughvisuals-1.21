package fun.enoughvisuals.port;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.Generated;

public class Render3DEvent extends Event {
   private final PoseStack matrixStack;
   private final float floatValue;

   public Render3DEvent(PoseStack matrixStack, float f) {
      this.matrixStack = matrixStack;
      this.floatValue = f;
   }

   @Generated
   public PoseStack getMatrixStack() {
      return this.matrixStack;
   }

   @Generated
   public float getFloatValue() {
      return this.floatValue;
   }
}
