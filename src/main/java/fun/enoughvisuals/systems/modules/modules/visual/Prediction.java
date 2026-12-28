package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.mixins.accessors.PersistentProjectileEntityAccessor;
import fun.enoughvisuals.mixins.accessors.GameRendererAccessor;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.ScreenScaleUtil;
import fun.enoughvisuals.utils.render.blur.GlassUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.render.*;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.item.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Register(name = "Prediction", id = "prediction", description = "Траектория полета", category = Category.VISUAL)
public class Prediction extends Module {

    private static Prediction INSTANCE;
    private boolean registered = false;
    private final List<PredictionResult> tickPredictions = new ArrayList<>();
    private PredictionResult framePrediction = null;
    private final Map<Integer, ImpactLabel> impactLabels = new HashMap<>();
    private final Map<Integer, Long> projectileSpawnTimesMs = new HashMap<>();
    private final Set<Integer> activeProjectileIds = new HashSet<>();

    private static final int HELD_MAX_TICKS = 320;
    private static final int FLYING_MAX_TICKS = 200;
    private static final long LABEL_TTL_MS = 10_000L;
    private static final double LABEL_HIT_SMOOTH = 0.28;
    private static final float PREDICT_TUBE_RADIUS = 0.030f;
    private static final int PREDICT_TUBE_SIDES = 24;
    private static final float HELD_LINE_WIDTH = 2.0f;

    public Prediction() {
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        if (!registered) {
            WorldRenderEvents.LAST.register(this::onRender3D);
            registered = true;
        }
    }

    @Override
    public void onTick() {
        if (!isInGame()) {
            tickPredictions.clear();
            framePrediction = null;
            impactLabels.clear();
            projectileSpawnTimesMs.clear();
            activeProjectileIds.clear();
        }
    }

    @Override
    protected void onDisable() {
        tickPredictions.clear();
        framePrediction = null;
        impactLabels.clear();
        projectileSpawnTimesMs.clear();
        activeProjectileIds.clear();
    }

    private void onRender3D(WorldRenderContext context) {
        if (!isEnabled() || !isInGame()) return;
        framePrediction = null;
        tickPredictions.clear();
        activeProjectileIds.clear();
        long now = System.currentTimeMillis();

        float tickDelta = context.tickCounter().getGameTimeDeltaPartialTick(true);
        Camera camera = context.camera();
        if (camera == null) return;
        Vec3 camPos = stableCameraPos(tickDelta);

        AABB projectileSearchBox = mc.player.getBoundingBox().inflate(96.0);
        for (Entity entity : mc.level.getEntities(mc.player, projectileSearchBox, candidate -> candidate instanceof Projectile)) {
            Projectile proj = (Projectile) entity;
            if (proj.getOwner() != mc.player) continue;
            int projectileId = proj.getId();
            if (isProjectileFinished(proj)) {
                removeProjectileState(projectileId);
                continue;
            }
            activeProjectileIds.add(projectileId);
            projectileSpawnTimesMs.putIfAbsent(projectileId, now);
            if (camPos.distanceToSqr(proj.position()) > 96.0 * 96.0) continue;
            ItemStack stack = getProjectileStack(proj);
            if (!stack.isEmpty()) {
                PredictionResult prediction = calculatePath(proj.position(), proj.getDeltaMovement(), stack.copy(), true, FLYING_MAX_TICKS, projectileId);
                tickPredictions.add(prediction);
            }
        }

        pruneProjectileState();

        ItemStack mainHand = mc.player.getMainHandItem();
        ItemStack offHand = mc.player.getOffhandItem();
        ItemStack held = isThrowable(mainHand) ? mainHand : (isThrowable(offHand) ? offHand : ItemStack.EMPTY);

        if (!held.isEmpty()) {
            PredictionStart start = getHeldPredictionStart(held, camPos, tickDelta);
            if (start != null) {
                framePrediction = calculatePath(start.pos, start.vel, held, false, HELD_MAX_TICKS, -1);
            }
        }

        updateImpactLabels();

        List<PredictionResult> allToRender = new ArrayList<>(tickPredictions);
        if (framePrediction != null) allToRender.add(framePrediction);

        if (allToRender.isEmpty()) return;

        PoseStack matrices = context.matrixStack();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);
        RenderSystem.depthMask(false);

