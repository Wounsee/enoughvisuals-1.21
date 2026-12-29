package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

/**
 * Practice-oriented target cycling using ordinary vanilla client attacks.
 * No reach extension, hidden rotations, or anti-cheat evasion.
 */
@Register(
        name = "KillAura",
        id = "kill_aura",
        description = "Автоматическая атака ближайшей видимой цели в обычной дальности удара",
        category = Category.UTILS
)
public final class KillAura extends Module {
    private final SliderSetting range = add(new SliderSetting(
            "Дальность", "range", "Не может превышать обычную дальность взаимодействия клиента",
            3.0, 2.0, 4.5, 0.1, "b"
    ));
    private final ModeSetting targetType = add(new ModeSetting(
            "Цели", "targets", "Какие существа могут быть выбраны",
            "Монстры", "Игроки", "Монстры", "Все живые"
    ));
    private final BooleanSetting pauseWhileUsingItem = add(new BooleanSetting(
            "Пауза при использовании", "pause_while_using_item",
            "Не атаковать, пока игрок ест, пьёт или блокирует", true
    ));
    private final BooleanSetting allowMultiplayer = add(new BooleanSetting(
            "Разрешить мультиплеер", "allow_multiplayer",
            "Разрешать этот модуль в сетевой игре только там, где он согласован с администрацией сервера", false
    ));

    private LivingEntity target;

    @Override
    public void onTick() {
        target = null;
        if (!CombatAutomationGuard.canRun(allowMultiplayer)) return;
        if (pauseWhileUsingItem.get() && mc.player.isUsingItem()) return;

        double reach = Math.min(range.get().doubleValue(), CombatAutomationGuard.vanillaReach());
        if (reach <= 0.0) return;
        double reachSqr = reach * reach;

        target = mc.level.getEntitiesOfClass(
                        LivingEntity.class,
                        mc.player.getBoundingBox().inflate(reach),
                        this::isValidTarget
                )
                .stream()
                .filter(entity -> mc.player.distanceToSqr(entity) <= reachSqr)
                .min((a, b) -> Double.compare(mc.player.distanceToSqr(a), mc.player.distanceToSqr(b)))
                .orElse(null);

        if (target == null || mc.player.getAttackStrengthScale(0.5F) < 1.0F) return;

        // Uses the standard client attack method; the server applies its
        // ordinary reach, cooldown and combat validation.
        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().getAttackAnimation(), false);
    }

    private boolean isValidTarget(LivingEntity entity) {
        if (entity == null || entity == mc.player || !entity.isAlive() || entity.isRemoved()
                || entity.isInvisible() || entity.isSpectator()
                || !mc.player.hasLineOfSight(entity)) {
            return false;
        }
        if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }

        return switch (targetType.get()) {
            case "Игроки" -> entity instanceof Player;
            case "Монстры" -> entity instanceof Monster;
            default -> true;
        };
    }

    @Override
    protected void onDisable() {
        target = null;
    }
}
