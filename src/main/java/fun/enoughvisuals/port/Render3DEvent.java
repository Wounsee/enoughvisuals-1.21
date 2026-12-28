package fun.enoughvisuals.port;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.Generated;
import net.minecraft.client.renderer.SubmitNodeCollector;

public class Render3DEvent extends Event {
   private final PoseStack matrixStack;
   private final SubmitNodeCollector submitNodeCollector;
   private final float floatValue;

   public Render3DEvent(PoseStack matrixStack, SubmitNodeCollector submitNodeCollector, float partialTick) {
      this.matrixStack = matrixStack;
      this.submitNodeCollector = submitNodeCollector;
      this.floatValue = partialTick;
   }

   @Generated
   public PoseStack getMatrixStack() {
      return this.matrixStack;
   }

   @Generated
   public SubmitNodeCollector getSubmitNodeCollector() {
      return this.submitNodeCollector;
   }

   @Generated
   public float getFloatValue() {
      return this.floatValue;
   }
}
