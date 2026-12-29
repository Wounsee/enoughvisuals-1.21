package fun.enoughvisuals.mixins.minecraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.HitColor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the configured hurt flash at the deferred model-submit point used by Minecraft 26.3. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererHitColorMixin {
    @Unique
    private boolean enough$hitColorHurt;

    @Inject(method = "submit", at = @At("HEAD"))
    private void enough$hitColorCaptureState(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        enough$hitColorHurt = state.hasRedOverlay;
        HitColor.setEntityHurt(state.hasRedOverlay);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void enough$hitColorClearState(
            LivingEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        enough$hitColorHurt = false;
        HitColor.setEntityHurt(false);
    }

    @ModifyArg(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"
            ),
            index = 6
    )
    private int enough$hitColorTint(int tintedColor) {
        HitColor module = HitColor.active();
        return module != null && module.shouldColorBody() && enough$hitColorHurt
                ? module.getHitColor() : tintedColor;
    }
}
