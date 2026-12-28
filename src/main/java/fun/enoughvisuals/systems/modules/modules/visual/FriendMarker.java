package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.friends.FriendRepo;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

@Register(
        name = "Friend Marker",
        id = "friend_marker",
        description = "Кристалл над друзьями",
        category = Category.VISUAL
)
public class FriendMarker extends Module {

    private static FriendMarker INSTANCE;

    public final ColorSetting color = add(new ColorSetting(
            "Цвет",
            "color",
            "Цвет маркера друзей",
            0xFF68D8FF
    ));

    public FriendMarker() {
        INSTANCE = this;
    }

    public static void renderInWorld(LevelRenderContext context) {
        FriendMarker module = INSTANCE;
        if (module == null || !module.isEnabled() || mc.player == null || mc.level == null
                || mc.gameRenderer == null || context == null) {
            return;
        }

        PoseStack poseStack = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        if (poseStack == null || collector == null) return;

        float tickDelta = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        int colorA = module.color.get();
        int red = (colorA >> 16) & 0xFF;
        int green = (colorA >> 8) & 0xFF;
        int blue = colorA & 0xFF;
        int fillAlpha = (colorA >>> 24) == 0 ? 145 : Math.min(190, colorA >>> 24);
        int lineAlpha = Math.min(255, fillAlpha + 55);

        for (Player player : mc.level.players()) {
            if (player == null || player == mc.player) continue;
            if (!player.isAlive() || player.isRemoved()) continue;
            if (player.isInvisible() || player.isInvisibleTo(mc.player)) continue;
            if (!FriendRepo.isFriend(player.getName().getString())) continue;

            double x = player.xo + (player.getX() - player.xo) * tickDelta - camera.x;
            double y = player.yo + (player.getY() - player.yo) * tickDelta - camera.y
                    + player.getBbHeight() + 0.12;
            double z = player.zo + (player.getZ() - player.zo) * tickDelta - camera.z;
            if (x * x + y * y + z * z > 96.0 * 96.0) continue;

            poseStack.pushPose();
            poseStack.translate(x, y, z);
            List<ColoredPoint> fill = buildCrystal();
            List<ColoredEdge> edges = buildEdges();

            collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(),
                    (pose, buffer) -> emitCrystal(pose.pose(), buffer, fill, red, green, blue, fillAlpha));
            collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(),
                    (pose, buffer) -> emitEdges(pose.pose(), buffer, edges, red, green, blue, lineAlpha));
            poseStack.popPose();
        }
    }

    private static List<ColoredPoint> buildCrystal() {
        List<ColoredPoint> points = new ArrayList<>(24);
        float[][] top = {{0, 0.55f, 0}, {0.32f, 0.24f, 0}, {0, 0.24f, 0.32f},
                {-0.32f, 0.24f, 0}, {0, 0.24f, -0.32f}};
        float[][] bottom = {{0, -0.08f, 0}, {0.32f, 0.24f, 0}, {0, 0.24f, 0.32f},
                {-0.32f, 0.24f, 0}, {0, 0.24f, -0.32f}};
        for (int i = 1; i <= 4; i++) {
            int next = i == 4 ? 1 : i + 1;
            points.add(new ColoredPoint(top[0][0], top[0][1], top[0][2]));
            points.add(new ColoredPoint(top[i][0], top[i][1], top[i][2]));
            points.add(new ColoredPoint(top[next][0], top[next][1], top[next][2]));
            points.add(new ColoredPoint(bottom[0][0], bottom[0][1], bottom[0][2]));
            points.add(new ColoredPoint(bottom[next][0], bottom[next][1], bottom[next][2]));
            points.add(new ColoredPoint(bottom[i][0], bottom[i][1], bottom[i][2]));
        }
        return points;
    }

    private static List<ColoredEdge> buildEdges() {
        List<ColoredEdge> edges = new ArrayList<>(12);
        float[][] ring = {{0.32f, 0.24f, 0}, {0, 0.24f, 0.32f}, {-0.32f, 0.24f, 0}, {0, 0.24f, -0.32f}};
        float[] top = {0, 0.55f, 0};
        float[] bottom = {0, -0.08f, 0};
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            edges.add(new ColoredEdge(top, ring[i]));
            edges.add(new ColoredEdge(bottom, ring[i]));
            edges.add(new ColoredEdge(ring[i], ring[next]));
        }
        return edges;
    }

    private static void emitCrystal(Matrix4f matrix, VertexConsumer buffer, List<ColoredPoint> points,
                                    int red, int green, int blue, int alpha) {
        for (ColoredPoint point : points) {
            buffer.addVertex(matrix, point.x, point.y, point.z).setColor(red, green, blue, alpha);
        }
    }

    private static void emitEdges(Matrix4f matrix, VertexConsumer buffer, List<ColoredEdge> edges,
                                  int red, int green, int blue, int alpha) {
        for (ColoredEdge edge : edges) {
            buffer.addVertex(matrix, edge.a[0], edge.a[1], edge.a[2])
                    .setColor(red, green, blue, alpha)
                    .setNormal(0.0f, 1.0f, 0.0f)
                    .setLineWidth(2.0f);
            buffer.addVertex(matrix, edge.b[0], edge.b[1], edge.b[2])
                    .setColor(red, green, blue, alpha)
                    .setNormal(0.0f, 1.0f, 0.0f)
                    .setLineWidth(2.0f);
        }
    }

    private record ColoredPoint(float x, float y, float z) {
    }

    private record ColoredEdge(float[] a, float[] b) {
    }
}
