package fun.enoughvisuals.mixins.minecraft.client;

import fun.enoughvisuals.mixins.accessors.GameOptionsAccessor;
import fun.enoughvisuals.systems.gps.GpsSystem;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.utils.FastSearch;
import fun.enoughvisuals.systems.modules.modules.utils.FastSwap;
import fun.enoughvisuals.systems.modules.modules.utils.ItemSwap;
import fun.enoughvisuals.systems.modules.modules.utils.Macros;
import fun.enoughvisuals.systems.modules.modules.utils.SendCord;
import fun.enoughvisuals.systems.modules.modules.utils.SpecBind;
import fun.enoughvisuals.ui.clickgui.MenuScreen;
import fun.enoughvisuals.utils.sound.EnoughSoundPlayer;
import fun.enoughvisuals.systems.emotions.EmotionWheelManager;
import fun.enoughvisuals.systems.graffiti.GraffitiManager;
import fun.enoughvisuals.systems.modules.modules.visual.WebPanels;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.Minecraft;

@Mixin(KeyboardHandler.class)
public abstract class KeyInputMixin {

    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void enough$onKey(long window, int action, KeyEvent event, CallbackInfo ci) {
        int key = event.key();
        int scancode = event.keycode();
        int modifiers = event.modifiers();
        WebPanels webPanels = WebPanels.getInstance();
        if (webPanels != null && minecraft.gui.screen() == null && webPanels.handleRotationKey(key)) {
            ci.cancel();
            return;
        }
        if (webPanels != null && webPanels.isBrowserFocused()) {
            if (webPanels.forwardKeySafe(key, scancode, modifiers, action)) {
                ci.cancel();
                return;
            }
        }
        if (key >= 0 && EmotionWheelManager.getInstance().onKey(key, action)) {
            ci.cancel();
            return;
        }
        if (key >= 0 && GraffitiManager.getInstance().onKey(key, action)) {
            ci.cancel();
            return;
        }
        if (action != InputConstants.PRESS) return;
        if (key < 0) return;

        if (key == InputConstants.KEY_F11) {
            enough$forceCurrentFullscreenMode();
        }

        if (key == InputConstants.KEY_RSHIFT) {
            if (minecraft.gui.screen() == null) {
                EnoughSoundPlayer.playMenuOpen();
                minecraft.gui.setScreen(new MenuScreen());
            }
            return;
        }

        if (minecraft.gui.screen() == null) {
            if (GpsSystem.getInstance().openGuiIfBound(key, minecraft)) {
                return;
            }
            FastSearch.onKey(key);
            Macros.onKey(key);
            FastSwap.onKey(key);
            ItemSwap.onKey(key);
            SpecBind.onKey(key);
            SendCord.onKey(key);
            ModuleManager.getInstance().onKeyPress(key);
        }
    }

    private void enough$forceCurrentFullscreenMode() {
        try {
            ((GameOptionsAccessor) minecraft.options).enoughvisuals$setFullscreenResolution("");
            minecraft.getWindow().setPreferredFullscreenVideoMode(Optional.empty());
            minecraft.options.save();
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void enough$onChar(long window, CharacterEvent event, CallbackInfo ci) {
        int codepoint = event.codepoint();
        int modifiers = 0;
        WebPanels webPanels = WebPanels.getInstance();
        if (webPanels != null && webPanels.isBrowserFocused()) {
            webPanels.forwardChar(codepoint, modifiers);
            ci.cancel();
        }
    }
}
