package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Attacks only the living entity already selected by the normal crosshair.
 * Does not move the camera or change the client's reach.
 */
@Register(
        name = "TriggerBot",
        id = "trigger_bot",
        description = "Атакует только живую цель, уже выбранную обычным прицелом",
        category = Category.UTILS
)
public final class TriggerBot extends Module {
    private final SliderSetting range = add(new SliderSetting(
            "Дальность", "range", "Ограничена обычной дальностью взаимодействия",
            3.0, 2.0, 4.5, 0.1, "b"
    ));
    private final BooleanSetting playersOnly = add(new BooleanSetting(
            "Только игроки", "players_only", "Игнорировать мобов", false
    ));
    private final BooleanSetting pauseWhileUsingItem = add(new BooleanSetting(
            "Пауза при использовании", "pause_while_using_item",
            "Не атаковать во время еды, питья или блокирования", true
    ));
    private final BooleanSetting allowMultiplayer = add(new BooleanSetting(
            "Разрешить мультиплеер", "allow_multiplayer",
            "Разрешать этот модуль в сетевой игре только там, где он согласован с администрацией сервера", false
    ));

    @Override
    public void onTick() {
        if (!CombatAutomationGuard.canRun(allowMultiplayer)) return;
        if (pauseWhileUsingItem.get() && mc.player.isUsingItem()) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!target.isAlive() || target.isRemoved() || target.isInvisible()
                || target.isSpectator() || target == mc.player
                || !mc.player.hasLineOfSight(target)) {
            return;
        }
        if (playersOnly.get() && !(target instanceof Player)) return;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) return;

        double reach = Math.min(range.get().doubleValue(), CombatAutomationGuard.vanillaReach());
        if (mc.player.distanceToSqr(target) > reach * reach) return;
        if (mc.player.getAttackStrengthScale(0.5F) < 1.0F) return;

        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
    }
}
