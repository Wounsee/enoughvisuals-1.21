package fun.enoughvisuals.systems.cosmetic.pulse;

import net.fabricmc.api.ClientModInitializer;

/**
 * Initializes Pulse catalog state without registering its pre-26.3 immediate
 * feature renderer. Player cosmetics must be resubmitted through AvatarRenderState.
 */
public final class PulseLocalClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PulseCosmeticBridge.clear("CAPE");
        PulseCosmeticBridge.clear("GRAFFITI");
        PulsePetWorldRenderer.register();
    }
}
