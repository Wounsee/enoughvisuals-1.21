package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.client.Globals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the EnoughVisuals mark to eligible avatar name tags at the 26.3
 * deferred-submit boundary. The vanilla font renders the small accent glyph;
 * the old immediate GuiGraphics/OpenGL overlay is not available in this stage.
 */
@Mixin(AvatarRenderer.class)
public abstract class NametagLogoMixin {
    @Unique
    private Component enough$originalNameTag;

    @Inject(method = "submitNameDisplay", at = @At("HEAD"))
    private void enough$appendLogo(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        enough$originalNameTag = null;
        if (state == null || state.nameTag == null || !Globals.nametagsEnabled()) {
            return;
        }

        String label = state.nameTag.getString();
        if (!enough$isEnoughAvatar(state, label)) {
            return;
        }

        enough$originalNameTag = state.nameTag;
        Component logo = Component.literal(" ◆")
                .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(Globals.LOGO_COLOR & 0xFFFFFF)));
        state.nameTag = state.nameTag.copy()
                .append(Component.literal(Globals.LOGO_SPACES))
                .append(logo);
    }

    @Inject(method = "submitNameDisplay", at = @At("RETURN"))
    private void enough$restoreNameTag(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        if (enough$originalNameTag != null && state != null) {
            state.nameTag = enough$originalNameTag;
        }
        enough$originalNameTag = null;
    }

    @Unique
    private boolean enough$isEnoughAvatar(AvatarRenderState state, String label) {
        if (Globals.findEnoughUser(label).found()) {
            return true;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return false;
        }

        Entity entity = client.level.getEntity(state.id);
        if (!(entity instanceof Player player)) {
            return "FakePlayer".equals(label);
        }

        String username = player.getName().getString();
        String uuid = player.getStringUUID();
        if (Globals.isEnoughUser(username) || Globals.isEnoughUuid(uuid)) {
            Globals.rememberVisibleAlias(label, username, uuid);
            return true;
        }
        return "FakePlayer".equals(label);
    }
}
