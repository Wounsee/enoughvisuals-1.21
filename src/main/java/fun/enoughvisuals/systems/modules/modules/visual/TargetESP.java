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
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

@Register(
        name = "Target ESP",
        id = "target_esp",
        description = "Highlights the current target",
        category = Category.VISUAL
)
public class TargetESP extends Module {
    private static final String MODE_CRYSTALS = "crystals";
    private static final String MODE_SQUARE_1 = "square_1";
    private static final String MODE_SQUARE_2 = "square_2";
    private static final String MODE_CUBE = "cube";
    private static final String MODE_SOULS = "souls";
    private static final float CUBE_HALF_SIZE = 0.22f;
    private static final long CUBE_TURN_DURATION_MS = 300L;
    private static final int MAX_PENDING_CUBE_TURNS = 8;
    private static TargetESP INSTANCE;
    private static boolean renderEventRegistered;

    public static LivingEntity globalTarget = null;

    public final ModeSetting style = add(new ModeSetting(
            "Style", "style", "Target ESP style", MODE_CRYSTALS, MODE_CRYSTALS, MODE_SQUARE_1, MODE_SQUARE_2, MODE_CUBE, MODE_SOULS
    ));
    public final ColorSetting colorA = add(new ColorSetting(
            "Color 1", "color_a", "First crystal color", 0xFF8A5CFF
    ));
    public final ColorSetting colorB = add(new ColorSetting(
            "Color 2", "color_b", "Second crystal color", 0xFF5CA0FF
    ));
    public final ColorSetting squareColor = add(new ColorSetting(
            "Square Color", "square_color", "Square texture color", 0xFFFFFFFF, false
    ));
    public final SliderSetting squareSize = add(new SliderSetting(
            "Square Size", "square_size", "Square texture size", 0.85, 0.35, 1.60, 0.05, "x"
    ));
    public final SliderSetting attackRange = add(new SliderSetting(
            "Attack Range", "attack_range", "Real target highlight distance", 3.0, 2.0, 6.0, 0.05, "b"
    ));
    public final BooleanSetting throughWalls = add(new BooleanSetting(
            "Сквозь стены", "through_walls", "Показывать Target ESP за блоками", false
    ));

    private LivingEntity displayTarget = null;
    private float displayAlpha = 0f;
    private LivingEntity prevTarget = null;
    private float prevAlpha = 0f;
    private LivingEntity logicTarget = null;
    private long lastTargetTime = 0L;
    private long hitFlashUntilMs = 0L;
    private float hitFlash = 0f;
    private float cubeRotationX = 0f;
    private float cubeRotationY = 0f;
    private float cubeRotationZ = 0f;
    private float cubeStartX = 0f;
    private float cubeStartY = 0f;
    private float cubeStartZ = 0f;
    private float cubeTargetX = 0f;
    private float cubeTargetY = 0f;
    private float cubeTargetZ = 0f;
    private float cubeTurnProgress = 1f;
    private long cubeTurnStartMs = 0L;
    private int cubeNextAxis = 0;
    private int lastCubeAxisMask = 0;
    private int pendingCubeTurns = 0;
    private int pendingHitEntityId = -1;
    private int pendingHitBaselineHurtTime = 0;
    private long pendingHitUntilMs = 0L;
    private int lastCubeEntityId = -1;
    private Vec3 lastCubeCenter = null;
    private float lastCubeRenderRotationX = 0f;
    private float lastCubeRenderRotationY = 0f;
    private float lastCubeRenderRotationZ = 0f;

    public TargetESP() {
        INSTANCE = this;
        if (!renderEventRegistered) {
            LevelRenderEvents.COLLECT_SUBMITS.register(TargetESP::renderInWorld);
            renderEventRegistered = true;
        }
        colorA.visibleWhen(() -> style.is(MODE_CRYSTALS));
        colorB.visibleWhen(() -> style.is(MODE_CRYSTALS));
        squareColor.visibleWhen(() -> !style.is(MODE_CRYSTALS) && !style.is(MODE_SOULS));
        squareSize.visibleWhen(() -> style.is(MODE_SQUARE_1) || style.is(MODE_SQUARE_2));
    }

