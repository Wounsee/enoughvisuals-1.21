package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.platform.Window;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractorExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

@Register(name = "Mouse Particles", id = "mouse_particles", description = "Particles behind the cursor", category = Category.VISUAL)
public class MouseParticles extends Module {

    private static final Identifier BLOOM_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/bloom.png");
    private static final Identifier STAR1_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/particles/star1.png");
    private static final Identifier STAR2_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/particles/star2.png");
    private static final Identifier HEART_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/particles/heart.png");
    private static final Identifier CROWN_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/particles/crown.png");
    private static final Identifier LIGHTNING_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/particles/lightning.png");
    private static final Identifier SNOWFLAKE_TEXTURE = Identifier.fromNamespaceAndPath("enough", "textures/particles/snowflake.png");

    private static final Identifier[] ALL_TEXTURES = {
            STAR1_TEXTURE,
            STAR2_TEXTURE,
            HEART_TEXTURE,
            CROWN_TEXTURE,
            LIGHTNING_TEXTURE,
            SNOWFLAKE_TEXTURE
    };

    private static final int MAX_PARTICLES = 520;
    private static final float MIN_MOUSE_MOVE = 0.35f;

    private static MouseParticles INSTANCE;

    public final SliderSetting amount = add(new SliderSetting("Amount", "amount", "Particles per second while moving the cursor", 12.0, 1.0, 50.0, 1.0, "/s"));
    public final SliderSetting spread = add(new SliderSetting("Spread", "spread", "How strongly particles fly away from the cursor", 1.0, 0.1, 4.0, 0.05));
    public final SliderSetting size = add(new SliderSetting("Size", "size", "Particle size", 8.0, 2.5, 32.0, 0.5, "px"));
    public final SliderSetting lifetime = add(new SliderSetting("Lifetime", "lifetime", "Particle lifetime", 0.8, 0.1, 3.0, 0.1, "s"));
    public final ModeSetting selectionMode = add(new ModeSetting("Mode", "selection_mode", "Particle selection mode", "Selected", "Selected", "Random"));
    public final ModeSetting type = add(new ModeSetting("Texture", "texture", "Particle texture", "Star 1", "Star 1", "Star 2", "Heart", "Crown", "Lightning", "Snowflake"));

    private final Random random = new Random();
    private final List<MouseParticle> particles = new ArrayList<>();

    private boolean hasScreenCursor;
    private float lastScreenX;
    private float lastScreenY;
    private long lastUpdateMs;
    private long lastSpawnMs;
    private float amountRemainder;

    public MouseParticles() {
        INSTANCE = this;
        type.visibleWhen(() -> selectionMode.is("Selected"));
    }

    public static void renderScreen(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        renderScreen(ctx, (float) mouseX, (float) mouseY, delta);
    }

    public static void renderScreen(GuiGraphicsExtractor ctx, float mouseX, float mouseY, float delta) {
        MouseParticles module = active();
        if (module == null) return;
        module.renderAtCursor(ctx, mouseX, mouseY, true);
    }

    public static void renderHud(GuiGraphicsExtractor ctx, float delta) {
        MouseParticles module = active();
        if (module == null) return;
        if (mc.player == null || mc.level == null) {
            module.hasScreenCursor = false;
            return;
        }
        if (mc.screen != null) {
            module.renderAtWindowCursor(ctx);
            return;
        }
        module.hasScreenCursor = false;
        module.updateAndDraw(ctx);
    }

    private static MouseParticles active() {
        return INSTANCE != null && INSTANCE.isEnabled() ? INSTANCE : null;
    }

    @Override
    protected void onDisable() {
        particles.clear();
        lastUpdateMs = 0L;
        lastSpawnMs = 0L;
        hasScreenCursor = false;
        amountRemainder = 0.0f;
    }

