package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

@Register(name = "Svetoch", id = "svetoch", description = "Летающие светящиеся кубы с физикой", category = Category.VISUAL)
public class Svetoch extends Module {

    private static Svetoch INSTANCE;

    public final ColorSetting tintColor = add(new ColorSetting("Цвет", "color", "Цвет кубиков", 0xFF00FFFF));
    public final SliderSetting count = add(new SliderSetting("Кол кубиков", "count", "Максимальное количество кубиков в мире", 100, 50, 300, 1));
    public final SliderSetting cubeSize = add(new SliderSetting("Размер куба", "size", "Размер летающих кубиков", 0.26, 0.1, 0.6, 0.02));

    private static final long LIFETIME = 1500L;
    private static final double CULL_DIST_SQ = 96 * 96;

    private static final float[][] CORNERS = {
            {-1, -1, -1}, {1, -1, -1}, {1, -1, 1}, {-1, -1, 1},
            {-1, 1, -1}, {1, 1, -1}, {1, 1, 1}, {-1, 1, 1}
    };
    private static final int[][] FACES = {
            {0, 1, 2, 3}, {4, 5, 6, 7},
            {0, 1, 5, 4}, {2, 3, 7, 6},
            {1, 2, 6, 5}, {3, 0, 4, 7}
    };
    private static final int[][] EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private final List<Particle> particles = new ArrayList<>();
    private final List<Particle> visible = new ArrayList<>();
    private final Random random = new Random();
    private long lastFrameTime = System.nanoTime();

    public Svetoch() {
        INSTANCE = this;
    }

