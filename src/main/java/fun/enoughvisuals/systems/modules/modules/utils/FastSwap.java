package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BindSetting;
import fun.enoughvisuals.systems.modules.settings.ClickSetting;
import fun.enoughvisuals.systems.modules.settings.ItemSelectSetting;
import fun.enoughvisuals.systems.modules.settings.Setting;
import fun.enoughvisuals.utils.player.ClientActionUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@Register(name = "Fast Swap", id = "fast_swap", description = "", category = Category.UTILS)
public class FastSwap extends Module {
    private static FastSwap INSTANCE;

    // Состояние пошагового свапа (хотбар)
    private int swapStep = -1;
    private int swapDelay;
    private int targetHotbarSlot;
    private int originalHotbarSlot;

    // Состояние переноса из инвентаря
    private int pendingInvSlot = -1;
    private int invDelay;

    private final BindSetting gapple = add(new BindSetting("Золотое яблоко", "gapple", -1));
    private final BindSetting exp = add(new BindSetting("Пузырьки опыта", "exp", -1));
    private final BindSetting totem = add(new BindSetting("Тотем", "totem", -1));
    private final BindSetting chorus = add(new BindSetting("Хорус", "chorus", -1));
    private final BindSetting trap = add(new BindSetting("Трапка", "trap", -1));
    private final BindSetting plast = add(new BindSetting("Пласт", "plast", -1));
    private final BindSetting snowball = add(new BindSetting("Снежок", "snowball", -1));

    private final List<ItemSelectSetting> customItems = new ArrayList<>();
    private final List<BindSetting> customKeys = new ArrayList<>();
    private int customSlotCount = 0;
    private static final int MAX_CUSTOM_SLOTS = 12;

    private final ClickSetting addSlot = add(new ClickSetting("+ Добавить слот", "add_slot", "Добавить кастомный слот", () -> {
        if (customSlotCount < MAX_CUSTOM_SLOTS) addCustomSlot();
    }));

    public FastSwap() {
        INSTANCE = this;
        addCustomSlot();
        addCustomSlot();
    }

    private void addCustomSlot() {
        customSlotCount++;
        int n = customSlotCount;
        ItemSelectSetting item = add(new ItemSelectSetting("Предмет " + n, "custom_item_" + n, "Выберите предмет для слота " + n, ""));
        BindSetting key = add(new BindSetting("Клавиша " + n, "custom_key_" + n, -1));
        customItems.add(item);
        customKeys.add(key);
    }

    public static void onKey(int key) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !ClientActionUtil.inGame() || INSTANCE.swapStep >= 0) return;
        if (INSTANCE.gapple.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)); return; }
        if (INSTANCE.exp.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.EXPERIENCE_BOTTLE)); return; }
        if (INSTANCE.totem.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.TOTEM_OF_UNDYING)); return; }
        if (INSTANCE.chorus.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.CHORUS_FRUIT)); return; }
        if (INSTANCE.trap.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.NETHERITE_SCRAP)); return; }
        if (INSTANCE.plast.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.DRIED_KELP)); return; }
        if (INSTANCE.snowball.isKey(key)) { INSTANCE.startSelect(stack -> stack.is(Items.SNOWBALL)); return; }
        for (int i = 0; i < INSTANCE.customItems.size(); i++) {
            ItemSelectSetting itemSetting = INSTANCE.customItems.get(i);
            BindSetting keySetting = INSTANCE.customKeys.get(i);
            if (!keySetting.isKey(key)) continue;
            String itemId = itemSetting.get();
            if (itemId == null || itemId.isBlank()) continue;
            Identifier id = Identifier.tryParse(itemId);
            if (id == null) continue;
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item == null || item == Items.AIR) continue;
            INSTANCE.startSelect(stack -> stack.is(item));
            return;
        }
    }

    private void startSelect(Predicate<ItemStack> predicate) {
        java.util.Optional<Integer> hotbar = ClientActionUtil.findHotbar(predicate);
        if (hotbar.isPresent()) {
            targetHotbarSlot = hotbar.get();
            originalHotbarSlot = mc.player.getInventory().getSelectedSlot();
            swapStep = 0;
            swapDelay = 2;
            return;
        }

        java.util.Optional<Integer> inventory = ClientActionUtil.findInventory(predicate);
        if (inventory.isPresent()) {
            int invSlot = inventory.get();
            if (invSlot < 9 || invSlot > 35) return;
            pendingInvSlot = invSlot;
            invDelay = 3;
            ClientActionUtil.setSilentInventory(true);
            mc.gui.setScreen(new InventoryScreen(mc.player));
            stopMovement();
        }
    }

    @Override
    public void onTick() {
        if (!ClientActionUtil.inGame()) {
            clearAll();
            return;
        }

        if (pendingInvSlot >= 0) {
            stopMovement();
            if (!(mc.gui.screen() instanceof InventoryScreen)) {
                clearAll();
                return;
            }
            if (invDelay-- > 0) return;

            int freeHotbar = -1;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    freeHotbar = i;
                    break;
                }
            }
            if (freeHotbar == -1) {
                freeHotbar = mc.player.getInventory().getSelectedSlot();
            }

            if (ClientActionUtil.swapToHotbar(pendingInvSlot, freeHotbar)) {
                pendingInvSlot = -1;
                ClientActionUtil.setSilentInventory(false);
                mc.gui.setScreen(null);
                targetHotbarSlot = freeHotbar;
                originalHotbarSlot = mc.player.getInventory().getSelectedSlot();
                swapStep = 0;
                swapDelay = 2;
            }
            return;
        }

        if (swapStep >= 0) {
            stopMovement();
            if (swapDelay-- > 0) return;

            if (swapStep == 0) {
                mc.player.getInventory().setSelectedSlot(targetHotbarSlot);
                swapStep = -1;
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
}
