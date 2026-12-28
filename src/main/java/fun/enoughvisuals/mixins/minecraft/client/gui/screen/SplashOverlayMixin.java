package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.utils.render.RenderUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.io.InputStream;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

@Mixin(LoadingOverlay.class)
public abstract class SplashOverlayMixin {
    private static final int BACKGROUND = 0xFF0C0D10;
    private static final int SPLASH_LOGO_SIZE = 512;
    private static final ResourceLocation SPLASH_LOGO = ResourceLocation.fromNamespaceAndPath("enough", "splash/logo_glyph");

    @Shadow private float currentProgress;
    @Shadow private long fadeOutStart;
    @Shadow private long fadeInStart;
    @Unique private float enoughvisuals$displayedProgress;
    @Unique private long enoughvisuals$lastFrameTime = -1L;

    @Inject(method = "registerTextures", at = @At("TAIL"))
    private static void enoughvisuals$prepareLogo(TextureManager textureManager, CallbackInfo ci) {
        // Rasterize the alpha distance channel of the exact F002/LOGO atlas
        // once. This preserves the menu glyph while avoiding the custom MSDF
        // shader, which is intentionally unavailable during the first reload.
        try (InputStream stream = SplashOverlayMixin.class.getResourceAsStream(
                "/assets/enough/fonts/msdf/logo.png")) {
            if (stream == null) return;
            try (NativeImage source = NativeImage.read(stream)) {
                NativeImage glyph = new NativeImage(SPLASH_LOGO_SIZE, SPLASH_LOGO_SIZE, true);
                for (int y = 0; y < SPLASH_LOGO_SIZE; y++) {
                    for (int x = 0; x < SPLASH_LOGO_SIZE; x++) {
                        float sourceX = ((x + 0.5f) * source.getWidth() / SPLASH_LOGO_SIZE) - 0.5f;
                        float sourceY = ((y + 0.5f) * source.getHeight() / SPLASH_LOGO_SIZE) - 0.5f;
                        float distance = enoughvisuals$sampleDistance(source, sourceX, sourceY);
                        float coverage = enoughvisuals$smoothstep(0.482f, 0.518f, distance);
                        int alpha = Mth.clamp(Math.round(coverage * 255.0f), 0, 255);
                        glyph.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
                    }
                }
                DynamicTexture texture = new DynamicTexture(glyph);
                texture.setFilter(true, false);
                textureManager.register(SPLASH_LOGO, texture);
            }
        } catch (IOException exception) {
            System.err.println("[EnoughVisuals] Failed to prepare splash logo: " + exception.getMessage());
        }
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(Lnet/minecraft/client/renderer/RenderType;IIIII)V")
    )
    private void enoughvisuals$hideMojangBackground(GuiGraphics context, RenderType layer,
                                                     int x1, int y1, int x2, int y2, int color) {
        // Drawn once at TAIL with the custom fade; suppress Mojang's red layer.
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIFFIIIIIII)V")
    )
    private void enoughvisuals$hideMojangLogo(GuiGraphics context,
                                               Function<ResourceLocation, RenderType> layerFactory,
                                               ResourceLocation texture, int x, int y, float u, float v,
                                               int width, int height, int regionWidth, int regionHeight,
                                               int textureWidth, int textureHeight, int color) {
        // The original method draws both halves of the Mojang logo.
    }

    @Redirect(
            method = "render",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;_clearColor(FFFF)V")
    )
    private void enoughvisuals$useDarkClear(float red, float green, float blue, float alpha) {
        GlStateManager._clearColor(0.055f, 0.059f, 0.071f, 1.0f);
    }

    @Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true)
    private void enoughvisuals$hideMojangProgress(GuiGraphics context, int minX, int minY,
                                                   int maxX, int maxY, float opacity,
                                                   CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void enoughvisuals$renderSplash(GuiGraphics context, int mouseX, int mouseY,
                                            float delta, CallbackInfo ci) {
        int width = context.guiWidth();
        int height = context.guiHeight();
        long now = Util.getMillis();

        float outroTime = fadeOutStart < 0L
                ? -1.0f
                : (now - fadeOutStart) / 1000.0f;
        // Vanilla only starts drawing the destination screen beneath this
        // overlay after one second. Hold the opaque splash until that point,
        // then cross-fade throughout vanilla's remaining one-second window.
        float outro = outroTime < 0.0f
                ? 0.0f
                : enoughvisuals$smoothstep(1.0f, 2.0f, outroTime);
        float fadeOut = 1.0f - outro;
        float fadeIn = fadeInStart < 0L
                ? 1.0f
                : Mth.clamp((now - fadeInStart) / 360.0f, 0.0f, 1.0f);
        float opacity = fadeOut * fadeIn;
        int alpha = Mth.clamp(Math.round(opacity * 255.0f), 0, 255);
        if (alpha <= 0) return;

        context.fill(0, 0, width, height, enoughvisuals$withAlpha(BACKGROUND, alpha));
        context.flush();

        float contentOutro = outroTime < 0.0f
                ? 0.0f
                : enoughvisuals$smoothstep(0.82f, 1.82f, outroTime);
        float contentOpacity = fadeIn * (1.0f - contentOutro);
        float logoSize = Mth.clamp(Math.min(width, height) * 0.135f, 42.0f, 72.0f);
        float logoHeight = logoSize;
        float logoY = height * 0.5f - logoHeight * 0.5f - 26.0f;
        int logoAlpha = Mth.clamp(
                Math.round(255.0f * contentOpacity * (0.90f + 0.10f * fadeIn)), 0, 255);
        int drawnSize = Math.round(logoSize);
        int logoX = (width - drawnSize) / 2;
        int drawnY = Math.round(logoY);
        int accent = enoughvisuals$accent();
        int accentHead = RenderUtil.lighten(accent, 0.30f);
        context.blit(RenderType::guiTextured, SPLASH_LOGO,
                logoX, drawnY, 0.0f, 0.0f,
                drawnSize, drawnSize, SPLASH_LOGO_SIZE, SPLASH_LOGO_SIZE,
                SPLASH_LOGO_SIZE, SPLASH_LOGO_SIZE,
                enoughvisuals$withAlpha(accentHead, logoAlpha));

        float targetProgress = Mth.clamp(currentProgress, 0.0f, 1.0f);
        if (enoughvisuals$lastFrameTime < 0L) {
            enoughvisuals$displayedProgress = targetProgress;
        } else {
            float elapsed = Mth.clamp(now - enoughvisuals$lastFrameTime, 0L, 100L);
            float response = 1.0f - (float) Math.exp(-elapsed / 175.0f);
            enoughvisuals$displayedProgress = Mth.lerp(response,
                    enoughvisuals$displayedProgress, targetProgress);
            if (targetProgress >= 1.0f) {
                enoughvisuals$displayedProgress = Math.max(enoughvisuals$displayedProgress, 0.998f);
            }
        }
        enoughvisuals$lastFrameTime = now;
        enoughvisuals$displayedProgress = Math.max(0.0f,
                Math.min(targetProgress, enoughvisuals$displayedProgress));

        float eased = enoughvisuals$displayedProgress;
        int barWidth = Mth.clamp(Math.round(width * 0.20f), 118, 238);
        int barX = (width - barWidth) / 2;
        int barY = Math.round(height * 0.5f + 38.0f + contentOutro * 5.0f);
        int fillWidth = Mth.clamp(Math.round(barWidth * eased), 0, barWidth);
        int barHeight = 3;
        int contentAlpha = Mth.clamp(Math.round(contentOpacity * 255.0f), 0, 255);

        RenderUtil.drawRoundedRect(context, barX, barY, barWidth, barHeight, barHeight * 0.5f,
                enoughvisuals$withAlpha(accent, Math.round(contentAlpha * 0.17f)));
        if (fillWidth > 0) {
            RenderUtil.drawRoundedRect(context, barX, barY, fillWidth, barHeight,
                    Math.min(barHeight * 0.5f, fillWidth * 0.5f),
                    enoughvisuals$withAlpha(accent, contentAlpha));
        }
        context.flush();
    }

    private static int enoughvisuals$withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Mth.clamp(alpha, 0, 255) << 24);
    }

    @Unique
    private static int enoughvisuals$accent() {
        try {
            return CustomTheme.guiAccent();
        } catch (Throwable ignored) {
            return 0xFF7F94DD;
        }
    }

    private static float enoughvisuals$smoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private static float enoughvisuals$sampleDistance(NativeImage image, float x, float y) {
        int x0 = Mth.clamp((int) Math.floor(x), 0, image.getWidth() - 1);
        int y0 = Mth.clamp((int) Math.floor(y), 0, image.getHeight() - 1);
        int x1 = Math.min(x0 + 1, image.getWidth() - 1);
        int y1 = Math.min(y0 + 1, image.getHeight() - 1);
        float tx = Mth.clamp(x - (float) Math.floor(x), 0.0f, 1.0f);
        float ty = Mth.clamp(y - (float) Math.floor(y), 0.0f, 1.0f);
        float a00 = enoughvisuals$medianDistance(image.getPixel(x0, y0));
        float a10 = enoughvisuals$medianDistance(image.getPixel(x1, y0));
        float a01 = enoughvisuals$medianDistance(image.getPixel(x0, y1));
        float a11 = enoughvisuals$medianDistance(image.getPixel(x1, y1));
        float top = Mth.lerp(tx, a00, a10);
        float bottom = Mth.lerp(tx, a01, a11);
        return Mth.lerp(ty, top, bottom);
    }

    @Unique
    private static float enoughvisuals$medianDistance(int color) {
        float red = ((color >>> 16) & 0xFF) / 255.0f;
        float green = ((color >>> 8) & 0xFF) / 255.0f;
        float blue = (color & 0xFF) / 255.0f;
        return Math.max(Math.min(red, green), Math.min(Math.max(red, green), blue));
    }

}
