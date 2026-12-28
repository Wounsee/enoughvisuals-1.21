package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.visual.WorldTweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class BackgroundRendererMixin {

    @Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
    private static void enough$customFogColor(Camera camera,
                                              float tickDelta,
                                              ClientLevel world,
                                              int viewDistance,
                                              float skyDarkness,
                                              CallbackInfoReturnable<Vector4f> cir) {
        WorldTweaks customWorld = WorldTweaks.active();
        if (customWorld != null && customWorld.shouldApplyFog(camera, FogRenderer.FogMode.FOG_TERRAIN)) {
            cir.setReturnValue(customWorld.fogColorVector());
        }
    }

    @Inject(method = "setupFog", at = @At("RETURN"), cancellable = true)
    private static void enough$customFog(Camera camera,
                                         FogRenderer.FogMode fogType,
                                         Vector4f color,
                                         float viewDistance,
                                         boolean thickenFog,
                                         float tickDelta,
                                         CallbackInfoReturnable<FogParameters> cir) {
        WorldTweaks customWorld = WorldTweaks.active();
        if (customWorld != null && customWorld.shouldApplyFog(camera, fogType)) {
            cir.setReturnValue(customWorld.applyFog(cir.getReturnValue()));
        }
    }
}
