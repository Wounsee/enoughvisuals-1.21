package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.visual.FreeLook;
import fun.enoughvisuals.systems.modules.modules.visual.NoFluid;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Redirect(method = "setup",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
    private void enough$applyFreeLookRotation(Camera camera, float yaw, float pitch) {
        if (FreeLook.isActive()) {
            setRotation(FreeLook.cameraYaw(), FreeLook.cameraPitch());
        } else {
            setRotation(yaw, pitch);
        }
    }

    @Inject(method = "setup", at = @At("HEAD"))
    private void enough$updatePerspectiveAnimation(BlockGetter area, Entity focusedEntity,
                                                   boolean thirdPerson, boolean inverseView,
                                                   float tickDelta, CallbackInfo ci) {
        Animations animations = Animations.active();
        if (animations != null && animations.perspectiveAnimation.get()) {
            animations.updatePerspective(thirdPerson);
        }
    }

    @ModifyArg(method = "setup",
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
