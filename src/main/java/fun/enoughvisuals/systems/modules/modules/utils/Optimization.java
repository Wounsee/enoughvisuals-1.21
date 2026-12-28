package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.OptionInstance;
import net.minecraft.server.level.ParticleStatus;

@Register(
        name = "Optimization",
        id = "optimization",
        description = "Комплексная оптимизация клиента и плавности кадров",
        category = Category.UTILS
)
public final class Optimization extends Module {
    private static final int VANILLA_UNLIMITED_FPS = 260;
    private static final int FULL_RENDER_BUDGET_FPS = 240;
    private static Optimization instance;

    public final BooleanSetting minecraftSettings = add(new BooleanSetting(
            "Настройки Minecraft", "minecraft_settings", "Применяет быстрые встроенные настройки графики", true));
    public final SliderSetting chunkDistance = add(new SliderSetting(
            "Прогрузка чанков", "chunk_distance", "Дальность прорисовки при активной оптимизации",
            8, 2, 32, 1, " чанков"));
    public final BooleanSetting fastGraphics = add(new BooleanSetting(
            "Быстрая графика", "fast_graphics", "Отключает AO и включает быстрый режим графики", true));
    public final BooleanSetting minimalParticles = add(new BooleanSetting(
            "Минимум частиц", "minimal_particles", "Уменьшает количество ванильных частиц", true));
    public final BooleanSetting limitParticles = add(new BooleanSetting(
            "Лимит частиц", "limit_particles", "Ограничивает дальность и число частиц за тик", true));
    public final SliderSetting particleDistance = add(new SliderSetting(
            "Дистанция частиц", "particle_distance", "Максимальная дистанция создания частиц",
            32, 8, 128, 4, " блоков"));
    public final SliderSetting particleCap = add(new SliderSetting(
            "Потолок частиц", "particle_cap", "Максимум новых частиц за игровой тик",
            1500, 100, 5000, 100));
    public final BooleanSetting simpleLeaves = add(new BooleanSetting(
            "Упрощённая листва", "simple_leaves", "Не рисует внутренние грани соседних листьев", true));
    public final SliderSetting entityDistance = add(new SliderSetting(
            "Дистанция сущностей", "entity_distance", "Множитель встроенной дистанции сущностей",
            50, 50, 100, 5, "%"));
    public final BooleanSetting threadBoost = add(new BooleanSetting(
            "Приоритет потоков", "thread_boost", "Повышает приоритет render и chunk-worker потоков", true));

    private Integer originalViewDistance;
    private Boolean originalAo;
    private Integer originalMaxFps;
    private Boolean originalRawMouse;
    private Boolean originalVsync;
    private GraphicsPreset originalGraphicsPreset;
    private final Map<OptionInstance<?>, Object> originalPresetOptions = new IdentityHashMap<>();
    private ParticleStatus originalParticlesMode;
    private Double originalEntityDistance;

    private Thread renderThread;
    private int originalRenderThreadPriority = Thread.NORM_PRIORITY;
    private final Map<Thread, Integer> originalWorkerPriorities = new ConcurrentHashMap<>();
    private int tickCounter;
    private int currentParticleCount;
    private final OptimizationFrameScheduler frameScheduler = new OptimizationFrameScheduler();

    public Optimization() {
        instance = this;
        chunkDistance.visibleWhen(minecraftSettings::get);
        fastGraphics.visibleWhen(minecraftSettings::get);
        minimalParticles.visibleWhen(minecraftSettings::get);
        simpleLeaves.visibleWhen(minecraftSettings::get);
        entityDistance.visibleWhen(minecraftSettings::get);
        particleDistance.visibleWhen(limitParticles::get);
        particleCap.visibleWhen(limitParticles::get);
    }

    @Override
    protected void onEnable() {
        instance = this;
        tickCounter = 0;
        currentParticleCount = 0;
        captureOriginalOptions();
        applyThreadBoost();
        applyMinecraftSettings();
        frameScheduler.allowAll();
    }

    @Override
    protected void onDisable() {
        restoreOptions();
        restoreThreadPriorities();
        frameScheduler.allowAll();
    }

