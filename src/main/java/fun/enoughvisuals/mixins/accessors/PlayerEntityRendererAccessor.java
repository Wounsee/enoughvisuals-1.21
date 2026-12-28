package fun.enoughvisuals.mixins.accessors;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PlayerRenderer.class)
public interface PlayerEntityRendererAccessor {

    @Invoker("renderRightHand")
    void enoughvisuals$renderRightArm(PoseStack matrices, MultiBufferSource vertexConsumers, int light, ResourceLocation skinTexture, boolean slim);

    @Invoker("renderLeftHand")
    void enoughvisuals$renderLeftArm(PoseStack matrices, MultiBufferSource vertexConsumers, int light, ResourceLocation skinTexture, boolean slim);
}
