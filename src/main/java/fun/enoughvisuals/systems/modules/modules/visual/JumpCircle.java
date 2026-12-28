package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

@Register(name = "JumpCircle", id = "jump_circle", description = "Гравитационная линза при прыжке", category = Category.VISUAL)
public final class JumpCircle extends Module {
    private static JumpCircle INSTANCE;
    private static boolean renderEventRegistered;
    private final fun.enoughvisuals.port.JumpCircle renderer = new fun.enoughvisuals.port.JumpCircle();

    public JumpCircle() {
        INSTANCE = this;
        if (!renderEventRegistered) {
            LevelRenderEvents.COLLECT_SUBMITS.register(context -> JumpCircle.renderInWorld(context));
            renderEventRegistered = true;
        }
    }

    public static void onLocalPlayerJump() {
        JumpCircle module = INSTANCE;
        if (module == null || !module.isEnabled() || mc.player == null || mc.level == null
                || mc.player.getDeltaMovement().y <= 0.02) return;
        module.renderer.onJump();
    }

    @Override
    protected void onEnable() {
        renderer.enabled = true;
        renderer.clear();
    }

    @Override
    protected void onDisable() {
        renderer.enabled = false;
        renderer.clear();
    }

    public static void renderInWorld(LevelRenderContext context) {
        JumpCircle module = INSTANCE;
        if (module == null || !module.isEnabled() || context == null) return;
        module.renderer.onRender3D(new fun.enoughvisuals.port.Render3DEvent(
                context.poseStack(), context.submitNodeCollector(), 1.0F));
    }
}
