package fun.enoughvisuals.mixins.minecraft.client.render;

import fun.enoughvisuals.systems.modules.modules.visual.Ambience;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WeatherEffectRenderer.class)
public class WeatherRenderingMixin {

    @Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
    private void onGetPrecipitationAt(Level world, BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        Ambience ambience = Ambience.INSTANCE;
        if (ambience == null || !ambience.isEnabled()) {
            return;
        }

        if (ambience.shouldSnow()) {
            cir.setReturnValue(Biome.Precipitation.SNOW);
        } else if (ambience.rain.get()) {
            cir.setReturnValue(Biome.Precipitation.RAIN);
        }
    }
}
