package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

@Register(name = "ChinaHat", id = "china_hat", description = "Шляпа мелстроя", category = Category.VISUAL)
public final class ChinaHat extends Module {
    private final fun.enoughvisuals.port.ChinaHat renderer = new fun.enoughvisuals.port.ChinaHat();

    public ChinaHat() {
        fun.enoughvisuals.port.VisualPortRegistry.chinaHat = renderer;
    }

    @Override
    protected void onEnable() {
        renderer.enabled = true;
        renderer.onEnable();
    }

    @Override
    protected void onDisable() {
        renderer.onDisable();
        renderer.enabled = false;
    }

    public static void renderForPlayer(AvatarRenderState state, PlayerModel model,
                                       PoseStack matrices, SubmitNodeCollector buffers, int light) {
        fun.enoughvisuals.port.ChinaHat.renderForPlayer(state, model, matrices, buffers, light);
    }
}
