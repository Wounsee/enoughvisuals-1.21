package fun.enoughvisuals.systems.cosmetic.pulse;

/**
 * Compatibility entry point for Pulse pets.
 *
 * <p>The old implementation rendered through Fabric's removed WorldRenderEvents and
 * Minecraft's removed MultiBufferSource API. Its immediate renderer is not safe to
 * run in the deferred 26.3 renderer. Keep registration inert until pet geometry is
 * submitted through LevelRenderEvents.COLLECT_SUBMITS.</p>
 */
public final class PulsePetWorldRenderer {
    private PulsePetWorldRenderer() {
    }

    public static void register() {
        // Deferred Pulse pet rendering has not been migrated yet.
    }
}
