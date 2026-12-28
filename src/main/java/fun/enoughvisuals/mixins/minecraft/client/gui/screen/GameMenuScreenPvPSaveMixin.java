package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import fun.enoughvisuals.systems.modules.modules.utils.PvPSave;
import fun.enoughvisuals.utils.render.blur.GlassUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractorExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class GameMenuScreenPvPSaveMixin {

    @Invoker("onDisconnect")
    protected abstract void enough$invokeDisconnect();

    @Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
    private void enough$confirmMenuExit(CallbackInfo ci) {
        Screen current = (Screen) (Object) this;
        if (PvPSave.requestExit(current, this::enough$invokeDisconnect)) {
            ci.cancel();
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void enough$centerPauseMenu(CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (GuiEventListener element : screen.children()) {
            if (element instanceof AbstractWidget widget && !(widget instanceof StringWidget)) {
                top = Math.min(top, widget.getY());
                bottom = Math.max(bottom, widget.getY() + widget.getHeight());
            }
        }
        if (top == Integer.MAX_VALUE || bottom <= top) return;

        int offset = (screen.height - (bottom - top)) / 2 - top;
        for (GuiEventListener element : screen.children()) {
            if (element instanceof AbstractWidget widget && !(widget instanceof StringWidget)) {
                widget.setY(widget.getY() + offset);
            } else if (element instanceof StringWidget title) {
                title.setY(Math.max(8, top + offset - title.getHeight() - 8));
            }
        }
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void enough$skipPauseMenuBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.level != null && client.getWindow() != null) {
            GlassUtil.drawScreenBackgroundBlur(context,
                    client.getWindow().getGuiScaledWidth(),
                    client.getWindow().getGuiScaledHeight());
        }
        ci.cancel();
    }
}
