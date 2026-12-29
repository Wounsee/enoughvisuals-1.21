package fun.enoughvisuals.systems.emotions.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.emotions.PulseEmotionModel;
import fun.enoughvisuals.systems.emotions.PulseEmotionProp;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.player.PlayerModelType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Entry point for submitting Pulse BOBJ animations with the player's actual skin. */
@Environment(EnvType.CLIENT)
public final class PulseEmotionRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("EnoughVisuals/PulseEmotions");
    private static final Identifier WIDE_RIG = Identifier.fromNamespaceAndPath("enough", "emotions/rig/default.bobj");
    private static final Identifier SLIM_RIG = Identifier.fromNamespaceAndPath("enough", "emotions/rig/slim.bobj");
    private static final Object LOAD_LOCK = new Object();
    private static final Map<PulseEmotionProp, CachedProp> PROP_CACHE =
            Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Set<PulseEmotionProp> FAILED_PROPS =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private static volatile BobjRig wide;
    private static volatile BobjRig slim;
    private static volatile boolean loadFailureLogged;

    private PulseEmotionRenderer() {
    }

    /**
     * Submits a player emotion using Minecraft 26.3's deferred entity geometry path.
     * The collector captures the current transform and invokes the geometry callback later.
     */
    public static boolean render(
            AvatarRenderState state,
            PoseStack matrices,
            SubmitNodeCollector collector,
            int light,
            int overlay,
            Identifier skinTexture,
            PulseEmotionModel emotion,
            double elapsedSeconds,
            float blend
    ) {
        return render(state, matrices, collector, light, overlay, skinTexture,
                emotion, elapsedSeconds, blend, 1.0f);
    }

    /** Submits a player emotion with the requested alpha through the translucent skin pipeline. */
    public static boolean render(
            AvatarRenderState state,
            PoseStack matrices,
            SubmitNodeCollector collector,
            int light,
            int overlay,
            Identifier skinTexture,
            PulseEmotionModel emotion,
            double elapsedSeconds,
            float blend,
            float alpha
    ) {
        if (state == null || matrices == null || collector == null || skinTexture == null || emotion == null) {
            return false;
        }

        try {
            BobjRig rig = rigFor(state);
            BobjRig.Pose pose = rig.evaluate(emotion.sampleSeconds(elapsedSeconds), blend);
            float clampedAlpha = Math.max(0.0f, Math.min(1.0f, alpha));
            if (clampedAlpha <= 0.0f) return true;

            // Player skins have translucent second-layer pixels; preserve that path in 26.3.
            RenderType layer = RenderTypes.entityTranslucent(skinTexture);
            BobjRig.SkinLayerVisibility visibility = new BobjRig.SkinLayerVisibility(
                    state.showHat,
                    state.showJacket,
                    state.showRightSleeve,
                    state.showLeftSleeve,
                    state.showRightPants,
                    state.showLeftPants);
            collector.submitCustomGeometry(matrices, layer,
                    (entry, vertices) -> rig.render(pose, entry, vertices,
                            light, overlay, clampedAlpha, visibility));

            renderProps(emotion, pose, matrices, collector, light, overlay, clampedAlpha);
            return true;
        } catch (IOException | RuntimeException exception) {
            if (!loadFailureLogged) {
                loadFailureLogged = true;
                LOGGER.error("Unable to submit Pulse BOBJ emotion", exception);
            }
            return false;
        }
    }

    /** Evaluates the same pose used by {@link #render}; useful for held-item/cosmetic attachment. */
    public static BobjRig.Pose pose(
            AvatarRenderState state,
            PulseEmotionModel emotion,
            double elapsedSeconds,
            float blend
    ) throws IOException {
        return rigFor(state).evaluate(emotion.sampleSeconds(elapsedSeconds), blend);
    }

    /** Drops parsed rig caches after a resource reload. Safe to call from the client thread. */
    public static void clearCache() {
        synchronized (LOAD_LOCK) {
            wide = null;
            slim = null;
            loadFailureLogged = false;
        }
        Set<Identifier> textures = new HashSet<>();
        synchronized (PROP_CACHE) {
            for (CachedProp prop : PROP_CACHE.values()) textures.add(prop.texture);
            PROP_CACHE.clear();
        }
        synchronized (FAILED_PROPS) {
            FAILED_PROPS.clear();
        }
        Minecraft client = Minecraft.getInstance();
        for (Identifier texture : textures) client.getTextureManager().release(texture);
    }

    private static void renderProps(
            PulseEmotionModel emotion,
            BobjRig.Pose pose,
            PoseStack matrices,
            SubmitNodeCollector collector,
            int light,
            int overlay,
            float alpha
    ) {
        for (PulseEmotionProp prop : emotion.propModels()) {
            try {
                CachedProp cached = cachedProp(prop);
                RenderType layer = alpha < 0.999f
                        ? RenderTypes.entityTranslucent(cached.texture)
                        : RenderTypes.entityCutout(cached.texture);
                collector.submitCustomGeometry(matrices, layer,
                        (entry, vertices) -> cached.mesh.render(pose, entry,
                                vertices, light, overlay, alpha));
            } catch (IOException | RuntimeException exception) {
                boolean firstFailure;
                synchronized (FAILED_PROPS) {
                    firstFailure = FAILED_PROPS.add(prop);
                }
                if (firstFailure) LOGGER.error("Unable to submit Pulse emotion prop {}", prop.name(), exception);
            }
        }
    }

    private static CachedProp cachedProp(PulseEmotionProp prop) throws IOException {
        CachedProp cached = PROP_CACHE.get(prop);
        if (cached != null) return cached;
        synchronized (PROP_CACHE) {
            cached = PROP_CACHE.get(prop);
            if (cached != null) return cached;

            BobjPropMesh mesh = BobjPropMesh.parse(prop.objSource());
            byte[] png = prop.texturePng();
            Identifier textureId = Identifier.fromNamespaceAndPath(
                    "enough", "emotions/generated/prop_" + contentHash(prop.objSource(), png));
            NativeImage image = NativeImage.read(png);
            DynamicTexture texture = new DynamicTexture(() -> textureId.toString(), image);
            try {
                Minecraft.getInstance().getTextureManager().register(textureId, texture);
            } catch (RuntimeException exception) {
                texture.close();
                throw exception;
            }

            cached = new CachedProp(mesh, textureId);
            PROP_CACHE.put(prop, cached);
            return cached;
        }
    }

    private static String contentHash(String objSource, byte[] png) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(objSource.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(png);
            return HexFormat.of().formatHex(digest.digest(), 0, 12);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static BobjRig rigFor(AvatarRenderState state) throws IOException {
        boolean useSlim = state.skin != null && state.skin.model() == PlayerModelType.SLIM;
        BobjRig cached = useSlim ? slim : wide;
        if (cached != null) return cached;

        synchronized (LOAD_LOCK) {
            cached = useSlim ? slim : wide;
            if (cached != null) return cached;
            cached = loadRig(useSlim ? SLIM_RIG : WIDE_RIG);
            if (useSlim) slim = cached;
            else wide = cached;
            return cached;
        }
    }

    private static BobjRig loadRig(Identifier identifier) throws IOException {
        Resource resource = Minecraft.getInstance().getResourceManager().getResource(identifier)
                .orElseThrow(() -> new IOException("Missing BOBJ player rig: " + identifier));
        try (InputStream stream = resource.open()) {
            return BobjRigLoader.load(stream);
        }
    }

    private record CachedProp(BobjPropMesh mesh, Identifier texture) {
    }
}
