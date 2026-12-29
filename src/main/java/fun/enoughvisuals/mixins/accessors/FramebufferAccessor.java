package fun.enoughvisuals.mixins.accessors;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderTarget.class)
public interface FramebufferAccessor {
    @Accessor("frameBufferId")
    int getFbo();
}