    public static Svetoch active() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null;
    }

    public int getColor() {
        return tintColor.get();
    }

    @Override
    protected void onDisable() {
        particles.clear();
    }

    public void onTick() {
        if (mc.player == null || mc.level == null) return;

        int max = count.get().intValue();
        int r = 24;
        for (int i = 0; i < 3 && particles.size() < max; i++) {
            double rx = (random.nextDouble() * 2 - 1) * r;
            double rz = (random.nextDouble() * 2 - 1) * r;
            Vec3 additional = mc.player.position().add(rx, 0, rz);

            BlockPos topPos = mc.level.getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING,
                    BlockPos.containing(additional)
            );

            double x = topPos.getX() + (random.nextDouble() * 2 - 1) * 3;
            double z = topPos.getZ() + (random.nextDouble() * 2 - 1) * 3;
            double y = mc.player.getY() + mc.player.getBbHeight() + random.nextDouble() * r;

            Vec3 spawnPos = new Vec3(x, y, z);
            while (!mc.level.isEmptyBlock(BlockPos.containing(spawnPos)) && spawnPos.y < mc.level.getMaxY()) {
                spawnPos = spawnPos.add(0, 1, 0);
            }

            Vec3 velocity = new Vec3(
                    mc.player.getDeltaMovement().x + (random.nextDouble() * 2 - 1) * 0.6,
                    -0.01 + random.nextDouble() * 0.45,
                    mc.player.getDeltaMovement().z + (random.nextDouble() * 2 - 1) * 0.6
            );

            particles.add(new Particle(spawnPos, velocity));
        }
    }

    public static void renderInWorld(LevelRenderContext context) {
        Svetoch module = active();
        if (module == null || mc.player == null || mc.level == null || context == null
                || module.particles.isEmpty()) return;

        PoseStack matrices = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        if (matrices == null || collector == null) return;

        long now = System.currentTimeMillis();
        long nanoNow = System.nanoTime();
        float ticks = (float) Math.min((nanoNow - module.lastFrameTime) / 1_000_000_000.0, 0.1) * 60F;
        module.lastFrameTime = nanoNow;

        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Matrix4f base = matrices.last().pose();
        Quaternionf camRotation = mc.gameRenderer.getMainCamera().rotation();

        float rotation = (now % 9000L) / 9000F * 360F;
        float rotXRad = (float) Math.toRadians(rotation * 0.5F);
        int baseColor = module.getColor();
        int cr = (baseColor >> 16) & 0xFF;
        int cg = (baseColor >> 8) & 0xFF;
        int cb = baseColor & 0xFF;
        float size = module.cubeSize.get().floatValue();

        module.visible.clear();
        Iterator<Particle> it = module.particles.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.update(now, ticks);
            if (p.shouldRemove()) {
                it.remove();
                continue;
            }
            if (p.alphaValue <= 0.01F) continue;

            double dx = p.x - cam.x;
            double dy = p.y - cam.y;
            double dz = p.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) continue;

            p.cubeMatrix.set(base)
                    .translate((float) dx, (float) dy, (float) dz)
                    .rotateY((float) Math.toRadians(rotation + p.phase))
                    .rotateX(rotXRad);
            p.glowMatrix.set(base)
                    .translate((float) dx, (float) dy, (float) dz)
                    .rotate(camRotation);
            module.visible.add(p);
        }
        if (module.visible.isEmpty()) return;

        collector.submitCustomGeometry(matrices, RenderTypes.debugQuads(), (pose, buffer) -> {
            for (Particle p : module.visible) {
                int faceAlpha = (int) (p.alphaValue * 0.2F * 255);
                if (faceAlpha <= 0) continue;
                for (int[] face : FACES) {
                    for (int idx : face) {
                        float[] corner = CORNERS[idx];
                        buffer.addVertex(p.cubeMatrix, corner[0] * size, corner[1] * size, corner[2] * size)
                                .setColor(cr, cg, cb, faceAlpha);
                    }
                }
            }
        });

        collector.submitCustomGeometry(matrices, RenderTypes.linesTranslucentNoDepthWrite(), (pose, buffer) -> {
            for (Particle p : module.visible) {
                int edgeAlpha = (int) (p.alphaValue * 255);
                if (edgeAlpha <= 0) continue;
                for (int[] edge : EDGES) {
                    float[] a = CORNERS[edge[0]];
                    float[] b = CORNERS[edge[1]];
                    buffer.addVertex(p.cubeMatrix, a[0] * size, a[1] * size, a[2] * size)
                            .setColor(cr, cg, cb, edgeAlpha);
                    buffer.addVertex(p.cubeMatrix, b[0] * size, b[1] * size, b[2] * size)
                            .setColor(cr, cg, cb, edgeAlpha);
                }
            }
        });

        collector.submitCustomGeometry(matrices, RenderTypes.entityTranslucent(GLOW_TEXTURE_BIG), (pose, buffer) -> {
            for (Particle p : module.visible) {
                drawGlow(buffer, p.glowMatrix, cr, cg, cb, (int) (80 * p.alphaValue), size * 6);
            }
        });
    }

    private static void drawGlow(VertexConsumer buf, Matrix4f m, int r, int g, int b, int alpha, float s) {
        if (alpha <= 0) return;
        buf.addVertex(m, -s, -s, 0).setUv(0, 1).setColor(r, g, b, alpha);
        buf.addVertex(m, s, -s, 0).setUv(1, 1).setColor(r, g, b, alpha);
        buf.addVertex(m, s, s, 0).setUv(1, 0).setColor(r, g, b, alpha);
        buf.addVertex(m, -s, s, 0).setUv(0, 0).setColor(r, g, b, alpha);
    }

    private static class Particle {
        private static final double BASE_VELOCITY = 0.05;
        private static final double BOUNCINESS = 0.85;
        private static final double GRAVITY = 0.0001;

        double x, y, z, mX, mY, mZ;
        final long start;
        final float phase;
        float alphaValue = 0f;
        final Matrix4f cubeMatrix = new Matrix4f();
        final Matrix4f glowMatrix = new Matrix4f();

        Particle(Vec3 pos, Vec3 velocity) {
            this.start = System.currentTimeMillis();
            this.phase = (float) (Math.random() * 100.0);
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
            this.mX = velocity.x * BASE_VELOCITY;
            this.mY = velocity.y * BASE_VELOCITY;
            this.mZ = velocity.z * BASE_VELOCITY;
        }

        void update(long now, float ticks) {
            double nextX = x + mX * ticks;
            double nextY = y + mY * ticks;
            double nextZ = z + mZ * ticks;

            if (Math.floor(nextX) == Math.floor(x)
                    && Math.floor(nextY) == Math.floor(y)
                    && Math.floor(nextZ) == Math.floor(z)) {
                if (isHit(nextX, nextY, nextZ)) {
                    mX = -mX * BOUNCINESS;
                    mY = -mY * BOUNCINESS;
                    mZ = -mZ * BOUNCINESS;
                } else {
                    x = nextX;
                    y = nextY;
                    z = nextZ;
                }
            } else {
                if (isHit(nextX, y, z)) mX = -mX * BOUNCINESS;
                else x = nextX;
                if (isHit(x, nextY, z)) mY = -mY * BOUNCINESS;
                else y = nextY;
                if (isHit(x, y, nextZ)) mZ = -mZ * BOUNCINESS;
                else z = nextZ;
            }

            mY -= GRAVITY * ticks;

            long elapsed = now - start;
            float fadeIn = Math.min(1.0f, elapsed / 500.0f);
            float fadeOut = elapsed > LIFETIME ? Math.max(0.0f, 1.0f - (elapsed - LIFETIME) / 2000.0f) : 1.0f;
            alphaValue = fadeIn * fadeOut;
        }

        boolean shouldRemove() {
            return (System.currentTimeMillis() - start > LIFETIME + 2000L) || alphaValue <= 0.005F;
        }

        private static boolean isHit(double px, double py, double pz) {
            BlockPos pos = BlockPos.containing(px, py, pz);
            return mc.level.getBlockState(pos).isCollisionShapeFullBlock(mc.level, pos);
        }
    }

    private static final Identifier GLOW_TEXTURE_BIG = Identifier.fromNamespaceAndPath("enough", "textures/particles/glow.png");

    private static final RenderType FILL_LAYER = RenderType.create(
            "svetoch_fill",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1 << 13,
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

    private static final RenderType LINE_LAYER = RenderType.create(
            "svetoch_lines",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.DEBUG_LINES,
            1 << 13,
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

    private static final RenderType GLOW_LAYER_BIG = RenderType.create(
            "svetoch_glow_big",
            DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS,
            1 << 12,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setTextureState(new RenderStateShard.TextureStateShard(GLOW_TEXTURE_BIG, TriState.FALSE, false))
                    .setShaderState(RenderStateShard.POSITION_TEXTURE_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );
}
