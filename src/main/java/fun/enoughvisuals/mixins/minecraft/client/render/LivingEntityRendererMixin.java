package fun.enoughvisuals.mixins.minecraft.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.emotions.EmotionWheelManager;
import fun.enoughvisuals.systems.emotions.render.EmotionAttachmentContext;
import fun.enoughvisuals.systems.emotions.render.EmotionPlayerModelScope;
import fun.enoughvisuals.systems.emotions.render.PulseEmotionRenderer;
import fun.enoughvisuals.systems.modules.modules.utils.CustomSphereSkin;
import fun.enoughvisuals.systems.modules.modules.visual.ChinaHat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.client.model.geom.PartPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks avatar rendering at the Minecraft 26.3 deferred submit boundary.
 *
 * <p>Pulse replaces the base skin submit with custom geometry. Vanilla feature layers
 * remain enabled and temporarily consume the same skinned pose for armor and held items.</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Unique
    private boolean enough$changedWornHeadProfile;

    @Unique
    private ResolvableProfile enough$originalWornHeadProfile;

    @WrapOperation(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"
            )
    )
    private void enough$submitPulseEmotion(
            SubmitNodeCollector collector,
            Model<?> submittedModel,
            Object renderState,
            PoseStack poseStack,
            RenderType renderType,
            int lightCoords,
            int overlayCoords,
            int tintedColor,
            UvMapping uvMapping,
            int outlineColor,
            Operation<Void> original
    ) {
        if (submittedModel instanceof PlayerModel
                && renderState instanceof AvatarRenderState avatarState
                && !avatarState.isInvisible
                && !avatarState.appearsGlowing()) {
            EmotionWheelManager manager = EmotionWheelManager.getInstance();
            EmotionWheelManager.RenderEmotion emotion = manager == null
                    ? null : manager.getRenderEmotion(avatarState);
            if (emotion != null && avatarState.skin != null && avatarState.skin.body() != null) {
                boolean submitted = PulseEmotionRenderer.render(
                        avatarState,
                        poseStack,
                        collector,
                        lightCoords,
                        overlayCoords,
                        avatarState.skin.body().texturePath(),
                        emotion.model(),
                        emotion.elapsedSeconds(),
                        emotion.blend()
                );
                if (submitted) return;
            }
        }

        original.call(collector, submittedModel, renderState, poseStack, renderType,
                lightCoords, overlayCoords, tintedColor, uvMapping, outlineColor);
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void enough$applyCustomSphereSkin(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        enough$changedWornHeadProfile = false;
        enough$originalWornHeadProfile = null;

        if (!(state instanceof AvatarRenderState avatarState)) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null
                || avatarState.id != client.player.getId()
                || avatarState.wornHeadType == null) {
            return;
        }

        ResolvableProfile profile = CustomSphereSkin.getActiveProfileForRender();
        if (profile != null) {
            enough$originalWornHeadProfile = avatarState.wornHeadProfile;
            enough$changedWornHeadProfile = true;
            avatarState.wornHeadProfile = profile;
        }
    }

    @Inject(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V",
                    shift = At.Shift.AFTER
            ),
            require = 0
    )
    private void enough$applyPulseAttachmentPose(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci,
            @Share("enough$emotionModelScope") LocalRef<EmotionPlayerModelScope> scopeRef
    ) {
        if (!(state instanceof AvatarRenderState avatarState)) return;

        LivingEntityRenderer<?, ?, ?> renderer = (LivingEntityRenderer<?, ?, ?>) (Object) this;
        if (!(renderer.getModel() instanceof PlayerModel playerModel)) return;

        EmotionWheelManager manager = EmotionWheelManager.getInstance();
        if (manager == null || manager.getRenderEmotion(avatarState) == null) return;

        EmotionPlayerModelScope scope = new EmotionPlayerModelScope();
        scope.captureTransforms(playerModel);
        PartPose rightArmBase = playerModel.rightArm.storePose();
        PartPose leftArmBase = playerModel.leftArm.storePose();

        var pose = manager.apply(
                avatarState,
                playerModel.head,
                playerModel.hat,
                playerModel.body,
                playerModel.rightArm,
                playerModel.leftArm,
                playerModel.rightLeg,
                playerModel.leftLeg
        );
        if (pose == null) {
            scope.restoreTransforms();
            return;
        }

        EmotionAttachmentContext.begin(playerModel, pose, rightArmBase, leftArmBase);
        scopeRef.set(scope);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void enough$restorePulseAttachmentPose(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci,
            @Share("enough$emotionModelScope") LocalRef<EmotionPlayerModelScope> scopeRef
    ) {
        EmotionPlayerModelScope scope = scopeRef.get();
        if (scope != null) {
            scope.restoreTransforms();
            EmotionAttachmentContext.clear();
            scopeRef.set(null);
        }

        if (enough$changedWornHeadProfile && state instanceof AvatarRenderState avatarState) {
            avatarState.wornHeadProfile = enough$originalWornHeadProfile;
        }
        enough$changedWornHeadProfile = false;
        enough$originalWornHeadProfile = null;
    }

    @Inject(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V",
                    shift = At.Shift.AFTER
            ),
            require = 0
    )
    private void enough$submitChinaHat(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        if (!(state instanceof AvatarRenderState avatarState)) {
            return;
        }

        LivingEntityRenderer<?, ?, ?> renderer = (LivingEntityRenderer<?, ?, ?>) (Object) this;
        if (renderer.getModel() instanceof PlayerModel playerModel) {
            ChinaHat.renderForPlayer(
                    avatarState,
                    playerModel,
                    poseStack,
                    submitNodeCollector,
                    avatarState.lightCoords
            );
        }
    }
}
