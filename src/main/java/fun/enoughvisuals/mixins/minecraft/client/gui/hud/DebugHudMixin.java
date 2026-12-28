package fun.enoughvisuals.mixins.minecraft.client.gui.hud;

import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.gui.GuiGraphicsExtractorExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DebugScreenOverlay.class)
public class DebugHudMixin {

    @Shadow
    private boolean renderDebug;

    @Unique
    private boolean enough$leftTransform;

    @Unique
    private boolean enough$rightTransform;

    @Inject(method = "toggleOverlay", at = @At("RETURN"))
    private void enough$debugHudToggled(CallbackInfo ci) {
        Animations.markDebugHudToggled(renderDebug);
    }

    @Inject(method = "showDebugScreen", at = @At("HEAD"), cancellable = true)
    private void enough$keepDebugHudDuringClose(CallbackInfoReturnable<Boolean> cir) {
        Animations animations = Animations.active();
        if (animations != null && animations.debugHudAnimation.get() && animations.shouldRenderDebugHud()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "drawGameInformation", at = @At("HEAD"))
    private void enough$pushLeftDebugAnimation(GuiGraphicsExtractor context, CallbackInfo ci) {
        enough$leftTransform = false;
        Animations animations = Animations.active();
        if (animations == null || !animations.debugHudAnimation.get()) return;

        float progress = RenderUtil.easeOutCubic(animations.debugHudProgress());
        if (progress >= 0.999f) return;

        context.pose().pushPose();
        context.pose().translate((1f - progress) * -(context.guiWidth() * 0.45f + 32f), 0f, 0f);
        enough$leftTransform = true;
    }

    @Inject(method = "drawGameInformation", at = @At("RETURN"))
    private void enough$popLeftDebugAnimation(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (!enough$leftTransform) return;
        context.pose().popPose();
        enough$leftTransform = false;
    }

    @Inject(method = "drawSystemInformation", at = @At("HEAD"))
    private void enough$pushRightDebugAnimation(GuiGraphicsExtractor context, CallbackInfo ci) {
        enough$rightTransform = false;
        Animations animations = Animations.active();
        if (animations == null || !animations.debugHudAnimation.get()) return;

        float progress = RenderUtil.easeOutCubic(animations.debugHudProgress());
        if (progress >= 0.999f) return;

        context.pose().pushPose();
        context.pose().translate((1f - progress) * (context.guiWidth() * 0.45f + 32f), 0f, 0f);
        enough$rightTransform = true;
    }

    @Inject(method = "drawSystemInformation", at = @At("RETURN"))
    private void enough$popRightDebugAnimation(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (!enough$rightTransform) return;
        context.pose().popPose();
        enough$rightTransform = false;
    }
}
