package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.platform.InputConstants;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BindSetting;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;

@Register(name = "Shulker Preview", id = "shulker_preview", description = "Показывает содержимое шалкера при наведении", category = Category.VISUAL)
public final class ShulkerPreview extends Module {
    private static ShulkerPreview INSTANCE;

    private static final Identifier PANEL_SPRITE = Identifier.fromNamespaceAndPath("enough", "shulker_box_tooltip");
    private static final int UNCOLORED_SHULKER_RGB = 9922455;

    private static final Identifier SLOT_HIGHLIGHT_BACK = Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier SLOT_HIGHLIGHT_FRONT = Identifier.withDefaultNamespace("container/slot_highlight_front");

    private static final int SLOT_SIZE = 18;
    private static final int GRID_COLS = 9;
    private static final int GRID_ROWS = 3;
    private static final int SLOT_OFFSET_X = 8;
    private static final int SLOT_OFFSET_Y = 8;

    private static final int PREVIEW_W = 14 + GRID_COLS * SLOT_SIZE;
    private static final int PREVIEW_H = 14 + GRID_ROWS * SLOT_SIZE;

    private static final int HIGHLIGHT_SIZE = 24;
    private static final int HIGHLIGHT_OFFSET = 4;

    private static final int CURSOR_OFFSET = 14;

    private static final ItemStack[] CACHED_STACKS = new ItemStack[GRID_COLS * GRID_ROWS];
    private static final boolean[] CACHED_OVERLAYS = new boolean[GRID_COLS * GRID_ROWS];
    private static int cachedSlotsToDraw = 0;
    private static ItemStack lastHoveredStack = null;
    private static ItemContainerContents lastContainer = null;
    private static int lastTick = Integer.MIN_VALUE;

    public final BooleanSetting alwaysShow = add(new BooleanSetting("Показывать всегда", "always_show", "Показывать содержимое шалкера без зажатия клавиши", false));
    public final BindSetting showBind = add(new BindSetting("Клавиша показа", "show_bind", -1));
    public final BooleanSetting colorByShulker = add(new BooleanSetting("Цвет по шалкеру", "color_by_shulker", "Окрашивать рамку в цвет шалкера", true));

    public ShulkerPreview() {
        INSTANCE = this;
        showBind.visibleWhen(() -> !alwaysShow.get());
    }

    public static ShulkerPreview getInstance() {
        return INSTANCE;
    }

    public boolean shouldShow() {
        if (!isEnabled()) {
            return false;
        }
        if (alwaysShow.get()) {
            return true;
        }
        int key = showBind.get();
        if (key == -1) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        return InputConstants.isKeyDown(key);
    }

