package fun.enoughvisuals.port;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Resolves the standard 26.3 entity pipeline for custom particle textures. */
public final class ParticlesRenderLayer {
    private static final Map<Identifier, RenderType> CACHE = new ConcurrentHashMap<>();

    private ParticlesRenderLayer() {
    }

    public static RenderType resolve(Identifier id) {
        return CACHE.computeIfAbsent(id, key -> RenderTypes.entityTranslucent(key, false));
    }
}
