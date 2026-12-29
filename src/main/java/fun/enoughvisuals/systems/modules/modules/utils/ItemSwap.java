package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BindSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.utils.player.ClientActionUtil;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@Register(name = "Auto Swap", id = "item_swap", description = "Свап талисмана и сферы в левой руке", category = Category.UTILS)
public class ItemSwap extends Module {
    private static ItemSwap INSTANCE;

    private static final String[] ITEMS = {"Талисман", "Сфера"};

    private final ModeSetting from = add(new ModeSetting("С", "from", "Предмет, который будет взят в левую руку", "Талисман", ITEMS));
    private final ModeSetting to = add(new ModeSetting("На", "to", "Предмет, который будет взят, если в левой руке уже первый", "Сфера", ITEMS));
    private final BindSetting bind = add(new BindSetting("Клавиша", "bind", -1));

    // Состояние пошагового свапа (хотбар)
    private int swapStep = -1; // -1 = неактивен, 0 = выбор слота, 1 = свап, 2 = возврат
    private int swapDelay;
    private int targetHotbarSlot;
    private int originalHotbarSlot;

    // Состояние свапа через инвентарь
    private int pendingInvSlot = -1;
    private int invDelay;

    public ItemSwap() {
        INSTANCE = this;
    }

    public static void onKey(int key) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !INSTANCE.bind.isKey(key) || !ClientActionUtil.inGame()) return;
        INSTANCE.startSwap();
    }

    private void startSwap() {
        if (swapStep >= 0) return; // уже в процессе

        String target = getTargetName();
        Predicate<ItemStack> predicate = predicateForName(target);

        Optional<Integer> hotbar = ClientActionUtil.findHotbar(predicate);
        if (hotbar.isPresent()) {
            // Предмет в хотбаре — пошаговый свап
            targetHotbarSlot = hotbar.get();
            originalHotbarSlot = mc.player.getInventory().getSelectedSlot();
            swapStep = 0;
            swapDelay = 2;
            return;
        }

        // Предмет в инвентаре — открыть инвентарь, свапнуть в оффхард напрямую
        Optional<Integer> inventory = ClientActionUtil.findInventory(predicate);
        if (inventory.isPresent()) {
            int invSlot = inventory.get();
            pendingInvSlot = invSlot;
            invDelay = 3; // 3 тика = 0.15 сек
            ClientActionUtil.setSilentInventory(true);
            mc.gui.setScreen(new InventoryScreen(mc.player));
            stopMovement();
        } else {
            ClientActionUtil.clientMessage("Нет §c" + target + " §fв инвентаре");
        }
    }

    private String getTargetName() {
        String fromName = from.get();
        String toName = to.get();
        ItemStack offhand = mc.player.getOffhandItem();
        return matches(offhand, fromName) ? toName : fromName;
    }

    @Override
    public void onTick() {
        if (!ClientActionUtil.inGame()) {
            clearAll();
            return;
        }

        // Фаза 1: свап через инвентарь напрямую в оффхард
        if (pendingInvSlot >= 0) {
            stopMovement();
            if (!(mc.gui.screen() instanceof InventoryScreen)) {
                clearAll();
                return;
            }
            if (invDelay-- > 0) return;

            // Свап напрямую в оффхард (слот 40)
            if (ClientActionUtil.swapToOffhand(pendingInvSlot)) {
                pendingInvSlot = -1;
                ClientActionUtil.setSilentInventory(false);
                mc.gui.setScreen(null);
            }
            return;
        }

        // Фаза 2: пошаговый свап (как в Pulse)
        if (swapStep >= 0) {
            stopMovement();
            if (swapDelay-- > 0) return;

            switch (swapStep) {
                case 0:
                    // Шаг 1: переключиться на слот с предметом
                    mc.player.getInventory().setSelectedSlot(targetHotbarSlot);
                    swapStep = 1;
                    swapDelay = 2;
                    break;
                case 1:
                    // Шаг 2: отправить SWAP_ITEM_WITH_OFFHAND (как нажатие F)
                    mc.player.connection.send(new ServerboundPlayerActionPacket(
                            ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                            BlockPos.ZERO,
                            Direction.DOWN
                    ));
                    swapStep = 2;
                    swapDelay = 2;
                    break;
                case 2:
                    // Шаг 3: вернуть оригинальный слот
                    mc.player.getInventory().setSelectedSlot(originalHotbarSlot);
                    swapStep = -1;
                    break;
            }
        }
    }

    @Override
    protected void onDisable() {
        clearAll();
    }

    private void clearAll() {
        swapStep = -1;
        swapDelay = 0;
        pendingInvSlot = -1;
        invDelay = 0;
        ClientActionUtil.setSilentInventory(false);
    }

    private void stopMovement() {
        // 26.3 exposes movement input as an immutable PlayerInput record.
        // Do not mutate it from this inventory helper.
    }

    private static Predicate<ItemStack> predicateForName(String name) {
        return switch (name) {
            case "Талисман" -> stack -> stack.is(Items.TOTEM_OF_UNDYING);
            case "Сфера" -> stack -> stack.is(Items.PLAYER_HEAD);
            default -> stack -> false;
        };
    }

    private static boolean matches(ItemStack stack, String name) {
        return predicateForName(name).test(stack);
    }
}
