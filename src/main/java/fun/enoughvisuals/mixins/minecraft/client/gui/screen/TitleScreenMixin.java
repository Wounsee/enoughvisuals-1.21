package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import fun.enoughvisuals.ui.screen.CustomMainMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void enoughvisuals$replaceTitleScreen(CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.gui.screen() instanceof TitleScreen) {
            client.gui.setScreen(new CustomMainMenuScreen());
        }
    }
}
