package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Legacy immediate crystal meshes are inactive until ported to the 26.3
 * deferred submit API. Target selection and interpolation remain available.
 */
public final class CrystalRenderer {
    private CrystalRenderer() {
    }

    public static void render(PoseStack matrices, LivingEntity entity, float alpha,
                              float partialTicks, int colorA, int colorB,
                              float glowStrength, int shardCount, boolean throughWalls) {
    }

    public static void renderMarkerAboveHead(PoseStack matrices, LivingEntity entity, float alpha,
                                             float partialTicks, int colorA, int colorB,
                                             float glowStrength, float scale) {
    }

    public static Vec3 interpolatePos(LivingEntity entity, float partialTicks) {
        return new Vec3(
                Mth.lerp(partialTicks, entity.xo, entity.getX()),
                Mth.lerp(partialTicks, entity.yo, entity.getY()),
                Mth.lerp(partialTicks, entity.zo, entity.getZ())
        );
    }

    public static int mixColor(int colorA, int colorB, float amount) {
        float t = Mth.clamp(amount, 0.0F, 1.0F);
        int r = (int) (((colorA >> 16) & 255) + (((colorB >> 16) & 255) - ((colorA >> 16) & 255)) * t);
        int g = (int) (((colorA >> 8) & 255) + (((colorB >> 8) & 255) - ((colorA >> 8) & 255)) * t);
        int bl = (int) ((colorA & 255) + ((colorB & 255) - (colorA & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
