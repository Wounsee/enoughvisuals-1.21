package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.ItemPhysics;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {

    @Unique
    private boolean enoughvisuals$itemPhysicsPushed;

    @Inject(method = "submit", at = @At("HEAD"))
    private void enoughvisuals$applyItemPhysics(
            ItemEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        enoughvisuals$itemPhysicsPushed = false;
        ItemPhysics itemPhysics = ItemPhysics.INSTANCE;
        if (itemPhysics == null || !itemPhysics.isEnabled()) return;

        state.ageInTicks = 0.0f;
        state.bobOffset = 0.0f;
        poseStack.pushPose();
        itemPhysics.applyTransform(poseStack);
        enoughvisuals$itemPhysicsPushed = true;
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void enoughvisuals$popItemPhysics(
            ItemEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        if (!enoughvisuals$itemPhysicsPushed) return;

        enoughvisuals$itemPhysicsPushed = false;
        poseStack.popPose();
    }
}
