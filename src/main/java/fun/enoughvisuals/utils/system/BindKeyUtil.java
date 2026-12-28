package fun.enoughvisuals.utils.system;

import com.mojang.blaze3d.platform.InputConstants;

public final class BindKeyUtil {
    public static final int NONE = -1;

    private BindKeyUtil() {
    }

    public static String getBindName(int key) {
        if (key == NONE) return "None";
        if (key >= 1000) {
            int button = key - 1000;
            if (button == InputConstants.MOUSE_BUTTON_LEFT) return "ЛКМ";
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) return "ПКМ";
            if (button == InputConstants.MOUSE_BUTTON_MIDDLE) return "СКМ";
            if (button == InputConstants.MOUSE_BUTTON_4) return "M4";
            if (button == InputConstants.MOUSE_BUTTON_5) return "M5";
            return InputConstants.Type.MOUSE.getOrCreate(button).getDisplayName().getString();
        }
        String name = InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString();
        return name.isBlank() ? ("KEY_" + key) : name.toUpperCase(java.util.Locale.ROOT);
    }

    public static int mouseButtonToCode(int button) {
        return 1000 + button;
    }
}
