package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

import java.util.Locale;

@Register(name = "Block Overlay", id = "block_overlay", description = "Оверлей на блок под прицелом", category = Category.VISUAL)
public class BlockOverlay extends Module {
    private static final float OFFSET = 0.01f;
    private static final float SHADER_SCALE = 3.15f;
    private static final float ANIMATION_RATE = 15.5f;

    private static final Identifier COSMOS = Identifier.fromNamespaceAndPath("enough", "textures/sky/custom_world/block_overlay_cosmos.png");
    private static final Identifier FOG_NEBULA = Identifier.fromNamespaceAndPath("enough", "textures/sky/custom_world/block_overlay_fog_nebula.png");
    private static BlockOverlay INSTANCE;

    private BlockPos targetPos;
    private double renderX;
    private double renderY;
    private double renderZ;
    private float visibility;
    private float visualScale = 0.9f;
    private long lastAnimationNs;
    private boolean shapeReady;
    private double shapeMinX;
    private double shapeMinY;
    private double shapeMinZ;
    private double shapeMaxX = 1.0;
    private double shapeMaxY = 1.0;
    private double shapeMaxZ = 1.0;

    public final ModeSetting mode = add(new ModeSetting(
            "Режим",
            "mode",
            "Обычная цветная заливка или шейдерная текстура",
            "Шейдерный",
            "Шейдерный",
            "Обычный"
    ));
    public final ModeSetting texture = add(new ModeSetting(
            "Текстура",
            "texture",
            "Текстура шейдерной заливки",
            "Cosmos",
            "Cosmos",
            "Fog Nebula",
            "Web",
            "Plasma",
            "Aurora",
            "Stars",
            "Snow",
            "Glow",
            "Caustic",
            "Clouds"
    ));
    public final ColorSetting shaderColor = add(new ColorSetting("Цвет шейдера", "shader_color", "Цвет шейдерного слоя", 0xFFFFFFFF));
    public final SliderSetting shaderAlpha = add(new SliderSetting("Прозрачность", "shader_alpha", "Сила шейдерной заливки", 0.6, 0.05, 1.0, 0.05));
    public final SliderSetting speed = add(new SliderSetting("Скорость", "speed", "Скорость движения текстуры", 0.3, 0.0, 2.0, 0.05));
    public final ColorSetting normalFill = add(new ColorSetting("Заливка", "normal_fill", "Цвет обычной заливки", 0x553B8CFF));
    public final ColorSetting normalOutline = add(new ColorSetting("Обводка", "normal_outline", "Цвет обычной обводки", 0xFFE8D8FF));
    public final SliderSetting normalWidth = add(new SliderSetting("Толщина", "normal_width", "Толщина обычной обводки", 1.5, 1.0, 5.0, 0.1));
    public final BooleanSetting smooth = add(new BooleanSetting("Плавность", "smooth", "Плавная анимация движения и масштаба", true));
    public final BooleanSetting throughWalls = add(new BooleanSetting("Через стены", "through_walls", "Рисовать сквозь стены", false));

    public BlockOverlay() {
        INSTANCE = this;
        texture.visibleWhen(this::isShaderMode);
        shaderColor.visibleWhen(this::isShaderMode);
        shaderAlpha.visibleWhen(this::isShaderMode);
        speed.visibleWhen(this::isShaderMode);
        normalFill.visibleWhen(this::isNormalMode);
        normalOutline.visibleWhen(this::isNormalMode);
        normalWidth.visibleWhen(this::isNormalMode);
    }

