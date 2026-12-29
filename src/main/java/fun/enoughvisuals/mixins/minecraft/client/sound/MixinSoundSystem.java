package fun.enoughvisuals.mixins.minecraft.client.sound;

import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import fun.enoughvisuals.systems.modules.modules.utils.FakePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
public class MixinSoundSystem {
    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;", at = @At("HEAD"), cancellable = true)
    private void onPlaySound(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (sound != null && FakePlayer.shouldSuppressLocalAttackSound() && isAttackSound(sound.getIdentifier().getPath())) {
            cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
            return;
        }

        if (sound == null || NoRender.INSTANCE == null || !NoRender.INSTANCE.isEnabled()) return;

        String id = sound.getIdentifier().getPath();

        if (NoRender.INSTANCE.beaconSound.get() && id.contains("beacon")) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        if (NoRender.INSTANCE.phantomSound.get() && id.contains("phantom")) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        if (NoRender.INSTANCE.weatherSound.get() && (id.contains("rain") || id.contains("thunder"))) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }

    private static boolean isAttackSound(String id) {
        return id != null
                && id.startsWith("entity.player.attack.")
                && (id.endsWith("crit")
                || id.endsWith("knockback")
                || id.endsWith("nodamage")
                || id.endsWith("strong")
                || id.endsWith("sweep")
                || id.endsWith("weak"));
    }
}