        Matrix4f matrix = matrices.last().pose();
        drawHeldPredictionLine(matrices, matrix, camPos);
        drawFlyingPredictions(matrices, matrix, camPos, allToRender);

        if (framePrediction != null && framePrediction.hit) {
            Vec3 normal = framePrediction.hitNormal;
            if (normal == null || normal.lengthSqr() < 1.0E-6) {
                normal = new Vec3(0.0, 1.0, 0.0);
            }
            drawLandingCircle(context.matrixStack(), camPos, framePrediction.hitPos, normal.normalize());
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void drawFlyingPredictions(PoseStack matrices, Matrix4f matrix, Vec3 camPos, List<PredictionResult> allToRender) {
        Tesselator tessellator = Tesselator.getInstance();
        BufferBuilder buffer = tessellator.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean wroteAny = false;

        for (PredictionResult res : allToRender) {
            if (!res.isFlying) continue;

            float r = 1.0f;
            float g = res.hitEntity ? 0.3f : 1.0f;
            float b = res.hitEntity ? 0.3f : 1.0f;
            float a = 0.85f;

            wroteAny |= drawPredictionTube(buffer, matrix, camPos, res, r, g, b, a);
        }
        var builtBuffer = buffer.build();
        if (wroteAny && builtBuffer != null) {
            BufferUploader.drawWithShader(builtBuffer);
        }
    }

    private void drawHeldPredictionLine(PoseStack matrices, Matrix4f matrix, Vec3 camPos) {
        if (framePrediction == null || framePrediction.path.size() < 2) return;

        RenderSystem.lineWidth(HELD_LINE_WIDTH);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < framePrediction.path.size() - 1; i++) {
            Vec3 p1 = framePrediction.path.get(i);
            Vec3 p2 = framePrediction.path.get(i + 1);
            buffer.addVertex(matrix, (float) (p1.x - camPos.x), (float) (p1.y - camPos.y), (float) (p1.z - camPos.z)).setColor(1.0f, 1.0f, 1.0f, 0.48f);
            buffer.addVertex(matrix, (float) (p2.x - camPos.x), (float) (p2.y - camPos.y), (float) (p2.z - camPos.z)).setColor(1.0f, 1.0f, 1.0f, 0.48f);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.lineWidth(1.0f);
    }

    public static void renderOverlay2D(GuiGraphics ctx, float tickDelta) {
        if (INSTANCE == null || !INSTANCE.isEnabled() || !INSTANCE.isInGame()) return;
        INSTANCE.render2D(ctx, tickDelta);
    }

    private void render2D(GuiGraphics ctx, float tickDelta) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = stableCameraPos(tickDelta);
        long now = System.currentTimeMillis();

        Iterator<Map.Entry<Integer, ImpactLabel>> it = impactLabels.entrySet().iterator();
        while (it.hasNext()) {
            ImpactLabel label = it.next().getValue();
            if (!activeProjectileIds.contains(label.sourceId)) {
                it.remove();
                continue;
            }
            if (now - label.thrownAtMs > LABEL_TTL_MS) {
                it.remove();
                continue;
            }

            Vec3 pos2d = projectToScreen(label.hitPos.x, label.hitPos.y + 0.3, label.hitPos.z, camera, camPos, tickDelta);
            if (pos2d != null) {
                drawItemLabel(ctx, label.stack, snapHalf((float) pos2d.x), snapHalf((float) pos2d.y));
            }
        }
    }

