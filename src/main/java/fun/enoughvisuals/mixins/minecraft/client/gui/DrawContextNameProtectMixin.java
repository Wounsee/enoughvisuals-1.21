package fun.enoughvisuals.mixins.minecraft.client.gui;

import fun.enoughvisuals.systems.modules.modules.utils.NameProtect;
import net.minecraft.client.gui.GuiGraphicsExtractorExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiGraphicsExtractor.class)
public class DrawContextNameProtectMixin {

    @ModifyVariable(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V", at = @At("HEAD"), argsOnly = true)
    private String enough$protectCenteredString(String text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V", at = @At("HEAD"), argsOnly = true)
    private Component enough$protectCenteredText(Component text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V", at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence enough$protectCenteredOrdered(FormattedCharSequence text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I", at = @At("HEAD"), argsOnly = true)
    private String enough$protectShadowString(String text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I", at = @At("HEAD"), argsOnly = true)
    private String enough$protectString(String text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I", at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence enough$protectShadowOrdered(FormattedCharSequence text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I", at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence enough$protectOrdered(FormattedCharSequence text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I", at = @At("HEAD"), argsOnly = true)
    private Component enough$protectShadowText(Component text) {
        return NameProtect.protect(text);
    }

    @ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I", at = @At("HEAD"), argsOnly = true)
    private Component enough$protectText(Component text) {
        return NameProtect.protect(text);
    }
}