    public static void renderInWorld(LevelRenderContext context) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || mc.player == null || mc.level == null
                || mc.gameRenderer == null || context == null) return;
        if (context.poseStack() == null || context.submitNodeCollector() == null) return;
        INSTANCE.render(context);
    }

    private void render(LevelRenderContext context) {
        updateTarget(mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null);
        tickAnimation();
        if (targetPos == null && visibility <= 0.01f) return;

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        BlockPos renderPos = targetPos != null ? targetPos : lastVisiblePos;
        if (renderPos != null) {
            renderBlock(context.poseStack(), context.submitNodeCollector(), camera,
                    renderPos, renderX, renderY, renderZ, visibility);
        }
    }

    private BlockPos lastVisiblePos;

    private void updateTarget(BlockPos newTarget) {
        if (newTarget == null) {
            targetPos = null;
            return;
        }
        if (newTarget.equals(targetPos)) return;

        targetPos = newTarget.immutable();
        lastVisiblePos = targetPos;
        visualScale = Math.min(visualScale, 0.98f);
        if (visibility <= 0.01f) {
            renderX = targetPos.getX();
            renderY = targetPos.getY();
            renderZ = targetPos.getZ();
            shapeReady = false;
        }
    }

    private void tickAnimation() {
        long now = System.nanoTime();
        float seconds = lastAnimationNs == 0L ? 1.0f / 60.0f : (now - lastAnimationNs) / 1_000_000_000.0f;
        lastAnimationNs = now;
        seconds = Math.max(0.0f, Math.min(0.1f, seconds));
        float follow = 1.0f - (float) Math.exp(-ANIMATION_RATE * seconds);

        if (!smooth.get()) {
            if (targetPos == null) {
                visibility = 0f;
                return;
            }
            visibility = 1f;
            visualScale = 1f;
            renderX = targetPos.getX();
            renderY = targetPos.getY();
            renderZ = targetPos.getZ();
            updateShapeBounds(1f);
            return;
        }

        if (targetPos == null) {
            visibility *= 1.0f - follow;
            return;
        }
        visibility += (1.0f - visibility) * follow;
        visualScale += (1.0f - visualScale) * follow;
        renderX += (targetPos.getX() - renderX) * follow;
        renderY += (targetPos.getY() - renderY) * follow;
        renderZ += (targetPos.getZ() - renderZ) * follow;
        updateShapeBounds(follow);
    }

    private void updateShapeBounds(float follow) {
        if (targetPos == null || mc.level == null) return;

        BlockState state = mc.level.getBlockState(targetPos);
        if (state.isAir()) return;

        VoxelShape shape = state.getShape(mc.level, targetPos, CollisionContext.of(mc.player));
        if (shape.isEmpty()) return;

        AABB bounds = shape.bounds();
        if (!shapeReady || visibility <= 0.01f) {
            setShapeBounds(bounds);
            shapeReady = true;
            return;
        }

        shapeMinX += (bounds.minX - shapeMinX) * follow;
        shapeMinY += (bounds.minY - shapeMinY) * follow;
        shapeMinZ += (bounds.minZ - shapeMinZ) * follow;
        shapeMaxX += (bounds.maxX - shapeMaxX) * follow;
        shapeMaxY += (bounds.maxY - shapeMaxY) * follow;
        shapeMaxZ += (bounds.maxZ - shapeMaxZ) * follow;
    }

    private void setShapeBounds(AABB bounds) {
        shapeMinX = bounds.minX;
        shapeMinY = bounds.minY;
        shapeMinZ = bounds.minZ;
        shapeMaxX = bounds.maxX;
        shapeMaxY = bounds.maxY;
        shapeMaxZ = bounds.maxZ;
    }

    private void renderBlock(Matrix4f matrix, Vec3 camera, BlockPos pos, double smoothX, double smoothY, double smoothZ, float progress) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;

        VoxelShape shape = state.getShape(mc.level, pos, CollisionContext.of(mc.player));
        if (shape.isEmpty()) return;

        double dx = smoothX - camera.x;
        double dy = smoothY - camera.y;
        double dz = smoothZ - camera.z;

        VoxelShape renderShape = animatedShape(shape);

        if (isNormalMode()) {
            renderNormal(matrix, dx, dy, dz, renderShape, progress, visualScale);
        } else {
            renderShader(matrix, dx, dy, dz, renderShape, progress, visualScale);
        }
    }

    private VoxelShape animatedShape(VoxelShape fallback) {
        if (!shapeReady) return fallback;

        double minX = Math.min(shapeMinX, shapeMaxX);
        double minY = Math.min(shapeMinY, shapeMaxY);
        double minZ = Math.min(shapeMinZ, shapeMaxZ);
        double maxX = Math.max(shapeMinX, shapeMaxX);
        double maxY = Math.max(shapeMinY, shapeMaxY);
        double maxZ = Math.max(shapeMinZ, shapeMaxZ);

        if (maxX - minX < 0.001 || maxY - minY < 0.001 || maxZ - minZ < 0.001) {
            return fallback;
        }
        return Shapes.box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private void renderBlock(PoseStack poseStack, SubmitNodeCollector collector, Vec3 camera,
                             BlockPos pos, double smoothX, double smoothY, double smoothZ,
                             float progress) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;

        VoxelShape shape = state.getShape(mc.level, pos, CollisionContext.of(mc.player));
        if (shape.isEmpty()) return;

        double dx = smoothX - camera.x;
        double dy = smoothY - camera.y;
        double dz = smoothZ - camera.z;
        VoxelShape renderShape = animatedShape(shape);
        float scale = visualScale;

        if (isNormalMode()) {
            float[] fillColor = rgba(normalFill.get(), progress);
            collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) ->
                    renderShape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
                        float x1 = (float) (dx + scaleCoord(minX, scale)) - OFFSET;
                        float y1 = (float) (dy + scaleCoord(minY, scale)) - OFFSET;
                        float z1 = (float) (dz + scaleCoord(minZ, scale)) - OFFSET;
                        float x2 = (float) (dx + scaleCoord(maxX, scale)) + OFFSET;
                        float y2 = (float) (dy + scaleCoord(maxY, scale)) + OFFSET;
                        float z2 = (float) (dz + scaleCoord(maxZ, scale)) + OFFSET;
                        colorBox(buffer, pose.pose(), x1, y1, z1, x2, y2, z2, fillColor);
                    }));
            drawNormalOutline(poseStack, collector, dx, dy, dz, renderShape, progress, scale);
        } else {
            float scroll = (System.currentTimeMillis() % 1_000_000L) / 1000f * speed.get().floatValue();
            float[] color = rgba(shaderColor.get(), shaderAlpha.get().floatValue() * progress);
            Identifier selectedTexture = textureId();
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(selectedTexture), (pose, buffer) ->
                    renderShape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
                        float x1 = (float) (dx + scaleCoord(minX, scale)) - OFFSET;
                        float y1 = (float) (dy + scaleCoord(minY, scale)) - OFFSET;
                        float z1 = (float) (dz + scaleCoord(minZ, scale)) - OFFSET;
                        float x2 = (float) (dx + scaleCoord(maxX, scale)) + OFFSET;
                        float y2 = (float) (dy + scaleCoord(maxY, scale)) + OFFSET;
                        float z2 = (float) (dz + scaleCoord(maxZ, scale)) + OFFSET;
                        texturedBox(buffer, pose.pose(), x1, y1, z1, x2, y2, z2,
                                (float) minX, (float) minY, (float) minZ,
                                (float) maxX, (float) maxY, (float) maxZ, scroll, color);
                    }));
            drawShaderOutline(poseStack, collector, dx, dy, dz, renderShape, progress, scale);
        }
    }

    private Identifier textureId() {
        if (texture.is("Fog Nebula")) return FOG_NEBULA;
        return COSMOS;
    }

    private boolean isProceduralTexture() {
        return effectModeIndex() != 0;
    }

    private int effectModeIndex() {
        return switch (texture.get().toLowerCase(Locale.ROOT)) {
            case "web" -> 2;
            case "plasma" -> 3;
            case "aurora" -> 4;
            case "stars" -> 5;
            case "snow" -> 6;
            case "glow" -> 7;
            case "caustic" -> 8;
            case "clouds" -> 9;
            default -> 0;
        };
    }

    private void drawShaderOutline(PoseStack poseStack, SubmitNodeCollector collector,
                                   double dx, double dy, double dz, VoxelShape shape,
                                   float progress, float scale) {
        float alpha = 0.82f * progress;
        collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(), (pose, buffer) ->
                shape.forAllEdges((x1, y1, z1, x2, y2, z2) ->
                        line(buffer, pose.pose(), dx, dy, dz, x1, y1, z1, x2, y2, z2,
                                scale, 0.86f, 0.78f, 1.0f, alpha, 1.35f)));
    }

    private void drawNormalOutline(PoseStack poseStack, SubmitNodeCollector collector,
                                   double dx, double dy, double dz, VoxelShape shape,
                                   float progress, float scale) {
        float[] color = rgba(normalOutline.get(), progress);
        float width = normalWidth.get().floatValue();
        collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(), (pose, buffer) ->
                shape.forAllEdges((x1, y1, z1, x2, y2, z2) ->
                        line(buffer, pose.pose(), dx, dy, dz, x1, y1, z1, x2, y2, z2,
                                scale, color[0], color[1], color[2], color[3], width)));
    }

    private void line(VertexConsumer buffer, Matrix4f matrix, double dx, double dy, double dz,
                      double x1, double y1, double z1, double x2, double y2, double z2,
                      float scale, float r, float g, float b, float a, float width) {
        buffer.addVertex(matrix, (float) (dx + scaleCoord(x1, scale)),
                        (float) (dy + scaleCoord(y1, scale)), (float) (dz + scaleCoord(z1, scale)))
                .setColor(r, g, b, a).setNormal(0.0f, 1.0f, 0.0f).setLineWidth(width);
        buffer.addVertex(matrix, (float) (dx + scaleCoord(x2, scale)),
                        (float) (dy + scaleCoord(y2, scale)), (float) (dz + scaleCoord(z2, scale)))
                .setColor(r, g, b, a).setNormal(0.0f, 1.0f, 0.0f).setLineWidth(width);
    }

    private static double scaleCoord(double value, float scale) {
        return 0.5 + (value - 0.5) * scale;
    }

    private void texturedBox(VertexConsumer buffer, Matrix4f matrix,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float ux1, float uy1, float uz1,
                             float ux2, float uy2, float uz2,
                             float scroll, float[] color) {
        texturedQuad(buffer, matrix, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1,
                ux1, uz1, ux2, uz2, scroll, color);
        texturedQuad(buffer, matrix, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2,
                ux1, uz1, ux2, uz2, scroll, color);
        texturedQuad(buffer, matrix, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1,
                ux1, uy1, ux2, uy2, scroll, color);
        texturedQuad(buffer, matrix, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2,
                ux1, uy1, ux2, uy2, scroll, color);
        texturedQuad(buffer, matrix, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1,
                uz1, uy1, uz2, uy2, scroll, color);
        texturedQuad(buffer, matrix, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2,
                uz1, uy1, uz2, uy2, scroll, color);
    }

    private void texturedQuad(VertexConsumer buffer, Matrix4f matrix,
                              float ax, float ay, float az,
                              float bx, float by, float bz,
                              float cx, float cy, float cz,
                              float dx, float dy, float dz,
                              float u1, float v1, float u2, float v2,
                              float scroll, float[] color) {
        texturedVertex(buffer, matrix, ax, ay, az, u1 / SHADER_SCALE + scroll * 0.07f, v1 / SHADER_SCALE - scroll * 0.04f, color);
        texturedVertex(buffer, matrix, bx, by, bz, u1 / SHADER_SCALE + scroll * 0.07f, v2 / SHADER_SCALE - scroll * 0.04f, color);
        texturedVertex(buffer, matrix, cx, cy, cz, u2 / SHADER_SCALE + scroll * 0.07f, v2 / SHADER_SCALE - scroll * 0.04f, color);
        texturedVertex(buffer, matrix, dx, dy, dz, u2 / SHADER_SCALE + scroll * 0.07f, v1 / SHADER_SCALE - scroll * 0.04f, color);
    }

    private void texturedVertex(VertexConsumer buffer, Matrix4f matrix,
                                float x, float y, float z, float u, float v, float[] color) {
        buffer.addVertex(matrix, x, y, z).setUv(u, v)
                .setColor(color[0], color[1], color[2], color[3])
                .setUv1(0, 0).setUv2(0xF000, 0xF000).setNormal(0.0f, 1.0f, 0.0f);
    }

    private void colorBox(VertexConsumer buffer, Matrix4f matrix,
                          float x1, float y1, float z1, float x2, float y2, float z2, float[] color) {
        colorQuad(buffer, matrix, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1, color);
        colorQuad(buffer, matrix, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, color);
        colorQuad(buffer, matrix, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, color);
        colorQuad(buffer, matrix, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, color);
        colorQuad(buffer, matrix, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, color);
        colorQuad(buffer, matrix, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, color);
    }

    private void colorQuad(VertexConsumer buffer, Matrix4f matrix,
                           float ax, float ay, float az,
                           float bx, float by, float bz,
                           float cx, float cy, float cz,
                           float dx, float dy, float dz,
                           float[] color) {
        buffer.addVertex(matrix, ax, ay, az).setColor(color[0], color[1], color[2], color[3]);
        buffer.addVertex(matrix, bx, by, bz).setColor(color[0], color[1], color[2], color[3]);
        buffer.addVertex(matrix, cx, cy, cz).setColor(color[0], color[1], color[2], color[3]);
        buffer.addVertex(matrix, dx, dy, dz).setColor(color[0], color[1], color[2], color[3]);
    }

    private float[] rgba(int argb, float alphaMultiplier) {
        return new float[]{
                ((argb >> 16) & 0xFF) / 255f,
                ((argb >> 8) & 0xFF) / 255f,
                (argb & 0xFF) / 255f,
                ((argb >> 24) & 0xFF) / 255f * alphaMultiplier
        };
    }

    private boolean isShaderMode() {
        return mode.is("Шейдерный");
    }

    private boolean isNormalMode() {
        return mode.is("Обычный");
    }

    @Override
    protected void onDisable() {
        targetPos = null;
        lastVisiblePos = null;
        visibility = 0.0f;
        visualScale = 0.9f;
        lastAnimationNs = 0L;
    }
}