    @Override
    public void onDisable() {
        displayTarget = null;
        prevTarget = null;
        displayAlpha = 0f;
        prevAlpha = 0f;
        logicTarget = null;
        globalTarget = null;
        lastTargetTime = 0L;
        hitFlashUntilMs = 0L;
        hitFlash = 0f;
        cubeTurnProgress = 1f;
        cubeTurnStartMs = 0L;
        cubeNextAxis = 0;
        lastCubeAxisMask = 0;
        pendingCubeTurns = 0;
        pendingHitEntityId = -1;
        pendingHitBaselineHurtTime = 0;
        pendingHitUntilMs = 0L;
        lastCubeEntityId = -1;
        lastCubeCenter = null;
        lastCubeRenderRotationX = 0f;
        lastCubeRenderRotationY = 0f;
        lastCubeRenderRotationZ = 0f;
    }

    @Override
    public void onTick() {
        confirmPendingHit();

        if (logicTarget != null && (!logicTarget.isAlive() || logicTarget.isRemoved() || logicTarget.isInvisible()
                || mc.player == null || (!throughWalls.get() && !mc.player.hasLineOfSight(logicTarget)))) {
            clearPendingHit();
            logicTarget = null;
            displayTarget = null;
            displayAlpha = 0f;
            globalTarget = null;
            lastTargetTime = 0L;
            lastCubeEntityId = -1;
            lastCubeCenter = null;
            return;
        }

        LivingEntity found = findTarget();
        long now = System.currentTimeMillis();

        if (found != null) {
            if (found != logicTarget) {
                if (displayTarget != null && displayAlpha > 0.01f) {
                    prevTarget = displayTarget;
                    prevAlpha = displayAlpha;
                }

                logicTarget = found;
                displayTarget = found;
                displayAlpha = 0f;
            }

            lastTargetTime = now;
        } else if (now - lastTargetTime > 2000L) {
            if (logicTarget != null && displayTarget != null) {
                prevTarget = displayTarget;
                prevAlpha = displayAlpha;
            }

            logicTarget = null;
            displayTarget = null;
            displayAlpha = 0f;
        }

        globalTarget = displayAlpha > 0f ? displayTarget : null;
    }

