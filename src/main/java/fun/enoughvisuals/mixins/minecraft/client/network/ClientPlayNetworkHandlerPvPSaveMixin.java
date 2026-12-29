package fun.enoughvisuals.mixins.minecraft.client.network;

import fun.enoughvisuals.systems.modules.modules.utils.PvPSave;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPlayNetworkHandlerPvPSaveMixin {

    @Inject(method = "handleDamageEvent", at = @At("HEAD"))
    private void enough$confirmPlayerDamage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        PvPSave.confirmDamage(packet.entityId(), packet.sourceCauseId());
    }

    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void enough$protectPvPCommand(String command, CallbackInfo ci) {
        if (PvPSave.blockCommand(command)) {
            ci.cancel();
        }
    }
}