    @Override
    public void onTick() {
        tickCounter++;
        currentParticleCount = 0;
        if (tickCounter % 20 == 0) applyMinecraftSettings();
        if (threadBoost.get()) {
            if (renderThread == null) applyThreadBoost();
            else if (tickCounter % 100 == 0) tuneWorkerThreads();
        } else if (renderThread != null || !originalWorkerPriorities.isEmpty()) {
            restoreThreadPriorities();
        }
    }

    public static boolean shouldSpawnParticle(double x, double y, double z) {
        Optimization optimization = instance;
        if (optimization == null || !optimization.isEnabled() || !optimization.limitParticles.get()) return true;
        if (mc.player == null) return true;
        double maxDistance = optimization.particleDistance.get();
        if (mc.player.distanceToSqr(x, y, z) > maxDistance * maxDistance) return false;
        if (optimization.currentParticleCount >= optimization.particleCap.get().intValue()) return false;
        optimization.currentParticleCount++;
        return true;
    }

    public static boolean useSimpleLeaves() {
        Optimization optimization = instance;
        return optimization != null && optimization.isEnabled()
                && optimization.minecraftSettings.get() && optimization.simpleLeaves.get();
    }

    public static boolean forceUnlimitedFps() {
        Optimization optimization = instance;
        return optimization != null && optimization.isEnabled();
    }

    public static void tickFrame() {
        Optimization optimization = instance;
        if (optimization == null || !optimization.isEnabled()) {
            if (optimization != null) optimization.frameScheduler.allowAll();
            return;
        }
        optimization.frameScheduler.tick(System.nanoTime(), FULL_RENDER_BUDGET_FPS, true);
    }

    public static boolean shouldRenderFrame() {
        Optimization optimization = instance;
        return optimization == null || !optimization.isEnabled() || optimization.frameScheduler.shouldRender();
    }

    private void captureOriginalOptions() {
        if (mc.options == null) return;
        if (originalViewDistance == null) originalViewDistance = mc.options.renderDistance().get();
        if (originalAo == null) originalAo = mc.options.ambientOcclusion().get();
        if (originalMaxFps == null) originalMaxFps = mc.options.framerateLimit().get();
        if (originalRawMouse == null) originalRawMouse = mc.options.rawMouseInput().get();
        if (originalVsync == null) originalVsync = mc.options.enableVsync().get();
        if (originalGraphicsPreset == null) originalGraphicsPreset = mc.options.graphicsPreset().get();
        capturePresetOption(mc.options.biomeBlendRadius());
        capturePresetOption(mc.options.prioritizeChunkUpdates());
        capturePresetOption(mc.options.simulationDistance());
        capturePresetOption(mc.options.cloudStatus());
        capturePresetOption(mc.options.mipmapLevels());
        capturePresetOption(mc.options.entityShadows());
        capturePresetOption(mc.options.menuBackgroundBlurriness());
        capturePresetOption(mc.options.cloudRange());
        capturePresetOption(mc.options.cutoutLeaves());
        capturePresetOption(mc.options.improvedTransparency());
        capturePresetOption(mc.options.weatherRadius());
        capturePresetOption(mc.options.maxAnisotropyBit());
        capturePresetOption(mc.options.textureFiltering());
        if (originalParticlesMode == null) originalParticlesMode = mc.options.particles().get();
        if (originalEntityDistance == null) originalEntityDistance = mc.options.entityDistanceScaling().get();
    }

