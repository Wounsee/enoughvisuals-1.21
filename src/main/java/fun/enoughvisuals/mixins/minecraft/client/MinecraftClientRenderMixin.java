package fun.enoughvisuals.mixins.minecraft.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Minecraft.class)
public abstract class MinecraftClientRenderMixin {
    // The main frame loop is intentionally left entirely to Minecraft/Sodium.
    // EnoughVisuals no longer runs a second frame scheduler from runTick().
}
