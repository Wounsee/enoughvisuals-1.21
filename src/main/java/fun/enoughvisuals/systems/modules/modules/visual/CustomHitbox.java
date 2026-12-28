package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

@Register(name = "HitBox Customizer", id = "custom_hitbox", description = "Настраивает отображение хитбоксов сущностей", category = Category.VISUAL)
public class CustomHitbox extends Module {

    private static CustomHitbox INSTANCE;

    public final BooleanSetting playersOnly = add(new BooleanSetting("Только игроки", "players_only", "Рисовать только игроков", false));
    public final ColorSetting hitboxColor = add(new ColorSetting("Цвет хитбокса", "hitbox_color", "Цвет линий хитбокса", 0xFFFFFFFF));
    public final ColorSetting reachColor = add(new ColorSetting("Цвет при наведении", "reach_color", "Цвет, когда цель в радиусе атаки под прицелом", 0xFFFF3030));
    public final SliderSetting outlineThickness = add(new SliderSetting("Толщина обводки", "outline_thickness", "Толщина линий хитбокса", 1.0, 1.0, 6.0, 0.5));
    public final BooleanSetting showLookLine = add(new BooleanSetting("Линия взгляда", "show_look_line", "Показывать направление взгляда существа", true));
    public final BooleanSetting redInReach = add(new BooleanSetting("Подсветка в радиусе", "red_in_reach", "Менять цвет на красный в радиусе удара", false));

    public CustomHitbox() {
        INSTANCE = this;
        reachColor.visibleWhen(redInReach::get);
    }

    public static void renderInWorld(WorldRenderContext context) {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return;
        if (mc.player == null || mc.level == null) return;
        INSTANCE.renderHitboxes(context);
    }

    private void renderHitboxes(WorldRenderContext context) {
        if (context.matrixStack() == null || context.camera() == null) return;

        float tickDelta = context.tickCounter() != null ? context.tickCounter().getGameTimeDeltaPartialTick(true) : 1.0f;
        Vec3 camPos = context.camera().getPosition();
        Matrix4f matrix = context.matrixStack().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);

        float thickness = outlineThickness.get().floatValue();
        double viewDistanceChunks = mc.options.renderDistance().get();
        double maxDist = Math.max(24.0, viewDistanceChunks * 16.0 + 8.0);
        double maxDistSq = maxDist * maxDist;

        AABB searchBox = mc.player.getBoundingBox().inflate(maxDist + 2.0);
        for (Entity entity : mc.level.getEntities(mc.player, searchBox, this::canConsiderEntity)) {
            AABB box = interpolateBox(entity, tickDelta);
            if (camPos.distanceToSqr(box.getCenter()) > maxDistSq) continue;

            int color = hitboxColor.get();
            if (redInReach.get() && isCrosshairTarget(entity)) {
                color = reachColor.get();
            }

            drawOutlineBox(matrix, camPos, box, color, thickness);

            if (showLookLine.get()) {
                Vec3 eyePos = new Vec3(entity.getX(), entity.getEyeHeight() + entity.getY(), entity.getZ());
                Vec3 lookVec = entity.getViewVector(tickDelta).scale(2.0);
                drawVector(matrix, camPos, eyePos, lookVec, color, thickness);
            }
        }

        RenderSystem.lineWidth(1.0f);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private boolean canConsiderEntity(Entity entity) {
        if (entity == null || entity.isRemoved()) return false;
        if (entity == mc.player) return false;
        if (playersOnly.get() && !(entity instanceof Player)) return false;

        if (entity instanceof LivingEntity livingEntity && !livingEntity.isAlive()) {
            return false;
        }

        return !entity.isInvisible();
    }

    private boolean isCrosshairTarget(Entity entity) {
        if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() == entity) {
            double reach = 3.0;
            try {
                reach = mc.player.entityInteractionRange();
            } catch (Throwable ignored) {}
            return mc.player.getEyePosition(1.0f).distanceToSqr(ehr.getLocation()) <= reach * reach;
        }
        return false;
    }

    private AABB interpolateBox(Entity entity, float tickDelta) {
        double x = Mth.lerp(tickDelta, entity.xo, entity.getX());
        double y = Mth.lerp(tickDelta, entity.yo, entity.getY());
        double z = Mth.lerp(tickDelta, entity.zo, entity.getZ());
        AABB box = entity.getBoundingBox();
        double w = box.getXsize() / 2.0;
        double h = box.getYsize();
        double d = box.getZsize() / 2.0;
        return new AABB(x - w, y, z - d, x + w, y + h, z + d);
    }

    private void drawOutlineBox(Matrix4f matrix, Vec3 cam, AABB box, int color, float width) {
        float[] c = rgba(color);
        if (c[3] <= 0.002f) return;

        float x1 = (float) (box.minX - cam.x);
        float y1 = (float) (box.minY - cam.y);
        float z1 = (float) (box.minZ - cam.z);
        float x2 = (float) (box.maxX - cam.x);
        float y2 = (float) (box.maxY - cam.y);
        float z2 = (float) (box.maxZ - cam.z);

        RenderSystem.lineWidth(Math.max(1.0f, width));
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);

        line(bb, matrix, x1, y1, z1, x2, y1, z1, c);
        line(bb, matrix, x2, y1, z1, x2, y1, z2, c);
        line(bb, matrix, x2, y1, z2, x1, y1, z2, c);
        line(bb, matrix, x1, y1, z2, x1, y1, z1, c);

        line(bb, matrix, x1, y2, z1, x2, y2, z1, c);
        line(bb, matrix, x2, y2, z1, x2, y2, z2, c);
        line(bb, matrix, x2, y2, z2, x1, y2, z2, c);
        line(bb, matrix, x1, y2, z2, x1, y2, z1, c);

        line(bb, matrix, x1, y1, z1, x1, y2, z1, c);
        line(bb, matrix, x2, y1, z1, x2, y2, z1, c);
        line(bb, matrix, x2, y1, z2, x2, y2, z2, c);
        line(bb, matrix, x1, y1, z2, x1, y2, z2, c);

        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void drawVector(Matrix4f matrix, Vec3 cam, Vec3 start, Vec3 dir, int color, float thickness) {
        float[] c = rgba(color);
        if (c[3] <= 0.002f) return;

        RenderSystem.lineWidth(Math.max(1.0f, thickness));
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);

        float x1 = (float) (start.x - cam.x);
        float y1 = (float) (start.y - cam.y);
        float z1 = (float) (start.z - cam.z);

        float x2 = (float) (start.x + dir.x - cam.x);
        float y2 = (float) (start.y + dir.y - cam.y);
        float z2 = (float) (start.z + dir.z - cam.z);

        bb.addVertex(matrix, x1, y1, z1).setColor(c[0], c[1], c[2], c[3]);
        bb.addVertex(matrix, x2, y2, z2).setColor(c[0], c[1], c[2], c[3]);

        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void line(BufferBuilder bb, Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float[] c) {
        bb.addVertex(matrix, x1, y1, z1).setColor(c[0], c[1], c[2], c[3]);
        bb.addVertex(matrix, x2, y2, z2).setColor(c[0], c[1], c[2], c[3]);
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
