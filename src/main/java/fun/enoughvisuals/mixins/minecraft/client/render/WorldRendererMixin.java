package fun.enoughvisuals.mixins.minecraft.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.visual.HitRange;
import fun.enoughvisuals.utils.render.HitRangeCircleRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererMixin {

    @Shadow @Final private RenderBuffers renderBuffers;
    @Shadow @Final private EntityRenderDispatcher entityRenderDispatcher;

    @Inject(method = "renderEntities", at = @At(value = "TAIL"))
    private void enough$drawHitRangeSelf(
            PoseStack matrices,
            MultiBufferSource.BufferSource immediate,
            Camera camera,
            DeltaTracker tickCounter,
            List<Entity> entities,
            CallbackInfo ci
    ) {
        HitRange config = HitRange.getInstance();
        if (config == null || !config.isEnabled() || !config.showSelf.get()) {
            return;
        }

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        float tickDelta = tickCounter.getGameTimeDeltaPartialTick(false);
        double px = Mth.lerp(tickDelta, player.xOld, player.getX());
        double py = Mth.lerp(tickDelta, player.yOld, player.getY());
        double pz = Mth.lerp(tickDelta, player.zOld, player.getZ());

        Vec3 playerPos = new Vec3(px, py, pz).subtract(camera.getPosition());

        EntityRenderer<? super LocalPlayer, ?> renderer = this.entityRenderDispatcher.getRenderer(player);
        PlayerRenderState state = (PlayerRenderState) renderer.createRenderState(player, tickDelta);

        matrices.pushPose();
        matrices.translate(playerPos.x, playerPos.y, playerPos.z);
        MultiBufferSource vertexConsumers = this.renderBuffers.bufferSource();
        HitRangeCircleRenderer.drawCircle(matrices, vertexConsumers, state);
        matrices.popPose();
    }
}