    public ItemContainerContents extractContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return null;
        }
        Block block = blockItem.getBlock();
        if (!(block instanceof ShulkerBoxBlock)) {
            return null;
        }
        return stack.get(DataComponents.CONTAINER);
    }

    private static DyeColor resolveShulkerColor(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof BlockItem blockItem)) {
            return null;
        }
        if (blockItem.getBlock() instanceof ShulkerBoxBlock shulker) {
            return shulker.getColor();
        }
        return null;
    }

    private static boolean isShulkerBox(ItemStack stack) {
        return stack != null
                && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof ShulkerBoxBlock;
    }

    private static int clampDyeChannel(int channel) {
        return channel < 38 ? 38 : channel;
    }

    public void renderPreview(GuiGraphicsExtractor context, int mouseX, int mouseY,
                              ItemContainerContents container, ItemStack hoveredStack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gui.screen() == null || context == null || container == null) return;

        int screenW = context.guiWidth();
        int screenH = context.guiHeight();

        int x = mouseX + CURSOR_OFFSET;
        if (x + PREVIEW_W > screenW) {
            x = mouseX - CURSOR_OFFSET - PREVIEW_W;
        }
        int y = mouseY - PREVIEW_H / 2;
        if (y < 4) y = 4;
        if (y + PREVIEW_H > screenH - 4) y = screenH - 4 - PREVIEW_H;

        int tintArgb = -1;
        if (colorByShulker.get()) {
            DyeColor dye = resolveShulkerColor(hoveredStack);
            if (dye != null) {
                int rgb = dye.getTextureDiffuseColor();
                int rr = clampDyeChannel((rgb >> 16) & 0xFF);
                int gg = clampDyeChannel((rgb >> 8) & 0xFF);
                int bb = clampDyeChannel(rgb & 0xFF);
                tintArgb = 0xFF000000 | (rr << 16) | (gg << 8) | bb;
            } else if (isShulkerBox(hoveredStack)) {
                tintArgb = 0xFF000000 | UNCOLORED_SHULKER_RGB;
            }
        }

        context.nextStratum();
        context.pose().pushMatrix();
        context.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE,
                x, y, PREVIEW_W, PREVIEW_H, tintArgb);

        int tick = mc.gui != null ? mc.gui.hud.getGuiTicks() : 0;
        if (hoveredStack != lastHoveredStack || container != lastContainer || tick != lastTick) {
            lastHoveredStack = hoveredStack;
            lastContainer = container;
            lastTick = tick;
            int idx = 0;
            int cap = GRID_COLS * GRID_ROWS;
            java.util.Iterator<ItemStack> iter = container.nonEmptyItemCopyStream().iterator();
            while (iter.hasNext() && idx < cap) {
                ItemStack stack = iter.next();
                CACHED_STACKS[idx] = stack;
                CACHED_OVERLAYS[idx] = computeOverlayFlag(stack, mc);
                idx++;
            }
            cachedSlotsToDraw = idx;
            for (int i = idx; i < cap; i++) {
                CACHED_STACKS[i] = null;
                CACHED_OVERLAYS[i] = false;
            }
        }

        int gridOriginX = x + SLOT_OFFSET_X;
        int gridOriginY = y + SLOT_OFFSET_Y;
        int hoveredSlot = -1;
        int relX = mouseX + 1 - x - SLOT_OFFSET_X;
        int relY = mouseY + 1 - y - SLOT_OFFSET_Y;
        if (relX >= 0 && relY >= 0) {
            int sx = relX / SLOT_SIZE;
            int sy = relY / SLOT_SIZE;
            if (sx >= 0 && sx < GRID_COLS && sy >= 0 && sy < GRID_ROWS) {
                hoveredSlot = sy * GRID_COLS + sx;
            }
        }

        for (int i = 0; i < cachedSlotsToDraw; i++) {
            ItemStack stack = CACHED_STACKS[i];
            if (stack == null || stack.isEmpty()) continue;
            int row = i / GRID_COLS;
            int col = i % GRID_COLS;
            int slotX = gridOriginX + col * SLOT_SIZE;
            int slotY = gridOriginY + row * SLOT_SIZE;
            boolean highlighted = i == hoveredSlot;

            if (highlighted) {
                context.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_HIGHLIGHT_BACK,
                        slotX - HIGHLIGHT_OFFSET, slotY - HIGHLIGHT_OFFSET,
                        HIGHLIGHT_SIZE, HIGHLIGHT_SIZE);
            }

            context.item(stack, slotX, slotY);
            if (CACHED_OVERLAYS[i]) {
                context.itemDecorations(mc.font, stack, slotX, slotY);
            }

            if (highlighted) {
                context.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_HIGHLIGHT_FRONT,
                        slotX - HIGHLIGHT_OFFSET, slotY - HIGHLIGHT_OFFSET,
                        HIGHLIGHT_SIZE, HIGHLIGHT_SIZE);
            }
        }

        context.pose().popMatrix();
    }

    private static boolean computeOverlayFlag(ItemStack stack, Minecraft mc) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getCount() != 1) return true;
        if (stack.isBarVisible()) return true;
        if (mc != null && mc.player != null
                && mc.player.getCooldowns().getCooldownPercent(stack, 0.0F) > 0.0F) {
            return true;
        }
        return false;
    }
}
