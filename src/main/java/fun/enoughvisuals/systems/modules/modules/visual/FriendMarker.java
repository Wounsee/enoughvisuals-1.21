package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.friends.FriendRepo;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

@Register(
        name = "Friend Marker",
        id = "friend_marker",
        description = "Кристалл над друзьями",
        category = Category.VISUAL
)
public final class FriendMarker extends Module {
    private static FriendMarker INSTANCE;
    private static boolean renderEventRegistered;

    public final ColorSetting color = add(new ColorSetting(
            "Цвет", "color", "Цвет маркера друзей", 0xFF68D8FF
    ));

    public FriendMarker() {
        INSTANCE = this;
        if (!renderEventRegistered) {
            LevelRenderEvents.COLLECT_SUBMITS.register(FriendMarker::renderInWorld);
            renderEventRegistered = true;
        }
    }

    private static void renderInWorld(LevelRenderContext context) {
        FriendMarker module = INSTANCE;
        if (module == null || !module.isEnabled() || mc.player == null || mc.level == null
                || context == null || context.poseStack() == null || context.submitNodeCollector() == null) return;

        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        int argb = module.color.get();
        List<Segment> geometry = new ArrayList<>();
        for (Player player : mc.level.players()) {
            if (player == null || player == mc.player || !player.isAlive() || player.isRemoved()
                    || player.isInvisible() || player.isInvisibleTo(mc.player)
                    || camera.distanceToSqr(player.position()) > 96.0 * 96.0
                    || !FriendRepo.isFriend(player.getName().getString())) continue;
            double x = player.getX() - camera.x;
            double y = player.getY() + player.getBbHeight() + 0.24 - camera.y;
            double z = player.getZ() - camera.z;
            addDiamond(geometry, (float)x, (float)y, (float)z, 0.18F, argb);
        }
        if (!geometry.isEmpty()) {
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(),
                    RenderTypes.linesTranslucentNoDepthWrite(),
                    (pose, vertices) -> emit(pose.pose(), vertices, geometry));
        }
    }

    private static void addDiamond(List<Segment> out,float x,float y,float z,float radius,int color) {
        float topY = y + radius;
        float bottomY = y - radius;
        float[][] ring = {
                {x + radius, y, z}, {x, y, z + radius},
                {x - radius, y, z}, {x, y, z - radius}
        };
        for (int i=0;i<4;i++) {
            float[] a=ring[i], b=ring[(i+1)&3];
            out.add(new Segment(x,topY,z,a[0],a[1],a[2],color));
            out.add(new Segment(x,bottomY,z,a[0],a[1],a[2],color));
            out.add(new Segment(a[0],a[1],a[2],b[0],b[1],b[2],color));
        }
    }

    private static void emit(Matrix4f matrix, VertexConsumer vertices, List<Segment> geometry) {
        for (Segment segment : geometry) {
            vertices.addVertex(matrix,segment.x1,segment.y1,segment.z1).setColor(segment.color);
            vertices.addVertex(matrix,segment.x2,segment.y2,segment.z2).setColor(segment.color);
        }
    }

    private record Segment(float x1,float y1,float z1,float x2,float y2,float z2,int color) {
    }
}
