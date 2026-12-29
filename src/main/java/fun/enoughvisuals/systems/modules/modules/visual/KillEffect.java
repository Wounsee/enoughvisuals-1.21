package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ColorSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Kill confirmation effect rendered as deferred geometry on Minecraft 26.3.
 * Beam and Burn remain configurable; Burn is a procedural flame plume rather
 * than an immediate-mode duplicate-player render.
 */
@Register(name = "Kill Effect", id = "kill_effect", description = "Animated kill beam or flame effect", category = Category.VISUAL)
public class KillEffect extends Module {
    private static final long CANDIDATE_TTL_MS = 2_600L;
    private static KillEffect INSTANCE;

    public final ModeSetting mode = add(new ModeSetting(
            "Режим", "mode", "Вид эффекта при убийстве", "Beam", "Beam", "Burn"));
    public final ModeSetting colorSource = add(new ModeSetting(
            "Источник цвета", "color_source", "Тема или свой цвет", "Тема", "Тема", "Свой"));
    public final ColorSetting accent = add(new ColorSetting(
            "Цвет", "color", "Собственный цвет эффекта", 0xFFE85CFF));
    public final SliderSetting lifetime = add(new SliderSetting(
            "Время горения", "lifetime", "Сколько длится эффект", 4.2, 2.0, 8.0, 0.05, "s"));
    public final SliderSetting lift = add(new SliderSetting(
            "Подлет", "lift", "Высота подъёма эффекта", 0.85, 0.0, 2.0, 0.05, "m"));
    public final SliderSetting beamHeight = add(new SliderSetting(
            "Высота луча", "beam_height", "Высота светового столба", 5.2, 1.5, 12.0, 0.5));
    public final SliderSetting beamWidth = add(new SliderSetting(
            "Ширина луча", "beam_width", "Ширина светового столба", 0.42, 0.08, 1.2, 0.02));
    public final SliderSetting beamDuration = add(new SliderSetting(
            "Длительность луча", "beam_duration", "Длительность светового луча", 2.2, 1.0, 5.0, 0.1, "s"));

    private final Map<Integer, Candidate> candidates = new HashMap<>();
    private final List<ActiveEffect> effects = new ArrayList<>();

    public KillEffect() {
        INSTANCE = this;
        accent.visibleWhen(() -> colorSource.is("Свой"));
        lifetime.visibleWhen(() -> mode.is("Burn"));
        lift.visibleWhen(() -> mode.is("Burn"));
        beamHeight.visibleWhen(() -> mode.is("Beam"));
        beamWidth.visibleWhen(() -> mode.is("Beam"));
        beamDuration.visibleWhen(() -> mode.is("Beam"));
    }

    public int getEffectiveColor() {
        return colorSource.is("Тема")
                ? fun.enoughvisuals.systems.modules.modules.client.CustomTheme.hudAccent()
                : accent.get();
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isEnabled();
    }

    public static void rememberCandidate(Entity target) {
        if (!active() || !(target instanceof Player player) || player == Minecraft.getInstance().player) return;
        long now = System.currentTimeMillis();
        INSTANCE.candidates.put(player.getId(), new Candidate(
                player.position(), now + CANDIDATE_TTL_MS, player.getId() * 7919 + player.tickCount));
    }

    public static void onKill(Entity target, int entityId) {
        if (!active()) return;
        long now = System.currentTimeMillis();
        Candidate candidate = null;
        if (target instanceof Player player && player != Minecraft.getInstance().player) {
            candidate = new Candidate(player.position(), now + CANDIDATE_TTL_MS,
                    player.getId() * 7919 + player.tickCount);
        }
        if (candidate == null) candidate = INSTANCE.candidates.remove(entityId);
        else INSTANCE.candidates.remove(entityId);
        if (candidate == null || candidate.expiresAtMs < now) return;
        INSTANCE.effects.add(new ActiveEffect(candidate.position, candidate.seed, now, INSTANCE.mode.is("Burn")));
    }

    @Override
    public void onTick() {
        long now = System.currentTimeMillis();
        candidates.entrySet().removeIf(entry -> entry.getValue().expiresAtMs < now);
    }

    public static void renderInWorld(LevelRenderContext context) {
        KillEffect module = INSTANCE;
        Minecraft client = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || context == null
                || client.player == null || client.level == null || module.effects.isEmpty()) return;

        Vec3 camera = client.gameRenderer.mainCamera().position();
        long now = System.currentTimeMillis();
        List<ColoredVertex> vertices = new ArrayList<>(module.effects.size() * 512);
        Iterator<ActiveEffect> iterator = module.effects.iterator();
        while (iterator.hasNext()) {
            ActiveEffect effect = iterator.next();
            float duration = effect.burn
                    ? module.lifetime.get().floatValue()
                    : module.beamDuration.get().floatValue();
            float progress = Math.max(0.0f, (now - effect.startedAtMs) / (duration * 1000.0f));
            if (progress >= 1.0f) {
                iterator.remove();
                continue;
            }
            module.appendEffect(vertices, camera, effect, progress, now);
        }
        if (vertices.isEmpty()) return;

