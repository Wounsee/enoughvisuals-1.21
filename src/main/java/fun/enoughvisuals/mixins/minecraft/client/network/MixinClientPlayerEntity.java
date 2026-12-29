package fun.enoughvisuals.mixins.minecraft.client.network;

import fun.enoughvisuals.systems.modules.modules.utils.FakePlayer;
import fun.enoughvisuals.systems.modules.modules.utils.HitSound;
import fun.enoughvisuals.systems.modules.modules.visual.HitParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class MixinClientPlayerEntity {

    @Inject(
            method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z",
            at = @At("HEAD")
    )
    private void enough$onLocalPlayerSwing(
            InteractionHand hand,
            SwingAnimation animation,
            boolean sendToSwingingEntity,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!((Object) this instanceof LocalPlayer)) return;
        if (FakePlayer.shouldSuppressSwingHitModules()) return;
        if (Minecraft.getInstance().hitResult instanceof EntityHitResult hitResult) {
            HitSound.playHit();
            HitParticles.onHit(hitResult.getEntity());
        }
    }
}
