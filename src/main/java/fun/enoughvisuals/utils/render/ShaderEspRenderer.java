package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fun.enoughvisuals.mixins.accessors.FramebufferAccessor;
import fun.enoughvisuals.mixins.accessors.MinecraftClientAccessor;
import fun.enoughvisuals.systems.modules.modules.visual.ShaderPlayer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.util.LinkedHashMap;
import java.util.List;

/**
 * Captures the models targeted by {@link ShaderPlayer} into an isolated mask
 * framebuffer while the world renders, then hands the mask to
 * {@link ShaderPlayerRenderer} for the glow and smoke passes.
 */
public final class ShaderEspRenderer {
    private static final int GL_BLEND_EQUATION = 0x8009;
    private static final int[] VIEWPORT = new int[4];

    private static TextureTarget mask;
    private static int width;
    private static int height;
    private static boolean frameReady;
    private static boolean captured;
    private static boolean depthCopied;
    private static ShaderPlayer frameModule;
    private static IsolatedEntityBuffers buffers;

    private ShaderEspRenderer() {
    }

    public static void beginWorldFrame(WorldRenderContext context) {
        ShaderPlayer module = ShaderPlayer.active();
        Minecraft client = Minecraft.getInstance();
        frameReady = false;
        captured = false;
        frameModule = null;
        if (module == null || client.level == null || client.player == null || client.getMainRenderTarget() == null) {
            return;
        }
        if (!prepare(client.getMainRenderTarget())) return;

        clearMask();
        frameReady = true;
        depthCopied = false;
        frameModule = module;
    }

