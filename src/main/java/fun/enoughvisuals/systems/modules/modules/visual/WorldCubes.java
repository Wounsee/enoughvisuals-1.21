package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

@Register(name = "World Cubes", id = "world_cubes", description = "Сетка по миру со свечением", category = Category.VISUAL)
public class WorldCubes extends Module {

    private static WorldCubes INSTANCE;

    public final ColorSetting tintColor = add(new ColorSetting("Цвет", "color", "Цвет сетки", 0xFF00FFFF));
    public final SliderSetting range = add(new SliderSetting("Радиус (ячейки)", "range", "Радиус сетки в ячейках", 4, 1, 30, 1));
    public final SliderSetting vRange = add(new SliderSetting("Высота (ячейки)", "v_range", "Высота сетки в ячейках", 2, 1, 20, 1));
    public final SliderSetting lineAlphaS = add(new SliderSetting("Прозрачность линий", "line_alpha", "Прозрачность линий сетки", 0.22, 0.04, 1.0, 0.02));
    public final BooleanSetting showGlow = add(new BooleanSetting("Свечение в углах", "show_glow", "Отображать мягкое свечение в узлах сетки", true));
    public final SliderSetting glowSize = add(new SliderSetting("Размер свечения", "glow_size", "Размер свечения в узлах", 0.08, 0.02, 1.0, 0.02));
    public final SliderSetting glowBright = add(new SliderSetting("Яркость свечения", "glow_bright", "Яркость свечения", 1.8, 0.5, 4.0, 0.1));

    private static final int CELL = 12;
    private static final long SHIFT_DURATION_MS = 250L;
    private static final Identifier GLOW_TEX_BIG =
            Identifier.fromNamespaceAndPath("enough", "textures/particles/glow.png");
    private static final Identifier GLOW_TEX_CIRCLE =
            Identifier.fromNamespaceAndPath("enough", "textures/particles/circle.png");

    private int currOx, currOy, currOz;
    private int prevOx, prevOy, prevOz;
    private boolean firstFrame = true;
    private long shiftStartTime = 0L;

    public WorldCubes() {
        INSTANCE = this;
        glowSize.visibleWhen(showGlow::get);
        glowBright.visibleWhen(showGlow::get);
    }

