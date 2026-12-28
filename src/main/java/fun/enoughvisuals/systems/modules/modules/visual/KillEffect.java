package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Register(name = "Kill Effect", id = "kill_effect", description = "Animated burn copy on player kill", category = Category.VISUAL)
public class KillEffect extends Module {
    private static final long CANDIDATE_TTL_MS = 2_600L;
    private static KillEffect INSTANCE;

    public final fun.enoughvisuals.systems.modules.settings.ModeSetting mode = add(new fun.enoughvisuals.systems.modules.settings.ModeSetting(
            "Режим",
            "mode",
            "Вид эффекта при убийстве",
            "Beam",
            "Beam",
            "Burn"
    ));

    public final fun.enoughvisuals.systems.modules.settings.ModeSetting colorSource = add(new fun.enoughvisuals.systems.modules.settings.ModeSetting(
            "Источник цвета",
            "color_source",
            "Тема или свой цвет",
            "Тема",
            "Тема",
            "Свой"
    ));

    public final ColorSetting accent = add(new ColorSetting(
            "Цвет",
            "color",
            "Собственный цвет эффекта",
            0xFFE85CFF
    ));

    public final SliderSetting lifetime = add(new SliderSetting(
            "Время горения",
            "lifetime",
            "Сколько длится прогорание копии",
            4.2,
            2.0,
            8.0,
            0.05,
            "s"
    ));

    public final SliderSetting lift = add(new SliderSetting(
            "Подлет",
            "lift",
            "Насколько высоко подлетает копия",
            0.85,
            0.0,
            2.0,
            0.05,
            "m"
    ));

    public final SliderSetting beamHeight = add(new SliderSetting(
            "Высота луча",
            "beam_height",
            "Высота светового столба",
            5.2,
            1.5,
            12.0,
            0.5
    ));

    public final SliderSetting beamWidth = add(new SliderSetting(
            "Ширина луча",
            "beam_width",
            "Ширина светового столба",
            0.42,
            0.08,
            1.2,
            0.02
    ));

    public final SliderSetting beamDuration = add(new SliderSetting(
            "Длительность луча",
            "beam_duration",
            "Длительность светового луча",
            2.2,
            1.0,
            5.0,
            0.1,
            "s"
    ));

