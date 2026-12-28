package fun.enoughvisuals.port;

import net.minecraft.client.Minecraft;

/**
 * Compatibility holder for the old 1.21 immediate world buffer.
 * World effects now submit immutable geometry through SubmitNodeCollector.
 */
public final class WorldRenderBuffer {
    private WorldRenderBuffer() {
    }

    public static boolean check(Minecraft minecraft) {
        return minecraft != null
                && minecraft.getWindow() != null
                && minecraft.getWindow().getWidth() > 0 && minecraft.getWindow().getHeight() > 0
                && minecraft.getWindow().getWidth() > 0
                && minecraft.getWindow().getHeight() > 0;
    }

    /** Deferred submissions are flushed by the engine, not this compatibility class. */
    public static void invoke() {
    }
}
