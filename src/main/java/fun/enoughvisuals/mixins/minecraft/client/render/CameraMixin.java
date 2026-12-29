package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.visual.NoFluid;
import fun.enoughvisuals.systems.modules.modules.visual.Zoom;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void enough$updatePerspectiveAnimation(CameraRenderState cameraState,
                                                   DeltaTracker deltaTracker,
                                                   CallbackInfo ci) {
        Animations animations = Animations.active();
        Minecraft client = Minecraft.getInstance();
        if (animations != null && animations.perspectiveAnimation.get()
                && client != null && client.options != null) {
            animations.updatePerspective(!client.options.getCameraType().isFirstPerson());
        }
    }

    @ModifyArg(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"),
            index = 0)
    private float enough$animatePerspectiveDistance(float distance) {
        Animations animations = Animations.active();
        Minecraft client = Minecraft.getInstance();
        if (animations == null || !animations.perspectiveAnimation.get()
                || client == null || client.options == null
                || client.options.getCameraType().isFirstPerson()) {
            return distance;
        }
        return animations.perspectiveDistance(distance);
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void enough$applyZoom(CallbackInfoReturnable<Float> cir) {
        Zoom zoom = Zoom.getInstance();
        if (zoom != null) {
            cir.setReturnValue(cir.getReturnValue() * zoom.getFovMultiplier(1.0f));
        }
    }

    @Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true)
    private void enough$rewriteSubmersionType(CallbackInfoReturnable<FogType> cir) {
        NoFluid mod = NoFluid.getInstance();
        if (mod == null || !mod.isEnabled()) {
            return;
        }
        FogType type = cir.getReturnValue();
        if (type == FogType.WATER && mod.shouldHideWater()) {
            cir.setReturnValue(FogType.NONE);
        } else if (type == FogType.LAVA && mod.shouldHideLava()) {
            cir.setReturnValue(FogType.NONE);
        }
    }
}
