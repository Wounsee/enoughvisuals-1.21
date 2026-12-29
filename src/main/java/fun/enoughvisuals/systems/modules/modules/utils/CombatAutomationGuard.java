package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import net.minecraft.client.Minecraft;

/**
 * Shared opt-in gate for combat automation.
 *
 * The modules use normal client interaction APIs, vanilla attack cooldowns and
 * the real client target/line-of-sight. There is no packet spoofing, rotation
 * spoofing, extended reach or anti-cheat evasion.
 */
final class CombatAutomationGuard {
    private static final Minecraft mc = Minecraft.getInstance();

    private CombatAutomationGuard() {
    }

    static boolean canRun(BooleanSetting allowMultiplayer) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.gui.screen() != null) {
            return false;
        }

        // Safe default: automation is disabled on multiplayer servers until
        // the user explicitly enables it on a server where it is permitted.
        if (mc.getConnection() != null
                && mc.getConnection().getServerData() != null
                && (allowMultiplayer == null || !allowMultiplayer.get())) {
            return false;
        }
        return true;
    }

    static double vanillaReach() {
        if (mc.player == null) return 0.0;
        return Math.max(0.0, mc.player.entityInteractionRange());
    }
}