    public static void captureLiving(
            LivingEntityRenderState state,
            PoseStack matrices,
            Model model,
            List<RenderLayer<?, ?>> features,
            ResourceLocation texture
    ) {
        ShaderPlayer module = frameModule;
        if (module == null || !frameReady || state.isInvisible) return;
        if (state.distanceToCameraSq > module.distanceSquared()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        if (state instanceof PlayerRenderState player) {
            boolean self = player.id == client.player.getId();
            if (self ? !module.self() : !module.targets.isSelected(ShaderPlayer.PLAYERS)) return;
        } else if (!module.targets.isSelected(ShaderPlayer.MOBS)) {
            return;
        }

        RenderStateSnapshot stateSnapshot = RenderStateSnapshot.capture();
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        int viewportX = VIEWPORT[0], viewportY = VIEWPORT[1], viewportW = VIEWPORT[2], viewportH = VIEWPORT[3];
        RenderTarget originalMain = client.getMainRenderTarget();
        boolean mainFramebufferSwapped = false;
        try {
            if (!depthCopied) {
                copyDepth(previousDraw, mask);
                depthCopied = true;
            }

            // Entity layers bind MinecraftClient#getFramebuffer when they flush. Held items and
            // armor use other layers, and switching layers flushes the model buffer mid-capture,
            // so the mask must be the client framebuffer for the whole capture, not just the end.
            ((MinecraftClientAccessor) client).enough$setFramebuffer(mask);
            mainFramebufferSwapped = true;
            mask.bindWrite(false);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();

            if (buffers == null) buffers = new IsolatedEntityBuffers();
            MultiBufferSource.BufferSource consumers = buffers.consumers;
            VertexConsumer consumer = consumers.getBuffer(RenderType.entityCutoutNoCull(texture));
            model.renderToBuffer(matrices, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            for (RenderLayer feature : features) {
                feature.render(matrices, consumers, LightTexture.FULL_BRIGHT,
                        state, state.walkAnimationPos, state.walkAnimationSpeed);
            }
            mask.bindWrite(false);
            consumers.endBatch();
            captured = true;
        } finally {
            if (mainFramebufferSwapped) {
                ((MinecraftClientAccessor) client).enough$setFramebuffer(originalMain);
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
            GL11.glViewport(viewportX, viewportY, viewportW, viewportH);
            stateSnapshot.restore();
        }
    }

    public static void renderInWorld(WorldRenderContext context) {
        ShaderPlayer module = frameModule;
        Minecraft client = Minecraft.getInstance();
        frameReady = false;
        frameModule = null;
        if (module == null || client.getMainRenderTarget() == null) return;
        // Smoke keeps fading out after the last model left the frame.
        if (!captured && !module.smoke()) return;
        if (!prepare(client.getMainRenderTarget())) return;

        RenderStateSnapshot stateSnapshot = RenderStateSnapshot.capture();
        try {
            ShaderPlayerRenderer.render(mask, client.getMainRenderTarget(), module.settings());
        } finally {
            client.getMainRenderTarget().bindWrite(true);
            stateSnapshot.restore();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static boolean prepare(RenderTarget main) {
        if (main.width <= 0 || main.height <= 0) return false;
        if (mask != null && width == main.width && height == main.height) return true;

        if (mask != null) mask.destroyBuffers();
        width = main.width;
        height = main.height;
        mask = new TextureTarget(width, height, true);
        mask.setFilterMode(GL11.GL_LINEAR);
        clearMask();
        return true;
    }

    private static void copyDepth(int sourceFbo, RenderTarget destination) {
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sourceFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, ((FramebufferAccessor) destination).getFbo());
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
    }

    private static void clearMask() {
        if (mask == null) return;
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        int viewportX = VIEWPORT[0], viewportY = VIEWPORT[1], viewportW = VIEWPORT[2], viewportH = VIEWPORT[3];
        float[] clearColor = new float[4];
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
        mask.bindWrite(false);
        GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
        GL11.glViewport(viewportX, viewportY, viewportW, viewportH);
    }

    public static void reset() {
        if (mask != null) mask.destroyBuffers();
        mask = null;
        if (buffers != null) buffers.close();
        buffers = null;
        width = 0;
        height = 0;
        frameReady = false;
        captured = false;
        depthCopied = false;
        frameModule = null;
        ShaderPlayerRenderer.close();
    }

    /**
     * Armor glint returns a dual consumer that requests two layers before
     * writing either; dedicated allocators keep both builders alive. The
     * allocators are reused across frames instead of reallocated per entity.
     */
    private static final class IsolatedEntityBuffers implements AutoCloseable {
        private final ByteBufferBuilder fallback = new ByteBufferBuilder(RenderType.TRANSIENT_BUFFER_SIZE);
        private final LinkedHashMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
        private final MultiBufferSource.BufferSource consumers;

        private IsolatedEntityBuffers() {
            add(RenderType.armorEntityGlint());
            add(RenderType.glint());
            add(RenderType.glintTranslucent());
            add(RenderType.entityGlint());
            consumers = MultiBufferSource.immediateWithBuffers(fixed, fallback);
        }

        private void add(RenderType layer) {
            fixed.put(layer, new ByteBufferBuilder(layer.bufferSize()));
        }

        @Override
        public void close() {
            for (ByteBufferBuilder allocator : fixed.values()) allocator.close();
            fallback.close();
        }
    }

    private record RenderStateSnapshot(
            boolean blend, boolean depthTest, boolean cull, boolean depthMask, int depthFunc,
            int blendSrcRgb, int blendDstRgb, int blendSrcAlpha, int blendDstAlpha, int blendEquation,
            CompiledShaderProgram shader, int texture0, int texture1, int texture2, float[] shaderColor
    ) {
        private static RenderStateSnapshot capture() {
            return new RenderStateSnapshot(
                    GL11.glIsEnabled(GL11.GL_BLEND),
                    GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                    GL11.glIsEnabled(GL11.GL_CULL_FACE),
                    GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                    GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                    GL11.glGetInteger(GL_BLEND_EQUATION),
                    RenderSystem.getShader(),
                    RenderSystem.getShaderTexture(0),
                    RenderSystem.getShaderTexture(1),
                    RenderSystem.getShaderTexture(2),
                    RenderSystem.getShaderColor().clone()
            );
        }

        private void restore() {
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (depthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.depthMask(depthMask);
            RenderSystem.depthFunc(depthFunc);
            RenderSystem.blendEquation(blendEquation);
            RenderSystem.blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
            if (shader != null) RenderSystem.setShader(shader);
            RenderSystem.setShaderTexture(0, texture0);
            RenderSystem.setShaderTexture(1, texture1);
            RenderSystem.setShaderTexture(2, texture2);
            RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        }
    }
}
