package fun.enoughvisuals.mixins.minecraft.entity;

import fun.enoughvisuals.systems.modules.modules.visual.SwingAnimation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntitySwingMixin {

    @Inject(method = "getModifiedSwingDuration", at = @At("RETURN"), cancellable = true)
    private void enough$replaceSwingSpeed(SwingAnimation animation, CallbackInfoReturnable<Integer> cir) {
        SwingAnimation module = SwingAnimation.INSTANCE;
        if (module == null || !module.isEnabled()) return;

        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof LocalPlayer)) return;

        ItemStack stack = self.getMainHandItem();
        if (!module.shouldApplyAnimation(stack)) return;

        int original = cir.getReturnValue();
        int modified = Math.max(1, (int) (original / module.getSpeedMultiplier()));
        cir.setReturnValue(modified);
    }
}
