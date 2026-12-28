package fun.enoughvisuals.mixins.minecraft.entity;

import fun.enoughvisuals.systems.modules.modules.visual.JumpEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import fun.enoughvisuals.systems.modules.modules.visual.JumpCircle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityJumpMixin {

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void enough$onJump(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof LocalPlayer clientPlayer)) return;
        if (Minecraft.getInstance().player != clientPlayer) return;
        JumpEffect.onLocalPlayerJump();
        JumpCircle.onLocalPlayerJump();
        fun.enoughvisuals.systems.modules.modules.visual.JumpCube.onPlayerJump();
    }
}
