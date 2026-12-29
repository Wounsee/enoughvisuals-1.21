package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.mixins.accessors.HandledScreenAccessor;
import fun.enoughvisuals.mixins.accessors.ItemCooldownEntryAccessor;
import fun.enoughvisuals.mixins.accessors.ItemCooldownManagerAccessor;
import fun.enoughvisuals.systems.hud.HudBottomInset;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

@Register(name = "Cooldowns", id = "cooldowns", description = "Таймер КД предметов", category = Category.VISUAL)
public class Cooldowns extends Module {

    private static Cooldowns INSTANCE;

    public Cooldowns() {
        INSTANCE = this;
    }

    public static void renderHotbarOverlay(GuiGraphicsExtractor ctx, float tickDelta) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || mc.player == null) return;

        int sw = ctx.guiWidth();
        int sh = ctx.guiHeight();

        int baseX = sw / 2 - 90;
        int baseY = Math.round(sh - 16 - 3 - HudBottomInset.current());

        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            renderCooldownForSlot(ctx, tickDelta, stack, baseX + i * 20, baseY);
        }
    }

    public static void renderInventoryOverlay(GuiGraphicsExtractor ctx, float tickDelta, AbstractContainerScreen<?> screen) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || mc.player == null) return;

        HandledScreenAccessor accessor = (HandledScreenAccessor) screen;
        int left = accessor.enough$getX();
        int top = accessor.enough$getY();

        for (Slot slot : screen.getMenu().slots) {
            if (slot.container != mc.player.getInventory()) continue;
            if (!slot.hasItem()) continue;
            renderCooldownForSlot(ctx, tickDelta, slot.getItem(), left + slot.x, top + slot.y);
        }
    }

    private static void renderCooldownForSlot(GuiGraphicsExtractor ctx, float tickDelta, ItemStack stack, int slotX, int slotY) {
        if (stack.isEmpty()) return;

        float remainingSec = getRemainingSeconds(stack.getItem(), tickDelta);
        if (remainingSec <= 0f) return;

        int color = getAdaptiveColor(remainingSec);
        String text = formatRemaining(remainingSec);

        CustomFontRenderer.drawText(ctx, text, slotX + 1.0f, slotY - 1.0f, 6.0f, color, FontWeight.SEMIBOLD);
    }

    private static float getRemainingSeconds(Item item, float tickDelta) {
        ItemCooldowns manager = mc.player.getCooldowns();
        ItemStack probe = item.getDefaultInstance();
        if (!manager.isOnCooldown(probe)) return 0f;

        ItemCooldownManagerAccessor accessor = (ItemCooldownManagerAccessor) manager;
        Map<Identifier, Object> entries = accessor.enough$getEntries();
        Object entry = entries.get(manager.getCooldownGroup(probe));
        if (entry == null) return 0f;

        int endTick = ((ItemCooldownEntryAccessor) entry).enough$getEndTick();
        float remainingTicks = Math.max(0f, endTick - (accessor.enough$getTick() + tickDelta));
        return remainingTicks / 20f;
    }

    private static int getAdaptiveColor(float sec) {
        if (sec > 2.0f) return 0xFFFF4D4D;
        if (sec > 1.0f) return 0xFFFFA53A;
        if (sec > 0.45f) return 0xFFFFFF66;
        return 0xFF7CFF7C;
    }

    private static String formatRemaining(float seconds) {
        if (seconds < 1f) {
            int millis = Math.max(0, Math.round(seconds * 1_000f / 50f) * 50);
            return millis + "ms";
        }
        if (seconds < 10f) return String.format(java.util.Locale.ROOT, "%.2fs", seconds);
        if (seconds < 60f) return String.format(java.util.Locale.ROOT, "%.1fs", seconds);
        int whole = (int) Math.ceil(seconds);
        return String.format(java.util.Locale.ROOT, "%d:%02d", whole / 60, whole % 60);
    }
}
