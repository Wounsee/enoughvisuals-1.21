package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import fun.enoughvisuals.utils.render.blur.GlassUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import fun.enoughvisuals.ui.mainmenu.MenuBackgroundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenBackgroundMixin {
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void enough$skipInGameScreenBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (enough$useSelectedMenuBackground()) {
            Minecraft client = Minecraft.getInstance();
            MenuBackgroundManager.initialize(client);
            MenuBackgroundManager.drawSelectedBackground(context,
                    client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
            ci.cancel();
            return;
        }
        if (enough$hasWorld()) {
            enough$drawBlurredBackground(context);
            ci.cancel();
        }
    }

    @Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void enough$skipInGameGradient(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (enough$hasWorld()) {
            enough$drawBlurredBackground(context);
            ci.cancel();
        }
    }

    private boolean enough$hasWorld() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.level != null
                && !(client.gui.screen() instanceof AbstractContainerScreen<?>);
    }

    private boolean enough$useSelectedMenuBackground() {
        Minecraft client = Minecraft.getInstance();
        Screen screen = (Screen) (Object) this;
        return client != null && client.level == null && client.getWindow() != null
                && (screen instanceof OptionsScreen || screen instanceof OptionsSubScreen);
    }

    private void enough$drawBlurredBackground(GuiGraphicsExtractor context) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }
        GlassUtil.drawScreenBackgroundBlur(context,
                client.getWindow().getGuiScaledWidth(),
                client.getWindow().getGuiScaledHeight());
    }
}
