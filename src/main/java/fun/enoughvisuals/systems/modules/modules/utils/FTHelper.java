package fun.enoughvisuals.systems.modules.modules.utils;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.mixins.accessors.GameRendererAccessor;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.blur.GlassUtil;
import fun.enoughvisuals.utils.system.ClientLanguage;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

@Register(name = "FTHelper", id = "ft_helper", description = "Хелпер для сервера FunTime", category = Category.UTILS)
public class FTHelper extends Module {

    private static FTHelper INSTANCE;
    private boolean registered = false;

    // --- Настройки ---
    public final BooleanSetting dustEnabled = add(new BooleanSetting("Явная пыль", "dust_enabled", true));
    public final ColorSetting dustColor = (ColorSetting) add(new ColorSetting("Цвет пыли", "dust_color", "Цвет радиуса явной пыли", 0xFF55FFFF))
            .visibleWhen(dustEnabled::get);
    public final BooleanSetting disorientEnabled = add(new BooleanSetting("Дезориентация", "disorient_enabled", true));
    public final ColorSetting disorientColor = (ColorSetting) add(new ColorSetting("Цвет дезориентации", "disorient_color", "Цвет радиуса дезориентации", 0xFFAA00AA))
            .visibleWhen(disorientEnabled::get);
    public final BooleanSetting godAuraEnabled = add(new BooleanSetting("Божья аура", "god_aura_enabled", true));
    public final ColorSetting godAuraColor = (ColorSetting) add(new ColorSetting("Цвет божьей ауры", "god_aura_color", "Цвет радиуса божьей ауры", 0xFFFFFF55))
            .visibleWhen(godAuraEnabled::get);
    public final BooleanSetting plastEnabled = add(new BooleanSetting("Пласт", "plast_enabled", true));
    public final ColorSetting plastColor = (ColorSetting) add(new ColorSetting("Цвет пласта", "plast_color", "Цвет контура и заливки пласта", 0xFFFFFFFF))
            .visibleWhen(plastEnabled::get);
    public final BooleanSetting freezeEnabled = add(new BooleanSetting("Снежок заморозки", "freeze_enabled", true));
    public final ColorSetting freezeColor = (ColorSetting) add(new ColorSetting("Цвет заморозки", "freeze_color", "Цвет радиуса снежка заморозки", 0xFF55FFFF))
            .visibleWhen(freezeEnabled::get);
    public final ColorSetting playerInsideColor = add(new ColorSetting("Игрок в радиусе", "player_inside_color", "Цвет, когда в зоне есть игрок", 0xFFFF3030));

