package fun.enoughvisuals.mixins.minecraft.client.render.entity;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.modules.client.Globals;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

@Mixin(EntityRenderer.class)
public class NametagLogoMixin {
    private static GuiGraphics enough$logoContext;
    private static final float LOGO_SIZE = 16.0f;
    private static final float OFFSET_Y = -1.8f;

    @ModifyVariable(
            method = "renderNameTag",
            at = @At("HEAD"),
            ordinal = 0,
            argsOnly = true
    )
    private Component enough$addSpaces(Component original, EntityRenderState state) {
        if (!(state instanceof PlayerRenderState playerState)) return original;
        if (playerState.name == null || playerState.name.isEmpty()) return original;
        if (!Globals.nametagsEnabled()) return original;
        if (original == playerState.scoreText) return original;
        if (!enough$hasLogoTarget(original == null ? "" : original.getString(), playerState)) return original;
        return original.copy().append(Component.literal(Globals.LOGO_SPACES));
    }

    @Inject(
            method = "renderNameTag",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V")
    )
    private void enough$renderLogo(EntityRenderState state, Component text, PoseStack matrices,
                                   MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
        if (!(state instanceof PlayerRenderState playerState)) return;
        if (playerState.name == null || playerState.name.isEmpty()) return;
        if (!Globals.nametagsEnabled()) return;
        if (text == playerState.scoreText) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || text == null) return;

        String label = text.getString();
        if (!enough$hasLogoTarget(label, playerState)) return;

        if (vertexConsumers instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch();
        }

        Font textRenderer = mc.font;
        float spaceWidth = textRenderer.width(Globals.LOGO_SPACES);
        boolean alreadyPadded = label.endsWith(Globals.LOGO_SPACES);
        float fullWidth = textRenderer.width(text) + (alreadyPadded ? 0f : spaceWidth);
        float contentWidth = fullWidth - spaceWidth;
        float startX = -fullWidth / 2f;
        float logoX = startX + contentWidth + spaceWidth * 0.5f - LOGO_SIZE * 0.5f;

        RenderStateSnapshot renderState = RenderStateSnapshot.capture();
        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

            if (enough$logoContext == null) {
                enough$logoContext = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            }
            GuiGraphics ctx = enough$logoContext;
            ctx.pose().pushPose();
            ctx.pose().last().pose().set(matrices.last().pose());
            CustomFontRenderer.drawText(ctx, Globals.LOGO_ICON, logoX, OFFSET_Y,
                    LOGO_SIZE, Globals.LOGO_COLOR, FontWeight.LOGO);
            ctx.pose().popPose();
        } finally {
            renderState.restore();
        }
    }

    private boolean enough$hasLogoTarget(String label, PlayerRenderState playerState) {
        if (Globals.findEnoughUser(label).found()) return true;
        if (Globals.isEnoughUser(playerState.name)) {
            Globals.rememberVisibleAlias(label, playerState.name);
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) return false;
        if (mc.level != null) {
            net.minecraft.world.entity.Entity entity = mc.level.getEntity(playerState.id);
            if (entity instanceof net.minecraft.world.entity.player.Player player
                    && Globals.isEnoughUuid(player.getStringUUID())) {
                Globals.rememberVisibleAlias(label, playerState.name, player.getStringUUID());
                return true;
            }
        }
        return "FakePlayer".equals(playerState.name);
    }

    /**
     * The logo is drawn right after the entity buffers were flushed, where GL
     * sits at the render-layer baseline. Only the Java-side RenderSystem state
     * is captured; GL state is reset to that baseline instead of being read back
     * with glGet*, which stalls threaded drivers once per nametag.
     */
    private record RenderStateSnapshot(CompiledShaderProgram shader, int texture0, int texture1, int texture2,
                                       float[] shaderColor) {
        private static RenderStateSnapshot capture() {
            return new RenderStateSnapshot(
                    RenderSystem.getShader(),
                    RenderSystem.getShaderTexture(0),
                    RenderSystem.getShaderTexture(1),
                    RenderSystem.getShaderTexture(2),
                    RenderSystem.getShaderColor().clone()
            );
        }

        private void restore() {
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            if (shader != null) RenderSystem.setShader(shader);
            RenderSystem.setShaderTexture(0, texture0);
            RenderSystem.setShaderTexture(1, texture1);
            RenderSystem.setShaderTexture(2, texture2);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        }
    }
}
