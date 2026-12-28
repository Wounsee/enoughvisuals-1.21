package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.systems.friends.FriendRepo;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

@Register(
        name = "Friend Marker",
        id = "friend_marker",
        description = "Кристалл над друзьями",
        category = Category.VISUAL
)
public class FriendMarker extends Module {

    private static FriendMarker INSTANCE;
    private static boolean renderEventRegistered;

    public final ColorSetting color = add(new ColorSetting(
            "Цвет",
            "color",
            "Цвет маркера друзей",
            0xFF68D8FF
    ));

    public FriendMarker() {
        INSTANCE = this;
        if (!renderEventRegistered) {
            LevelRenderEvents.COLLECT_SUBMITS.register(FriendMarker::renderInWorld);
            renderEventRegistered = true;
        }
    }

    public static void renderInWorld(LevelRenderContext context) {
        FriendMarker module = INSTANCE;
        if (module == null || !module.isEnabled() || context == null || mc.player == null || mc.level == null
                || mc.gameRenderer == null) return;

        PoseStack poseStack = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        if (poseStack == null || collector == null) return;

        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        int argb = module.color.get();
        int red = (argb >> 16) & 255;
        int green = (argb >> 8) & 255;
        int blue = argb & 255;
        int alpha = (argb >>> 24) & 255;
        alpha = alpha == 0 ? 220 : alpha;

        for (Player player : mc.level.players()) {
            if (player == null || player == mc.player || !player.isAlive() || player.isRemoved()) continue;
            if (player.isInvisible() || player.isInvisibleTo(mc.player)) continue;
            if (!FriendRepo.isFriend(player.getName().getString())) continue;

            double x = Mth.lerp(partialTick, player.xo, player.getX()) - camera.x;
            double y = Mth.lerp(partialTick, player.yo, player.getY()) + player.getBbHeight() + 0.38 - camera.y;
            double z = Mth.lerp(partialTick, player.zo, player.getZ()) - camera.z;
            if (x * x + y * y + z * z > 96.0 * 96.0) continue;

            poseStack.pushPose();
            poseStack.translate(x, y, z);
            collector.submitCustomGeometry(poseStack, RenderTypes.linesTranslucentNoDepthWrite(),
                    (pose, buffer) -> emitMarker(pose, buffer, red, green, blue, alpha));
            poseStack.popPose();
        }
    }

    private static void emitMarker(PoseStack.Pose pose, VertexConsumer buffer,
                                   int red, int green, int blue, int alpha) {
        var matrix = pose.pose();
        float halfWidth = 0.15f;
        float height = 0.28f;
        line(buffer, matrix, 0f, height, 0f, halfWidth, height * 0.5f, 0f, red, green, blue, alpha);
        line(buffer, matrix, 0f, height, 0f, -halfWidth, height * 0.5f, 0f, red, green, blue, alpha);
        line(buffer, matrix, 0f, height, 0f, 0f, height * 0.5f, halfWidth, red, green, blue, alpha);
        line(buffer, matrix, 0f, height, 0f, 0f, height * 0.5f, -halfWidth, red, green, blue, alpha);
        line(buffer, matrix, halfWidth, height * 0.5f, 0f, 0f, 0f, 0f, red, green, blue, alpha);
        line(buffer, matrix, -halfWidth, height * 0.5f, 0f, 0f, 0f, 0f, red, green, blue, alpha);
        line(buffer, matrix, 0f, height * 0.5f, halfWidth, 0f, 0f, 0f, red, green, blue, alpha);
        line(buffer, matrix, 0f, height * 0.5f, -halfWidth, 0f, 0f, 0f, red, green, blue, alpha);
    }

    private static void line(VertexConsumer buffer, org.joml.Matrix4f matrix,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             int red, int green, int blue, int alpha) {
        buffer.addVertex(matrix, x1, y1, z1).setColor(red, green, blue, alpha)
                .setNormal(0f, 1f, 0f).setLineWidth(1.8f);
        buffer.addVertex(matrix, x2, y2, z2).setColor(red, green, blue, alpha)
                .setNormal(0f, 1f, 0f).setLineWidth(1.8f);
    }
}
