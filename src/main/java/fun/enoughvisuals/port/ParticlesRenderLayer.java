package fun.enoughvisuals.port;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;

public final class ParticlesRenderLayer {
    private static final Map<ResourceLocation, RenderType> CACHE = new ConcurrentHashMap<>();
    private ParticlesRenderLayer() { }
    public static RenderType resolve(ResourceLocation id) {
        return CACHE.computeIfAbsent(id, key -> RenderType.create(
                key.toString(), DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
                1024, false, true, RenderType.CompositeState.builder()
                        .setTextureState(new RenderStateShard.TextureStateShard(key, TriState.FALSE, false))
                        .setShaderState(RenderStateShard.POSITION_TEXTURE_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)));
    }
}
