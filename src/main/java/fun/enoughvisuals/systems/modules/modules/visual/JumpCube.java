package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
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

    public static void renderInWorld(LevelSubmitContext context) {
        JumpCube module = active();
        if (module == null || mc.player == null || mc.level == null || context == null) return;
        if (module.cubes.isEmpty() || mc.gameRenderer == null) return;

        PoseStack pose = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        if (pose == null || collector == null) return;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        float size = module.size.get().floatValue();
        int base = module.tintColor.get();
        int cr = (base >> 16) & 0xFF;
        int cg = (base >> 8) & 0xFF;
        int cb = base & 0xFF;

        module.visible.clear();
        for (Cube cube : module.cubes) {
            if (cube.isDead()) continue;
            float alpha = cube.getAlpha();
            if (alpha < 0.01f) continue;

            double wx = cube.spawnPos.x - cam.x;
            double wy = cube.spawnPos.y + cube.getJumpYOffset(pt) - cam.y;
            double wz = cube.spawnPos.z - cam.z;

            pose.pushPose();
            pose.translate(wx, wy, wz);
            if (cube.jumpTicksMax > 0) {
                float tLerped = Mth.lerp(pt, (float) cube.prevJumpTicks, (float) cube.jumpTicks);
                float phase = 1.0f - tLerped / (float) cube.jumpTicksMax;
                pose.mulPose(Axis.YP.rotationDegrees(cube.jumpYaw));
                pose.mulPose(Axis.XP.rotationDegrees(90.0f * phase));
            }
            pose.scale(alpha, alpha, alpha);
            cube.cubeMatrix.set(pose.last().pose());
            pose.popPose();

            pose.pushPose();
            pose.translate(wx, wy, wz);
            pose.mulPose(mc.gameRenderer.getMainCamera().rotation());
            pose.scale(alpha, alpha, alpha);
            cube.glowMatrix.set(pose.last().pose());
            pose.popPose();

            cube.cachedAlpha = alpha;
            module.visible.add(cube);
        }
        if (module.visible.isEmpty()) return;

        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (renderPose, buffer) -> {
            for (Cube cube : module.visible) {
                int alpha = (int) (cube.cachedAlpha * 0.2f * 255);
                if (alpha > 0) drawCubeFill(buffer, cube.cubeMatrix, size, cr, cg, cb, alpha);
            }
        });

        collector.submitCustomGeometry(pose, RenderTypes.linesTranslucentNoDepthWrite(), (renderPose, buffer) -> {
            for (Cube cube : module.visible) {
                int alpha = (int) (cube.cachedAlpha * 255);
                if (alpha > 0) drawCubeEdges(buffer, cube.cubeMatrix, size, cr, cg, cb, alpha);
            }
        });

        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(GLOW_TEX_BIG), (renderPose, buffer) -> {
            for (Cube cube : module.visible) {
                drawGlow(buffer, cube.glowMatrix, cr, cg, cb,
                        (int) (35 * cube.cachedAlpha), size * 5.5f);
            }
        });

        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(GLOW_TEX_SMALL), (renderPose, buffer) -> {
            for (Cube cube : module.visible) {
                drawGlow(buffer, cube.glowMatrix, cr, cg, cb,
                        (int) (40 * cube.cachedAlpha), size * 1.8f);
            }
        });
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
        b.addVertex(m, x1, y1, z1).setColor(r, g, bl, a).setNormal(0.0f, 1.0f, 0.0f).setLineWidth(1.5f);
        b.addVertex(m, x2, y2, z2).setColor(r, g, bl, a).setNormal(0.0f, 1.0f, 0.0f).setLineWidth(1.5f);
    }

    private static void drawGlow(VertexConsumer buf, Matrix4f m, int r, int g, int b, int alpha, float s) {
        if (alpha <= 0) return;
        buf.addVertex(m, -s, -s, 0).setUv(0, 1).setColor(r, g, b, alpha).setUv1(0, 0).setUv2(0xF000, 0xF000).setNormal(0.0f, 0.0f, 1.0f);
        buf.addVertex(m, s, -s, 0).setUv(1, 1).setColor(r, g, b, alpha).setUv1(0, 0).setUv2(0xF000, 0xF000).setNormal(0.0f, 0.0f, 1.0f);
        buf.addVertex(m, s, s, 0).setUv(1, 0).setColor(r, g, b, alpha).setUv1(0, 0).setUv2(0xF000, 0xF000).setNormal(0.0f, 0.0f, 1.0f);
        buf.addVertex(m, -s, s, 0).setUv(0, 0).setColor(r, g, b, alpha).setUv1(0, 0).setUv2(0xF000, 0xF000).setNormal(0.0f, 0.0f, 1.0f);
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

    private static final Identifier GLOW_TEX_BIG =
            Identifier.fromNamespaceAndPath("enough", "textures/visuals/particles_1.png");
    private static final Identifier GLOW_TEX_SMALL =
            Identifier.fromNamespaceAndPath("enough", "textures/visuals/particles_2.png");
}
