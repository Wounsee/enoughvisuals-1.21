package fun.enoughvisuals.utils.render;

import net.minecraft.client.Minecraft;

public final class ScreenScaleUtil {
    private static final float REFERENCE_GUI_SCALE = 2.0f;

    private ScreenScaleUtil() {
    }

    public static float scale() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return 1.0f;
        }
        float guiScale = (float) client.getWindow().getGuiScale();
        if (guiScale <= 0.001f) {
            return 1.0f;
        }
        return REFERENCE_GUI_SCALE / guiScale;
    }

    public static float virtualWidth() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return 0.0f;
        }
        return client.getWindow().getGuiScaledWidth() / scale();
    }

    public static float virtualHeight() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getWindow() == null) {
            return 0.0f;
        }
        return client.getWindow().getGuiScaledHeight() / scale();
    }

    public static float screenToVirtual(double coordinate) {
        return (float) coordinate / scale();
    }
}
