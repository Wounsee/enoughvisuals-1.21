package fun.enoughvisuals.mixins.minecraft.client.render;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.emotions.render.EmotionAttachmentContext;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Substitutes the lower BOBJ arm only while vanilla builds a held-item matrix. */
@Mixin(PlayerModel.class)
public abstract class PlayerEntityModelHeldItemMixin {
    @Inject(method = "translateToHand", at = @At("HEAD"))
    private void enough$useEmotionForearm(
            AvatarRenderState state,
            HumanoidArm arm,
            PoseStack matrices,
            CallbackInfo ci,
            @Share("enough$handScope") LocalRef<EmotionAttachmentContext.HandScope> scopeRef
    ) {
        scopeRef.set(EmotionAttachmentContext.beginHand((PlayerModel) (Object) this, arm));
    }

    @Inject(method = "translateToHand", at = @At("RETURN"))
    private void enough$restoreUpperArm(
            AvatarRenderState state,
            HumanoidArm arm,
            PoseStack matrices,
            CallbackInfo ci,
            @Share("enough$handScope") LocalRef<EmotionAttachmentContext.HandScope> scopeRef
    ) {
        EmotionAttachmentContext.HandScope scope = scopeRef.get();
        if (scope != null) scope.restore();
        scopeRef.set(null);
    }
}