    public static void onAttackAttempt(Entity target) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !(target instanceof LivingEntity living)) return;
        INSTANCE.clearPendingHit();
        INSTANCE.markAttackVisual(living);
    }

    public static void onAttack(Entity target) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !(target instanceof LivingEntity living)) return;
        INSTANCE.clearPendingHit();
        INSTANCE.applyConfirmedHit(living);
    }

    private void confirmPendingHit() {
        if (pendingHitEntityId == -1) return;
        if (mc.level == null) {
            clearPendingHit();
            return;
        }

        long now = System.currentTimeMillis();
        if (now > pendingHitUntilMs) {
            clearPendingHit();
            return;
        }

        Entity entity = mc.level.getEntity(pendingHitEntityId);
        if (!(entity instanceof LivingEntity living) || living.isRemoved() || !living.isAlive()) {
            clearPendingHit();
            return;
        }

        if (living.hurtTime > pendingHitBaselineHurtTime) {
            clearPendingHit();
            applyConfirmedHit(living);
        }
    }

    private void clearPendingHit() {
        pendingHitEntityId = -1;
        pendingHitBaselineHurtTime = 0;
        pendingHitUntilMs = 0L;
    }

    private void applyConfirmedHit(LivingEntity living) {
        markAttackVisual(living);
    }

    private void markAttackVisual(LivingEntity living) {
        if (living == null || living.isRemoved() || !living.isAlive() || living.isInvisible()
                || mc.player == null || (!throughWalls.get() && !mc.player.hasLineOfSight(living))) return;
        if (living != logicTarget && living != displayTarget) {
            if (displayTarget != null && displayAlpha > 0.01f) {
                prevTarget = displayTarget;
                prevAlpha = displayAlpha;
            }
            logicTarget = living;
            displayTarget = living;
            displayAlpha = Math.max(displayAlpha, 0.35f);
            lastTargetTime = System.currentTimeMillis();
            globalTarget = living;
        }
        hitFlashUntilMs = System.currentTimeMillis() + 340L;
        hitFlash = Math.max(hitFlash, 0.65f);
    }

    private static void renderInWorld(LevelRenderContext context) {
        TargetESP module = INSTANCE;
        if (module == null || !module.isEnabled() || mc.level == null || mc.player == null
                || context == null || context.poseStack() == null || context.submitNodeCollector() == null) {
            return;
        }
        module.submitTarget(context);
    }

    private void submitTarget(LevelRenderContext context) {
        float targetAlpha = logicTarget != null ? 1.0F : 0.0F;
        displayAlpha += (targetAlpha - displayAlpha) * 0.18F;
        if (prevTarget != null) {
            prevAlpha *= 0.82F;
            if (prevAlpha <= 0.01F) prevTarget = null;
            else submitBox(context.poseStack(), context.submitNodeCollector(), prevTarget, prevAlpha, squareColor.get());
        }
        if (displayTarget == null || displayAlpha <= 0.01F || displayTarget.isRemoved()
                || !displayTarget.isAlive() || displayTarget.isInvisible()) {
            globalTarget = null;
            return;
        }

        int color = style.is(MODE_CRYSTALS) ? colorA.get() : squareColor.get();
        if (hitFlash > 0.01F) {
            hitFlash *= 0.82F;
            color = blendColor(color, 0xFFFFFFFF, hitFlash);
        }
        globalTarget = displayTarget;
        submitBox(context.poseStack(), context.submitNodeCollector(), displayTarget, displayAlpha, color);
    }

    private void submitBox(PoseStack poseStack, SubmitNodeCollector collector, LivingEntity entity,
                           float alpha, int color) {
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        AABB box = entity.getBoundingBox();
        float x1 = (float) (box.minX - camera.x);
        float y1 = (float) (box.minY - camera.y);
        float z1 = (float) (box.minZ - camera.z);
        float x2 = (float) (box.maxX - camera.x);
        float y2 = (float) (box.maxY - camera.y);
        float z2 = (float) (box.maxZ - camera.z);
        int a = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 255) * alpha)));
        int argb = (color & 0x00FFFFFF) | (a << 24);
        List<Segment> edges = new ArrayList<>(12);
        line(edges,x1,y1,z1,x2,y1,z1,argb); line(edges,x2,y1,z1,x2,y1,z2,argb);
        line(edges,x2,y1,z2,x1,y1,z2,argb); line(edges,x1,y1,z2,x1,y1,z1,argb);
        line(edges,x1,y2,z1,x2,y2,z1,argb); line(edges,x2,y2,z1,x2,y2,z2,argb);
        line(edges,x2,y2,z2,x1,y2,z2,argb); line(edges,x1,y2,z2,x1,y2,z1,argb);
        line(edges,x1,y1,z1,x1,y2,z1,argb); line(edges,x2,y1,z1,x2,y2,z1,argb);
        line(edges,x2,y1,z2,x2,y2,z2,argb); line(edges,x1,y1,z2,x1,y2,z2,argb);
        collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(),
                (pose, vertices) -> emit(pose.pose(), vertices, edges));
    }

    private static void line(List<Segment> out,float x1,float y1,float z1,float x2,float y2,float z2,int color) {
        out.add(new Segment(x1,y1,z1,x2,y2,z2,color));
    }

    private static void emit(Matrix4f matrix, VertexConsumer vertices, List<Segment> edges) {
        for (Segment edge : edges) {
            vertices.addVertex(matrix,edge.x1,edge.y1,edge.z1).setColor(edge.color);
            vertices.addVertex(matrix,edge.x2,edge.y2,edge.z2).setColor(edge.color);
        }
    }

    private static int blendColor(int from, int to, float amount) {
        float t = Math.max(0.0F, Math.min(1.0F, amount));
        int a = Math.round(((from >>> 24) & 255) * (1.0F - t) + ((to >>> 24) & 255) * t);
        int r = Math.round(((from >>> 16) & 255) * (1.0F - t) + ((to >>> 16) & 255) * t);
        int g = Math.round(((from >>> 8) & 255) * (1.0F - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0F - t) + (to & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private record Segment(float x1,float y1,float z1,float x2,float y2,float z2,int color) {
    }

    private LivingEntity findTarget() {
        if (mc.level == null || mc.player == null) return null;
        return raycastTarget(effectiveAttackRange());
    }

    public static double effectiveAttackRange() {
        double configured = INSTANCE == null ? 3.0 : INSTANCE.attackRange.get().doubleValue();
        double vanilla = 3.0;
        try {
            if (mc.player != null) {
                vanilla = mc.player.entityInteractionRange();
            }
        } catch (Throwable ignored) {
        }
        return Math.max(1.0, Math.min(configured, vanilla));
    }

    private LivingEntity raycastTarget(double maxDist) {
        if (mc.player == null || mc.level == null) return null;

        if (mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living
                && living.isAlive() && !living.isRemoved() && !living.isInvisible()
                && mc.player.hasLineOfSight(living)
                && mc.player.getEyePosition(1.0F).distanceToSqr(hit.getLocation()) <= maxDist * maxDist) {
            return living;
        }
        return null;
    }

}
