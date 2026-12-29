package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.utils.Optimization;
import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import fun.enoughvisuals.systems.webpanel.MinecraftVirtualCamera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void enough$skipOptimizedFrame(CallbackInfo ci) {
        if (!Optimization.shouldRenderFrame()) ci.cancel();
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V",
            shift = At.Shift.AFTER))
    private void enough$captureMinecraftWorld(CallbackInfo ci) {
        MinecraftVirtualCamera.captureFrame(false);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void enough$captureMinecraftGui(CallbackInfo ci) {
        MinecraftVirtualCamera.captureFrame(true);
    }

    @Inject(method = "getProjectionMatrix", at = @At("HEAD"), cancellable = true)
    private void onGetBasicProjectionMatrix(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
        AspectRatio module = ModuleManager.getInstance().get(AspectRatio.class);

        if (module != null && module.isEnabled()) {
            Matrix4f matrix4f = new Matrix4f();

            float customRatio = module.getRatio();

            float fovRadians = fovDegrees * ((float)Math.PI / 180F);

            matrix4f.perspective(fovRadians, customRatio, 0.05F, this.getDepthFar());

            cir.setReturnValue(matrix4f);
        }
    }
}
