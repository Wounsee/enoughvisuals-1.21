package fun.enoughvisuals.mixins.minecraft.client.network;

import fun.enoughvisuals.systems.modules.modules.utils.HitSound;
import fun.enoughvisuals.systems.modules.modules.utils.FakePlayer;
import fun.enoughvisuals.systems.modules.modules.utils.LockSlot;
import fun.enoughvisuals.systems.modules.modules.visual.HitParticles;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public class MixinClientPlayerEntity {

    @Inject(method = "swing", at = @At("HEAD"))
    private void onSwingHand(InteractionHand hand, CallbackInfo ci) {
        if (FakePlayer.shouldSuppressSwingHitModules()) return;
        if (net.minecraft.client.Minecraft.getInstance().hitResult instanceof EntityHitResult hitResult) {
            HitSound.playHit();
            HitParticles.onHit(hitResult.getEntity());
        }
    }

    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void onDropSelectedItem(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        LockSlot module = LockSlot.getInstance();
        LocalPlayer player = (LocalPlayer) (Object) this;

        if (module != null && module.isEnabled()) {
            // Проверяем выбранный слот в хотбаре
            if (module.isLocked(player.getInventory().getSelectedSlot())) {
                cir.setReturnValue(false); // Отменяем выбрасывание
            }
        }
    }
}
