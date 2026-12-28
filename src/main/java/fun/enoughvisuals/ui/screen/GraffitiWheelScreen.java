package fun.enoughvisuals.ui.screen;

import fun.enoughvisuals.systems.graffiti.GraffitiManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLMouse;

public final class GraffitiWheelScreen extends Screen {
    public GraffitiWheelScreen() {
        super(Component.empty());
    }

    @Override
    protected void init() {
        super.init();
        hideNativeCursor();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        hideNativeCursor();
        GraffitiManager manager = GraffitiManager.getInstance();
        manager.updatePointer(mouseX, mouseY, width, height);
        manager.renderWheel(context);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        GraffitiManager.getInstance().updatePointer(mouseX, mouseY, width, height);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        return GraffitiManager.getInstance().scrollPage(verticalAmount)
                || super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        GraffitiManager.getInstance().cancelWheel();
        super.onClose();
    }

    private static void hideNativeCursor() {
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow() != null) {
            SDLMouse.SDL_HideCursor();
        }
    }
}
