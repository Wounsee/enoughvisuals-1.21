package fun.enoughvisuals.mixins.accessors;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface HandledScreenAccessor {
    @Accessor("leftPos")
    int enough$getX();

    @Accessor("topPos")
    int enough$getY();

    @Accessor("hoveredSlot")
    Slot getFocusedSlot();
}