    public static WorldCubes active() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null;
    }

    public int getColor() {
        return tintColor.get();
    }

    @Override
    protected void onEnable() {
        firstFrame = true;
    }

    public static void renderInWorld(LevelRenderContext context) {
        WorldCubes module = active();
        if (module == null || mc.player == null || mc.level == null || context == null) return;

        PoseStack poseStack = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        if (poseStack == null || collector == null || mc.gameRenderer == null) return;

        int ox = snapDown(mc.player.getX());
        int oy = snapDown(mc.player.getY());
        int oz = snapDown(mc.player.getZ());

        long now = System.currentTimeMillis();
        if (module.firstFrame) {
            module.currOx = ox; module.currOy = oy; module.currOz = oz;
            module.prevOx = ox; module.prevOy = oy; module.prevOz = oz;
            module.shiftStartTime = now - SHIFT_DURATION_MS;
            module.firstFrame = false;
        } else if (ox != module.currOx || oy != module.currOy || oz != module.currOz) {
            module.prevOx = module.currOx; module.prevOy = module.currOy; module.prevOz = module.currOz;
            module.currOx = ox; module.currOy = oy; module.currOz = oz;
            module.shiftStartTime = now;
        }

        float progress = Mth.clamp((float) (now - module.shiftStartTime) / SHIFT_DURATION_MS, 0f, 1f);
        float t = 1f - (1f - progress) * (1f - progress);
        int col = module.getColor();
        int cr = (col >> 16) & 0xFF;
        int cg = (col >> 8) & 0xFF;
        int cb = col & 0xFF;
        float baseAlpha = module.lineAlphaS.get().floatValue() * 255f;
        int rI = module.range.get().intValue();
        int vI = module.vRange.get().intValue();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();

        List<LineVertex> lines = new ArrayList<>();
        if (t < 0.999f) {
            int oldA = (int) (baseAlpha * (1f - t));
            module.drawLines(lines, cam, module.prevOx, module.prevOy, module.prevOz, cr, cg, cb, oldA, rI, vI);
        }
        int newA = (int) (baseAlpha * t);
        module.drawLines(lines, cam, module.currOx, module.currOy, module.currOz, cr, cg, cb, newA, rI, vI);

        if (!lines.isEmpty()) {
            collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(),
                    (pose, buffer) -> emitLines(pose, buffer, lines));
        }

        if (module.showGlow.get()) {
            Camera camera = mc.gameRenderer.getMainCamera();
            float gs = module.glowSize.get().floatValue();
            float bright = module.glowBright.get().floatValue();
            List<GlowVertex> largeGlows = new ArrayList<>();
            List<GlowVertex> smallGlows = new ArrayList<>();

            int newGlowAlpha = Math.min(255, (int) (15 * t * bright));
            module.drawGlows(camera, cam, module.currOx, module.currOy, module.currOz,
                    cr, cg, cb, newGlowAlpha, gs * 2, rI, vI, largeGlows);
            newGlowAlpha = Math.min(255, (int) (255 * t * bright));
            module.drawGlows(camera, cam, module.currOx, module.currOy, module.currOz,
                    cr, cg, cb, newGlowAlpha, gs, rI, vI, smallGlows);

            if (!largeGlows.isEmpty()) {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(GLOW_TEX_BIG),
                        (pose, buffer) -> emitGlows(pose, buffer, largeGlows));
            }
            if (!smallGlows.isEmpty()) {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(GLOW_TEX_CIRCLE),
                        (pose, buffer) -> emitGlows(pose, buffer, smallGlows));
            }
        }
    }

    private void drawLines(List<LineVertex> out, Vec3 cam,
                           int ox, int oy, int oz, int cr, int cg, int cb, int alpha,
                           int rI, int vI) {
        if (alpha <= 0) return;
        int xMin = ox - rI * CELL, xMax = ox + rI * CELL;
        int zMin = oz - rI * CELL, zMax = oz + rI * CELL;
        int yMin = oy - (vI - 1) * CELL;
        int yMax = oy + vI * CELL;

        for (int x = xMin; x <= xMax; x += CELL) {
            for (int z = zMin; z <= zMax; z += CELL) {
                float rx = (float) (x - cam.x), rz = (float) (z - cam.z);
                out.add(new LineVertex(rx, (float) (yMin - cam.y), rz, cr, cg, cb, alpha));
                out.add(new LineVertex(rx, (float) (yMax - cam.y), rz, cr, cg, cb, alpha));
            }
        }
        for (int y = yMin; y <= yMax; y += CELL) {
            float ry = (float) (y - cam.y);
            for (int z = zMin; z <= zMax; z += CELL) {
                float rz = (float) (z - cam.z);
                out.add(new LineVertex((float) (xMin - cam.x), ry, rz, cr, cg, cb, alpha));
                out.add(new LineVertex((float) (xMax - cam.x), ry, rz, cr, cg, cb, alpha));
            }
        }
        for (int y = yMin; y <= yMax; y += CELL) {
            float ry = (float) (y - cam.y);
            for (int x = xMin; x <= xMax; x += CELL) {
                float rx = (float) (x - cam.x);
                out.add(new LineVertex(rx, ry, (float) (zMin - cam.z), cr, cg, cb, alpha));
                out.add(new LineVertex(rx, ry, (float) (zMax - cam.z), cr, cg, cb, alpha));
            }
        }
    }

    private void drawGlows(Camera camera, Vec3 cam, int ox, int oy, int oz,
                           int cr, int cg, int cb, int alpha, float gs, int rI, int vI,
                           List<GlowVertex> out) {
        if (alpha <= 0) return;
        int xMin = ox - rI * CELL, xMax = ox + rI * CELL;
        int zMin = oz - rI * CELL, zMax = oz + rI * CELL;
        int yMin = oy - (vI - 1) * CELL;
        int yMax = oy + vI * CELL;

        Quaternionf rotation = camera.rotation();
        Vector3f c0 = new Vector3f(-gs, -gs, 0).rotate(rotation);
        Vector3f c1 = new Vector3f(gs, -gs, 0).rotate(rotation);
        Vector3f c2 = new Vector3f(gs, gs, 0).rotate(rotation);
        Vector3f c3 = new Vector3f(-gs, gs, 0).rotate(rotation);

        float yawRad = (float) Math.toRadians(camera.getYRot());
        float pitchRad = (float) Math.toRadians(camera.getXRot());
        float cosPitch = (float) Math.cos(pitchRad);
        float lx = (float) (-Math.sin(yawRad) * cosPitch);
        float ly = (float) -Math.sin(pitchRad);
        float lz = (float) (Math.cos(yawRad) * cosPitch);

        for (int x = xMin; x <= xMax; x += CELL) {
            for (int y = yMin; y <= yMax; y += CELL) {
                for (int z = zMin; z <= zMax; z += CELL) {
                    float rx = (float) (x - cam.x);
                    float ry = (float) (y - cam.y);
                    float rz = (float) (z - cam.z);
                    if (rx * lx + ry * ly + rz * lz < -gs * 2) continue;
                    out.add(new GlowVertex(rx + c0.x, ry + c0.y, rz + c0.z, 0, 1, cr, cg, cb, alpha));
                    out.add(new GlowVertex(rx + c1.x, ry + c1.y, rz + c1.z, 1, 1, cr, cg, cb, alpha));
                    out.add(new GlowVertex(rx + c2.x, ry + c2.y, rz + c2.z, 1, 0, cr, cg, cb, alpha));
                    out.add(new GlowVertex(rx + c3.x, ry + c3.y, rz + c3.z, 0, 0, cr, cg, cb, alpha));
                }
            }
        }
    }

    private static void emitLines(PoseStack.Pose pose, VertexConsumer buffer, List<LineVertex> vertices) {
        for (LineVertex vertex : vertices) {
            buffer.addVertex(pose.pose(), vertex.x, vertex.y, vertex.z)
                    .setColor(vertex.red, vertex.green, vertex.blue, vertex.alpha)
                    .setNormal(0.0f, 1.0f, 0.0f)
                    .setLineWidth(1.0f);
        }
    }

    private static void emitGlows(PoseStack.Pose pose, VertexConsumer buffer, List<GlowVertex> vertices) {
        for (GlowVertex vertex : vertices) {
            buffer.addVertex(pose.pose(), vertex.x, vertex.y, vertex.z)
                    .setUv(vertex.u, vertex.v)
                    .setColor(vertex.red, vertex.green, vertex.blue, vertex.alpha)
                    .setUv1(0, 0)
                    .setUv2(0xF000, 0xF000)
                    .setNormal(0.0f, 0.0f, 1.0f);
        }
    }

    private static int snapDown(double v) {
        return (int) Math.floor(v / CELL) * CELL;
    }

    private record LineVertex(float x, float y, float z, int red, int green, int blue, int alpha) {
    }

    private record GlowVertex(float x, float y, float z, float u, float v,
                              int red, int green, int blue, int alpha) {
    }
}
