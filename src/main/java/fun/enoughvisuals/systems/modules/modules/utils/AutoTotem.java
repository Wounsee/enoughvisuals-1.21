package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.player.ClientActionUtil;
import net.minecraft.world.item.Items;

/**
 * Moves a totem from the player's own inventory to the offhand using
 * ordinary container clicks. It never fabricates items or packets.
 */
@Register(
        name = "AutoTotem",
        id = "auto_totem",
        description = "Автоматически помещает тотем из инвентаря в свободную левую руку",
        category = Category.UTILS
)
public final class AutoTotem extends Module {
    private final SliderSetting emergencyHealth = add(new SliderSetting(
            "Порог HP", "emergency_health", "Разрешить замену другого предмета в левой руке ниже этого HP",
            6.0, 1.0, 20.0, 1.0
    ));
    private final BooleanSetting replaceOffhand = add(new BooleanSetting(
            "Заменять предмет в руке", "replace_offhand",
            "Менять предмет в левой руке на тотем только при критически низком HP", false
    ));
    private final BooleanSetting allowMultiplayer = add(new BooleanSetting(
            "Разрешить мультиплеер", "allow_multiplayer",
            "Разрешать этот модуль в сетевой игре только там, где он согласован с администрацией сервера", false
    ));

    private long lastSwapMs;

    @Override
    public void onTick() {
        if (!CombatAutomationGuard.canRun(allowMultiplayer)) return;
        if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;

        boolean offhandEmpty = mc.player.getOffhandItem().isEmpty();
        boolean emergency = replaceOffhand.get() && mc.player.getHealth() <= emergencyHealth.get().floatValue();
        if (!offhandEmpty && !emergency) return;

        // Avoid issuing repeated inventory actions while the inventory update
        // is travelling between client and server.
        long now = System.currentTimeMillis();
        if (now - lastSwapMs < 350L) return;

        for (int slot = 0; slot < 36; slot++) {
            if (mc.player.getInventory().getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
                if (ClientActionUtil.swapToOffhand(slot)) lastSwapMs = now;
                return;
            }
        }
    }

    @Override
    protected void onDisable() {
        lastSwapMs = 0L;
    }
}
