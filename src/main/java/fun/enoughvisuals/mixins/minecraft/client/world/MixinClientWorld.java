package fun.enoughvisuals.mixins.minecraft.client.world;

import fun.enoughvisuals.systems.modules.modules.utils.FakePlayer;
import fun.enoughvisuals.systems.modules.modules.utils.HitSound;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class MixinClientWorld {

    @Inject(method = "playSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZJ)V", at = @At("HEAD"), cancellable = true)
    private void onPlaySound(double x, double y, double z, SoundEvent sound, net.minecraft.sounds.SoundSource category, float volume, float pitch, boolean useDistance, long seed, CallbackInfo ci) {
        if (FakePlayer.shouldSuppressLocalAttackSound() && isAttackSound(sound)) {
            ci.cancel();
            return;
        }

        if (HitSound.INSTANCE != null
                && HitSound.INSTANCE.isEnabled()
                && HitSound.INSTANCE.shouldReplaceCrit()
                && isAttackSound(sound)) {
            ci.cancel();
        }
    }

    private static boolean isAttackSound(SoundEvent sound) {
        return sound == SoundEvents.PLAYER_ATTACK_CRIT
                || sound == SoundEvents.PLAYER_ATTACK_KNOCKBACK
                || sound == SoundEvents.PLAYER_ATTACK_NODAMAGE
                || sound == SoundEvents.PLAYER_ATTACK_STRONG
                || sound == SoundEvents.PLAYER_ATTACK_SWEEP
                || sound == SoundEvents.PLAYER_ATTACK_WEAK;
    }
}
