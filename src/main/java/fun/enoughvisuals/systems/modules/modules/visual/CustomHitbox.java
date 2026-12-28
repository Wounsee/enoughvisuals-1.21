package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

@Register(name = "HitBox Customizer", id = "custom_hitbox", description = "Настраивает отображение хитбоксов сущностей", category = Category.VISUAL)
public final class CustomHitbox extends Module {
    private static CustomHitbox INSTANCE;
    private static boolean renderEventRegistered;

    public final BooleanSetting playersOnly = add(new BooleanSetting("Только игроки", "players_only", "Рисовать только игроков", false));
    public final ColorSetting hitboxColor = add(new ColorSetting("Цвет хитбокса", "hitbox_color", "Цвет линий хитбокса", 0xFFFFFFFF));
    public final ColorSetting reachColor = add(new ColorSetting("Цвет при наведении", "reach_color", "Цвет, когда цель в радиусе атаки под прицелом", 0xFFFF3030));
    public final SliderSetting outlineThickness = add(new SliderSetting("Толщина обводки", "outline_thickness", "Толщина линий хитбокса", 1.0, 1.0, 6.0, 0.5));
    public final BooleanSetting showLookLine = add(new BooleanSetting("Линия взгляда", "show_look_line", "Показывать направление взгляда существа", true));
    public final BooleanSetting redInReach = add(new BooleanSetting("Подсветка в радиусе", "red_in_reach", "Менять цвет на красный в радиусе удара", false));

    public CustomHitbox() {
        INSTANCE = this;
        reachColor.visibleWhen(redInReach::get);
        if (!renderEventRegistered) {
            LevelRenderEvents.COLLECT_SUBMITS.register(CustomHitbox::renderInWorld);
            renderEventRegistered = true;
        }
    }

    private static void renderInWorld(LevelRenderContext context) {
        CustomHitbox module = INSTANCE;
        if (module == null || !module.isEnabled() || mc.player == null || mc.level == null
                || context == null || context.poseStack() == null || context.submitNodeCollector() == null) return;
        module.renderHitboxes(context.poseStack(), context.submitNodeCollector());
    }

    private void renderHitboxes(PoseStack poseStack, SubmitNodeCollector collector) {
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        float tickDelta = 1.0F;
        double maxDistance = Math.max(24.0, mc.options.renderDistance().get() * 16.0 + 8.0);
        double maxDistanceSqr = maxDistance * maxDistance;
        AABB searchBox = mc.player.getBoundingBox().inflate(maxDistance + 2.0);
        List<Segment> segments = new ArrayList<>();

        for (Entity entity : mc.level.getEntities(mc.player, searchBox, this::canConsiderEntity)) {
            AABB box = interpolateBox(entity, tickDelta);
            if (camera.distanceToSqr(box.getCenter()) > maxDistanceSqr) continue;
            int color = redInReach.get() && isCrosshairTarget(entity) ? reachColor.get() : hitboxColor.get();
            addBox(segments, box, camera, color);
            if (showLookLine.get()) {
                Vec3 eye = new Vec3(entity.getX(), entity.getEyeHeight() + entity.getY(), entity.getZ());
                addLine(segments, eye.subtract(camera), eye.add(entity.getViewVector(tickDelta).scale(2.0)).subtract(camera), color);
            }
        }

        if (!segments.isEmpty()) {
            collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(),
                    (pose, vertices) -> emit(pose.pose(), vertices, segments));
        }
    }

    private boolean canConsiderEntity(Entity entity) {
        if (entity == null || entity.isRemoved() || entity == mc.player) return false;
        if (playersOnly.get() && !(entity instanceof Player)) return false;
        if (entity instanceof LivingEntity living && !living.isAlive()) return false;
        return !entity.isInvisible();
    }

    private boolean isCrosshairTarget(Entity entity) {
        if (mc.hitResult instanceof EntityHitResult result && result.getEntity() == entity) {
            double reach = 3.0;
            try { reach = mc.player.entityInteractionRange(); } catch (Throwable ignored) { }
            return mc.player.getEyePosition(1.0F).distanceToSqr(result.getLocation()) <= reach * reach;
        }
        return false;
    }

    private static AABB interpolateBox(Entity entity, float tickDelta) {
        double x = Mth.lerp(tickDelta, entity.xo, entity.getX());
        double y = Mth.lerp(tickDelta, entity.yo, entity.getY());
        double z = Mth.lerp(tickDelta, entity.zo, entity.getZ());
        AABB box = entity.getBoundingBox();
        double halfWidth = box.getXsize() * 0.5;
        double halfDepth = box.getZsize() * 0.5;
        return new AABB(x - halfWidth, y, z - halfDepth, x + halfWidth, y + box.getYsize(), z + halfDepth);
    }

    private static void addBox(List<Segment> out, AABB box, Vec3 camera, int color) {
        float x1=(float)(box.minX-camera.x), y1=(float)(box.minY-camera.y), z1=(float)(box.minZ-camera.z);
        float x2=(float)(box.maxX-camera.x), y2=(float)(box.maxY-camera.y), z2=(float)(box.maxZ-camera.z);
        addLine(out,x1,y1,z1,x2,y1,z1,color); addLine(out,x2,y1,z1,x2,y1,z2,color);
        addLine(out,x2,y1,z2,x1,y1,z2,color); addLine(out,x1,y1,z2,x1,y1,z1,color);
        addLine(out,x1,y2,z1,x2,y2,z1,color); addLine(out,x2,y2,z1,x2,y2,z2,color);
        addLine(out,x2,y2,z2,x1,y2,z2,color); addLine(out,x1,y2,z2,x1,y2,z1,color);
        addLine(out,x1,y1,z1,x1,y2,z1,color); addLine(out,x2,y1,z1,x2,y2,z1,color);
        addLine(out,x2,y1,z2,x2,y2,z2,color); addLine(out,x1,y1,z2,x1,y2,z2,color);
    }

    private static void addLine(List<Segment> out, Vec3 from, Vec3 to, int color) {
        addLine(out,(float)from.x,(float)from.y,(float)from.z,(float)to.x,(float)to.y,(float)to.z,color);
    }

    private static void addLine(List<Segment> out,float x1,float y1,float z1,float x2,float y2,float z2,int color) {
        if (((color >>> 24) & 255) == 0) return;
        out.add(new Segment(x1,y1,z1,x2,y2,z2,color));
    }

    private static void emit(Matrix4f matrix, VertexConsumer vertices, List<Segment> segments) {
        for (Segment line : segments) {
            vertices.addVertex(matrix,line.x1,line.y1,line.z1).setColor(line.color);
            vertices.addVertex(matrix,line.x2,line.y2,line.z2).setColor(line.color);
        }
    }

    private record Segment(float x1,float y1,float z1,float x2,float y2,float z2,int color) {
    }
}
