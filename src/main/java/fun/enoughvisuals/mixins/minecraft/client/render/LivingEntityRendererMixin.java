package fun.enoughvisuals.mixins.minecraft.client.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.mixins.accessors.LivingEntityRendererAccessor;
import fun.enoughvisuals.systems.cosmetic.CosmeticBridge;
import fun.enoughvisuals.systems.emotions.EmotionWheelManager;
import fun.enoughvisuals.systems.emotions.render.BobjRig;
import fun.enoughvisuals.systems.emotions.render.EmotionAttachmentContext;
import fun.enoughvisuals.systems.emotions.render.EmotionPlayerModelScope;
import fun.enoughvisuals.systems.emotions.render.PulseEmotionRenderer;
import fun.enoughvisuals.systems.modules.modules.utils.CustomSphereSkin;
import fun.enoughvisuals.utils.render.ShaderEspRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.component.ResolvableProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    @Unique
    private boolean enough$customSphereSkinChangedHead;

    @Unique
    private ResolvableProfile enough$customSphereSkinOriginalHeadProfile;

    @Inject(
            method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
                    shift = At.Shift.BEFORE
            )
    )
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void enough$renderPulseEmotion(
            LivingEntityRenderState state,
            PoseStack matrices,
            MultiBufferSource vertexConsumers,
            int light,
            CallbackInfo ci,
            @Share("enough$emotionScope") LocalRef<EmotionPlayerModelScope> scopeRef
    ) {
        // Clear a stale scope defensively if another renderer aborted before reaching its tail.
        EmotionAttachmentContext.clear();
        if (!(state instanceof AvatarRenderState playerState)
                || playerState.isSpectator
                || playerState.isInvisibleToPlayer) return;

        EmotionWheelManager.RenderEmotion emotion = EmotionWheelManager.getInstance().getRenderEmotion(playerState);
        if (emotion == null) return;
        LivingEntityRenderer renderer = (LivingEntityRenderer) (Object) this;
        if (!(renderer.getModel() instanceof PlayerModel playerModel)) return;
        // Every Wounsee entry currently exposed by CosmeticCatalog is a full MODEL slot. A ready
        // avatar therefore owns the base body regardless of what its Lua script does with vanilla
        // visibility. Suppress both BOBJ and the vanilla base for this draw, leaving exactly the
        // already-rendered Figura body plus its normal feature layers.
        if (CosmeticBridge.hasRenderReadyAvatar(playerState)) {
            scopeRef.set(new EmotionPlayerModelScope());
            return;
        }
        // Preserve another integration's explicit core-part ownership as a final fallback.
        if (!EmotionPlayerModelScope.hasCompleteBase(playerModel)) return;

        float alpha = state.isInvisible ? 0.15f : 1.0f;
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0f);
        boolean rendered = PulseEmotionRenderer.render(
                playerState,
                matrices,
                vertexConsumers,
                light,
                overlay,
                renderer.getTextureLocation(state),
                emotion.model(),
                emotion.elapsedSeconds(),
                emotion.blend(),
                alpha
        );
        if (!rendered) return;

        // Apply the vanilla attachment proxy only after the BOBJ body actually rendered. Doing
        // this from PlayerEntityModel#setAngles affected Figura and every non-BOBJ render path.
        // Hat is already a child of head, so copying head into it would apply the transform twice.
        EmotionPlayerModelScope scope = new EmotionPlayerModelScope();
        scope.captureTransforms(playerModel);
        PartPose hatLocalTransform = playerModel.hat.storePose();
        PartPose rightArmBaseTransform = playerModel.rightArm.storePose();
        PartPose leftArmBaseTransform = playerModel.leftArm.storePose();
        BobjRig.Pose attachmentPose = EmotionWheelManager.getInstance().apply(
                playerState, playerModel.head, playerModel.hat,
                playerModel.body, playerModel.rightArm, playerModel.leftArm,
                playerModel.rightLeg, playerModel.leftLeg);
        playerModel.hat.loadPose(hatLocalTransform);
        EmotionAttachmentContext.begin(
                playerModel, attachmentPose, rightArmBaseTransform, leftArmBaseTransform);

        // Defer visibility mutation until the wrapped base draw itself. Other BEFORE hooks (for
        // example ShaderESP capture) must never observe an accidentally hidden player model.
        scopeRef.set(scope);
    }

    @WrapOperation(
            method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"
            )
    )
    private void enough$renderVanillaWithScopedVisibility(
            EntityModel<?> model,
            PoseStack matrices,
            VertexConsumer vertexConsumer,
            int light,
            int overlay,
            int color,
            Operation<Void> original,
            @Share("enough$emotionScope") LocalRef<EmotionPlayerModelScope> scopeRef
    ) {
        EmotionPlayerModelScope scope = scopeRef.get();
        if (scope != null && model instanceof PlayerModel playerModel) {
            scope.hideBase(playerModel);
        }
        try {
            original.call(model, matrices, vertexConsumer, light, overlay, color);
        } finally {
            if (scope != null) scope.restoreVisibility();
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("TAIL")
    )
    private void enough$restoreEmotionAttachmentProxy(
            LivingEntityRenderState state,
            PoseStack matrices,
            MultiBufferSource vertexConsumers,
            int light,
            CallbackInfo ci,
            @Share("enough$emotionScope") LocalRef<EmotionPlayerModelScope> scopeRef
    ) {
        EmotionPlayerModelScope scope = scopeRef.get();
        if (scope != null) {
            scope.restoreVisibility();
            scope.restoreTransforms();
            scopeRef.set(null);
        }
        EmotionAttachmentContext.clear();
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void enough$hideVanillaPlayer(EntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        enough$customSphereSkinChangedHead = false;
        enough$customSphereSkinOriginalHeadProfile = null;

        if (state instanceof AvatarRenderState playerState) {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || playerState.id != client.player.getId() || playerState.wornHeadType == null) {
                return;
            }

            ResolvableProfile profile = CustomSphereSkin.getActiveProfileForRender();
            if (profile != null) {
                enough$customSphereSkinOriginalHeadProfile = playerState.wornHeadProfile;
                enough$customSphereSkinChangedHead = true;
                playerState.wornHeadProfile = profile;
            }
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void enough$restoreCustomSphereSkinWornHead(EntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        if (!enough$customSphereSkinChangedHead || !(state instanceof AvatarRenderState playerState)) {
            return;
        }

        playerState.wornHeadProfile = enough$customSphereSkinOriginalHeadProfile;
        enough$customSphereSkinChangedHead = false;
        enough$customSphereSkinOriginalHeadProfile = null;
    }

    @Inject(
            method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
                    shift = At.Shift.BEFORE
            )
    )
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void enough$captureShaderEsp(
            net.minecraft.client.renderer.entity.state.LivingEntityRenderState state,
            PoseStack matrices,
            MultiBufferSource vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        LivingEntityRenderer livingRenderer = (LivingEntityRenderer) (Object) this;
        ShaderEspRenderer.captureLiving(
                state,
                matrices,
                (Model) livingRenderer.getModel(),
                ((LivingEntityRendererAccessor) livingRenderer).enoughvisuals$getFeatures(),
                livingRenderer.getTextureLocation(state)
        );
    }

    @Inject(
            method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"
            )
    )
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void enough$renderChinaHat(
            net.minecraft.client.renderer.entity.state.LivingEntityRenderState state,
            PoseStack matrices,
            MultiBufferSource vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        if (!(state instanceof AvatarRenderState playerState)) {
            return;
        }
        LivingEntityRenderer renderer = (LivingEntityRenderer) (Object) this;
        if (renderer.getModel() instanceof net.minecraft.client.model.PlayerModel playerModel) {
            fun.enoughvisuals.systems.modules.modules.visual.ChinaHat.renderForPlayer(
                    playerState, playerModel, matrices, vertexConsumers, light);
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("TAIL")
    )
    private void enough$drawHitRange(
            net.minecraft.client.renderer.entity.state.LivingEntityRenderState state,
            PoseStack matrices,
            MultiBufferSource vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        fun.enoughvisuals.systems.modules.modules.visual.HitRange config = fun.enoughvisuals.systems.modules.modules.visual.HitRange.getInstance();
        if (config == null || !config.isEnabled()) {
            return;
        }

        if (!(state instanceof AvatarRenderState playerState)) {
            return;
        }

        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        if (player.getId() == playerState.id) {
            return;
        }

        net.minecraft.world.phys.Vec3 pos = new net.minecraft.world.phys.Vec3(state.x, state.y, state.z);
        if (!pos.closerThan(player.position(), config.maxDistance.get())) {
            return;
        }

        if (config.nearestOnly.get()) {
            if (config.getNearest() == null || config.getNearest().getId() != playerState.id) {
                return;
            }
        }

        if (playerState.deathTime > 0.0f || playerState.isInvisibleToPlayer || playerState.bedOrientation != null) {
            return;
        }

        fun.enoughvisuals.utils.render.HitRangeCircleRenderer.drawCircle(matrices, vertexConsumers, playerState);
    }
}