        List<ColoredVertex> submitted = List.copyOf(vertices);
        SubmitNodeCollector collector = context.submitNodeCollector();
        PoseStack poseStack = context.poseStack();
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, consumer) -> {
            Matrix4f matrix = pose.pose();
            for (ColoredVertex vertex : submitted) {
                consumer.addVertex(matrix, vertex.x, vertex.y, vertex.z)
                        .setColor(vertex.r, vertex.g, vertex.b, vertex.a);
            }
        });
    }

    private void appendEffect(List<ColoredVertex> out, Vec3 camera,
                              ActiveEffect effect, float progress, long now) {
        float fadeIn = Math.min(1.0f, progress * 7.0f);
        float fadeOut = progress > 0.68f ? (1.0f - progress) / 0.32f : 1.0f;
        int alpha = Math.max(0, Math.min(230, Math.round(220.0f * fadeIn * fadeOut)));
        if (alpha <= 0) return;

        int color = getEffectiveColor();
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;

        float x = (float) (effect.position.x - camera.x);
        float y = (float) (effect.position.y - camera.y);
        float z = (float) (effect.position.z - camera.z);
        float spin = now / 1000.0f * (effect.burn ? 1.8f : 0.85f) + effect.seed * 0.001f;

        if (effect.burn) {
            float height = lift.get().floatValue() * (1.8f - 0.35f * progress);
            float radius = 0.18f + 0.28f * progress;
            appendPetals(out, x, y, z, height, radius, spin, red, green, blue, alpha, 7);
            appendRing(out, x, y + 0.035f, z, radius * (1.2f + progress), 0.045f,
                    spin * 0.2f, red, green, blue, alpha / 3, 32);
        } else {
            float height = beamHeight.get().floatValue() * (0.35f + 0.65f * progress);
            float radius = beamWidth.get().floatValue() * 0.45f;
            appendPetals(out, x, y, z, height, radius, spin, red, green, blue, alpha, 6);
            float ringRadius = radius * (1.4f + 2.0f * progress);
            appendRing(out, x, y + 0.025f, z, ringRadius, 0.04f,
                    -spin * 0.55f, red, green, blue, alpha / 3, 40);
        }
    }

    private static void appendPetals(List<ColoredVertex> out, float x, float y, float z,
                                     float height, float radius, float spin,
                                     int r, int g, int b, int alpha, int count) {
        for (int i = 0; i < count; i++) {
            float angle = spin + i * (float) (Math.PI * 2.0 / count);
            float dx = (float) Math.cos(angle) * radius;
            float dz = (float) Math.sin(angle) * radius;
            float twist = 0.28f + 0.08f * (i % 3);
            addQuad(out,
                    x - dx, y, z - dz,
                    x - dx * twist, y + height * 0.24f, z - dz * twist,
                    x + dx * twist, y + height, z + dz * twist,
                    x + dx, y + height * 0.18f, z + dz,
                    r, g, b, alpha);
        }
    }

    private static void appendRing(List<ColoredVertex> out, float x, float y, float z,
                                   float radius, float width, float spin,
                                   int r, int g, int b, int alpha, int segments) {
        for (int i = 0; i < segments; i++) {
            float a0 = spin + i / (float) segments * (float) (Math.PI * 2.0);
            float a1 = spin + (i + 1) / (float) segments * (float) (Math.PI * 2.0);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            addQuad(out,
                    x + c0 * (radius - width), y, z + s0 * (radius - width),
                    x + c0 * radius, y, z + s0 * radius,
                    x + c1 * radius, y, z + s1 * radius,
                    x + c1 * (radius - width), y, z + s1 * (radius - width),
                    r, g, b, alpha);
        }
    }

    private static void addQuad(List<ColoredVertex> out,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                int r, int g, int b, int a) {
        out.add(new ColoredVertex(x0, y0, z0, r, g, b, a));
        out.add(new ColoredVertex(x1, y1, z1, r, g, b, a));
        out.add(new ColoredVertex(x2, y2, z2, r, g, b, a));
        out.add(new ColoredVertex(x3, y3, z3, r, g, b, a));
    }

    private record Candidate(Vec3 position, long expiresAtMs, int seed) { }
    private record ColoredVertex(float x, float y, float z, int r, int g, int b, int a) { }

    private static final class ActiveEffect {
        final Vec3 position;
        final int seed;
        final long startedAtMs;
        final boolean burn;

        ActiveEffect(Vec3 position, int seed, long startedAtMs, boolean burn) {
            this.position = position;
            this.seed = seed;
            this.startedAtMs = startedAtMs;
            this.burn = burn;
        }
    }
}
