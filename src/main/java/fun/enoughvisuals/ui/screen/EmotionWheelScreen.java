package fun.enoughvisuals.ui.screen;

import fun.enoughvisuals.systems.emotions.EmotionWheelManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class EmotionWheelScreen extends Screen {
    public EmotionWheelScreen() { super(Component.empty()); }

    @Override
    protected void init() {
        super.init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.requestCursor(CursorTypes.CROSSHAIR);
        // Screen initialization unlocks the mouse; keep its coordinates for the
        // radial selector but hide the platform arrow in favour of our dot.
        EmotionWheelManager manager = EmotionWheelManager.getInstance();
        manager.updatePointer(mouseX, mouseY, width, height);
        manager.render(context);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        EmotionWheelManager.getInstance().updatePointer(mouseX, mouseY, width, height);
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (EmotionWheelManager.getInstance().scrollPage(verticalAmount)) return true;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override public void onClose() {
        EmotionWheelManager.getInstance().cancelWheel();
        super.onClose();
    }

}
