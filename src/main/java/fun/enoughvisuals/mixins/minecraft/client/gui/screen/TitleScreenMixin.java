package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Keep the vanilla title screen on Minecraft 26.3. The old custom menu relies
 * on a large legacy render/UI surface; it can be re-enabled after a visual
 * smoke test on the target renderer. Keeping this mixin inert guarantees a
 * usable recovery screen when another optional UI subsystem fails.
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
}
