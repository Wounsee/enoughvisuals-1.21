package fun.enoughvisuals.mixins.minecraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.utils.CustomSphereSkin;
import fun.enoughvisuals.systems.modules.modules.visual.ChinaHat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.item.component.ResolvableProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks player/avatar rendering at the 26.3 deferred submit boundary.
 *
 * <p>The old renderer.render(..., MultiBufferSource, ...) callback no longer exists in 26.3.
 * Model geometry is submitted before it is drawn, so effects that need extra geometry are
 * submitted through SubmitNodeCollector after the player model has extracted its animation.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Unique
    private boolean enough$changedWornHeadProfile;

    @Unique
    private ResolvableProfile enough$originalWornHeadProfile;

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

    @Inject(method = "submit", at = @At("RETURN"))
    private void enough$restoreCustomSphereSkin(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        if (enough$changedWornHeadProfile && state instanceof AvatarRenderState avatarState) {
            avatarState.wornHeadProfile = enough$originalWornHeadProfile;
        }
        enough$changedWornHeadProfile = false;
        enough$originalWornHeadProfile = null;
    }
}
