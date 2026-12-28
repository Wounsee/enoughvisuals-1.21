package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.ItemPhysics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {

    @Unique
    private boolean enoughvisuals$itemPhysicsPushed;

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void enoughvisuals$applyItemPhysics(ItemEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        ItemPhysics itemPhysics = ItemPhysics.INSTANCE;
        if (itemPhysics == null || !itemPhysics.isEnabled()) return;

        state.ageInTicks = 0.0f;
        state.bobOffset = 0.0f;
        matrices.pushPose();
        itemPhysics.applyTransform(matrices);
        enoughvisuals$itemPhysicsPushed = true;
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void enoughvisuals$popItemPhysics(ItemEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        if (!enoughvisuals$itemPhysicsPushed) return;

        enoughvisuals$itemPhysicsPushed = false;
        matrices.popPose();
    }
}
