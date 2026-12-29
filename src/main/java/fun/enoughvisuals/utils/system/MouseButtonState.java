package fun.enoughvisuals.utils.system;

/**
 * Tracks physical mouse-button state for client-side features.
 *
 * <p>This state lives outside a Mixin class because Mixin helper methods
 * must be private unless they are actual injection methods.</p>
 */
public final class MouseButtonState {
    private static final boolean[] BUTTONS_DOWN = new boolean[16];

    private MouseButtonState() {
    }

    public static void setMouseButtonDown(int button, boolean down) {
        if (button >= 0 && button < BUTTONS_DOWN.length) {
            BUTTONS_DOWN[button] = down;
        }
    }

    public static boolean isMouseButtonDown(int button) {
        return button >= 0 && button < BUTTONS_DOWN.length && BUTTONS_DOWN[button];
    }
}
