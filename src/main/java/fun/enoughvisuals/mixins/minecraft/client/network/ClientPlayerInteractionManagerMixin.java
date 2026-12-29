package fun.enoughvisuals.mixins.minecraft.client.network;

import fun.enoughvisuals.systems.modules.modules.utils.LockSlot;
import fun.enoughvisuals.systems.modules.modules.utils.PvPSave;
import fun.enoughvisuals.systems.modules.modules.utils.FakePlayer;
import fun.enoughvisuals.systems.modules.modules.utils.TrapTimer;
import fun.enoughvisuals.systems.modules.modules.visual.HealthIndicator;
import fun.enoughvisuals.systems.modules.modules.visual.AttackEffect;
import fun.enoughvisuals.systems.modules.modules.visual.TargetESP;
import fun.enoughvisuals.utils.sound.CombatSoundService;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class ClientPlayerInteractionManagerMixin {

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void enough$recordPlayerAttack(Player player, Entity target, CallbackInfo ci) {
        AttackEffect.onAttack(target);
        if (FakePlayer.handleLocalAttack(target)) {
            ci.cancel();
            return;
        }
        PvPSave.recordAttack(target);
        CombatSoundService.recordAttackTarget(target);
        TargetESP.onAttackAttempt(target);

        if (target instanceof Player victim) {
            HealthIndicator indicator = HealthIndicator.getInstance();
            if (indicator != null) {
                indicator.recordAttack(victim);
            }
        }
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void enough$onInteractItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        TrapTimer trapTimer = TrapTimer.getInstance();
        if (trapTimer != null) {
            trapTimer.onItemUse(player, hand);
        }
    }

    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void onClickSlot(int syncId, int slotId, int button, ContainerInput actionType, Player player, CallbackInfo ci) {
        LockSlot module = LockSlot.getInstance();
        if (module != null && module.isEnabled() && player.containerMenu != null) {

            // 1. Блокируем перенос кнопками 1-9 (Свап предметов)
            if (actionType == ContainerInput.SWAP) {
                if (module.isLocked(button)) {
                    ci.cancel();
                    return;
                }
            }

            // 2. Блокируем обычные клики мышкой
            if (slotId >= 0 && slotId < player.containerMenu.slots.size()) {
                Slot slot = player.containerMenu.getSlot(slotId);

                // Проверяем через наш метод-распаковщик
                int trueIndex = module.getTruePlayerSlotIndex(slot);
                if (trueIndex != -1 && module.isLocked(trueIndex)) {
                    ci.cancel();
                }
            }
        }
    }
}