    private PredictionResult calculatePath(Vec3 startPos, Vec3 startVel, ItemStack stack, boolean isFlying, int maxTicks, int sourceId) {
        List<Vec3> path = new ArrayList<>();
        Vec3 pos = startPos;
        Vec3 vel = startVel;
        path.add(pos);

        float gravity = getGravity(stack.getItem());
        float drag = getDrag(stack.getItem());
        boolean hit = false;
        boolean hitEntity = false;
        Vec3 hitPos = pos;
        Vec3 hitNormal = new Vec3(0.0, 1.0, 0.0);

        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3 nextPos = pos.add(vel);

            ClipContext context = new ClipContext(pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player);
            BlockHitResult blockHit = mc.level.clip(context);
            if (blockHit.getType() != HitResult.Type.MISS) {
                hitPos = blockHit.getLocation();
                hitNormal = Vec3.atLowerCornerOf(blockHit.getDirection().getUnitVec3i());
                path.add(hitPos);
                hit = true;
                break;
            }

            AABB box = new AABB(pos, nextPos).inflate(0.5);
            Vec3 closestEntityHit = null;
            double closestDistSq = Double.MAX_VALUE;

            for (Entity e : mc.level.getEntities(mc.player, box, entity -> entity.getId() != sourceId && !entity.isSpectator() && entity.isPickable())) {
                var entityHit = e.getBoundingBox().inflate(0.3).clip(pos, nextPos);
                if (entityHit.isEmpty()) continue;
                Vec3 hitVec = entityHit.get();
                double distSq = pos.distanceToSqr(hitVec);
                if (distSq < closestDistSq) {
                    closestDistSq = distSq;
                    closestEntityHit = hitVec;
                }
            }

            if (closestEntityHit != null) {
                hitPos = closestEntityHit;
                path.add(hitPos);
                hit = true;
                hitEntity = true;
                break;
            }

            pos = nextPos;
            path.add(pos);
            vel = vel.scale(drag);
            vel = new Vec3(vel.x, vel.y - gravity, vel.z);
        }

