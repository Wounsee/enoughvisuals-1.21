package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.systems.modules.modules.visual.HitRange;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class HitRangeCircleRenderer {
    private static final RenderType.CompositeRenderType DEBUG_LINES = makeLayer(VertexFormat.Mode.DEBUG_LINES);
    private static final RenderType.CompositeRenderType DEBUG_QUADS = makeLayer(VertexFormat.Mode.QUADS);
    private static final RenderType.CompositeRenderType TRIANGLES = makeLayer(VertexFormat.Mode.TRIANGLES);

    private static final List<Angle> angles = new ArrayList<>();

    static {
        computeAngles();
    }

    private HitRangeCircleRenderer() {
    }

    public static void drawCircle(PoseStack matrices, MultiBufferSource vertexConsumers, PlayerRenderState state) {
        HitRange config = HitRange.getInstance();
        if (config == null || !config.isEnabled()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        Vec3 entityPos = new Vec3(state.x, state.y, state.z);

        int color = config.color.get();
        if (config.randomColors.get()) {
            color = state.name.hashCode() | 0xFF000000;
        } else if (
                config.colorWhenInRange.get()
                        && state.id != player.getId()
                        && entityPos.closerThan(player.position(), config.radius.get())
        ) {
            color = config.inRangeColor.get();
        }

        float dy = (state.isDiscrete ? 0.125f : 0.0f) + config.height.get().floatValue();

        HitRange.Mode mode = config.mode();
        RenderType layer = switch (mode) {
            case LINE -> DEBUG_LINES;
            case THICK -> DEBUG_QUADS;
            case FILLED -> TRIANGLES;
        };

        VertexConsumer vertices = vertexConsumers.getBuffer(layer);

        matrices.pushPose();
        switch (mode) {
            case LINE -> drawCircleLines(matrices, vertices, dy, color);
            case THICK -> drawCircleQuad(matrices, vertices, dy, color);
            case FILLED -> drawCircleTriangles(matrices, vertices, dy, color);
        }
        matrices.popPose();
    }

    private static void drawCircleLines(PoseStack matrices, VertexConsumer vertices, float dy, int argb) {
        Matrix4f positionMatrix = matrices.last().pose();

        int n = angles.size();
        for (int i = 0; i < n; i++) {
            Angle a = angles.get(i);
            Angle b = angles.get((i + 1) % n);
            vertices.addVertex(positionMatrix, a.dx, dy, a.dz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
            vertices.addVertex(positionMatrix, b.dx, dy, b.dz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
        }
    }

    private static void drawCircleQuad(PoseStack matrices, VertexConsumer vertices, float dy, int argb) {
        Matrix4f positionMatrix = matrices.last().pose();

        for (int i = 1; i < angles.size() + 1; i++) {
            Angle angle = angles.get(i % angles.size());
            Angle prevAngle = angles.get(i - 1);

            vertices.addVertex(positionMatrix, prevAngle.dx, dy, prevAngle.dz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
            vertices.addVertex(positionMatrix, prevAngle.farDx, dy, prevAngle.farDz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
            vertices.addVertex(positionMatrix, angle.farDx, dy, angle.farDz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
            vertices.addVertex(positionMatrix, angle.dx, dy, angle.dz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
        }
    }

    private static void drawCircleTriangles(PoseStack matrices, VertexConsumer vertices, float dy, int argb) {
        Matrix4f positionMatrix = matrices.last().pose();

        int n = angles.size();
        for (int i = 0; i < n; i++) {
            Angle a = angles.get(i);
            Angle b = angles.get((i + 1) % n);
            vertices.addVertex(positionMatrix, 0.0f, dy, 0.0f).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
            vertices.addVertex(positionMatrix, a.dx, dy, a.dz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
            vertices.addVertex(positionMatrix, b.dx, dy, b.dz).setColor(argb).setNormal(matrices.last(), 0.0f, 0.0f, 0.0f);
        }
    }

    public static void computeAngles() {
        angles.clear();
        HitRange config = HitRange.getInstance();
        if (config == null) return;

        int segments = Math.max(3, config.circleSegments.get().intValue());
        float radius = config.radius.get().floatValue();
        HitRange.Mode mode = config.mode();

        if (mode == HitRange.Mode.THICK) {
            float thickness = Math.max(0.001f, config.thickness.get().floatValue());
            for (int i = 0; i < segments; i++) {
                float angle = 2.0f * Mth.PI * ((float) i / segments);
                float inner = radius - (thickness / 2.0f);
                float outer = inner + thickness;

                float dx = inner * Mth.sin(angle);
                float dz = inner * Mth.cos(angle);

                float farDx = outer * Mth.sin(angle);
                float farDz = outer * Mth.cos(angle);

                angles.add(new Angle(dx, dz, farDx, farDz));
            }
        } else {
            for (int i = 0; i < segments; i++) {
                float angle = 2.0f * Mth.PI * ((float) i / segments);
                float dx = radius * Mth.sin(angle);
                float dz = radius * Mth.cos(angle);

                angles.add(new Angle(dx, dz));
            }
        }
    }

    private static RenderType.CompositeRenderType makeLayer(VertexFormat.Mode mode) {
        String name = "enough_hitrange_" + mode.name().toLowerCase(Locale.ROOT);

        return RenderType.create(
                name,
                DefaultVertexFormat.POSITION_COLOR,
                mode,
                1536,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.CULL)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setOverlayState(RenderStateShard.OVERLAY)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false)
        );
    }

    private record Angle(float dx, float dz, float farDx, float farDz) {
        Angle(float dx, float dz) {
            this(dx, dz, 0.0f, 0.0f);
        }
    }
}
