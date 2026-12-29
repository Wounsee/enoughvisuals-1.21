package fun.enoughvisuals.mixins.minecraft.client;

import fun.enoughvisuals.systems.modules.modules.utils.PvPSave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftClientPvPSaveMixin {

    @Inject(method = "stop", at = @At("HEAD"), cancellable = true)
    private void enough$confirmScheduledStop(CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        Screen previous = client.gui.screen();
        if (PvPSave.requestExit(previous, () -> client.stop())) {
            ci.cancel();
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"), cancellable = true)
    private void enough$confirmDisconnect(Screen disconnectionScreen, boolean keepResourcePacks, CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        Screen previous = client.gui.screen();
        if (PvPSave.requestExit(previous, () -> client.disconnect(new net.minecraft.client.gui.screens.TitleScreen(), false))) {
            ci.cancel();
        }
    }
}
