package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.visual.WorldTweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class BackgroundRendererMixin {

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void enough$customFog(Camera camera,
                                  int renderDistanceInChunks,
                                  DeltaTracker deltaTracker,
                                  float darkenWorldAmount,
                                  ClientLevel level,
                                  CallbackInfoReturnable<FogData> cir) {
        WorldTweaks customWorld = WorldTweaks.active();
        FogData fog = cir.getReturnValue();
        if (customWorld != null && customWorld.shouldApplyFog(camera) && fog != null) {
            customWorld.applyFog(fog);
        }
    }
}
