package fun.enoughvisuals.systems.webpanel;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import fun.enoughvisuals.systems.modules.modules.visual.WebPanels;
import net.minecraft.client.Minecraft;
import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Captures the already-rendered Minecraft color texture through the 26.3 GPU
 * readback API and exposes it as an in-process Chromium MediaStream frame.
 * It does not enumerate or access an operating-system camera.
 */
public final class MinecraftVirtualCamera {
    public static final int WIDTH = 640;
    public static final int HEIGHT = 360;
    private static final long FRAME_INTERVAL_NANOS = 83_333_333L; // 12 FPS

    private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Enough-Minecraft-Camera");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicBoolean ENCODING = new AtomicBoolean();

    private static GpuBuffer readbackBuffer;
    private static int readbackWidth;
    private static int readbackHeight;
    private static long lastCaptureNanos;
    private static volatile String latestFrameDataUrl;
    private static volatile long latestFrameSequence;

    private MinecraftVirtualCamera() {
    }

    public static long latestFrameSequence() {
        return latestFrameSequence;
    }

    public static String latestFrameDataUrl() {
        return latestFrameDataUrl;
    }

    public static boolean isRenderingVirtualView() {
        return false;
    }

    /** Copies the selected render stage into a CPU-readable staging buffer. */
    public static void captureFrame(boolean guiStage) {
        Minecraft client = Minecraft.getInstance();
        WebPanels webPanels = WebPanels.getInstance();
        if (client == null || client.level == null || client.player == null
                || webPanels == null || !webPanels.needsVirtualCameraFrames()) return;
        if (webPanels.streamVirtualCameraGui() != guiStage) return;
        if (!RenderSystem.isOnRenderThread() || !ENCODING.compareAndSet(false, true)) return;

        long now = System.nanoTime();
        if (now - lastCaptureNanos < FRAME_INTERVAL_NANOS) {
            ENCODING.set(false);
            return;
        }
        lastCaptureNanos = now;

        try {
            if (client.gameRenderer == null) {
                ENCODING.set(false);
                return;
            }

            RenderTarget source = client.gameRenderer.mainRenderTarget();
            GpuTexture colorTexture = source.getColorTexture();
            if (colorTexture == null || source.width <= 0 || source.height <= 0) {
                ENCODING.set(false);
                return;
            }

            ensureReadbackBuffer(source.width, source.height);
            GpuBuffer destination = readbackBuffer;
            int sourceWidth = source.width;
            int sourceHeight = source.height;

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.copyTextureToBuffer(
                    colorTexture,
                    destination,
                    0L,
                    () -> onReadbackComplete(destination, sourceWidth, sourceHeight),
                    0,
                    0,
                    0,
                    sourceWidth,
                    sourceHeight
            );
            encoder.submit();
        } catch (Throwable error) {
            ENCODING.set(false);
        }
    }

    private static void ensureReadbackBuffer(int width, int height) {
        if (readbackBuffer != null && readbackWidth == width && readbackHeight == height
                && !readbackBuffer.isClosed()) {
            return;
        }
        if (readbackBuffer != null && !readbackBuffer.isClosed()) {
            readbackBuffer.close();
        }
        long byteSize = Math.multiplyExact(Math.multiplyExact((long) width, height), 4L);
        readbackBuffer = RenderSystem.getDevice().createBuffer(
                () -> "Enough Visuals virtual camera readback",
                GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
                byteSize
        );
        readbackWidth = width;
        readbackHeight = height;
    }

    private static void onReadbackComplete(GpuBuffer buffer, int sourceWidth, int sourceHeight) {
        try (GpuBufferSlice.MappedView mapped = buffer.map(true, false)) {
            ByteBuffer pixels = mapped.data();
            byte[] rawBottomUp = downsampleRgbaToRgb(pixels, sourceWidth, sourceHeight);
            ENCODER.execute(() -> encodeFrame(rawBottomUp));
        } catch (Throwable error) {
            ENCODING.set(false);
        }
    }

    /**
     * MainTarget uses RGBA8_UNORM in Minecraft 26.3. The GPU copy is tightly
     * packed; nearest-neighbour sampling reduces the frame to the browser's
     * fixed 640x360 stream size while removing alpha.
     */
    private static byte[] downsampleRgbaToRgb(ByteBuffer source, int sourceWidth, int sourceHeight) {
        byte[] rgb = new byte[WIDTH * HEIGHT * 3];
        int sourceCapacity = source.capacity();

        for (int y = 0; y < HEIGHT; y++) {
            int srcY = Math.min(sourceHeight - 1, (int) ((long) y * sourceHeight / HEIGHT));
            for (int x = 0; x < WIDTH; x++) {
                int srcX = Math.min(sourceWidth - 1, (int) ((long) x * sourceWidth / WIDTH));
                int sourceIndex = (srcY * sourceWidth + srcX) * 4;
                int targetIndex = (y * WIDTH + x) * 3;
                if (sourceIndex + 2 >= sourceCapacity) continue;
                rgb[targetIndex] = source.get(sourceIndex);
                rgb[targetIndex + 1] = source.get(sourceIndex + 1);
                rgb[targetIndex + 2] = source.get(sourceIndex + 2);
            }
        }
        return rgb;
    }

    private static void encodeFrame(byte[] rawBottomUp) {
        ByteBuffer topDown = MemoryUtil.memAlloc(WIDTH * HEIGHT * 3);
        STBIWriteCallback callback = null;
        try {
            int stride = WIDTH * 3;
            for (int y = 0; y < HEIGHT; y++) {
                topDown.put(rawBottomUp, (HEIGHT - 1 - y) * stride, stride);
            }
            topDown.flip();

            ByteArrayOutputStream jpeg = new ByteArrayOutputStream(96 * 1024);
            callback = STBIWriteCallback.create((context, data, size) -> {
                ByteBuffer chunk = STBIWriteCallback.getData(data, size);
                byte[] bytes = new byte[size];
                chunk.get(bytes);
                jpeg.writeBytes(bytes);
            });
            int written = STBImageWrite.stbi_write_jpg_to_func(
                    callback, 0L, WIDTH, HEIGHT, 3, topDown, 72);
            if (written != 0 && jpeg.size() > 0) {
                latestFrameDataUrl = "data:image/jpeg;base64,"
                        + Base64.getEncoder().encodeToString(jpeg.toByteArray());
                latestFrameSequence++;
            }
        } catch (Throwable ignored) {
        } finally {
            if (callback != null) callback.free();
            MemoryUtil.memFree(topDown);
            ENCODING.set(false);
        }
    }
}
