package fun.enoughvisuals.mixins.minecraft.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.SwingAnimation;
import fun.enoughvisuals.systems.modules.modules.visual.ViewModel;
import fun.enoughvisuals.utils.render.ShaderHandsRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class HeldItemRendererMixin {

    @Unique
    private boolean enough$viewModelPushed = false;
    @Shadow
    public abstract void renderItem(LivingEntity entity, ItemStack item, ItemDisplayContext renderMode, boolean leftHanded, PoseStack matrices, MultiBufferSource vertexConsumers, int light);

    @Inject(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V", at = @At("HEAD"))
    private void enough$onRenderHandsHead(float tickDelta, PoseStack matrices, MultiBufferSource.BufferSource vertexConsumers, LocalPlayer player, int light, CallbackInfo ci) {
        ShaderHandsRenderer.captureBeforeHands();
    }

    @Inject(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V", at = @At("RETURN"))
    private void enough$onRenderHandsReturn(float tickDelta, PoseStack matrices, MultiBufferSource.BufferSource vertexConsumers, LocalPlayer player, int light, CallbackInfo ci) {
        ShaderHandsRenderer.captureAfterHands();
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void enough$onRenderFirstPersonItem(AbstractClientPlayer player, float tickDelta, float pitch, InteractionHand hand, float swingProgress, ItemStack item, float equipProgress, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        boolean isMainHand = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = isMainHand ? player.getMainArm() : player.getMainArm().getOpposite();

        SwingAnimation swing = SwingAnimation.INSTANCE;
        boolean useCustomSwing = swing != null
                && swing.isEnabled()
                && swing.shouldApplyAnimation(item);

        ViewModel viewModel = ViewModel.INSTANCE;
        boolean useViewModel = viewModel != null && viewModel.isEnabled();

        if (useCustomSwing) {
            ci.cancel();

            matrices.pushPose();
            try {
                if (useViewModel) {
                    viewModel.applyTransform(matrices, arm);
                }

                swing.applyTransform(matrices, swingProgress, arm);
                swing.applyHandOffset(matrices, arm);
                float enough$swingScale = swing.itemScale(arm);
                matrices.scale(enough$swingScale, enough$swingScale, enough$swingScale);

                if (!item.isEmpty()) {
                    boolean isRightArm = arm == HumanoidArm.RIGHT;
                    this.renderItem(
                            player,
                            item,
                            isRightArm ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                            !isRightArm,
                            matrices,
                            vertexConsumers,
                            light
                    );
                }
            } finally {
                matrices.popPose();
            }
            return;
        }

        if (useViewModel) {
            matrices.pushPose();
            viewModel.applyTransform(matrices, arm);
            enough$viewModelPushed = true;
        }
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void enough$onRenderFirstPersonItemReturn(AbstractClientPlayer player, float tickDelta, float pitch, InteractionHand hand, float swingProgress, ItemStack item, float equipProgress, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        if (enough$viewModelPushed) {
            enough$viewModelPushed = false;
            matrices.popPose();
        }
    }
}
