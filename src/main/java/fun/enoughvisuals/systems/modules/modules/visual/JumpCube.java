package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.TriState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Register(name = "Jump Cube", id = "jump_cube", description = "Кубики вокруг игрока - прыгают и крутятся", category = Category.VISUAL)
public class JumpCube extends Module {

    private static JumpCube INSTANCE;

    public final ColorSetting tintColor = add(new ColorSetting("Цвет", "color", "Цвет кубиков", 0xFF00FFFF));
    public final SliderSetting count = add(new SliderSetting("Кубиков", "count", "Количество спавнящихся кубиков в тик", 3, 1, 10, 1));
    public final SliderSetting size = add(new SliderSetting("Размер", "size", "Размер кубиков", 0.18, 0.05, 0.40, 0.01));

    private static final int RES_PX = 16;
    private static final long LIFETIME_MS = 2000L;
    private static final double SPAWN_MIN_DST = 0.6;
    private static final double SPAWN_MAX_DST = 2.6;
    private static final double MAX_OWNER_DIST = 6.0;
    private static final long RANGE_FADE_MS = 400L;
    private static final int[] JUMP_YAWS = {0, 90, 180, 270};

    private final Random random = new Random();
    private final List<Cube> cubes = new ArrayList<>();
    private final List<Cube> visible = new ArrayList<>();
    private final ByteBufferBuilder allocator = new ByteBufferBuilder(1 << 16);

    public JumpCube() {
        INSTANCE = this;
    }

