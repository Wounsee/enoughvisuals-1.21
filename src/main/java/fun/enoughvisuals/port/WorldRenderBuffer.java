package fun.enoughvisuals.port;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;

public final class WorldRenderBuffer {
   private static final int INT_VALUE = 262144;
   private static final ByteBufferBuilder BUFFER_ALLOCATOR = new ByteBufferBuilder(262144);
   private static final BufferSource IMMEDIATE = MultiBufferSource.immediate(BUFFER_ALLOCATOR);

   private WorldRenderBuffer() {
   }

   public static BufferSource getIMMEDIATE() {
      return IMMEDIATE;
   }

   public static boolean check(Minecraft minecraftClient) {
      if (minecraftClient != null && minecraftClient.getWindow() != null) {
         Window window = minecraftClient.getWindow();
         return !window.isMinimized() && window.getWidth() > 0 && window.getHeight() > 0;
      } else {
         return false;
      }
   }

   public static void invoke() {
      IMMEDIATE.endBatch();
      BUFFER_ALLOCATOR.clear();
   }
}