    private void capturePresetOption(OptionInstance<?> option) {
        originalPresetOptions.putIfAbsent(option, option.get());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void restorePresetOption(OptionInstance option, Object value) {
        option.set(value);
    }

    private void applyMinecraftSettings() {
        if (mc.options == null) return;
        captureOriginalOptions();
        boolean reloadRenderer = false;

        if (mc.options.enableVsync().get()) mc.options.enableVsync().set(false);
        if (!mc.options.rawMouseInput().get()) mc.options.rawMouseInput().set(true);
        if (mc.options.framerateLimit().get() != VANILLA_UNLIMITED_FPS) {
            mc.options.framerateLimit().set(VANILLA_UNLIMITED_FPS);
        }

        if (minecraftSettings.get()) {
            // 26.3 replaced GraphicsMode with a preset that applies a group of
            // rendering options. Their original values are snapshotted above.
            if (fastGraphics.get() && mc.options.graphicsPreset().get() != GraphicsPreset.FAST) {
                mc.options.graphicsPreset().set(GraphicsPreset.FAST);
                reloadRenderer = true;
            }

            int viewDistance = chunkDistance.get().intValue();
            if (mc.options.renderDistance().get() != viewDistance) {
                mc.options.renderDistance().set(viewDistance);
                reloadRenderer = true;
            }
            if (fastGraphics.get() && mc.options.ambientOcclusion().get()) {
                mc.options.ambientOcclusion().set(false);
            }
            if (minimalParticles.get() && mc.options.particles().get() != ParticleStatus.MINIMAL) {
                mc.options.particles().set(ParticleStatus.MINIMAL);
            }
            double distanceScale = entityDistance.get() / 100.0;
            if (Math.abs(mc.options.entityDistanceScaling().get() - distanceScale) > 0.001) {
                mc.options.entityDistanceScaling().set(distanceScale);
            }
        }

        if (reloadRenderer && mc.levelRenderer != null) mc.levelRenderer.allChanged();
    }

    private void restoreOptions() {
        if (mc.options == null) return;
        boolean reloadRenderer = false;
        if (originalViewDistance != null) {
            mc.options.renderDistance().set(originalViewDistance);
            reloadRenderer = true;
        }
        if (originalAo != null) mc.options.ambientOcclusion().set(originalAo);
        if (originalMaxFps != null) mc.options.framerateLimit().set(originalMaxFps);
        if (originalRawMouse != null) mc.options.rawMouseInput().set(originalRawMouse);
        if (originalVsync != null) mc.options.enableVsync().set(originalVsync);
        if (originalGraphicsPreset != null) {
            mc.options.graphicsPreset().set(originalGraphicsPreset);
            reloadRenderer = true;
        }
        for (Map.Entry<OptionInstance<?>, Object> entry : originalPresetOptions.entrySet()) {
            restorePresetOption(entry.getKey(), entry.getValue());
        }
        originalPresetOptions.clear();
        if (originalParticlesMode != null) mc.options.particles().set(originalParticlesMode);
        if (originalEntityDistance != null) mc.options.entityDistanceScaling().set(originalEntityDistance);
        if (reloadRenderer && mc.levelRenderer != null) mc.levelRenderer.allChanged();

        originalViewDistance = null;
        originalAo = null;
        originalMaxFps = null;
        originalRawMouse = null;
        originalVsync = null;
        originalGraphicsPreset = null;
        originalParticlesMode = null;
        originalEntityDistance = null;
    }

    private void applyThreadBoost() {
        if (!threadBoost.get()) return;
        try {
            renderThread = Thread.currentThread();
            originalRenderThreadPriority = renderThread.getPriority();
            renderThread.setPriority(Math.min(Thread.MAX_PRIORITY, 8));
        } catch (Throwable ignored) {
        }
        tuneWorkerThreads();
    }

    private void tuneWorkerThreads() {
        if (!threadBoost.get()) return;
        try {
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (thread == null || !thread.isAlive()) continue;
                String name = thread.getName();
                boolean chunkWorker = name.contains("Chunk Render")
                        || name.contains("Chunk Renderer")
                        || name.contains("Sodium Chunk")
                        || name.contains("Main-Worker")
                        || name.contains("Worker-Main");
                if (!chunkWorker) continue;
                originalWorkerPriorities.putIfAbsent(thread, thread.getPriority());
                if (thread.getPriority() < 7) thread.setPriority(7);
            }
        } catch (Throwable ignored) {
        }
    }

    private void restoreThreadPriorities() {
        if (renderThread != null) {
            try {
                renderThread.setPriority(originalRenderThreadPriority);
            } catch (Throwable ignored) {
            }
            renderThread = null;
        }
        for (Map.Entry<Thread, Integer> entry : originalWorkerPriorities.entrySet()) {
            try {
                if (entry.getKey().isAlive()) entry.getKey().setPriority(entry.getValue());
            } catch (Throwable ignored) {
            }
        }
        originalWorkerPriorities.clear();
    }
}