    public static JumpCube active() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null;
    }

    @Override
    protected void onDisable() {
        cubes.clear();
    }

    public static void onPlayerJump() {
        JumpCube module = active();
        if (module != null) {
            for (Cube c : module.cubes) {
                c.tryStartJump();
            }
        }
    }

    public void onTick() {
        if (mc.player == null || mc.level == null) return;

        Vec3 playerPos = mc.player.position();
        List<BlockPos> candidates = getPlaceableAround(playerPos, SPAWN_MIN_DST, SPAWN_MAX_DST, 3);
        int toSpawn = count.get().intValue();
        for (int i = 0; i < toSpawn && !candidates.isEmpty(); i++) {
            int idx = random.nextInt(candidates.size());
            Vec3 sp = findSpawnPoint(candidates.get(idx), playerPos);
            if (sp != null) cubes.add(new Cube(sp));
        }

        cubes.forEach(Cube::updateLogic);
        cubes.removeIf(Cube::isDead);
    }

    public static void renderInWorld(WorldRenderContext context) {
        JumpCube module = active();
        if (module == null || mc.player == null || mc.level == null) return;
        if (module.cubes.isEmpty()) return;

        float pt = context.tickCounter() != null ? context.tickCounter().getGameTimeDeltaPartialTick(true) : 1.0f;
        Vec3 cam = context.camera().getPosition();
        PoseStack pose = context.matrixStack();
        float s = module.size.get().floatValue();

        int base = module.tintColor.get();
        int cr = (base >> 16) & 0xFF;
        int cg = (base >> 8) & 0xFF;
        int cb = base & 0xFF;

        module.visible.clear();
        for (Cube c : module.cubes) {
            if (c.isDead()) continue;
            float alpha = c.getAlpha();
            if (alpha < 0.01f) continue;

            double wx = c.spawnPos.x - cam.x;
            double wy = c.spawnPos.y + c.getJumpYOffset(pt) - cam.y;
            double wz = c.spawnPos.z - cam.z;

            pose.pushPose();
            pose.translate(wx, wy, wz);
            if (c.jumpTicksMax > 0) {
                float tLerped = Mth.lerp(pt, (float) c.prevJumpTicks, (float) c.jumpTicks);
                float phase = 1.0f - tLerped / (float) c.jumpTicksMax;
                pose.mulPose(Axis.YP.rotationDegrees(c.jumpYaw));
                pose.mulPose(Axis.XP.rotationDegrees(90.0f * phase));
            }
            pose.scale(alpha, alpha, alpha);
            c.cubeMatrix.set(pose.last().pose());
            pose.popPose();

            pose.pushPose();
            pose.translate(wx, wy, wz);
            pose.mulPose(context.camera().rotation());
            pose.scale(alpha, alpha, alpha);
            c.glowMatrix.set(pose.last().pose());
            pose.popPose();

            c.cachedAlpha = alpha;
            module.visible.add(c);
        }

        if (module.visible.isEmpty()) return;

        MultiBufferSource.BufferSource immediate = MultiBufferSource.immediate(module.allocator);

        VertexConsumer buf = immediate.getBuffer(FILL_LAYER);
        for (Cube c : module.visible) {
            int fa = (int) (c.cachedAlpha * 0.2f * 255);
            if (fa > 0) drawCubeFill(buf, c.cubeMatrix, s, cr, cg, cb, fa);
        }

        buf = immediate.getBuffer(LINE_LAYER);
        for (Cube c : module.visible) {
            int ea = (int) (c.cachedAlpha * 255);
            if (ea > 0) drawCubeEdges(buf, c.cubeMatrix, s, cr, cg, cb, ea);
        }

        buf = immediate.getBuffer(GLOW_LAYER_BIG);
        for (Cube c : module.visible) drawGlow(buf, c.glowMatrix, cr, cg, cb, (int) (35 * c.cachedAlpha), s * 5.5f);

        buf = immediate.getBuffer(GLOW_LAYER_SMALL);
        for (Cube c : module.visible) drawGlow(buf, c.glowMatrix, cr, cg, cb, (int) (40 * c.cachedAlpha), s * 1.8f);

        immediate.endBatch();
    }

    private List<BlockPos> getPlaceableAround(Vec3 center, double minDst, double maxDst, int offsetDown) {
        List<BlockPos> result = new ArrayList<>();
        if (mc.level == null) return result;
        double xE = center.x, yE = center.y + 1.0, zE = center.z;
        for (double x = xE - maxDst; x < xE + maxDst; x++) {
            for (double z = zE - maxDst; z < zE + maxDst; z++) {
                for (double y = yE - offsetDown; y < yE; y++) {
                    BlockPos pos = BlockPos.containing(x, y, z);
                    if (canPlace(pos) && !result.contains(pos)) result.add(pos);
                }
            }
        }
        return result;
    }

    private boolean canPlace(BlockPos pos) {
        if (mc.level == null) return false;
        if (!mc.level.isEmptyBlock(pos)) return false;
        if (mc.level.isEmptyBlock(pos.below())) return false;
        return mc.level.getEntities(null, new AABB(pos)).isEmpty();
    }

    private Vec3 findSpawnPoint(BlockPos pos, Vec3 playerPos) {
        double resOff = 1.0 / RES_PX;
        double half = resOff / 2.0;
        for (int att = 64; att > 0; att--) {
            Vec3 v = new Vec3(
                    pos.getX() + random.nextDouble(),
                    pos.getY() + random.nextDouble(),
                    pos.getZ() + random.nextDouble()
            );
            double dst = v.distanceTo(playerPos);
            if (dst >= SPAWN_MIN_DST && dst <= SPAWN_MAX_DST) {
                double sx = Math.floor(v.x * RES_PX) / RES_PX + half;
                double sy = Math.floor(v.y) + half - resOff;
                double sz = Math.floor(v.z * RES_PX) / RES_PX + half;
                return new Vec3(sx, sy, sz);
            }
        }
        return null;
    }

    private static void drawCubeFill(VertexConsumer b, Matrix4f m, float s, int r, int g, int bl, int a) {
        float h = s / 2f;
        b.addVertex(m, -h, -h, -h).setColor(r, g, bl, a); b.addVertex(m, h, -h, -h).setColor(r, g, bl, a);
        b.addVertex(m, h, -h, h).setColor(r, g, bl, a); b.addVertex(m, -h, -h, h).setColor(r, g, bl, a);

        b.addVertex(m, -h, h, -h).setColor(r, g, bl, a); b.addVertex(m, h, h, -h).setColor(r, g, bl, a);
        b.addVertex(m, h, h, h).setColor(r, g, bl, a); b.addVertex(m, -h, h, h).setColor(r, g, bl, a);

        b.addVertex(m, -h, -h, -h).setColor(r, g, bl, a); b.addVertex(m, h, -h, -h).setColor(r, g, bl, a);
        b.addVertex(m, h, h, -h).setColor(r, g, bl, a); b.addVertex(m, -h, h, -h).setColor(r, g, bl, a);

        b.addVertex(m, -h, -h, h).setColor(r, g, bl, a); b.addVertex(m, h, -h, h).setColor(r, g, bl, a);
        b.addVertex(m, h, h, h).setColor(r, g, bl, a); b.addVertex(m, -h, h, h).setColor(r, g, bl, a);

        b.addVertex(m, -h, -h, -h).setColor(r, g, bl, a); b.addVertex(m, -h, -h, h).setColor(r, g, bl, a);
        b.addVertex(m, -h, h, h).setColor(r, g, bl, a); b.addVertex(m, -h, h, -h).setColor(r, g, bl, a);

        b.addVertex(m, h, -h, -h).setColor(r, g, bl, a); b.addVertex(m, h, -h, h).setColor(r, g, bl, a);
        b.addVertex(m, h, h, h).setColor(r, g, bl, a); b.addVertex(m, h, h, -h).setColor(r, g, bl, a);
    }

    private static void drawCubeEdges(VertexConsumer b, Matrix4f m, float s, int r, int g, int bl, int a) {
        float h = s / 2f;
        line(b, m, -h, -h, -h, h, -h, -h, r, g, bl, a); line(b, m, h, -h, -h, h, -h, h, r, g, bl, a);
        line(b, m, h, -h, h, -h, -h, h, r, g, bl, a); line(b, m, -h, -h, h, -h, -h, -h, r, g, bl, a);
        line(b, m, -h, h, -h, h, h, -h, r, g, bl, a); line(b, m, h, h, -h, h, h, h, r, g, bl, a);
        line(b, m, h, h, h, -h, h, h, r, g, bl, a); line(b, m, -h, h, h, -h, h, -h, r, g, bl, a);
        line(b, m, -h, -h, -h, -h, h, -h, r, g, bl, a); line(b, m, h, -h, -h, h, h, -h, r, g, bl, a);
        line(b, m, h, -h, h, h, h, h, r, g, bl, a); line(b, m, -h, -h, h, -h, h, h, r, g, bl, a);
    }

    private static void line(VertexConsumer b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, int r, int g, int bl, int a) {
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a);
    }

    private static void drawGlow(VertexConsumer buf, Matrix4f m, int r, int g, int b, int alpha, float s) {
        if (alpha <= 0) return;
        buf.addVertex(m, -s, -s, 0).setUv(0, 1).setColor(r, g, b, alpha);
        buf.addVertex(m, s, -s, 0).setUv(1, 1).setColor(r, g, b, alpha);
        buf.addVertex(m, s, s, 0).setUv(1, 0).setColor(r, g, b, alpha);
        buf.addVertex(m, -s, s, 0).setUv(0, 0).setColor(r, g, b, alpha);
    }

    private class Cube {
        final Vec3 spawnPos;
        final long spawnTime = System.currentTimeMillis();
        float cachedAlpha;
        int jumpTicks = 0;
        int prevJumpTicks = 0;
        int jumpTicksMax = 0;
        int jumpYaw = 0;
        double jumpHeight = 0;
        boolean outOfRange = false;
        long outOfRangeStart = 0L;
        final Matrix4f cubeMatrix = new Matrix4f();
        final Matrix4f glowMatrix = new Matrix4f();

        Cube(Vec3 spawnPos) {
            this.spawnPos = spawnPos;
        }

        void updateLogic() {
            prevJumpTicks = jumpTicks;
            if (jumpTicks > 0) jumpTicks--;

            if (mc.player != null && mc.player.position().distanceTo(spawnPos) > MAX_OWNER_DIST) {
                if (!outOfRange) {
                    outOfRange = true;
                    outOfRangeStart = System.currentTimeMillis();
                }
            }
        }

        void tryStartJump() {
            if (jumpTicks <= 0) {
                jumpTicksMax = jumpTicks = (int) (14.0f * (0.5f + 0.5f * random.nextFloat()));
                jumpHeight = (2 + random.nextInt(11)) / 16.0;
                jumpYaw = JUMP_YAWS[random.nextInt(JUMP_YAWS.length)];
            }
        }

        float getTimePc() {
            return Mth.clamp((float) (System.currentTimeMillis() - spawnTime) / LIFETIME_MS, 0f, 1f);
        }

        float getRangeFade() {
            if (!outOfRange) return 1f;
            return Mth.clamp(1f - (float) (System.currentTimeMillis() - outOfRangeStart) / RANGE_FADE_MS, 0f, 1f);
        }

        float getAlpha() {
            float t = getTimePc();
            float a = t < 0.1f ? t / 0.1f : t > 0.8f ? 1f - (t - 0.8f) / 0.2f : 1f;
            return Mth.clamp(a, 0f, 1f) * getRangeFade();
        }

        double getJumpYOffset(float pt) {
            if (jumpTicksMax <= 0) return 0.0;
            float t = Mth.lerp(pt, (float) prevJumpTicks, (float) jumpTicks) / (float) jumpTicksMax;
            if (t > 0.5f) t = 1.0f - t;
            return t * 2.0 * jumpHeight;
        }

        boolean isDead() {
            return getTimePc() >= 1f || (outOfRange && getRangeFade() <= 0.01f);
        }
    }

    private static final ResourceLocation GLOW_TEX_BIG = ResourceLocation.fromNamespaceAndPath("enough", "textures/visuals/particles_1.png");
    private static final ResourceLocation GLOW_TEX_SMALL = ResourceLocation.fromNamespaceAndPath("enough", "textures/visuals/particles_2.png");

    private static final RenderType FILL_LAYER = RenderType.create(
            "jump_cube_fill",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1 << 13,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType LINE_LAYER = RenderType.create(
            "jump_cube_lines",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.DEBUG_LINES,
            1 << 12,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType GLOW_LAYER_BIG = RenderType.create(
            "jump_cube_glow_big",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS,
            1 << 12,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setTextureState(new RenderStateShard.TextureStateShard(GLOW_TEX_BIG, TriState.FALSE, false))
                    .setShaderState(RenderStateShard.POSITION_TEXTURE_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType GLOW_LAYER_SMALL = RenderType.create(
            "jump_cube_glow_small",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS,
            1 << 12,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setTextureState(new RenderStateShard.TextureStateShard(GLOW_TEX_SMALL, TriState.FALSE, false))
                    .setShaderState(RenderStateShard.POSITION_TEXTURE_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );
}
