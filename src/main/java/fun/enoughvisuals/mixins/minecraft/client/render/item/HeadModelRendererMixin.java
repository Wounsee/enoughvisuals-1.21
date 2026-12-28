package fun.enoughvisuals.mixins.minecraft.client.render.item;

import fun.enoughvisuals.systems.modules.modules.utils.CustomSphereSkin;
import net.minecraft.client.renderer.special.SkullSpecialRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SkullSpecialRenderer.class)
public class HeadModelRendererMixin {

    @Inject(method = "extractArgument", at = @At("RETURN"), cancellable = true)
    private void enough$customSphereSkinProfile(ItemStack stack, CallbackInfoReturnable<ResolvableProfile> cir) {
        if (stack == null || stack.isEmpty() || stack.getItem() != Items.PLAYER_HEAD) {
            return;
        }

        ResolvableProfile profile = CustomSphereSkin.getActiveProfileForRender();
        if (profile != null) {
            cir.setReturnValue(profile);
        }
    }
}
