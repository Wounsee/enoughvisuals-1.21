package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.render.RenderUtil;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Register(name = "Jump Effect", id = "jump_effect", description = "Wave over blocks when you jump", category = Category.VISUAL)
public class JumpEffect extends Module {

    private static final float SHAPE_OFFSET = 0.003f;
    private static final float BAND_WIDTH = 2.5f;
    private static final int MAX_RENDERED_PER_FRAME = 6000;

    private static JumpEffect INSTANCE;
    private static boolean renderEventRegistered;

    public final SliderSetting radius = add(new SliderSetting("Radius", "radius", "Wave radius", 5.0, 5.0, 100.0, 1.0));
    public final SliderSetting speed = add(new SliderSetting("Speed", "speed", "Animation duration in ms", 800.0, 300.0, 2000.0, 10.0, "ms"));
    public final ColorSetting color1 = add(new ColorSetting("Color 1", "color_1", "First wave color", 0xFF64C8FF));
    public final ColorSetting color2 = add(new ColorSetting("Color 2", "color_2", "Second wave color", 0xFFFF64C8));

    private final List<WaveEffect> waveEffects = new ArrayList<>();

    public JumpEffect() {
        INSTANCE = this;
        if (!renderEventRegistered) {
            LevelRenderEvents.COLLECT_SUBMITS.register(context -> JumpEffect.renderInWorld(context));
            renderEventRegistered = true;
        }
    }

