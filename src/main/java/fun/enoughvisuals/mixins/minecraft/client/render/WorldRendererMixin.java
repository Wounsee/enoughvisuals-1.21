package fun.enoughvisuals.mixins.minecraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.HitRange;
import fun.enoughvisuals.utils.render.HitRangeCircleRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererMixin {

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void enough$drawHitRangeSelf(
            PoseStack poseStack,
            LevelRenderState levelRenderState,
            SubmitNodeCollector submitNodeCollector,
            CallbackInfo ci
    ) {
        HitRange config = HitRange.getInstance();
        if (config == null || !config.isEnabled() || !config.showSelf.get()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || levelRenderState.cameraRenderState == null
                || levelRenderState.cameraRenderState.pos == null) {
            return;
        }

        int playerId = client.player.getId();
        AvatarRenderState playerState = null;
        for (var entityState : levelRenderState.entityRenderStates) {
            if (entityState instanceof AvatarRenderState avatarState && avatarState.id == playerId) {
                playerState = avatarState;
                break;
            }
        }
        if (playerState == null) {
            return;
        }

        Vec3 cameraPos = levelRenderState.cameraRenderState.pos;
        poseStack.pushPose();
        try {
            poseStack.translate(
                    playerState.x - cameraPos.x,
                    playerState.y - cameraPos.y,
                    playerState.z - cameraPos.z
            );
            HitRangeCircleRenderer.drawCircle(poseStack, submitNodeCollector, playerState);
        } finally {
            poseStack.popPose();
        }
    }
}
