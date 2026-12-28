package fun.enoughvisuals.mixins.accessors;

import com.mojang.blaze3d.shaders.Uniform;
import java.util.Map;
import net.minecraft.client.renderer.CompiledShaderProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value={CompiledShaderProgram.class})
public interface ShaderProgramAccessor {
    @Accessor
    public Map<String, Uniform> getUniformsByName();
}
