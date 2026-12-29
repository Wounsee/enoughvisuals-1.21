package fun.enoughvisuals.utils.player;

import fun.enoughvisuals.Info;
import fun.enoughvisuals.utils.font.TextGradientUtil;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ClientActionUtil {
    private static final Minecraft mc = Minecraft.getInstance();

    private static boolean silentInventory = false;

    private ClientActionUtil() {
    }

    public static boolean isSilentInventory() {
        return silentInventory;
    }

    public static void setSilentInventory(boolean value) {
        silentInventory = value;
    }

    public static boolean inGame() {
        return mc.player != null && mc.level != null;
    }

    public static void clientMessage(String message) {
        if (mc.gui != null) {
            MutableComponent prefix = TextGradientUtil.gradient(Info.CHAT_PREFIX, 0x6D3BFF, 0xD2D5FF);
            MutableComponent body = Component.literal(message == null ? "" : message).setStyle(Style.EMPTY.withColor(0xFFFFFF));
            mc.gui.hud.getChat().addClientSystemMessage(prefix.append(body));
        }
    }

    public static void sendCommand(String command) {
        if (mc.player == null || mc.player.connection == null || command == null) return;
        String clean = command.trim();
        while (clean.startsWith("/")) clean = clean.substring(1);
        if (!clean.isBlank()) mc.player.connection.sendCommand(clean);
    }

    public static Optional<Integer> findHotbar(Predicate<ItemStack> predicate) {
        if (mc.player == null) return Optional.empty();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && predicate.test(stack)) return Optional.of(i);
        }
        return Optional.empty();
    }

    public static Optional<Integer> findInventory(Predicate<ItemStack> predicate) {
        if (mc.player == null) return Optional.empty();
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && predicate.test(stack)) return Optional.of(i);
        }
        return Optional.empty();
    }

    public static void selectHotbar(int slot) {
        if (mc.player != null && slot >= 0 && slot <= 8) {
            mc.player.getInventory().setSelectedSlot(slot);
        }
    }

    public static boolean useSelected() {
        if (!inGame() || mc.gameMode == null) return false;
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        return true;
    }

    public static boolean isItemId(ItemStack stack, String id) {
        if (stack == null || stack.isEmpty() || id == null || id.isBlank()) return false;
        Identifier identifier = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return identifier != null && identifier.toString().equalsIgnoreCase(id);
    }

    public static boolean contains(ItemStack stack, String text) {
        if (stack == null || stack.isEmpty() || text == null) return false;
        String haystack = (BuiltInRegistries.ITEM.getKey(stack.getItem()) + " " + stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
        return haystack.contains(text.toLowerCase(Locale.ROOT));
    }

    public static int inventoryToScreenSlot(int inventorySlot) {
        return inventorySlot >= 0 && inventorySlot <= 8 ? 36 + inventorySlot : inventorySlot;
    }

    public static boolean swapToHotbar(int inventorySlot, int hotbarSlot) {
        if (!inGame() || mc.gameMode == null || hotbarSlot < 0 || hotbarSlot > 8) return false;
        int screenSlot = -1;
        for (Slot slot : mc.player.containerMenu.slots) {
            if (slot.container == mc.player.getInventory() && slot.getContainerSlot() == inventorySlot) {
                screenSlot = slot.index;
                break;
            }
        }
        if (screenSlot < 0) return false;

        mc.gameMode.handleContainerInput(
                mc.player.containerMenu.containerId,
                screenSlot,
                hotbarSlot,
                ContainerInput.SWAP,
                mc.player
        );
        return true;
    }

    public static boolean swapToOffhand(int inventorySlot) {
        if (!inGame() || mc.gameMode == null) return false;
        int screenSlot = inventoryToScreenSlot(inventorySlot);
        int syncId = mc.player.containerMenu.containerId;
        mc.gameMode.handleContainerInput(syncId, screenSlot, 0, ContainerInput.PICKUP, mc.player);
        mc.gameMode.handleContainerInput(syncId, 45, 0, ContainerInput.PICKUP, mc.player);
        mc.gameMode.handleContainerInput(syncId, screenSlot, 0, ContainerInput.PICKUP, mc.player);
        return true;
    }
}
