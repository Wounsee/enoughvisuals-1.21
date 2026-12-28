package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import fun.enoughvisuals.systems.modules.modules.client.Globals;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the EnoughVisuals marker directly to the player name-tag component.
 * The deferred submit API then owns text extraction and ordering; no GUI context,
 * immediate buffer flush, or direct GL state changes are needed.
 */
@Mixin(AvatarRenderer.class)
public abstract class NametagLogoMixin {
    @Unique
    private Component enough$originalNameTag;

    @Inject(method = "submitNameDisplay", at = @At("HEAD"))
    private void enough$appendLogo(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        enough$originalNameTag = null;
        if (!Globals.nametagsEnabled() || state.nameTag == null
                || !Globals.findEnoughUser(state.nameTag.getString()).found()) {
            return;
        }

        enough$originalNameTag = state.nameTag;
        Component marker = Component.literal("  ✦").setStyle(
                Style.EMPTY.withColor(TextColor.fromRgb(Globals.LOGO_COLOR & 0x00FFFFFF)).withBold(true)
        );
        state.nameTag = state.nameTag.copy().append(marker);
    }

    @Inject(method = "submitNameDisplay", at = @At("RETURN"))
    private void enough$restoreNameTag(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci
    ) {
        if (enough$originalNameTag != null) {
            state.nameTag = enough$originalNameTag;
        }
        enough$originalNameTag = null;
    }
}
