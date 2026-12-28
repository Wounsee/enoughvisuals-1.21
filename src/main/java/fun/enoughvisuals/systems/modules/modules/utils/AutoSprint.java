package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;

@Register(
        name = "Auto Sprint",
        id = "auto_sprint",
        description = "Автоматически зажимает клавишу бега при движении вперед",
        category = Category.UTILS
)
public final class AutoSprint extends Module {

    private static AutoSprint INSTANCE;

    public AutoSprint() {
        INSTANCE = this;
    }

    public static AutoSprint getInstance() {
        return INSTANCE;
    }

    @Override
    public void onTick() {
        if (!isInGame() || mc.options == null) {
            return;
        }

        if (!isEnabled()) {
            // Release the sprint key when module is disabled
            if (mc.options.keySprint.isDown()) {
                mc.options.keySprint.setDown(false);
            }
            return;
        }

        // Hold the sprint key pressed while enabled
        mc.options.keySprint.setDown(true);

        // Force player sprint state if moving forward, not sneaking/using item, and has food
        if (mc.player.input != null
                && mc.player.input.forwardImpulse > 0.8F
                && !mc.player.isSprinting()
                && !mc.player.isShiftKeyDown()
                && !mc.player.isUsingItem()
                && mc.player.getFoodData().getFoodLevel() > 6) {
            mc.player.setSprinting(true);
        }
    }

    @Override
    protected void onDisable() {
        if (mc.options != null && mc.options.keySprint.isDown()) {
            mc.options.keySprint.setDown(false);
        }
    }
}
