package fun.enoughvisuals.mixins.minecraft.client.gui.screen;

import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The 1.21.4 splash overlay used immediate GL state, NativeImage uploads and
 * GuiGraphics redirects. 26.3 routes this overlay through GUI extraction and
 * RenderPearl, so the legacy hooks are disabled until the splash treatment is
 * reimplemented on that pipeline. The vanilla loading overlay remains intact.
 */
@Mixin(LoadingOverlay.class)
public abstract class SplashOverlayMixin {
}