    private final Map<Integer, StoredPlayer> candidates = new HashMap<>();
    private final List<ActiveEffect> effects = new ArrayList<>();
    private final List<KillBeam> beams = new ArrayList<>();
    private final com.mojang.blaze3d.vertex.ByteBufferBuilder allocator = new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 15);

    public KillEffect() {
        INSTANCE = this;
        accent.visibleWhen(() -> colorSource.is("Свой"));
        lifetime.visibleWhen(() -> mode.is("Burn"));
        lift.visibleWhen(() -> mode.is("Burn"));
        beamHeight.visibleWhen(() -> mode.is("Beam"));
        beamWidth.visibleWhen(() -> mode.is("Beam"));
        beamDuration.visibleWhen(() -> mode.is("Beam"));
    }

    public int getEffectiveColor() {
        if (colorSource.is("Тема")) {
            return fun.enoughvisuals.systems.modules.modules.client.CustomTheme.hudAccent();
        }
        return accent.get();
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public static void rememberCandidate(Entity target) {
        if (!active() || !(target instanceof Player player) || player == mc.player) return;
        INSTANCE.candidates.put(player.getId(), new StoredPlayer(player, System.currentTimeMillis() + CANDIDATE_TTL_MS));
    }

    public static void onKill(Entity target, int entityId) {
        if (!active()) return;

        StoredPlayer stored;
        if (target instanceof Player player && player != mc.player) {
            stored = new StoredPlayer(player, System.currentTimeMillis() + CANDIDATE_TTL_MS);
        } else {
            stored = INSTANCE.candidates.get(entityId);
        }

        if (stored != null) {
            INSTANCE.spawn(stored);
            INSTANCE.candidates.remove(entityId);
        }
    }

    public static void renderInWorld(WorldRenderContext context) {
        if (!active() || mc.player == null || mc.level == null) return;
        INSTANCE.render(context);
    }

    @Override
    protected void onDisable() {
        candidates.clear();
        effects.clear();
        beams.clear();
    }

    @Override
    public void onTick() {
        if (!isInGame()) {
            candidates.clear();
            effects.clear();
            beams.clear();
            return;
        }
        long now = System.currentTimeMillis();
        candidates.entrySet().removeIf(entry -> now > entry.getValue().expiresAtMs);
    }

    private void spawn(StoredPlayer stored) {
        if (mc.level == null) return;
        if (mode.is("Beam")) {
            beams.add(new KillBeam(stored.pos, 0.65f));
        } else {
            RemotePlayer copy = stored.createCopy();
            effects.add(new ActiveEffect(copy, stored.pos, stored.bodyYaw, stored.seed, lifetime.get().floatValue(), lift.get().floatValue()));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void render(WorldRenderContext context) {
        if (mode.is("Beam")) {
            renderBeams(context);
            return;
        }
        PoseStack matrices = context.matrixStack();
        Camera camera = context.camera();
        MultiBufferSource consumers = context.consumers();
        if (matrices == null || camera == null || consumers == null) return;

        float tickDelta = context.tickCounter() != null ? context.tickCounter().getGameTimeDeltaPartialTick(true) : 1.0f;
        long now = System.nanoTime();
        Vec3 cam = camera.getPosition();
        int accentColor = getEffectiveColor() & 0x00FFFFFF;

        Iterator<ActiveEffect> iterator = effects.iterator();
        while (iterator.hasNext()) {
            ActiveEffect effect = iterator.next();
            float age = (now - effect.startedNs) / 1_000_000_000.0f;
            float progress = Mth.clamp(age / effect.lifeSeconds, 0.0f, 1.0f);
            if (progress >= 1.0f) {
                iterator.remove();
                continue;
            }

            float liftProgress = liftCurve(progress);
            double yOffset = effect.lift * liftProgress;
            float spinDelaySeconds = effect.lifeSeconds * 0.16f;
            float spinProgress = Mth.clamp((age - spinDelaySeconds) / (effect.lifeSeconds - spinDelaySeconds), 0.0f, 1.0f);
            float spin = 455.0f * easeOutSine(spinProgress)
                    + Mth.sin(spinProgress * (float) Math.PI * 2.4f) * 6.0f * (1.0f - spinProgress);
            float sway = Mth.sin(progress * (float) Math.PI * 2.0f) * 0.035f * (1.0f - progress);
            float drift = Mth.sin(progress * (float) Math.PI * 3.5f + effect.seed * 0.01f) * 0.018f * (1.0f - progress);

            effect.copy.tickCount = effect.baseAge + (int) (age * 20.0f);
            effect.copy.absMoveTo(0.0, 0.0, 0.0, effect.storedYaw, effect.copy.getXRot());
            effect.copy.setYHeadRot(effect.storedHeadYaw);
            effect.copy.setYBodyRot(effect.storedBodyYaw);

            matrices.pushPose();
            matrices.translate(effect.pos.x + sway - cam.x, effect.pos.y + yOffset - cam.y, effect.pos.z + drift - cam.z);
            matrices.mulPose(Axis.YP.rotationDegrees(spin));

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);

            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(effect.pos.add(0.0, yOffset, 0.0)));
            float burnProgress = Mth.clamp(progress * 1.08f, 0.0f, 1.0f);
            MultiBufferSource tinted = new AlphaTintProvider(
                    consumers,
                    burnProgress,
                    effect.seed,
                    accentColor,
                    effect.spots,
                    effect.pos.x + sway - cam.x,
                    effect.pos.y + yOffset - cam.y,
                    effect.pos.z + drift - cam.z,
                    spin
            );
            EntityRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(effect.copy);
            EntityRenderState state = (EntityRenderState) renderer.createRenderState(effect.copy, tickDelta);
            renderer.render(state, matrices, tinted, light);

            if (consumers instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch();
            }

            matrices.popPose();

            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    private float liftCurve(float progress) {
        float floaty = Mth.sin(progress * (float) Math.PI) * 0.09f;
        float micro = Mth.sin(progress * (float) Math.PI * 5.0f) * 0.018f * (1.0f - progress);
        return Mth.clamp(progress + floaty + micro, 0.0f, 1.0f);
    }

    private static float easeOutSine(float value) {
        return Mth.sin(Mth.clamp(value, 0.0f, 1.0f) * (float) Math.PI * 0.5f);
    }

    private static final class StoredPlayer {
        final GameProfile profile;
        final Vec3 pos;
        final float yaw;
        final float pitch;
        final float headYaw;
        final float bodyYaw;
        final int age;
        final int seed;
        final PlayerSkin skinTextures;
        final net.minecraft.world.item.ItemStack mainHand;
        final net.minecraft.world.item.ItemStack offHand;
        final long expiresAtMs;

        StoredPlayer(Player player, long expiresAtMs) {
            this.profile = player.getGameProfile();
            this.pos = player.position();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            this.headYaw = player.yHeadRot;
            this.bodyYaw = player.yBodyRot;
            this.age = player.tickCount;
            this.seed = player.getId() * 9973 + player.tickCount * 37;
            this.skinTextures = resolveSkinTextures(player);
            this.mainHand = player.getItemInHand(InteractionHand.MAIN_HAND).copy();
            this.offHand = player.getItemInHand(InteractionHand.OFF_HAND).copy();
            this.expiresAtMs = expiresAtMs;
        }

        RemotePlayer createCopy() {
            GameProfile profileCopy = new GameProfile(profile.getId() == null ? UUID.randomUUID() : profile.getId(), profile.getName());
            profileCopy.getProperties().putAll(profile.getProperties());
            RemotePlayer copy = new BurnCopyPlayerEntity(mc.level, profileCopy, skinTextures);
            copy.absMoveTo(0.0, 0.0, 0.0, yaw, pitch);
            copy.yRotO = yaw;
            copy.xRotO = pitch;
            copy.yHeadRot = headYaw;
            copy.yHeadRotO = headYaw;
            copy.yBodyRot = bodyYaw;
            copy.yBodyRotO = bodyYaw;
            copy.tickCount = age;
            copy.setItemInHand(InteractionHand.MAIN_HAND, mainHand.copy());
            copy.setItemInHand(InteractionHand.OFF_HAND, offHand.copy());
            return copy;
        }

        private static PlayerSkin resolveSkinTextures(Player player) {
            if (mc.getConnection() != null) {
                PlayerInfo entry = mc.getConnection().getPlayerInfo(player.getUUID());
                if (entry != null) {
                    return entry.getSkin();
                }
            }
            if (player instanceof AbstractClientPlayer clientPlayer) {
                return clientPlayer.getSkin();
            }
            return null;
        }
    }

    private static final class BurnCopyPlayerEntity extends RemotePlayer {
        private final PlayerSkin skinTextures;

        private BurnCopyPlayerEntity(ClientLevel world, GameProfile profile, PlayerSkin skinTextures) {
            super(world, profile);
            this.skinTextures = skinTextures;
        }

        @Override
        public PlayerSkin getSkin() {
            return skinTextures != null ? skinTextures : super.getSkin();
        }
    }

    private static final class ActiveEffect {
        final RemotePlayer copy;
        final Vec3 pos;
        final float storedYaw;
        final float storedHeadYaw;
        final float storedBodyYaw;
        final int baseAge;
        final int seed;
        final BurnSpot[] spots;
        final long startedNs;
        final float lifeSeconds;
        final float lift;

        ActiveEffect(RemotePlayer copy, Vec3 pos, float bodyYaw, int seed, float lifeSeconds, float lift) {
            this.copy = copy;
            this.pos = pos;
            this.storedYaw = copy.getYRot();
            this.storedHeadYaw = copy.yHeadRot;
            this.storedBodyYaw = bodyYaw;
            this.baseAge = copy.tickCount;
            this.seed = seed;
            this.spots = BurnSpot.create(seed);
            this.startedNs = System.nanoTime();
            this.lifeSeconds = lifeSeconds;
            this.lift = lift;
        }
    }

    private record BurnSpot(float x, float y, float z, float maxRadius, float power, float yScale) {
        static BurnSpot[] create(int seed) {
            BurnSpot[] spots = new BurnSpot[9];
            for (int i = 0; i < spots.length; i++) {
                float side = hash(seed, i, 3) < 0.5f ? -1.0f : 1.0f;
                float x = side * (0.08f + hash(seed, i, 5) * 0.70f);
                float y = 0.04f + hash(seed, i, 7) * 1.88f;
                float z = (hash(seed, i, 11) - 0.5f) * 0.72f;
                float maxRadius = 1.45f + hash(seed, i, 17) * 1.95f;
                float power = 1.42f + hash(seed, i, 19) * 0.58f;
                float yScale = 0.58f + hash(seed, i, 23) * 0.92f;
                spots[i] = new BurnSpot(x, y, z, maxRadius, power, yScale);
            }
            return spots;
        }

        private static float hash(int seed, int index, int salt) {
            int x = seed + index * 73428767 + salt * 912931;
            x ^= x << 13;
            x ^= x >>> 17;
            x ^= x << 5;
            return (x & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
        }
    }

    private static final class AlphaTintProvider implements MultiBufferSource {
        private final MultiBufferSource delegate;
        private final float progress;
        private final int seed;
        private final int accent;
        private final BurnSpot[] spots;
        private final double originX;
        private final double originY;
        private final double originZ;
        private final float spin;

        private AlphaTintProvider(MultiBufferSource delegate, float progress, int seed, int accent, BurnSpot[] spots,
                                  double originX, double originY, double originZ, float spin) {
            this.delegate = delegate;
            this.progress = progress;
            this.seed = seed;
            this.accent = accent;
            this.spots = spots;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.spin = spin;
        }

        @Override
        public VertexConsumer getBuffer(RenderType layer) {
            return new AlphaTintConsumer(delegate.getBuffer(layer), progress, seed, accent, spots, originX, originY, originZ, spin);
        }
    }

    private static final class AlphaTintConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final float progress;
        private final int seed;
        private final int accent;
        private final BurnSpot[] spots;
        private final double originX;
        private final double originY;
        private final double originZ;
        private final float inverseSpinCos;
        private final float inverseSpinSin;
        private final Vector3f transformed = new Vector3f();
        private final VertexData[] quad = new VertexData[4];
        private float lastX;
        private float lastY;
        private float lastZ;
        private VertexData current;
        private int quadSize;

        private AlphaTintConsumer(VertexConsumer delegate, float progress, int seed, int accent, BurnSpot[] spots,
                                  double originX, double originY, double originZ, float spin) {
            this.delegate = delegate;
            this.progress = progress;
            this.seed = seed;
            this.accent = accent;
            this.spots = spots;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            float inverseSpin = (float) Math.toRadians(-spin);
            this.inverseSpinCos = Mth.cos(inverseSpin);
            this.inverseSpinSin = Mth.sin(inverseSpin);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            captureTransformed(x, y, z);
            current = new VertexData();
            current.x = x;
            current.y = y;
            current.z = z;
            current.localX = lastX;
            current.localY = lastY;
            current.localZ = lastZ;
            return this;
        }

        @Override
        public VertexConsumer addVertex(Matrix4f matrix, float x, float y, float z) {
            matrix.transformPosition(x, y, z, transformed);
            return addVertex(transformed.x(), transformed.y(), transformed.z());
        }

        @Override
        public VertexConsumer addVertex(PoseStack.Pose matrix, float x, float y, float z) {
            return addVertex(matrix.pose(), x, y, z);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            if (current != null) {
                current.red = red;
                current.green = green;
                current.blue = blue;
                current.alpha = alpha;
            }
            return this;
        }

        private void captureTransformed(float x, float y, float z) {
            float px = (float) (x - originX);
            float py = (float) (y - originY);
            float pz = (float) (z - originZ);
            lastX = px * inverseSpinCos + pz * inverseSpinSin;
            lastY = py;
            lastZ = -px * inverseSpinSin + pz * inverseSpinCos;
        }

        private float dissolveEdge(float x, float y, float z) {
            float dirtyNoise = dirtyNoise(x, y, z) * 0.42f;
            float cellNoise = cellNoise(x, y, z) * 0.26f;
            float flameNoise = flameNoise(x, y, z) * 0.22f;
            float edge = -10.0f;
            float globalProgress = (float) Math.pow(progress, 1.72f);
            for (BurnSpot spot : spots) {
                float spotProgress = Mth.clamp(globalProgress * (0.76f + spot.power() * 0.18f), 0.0f, 1.0f);
                float radius = spot.maxRadius() * spotProgress - 0.18f;
                float spotEdge = circularBurn(x, y, z, spot.x(), spot.y(), spot.z(), radius, spot.yScale());
                edge = Math.max(edge, spotEdge);
            }
            return edge + dirtyNoise + cellNoise + flameNoise;
        }

        private float circularBurn(float x, float y, float z, float cx, float cy, float cz, float radius, float yScale) {
            float dx = x - cx;
            float dy = (y - cy) * yScale;
            float dz = z - cz;
            return radius - Mth.sqrt(dx * dx + dy * dy + dz * dz);
        }

        private float vertexNoise(float x, float y, float z) {
            double value = Math.sin(x * 12.9898 + y * 78.233 + z * 37.719 + seed * 0.013);
            return (float) (value - Math.floor(value));
        }

        private float dirtyNoise(float x, float y, float z) {
            float n1 = vertexNoise(x * 1.7f + 0.31f, y * 1.7f - 0.17f, z * 1.7f + 0.53f);
            float n2 = vertexNoise(x * 4.6f - 0.21f, y * 4.6f + 0.43f, z * 4.6f - 0.39f);
            float n3 = vertexNoise(x * 9.0f + 0.67f, y * 9.0f - 0.71f, z * 9.0f + 0.19f);
            return (n1 * 0.50f + n2 * 0.34f + n3 * 0.16f) - 0.5f;
        }

        private float flameNoise(float x, float y, float z) {
            float vertical = Mth.sin((x * 3.2f + z * 4.1f + seed * 0.017f) + progress * 2.0f);
            float lick = Mth.sin((y * 11.5f + x * 5.4f) + seed * 0.021f);
            return (vertical * 0.45f + lick * 0.55f) * (0.35f + progress * 0.65f);
        }

        private float cellNoise(float x, float y, float z) {
            int ix = Mth.floor(x * 5.5f);
            int iy = Mth.floor(y * 5.5f);
            int iz = Mth.floor(z * 5.5f);
            int h = seed;
            h ^= ix * 73428767;
            h ^= iy * 912931;
            h ^= iz * 42343;
            h ^= h << 13;
            h ^= h >>> 17;
            h ^= h << 5;
            return ((h & 0x7FFFFFFF) / (float) 0x7FFFFFFF) - 0.5f;
        }

        private float smoothstep(float edge0, float edge1, float value) {
            float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0f, 1.0f);
            return t * t * (3.0f - 2.0f * t);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (current != null) {
                current.u = u;
                current.v = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (current != null) {
                current.overlayU = u;
                current.overlayV = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (current != null) {
                current.lightU = u;
                current.lightV = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (current != null) {
                current.normalX = x;
                current.normalY = y;
                current.normalZ = z;
                pushVertex(current);
                current = null;
            }
            return this;
        }

        private void pushVertex(VertexData vertex) {
            quad[quadSize++] = vertex;
            if (quadSize == 4) {
                emitSubdividedQuad();
                quadSize = 0;
            }
        }

        private void emitSubdividedQuad() {
            int steps = 4;
            for (int y = 0; y < steps; y++) {
                float v0 = y / (float) steps;
                float v1 = (y + 1) / (float) steps;
                for (int x = 0; x < steps; x++) {
                    float u0 = x / (float) steps;
                    float u1 = (x + 1) / (float) steps;
                    emitVertex(sample(u0, v0));
                    emitVertex(sample(u1, v0));
                    emitVertex(sample(u1, v1));
                    emitVertex(sample(u0, v1));
                }
            }
        }

        private VertexData sample(float u, float v) {
            VertexData a = lerp(quad[0], quad[1], u);
            VertexData b = lerp(quad[3], quad[2], u);
            return lerp(a, b, v);
        }

        private VertexData lerp(VertexData a, VertexData b, float t) {
            VertexData out = new VertexData();
            out.x = Mth.lerp(t, a.x, b.x);
            out.y = Mth.lerp(t, a.y, b.y);
            out.z = Mth.lerp(t, a.z, b.z);
            out.localX = Mth.lerp(t, a.localX, b.localX);
            out.localY = Mth.lerp(t, a.localY, b.localY);
            out.localZ = Mth.lerp(t, a.localZ, b.localZ);
            out.u = Mth.lerp(t, a.u, b.u);
            out.v = Mth.lerp(t, a.v, b.v);
            out.red = Mth.lerp(t, a.red, b.red);
            out.green = Mth.lerp(t, a.green, b.green);
            out.blue = Mth.lerp(t, a.blue, b.blue);
            out.alpha = Mth.lerp(t, a.alpha, b.alpha);
            out.overlayU = Mth.lerp(t, a.overlayU, b.overlayU);
            out.overlayV = Mth.lerp(t, a.overlayV, b.overlayV);
            out.lightU = Mth.lerp(t, a.lightU, b.lightU);
            out.lightV = Mth.lerp(t, a.lightV, b.lightV);
            out.normalX = Mth.lerp(t, a.normalX, b.normalX);
            out.normalY = Mth.lerp(t, a.normalY, b.normalY);
            out.normalZ = Mth.lerp(t, a.normalZ, b.normalZ);
            return out;
        }

        private void emitVertex(VertexData vertex) {
            int[] color = colorFor(vertex);
            delegate.addVertex(vertex.x, vertex.y, vertex.z)
                    .setColor(color[0], color[1], color[2], color[3])
                    .setUv(vertex.u, vertex.v)
                    .setUv1((int) vertex.overlayU, (int) vertex.overlayV)
                    .setUv2((int) vertex.lightU, (int) vertex.lightV)
                    .setNormal(vertex.normalX, vertex.normalY, vertex.normalZ);
        }

        private int[] colorFor(VertexData vertex) {
            float burnEdge = dissolveEdge(vertex.localX, vertex.localY, vertex.localZ);
            float burnMask = smoothstep(0.24f, 0.62f, burnEdge);
            float outerGlow = smoothstep(-1.10f, -0.16f, burnEdge) * (1.0f - smoothstep(0.72f, 1.72f, burnEdge));
            float innerGlow = smoothstep(-0.54f, 0.24f, burnEdge) * (1.0f - smoothstep(0.86f, 1.92f, burnEdge));
            float ember = Mth.clamp(outerGlow * 0.82f + innerGlow * 1.18f, 0.0f, 1.0f);
            int ar = (accent >> 16) & 0xFF;
            int ag = (accent >> 8) & 0xFF;
            int ab = accent & 0xFF;
            int hotR = Math.min(255, ar + 62);
            int hotG = Math.min(255, ag + 58);
            int hotB = Math.min(255, ab + 72);

            float mix = Mth.clamp(ember * 1.75f, 0.0f, 1.0f);
            int r = (int) Mth.lerp(mix, vertex.red, hotR);
            int g = (int) Mth.lerp(mix, vertex.green, hotG);
            int b = (int) Mth.lerp(mix, vertex.blue, hotB);
            float edgeFill = Math.max(0.0f, ember - burnMask * 0.12f) * 1.18f;
            int a = Mth.clamp((int) (vertex.alpha * Math.max(1.0f - burnMask, edgeFill)), 0, 255);
            return new int[]{r, g, b, a};
        }

        private static final class VertexData {
            float x;
            float y;
            float z;
            float localX;
            float localY;
            float localZ;
            float u;
            float v;
            float red = 255.0f;
            float green = 255.0f;
            float blue = 255.0f;
            float alpha = 255.0f;
            float overlayU;
            float overlayV;
            float lightU;
            float lightV;
            float normalX;
            float normalY = 1.0f;
            float normalZ;
        }
    }

    private void renderBeams(WorldRenderContext context) {
        if (beams.isEmpty() || mc.player == null || mc.level == null) return;

        long now = System.currentTimeMillis();
        long durMs = (long) (beamDuration.get() * 1000.0);

        int color = getEffectiveColor();
        int cr = (color >> 16) & 0xFF;
        int cg = (color >> 8) & 0xFF;
        int cb = color & 0xFF;

        PoseStack matrices = context.matrixStack();
        Matrix4f mat = matrices.last().pose();
        Vec3 cam = context.camera().getPosition();

        Iterator<KillBeam> it = beams.iterator();
        while (it.hasNext()) {
            KillBeam beam = it.next();
            float progress = (now - beam.start) / (float) durMs;
            if (progress >= 1.0F) {
                it.remove();
                continue;
            }

            float fadeIn = Mth.clamp(progress * 5.5F, 0.0F, 1.0F);
            float fadeOut = progress > 0.5F ? 1.0F - (progress - 0.5F) / 0.5F : 1.0F;
            beam.alpha = smooth(fadeIn) * smooth(fadeOut);
            beam.progress = progress;
        }

        if (beams.isEmpty()) return;

        MultiBufferSource.BufferSource immediate = MultiBufferSource.immediate(allocator);
        VertexConsumer buf = immediate.getBuffer(BEAM_LAYER);

        float pulse = 0.9F + 0.1F * Mth.sin(now % 1600L / 1600.0F * (float) (Math.PI * 2.0));
        for (KillBeam beam : beams) {
            drawBeam(buf, mat, cam, beam, cr, cg, cb, pulse);
        }

        immediate.endBatch();
    }

    private void drawBeam(VertexConsumer buf, Matrix4f mat, Vec3 cam, KillBeam beam,
                          int r, int g, int b, float pulse) {
        if (beam.alpha <= 0.01F) return;

        float grow = smooth(Math.min(beam.progress * 3.5F, 1.0F));
        float h = beamHeight.get().floatValue() * grow;
        float base = beamWidth.get().floatValue() * beam.radius;
        float x = (float) (beam.x - cam.x);
        float y = (float) (beam.y - cam.y + 0.035F);
        float z = (float) (beam.z - cam.z);

        float spin = (System.currentTimeMillis() - beam.start) / 1000.0F * 0.85F;
        float coreAlpha = 150.0F * beam.alpha * pulse;
        float softAlpha = 54.0F * beam.alpha;

        drawVerticalPetals(buf, mat, x, y, z, h, base * 0.72F, spin, r, g, b, (int) coreAlpha, 6);
        drawVerticalPetals(buf, mat, x, y, z, h * 0.82F, base * 1.28F, -spin * 0.55F, r, g, b, (int) softAlpha, 8);

        float bloom = 0.55F + 0.45F * grow;
        drawSoftDisc(buf, mat, x, y + 0.01F, z, base * 2.25F * bloom, r, g, b, (int) (42.0F * beam.alpha));
        drawSoftDisc(buf, mat, x, y + h * 0.98F, z, base * 0.92F * beam.alpha, r, g, b, (int) (28.0F * beam.alpha));

        for (int i = 0; i < 3; i++) {
            float wave = (beam.progress + i * 0.22F) % 1.0F;
            float radius = base * (1.05F + wave * 2.25F);
            int alpha = (int) (52.0F * beam.alpha * (1.0F - wave));
            drawRing(buf, mat, x, y + i * 0.025F, z, radius, 0.035F + wave * 0.045F, r, g, b, alpha);
        }
    }

    private static void drawVerticalPetals(VertexConsumer buf, Matrix4f mat, float x, float y, float z,
                                           float h, float halfWidth, float spin, int r, int g, int b,
                                           int alpha, int petals) {
        if (alpha <= 0 || h <= 0.01F) return;

        float tau = (float) (Math.PI * 2.0);
        for (int i = 0; i < petals; i++) {
            float ang = spin + i / (float) petals * tau;
            float dx = Mth.cos(ang) * halfWidth;
            float dz = Mth.sin(ang) * halfWidth;
            int edgeAlpha = Math.max(0, alpha / 3);

            buf.addVertex(mat, x - dx, y, z - dz).setColor(r, g, b, edgeAlpha);
            buf.addVertex(mat, x, y + h * 0.08F, z).setColor(r, g, b, alpha);
            buf.addVertex(mat, x, y + h, z).setColor(r, g, b, 0);
            buf.addVertex(mat, x + dx, y, z + dz).setColor(r, g, b, edgeAlpha);
        }
    }

    private static void drawSoftDisc(VertexConsumer buf, Matrix4f mat, float x, float y, float z,
                                     float radius, int r, int g, int b, int alpha) {
        if (alpha <= 0 || radius <= 0.01F) return;

        int segments = 56;
        float tau = (float) (Math.PI * 2.0);
        for (int i = 0; i < segments; i++) {
            float a0 = i / (float) segments * tau;
            float a1 = (i + 1) / (float) segments * tau;
            buf.addVertex(mat, x, y, z).setColor(r, g, b, alpha);
            buf.addVertex(mat, x + Mth.cos(a0) * radius, y, z + Mth.sin(a0) * radius).setColor(r, g, b, 0);
            buf.addVertex(mat, x + Mth.cos(a1) * radius, y, z + Mth.sin(a1) * radius).setColor(r, g, b, 0);
            buf.addVertex(mat, x, y, z).setColor(r, g, b, alpha);
        }
    }

    private static void drawRing(VertexConsumer buf, Matrix4f mat, float x, float y, float z,
                                 float radius, float width, int r, int g, int b, int alpha) {
        if (alpha <= 0 || radius <= width) return;

        int segments = 64;
        float tau = (float) (Math.PI * 2.0);
        for (int i = 0; i < segments; i++) {
            float a0 = i / (float) segments * tau;
            float a1 = (i + 1) / (float) segments * tau;

            float x0 = Mth.cos(a0);
            float z0 = Mth.sin(a0);
            float x1 = Mth.cos(a1);
            float z1 = Mth.sin(a1);

            buf.addVertex(mat, x + x0 * (radius - width), y, z + z0 * (radius - width)).setColor(r, g, b, 0);
            buf.addVertex(mat, x + x0 * radius, y, z + z0 * radius).setColor(r, g, b, alpha);
            buf.addVertex(mat, x + x1 * radius, y, z + z1 * radius).setColor(r, g, b, alpha);
            buf.addVertex(mat, x + x1 * (radius - width), y, z + z1 * (radius - width)).setColor(r, g, b, 0);
        }
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static class KillBeam {
        final double x, y, z;
        final float radius;
        final long start;
        float alpha;
        float progress;

        KillBeam(Vec3 pos, float radius) {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
            this.radius = radius;
            this.start = System.currentTimeMillis();
        }
    }

    private static final RenderType BEAM_LAYER = RenderType.create(
            "kill_effect_beam",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1 << 15,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );
}
