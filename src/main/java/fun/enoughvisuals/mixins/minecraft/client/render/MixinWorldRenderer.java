package fun.enoughvisuals.mixins.minecraft.client.render;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import fun.enoughvisuals.systems.modules.modules.visual.AtmoDawnFog;
import fun.enoughvisuals.systems.modules.modules.visual.AttackEffect;
import fun.enoughvisuals.systems.modules.modules.visual.MotionBlur;
import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import fun.enoughvisuals.systems.modules.modules.visual.SkyBox;
import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class MixinWorldRenderer {

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void enough$captureStableWorldMatrices(GraphicsResourceAllocator allocator, DeltaTracker tickCounter,
                                                    boolean renderBlockOutline, Camera camera,
                                                    GameRenderer gameRenderer, Matrix4f positionMatrix,
                                                    Matrix4f projectionMatrix, CallbackInfo ci) {
        AtmoDawnFog.captureWorldMatrices(positionMatrix, projectionMatrix);
        MotionBlur.captureWorldMatrices(positionMatrix, projectionMatrix);
        AttackEffect.captureWorldMatrices(positionMatrix, projectionMatrix);
    }

    @Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true)
    private void enough$customWorldClouds(FrameGraphBuilder frameGraphBuilder, Matrix4f positionMatrix, Matrix4f projectionMatrix,
                                          CloudStatus renderMode, Vec3 cameraPos, float ticks, int color,
                                          float cloudHeight, CallbackInfo ci) {
        if (SkyBox.active() != null) {
            ci.cancel();
        }
    }

    @Inject(method = "addWeatherPass", at = @At("HEAD"), cancellable = true)
    private void onRenderWeather(FrameGraphBuilder frameGraphBuilder, Vec3 pos, float tickDelta, FogParameters fog, CallbackInfo ci) {
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.weather.get()) {
            ci.cancel();
        }
    }
}
