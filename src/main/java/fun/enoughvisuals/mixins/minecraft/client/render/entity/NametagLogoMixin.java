package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the EnoughVisuals marker to matching avatar name tags at the 26.3
 * deferred name-display submission boundary. The render state is restored
 * immediately after submission so it remains safe to reuse.
 */
@Mixin(AvatarRenderer.class)
public abstract class NametagLogoMixin {
    @Inject(method = "submitNameDisplay", at = @At("HEAD"))
    private void enough$appendLogo(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci,
            @Share("enough$originalNameTag") LocalRef<Component> originalNameTag
    ) {
        Component nameTag = state.nameTag;
        originalNameTag.set(nameTag);
        if (!Globals.nametagsEnabled() || nameTag == null) {
            return;
        }

        String label = nameTag.getString();
        if (!enough$isLogoTarget(label, state)) {
            return;
        }

        Component marker = Component.literal("  ✦")
                .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(Globals.LOGO_COLOR & 0x00FFFFFF)));
        state.nameTag = nameTag.copy().append(marker);
    }

    @Inject(method = "submitNameDisplay", at = @At("RETURN"))
    private void enough$restoreNameTag(
            AvatarRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci,
            @Share("enough$originalNameTag") LocalRef<Component> originalNameTag
    ) {
        state.nameTag = originalNameTag.get();
        originalNameTag.set(null);
    }

    private static boolean enough$isLogoTarget(String label, AvatarRenderState state) {
        if (Globals.findEnoughUser(label).found()) {
            return true;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return false;
        }

        Entity entity = client.level.getEntity(state.id);
        if (!(entity instanceof Player player)) {
            return false;
        }

        String profileName = player.getName().getString();
        String profileUuid = player.getStringUUID();
        if (Globals.isEnoughUser(profileName) || Globals.isEnoughUuid(profileUuid)) {
            Globals.rememberVisibleAlias(label, profileName, profileUuid);
            return true;
        }
        return false;
    }
}
