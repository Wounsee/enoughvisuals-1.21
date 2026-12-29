package fun.enoughvisuals.mixins.minecraft.world;

import fun.enoughvisuals.systems.modules.modules.utils.Optimization;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// In 1.21.4 LeavesBlock no longer overrides isSideInvisible; the method only
// exists on AbstractBlock, so the injection target has to be the superclass.
@Mixin(BlockBehaviour.class)
public abstract class LeavesBlockOptimizationMixin {
    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true)
    private void enough$hideInternalLeafFace(BlockState state, BlockState stateFrom,
                                             Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (Optimization.useSimpleLeaves()
                && (Object) this instanceof LeavesBlock
                && stateFrom.getBlock() instanceof LeavesBlock) {
            cir.setReturnValue(true);
        }
    }
}
