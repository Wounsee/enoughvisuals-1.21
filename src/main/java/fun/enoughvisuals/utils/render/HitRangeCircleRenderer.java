package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.modules.modules.visual.HitRange;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class HitRangeCircleRenderer {
    private static final RenderType QUADS = RenderType.create(
            "enough_hitrange_quads",
            RenderSetup.builder(RenderPipelines.DEBUG_QUADS).createRenderSetup()
    );
    private static final RenderType TRIANGLE_FAN = RenderType.create(
            "enough_hitrange_filled",
            RenderSetup.builder(RenderPipelines.DEBUG_TRIANGLE_FAN).createRenderSetup()
    );

    private static final List<Angle> angles = new ArrayList<>();

    static {
        computeAngles();
    }

    private HitRangeCircleRenderer() {
    }

    public static void drawCircle(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state) {
        HitRange config = HitRange.getInstance();
        if (config == null || !config.isEnabled() || state == null) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        Vec3 entityPos = new Vec3(state.x, state.y, state.z);
        int color = config.color.get();
        if (config.randomColors.get()) {
            color = (state.nameTag == null ? 0 : state.nameTag.getString().hashCode()) | 0xFF000000;
        } else if (config.colorWhenInRange.get()
                && state.id != player.getId()
                && entityPos.closerThan(player.position(), config.radius.get())) {
            color = config.inRangeColor.get();
        }

        float y = (state.isDiscrete ? 0.125f : 0.0f) + config.height.get().floatValue();
        final int circleColor = color;
        HitRange.Mode mode = config.mode();

        poseStack.pushPose();
        try {
            if (mode == HitRange.Mode.FILLED) {
                collector.submitCustomGeometry(poseStack, TRIANGLE_FAN,
                        (pose, vertices) -> drawCircleTriangles(pose.pose(), vertices, y, circleColor));
            } else if (mode == HitRange.Mode.THICK) {
                collector.submitCustomGeometry(poseStack, QUADS,
                        (pose, vertices) -> drawCircleQuad(pose.pose(), vertices, y, circleColor));
            } else {
                collector.submitCustomGeometry(poseStack, QUADS,
                        (pose, vertices) -> drawCircleLines(pose.pose(), vertices, y, circleColor));
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawCircleLines(Matrix4f matrix, VertexConsumer vertices, float y, int argb) {
        final float halfWidth = 0.006F;
        int n = angles.size();
        for (int i = 0; i < n; i++) {
            Angle a = angles.get(i);
            Angle b = angles.get((i + 1) % n);
            float dx = b.dx - a.dx;
            float dz = b.dz - a.dz;
            float length = (float) Math.sqrt(dx * dx + dz * dz);
            if (length < 1.0E-6F) continue;
            float nx = -dz / length * halfWidth;
            float nz = dx / length * halfWidth;

            vertex(vertices, matrix, a.dx + nx, y, a.dz + nz, argb);
            vertex(vertices, matrix, a.dx - nx, y, a.dz - nz, argb);
            vertex(vertices, matrix, b.dx - nx, y, b.dz - nz, argb);
            vertex(vertices, matrix, b.dx + nx, y, b.dz + nz, argb);
        }
    }

    private static void drawCircleQuad(Matrix4f matrix, VertexConsumer vertices, float y, int argb) {
        for (int i = 1; i < angles.size() + 1; i++) {
            Angle current = angles.get(i % angles.size());
            Angle previous = angles.get(i - 1);
            vertex(vertices, matrix, previous.dx, y, previous.dz, argb);
            vertex(vertices, matrix, previous.farDx, y, previous.farDz, argb);
            vertex(vertices, matrix, current.farDx, y, current.farDz, argb);
            vertex(vertices, matrix, current.dx, y, current.dz, argb);
        }
    }

    private static void drawCircleTriangles(Matrix4f matrix, VertexConsumer vertices, float y, int argb) {
        if (angles.isEmpty()) return;
        vertex(vertices, matrix, 0.0F, y, 0.0F, argb);
        for (Angle angle : angles) {
            vertex(vertices, matrix, angle.dx, y, angle.dz, argb);
        }
        Angle first = angles.get(0);
        vertex(vertices, matrix, first.dx, y, first.dz, argb);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix,
                               float x, float y, float z, int argb) {
        vertices.addVertex(matrix, x, y, z).setColor(argb);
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
                angles.add(new Angle(
                        inner * Mth.sin(angle), inner * Mth.cos(angle),
                        outer * Mth.sin(angle), outer * Mth.cos(angle)));
            }
        } else {
            for (int i = 0; i < segments; i++) {
                float angle = 2.0f * Mth.PI * ((float) i / segments);
                angles.add(new Angle(radius * Mth.sin(angle), radius * Mth.cos(angle)));
            }
        }
    }

    private record Angle(float dx, float dz, float farDx, float farDz) {
        Angle(float dx, float dz) {
            this(dx, dz, 0.0f, 0.0f);
        }
    }
}
