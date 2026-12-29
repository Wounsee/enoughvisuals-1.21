package fun.enoughvisuals.mixins.accessors;

import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Options.class)
public interface GameOptionsAccessor {
    @Accessor("fullscreenVideoModeString")
    void enoughvisuals$setFullscreenResolution(String fullscreenResolution);
}
