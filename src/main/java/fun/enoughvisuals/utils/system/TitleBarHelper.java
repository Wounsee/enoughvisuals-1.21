package fun.enoughvisuals.utils.system;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Windows dark-title-bar integration is intentionally unavailable on the
 * Minecraft 26.3 SDL3 window backend. The old GLFW native HWND bridge cannot
 * be used with an SDL_Window pointer.
 */
public final class TitleBarHelper {
    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/TitleBar");
    private static final AtomicBoolean NOTED = new AtomicBoolean();

    private TitleBarHelper() {
    }

    public static void applyOnce(Minecraft client) {
        if (client == null || client.getWindow() == null || NOTED.getAndSet(true)) {
            return;
        }
        LOGGER.debug("Native dark title bar is not available through the SDL3 window backend");
    }
}
