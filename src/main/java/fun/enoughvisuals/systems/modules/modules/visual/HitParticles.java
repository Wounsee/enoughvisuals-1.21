package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fun.enoughvisuals.mixins.accessors.GameRendererAccessor;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SelectSetting;
import fun.enoughvisuals.systems.modules.settings.Setting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

@Register(name = "Hit Particles", id = "hit_particles", description = "Партиклы при ударе", category = Category.VISUAL)
public class HitParticles extends Module {

    private static HitParticles INSTANCE;
    private static boolean registered = false;

    private static final ResourceLocation BLOOM_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/bloom.png");
    private static final ResourceLocation STAR1_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/particles/star1.png");
    private static final ResourceLocation STAR2_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/particles/star2.png");
    private static final ResourceLocation HEART_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/particles/heart.png");
    private static final ResourceLocation CROWN_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/particles/crown.png");
    private static final ResourceLocation LIGHTNING_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/particles/lightning.png");
    private static final ResourceLocation SNOWFLAKE_TEXTURE = ResourceLocation.fromNamespaceAndPath("enough", "textures/particles/snowflake.png");
    private static final ResourceLocation[] ALL_PARTICLE_TEXTURES = new ResourceLocation[]{
            STAR1_TEXTURE, STAR2_TEXTURE, HEART_TEXTURE, CROWN_TEXTURE, LIGHTNING_TEXTURE, SNOWFLAKE_TEXTURE, BLOOM_TEXTURE
    };

    private static final int MAX_PARTICLES = 600;
    private static final String STAR_1 = "Звезда 1";
    private static final String STAR_2 = "Звезда 2";
    private static final String HEART = "Сердце";
    private static final String CROWN = "Корона";
    private static final String LIGHTNING = "Молния";
    private static final String SNOWFLAKE = "Снежинка";
    private static final String BLOOM = "Bloom";
    private static final String[] TYPES = new String[]{STAR_1, STAR_2, HEART, CROWN, LIGHTNING, SNOWFLAKE, BLOOM};
    private static final String[] SELECT_TYPES = new String[]{"Star 1", "Star 2", "Heart", "Crown", "Lightning", "Snowflake", "Bloom"};
    private static final String SPAWN_NORMAL = "Обычный";
    private static final String SPAWN_APPEARING = "Появляющиеся";

    public final ModeSetting spawnStyle = add(new ModeSetting(
            "Вид",
            "spawn_style",
            "Как частицы появляются после удара",
            SPAWN_NORMAL,
            SPAWN_NORMAL,
            SPAWN_APPEARING
    ));

    public final ModeSetting mode = add(new ModeSetting(
            "Режим",
            "mode",
            "Как выбирать тип частицы",
            "Выбранный",
            "Выбранный",
            "Рандомно"
    ));

    public final ModeSetting type = add(new ModeSetting(
            "Тип",
            "type",
            "Тип частицы",
            "Звезда 1",
            "Звезда 1",
            "Звезда 2",
            "Сердце",
            "Корона",
            "Молния",
            "Снежинка",
            "Bloom"
    ));

    public final SelectSetting particleTypes = add(new SelectSetting(
            "Партиклы",
            "particles",
            "Можно выбрать несколько видов партиклов",
            defaults("Star 1"),
            SELECT_TYPES
    ));

    public final ColorSetting color = add(new ColorSetting(
            "Цвет",
            "color",
            "Цвет партиклов",
            0xFFFF3B30
    ));

    public final BooleanSetting rainbow = add(new BooleanSetting(
            "Радуга",
            "rainbow",
            "Плавно менять цвет частиц",
            false
    ));
    public final BooleanSetting disableCritParticles = add(new BooleanSetting(
            "Выключить частицы",
            "disable_crit_particles",
            "Отключает стандартные частицы крита Minecraft",
            false
    ));

    public final SliderSetting count = add(new SliderSetting(
            "Количество",
            "count",
            "Сколько партиклов спавнится за удар",
            26, 1, 80, 1
    ));

