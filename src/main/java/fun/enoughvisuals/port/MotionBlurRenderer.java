package fun.enoughvisuals.port;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * Compatibility surface for the former immediate framebuffer motion-blur pass.
 * Minecraft 26.3 moved post-processing into the render graph; preserve the
 * settings data contract until this effect is implemented as a render-graph node.
 */
public final class MotionBlurRenderer implements AutoCloseable {
    private static final MotionBlurRenderer INSTANCE = new MotionBlurRenderer();

    private MotionBlurRenderer() {
    }

    public static MotionBlurRenderer getINSTANCE() {
        return INSTANCE;
    }

    public void invoke3() {
    }

    public void invoke(Minecraft client, Camera camera, Matrix4f view, Matrix4f projection,
                       MotionBlurRendererState2 settings) {
    }

    @Override
    public void close() {
    }

    public static final class MotionBlurRendererState2 {
        public float floatValue = 0.72F;
        public float floatValue2 = 1.05F;
        public int intValue = 7;
        public float floatValue3 = 34.0F;
        public float floatValue4 = 0.54F;
        public float floatValue5 = 0.58F;
        public float floatValue6 = 0.72F;
        public float floatValue7 = 2.25F;
        public float floatValue8 = 0.42F;
    }
}
