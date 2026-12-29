package fun.enoughvisuals.mixins.minecraft.client.gui.hud;

import fun.enoughvisuals.systems.hud.HudTopInset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerListHudInsetMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Nullable
    private Component header;

    @Shadow
    @Nullable
    private Component footer;

    /**
     * Reproduces the vertical layout of the vanilla list — header block, then
     * one 9px line per row, then the footer — so client widgets know where it
     * ends. Only the bottom edge is needed, which keeps this independent of the
     * column and width maths.
     */
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void enough$reportOccupiedHeight(GuiGraphicsExtractor context, int scaledWindowWidth,
                                             Scoreboard scoreboard,
                                             @Nullable Objective objective,
                                             CallbackInfo ci) {
        if (minecraft.getConnection() == null) {
            return;
        }
        int entries = minecraft.getConnection().getListedOnlinePlayers().size();
        if (entries <= 0) {
            return;
        }
        int rows = entries;
        int columns = 1;
        while (rows > 20) {
            rows = (entries + ++columns - 1) / columns;
        }

        int wrapWidth = scaledWindowWidth - 50;
        float bottom = 10f;
        if (header != null) {
            bottom += minecraft.font.split(header, wrapWidth).size() * 9 + 1;
        }
        bottom += rows * 9;
        if (footer != null) {
            bottom += 1 + minecraft.font.split(footer, wrapWidth).size() * 9;
        }
        HudTopInset.reportPlayerListBottom(bottom);
    }
}
