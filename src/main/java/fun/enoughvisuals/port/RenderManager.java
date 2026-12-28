package fun.enoughvisuals.port;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class RenderManager {
    private RenderManager() { }
    public static void invoke76(PoseStack matrices, float x, float y, float z) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        matrices.translate(x - camera.x, y - camera.y, z - camera.z);
    }
}
