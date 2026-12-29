package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.player.ClientActionUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Uses a golden apple from the hotbar at low health through the ordinary
 * client item-use flow. It does not fake use packets or alter item timings.
 */
@Register(
        name = "AutoGapple",
        id = "auto_gapple",
        description = "Автоматически ест золотое яблоко из хотбара при низком HP",
        category = Category.UTILS
)
public final class AutoGapple extends Module {
    private final SliderSetting healthThreshold = add(new SliderSetting(
            "Порог HP", "health_threshold", "Начинать есть яблоко при HP ниже этого значения",
            10.0, 1.0, 20.0, 1.0
    ));
    private final BooleanSetting preferEnchanted = add(new BooleanSetting(
            "Сначала зачарованное", "prefer_enchanted",
            "Сначала использовать зачарованное золотое яблоко", true
    ));
    private final BooleanSetting allowMultiplayer = add(new BooleanSetting(
            "Разрешить мультиплеер", "allow_multiplayer",
            "Разрешать этот модуль в сетевой игре только там, где он согласован с администрацией сервера", false
    ));

    private int eatingSlot = -1;
    private int previousSlot = -1;
    private long lastAttemptMs;

    @Override
    public void onTick() {
        if (!CombatAutomationGuard.canRun(allowMultiplayer)) {
            restoreSlot();
            return;
        }

        if (mc.player.isUsingItem()) {
            ItemStack using = mc.player.getUseItem();
            if (isGoldenApple(using)) return;
            restoreSlot();
            return;
        }

        if (eatingSlot >= 0) {
            restoreSlot();
            return;
        }

        if (mc.player.getHealth() > healthThreshold.get().floatValue()
                || mc.player.isPassenger()
                || System.currentTimeMillis() - lastAttemptMs < 1200L) {
            return;
        }

        int slot = findAppleSlot();
        if (slot < 0) return;

        previousSlot = mc.player.getInventory().getSelectedSlot();
        eatingSlot = slot;
        mc.player.getInventory().setSelectedSlot(slot);
        lastAttemptMs = System.currentTimeMillis();

        ClientActionUtil.useSelected();
        if (!mc.player.isUsingItem() || !isGoldenApple(mc.player.getUseItem())) {
            restoreSlot();
        }
    }

    private int findAppleSlot() {
        if (preferEnchanted.get()) {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(Items.ENCHANTED_GOLDEN_APPLE)) return i;
            }
        }
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.GOLDEN_APPLE)) return i;
        }
        if (!preferEnchanted.get()) {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(Items.ENCHANTED_GOLDEN_APPLE)) return i;
            }
        }
        return -1;
    }

    private static boolean isGoldenApple(ItemStack stack) {
        return stack != null && (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE));
    }

    private void restoreSlot() {
        if (eatingSlot >= 0 && mc.player != null
                && mc.player.getInventory().getSelectedSlot() == eatingSlot
                && previousSlot >= 0 && previousSlot <= 8) {
            mc.player.getInventory().setSelectedSlot(previousSlot);
        }
        eatingSlot = -1;
        previousSlot = -1;
    }

    @Override
    protected void onDisable() {
        restoreSlot();
    }
}
