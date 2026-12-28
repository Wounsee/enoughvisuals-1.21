package fun.enoughvisuals.mixins.accessors;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemCooldowns;

@Mixin(ItemCooldowns.class)
public interface ItemCooldownManagerAccessor {
    @Accessor("cooldowns")
    Map<ResourceLocation, Object> enough$getEntries();

    @Accessor("tickCount")
    int enough$getTick();
}