    public final SliderSetting size = add(new SliderSetting(
            "Размер",
            "size",
            "Базовый размер партиклов",
            14.0, 4.0, 40.0, 1.0
    ));

    public final SliderSetting life = add(new SliderSetting(
            "Время жизни",
            "life",
            "Сколько тиков живут партиклы",
            42.0, 10.0, 120.0, 1.0
    ));

    public final SliderSetting speed = add(new SliderSetting(
            "Скорость",
            "speed",
            "Начальная скорость разлёта партиклов",
            1.0, 0.1, 3.0, 0.05
    ));

    private final Random random = new Random();
    private final List<HitParticle> particles = new ArrayList<>();
    private long lastUpdateMs = 0L;

    public HitParticles() {
        INSTANCE = this;
        mode.visibleWhen(() -> false);
        type.visibleWhen(() -> false);
        type.visibleWhen(() -> mode.is("Выбранный"));
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            HudRenderCallback.EVENT.register(this::onRender2D);
            registered = true;
        }
    }

    @Override
    protected void onDisable() {
        particles.clear();
        lastUpdateMs = 0L;
    }

    @Override
    public void onTick() {
        if (!isInGame()) {
            particles.clear();
            lastUpdateMs = 0L;
        }
    }

    @Override
    public List<Setting<?>> getVisibleSettings() {
        List<Setting<?>> visible = new ArrayList<>(super.getVisibleSettings());
        visible.remove(mode);
        visible.remove(type);
        return visible;
    }

    public static void onHit(Entity target) {
        if (INSTANCE == null || !INSTANCE.isEnabled()) return;
        if (mc.player == null || mc.level == null || target == null) return;
        if (!INSTANCE.isVisibleTarget(target)) return;
        INSTANCE.spawnBurst(target);
    }

    public static boolean shouldDisableCritParticles() {
        return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.disableCritParticles.get();
    }

    private void spawnBurst(Entity target) {
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter().add(0.0, -target.getBbHeight() * 0.08, 0.0);
        int count = (int) this.count.get().doubleValue();
        float speedMul = speed.get().floatValue();
        float baseLife = life.get().floatValue();
        float baseSize = size.get().floatValue();
        boolean appearing = spawnStyle.is(SPAWN_APPEARING);

        for (int i = 0; i < count; i++) {
            while (particles.size() >= MAX_PARTICLES) {
                particles.remove(0);
            }

            ParticleMotion motion = appearing
                    ? appearingMotion(box, speedMul)
                    : normalMotion(center, speedMul);

            float pLife = baseLife + random.nextFloat() * 20f;
            float pSize = baseSize + random.nextFloat() * 10.0f;
            float rotation = random.nextFloat() * 360f;
            float rotationSpeed = (random.nextFloat() - 0.5f) * 24f;
            ResourceLocation texture = pickTexture();
            int particleColor = rainbow.get() ? rainbowColor(i * 27f + random.nextFloat() * 45f) : color.get() & 0x00FFFFFF;

            particles.add(new HitParticle(
                    motion.pos,
                    motion.initialVelocity,
                    motion.launchVelocity,
                    pLife,
                    pLife,
                    pSize,
                    rotation,
                    rotationSpeed,
                    texture,
                    particleColor,
                    motion.appearDelay
            ));
        }
    }

    private ParticleMotion normalMotion(Vec3 center, float speedMul) {
        double angle = random.nextDouble() * Math.PI * 2.0;
        double verticalAngle = Math.toRadians(16.0 + random.nextDouble() * 44.0);
        double spd = (0.036 + random.nextDouble() * 0.066) * speedMul;
        double horizontalSpeed = Math.cos(verticalAngle) * spd;
        double rise = Math.sin(verticalAngle) * spd + 0.009;
        Vec3 velocity = new Vec3(Math.cos(angle) * horizontalSpeed, rise, Math.sin(angle) * horizontalSpeed);
        return new ParticleMotion(center, velocity, velocity, 0f);
    }

    private ParticleMotion appearingMotion(AABB box, float speedMul) {
        Vec3 center = box.getCenter();
        double padding = 0.16 + random.nextDouble() * 0.24;
        double x = Mth.lerp(random.nextDouble(), box.minX, box.maxX);
        double y = Mth.lerp(random.nextDouble(), box.minY, box.maxY);
        double z = Mth.lerp(random.nextDouble(), box.minZ, box.maxZ);

        int face = random.nextInt(5);
        if (face == 0) {
            x = box.minX - padding;
        } else if (face == 1) {
            x = box.maxX + padding;
        } else if (face == 2) {
            z = box.minZ - padding;
        } else if (face == 3) {
            z = box.maxZ + padding;
        } else {
            y = box.minY - padding * 0.55;
        }

        Vec3 spawnPos = new Vec3(x, y, z);
        Vec3 fromCenter = spawnPos.subtract(center);
        Vec3 side = new Vec3(fromCenter.x, 0.0, fromCenter.z);
        if (side.lengthSqr() < 1.0E-5) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
        }
        side = side.normalize();

        double sideSpeed = (0.040 + random.nextDouble() * 0.078) * speedMul;
        double downSpeed = (0.010 + random.nextDouble() * 0.040) * speedMul;
        Vec3 launchVelocity = side.scale(sideSpeed).add(0.0, -downSpeed, 0.0);
        Vec3 initialVelocity = side.scale(sideSpeed * (0.03 + random.nextDouble() * 0.04)).add(0.0, -downSpeed * 0.18, 0.0);
        float appearDelay = 6.0f + random.nextFloat() * 5.0f;
        return new ParticleMotion(spawnPos, initialVelocity, launchVelocity, appearDelay);
    }

    private ResourceLocation pickTexture() {
        if (particleTypes != null) {
            Set<String> selected = particleTypes.get();
            if (selected.isEmpty()) return STAR1_TEXTURE;

            int index = random.nextInt(selected.size());
            int i = 0;
            String picked = "Star 1";
            for (String option : selected) {
                if (i++ == index) {
                    picked = option;
                    break;
                }
            }

            return switch (picked) {
                case "Star 2" -> STAR2_TEXTURE;
                case "Heart" -> HEART_TEXTURE;
                case "Crown" -> CROWN_TEXTURE;
                case "Lightning" -> LIGHTNING_TEXTURE;
                case "Snowflake" -> SNOWFLAKE_TEXTURE;
                case "Bloom" -> BLOOM_TEXTURE;
                default -> STAR1_TEXTURE;
            };
        }

        if (mode.is("Рандомно")) {
            return ALL_PARTICLE_TEXTURES[random.nextInt(ALL_PARTICLE_TEXTURES.length)];
        }

        return switch (type.get()) {
            case "Звезда 2" -> STAR2_TEXTURE;
            case "Сердце" -> HEART_TEXTURE;
            case "Корона" -> CROWN_TEXTURE;
            case "Молния" -> LIGHTNING_TEXTURE;
            case "Снежинка" -> SNOWFLAKE_TEXTURE;
            case "Bloom" -> BLOOM_TEXTURE;
            default -> STAR1_TEXTURE;
        };
    }

    private void onRender2D(GuiGraphics ctx, DeltaTracker tickCounter) {
        if (!isEnabled() || mc.player == null || mc.level == null) return;
        if (particles.isEmpty()) return;

        long now = System.currentTimeMillis();
        updateParticles(now);

        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition();
        float tickDelta = tickCounter.getGameTimeDeltaPartialTick(true);
        for (HitParticle particle : particles) {
            if (!isPointVisible(eye, particle.pos)) continue;

            Vec3 screen = projectToScreen(particle.pos.x, particle.pos.y, particle.pos.z, camera, tickDelta);
            if (screen == null) continue;

            float lifeRatio = particle.life / particle.maxLife;
            float fade = lifeRatio * lifeRatio;
            if (fade <= 0.01f) continue;

            float progress = 1f - lifeRatio;
            float distance = (float) camera.getPosition().distanceTo(particle.pos);
            float distanceScale = Mth.clamp(1.38f - distance * 0.065f, 0.66f, 1.28f);
            float appear = easeOutCubic(particle.appearFactor());
            float size = particle.baseSize * distanceScale * (0.96f + progress * 0.55f) * (0.34f + appear * 0.66f);

            float px = (float) screen.x;
            float py = (float) screen.y;
            float alpha = Mth.clamp(fade * 1.28f * appear, 0.0f, 1.0f);

            drawParticle(ctx, particle, px, py, size, alpha);
        }
    }

    private void drawParticle(GuiGraphics ctx, HitParticle particle, float x, float y, float size, float alpha) {
        float bloomSize = size * 1.9f;
        drawTintedImage(ctx, BLOOM_TEXTURE, x, y, bloomSize, particle.rgbColor, alpha * 0.52f, particle.rotation * 0.4f);
        drawTintedImage(ctx, particle.texture, x, y, size, particle.rgbColor, alpha, particle.rotation);
    }

    private void drawTintedImage(GuiGraphics ctx, ResourceLocation texture, float centerX, float centerY, float size, int rgbColor, float alpha, float rotationDeg) {
        if (alpha <= 0.004f) return;

        float x = centerX - size * 0.5f;
        float y = centerY - size * 0.5f;
        float r = ((rgbColor >> 16) & 0xFF) / 255f;
        float g = ((rgbColor >> 8) & 0xFF) / 255f;
        float b = (rgbColor & 0xFF) / 255f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(CoreShaders.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, texture);

        ctx.pose().pushPose();
        ctx.pose().translate(centerX, centerY, 0f);
        ctx.pose().mulPose(new Quaternionf().rotateZ((float) Math.toRadians(rotationDeg)));
        ctx.pose().translate(-centerX, -centerY, 0f);

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        var matrix = ctx.pose().last().pose();

        buffer.addVertex(matrix, x, y, 0f).setUv(0f, 0f).setColor(r, g, b, alpha);
        buffer.addVertex(matrix, x, y + size, 0f).setUv(0f, 1f).setColor(r, g, b, alpha);
        buffer.addVertex(matrix, x + size, y + size, 0f).setUv(1f, 1f).setColor(r, g, b, alpha);
        buffer.addVertex(matrix, x + size, y, 0f).setUv(1f, 0f).setColor(r, g, b, alpha);
        BufferUploader.drawWithShader(buffer.buildOrThrow());

        ctx.pose().popPose();
        RenderSystem.disableBlend();
    }

    private void updateParticles(long now) {
        if (lastUpdateMs == 0L) {
            lastUpdateMs = now;
            return;
        }

        float dt = (now - lastUpdateMs) / 16.6667f;
        lastUpdateMs = now;
        if (dt <= 0f) return;
        dt = Math.min(dt, 3.0f);

        Iterator<HitParticle> iterator = particles.iterator();
        while (iterator.hasNext()) {
            HitParticle p = iterator.next();
            p.life -= dt;
            if (p.life <= 0f) {
                iterator.remove();
                continue;
            }

            if (p.appearDelay > 0f) {
                p.appearDelay = Math.max(0f, p.appearDelay - dt);
                p.pos = p.pos.add(p.velocity.scale(dt));
                if (p.appearDelay <= 0f) {
                    p.velocity = p.launchVelocity;
                }
            } else {
                p.pos = p.pos.add(p.velocity.scale(dt));
                p.velocity = p.velocity.scale(Math.pow(0.945, dt));
                p.velocity = p.velocity.add(0.0, -0.0013 * dt, 0.0);
            }
            p.rotation += p.rotationSpeed * dt;
        }
    }

    private float easeOutCubic(float value) {
        float t = 1.0f - Mth.clamp(value, 0.0f, 1.0f);
        return 1.0f - t * t * t;
    }

    private boolean isVisibleTarget(Entity target) {
        Vec3 eye = mc.player.getEyePosition(1.0f);
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter();

        if (isPointVisible(eye, center)) return true;
        if (isPointVisible(eye, new Vec3(center.x, box.maxY - 0.05, center.z))) return true;
        if (isPointVisible(eye, new Vec3(center.x, box.minY + 0.05, center.z))) return true;
        if (isPointVisible(eye, new Vec3(box.minX + 0.07, center.y, center.z))) return true;
        if (isPointVisible(eye, new Vec3(box.maxX - 0.07, center.y, center.z))) return true;
        if (isPointVisible(eye, new Vec3(center.x, center.y, box.minZ + 0.07))) return true;
        return isPointVisible(eye, new Vec3(center.x, center.y, box.maxZ - 0.07));
    }

    private int rainbowColor(float offset) {
        float hue = ((System.currentTimeMillis() % 6000L) / 6000f + offset / 360f) % 1.0f;
        return java.awt.Color.HSBtoRGB(hue, 0.58f, 1.0f) & 0x00FFFFFF;
    }

    private boolean isPointVisible(Vec3 from, Vec3 to) {
        ClipContext context = new ClipContext(
                from,
                to,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                mc.player
        );
        BlockHitResult hit = mc.level.clip(context);
        if (hit.getType() == HitResult.Type.MISS) return true;

        double hitDistSq = from.distanceToSqr(hit.getLocation());
        double pointDistSq = from.distanceToSqr(to);
        return hitDistSq + 1.0E-4 >= pointDistSq;
    }

    private Vec3 projectToScreen(double x, double y, double z, Camera camera, float tickDelta) {
        Vec3 camPos = camera.getPosition();
        Vector4f pos = new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1.0f);

        Quaternionf rotation = new Quaternionf(camera.rotation()).conjugate();
        pos.rotate(rotation);

        if (pos.z >= 0) return null;

        GameRendererAccessor gameRendererAccessor = (GameRendererAccessor) mc.gameRenderer;
        double fov = gameRendererAccessor.invokeGetFov(camera, tickDelta, true);
        float halfFovTan = (float) Math.tan(Math.toRadians(fov) / 2.0);

        float screenWidth = mc.getWindow().getGuiScaledWidth();
        float screenHeight = mc.getWindow().getGuiScaledHeight();
        float scale = (screenHeight / 2.0f) / halfFovTan;

        float screenX = screenWidth / 2.0f + (pos.x / -pos.z) * scale;
        float screenY = screenHeight / 2.0f - (pos.y / -pos.z) * scale;

        if (screenX < -256 || screenX > screenWidth + 256 || screenY < -256 || screenY > screenHeight + 256) {
            return null;
        }
        return new Vec3(screenX, screenY, 0.0);
    }

    private record ParticleMotion(Vec3 pos, Vec3 initialVelocity, Vec3 launchVelocity, float appearDelay) {
    }

    private static LinkedHashSet<String> defaults(String... values) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String value : values) {
            set.add(value);
        }
        return set;
    }

    private static final class HitParticle {
        Vec3 pos;
        Vec3 velocity;
        final Vec3 launchVelocity;
        float life;
        final float maxLife;
        final float baseSize;
        float rotation;
        final float rotationSpeed;
        final ResourceLocation texture;
        final int rgbColor;
        float appearDelay;
        final float maxAppearDelay;

        private HitParticle(Vec3 pos, Vec3 velocity, Vec3 launchVelocity, float life, float maxLife, float baseSize,
                            float rotation, float rotationSpeed, ResourceLocation texture, int rgbColor, float appearDelay) {
            this.pos = pos;
            this.velocity = velocity;
            this.launchVelocity = launchVelocity;
            this.life = life;
            this.maxLife = maxLife;
            this.baseSize = baseSize;
            this.rotation = rotation;
            this.rotationSpeed = rotationSpeed;
            this.texture = texture;
            this.rgbColor = rgbColor;
            this.appearDelay = appearDelay;
            this.maxAppearDelay = appearDelay;
        }

        private float appearFactor() {
            if (maxAppearDelay <= 0f) return 1f;
            return 1f - Mth.clamp(appearDelay / maxAppearDelay, 0f, 1f);
        }
    }
}
