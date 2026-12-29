package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

@Register(name = "MotionBlur", id = "motion_blur", description = "Кинематографичное размытие при движении камеры", category = Category.VISUAL)
public final class MotionBlur extends Module {
    private static MotionBlur INSTANCE;
    private static final Matrix4f LAST_POSITION = new Matrix4f();
    private static final Matrix4f LAST_PROJECTION = new Matrix4f();
    private static boolean matricesReady;
    private static long lastFrameNanos;
    private final fun.enoughvisuals.port.MotionBlur ported = new fun.enoughvisuals.port.MotionBlur();
    public final SliderSetting smoothness = add(new SliderSetting("Плавность", "smoothness", "", 0.68, 0.0, 1.0, 0.01));

    public MotionBlur() { INSTANCE = this; }
    public static MotionBlur active() { return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null; }
    public float smoothness() { return smoothness.get().floatValue(); }

    @Override
    protected void onEnable() {
        ported.plavnost.invoke(smoothness());
        ported.onEnable();
    }

    @Override
    protected void onDisable() {
        ported.onDisable();
        matricesReady = false;
        lastFrameNanos = 0L;
    }

    public static void captureWorldMatrices(Matrix4f position, Matrix4f projection) {
        if (active() == null || position == null || projection == null) return;
        LAST_POSITION.set(position);
        LAST_PROJECTION.set(projection);
        matricesReady = true;
    }

    public static void renderExact() {
        // The 1.21 raw-GL framebuffer pass is inactive until reimplemented as a 26.3 render-graph node.
    }
}