    private void renderAtWindowCursor(GuiGraphicsExtractor ctx) {
        Window window = mc.getWindow();
        renderAtCursor(ctx, (float) mc.mouseHandler.getScaledXPos(window),
                (float) mc.mouseHandler.getScaledYPos(window), true);
    }

    private void renderAtCursor(GuiGraphicsExtractor ctx, float x, float y, boolean screenCursor) {
        if (!isInsideScreen(x, y)) {
            if (screenCursor) hasScreenCursor = false;
            updateAndDraw(ctx);
            return;
        }

        if (!screenCursor) {
            hasScreenCursor = false;
        }

        if (!hasScreenCursor) {
            hasScreenCursor = true;
            lastScreenX = x;
            lastScreenY = y;
            updateAndDraw(ctx);
            return;
        }

        float dx = x - lastScreenX;
        float dy = y - lastScreenY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance >= MIN_MOUSE_MOVE) {
            spawnBurst(x, y, dx, dy);
            lastScreenX = x;
            lastScreenY = y;
        }

        updateAndDraw(ctx);
    }

    private boolean isInsideScreen(float x, float y) {
        Window window = mc.getWindow();
        return x >= -24.0f
                && y >= -24.0f
                && x <= window.getGuiScaledWidth() + 24.0f
                && y <= window.getGuiScaledHeight() + 24.0f;
    }

    private void spawnBurst(float x, float y, float moveX, float moveY) {
        long now = System.currentTimeMillis();
        if (lastSpawnMs == 0L) {
            lastSpawnMs = now;
            return;
        }

        float elapsedSeconds = Mth.clamp((now - lastSpawnMs) / 1000.0f, 0.0f, 0.25f);
        lastSpawnMs = now;
        amountRemainder += amount.get().floatValue() * elapsedSeconds;
        int count = (int) amountRemainder;
        if (count <= 0) return;
        amountRemainder -= count;

        float force = spread.get().floatValue();
        float baseSize = size.get().floatValue();
        float life = lifetime.get().floatValue() * 60.0f;

        float moveLen = (float) Math.sqrt(moveX * moveX + moveY * moveY);
        float trailX = moveLen > 0.001f ? -moveX / moveLen : 0.0f;
        float trailY = moveLen > 0.001f ? -moveY / moveLen : 0.0f;

        for (int i = 0; i < count; i++) {
            while (particles.size() >= MAX_PARTICLES) {
                particles.removeFirst();
            }

            float angle = random.nextFloat() * (float) Math.PI * 2.0f;
            float speed = (0.34f + random.nextFloat() * 1.05f) * force;
            float vx = (float) Math.cos(angle) * speed + trailX * speed * 0.45f;
            float vy = (float) Math.sin(angle) * speed + trailY * speed * 0.45f;
            float spawnOffset = random.nextFloat() * Math.max(1.0f, baseSize * 0.35f);
            float px = x + ((random.nextFloat() - 0.5f) * spawnOffset);
            float py = y + ((random.nextFloat() - 0.5f) * spawnOffset);
            float particleSize = baseSize * (0.74f + random.nextFloat() * 0.58f);
            float rotation = random.nextFloat() * 360.0f;
            float rotationSpeed = (random.nextFloat() - 0.5f) * (10.0f + force * 10.0f);

            particles.add(new MouseParticle(px, py, vx, vy, particleSize, life, life, rotation, rotationSpeed, pickTexture(), 0xFFFFFFFF));
        }
    }

    private Identifier pickTexture() {
        if (selectionMode.is("Random")) {
            return ALL_TEXTURES[random.nextInt(ALL_TEXTURES.length)];
        }

        return switch (type.get()) {
            case "Star 2" -> STAR2_TEXTURE;
            case "Heart" -> HEART_TEXTURE;
            case "Crown" -> CROWN_TEXTURE;
            case "Lightning" -> LIGHTNING_TEXTURE;
            case "Snowflake" -> SNOWFLAKE_TEXTURE;
            default -> STAR1_TEXTURE;
        };
    }

    private void updateAndDraw(GuiGraphicsExtractor ctx) {
        long now = System.currentTimeMillis();
        updateParticles(now);
        drawParticles(ctx);
    }

    private void updateParticles(long now) {
        if (lastUpdateMs == 0L) {
            lastUpdateMs = now;
            return;
        }

        float dt = (now - lastUpdateMs) / 16.6667f;
        lastUpdateMs = now;
        if (dt <= 0.0f) return;
        dt = Math.min(dt, 3.0f);

        Iterator<MouseParticle> iterator = particles.iterator();
        while (iterator.hasNext()) {
            MouseParticle particle = iterator.next();
            particle.life -= dt;
            if (particle.life <= 0.0f) {
                iterator.remove();
                continue;
            }

            particle.x += particle.vx * dt;
            particle.y += particle.vy * dt;
            particle.vx *= (float) Math.pow(0.91f, dt);
            particle.vy = particle.vy * (float) Math.pow(0.91f, dt) + 0.018f * dt;
            particle.rotation += particle.rotationSpeed * dt;
        }
    }

    private void drawParticles(GuiGraphicsExtractor ctx) {
        if (particles.isEmpty()) return;

        ctx.pose().pushMatrix();
        ctx.pose().translate(0.0f, 0.0f);

        for (MouseParticle particle : particles) {
            float lifeRatio = Mth.clamp(particle.life / particle.maxLife, 0.0f, 1.0f);
            float alpha = lifeRatio * lifeRatio * ((particle.color >>> 24) & 0xFF) / 255.0f;
            if (alpha <= 0.004f) continue;

            float sizeNow = particle.size * (0.72f + (1.0f - lifeRatio) * 0.42f);
            drawTintedImage(ctx, BLOOM_TEXTURE, particle.x, particle.y, sizeNow * 1.85f, particle.color, alpha * 0.36f, particle.rotation * 0.35f);
            drawTintedImage(ctx, particle.texture, particle.x, particle.y, sizeNow, particle.color, alpha, particle.rotation);
        }

        ctx.pose().popMatrix();
    }

    private void drawTintedImage(GuiGraphicsExtractor ctx, Identifier texture, float centerX, float centerY, float drawSize, int argbColor, float alpha, float rotationDeg) {
        if (alpha <= 0.004f) return;

        float half = drawSize * 0.5f;
        float x = centerX - half;
        float y = centerY - half;
        float r = ((argbColor >> 16) & 0xFF) / 255.0f;
        float g = ((argbColor >> 8) & 0xFF) / 255.0f;
        float b = (argbColor & 0xFF) / 255.0f;

        int tint = (Math.max(0, Math.min(255, Math.round(alpha * 255.0f))) << 24)
                | (argbColor & 0x00FFFFFF);

        ctx.pose().pushMatrix();
        try {
            ctx.pose().translate(centerX, centerY);
            ctx.pose().rotate((float) Math.toRadians(rotationDeg));
            ctx.pose().translate(-centerX, -centerY);
            ctx.blit(RenderPipelines.GUI_TEXTURED, texture, Mth.floor(x), Mth.floor(y),
                    0.0f, 0.0f, Math.max(1, Mth.ceil(drawSize)), Math.max(1, Mth.ceil(drawSize)),
                    1, 1, 1, 1, tint);
        } finally {
            ctx.pose().popMatrix();
        }
    }

    private static final class MouseParticle {
        float x;
        float y;
        float vx;
        float vy;
        final float size;
        float life;
        final float maxLife;
        float rotation;
        final float rotationSpeed;
        final Identifier texture;
        final int color;

        private MouseParticle(float x, float y, float vx, float vy, float size, float life, float maxLife,
                              float rotation, float rotationSpeed, Identifier texture, int color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.size = size;
            this.life = life;
            this.maxLife = maxLife;
            this.rotation = rotation;
            this.rotationSpeed = rotationSpeed;
            this.texture = texture;
            this.color = color;
        }
    }
}