    public static void renderInWorld(LevelRenderContext context) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || context == null) return;
        if (mc.player == null || mc.level == null) return;
        INSTANCE.render(context);
    }

    public static void onLocalPlayerJump() {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return;
        if (mc.player == null || mc.level == null) return;

        BlockPos pos = mc.player.blockPosition().below().immutable();
        INSTANCE.waveEffects.add(INSTANCE.new WaveEffect(
                pos,
                System.currentTimeMillis(),
                INSTANCE.speed.get().longValue(),
                INSTANCE.radius.get()
        ));
    }

    @Override
    protected void onDisable() {
        waveEffects.clear();
    }

    @Override
    public void onTick() {
        if (!isInGame()) {
            waveEffects.clear();
            return;
        }
        waveEffects.removeIf(WaveEffect::isExpired);
    }

    private void render(LevelRenderContext context) {
        if (waveEffects.isEmpty()) return;

        PoseStack poseStack = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        if (poseStack == null || collector == null) return;

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        List<ColoredVertex> fillVertices = new ArrayList<>();
        List<ColoredVertex> lineVertices = new ArrayList<>();

        Iterator<WaveEffect> iterator = waveEffects.iterator();
        while (iterator.hasNext()) {
            WaveEffect wave = iterator.next();
            if (wave.isExpired()) {
                iterator.remove();
                continue;
            }
            wave.render(camera, fillVertices, lineVertices);
        }

        if (!fillVertices.isEmpty()) {
            collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vertexConsumer) ->
                    emitVertices(vertexConsumer, pose.pose(), fillVertices));
        }
        if (!lineVertices.isEmpty()) {
            collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(), (pose, vertexConsumer) ->
                    emitLineVertices(vertexConsumer, pose.pose(), lineVertices));
        }
    }

    private static void emitVertices(VertexConsumer consumer, org.joml.Matrix4f matrix,
                                     List<ColoredVertex> vertices) {
        for (ColoredVertex vertex : vertices) {
            consumer.addVertex(matrix, vertex.x, vertex.y, vertex.z)
                    .setColor(vertex.red, vertex.green, vertex.blue, vertex.alpha);
        }
    }

    private static void emitLineVertices(VertexConsumer consumer, org.joml.Matrix4f matrix,
                                         List<ColoredVertex> vertices) {
        for (ColoredVertex vertex : vertices) {
            consumer.addVertex(matrix, vertex.x, vertex.y, vertex.z)
                    .setColor(vertex.red, vertex.green, vertex.blue, vertex.alpha)
                    .setNormal(0.0f, 1.0f, 0.0f)
                    .setLineWidth(1.5f);
        }
    }

    private record ColoredVertex(float x, float y, float z,
                                 float red, float green, float blue, float alpha) {
    }

    private final class WaveEffect {
        private final BlockPos centerPos;
        private final long startTime;
        private final long durationMs;
        private final double maxRadius;
        private final int searchRadius;

        private WaveEffect(BlockPos centerPos, long startTime, long durationMs, double maxRadius) {
            this.centerPos = centerPos;
            this.startTime = startTime;
            this.durationMs = Math.max(1L, durationMs);
            this.maxRadius = maxRadius;
            this.searchRadius = (int) Math.ceil(maxRadius);
        }

        private boolean isExpired() {
            return System.currentTimeMillis() - startTime > durationMs;
        }

        private void render(Vec3 camera, List<ColoredVertex> fillVertices, List<ColoredVertex> lineVertices) {
            long elapsed = System.currentTimeMillis() - startTime;
            float progress = Math.min(1.0f, Math.max(0.0f, elapsed / (float) durationMs));
            float currentRadius = easeOutCubic(progress) * (float) maxRadius;
            float globalAlpha = progress < 0.15f
                    ? progress / 0.15f
                    : progress >= 0.75f ? 1.0f - easeInCubic((progress - 0.75f) / 0.25f) : 1.0f;

            int rendered = 0;
            for (int x = -searchRadius; x <= searchRadius && rendered < MAX_RENDERED_PER_FRAME; x++) {
                for (int z = -searchRadius; z <= searchRadius && rendered < MAX_RENDERED_PER_FRAME; z++) {
                    double distance = Math.sqrt(x * x + z * z);
                    if (distance > currentRadius + 0.5f || distance < currentRadius - BAND_WIDTH) continue;

                    BlockPos blockPos = centerPos.offset(x, 0, z);
                    BlockState state = mc.level.getBlockState(blockPos);
                    if (state.isAir()) continue;

                    VoxelShape shape = state.getShape(mc.level, blockPos, CollisionContext.of(mc.player));
                    if (shape.isEmpty()) continue;

                    float waveProgress = (float) (distance / Math.max(0.001, maxRadius));
                    float localAlpha = 1.0f - Math.abs((float) distance - currentRadius) / BAND_WIDTH;
                    localAlpha = Math.max(0.0f, Math.min(1.0f, localAlpha));
                    float pulse = (float) Math.sin(progress * Math.PI * 4.0 - waveProgress * 2.0f);
                    localAlpha *= 0.5f + ((pulse + 1.0f) * 0.5f) * 0.5f;
                    localAlpha *= globalAlpha;
                    if (localAlpha <= 0.02f) continue;

                    int gradientColor = RenderUtil.lerpColor(color1.get(), color2.get(), (float) (Math.sin((waveProgress - 0.5f) * Math.PI) * 0.5f + 0.5f));
                    drawWaveShape(camera, blockPos, shape, fillVertices, lineVertices,
                            RenderUtil.withAlphaInt(gradientColor, (int) (localAlpha * 110.0f)),
                            RenderUtil.withAlphaInt(gradientColor, (int) (localAlpha * 180.0f)));
                    rendered++;
                }
            }
        }

        private float easeOutCubic(float x) {
            return 1.0f - (float) Math.pow(1.0f - x, 3.0f);
        }

        private float easeInCubic(float x) {
            return x * x * x;
        }
    }

    private void drawWaveShape(Vec3 camera, BlockPos pos, VoxelShape shape,
                               List<ColoredVertex> fillVertices, List<ColoredVertex> lineVertices,
                               int fillColor, int outlineColor) {
        float[] fill = rgba(fillColor);
        float[] line = rgba(outlineColor);
        double dx = pos.getX() - camera.x;
        double dy = pos.getY() - camera.y;
        double dz = pos.getZ() - camera.z;

        shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
            float x1 = (float) (dx + minX) - SHAPE_OFFSET;
            float y1 = (float) (dy + minY) - SHAPE_OFFSET;
            float z1 = (float) (dz + minZ) - SHAPE_OFFSET;
            float x2 = (float) (dx + maxX) + SHAPE_OFFSET;
            float y2 = (float) (dy + maxY) + SHAPE_OFFSET;
            float z2 = (float) (dz + maxZ) + SHAPE_OFFSET;
            colorBox(fillVertices, x1, y1, z1, x2, y2, z2, fill);
        });
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) ->
                line(lineVertices, dx, dy, dz, x1, y1, z1, x2, y2, z2, line));
    }

    private void colorBox(List<ColoredVertex> buffer, float x1, float y1, float z1,
                          float x2, float y2, float z2, float[] color) {
        colorQuad(buffer, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1, color);
        colorQuad(buffer, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, color);
        colorQuad(buffer, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, color);
        colorQuad(buffer, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, color);
        colorQuad(buffer, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, color);
        colorQuad(buffer, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, color);
    }

    private void colorQuad(List<ColoredVertex> buffer,
                           float ax, float ay, float az, float bx, float by, float bz,
                           float cx, float cy, float cz, float dx, float dy, float dz,
                           float[] color) {
        buffer.add(new ColoredVertex(ax, ay, az, color[0], color[1], color[2], color[3]));
        buffer.add(new ColoredVertex(bx, by, bz, color[0], color[1], color[2], color[3]));
        buffer.add(new ColoredVertex(cx, cy, cz, color[0], color[1], color[2], color[3]));
        buffer.add(new ColoredVertex(dx, dy, dz, color[0], color[1], color[2], color[3]));
    }

    private void line(List<ColoredVertex> buffer, double dx, double dy, double dz,
                      double x1, double y1, double z1, double x2, double y2, double z2,
                      float[] color) {
        buffer.add(new ColoredVertex((float) (dx + x1), (float) (dy + y1), (float) (dz + z1),
                color[0], color[1], color[2], color[3]));
        buffer.add(new ColoredVertex((float) (dx + x2), (float) (dy + y2), (float) (dz + z2),
                color[0], color[1], color[2], color[3]));
    }

    private float[] rgba(int color) {
        return new float[]{
                ((color >> 16) & 0xFF) / 255f,
                ((color >> 8) & 0xFF) / 255f,
                (color & 0xFF) / 255f,
                ((color >> 24) & 0xFF) / 255f
        };
    }
}
