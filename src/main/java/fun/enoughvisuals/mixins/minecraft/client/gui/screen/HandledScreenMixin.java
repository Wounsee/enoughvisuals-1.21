package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import fun.enoughvisuals.systems.modules.modules.utils.LockSlot;
import fun.enoughvisuals.systems.modules.modules.visual.Cooldowns;
import fun.enoughvisuals.systems.modules.modules.visual.MouseParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class HandledScreenMixin {

    @Shadow
    protected Slot hoveredSlot;

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void enough$renderCooldowns(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Cooldowns.renderInventoryOverlay(context, delta, (AbstractContainerScreen<?>) (Object) this);
        MouseParticles.renderScreen(context, mouseX, mouseY, delta);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        int button = event.button();
        LockSlot module = LockSlot.getInstance();
        if (module != null && module.isEnabled() && button == InputConstants.MOUSE_BUTTON_MIDDLE) {

            // Получаем настоящий индекс
            int trueIndex = module.getTruePlayerSlotIndex(this.hoveredSlot);

            if (trueIndex != -1) {
                module.toggleLock(trueIndex);
                cir.setReturnValue(true); // Отменяем ванильный клик
            }
        }
    }

    // Рисуем красный оверлей на заблокированных слотах
    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void onDrawSlot(GuiGraphicsExtractor context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        LockSlot module = LockSlot.getInstance();
        boolean isLocked = false;
        if (module != null && module.isEnabled()) {
            int trueIndex = module.getTruePlayerSlotIndex(slot);
            if (trueIndex != -1 && module.isLocked(trueIndex)) {
                context.pose().pushMatrix();
                context.pose().translate(0f, 0f); // Рисуем поверх предмета в креативе
                context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x60FF0000);
                context.pose().popMatrix();
                isLocked = true;
            }
        }

        if (!isLocked) {
            net.minecraft.world.item.ItemStack stack = slot.getItem();
            if (stack != null && !stack.isEmpty()) {
                fun.enoughvisuals.systems.modules.modules.utils.HealingHelper healingHelper = fun.enoughvisuals.systems.modules.modules.utils.HealingHelper.getInstance();
                if (healingHelper != null && healingHelper.isEnabled()) {
                    int color = healingHelper.colorForStack(stack);
                    if ((color & 0xFF000000) != 0) {
                        context.pose().pushMatrix();
                        context.pose().translate(0f, 0f);
                        context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
                        context.pose().popMatrix();
                    }
                }

                fun.enoughvisuals.systems.modules.modules.visual.MaceIndicator maceIndicator = fun.enoughvisuals.systems.modules.modules.visual.MaceIndicator.getInstance();
                if (maceIndicator != null && maceIndicator.isEnabled()) {
                    int color = maceIndicator.colorForStack(stack);
                    if ((color & 0xFF000000) != 0) {
                        context.pose().pushMatrix();
                        context.pose().translate(0f, 0f);
                        context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
                        context.pose().popMatrix();
                    }
                }
            }
        }
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void enough$suppressShulkerVanillaTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
        fun.enoughvisuals.systems.modules.modules.visual.ShulkerPreview module = fun.enoughvisuals.systems.modules.modules.visual.ShulkerPreview.getInstance();
        if (module == null || !module.isEnabled() || !module.shouldShow()) {
            return;
        }
        if (hoveredSlot == null) {
            return;
        }
        net.minecraft.world.item.ItemStack stack = hoveredSlot.getItem();
        net.minecraft.world.item.component.ItemContainerContents container = module.extractContainer(stack);
        if (container == null) {
            return;
        }
        ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void enough$drawShulkerPreview(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        fun.enoughvisuals.systems.modules.modules.visual.ShulkerPreview module = fun.enoughvisuals.systems.modules.modules.visual.ShulkerPreview.getInstance();
        if (module == null || !module.isEnabled() || !module.shouldShow()) {
            return;
        }
        if (hoveredSlot == null) {
            return;
        }
        net.minecraft.world.item.ItemStack stack = hoveredSlot.getItem();
        net.minecraft.world.item.component.ItemContainerContents container = module.extractContainer(stack);
        if (container == null) {
            return;
        }
        module.renderPreview(context, mouseX, mouseY, container, stack);
    }

    // Отрисовка текстовой подсказки на экране
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onRender(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        LockSlot module = LockSlot.getInstance();
        if (module != null && module.isEnabled()) {
            Minecraft mc = Minecraft.getInstance();
            String text = "§fНажми §eСКМ §fпо слоту, чтобы заблокировать его";
            context.text(mc.font, text, 515, 220, 0xFFFFFFFF);
        }
    }
}