        return new PredictionResult(path, hitPos, hitNormal, stack, hit, hitEntity, isFlying, sourceId);
    }

    private void drawItemLabel(GuiGraphics ctx, ItemStack stack, float x, float y) {
        x = snapHalf(x);
        y = snapHalf(y);
        String name = stack.getHoverName().getString();

        float nameSize = 5.8f;
        float iconSize = 9.5f;
        float gap = 2.5f;
        float height = 13f;
        float paddingX = 5.5f;

        float nameWidth = CustomFontRenderer.getTextWidth(name, nameSize, FontWeight.SEMIBOLD);
        float totalWidth = iconSize + gap + nameWidth;

        float absStartX = x - (totalWidth / 2f);
        float absStartY = y - (height / 2f);

        float panelX = snapHalf(absStartX - paddingX);
        float panelY = snapHalf(absStartY);
        float panelW = totalWidth + (paddingX * 2);
        RenderUtil.drawShadow(ctx, panelX, panelY, panelW, height, 3.5f, 7.0f, RenderUtil.withAlpha(0x000000, 0.24f));
        GlassUtil.drawGlassPanel(ctx, panelX, panelY, panelW, height, 3.5f, 0x000000, 0.6f, 1.0f);

        float startX = -(totalWidth / 2f);
        float startY = -(height / 2f);

        ctx.pose().pushPose();
        ctx.pose().translate(x, y, 0);

        float iconY = startY + (height - iconSize) / 2f - 0.5f;
        ctx.pose().pushPose();
        ctx.pose().translate(startX, iconY, 0);
        ctx.pose().scale(iconSize / 16f, iconSize / 16f, 1f);
        ctx.renderItem(stack, 0, 0);
        ctx.pose().popPose();

        float textY = startY + (height - nameSize) / 2f - 0.5f;
        float textX = startX + iconSize + gap;
        CustomFontRenderer.drawText(ctx, name, textX, textY, nameSize, 0xFFFFFFFF, FontWeight.SEMIBOLD);

        ctx.pose().popPose();
    }

    private boolean drawPredictionTube(BufferBuilder buffer, Matrix4f matrix, Vec3 camPos,
                                       PredictionResult result, float r, float g, float b, float a) {
        if (result.path.size() < 2) return false;
        float radius = result.isFlying ? PREDICT_TUBE_RADIUS * 0.82f : PREDICT_TUBE_RADIUS;
        int ringCount = result.path.size();
        Vec3[][] rings = new Vec3[ringCount][PREDICT_TUBE_SIDES];
        Vec3 previousRight = null;
        Vec3 previousUp = null;

        for (int point = 0; point < ringCount; point++) {
            Vec3 tangent = pathTangent(result.path, point);
            if (tangent.lengthSqr() < 1.0E-7) return false;

            Vec3 right;
            if (previousRight == null) {
                Vec3 reference = Math.abs(tangent.y) > 0.86
                        ? new Vec3(1.0, 0.0, 0.0)
                        : new Vec3(0.0, 1.0, 0.0);
                right = tangent.cross(reference).normalize();
            } else {
                // Parallel-transport the previous ring onto the new tangent.
                // This keeps adjacent rings aligned and removes the visible
                // twisting seams produced by rebuilding every segment alone.
                right = previousRight.subtract(tangent.scale(previousRight.dot(tangent)));
                if (right.lengthSqr() < 1.0E-7 && previousUp != null) {
                    right = previousUp.subtract(tangent.scale(previousUp.dot(tangent)));
                }
                if (right.lengthSqr() < 1.0E-7) {
                    Vec3 reference = Math.abs(tangent.y) > 0.86
                            ? new Vec3(1.0, 0.0, 0.0)
                            : new Vec3(0.0, 1.0, 0.0);
                    right = tangent.cross(reference);
                }
                right = right.normalize();
            }
            Vec3 up = right.cross(tangent).normalize();
            previousRight = right;
            previousUp = up;

            Vec3 center = result.path.get(point);
            double distance = Math.sqrt(center.distanceToSqr(camPos));
            float nearCamera = smoothstep(0.16f, 0.72f, (float) distance);
            float ringRadius = radius * (0.10f + nearCamera * 0.90f);
            for (int side = 0; side < PREDICT_TUBE_SIDES; side++) {
                double angle = Math.PI * 2.0 * side / PREDICT_TUBE_SIDES;
                rings[point][side] = center
                        .add(right.scale(Math.cos(angle) * ringRadius))
                        .add(up.scale(Math.sin(angle) * ringRadius));
            }
        }

        for (int ring = 0; ring < ringCount - 1; ring++) {
            for (int side = 0; side < PREDICT_TUBE_SIDES; side++) {
                int nextSide = (side + 1) % PREDICT_TUBE_SIDES;
                Vec3 v1 = rings[ring][side];
                Vec3 v2 = rings[ring + 1][side];
                Vec3 v3 = rings[ring + 1][nextSide];
                Vec3 v4 = rings[ring][nextSide];
                float shade1 = tubeShade(side);
                float shade2 = tubeShade(nextSide);
                tubeVertex(buffer, matrix, camPos, v1, r * shade1, g * shade1, b * shade1, a);
                tubeVertex(buffer, matrix, camPos, v2, r * shade1, g * shade1, b * shade1, a);
                tubeVertex(buffer, matrix, camPos, v3, r * shade2, g * shade2, b * shade2, a);
                tubeVertex(buffer, matrix, camPos, v1, r * shade1, g * shade1, b * shade1, a);
                tubeVertex(buffer, matrix, camPos, v3, r * shade2, g * shade2, b * shade2, a);
                tubeVertex(buffer, matrix, camPos, v4, r * shade2, g * shade2, b * shade2, a);
            }
        }
        return true;
    }

    private static Vec3 pathTangent(List<Vec3> path, int index) {
        Vec3 tangent;
        if (index <= 0) {
            tangent = path.get(1).subtract(path.get(0));
        } else if (index >= path.size() - 1) {
            tangent = path.get(index).subtract(path.get(index - 1));
        } else {
            tangent = path.get(index + 1).subtract(path.get(index - 1));
        }
        return tangent.lengthSqr() < 1.0E-7 ? Vec3.ZERO : tangent.normalize();
    }

    private static float tubeShade(int side) {
        double angle = Math.PI * 2.0 * side / PREDICT_TUBE_SIDES;
        return 0.76f + 0.24f * (float) ((Math.cos(angle) * 0.68 + Math.sin(angle) * 0.32 + 1.0) * 0.5);
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Math.max(0f, Math.min(1f, (value - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    private void tubeVertex(BufferBuilder buffer, Matrix4f matrix, Vec3 camPos, Vec3 pos,
                            float r, float g, float b, float a) {
        buffer.addVertex(matrix,
                (float) (pos.x - camPos.x),
                (float) (pos.y - camPos.y),
                (float) (pos.z - camPos.z)
        ).setColor(r, g, b, a);
    }

    private boolean isThrowable(ItemStack stack) {
        Item i = stack.getItem();
        return i instanceof EnderpearlItem || i instanceof SnowballItem || i instanceof EggItem
                || i instanceof SplashPotionItem || i instanceof LingeringPotionItem || i instanceof ExperienceBottleItem
                || i instanceof BowItem || i instanceof CrossbowItem || i instanceof TridentItem;
    }

    private float getThrowVelocity(ItemStack stack) {
        Item item = stack.getItem();

        if (item instanceof BowItem) {
            if (!mc.player.isUsingItem() || !(mc.player.getUseItem().getItem() instanceof BowItem)) return 0f;
            int useTicks = mc.player.getTicksUsingItem();
            if (useTicks <= 0) return 0f;
            float pull = useTicks / 20.0F;
            pull = (pull * pull + pull * 2.0F) / 3.0F;
            if (pull > 1.0F) pull = 1.0F;
            return pull * 3.0F;
        }

        if (item instanceof CrossbowItem) {
            return CrossbowItem.isCharged(stack) ? 3.15f : 0f;
        }

        if (item instanceof TridentItem) {
            return mc.player.isUsingItem() && (mc.player.getUseItem().getItem() instanceof TridentItem) ? 2.5f : 0f;
        }

        if (item instanceof SplashPotionItem || item instanceof LingeringPotionItem) return 0.5f;
        if (item instanceof ExperienceBottleItem) return 0.7f;
        return 1.5f;
    }

    private float getGravity(Item item) {
        if (item instanceof BowItem || item instanceof CrossbowItem || item instanceof TridentItem || item instanceof SplashPotionItem || item instanceof LingeringPotionItem)
            return 0.05f;
        if (item instanceof ExperienceBottleItem) return 0.07f;
        return 0.03f;
    }

    private float getDrag(Item item) {
        if (item instanceof TridentItem) return 0.99f;
        return 0.99f;
    }

    private PredictionStart getHeldPredictionStart(ItemStack stack, Vec3 cameraPos, float tickDelta) {
        float velocity = getThrowVelocity(stack);
        if (velocity <= 0f) return null;

        float yaw = Mth.rotLerp(tickDelta, mc.player.yRotO, mc.player.getYRot());
        float pitch = Mth.lerp(tickDelta, mc.player.xRotO, mc.player.getXRot());
        Vec3 direction = getShootDirection(pitch, yaw, 0.0f);
        Vec3 startPos = cameraPos.add(direction.scale(0.16));
        Vec3 shotVelocity = direction.scale(velocity);

        return new PredictionStart(startPos, shotVelocity);
    }

    private void drawLandingCircle(PoseStack matrices, Vec3 camPos, Vec3 hitPos, Vec3 normal) {
        Tesselator tessellator = Tesselator.getInstance();
        BufferBuilder circle = tessellator.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int segments = 28;
        float radius = 0.18f;
        Vec3 n = normal.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 1.0, 0.0) : normal.normalize();
        Vec3 origin = hitPos.subtract(camPos).add(n.scale(0.02));

        Vec3 tangent = Math.abs(n.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 u = n.cross(tangent).normalize();
        Vec3 v = n.cross(u).normalize();

        float cx = (float) origin.x;
        float cy = (float) origin.y;
        float cz = (float) origin.z;

        for (int i = 0; i < segments; i++) {
            double a1 = (Math.PI * 2.0 * i) / segments;
            double a2 = (Math.PI * 2.0 * (i + 1)) / segments;
            Vec3 p1 = origin.add(u.scale(Math.cos(a1) * radius)).add(v.scale(Math.sin(a1) * radius));
            Vec3 p2 = origin.add(u.scale(Math.cos(a2) * radius)).add(v.scale(Math.sin(a2) * radius));

            circle.addVertex(matrices.last().pose(), cx, cy, cz).setColor(1.0f, 0.1f, 0.1f, 0.52f);
            circle.addVertex(matrices.last().pose(), (float) p1.x, (float) p1.y, (float) p1.z).setColor(1.0f, 0.1f, 0.1f, 0.52f);
            circle.addVertex(matrices.last().pose(), (float) p2.x, (float) p2.y, (float) p2.z).setColor(1.0f, 0.1f, 0.1f, 0.52f);
        }

        BufferUploader.drawWithShader(circle.buildOrThrow());
    }

    private void updateImpactLabels() {
        long now = System.currentTimeMillis();

        for (PredictionResult res : tickPredictions) {
            if (!res.isFlying || !res.hit || res.sourceId < 0) continue;

            long thrownAtMs = projectileSpawnTimesMs.getOrDefault(res.sourceId, now);
            ImpactLabel label = impactLabels.get(res.sourceId);
            if (label == null) {
                impactLabels.put(res.sourceId, new ImpactLabel(res.sourceId, res.stack.copy(), res.hitPos, thrownAtMs));
                continue;
            }

            if (label.hitPos.distanceToSqr(res.hitPos) > 9.0) {
                label.hitPos = res.hitPos;
            } else {
                label.hitPos = label.hitPos.lerp(res.hitPos, LABEL_HIT_SMOOTH);
            }
            label.stack = res.stack.copy();
        }
    }

    private void pruneProjectileState() {
        projectileSpawnTimesMs.keySet().removeIf(id -> !activeProjectileIds.contains(id));
        impactLabels.keySet().removeIf(id -> !activeProjectileIds.contains(id));
    }

    private void removeProjectileState(int projectileId) {
        projectileSpawnTimesMs.remove(projectileId);
        impactLabels.remove(projectileId);
    }

    private boolean isProjectileFinished(Projectile projectile) {
        if (projectile.isRemoved() || !projectile.isAlive()) return true;
        if (projectile.tickCount <= 2) return false;
        if (projectile.horizontalCollision || projectile.verticalCollision || projectile.verticalCollisionBelow) {
            return true;
        }
        if (projectile instanceof AbstractArrow persistent
                && ((PersistentProjectileEntityAccessor) persistent).enough$isInGround()) {
            return true;
        }

        double speedSq = projectile.getDeltaMovement().lengthSqr();
        if (projectile.onGround() && speedSq < 0.01) return true;
        return projectile.tickCount > 10 && speedSq < 0.0004;
    }

    private Vec3 getShootDirection(float pitch, float yaw, float roll) {
        float rad = (float) (Math.PI / 180.0);
        float x = -Mth.sin(yaw * rad) * Mth.cos(pitch * rad);
        float y = -Mth.sin((pitch + roll) * rad);
        float z = Mth.cos(yaw * rad) * Mth.cos(pitch * rad);
        return new Vec3(x, y, z).normalize();
    }

    private ItemStack getProjectileStack(Projectile proj) {
        if (proj instanceof ThrownPotion potion) return potion.getItem();
        if (proj instanceof ThrownExperienceBottle) return new ItemStack(Items.EXPERIENCE_BOTTLE);
        if (proj.getClass().getSimpleName().contains("EnderPearl")) return new ItemStack(Items.ENDER_PEARL);
        if (proj.getClass().getSimpleName().contains("Snowball")) return new ItemStack(Items.SNOWBALL);
        if (proj.getClass().getSimpleName().contains("Egg")) return new ItemStack(Items.EGG);
        if (proj.getClass().getSimpleName().contains("Arrow")) return new ItemStack(Items.ARROW);
        if (proj.getClass().getSimpleName().contains("Trident")) return new ItemStack(Items.TRIDENT);
        return ItemStack.EMPTY;
    }

    private static Vec3 projectToScreen(double x, double y, double z, Camera camera, Vec3 camPos, float tickDelta) {
        Vector4f pos = new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1.0f);

        Quaternionf rotation = new Quaternionf(camera.rotation()).conjugate();
        pos.rotate(rotation);

        if (pos.z >= 0) return null;

        GameRendererAccessor gameRendererAccessor = (GameRendererAccessor) mc.gameRenderer;
        double fov = gameRendererAccessor.invokeGetFov(camera, tickDelta, true);
        float halfFovTan = (float) Math.tan(Math.toRadians(fov) / 2.0);

        float screenWidth = ScreenScaleUtil.virtualWidth();
        float screenHeight = ScreenScaleUtil.virtualHeight();

        float scale = (screenHeight / 2.0f) / halfFovTan;

        float screenX = screenWidth / 2.0f + (pos.x / -pos.z) * scale;
        float screenY = screenHeight / 2.0f - (pos.y / -pos.z) * scale;

        if (screenX < -500 || screenX > screenWidth + 500 || screenY < -500 || screenY > screenHeight + 500) return null;

        return new Vec3(screenX, screenY, 0);
    }

    private static Vec3 stableCameraPos(float tickDelta) {
        if (mc.player != null) {
            return mc.player.getEyePosition(tickDelta);
        }
        Camera camera = mc.gameRenderer == null ? null : mc.gameRenderer.getMainCamera();
        return camera == null ? Vec3.ZERO : camera.getPosition();
    }

    private static float snapHalf(float value) {
        return Math.round(value * 2.0f) * 0.5f;
    }

    private static class ImpactLabel {
        private final int sourceId;
        private ItemStack stack;
        private Vec3 hitPos;
        private final long thrownAtMs;

        private ImpactLabel(int sourceId, ItemStack stack, Vec3 hitPos, long thrownAtMs) {
            this.sourceId = sourceId;
            this.stack = stack;
            this.hitPos = hitPos;
            this.thrownAtMs = thrownAtMs;
        }
    }

    private record PredictionStart(Vec3 pos, Vec3 vel) {
    }

    private static class PredictionResult {
        final List<Vec3> path;
        final Vec3 hitPos;
        final Vec3 hitNormal;
        final ItemStack stack;
        final boolean hit;
        final boolean hitEntity;
        final boolean isFlying;
        final int sourceId;

        PredictionResult(List<Vec3> path, Vec3 hitPos, Vec3 hitNormal, ItemStack stack, boolean hit, boolean hitEntity,
                         boolean isFlying, int sourceId) {
            this.path = path;
            this.hitPos = hitPos;
            this.hitNormal = hitNormal;
            this.stack = stack;
            this.hit = hit;
            this.hitEntity = hitEntity;
            this.isFlying = isFlying;
            this.sourceId = sourceId;
        }
    }
}
