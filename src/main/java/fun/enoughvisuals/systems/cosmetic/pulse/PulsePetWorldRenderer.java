package fun.enoughvisuals.systems.cosmetic.pulse;

/**
 * Placeholder for the pet renderer while its owner-relative placement is
 * migrated to Minecraft 26.3's deferred entity submit pipeline.
 *
 * The previous implementation used the removed Fabric WorldRenderContext API
 * and submitted immediate MultiBufferSource geometry.
 */
public final class PulsePetWorldRenderer {
    private PulsePetWorldRenderer() {
    }

    public static void register() {
        // Pet rendering is intentionally paused; the catalog and equipment sync remain active.
    }
}
