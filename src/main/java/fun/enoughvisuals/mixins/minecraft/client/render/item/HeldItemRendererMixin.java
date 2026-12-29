package fun.enoughvisuals.mixins.minecraft.client.render.item;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.SwingAnimation;
import fun.enoughvisuals.systems.modules.modules.visual.ViewModel;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies view-model and custom swing transforms at the new 26.3 first-person
 * submit boundary. The old ItemInHandRenderer immediate-buffer callbacks no
 * longer exist; the vanilla submitArmWithItem method still owns item extraction
 * and submits the resulting ItemStackRenderState to the deferred collector.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HeldItemRendererMixin {

    @Inject(
            method = "submitArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
                    shift = At.Shift.AFTER
            )
    )
    private void enough$applyViewModel(
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState state,
            float partialTicks,
            float xRot,
            InteractionHand hand,
            float attack,
            ItemStack itemStack,
            float inverseArmHeight,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords,
            CallbackInfo ci
    ) {
        if (playerState.avatarRenderState == null) {
            return;
        }

        ViewModel viewModel = ViewModel.INSTANCE;
        if (viewModel == null || !viewModel.isEnabled()) {
            return;
        }

        HumanoidArm arm = hand == InteractionHand.MAIN_HAND
                ? playerState.avatarRenderState.mainArm
                : playerState.avatarRenderState.mainArm.getOpposite();
        viewModel.applyTransform(poseStack, arm);
    }

    @WrapOperation(
            method = "submitArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"
            )
    )
    private void enough$replaceVanillaSwing(
            FirstPersonHandsAndItemsRenderer renderer,
            float animation,
            PoseStack poseStack,
            int invert,
            HumanoidArm arm,
            Operation<Void> original,
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState state,
            float partialTicks,
            float xRot,
            InteractionHand hand,
            float attack,
            ItemStack itemStack,
            float inverseArmHeight,
            PoseStack matrices,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords
    ) {
        SwingAnimation swing = SwingAnimation.INSTANCE;
        if (swing == null || !swing.isEnabled() || !swing.shouldApplyAnimation(itemStack)) {
            original.call(renderer, animation, poseStack, invert, arm);
            return;
        }

        swing.applyTransform(poseStack, animation, arm);
        swing.applyHandOffset(poseStack, arm);
        float scale = swing.itemScale(arm);
        poseStack.scale(scale, scale, scale);
    }
}
