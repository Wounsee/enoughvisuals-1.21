package fun.enoughvisuals.mixins.accessors;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftClientAccessor {
    @Accessor("rightClickDelay")
    void setItemUseCooldown(int itemUseCooldown);

    @Mutable
    @Accessor("user")
    void enough$setSession(User session);

    @Mutable
    @Accessor("profileKeyPairManager")
    void enough$setProfileKeys(ProfileKeyPairManager profileKeys);

    @Mutable
    @Accessor("mainRenderTarget")
    void enough$setFramebuffer(RenderTarget framebuffer);
}
