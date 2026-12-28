package fun.enoughvisuals.mixins.minecraft.client.particle;

import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import fun.enoughvisuals.systems.modules.modules.visual.HitParticles;
import fun.enoughvisuals.systems.modules.modules.utils.Optimization;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class MixinParticleManager {
    @Inject(method = "destroy", at = @At("HEAD"), cancellable = true)
    private void onAddBlockBreakParticles(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.breakParticles.get()) {
            ci.cancel();
        }
    }

    @Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;)V", at = @At("HEAD"), cancellable = true)
    private void onAddCritEmitter(Entity entity, ParticleOptions parameters, CallbackInfo ci) {
        if (isCritSuppressed(parameters)) {
            ci.cancel();
        }
    }

    @Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V", at = @At("HEAD"), cancellable = true)
    private void onAddCritEmitter(Entity entity, ParticleOptions parameters, int maxAge, CallbackInfo ci) {
        if (isCritSuppressed(parameters)) {
            ci.cancel();
        }
    }

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void onAddCritParticle(ParticleOptions parameters, double x, double y, double z, double velocityX, double velocityY, double velocityZ, CallbackInfoReturnable<Particle> cir) {
        if (isCritSuppressed(parameters)) {
            cir.setReturnValue(null);
            return;
        }
        if (!Optimization.shouldSpawnParticle(x, y, z)) {
            cir.setReturnValue(null);
        }
    }

    private boolean isCritSuppressed(ParticleOptions parameters) {
        return HitParticles.shouldDisableCritParticles() && parameters == ParticleTypes.CRIT;
    }
}
