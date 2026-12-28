package fun.enoughvisuals.mixins.minecraft.client.gui.hud;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fun.enoughvisuals.systems.gps.GpsSystem;
import fun.enoughvisuals.systems.hud.CustomHotbarRenderer;
import fun.enoughvisuals.systems.hud.DragAndDrop;
import fun.enoughvisuals.systems.hud.HudBottomInset;
import fun.enoughvisuals.systems.hud.HudTopInset;
import fun.enoughvisuals.systems.modules.api.ModuleManager;
import fun.enoughvisuals.systems.modules.modules.utils.LockSlot;
import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.visual.Cooldowns;
import fun.enoughvisuals.systems.modules.modules.visual.ColorPlus;
import fun.enoughvisuals.systems.modules.modules.visual.MotionBlur;
import fun.enoughvisuals.systems.modules.modules.visual.Crosshair;
import fun.enoughvisuals.systems.modules.modules.visual.WebPanels;
import fun.enoughvisuals.systems.modules.modules.client.CustomTheme;
import fun.enoughvisuals.systems.modules.modules.visual.ItemLight;
import fun.enoughvisuals.systems.modules.modules.visual.MouseParticles;
import fun.enoughvisuals.systems.modules.modules.visual.NoRender;
import fun.enoughvisuals.systems.modules.modules.visual.Prediction;
import fun.enoughvisuals.systems.modules.modules.utils.StreamerMode;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.ScreenScaleUtil;
import fun.enoughvisuals.utils.render.ShaderHandsRenderer;
import fun.enoughvisuals.utils.render.StencilUtil;
import fun.enoughvisuals.utils.render.blur.GlassUtil;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractorExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class InGameHudMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private PlayerTabOverlay tabList;

    @Unique
    private float enough$smoothCooldown = 1.0f;
    @Unique
    private float enough$webPanelCrosshairMorph = 0.0f;
    @Unique
    private float enough$webPanelCrosshairVelocity = 0.0f;

    @Inject(method = "render", at = @At("HEAD"))
    private void enough$beginBlur(GuiGraphicsExtractor ctx, DeltaTracker counter, CallbackInfo ci) {
        MotionBlur.renderExact();
        ColorPlus.renderExact();
        RenderUtil.beginFrame();
        HudBottomInset.beginFrame(minecraft.screen instanceof ChatScreen,
                RenderUtil.getFrameDelta());
        HudTopInset.beginFrame();
        // Safety reset: prevents leaked scissor state from clipping vanilla HUD
        // (scoreboard/effect icons) after custom tab/watermark animations.
        StencilUtil.resetRenderState();
        GlassUtil.BLUR_OFFSET = CustomTheme.hudBlurLevel();
        if (CustomTheme.hudBlurEnabled()) {
            GlassUtil.beginFrame();
        } else {
            GlassUtil.skipFrame();
        }

        // Render hand post-effect before vanilla HUD/chat so it cannot cover
        // chat preview, scoreboard or our HUD widgets.
        ShaderHandsRenderer.render(ctx);
    }

    @Inject(method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/scores/Objective;)V", at = @At("HEAD"), cancellable = true)
    private void onRenderScoreboard(GuiGraphicsExtractor context, Objective objective, CallbackInfo ci) {
        StencilUtil.resetRenderState();
        StreamerMode.captureFromScoreboard(objective);
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.scoreboard.get()) {
            ci.cancel();
            return;
        }
    }

    @Inject(method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/scores/Objective;)V", at = @At("RETURN"))
    private void enough$resetStateAfterScoreboard(GuiGraphicsExtractor context, Objective objective, CallbackInfo ci) {
        StencilUtil.resetRenderState();
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void onRenderPortal(GuiGraphicsExtractor context, float nauseaStrength, CallbackInfo ci) {
        if (NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.portal.get()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderItemHotbar", at = @At("TAIL"))
    private void onRenderHotbar(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        StencilUtil.resetRenderState();
        LockSlot module = LockSlot.getInstance();

        Minecraft mc = Minecraft.getInstance();
        int scaledWidth = mc.getWindow().getGuiScaledWidth();
        int scaledHeight = mc.getWindow().getGuiScaledHeight();

        context.pose().pushPose();
        context.pose().translate(0, 0, 200f);

        for (int slot = 0; slot < 9; slot++) {
            boolean isLocked = false;
            if (module != null && module.isEnabled()) {
                if (module.isLocked(slot)) {
                    int x = scaledWidth / 2 - 88 + slot * 20;
                    int y = scaledHeight - 19;
                    context.fill(x, y, x + 16, y + 16, 0x60FF0000);
                    isLocked = true;
                }
            }

            if (!isLocked && mc.player != null) {
                net.minecraft.world.item.ItemStack stack = mc.player.getInventory().getItem(slot);
                if (stack != null && !stack.isEmpty()) {
                    int x = scaledWidth / 2 - 88 + slot * 20;
                    int y = scaledHeight - 19;

                    fun.enoughvisuals.systems.modules.modules.utils.HealingHelper healingHelper = fun.enoughvisuals.systems.modules.modules.utils.HealingHelper.getInstance();
                    if (healingHelper != null && healingHelper.isEnabled()) {
                        int color = healingHelper.colorForStack(stack);
                        if ((color & 0xFF000000) != 0) {
                            context.fill(x, y, x + 16, y + 16, color);
                        }
                    }

                    fun.enoughvisuals.systems.modules.modules.visual.MaceIndicator maceIndicator = fun.enoughvisuals.systems.modules.modules.visual.MaceIndicator.getInstance();
                    if (maceIndicator != null && maceIndicator.isEnabled()) {
                        int color = maceIndicator.colorForStack(stack);
                        if ((color & 0xFF000000) != 0) {
                            context.fill(x, y, x + 16, y + 16, color);
                        }
                    }
                }
            }
        }

        context.pose().popPose();
    }

    @Inject(method = "renderItemHotbar", at = @At("HEAD"), cancellable = true)
    private void enough$renderCustomHotbar(GuiGraphicsExtractor context, DeltaTracker tickCounter,
                                           CallbackInfo ci) {
        if (!CustomHotbarRenderer.shouldRender()) return;
        CustomHotbarRenderer.render(context, tickCounter);
        ci.cancel();
    }

    @WrapOperation(
            method = "renderHotbarAndDecorations",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderItemHotbar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"
            )
    )
    private void enough$renderVanillaHotbarAboveChat(
            Gui instance,
            GuiGraphicsExtractor context,
            DeltaTracker tickCounter,
            Operation<Void> original
    ) {
        // The custom renderer consumes the same shared inset in its baseY.
        // Wrap only vanilla here so neither implementation is translated twice.
        if (CustomHotbarRenderer.shouldRender() || HudBottomInset.current() <= 0.01f) {
            original.call(instance, context, tickCounter);
            return;
        }

        context.pose().pushPose();
        try {
            context.pose().translate(0f, -HudBottomInset.current(), 0f);
            original.call(instance, context, tickCounter);
        } finally {
            context.pose().popPose();
        }
    }

    @WrapOperation(
            method = "renderHotbarAndDecorations",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderPlayerHealth(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
            )
    )
    private void enough$renderStatusBarsAboveChat(
            Gui instance,
            GuiGraphicsExtractor context,
            Operation<Void> original
    ) {
        enough$renderAboveChat(context, () -> original.call(instance, context));
    }

    @WrapOperation(
            method = "renderHotbarAndDecorations",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;renderExperienceBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;I)V"
            )
    )
    private void enough$renderExperienceBarAboveChat(
            Gui instance,
            GuiGraphicsExtractor context,
            int x,
            Operation<Void> original
    ) {
        enough$renderAboveChat(context, () -> original.call(instance, context, x));
    }

    // Experience level is registered as a render-layer method reference, not
    // invoked directly from renderMainHud. Inject into the layer method itself
    // so the translation survives that indirection.
    @Inject(method = "renderExperienceLevel", at = @At("HEAD"))
    private void enough$beginExperienceLevelAboveChat(
            GuiGraphicsExtractor context,
            DeltaTracker tickCounter,
            CallbackInfo ci
    ) {
        context.pose().pushPose();
        context.pose().translate(0f, -HudBottomInset.current(), 0f);
    }

    @Inject(method = "renderExperienceLevel", at = @At("RETURN"))
    private void enough$endExperienceLevelAboveChat(
            GuiGraphicsExtractor context,
            DeltaTracker tickCounter,
            CallbackInfo ci
    ) {
        context.pose().popPose();
    }

    @Unique
    private void enough$renderAboveChat(GuiGraphicsExtractor context, Runnable render) {
        float inset = HudBottomInset.current();
        if (inset <= 0.01f) {
            render.run();
            return;
        }

        context.pose().pushPose();
        try {
            context.pose().translate(0f, -inset, 0f);
            render.run();
        } finally {
            context.pose().popPose();
        }
    }

    @Inject(method = "renderTextureOverlay", at = @At("HEAD"), cancellable = true)
    private void onRenderOverlay(GuiGraphicsExtractor context, Identifier texture, float opacity, CallbackInfo ci) {
        if (texture.getPath().contains("pumpkinblur") && NoRender.INSTANCE != null && NoRender.INSTANCE.isEnabled() && NoRender.INSTANCE.pumpkin.get()) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void enough$renderHud(GuiGraphicsExtractor ctx, DeltaTracker counter, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        StencilUtil.resetRenderState();

        // Independent from hudHidden — render even when HUD is hidden (F1)
        // Scale to virtual coordinate space so size is consistent regardless of GUI scale
        float fixedScale = ScreenScaleUtil.scale();
        ctx.pose().pushPose();
        ctx.pose().scale(fixedScale, fixedScale, 1f);
        ItemLight.renderOverlay(ctx, counter.getGameTimeDeltaPartialTick(true));
        Prediction.renderOverlay2D(ctx, counter.getGameTimeDeltaPartialTick(true));
        ctx.pose().popPose();

        if (client.options != null && client.options.hideGui) {
            StencilUtil.resetRenderState();
            return;
        }
        GpsSystem.getInstance().renderOverlay(ctx, counter.getGameTimeDeltaPartialTick(true));
        Cooldowns.renderHotbarOverlay(ctx, counter.getGameTimeDeltaPartialTick(true));
        // Vanilla chat preview and scoreboard queue text in DrawContext. Flush it
        // before any later overlay work.
        ctx.flush();
        DragAndDrop.getInstance().renderAll(ctx, counter.getGameTimeDeltaPartialTick(true));
        MouseParticles.renderHud(ctx, counter.getGameTimeDeltaPartialTick(true));
        StencilUtil.resetRenderState();
    }

    @Inject(method = "renderTabList", at = @At("HEAD"), cancellable = true)
    private void enough$renderAnimatedVanillaPlayerList(GuiGraphicsExtractor ctx, DeltaTracker counter, CallbackInfo ci) {
        Animations animations = Animations.active();
        if (animations == null || !animations.vanillaTabAnimation.get()) {
            return;
        }
        if (minecraft == null || minecraft.level == null || minecraft.player == null || minecraft.options == null) {
            return;
        }

        Scoreboard scoreboard = minecraft.level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.LIST);
        boolean hiddenSingleplayerList = minecraft.isLocalServer()
                && minecraft.getConnection() != null
                && minecraft.getConnection().getListedOnlinePlayers().size() <= 1
                && objective == null;
        boolean shown = minecraft.options.keyPlayerList.isDown() && !hiddenSingleplayerList;
        animations.updatePlayerListShown(shown);

        if (!shown && !animations.shouldRenderPlayerList()) {
            tabList.setVisible(false);
            ci.cancel();
            return;
        }

        float progress = RenderUtil.easeInOutCubic(animations.playerListProgress());
        if (progress <= 0.001f) {
            tabList.setVisible(false);
            ci.cancel();
            return;
        }

        ci.cancel();
        tabList.setVisible(true);

        float centerX = ctx.guiWidth() * 0.5f;
        float tabOffsetY = 24f;
        float originY = tabOffsetY - (1f - progress) * 8f;
        ctx.pose().pushPose();
        HudTopInset.setPlayerListTransform(originY, progress);
        try {
            ctx.pose().translate(centerX, originY, 0f);
            ctx.pose().scale(progress, progress, 1f);
            ctx.pose().translate(-centerX, 0f, 0f);
            tabList.render(ctx, ctx.guiWidth(), scoreboard, objective);
        } finally {
            HudTopInset.clearPlayerListTransform();
            ctx.pose().popPose();
        }

        if (!shown && !animations.shouldRenderPlayerList()) {
            tabList.setVisible(false);
        }
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void onRenderCrosshair(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        Crosshair module = ModuleManager.getInstance().get(Crosshair.class);
        boolean customEnabled = module != null && module.isEnabled();
        WebPanels webPanels = WebPanels.getInstance();
        boolean panelHover = webPanels != null && webPanels.isHovering();
        float frameDelta = Math.max(1f / 240f,
                Math.min(0.05f, RenderUtil.getFrameDelta() / 60f));
        float morphTarget = panelHover ? 1f : 0f;
        enough$webPanelCrosshairVelocity += (morphTarget - enough$webPanelCrosshairMorph)
                * 92.0f * frameDelta;
        enough$webPanelCrosshairVelocity *= (float) Math.exp(-16.0f * frameDelta);
        enough$webPanelCrosshairMorph = Mth.clamp(
                enough$webPanelCrosshairMorph + enough$webPanelCrosshairVelocity * frameDelta,
                0.0f, 1.0f);
        if ((enough$webPanelCrosshairMorph <= 0.0f && enough$webPanelCrosshairVelocity < 0.0f)
                || (enough$webPanelCrosshairMorph >= 1.0f && enough$webPanelCrosshairVelocity > 0.0f)) {
            enough$webPanelCrosshairVelocity = 0.0f;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.options != null && client.options.hideGui) {
            ci.cancel();
            return;
        }

        if (!customEnabled && !panelHover && enough$webPanelCrosshairMorph <= 0.002f) {
            return;
        }

        ci.cancel();
        if (client.player == null) return;

        float fixedScale = ScreenScaleUtil.scale();
        float x = ScreenScaleUtil.virtualWidth() / 2.0f;
        float y = ScreenScaleUtil.virtualHeight() / 2.0f;
        float morph = enough$webPanelCrosshairMorph;
        morph = morph * morph * (3f - 2f * morph);

        context.pose().pushPose();
        context.pose().scale(fixedScale, fixedScale, 1f);

        if (!customEnabled) {
            enough$drawVanillaCrosshairMorph(context, x, y, morph);
            context.pose().popPose();
            return;
        }

        int color = module.color.get();
        String type = module.type.get();

        float rawProgress = client.player.getAttackStrengthScale(0.0f);
        float follow = Math.min(1f, 0.18f + tickCounter.getGameTimeDeltaPartialTick(true) * 0.28f);
        enough$smoothCooldown += (rawProgress - enough$smoothCooldown) * follow;
        float progress = enough$smoothCooldown;

        if ("Круг".equals(type)) {
            float radius = 3.35f + (2.25f - 3.35f) * morph;
            float lineWidth = 0.95f + (0.82f - 0.95f) * morph;
            enough$drawCooldownCircle(context, x, y, radius, lineWidth, color, progress);
            context.pose().popPose();
            return;
        }

        if ("Орбиз".equals(type)) {
            RenderUtil.drawCrispCircle(context, x, y, 1.35f + (0.72f - 1.35f) * morph, color);
            if (morph > 0.001f) {
                RenderUtil.drawCrispArc(context, x, y, 2.35f, 0.82f, color, morph);
            }
        } else {
            enough$drawCsCrosshair(context, module, x, y, progress, morph);
        }
        context.pose().popPose();
    }

    @Unique
    private static void enough$drawVanillaCrosshairMorph(GuiGraphicsExtractor context,
                                                          float centerX, float centerY, float morph) {
        float targetRadius = 2.65f;
        float gap = 1.0f + (targetRadius - 1.0f) * morph;
        float length = 4.0f * (1.0f - morph);
        float thickness = 1.0f + (0.84f - 1.0f) * morph;
        float half = thickness * 0.5f;
        int crossColor = 0xD6E7E9ED;
        if (length > 0.02f) {
            enough$drawCrossArm(context, centerX - gap - length, centerY - half,
                    length, thickness, false, 0f, 0, crossColor);
            enough$drawCrossArm(context, centerX + gap, centerY - half,
                    length, thickness, false, 0f, 0, crossColor);
            enough$drawCrossArm(context, centerX - half, centerY - gap - length,
                    thickness, length, false, 0f, 0, crossColor);
            enough$drawCrossArm(context, centerX - half, centerY + gap,
                    thickness, length, false, 0f, 0, crossColor);
        }
        float circleMorph = Mth.clamp((morph - 0.05f) / 0.95f, 0f, 1f);
        circleMorph = circleMorph * circleMorph * (3f - 2f * circleMorph);
        if (circleMorph > 0.001f) {
            float sweep = 92.0f * circleMorph;
            int circleColor = 0x9EBFC5CE;
            for (int i = 0; i < 4; i++) {
                RenderUtil.drawCrispArcSegment(context, centerX, centerY,
                        targetRadius, 0.84f, -91.0f + i * 90.0f, sweep, circleColor);
            }
        }
    }

    @Unique
    private static void enough$drawCooldownCircle(GuiGraphicsExtractor context, float x, float y,
                                                   float radius, float lineWidth, int color, float progress) {
        if (((color >>> 24) & 0xFF) == 0) return;
        if (progress >= 1.0f) {
            RenderUtil.drawCrispCircleOutline(context, x, y, radius, lineWidth, color);
        } else if (progress > 0.001f) {
            RenderUtil.drawCrispArc(context, x, y, radius, lineWidth, color, progress);
        }
    }

    @Unique
    private static void enough$drawCsCrosshair(GuiGraphicsExtractor context, Crosshair module,
                                                float centerX, float centerY, float progress, float morph) {
        float gap = module.crossGap.get().floatValue();
        if (module.crossDynamic.get()) {
            gap += (1f - progress) * module.crossDynamicAmount.get().floatValue();
        }
        float targetRadius = 2.35f;
        gap += (targetRadius - gap) * morph;
        float length = module.crossLength.get().floatValue() * (1f - morph);
        float thickness = module.crossThickness.get().floatValue()
                + (0.82f - module.crossThickness.get().floatValue()) * morph;
        float half = thickness * 0.5f;
        boolean outline = module.crossOutline.get();
        float outlineWidth = module.crossOutlineWidth.get().floatValue() * (1f - morph);
        int outlineColor = module.crossOutlineColor.get();
        int color = module.color.get();

        if (length > 0.02f) {
            enough$drawCrossArm(context, centerX - gap - length, centerY - half,
                    length, thickness, outline, outlineWidth, outlineColor, color);
            enough$drawCrossArm(context, centerX + gap, centerY - half,
                    length, thickness, outline, outlineWidth, outlineColor, color);
            if (module.crossTop.get()) {
                enough$drawCrossArm(context, centerX - half, centerY - gap - length,
                        thickness, length, outline, outlineWidth, outlineColor, color);
            }
            enough$drawCrossArm(context, centerX - half, centerY + gap,
                    thickness, length, outline, outlineWidth, outlineColor, color);
        }

        if (module.crossDot.get() && morph < 0.999f) {
            float size = module.crossDotSize.get().floatValue() * (1f - morph);
            enough$drawCrossArm(context, centerX - size * 0.5f, centerY - size * 0.5f,
                    size, size, outline, outlineWidth, outlineColor, color);
        }
        float circleMorph = Mth.clamp((morph - 0.06f) / 0.94f, 0f, 1f);
        circleMorph = circleMorph * circleMorph * (3f - 2f * circleMorph);
        if (circleMorph > 0.001f) {
            float sweep = 92.0f * circleMorph;
            for (int i = 0; i < 4; i++) {
                RenderUtil.drawCrispArcSegment(context, centerX, centerY,
                        targetRadius, 0.82f, -91.0f + i * 90.0f, sweep, color);
            }
        }
    }

    @Unique
    private static void enough$drawCrossArm(GuiGraphicsExtractor context, float x, float y,
                                             float width, float height, boolean outline,
                                             float outlineWidth, int outlineColor, int color) {
        if (outline && outlineWidth > 0f) {
            RenderUtil.drawRect(context, x - outlineWidth, y - outlineWidth,
                    width + outlineWidth * 2f, height + outlineWidth * 2f, outlineColor);
        }
        RenderUtil.drawRect(context, x, y, width, height, color);
    }
}
