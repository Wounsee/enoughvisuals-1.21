package fun.enoughvisuals.mixins.minecraft.client.network;

import fun.enoughvisuals.systems.modules.modules.visual.TotemTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPlayNetworkHandlerMixin {

    @Shadow
    private ClientLevel level;

    @Inject(method = "handleEntityEvent", at = @At("HEAD"))
    private void enough$captureTotemPop(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        if (packet.getEventId() != TotemTracker.STATUS_USE_TOTEM) {
            return;
        }
        TotemTracker tracker = TotemTracker.getInstance();
        if (tracker == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            return;
        }
        ClientLevel w = this.level;
        if (w == null) {
            return;
        }
        Entity entity = packet.getEntity(w);
        if (entity instanceof LivingEntity living) {
            tracker.recordTotemUse(living);
        }
    }
}
