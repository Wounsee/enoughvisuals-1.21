package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import fun.enoughvisuals.systems.config.CfgCommand;
import fun.enoughvisuals.systems.friends.FriendRepo;
import fun.enoughvisuals.systems.gps.GpsSystem;
import fun.enoughvisuals.systems.hud.HudElement;
import fun.enoughvisuals.systems.hud.ContextMenu;
import fun.enoughvisuals.systems.hud.DragAndDrop;
import fun.enoughvisuals.systems.hud.Grid;
import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.MouseParticles;
import fun.enoughvisuals.ui.clickgui.MenuScreen;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.blur.GlassUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    @Shadow
    protected EditBox input;

    @Unique
    private boolean enough$dragging = false;

    @Unique
    private String enough$friendSuggestion = null;

    @Unique
    private boolean enough$chatFieldTransformPushed = false;

    @Unique
    private boolean enough$chatFieldBackgroundTransformPushed = false;

    protected ChatScreenMixin() {
        super(null);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void enough$chatOpened(CallbackInfo ci) {
        Animations.markChatOpened();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void enough$render(GuiGraphicsExtractor ctx, int mx, int my, float delta, CallbackInfo ci) {
        DragAndDrop dad = DragAndDrop.getInstance();
        if (!ContextMenu.isVisible()) {
            dad.updateHover(mx, my);
        }
        GlassUtil.BLUR_OFFSET = CustomTheme.hudBlurLevel();
        if (CustomTheme.hudBlurEnabled()) {
            GlassUtil.beginFrame();
        } else {
            GlassUtil.skipFrame();
        }

        Grid.render(ctx, delta, dad.isDragging());
        dad.renderHoverOverlay(ctx, mx, my, delta);
        ContextMenu.render(ctx, mx, my, delta);
        MouseParticles.renderScreen(ctx, mx, my, delta);
        enough$updateFriendSuggestion();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void enough$mouseClicked(MouseButtonEvent event, boolean doubleClick,
                                     CallbackInfoReturnable<Boolean> cir) {
        float mx = (float) event.x();
        float my = (float) event.y();
        int button = event.button();

        if (ContextMenu.isVisible() && ContextMenu.mouseClicked(mx, my, button)) {
            cir.setReturnValue(true);
            return;
        }

        DragAndDrop dad = DragAndDrop.getInstance();
        dad.updateHover(mx, my);

        if (button == 0 && dad.getHovered() != null && !enough$isOverChatInput(my)
                && dad.clickHovered(mx, my, button)) {
            cir.setReturnValue(true);
            return;
        }

        if (button == 0 && dad.getHovered() != null && !enough$isOverChatInput(my)) {
            if (dad.startDrag(mx, my)) {
                enough$dragging = true;
                cir.setReturnValue(true);
                return;
            }
        }

        if (button == 1 && !enough$isOverChatInput(my)) {
            if (dad.getHovered() != null) {
                ContextMenu.openSettings(dad.getHovered());
                cir.setReturnValue(true);
            } else {
                ContextMenu.close();
            }
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (ContextMenu.mouseReleased((float) event.x(), (float) event.y(), event.button())) {
            return true;
        }

        if (event.button() == 0 && enough$dragging) {
            DragAndDrop.getInstance().stopDrag();
            enough$dragging = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (ContextMenu.mouseDragged((float) event.x(), (float) event.y(), event.button())) {
            return true;
        }

        if (event.button() == 0 && enough$dragging) {
            DragAndDrop.getInstance().drag((float) event.x(), (float) event.y());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void enough$mouseScrolled(double mouseX, double mouseY,
                                      double hAmount, double vAmount,
                                      CallbackInfoReturnable<Boolean> cir) {
        if (ContextMenu.mouseScrolled((float) mouseX, (float) mouseY, vAmount)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void enough$friendSuggestionTab(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.key() == InputConstants.KEY_TAB && enough$friendSuggestion != null && !enough$friendSuggestion.isEmpty()) {
            input.insertText(enough$friendSuggestion);
            enough$updateFriendSuggestion();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void enough$gpsCommand(String chatText, boolean addToHistory, CallbackInfo ci) {
        if (chatText.trim().startsWith(".gps")) {
            GpsSystem.getInstance().onChatMessage(chatText);
            if (addToHistory) {
                Minecraft.getInstance().gui.hud.getChat().addRecentChat(chatText);
            }
            ci.cancel();
        }
    }

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void enough$cfgCommand(String chatText, boolean addToHistory, CallbackInfo ci) {
        if (CfgCommand.handle(chatText, addToHistory)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void enough$friendCommand(String chatText, boolean addToHistory, CallbackInfo ci) {
        if (FriendRepo.handleCommand(chatText, addToHistory)) {
            ci.cancel();
        }
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void enough$onRemoved(CallbackInfo ci) {
        DragAndDrop.getInstance().resetCursor();
    }

    @Unique
    private void enough$updateFriendSuggestion() {
        if (input == null) {
            enough$friendSuggestion = null;
            return;
        }

        enough$friendSuggestion = FriendRepo.getSuggestionSuffix(input.getValue());
        input.setSuggestion(enough$friendSuggestion);
    }

    @Unique
    private boolean enough$isOverChatInput(float mouseY) {
        return mouseY >= this.height - 18;
    }
}