    public FTHelper() {
        INSTANCE = this;
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            WorldRenderEvents.LAST.register(this::onRender3D);
            HudRenderCallback.EVENT.register(this::onRender2D);
            registered = true;
        }
    }

    @Override
    public void onTick() {
    }

    @Override
    protected void onDisable() {
    }

    // === 2D РЕНДЕР ===
    private void onRender2D(GuiGraphics ctx, net.minecraft.client.DeltaTracker tickCounter) {
    }

    // === 3D РЕНДЕР (ФОРМЫ И СНЕЖОК) ===
    private void onRender3D(WorldRenderContext context) {
        if (!isEnabled() || !isInGame()) return;

        PoseStack stack = context.matrixStack();
        Camera camera = context.camera();
        Vec3 camPos = camera.getPosition();

        ItemStack handStack = mc.player.getMainHandItem();
        Item heldItem = handStack.getItem();
        String itemName = handStack.getHoverName().getString().toLowerCase();
        BlockPos playerPos = mc.player.blockPosition();
        float tickDelta = context.tickCounter() == null ? 1.0f : context.tickCounter().getGameTimeDeltaPartialTick(true);
        Vec3 playerRenderPos = interpolatedPos(mc.player, tickDelta);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.lineWidth(2.0f);
        RenderSystem.setShader(CoreShaders.POSITION_COLOR);

        stack.pushPose();
        stack.translate(-camPos.x, -camPos.y, -camPos.z);

        // 2. Превью Пласта
        if (plastEnabled.get() && heldItem == Items.DRIED_KELP) {
            drawPlast(stack, playerPos, tickDelta);
        }

        // 3. Статичные Круги
        if (dustEnabled.get() && heldItem == Items.SUGAR && itemName.contains("пыль")) {
            Vec3 center = playerRenderPos;
            drawCircle(stack, center, 10, chooseAreaColor(dustColor.get(), hasPlayerInRadius(center, 10)));
        }

        if (disorientEnabled.get() && heldItem == Items.ENDER_EYE && itemName.contains("дезориентация")) {
            Vec3 center = playerRenderPos;
            drawCircle(stack, center, 10, chooseAreaColor(disorientColor.get(), hasPlayerInRadius(center, 10)));
        }

        if (godAuraEnabled.get() && heldItem == Items.PHANTOM_MEMBRANE && itemName.contains("божья аура")) {
            Vec3 center = playerRenderPos;
            drawCircle(stack, center, 2, chooseAreaColor(godAuraColor.get(), hasPlayerInRadius(center, 2)));
        }

        // 4. Снежок заморозки (Только точка падения!)
        if (freezeEnabled.get() && heldItem == Items.SNOWBALL && itemName.contains("заморозк")) {
            Vec3 hitPos = calculateSnowballHitPos(mc.player);
            if (hitPos != null) {
                drawCircle(stack, hitPos, 7.0, chooseAreaColor(freezeColor.get(), hasPlayerInRadius(hitPos, 7.0)));
            }
        }

        stack.popPose();

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // === ПРЕДИКТ ПОЛЕТА СНЕЖКА ===
    private Vec3 calculateSnowballHitPos(Player player) {
        double x = player.getX();
        double y = player.getEyeY() - 0.1;
        double z = player.getZ();

        float yaw = player.getYRot();
        float pitch = player.getXRot();

        double vx = -Mth.sin(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F);
        double vy = -Mth.sin(pitch * 0.017453292F);
        double vz = Mth.cos(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F);

        Vec3 velocity = new Vec3(vx, vy, vz).normalize().scale(1.5);

        for (int i = 0; i < 200; i++) {
            Vec3 currentPos = new Vec3(x, y, z);
            Vec3 nextPos = currentPos.add(velocity);

            ClipContext context = new ClipContext(currentPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
            HitResult hit = mc.level.clip(context);

            if (hit.getType() != HitResult.Type.MISS) {
                return hit.getLocation();
            }

            x = nextPos.x;
            y = nextPos.y;
            z = nextPos.z;

            velocity = velocity.scale(0.99);
            velocity = velocity.subtract(0, 0.03, 0);
        }
        return null;
    }

    // === МЕТОДЫ ОТРИСОВКИ ФОРМ ===
    private void drawBox(PoseStack stack, BlockPos min, BlockPos max, int color) {
        drawFilledBox(stack, min, max, toFillColor(color));
        drawWireBox(stack, min, max, color);
    }

    private void drawFilledBox(PoseStack stack, BlockPos min, BlockPos max, int color) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = stack.last().pose();

        float a = alpha(color);
        float r = red(color);
        float g = green(color);
        float b = blue(color);

        float x1 = min.getX(); float y1 = min.getY(); float z1 = min.getZ();
        float x2 = max.getX(); float y2 = max.getY(); float z2 = max.getZ();

        addQuad(buf, m, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r, g, b, a);
        addQuad(buf, m, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1, r, g, b, a);
        addQuad(buf, m, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, r, g, b, a);
        addQuad(buf, m, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r, g, b, a);
        addQuad(buf, m, x2, y1, z2, x2, y2, z2, x1, y2, z2, x1, y1, z2, r, g, b, a);
        addQuad(buf, m, x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1, r, g, b, a);

        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private void drawWireBox(PoseStack stack, BlockPos min, BlockPos max, int color) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = stack.last().pose();

        float a = alpha(color);
        float r = red(color);
        float g = green(color);
        float b = blue(color);

        float x1 = min.getX(); float y1 = min.getY(); float z1 = min.getZ();
        float x2 = max.getX(); float y2 = max.getY(); float z2 = max.getZ();

        addLine(buf, m, x1, y1, z1, x2, y1, z1, r, g, b, a);
        addLine(buf, m, x2, y1, z1, x2, y1, z2, r, g, b, a);
        addLine(buf, m, x2, y1, z2, x1, y1, z2, r, g, b, a);
        addLine(buf, m, x1, y1, z2, x1, y1, z1, r, g, b, a);

        addLine(buf, m, x1, y2, z1, x2, y2, z1, r, g, b, a);
        addLine(buf, m, x2, y2, z1, x2, y2, z2, r, g, b, a);
        addLine(buf, m, x2, y2, z2, x1, y2, z2, r, g, b, a);
        addLine(buf, m, x1, y2, z2, x1, y2, z1, r, g, b, a);

        addLine(buf, m, x1, y1, z1, x1, y2, z1, r, g, b, a);
        addLine(buf, m, x2, y1, z1, x2, y2, z1, r, g, b, a);
        addLine(buf, m, x2, y1, z2, x2, y2, z2, r, g, b, a);
        addLine(buf, m, x1, y1, z2, x1, y2, z2, r, g, b, a);

        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private void addQuad(BufferBuilder buf, Matrix4f m,
                         float x1, float y1, float z1,
                         float x2, float y2, float z2,
                         float x3, float y3, float z3,
                         float x4, float y4, float z4,
                         float r, float g, float b, float a) {
        buf.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        buf.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        buf.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
        buf.addVertex(m, x4, y4, z4).setColor(r, g, b, a);
    }

    private void addLine(BufferBuilder buf, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float b, float a) {
        buf.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        buf.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
    }

    private void drawPlast(PoseStack stack, BlockPos playerPos, float tickDelta) {
        if (isDiagonalPlastYaw(tickDelta)) {
            Vec3 look = interpolatedLookVector(tickDelta);
            drawDiagonalPlast(stack, playerPos, look.x >= 0.0 ? 1 : -1, look.z >= 0.0 ? 1 : -1);
            return;
        }

        Direction dir = resolvePlastDirection(tickDelta);
        BlockPos origin = playerPos;
        BlockPos min = null, max = null;

        switch (dir) {
            case NORTH -> { min = origin.offset(-2, 0, -4); max = origin.offset(3, 4, -2); }
            case SOUTH -> { min = origin.offset(-2, 0, 2); max = origin.offset(3, 4, 4); }
            case WEST  -> { min = origin.offset(-4, 0, -2); max = origin.offset(-2, 4, 3); }
            case EAST  -> { min = origin.offset(2, 0, -2); max = origin.offset(4, 4, 3); }
            case UP    -> { min = origin.offset(-2, 3, -2); max = origin.offset(3, 5, 3); }
            case DOWN  -> { min = origin.offset(-2, -5, -2); max = origin.offset(3, -3, 3); }
        }

        if (min != null) {
            drawBox(stack, min, max, chooseAreaColor(plastColor.get(), hasPlayerInBox(min, max)));
        }
    }

    private void drawDiagonalPlast(PoseStack stack, BlockPos origin, int sx, int sz) {
        List<BlockPos> cells = new ArrayList<>();
        double invSqrt2 = 1.0 / Math.sqrt(2.0);

        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double cx = dx + 0.5;
                double cz = dz + 0.5;
                double forward = (cx * sx + cz * sz) * invSqrt2;
                double lateral = (cx * -sz + cz * sx) * invSqrt2;

                if (forward >= 2.0 && forward <= 4.0 && lateral >= -2.0 && lateral <= 2.0) {
                    cells.add(origin.offset(dx, 0, dz));
                }
            }
        }

        boolean hasPlayerInside = false;
        for (BlockPos cell : cells) {
            if (hasPlayerInBox(cell, cell.offset(1, 4, 1))) {
                hasPlayerInside = true;
                break;
            }
        }

        int color = chooseAreaColor(plastColor.get(), hasPlayerInside);
        for (BlockPos cell : cells) {
            drawBox(stack, cell, cell.offset(1, 4, 1), color);
        }
    }

    private void drawCircle(PoseStack stack, Vec3 center, double radius, int color) {
        drawFilledCircle(stack, center, radius, toFillColor(color));
        drawWireCircle(stack, center, radius, color);
    }

    private void drawFilledCircle(PoseStack stack, Vec3 center, double radius, int color) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = stack.last().pose();

        float r = red(color);
        float g = green(color);
        float b = blue(color);
        float a = alpha(color);
        float y = (float) center.y + 0.1f;

        for (int i = 0; i < 48; i++) {
            double angle1 = (i * Math.PI * 2) / 48;
            double angle2 = ((i + 1) * Math.PI * 2) / 48;
            float x1 = (float) (center.x + Math.cos(angle1) * radius);
            float z1 = (float) (center.z + Math.sin(angle1) * radius);
            float x2 = (float) (center.x + Math.cos(angle2) * radius);
            float z2 = (float) (center.z + Math.sin(angle2) * radius);

            buf.addVertex(m, (float) center.x, y, (float) center.z).setColor(r, g, b, a);
            buf.addVertex(m, x1, y, z1).setColor(r, g, b, a);
            buf.addVertex(m, x2, y, z2).setColor(r, g, b, a);
        }

        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private void drawWireCircle(PoseStack stack, Vec3 center, double radius, int color) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.DEBUG_LINE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = stack.last().pose();

        float r = red(color);
        float g = green(color);
        float b = blue(color);
        float a = alpha(color);

        for (int i = 0; i <= 48; i++) {
            double angle = (i * Math.PI * 2) / 48;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            buf.addVertex(m, (float)x, (float)center.y + 0.1f, (float)z).setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private int chooseAreaColor(int normalColor, boolean hasPlayerInside) {
        return hasPlayerInside ? playerInsideColor.get() : normalColor;
    }

    private boolean hasPlayerInRadius(Vec3 center, double radius) {
        double radiusSq = radius * radius;
        for (Player player : mc.level.players()) {
            if (player == mc.player) continue;
            if (player.distanceToSqr(center) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    private Vec3 interpolatedPos(Player player, float tickDelta) {
        return new Vec3(
                Mth.lerp(tickDelta, player.xo, player.getX()),
                Mth.lerp(tickDelta, player.yo, player.getY()),
                Mth.lerp(tickDelta, player.zo, player.getZ())
        );
    }

    private Direction resolvePlastDirection(float tickDelta) {
        Vec3 look = interpolatedLookVector(tickDelta);
        double ax = Math.abs(look.x);
        double az = Math.abs(look.z);
        float pitch = Mth.lerp(tickDelta, mc.player.xRotO, mc.player.getXRot());

        if (pitch <= -60.0f) {
            return Direction.UP;
        }
        if (pitch >= 60.0f) {
            return Direction.DOWN;
        }
        if (ax >= az) {
            return look.x >= 0.0 ? Direction.EAST : Direction.WEST;
        }
        return look.z >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }

    private boolean isDiagonalPlastYaw(float tickDelta) {
        float pitch = Mth.lerp(tickDelta, mc.player.xRotO, mc.player.getXRot());
        if (Math.abs(pitch) >= 60.0f) {
            return false;
        }

        float yaw = Mth.wrapDegrees(Mth.lerp(tickDelta, mc.player.yRotO, mc.player.getYRot()));
        return isYawNearDiagonal(yaw, 45.0f)
                || isYawNearDiagonal(yaw, -45.0f)
                || isYawNearDiagonal(yaw, 135.0f)
                || isYawNearDiagonal(yaw, -135.0f);
    }

    private boolean isYawNearDiagonal(float yaw, float target) {
        float delta = Math.abs(Mth.wrapDegrees(yaw - target));
        return delta <= 20.0f;
    }

    private Vec3 interpolatedLookVector(float tickDelta) {
        float yaw = Mth.lerp(tickDelta, mc.player.yRotO, mc.player.getYRot());
        float pitch = Mth.lerp(tickDelta, mc.player.xRotO, mc.player.getXRot());
        float yawRad = yaw * 0.017453292F;
        float pitchRad = pitch * 0.017453292F;
        double x = -Mth.sin(yawRad) * Mth.cos(pitchRad);
        double y = -Mth.sin(pitchRad);
        double z = Mth.cos(yawRad) * Mth.cos(pitchRad);
        return new Vec3(x, y, z);
    }

    private boolean hasPlayerInBox(BlockPos min, BlockPos max) {
        double x1 = Math.min(min.getX(), max.getX());
        double y1 = Math.min(min.getY(), max.getY());
        double z1 = Math.min(min.getZ(), max.getZ());
        double x2 = Math.max(min.getX(), max.getX());
        double y2 = Math.max(min.getY(), max.getY());
        double z2 = Math.max(min.getZ(), max.getZ());

        for (Player player : mc.level.players()) {
            if (player == mc.player) continue;
            double x = player.getX();
            double y = player.getY();
            double z = player.getZ();
            if (x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2) {
                return true;
            }
        }
        return false;
    }

    private int toFillColor(int color) {
        int alpha = (color >>> 24) & 0xFF;
        if (alpha == 0) alpha = 255;
        return (color & 0x00FFFFFF) | (Math.min(alpha, 70) << 24);
    }

    private float red(int color) {
        return ((color >> 16) & 0xFF) / 255f;
    }

    private float green(int color) {
        return ((color >> 8) & 0xFF) / 255f;
    }

    private float blue(int color) {
        return (color & 0xFF) / 255f;
    }

    private float alpha(int color) {
        int alpha = (color >>> 24) & 0xFF;
        return (alpha == 0 ? 255 : alpha) / 255f;
    }

    // Проекция 3D -> 2D
    private static Vec3 projectToScreen(double x, double y, double z, Camera camera, float tickDelta) {
        Vec3 camPos = camera.getPosition();
        Vector4f pos = new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1.0f);

        Quaternionf rotation = new Quaternionf(camera.rotation()).conjugate();
        pos.rotate(rotation);

        if (pos.z >= 0) return null;

        GameRendererAccessor gameRendererAccessor = (GameRendererAccessor) mc.gameRenderer;
        double fov = gameRendererAccessor.invokeGetFov(camera, tickDelta, true);
        float halfFovTan = (float) Math.tan(Math.toRadians(fov) / 2.0);

        float screenWidth = mc.getWindow().getGuiScaledWidth();
        float screenHeight = mc.getWindow().getGuiScaledHeight();

        float scale = (screenHeight / 2.0f) / halfFovTan;

        float screenX = screenWidth / 2.0f + (pos.x / -pos.z) * scale;
        float screenY = screenHeight / 2.0f - (pos.y / -pos.z) * scale;

        if (screenX < -500 || screenX > screenWidth + 500 || screenY < -500 || screenY > screenHeight + 500) return null;

        return new Vec3(screenX, screenY, 0);
    }
}
