package fun.enoughvisuals.systems.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.client.HUD;
import fun.enoughvisuals.ui.hud.HotbarHud;
import fun.enoughvisuals.systems.modules.modules.utils.HealingHelper;
import fun.enoughvisuals.systems.modules.modules.utils.LockSlot;
import fun.enoughvisuals.systems.modules.modules.visual.MaceIndicator;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.opengl.GL11;

/** Inventory-HUD styled replacement for the vanilla hotbar. */
public final class CustomHotbarRenderer {
    private static final float SLOT = 22f;
    private static final float GAP = 2f;
    private static final float STEP = SLOT + GAP;
    private static final float WIDTH = SLOT * 9f + GAP * 8f;
    private static final float RADIUS = 7.25f;
    private static final float[] ITEM_POP = new float[10];

    private static float selectedPosition;
    private static int lastSelected = -1;

    private CustomHotbarRenderer() {
    }

    public static boolean shouldRender() {
        Minecraft client = Minecraft.getInstance();
        HUD hud = ModuleManager.getInstance().get(HUD.class);
        return hud != null
                && hud.isEnabled()
                && Boolean.TRUE.equals(hud.customHotbar.get())
                && client.player != null
                && client.level != null
                && client.options != null
                && !client.options.hideGui
                && !client.player.isSpectator()
                && layout() != null;
    }

    public static void render(GuiGraphics context, DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null) return;

        int selected = Mth.clamp(player.getInventory().selected, 0, 8);
        float frameDelta = RenderUtil.getFrameDelta();
        if (lastSelected < 0) {
            selectedPosition = selected;
        } else if (selected != lastSelected) {
            ITEM_POP[selected] = 1f;
        }
        lastSelected = selected;
        selectedPosition = RenderUtil.animate(selectedPosition, selected, 0.24f, frameDelta);
        for (int slot = 0; slot < ITEM_POP.length; slot++) {
            ITEM_POP[slot] = RenderUtil.animate(ITEM_POP[slot], 0f, 0.14f, frameDelta);
        }

        HotbarHud layout = layout();
        if (layout == null) return;
        float baseX = layout.getX();
        float baseY = layout.getVisualY();
        float scale = layout.renderScale();

        context.pose().pushPose();
        try {
            context.pose().translate(baseX, baseY, 200f);
            context.pose().scale(scale, scale, 1f);
            baseX = 0f;
            baseY = 0f;

            boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            RenderSystem.disableDepthTest();
            try {
                for (int slot = 0; slot < 9; slot++) {
                    drawSlot(context, baseX + slot * STEP, baseY, 1f);
                }

                float selectionX = baseX + selectedPosition * STEP;
                HudDesign.drawRounderRect(context, selectionX, baseY, SLOT, SLOT, RADIUS,
                        RenderUtil.withAlpha(HudDesign.accent(), 0.18f));
            } finally {
                if (depthTest) RenderSystem.enableDepthTest();
            }

            for (int slot = 0; slot < 9; slot++) {
                float slotX = baseX + slot * STEP;
                ItemStack stack = player.getInventory().getItem(slot);
                drawItem(context, tickCounter, player, stack, slotX, baseY, slot, ITEM_POP[slot]);
                drawModuleOverlays(context, stack, slot, slotX, baseY);
            }

            ItemStack offhand = player.getOffhandItem();
            HumanoidArm offhandArm = player.getMainArm().getOpposite();
            if (!offhand.isEmpty()) {
                float offhandX = offhandArm == HumanoidArm.LEFT ? baseX - STEP : baseX + WIDTH + GAP;
                drawSlot(context, offhandX, baseY, 1f);
                drawItem(context, tickCounter, player, offhand, offhandX, baseY, 9, ITEM_POP[9]);
                drawModuleOverlays(context, offhand, -1, offhandX, baseY);
            }

            if (client.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) {
                float progress = player.getAttackStrengthScale(0f);
                if (progress < 1f) {
                    float indicatorX = offhandArm == HumanoidArm.RIGHT ? baseX - STEP : baseX + WIDTH + GAP;
                    drawAttackIndicator(context, indicatorX, baseY, progress);
                }
            }

            // Flush while the hotbar transform is still active; later HUD layers must not
            // inherit queued item/text vertices or our +200 Z transform.
            context.flush();
        } finally {
            context.pose().popPose();
        }
    }

    private static HotbarHud layout() {
        HudElement element = DragAndDrop.getInstance().getActiveElementByTypeId("custom_hotbar");
        return element instanceof HotbarHud hotbar ? hotbar : null;
    }

    private static void drawSlot(GuiGraphics context, float x, float y, float alpha) {
        HudDesign.drawItemSlot(context, x, y, SLOT, alpha, false);
    }

    private static void drawItem(GuiGraphics context, DeltaTracker tickCounter,
                                 Player player, ItemStack stack,
                                 float slotX, float slotY, int seed, float selectionPop) {
        if (stack == null || stack.isEmpty()) return;
        float bobbing = Math.max(0f,
                stack.getPopTime() - tickCounter.getGameTimeDeltaPartialTick(false));
        float vanillaPop = Mth.clamp(bobbing / 5f, 0f, 1f);
        float pop = Math.max(selectionPop, vanillaPop);
        float itemScale = 1f + 0.14f * RenderUtil.easeOutCubic(pop);

        context.pose().pushPose();
        try {
            context.pose().translate(slotX + SLOT * 0.5f, slotY + SLOT * 0.5f, 30f);
            context.pose().scale(itemScale, itemScale, 1f);
            context.pose().translate(-8f, -8f, 0f);
            context.renderItem(player, stack, 0, 0, seed + 1);
        } finally {
            context.pose().popPose();
        }

        context.renderItemDecorations(Minecraft.getInstance().font, stack,
                Math.round(slotX + 1f), Math.round(slotY + 1f));
    }

    private static void drawModuleOverlays(GuiGraphics context, ItemStack stack, int slot,
                                           float slotX, float slotY) {
        if (stack == null || stack.isEmpty()) return;
        LockSlot lockSlot = LockSlot.getInstance();
        if (slot >= 0 && lockSlot != null && lockSlot.isEnabled() && lockSlot.isLocked(slot)) {
            drawColoredOverlay(context, slotX, slotY, 0x60FF0000);
            return;
        }

        HealingHelper healing = HealingHelper.getInstance();
        if (healing != null && healing.isEnabled()) {
            int color = healing.colorForStack(stack);
            if ((color >>> 24) != 0) drawColoredOverlay(context, slotX, slotY, color);
        }

        MaceIndicator mace = MaceIndicator.getInstance();
        if (mace != null && mace.isEnabled()) {
            int color = mace.colorForStack(stack);
            if ((color >>> 24) != 0) drawColoredOverlay(context, slotX, slotY, color);
        }
    }

    private static void drawColoredOverlay(GuiGraphics context, float slotX, float slotY, int color) {
        HudDesign.drawRounderRect(context, slotX + 1f, slotY + 1f,
                SLOT - 2f, SLOT - 2f, RADIUS - 1f, color);
    }

    private static void drawAttackIndicator(GuiGraphics context, float x, float y, float progress) {
        drawSlot(context, x, y, 1f);
        RenderUtil.drawCrispSquircleProgressOutline(context, x + 1.25f, y + 1.25f,
                SLOT - 2.5f, SLOT - 2.5f, RADIUS - 0.75f,
                1.15f, Mth.clamp(progress, 0f, 1f), HudDesign.accent());
    }
}
