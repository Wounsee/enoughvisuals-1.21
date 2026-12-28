package fun.enoughvisuals.mixins.minecraft.client;

import fun.enoughvisuals.systems.gps.GpsSystem;
import fun.enoughvisuals.systems.graffiti.GraffitiManager;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.utils.FastSearch;
import fun.enoughvisuals.systems.modules.modules.utils.FastSwap;
import fun.enoughvisuals.systems.modules.modules.utils.ItemSwap;
import fun.enoughvisuals.systems.modules.modules.utils.Macros;
import fun.enoughvisuals.systems.modules.modules.utils.SendCord;
import fun.enoughvisuals.systems.modules.modules.utils.SpecBind;
import fun.enoughvisuals.systems.modules.modules.visual.FreeLook;
import fun.enoughvisuals.systems.modules.modules.visual.Zoom;
import fun.enoughvisuals.systems.modules.modules.visual.WebPanels;
import fun.enoughvisuals.utils.system.BindKeyUtil;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseMixin {
    private static final boolean[] ENOUGH_BUTTONS_DOWN = new boolean[16];

    public static boolean enough$isMouseButtonDown(int button) {
        return button >= 0 && button < ENOUGH_BUTTONS_DOWN.length && ENOUGH_BUTTONS_DOWN[button];
    }

    @Redirect(method = "turnPlayer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;changeLookDirection(DD)V"))
    private void enough$redirectFreeLook(LocalPlayer player, double yawDelta, double pitchDelta) {
        WebPanels webPanels = WebPanels.getInstance();
        if (webPanels != null && webPanels.rotateWithMouse(yawDelta, pitchDelta)) return;
        if (webPanels != null && webPanels.isAddressEditing()) return;
        if (!FreeLook.handleLookDelta(yawDelta, pitchDelta)) {
            player.turn(yawDelta, pitchDelta);
        }
    }

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void enough$onMouseButton(long window, int button, int action, int mods, CallbackInfo ci) {
        if (button >= 0 && button < ENOUGH_BUTTONS_DOWN.length) {
            ENOUGH_BUTTONS_DOWN[button] = action != InputConstants.RELEASE;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;

        FreeLook.handleMouseButton(button, action);

        WebPanels webPanels = WebPanels.getInstance();
        if (client.gui.screen() == null && webPanels != null
                && webPanels.handleBrowserMouseButton(button, action)) {
            ci.cancel();
            return;
        }
        if (webPanels != null && (webPanels.isAddressEditing() || webPanels.isHovering())
                && client.gui.screen() == null) {
            ci.cancel();
            return;
        }

        if (action == InputConstants.PRESS && button == InputConstants.MOUSE_BUTTON_RIGHT
                && GraffitiManager.getInstance().deleteLookedAtOwn()) {
            ci.cancel();
            return;
        }

        int key = BindKeyUtil.mouseButtonToCode(button);
        if (GraffitiManager.getInstance().onKey(key, action)) {
            ci.cancel();
            return;
        }
        if (action != InputConstants.PRESS || client.gui.screen() != null) return;

        if (GpsSystem.getInstance().openGuiIfBound(key, client)) {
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

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        WebPanels webPanels = WebPanels.getInstance();
        if (webPanels != null && webPanels.isAddressEditing()) {
            ci.cancel();
            return;
        }
        boolean controlDown = InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
        if (webPanels != null && webPanels.scroll(vertical, controlDown)) {
            ci.cancel();
            return;
        }

        Zoom zoom = Zoom.getInstance();

        if (zoom != null && zoom.isZoomKeyHeld()) {
            zoom.onMouseScroll(vertical);
            ci.cancel();
        }
    }
}
