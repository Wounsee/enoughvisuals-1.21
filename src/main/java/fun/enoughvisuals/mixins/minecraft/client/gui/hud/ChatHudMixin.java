package fun.enoughvisuals.mixins.minecraft.client.gui.hud;

import fun.enoughvisuals.systems.modules.modules.visual.Animations;
import fun.enoughvisuals.systems.modules.modules.client.Globals;
import fun.enoughvisuals.systems.modules.modules.utils.ChatHelper;
import fun.enoughvisuals.utils.font.CustomFontRenderer;
import fun.enoughvisuals.utils.font.CustomFontRenderer.FontWeight;
import fun.enoughvisuals.utils.render.RenderUtil;
import fun.enoughvisuals.utils.render.StencilUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

@Mixin(ChatComponent.class)
public abstract class ChatHudMixin {

    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;
    @Shadow private boolean newMessageSinceScroll;

    @Shadow private boolean isChatHidden() { return false; }
    @Shadow private static double getTimeFactor(int age) { return 0.0; }
    @Shadow public abstract boolean isChatFocused();
    @Shadow public abstract int getWidth();
    @Shadow public abstract double getScale();
    @Shadow public abstract int getLinesPerPage();
    @Shadow private int getLineHeight() { return 0; }
    @Shadow private int getMessageEndIndexAt(double x, double y) { return -1; }
    @Shadow private int getTagIconLeft(GuiMessage.Line line) { return 0; }
    @Shadow private void drawTagIcon(GuiGraphicsExtractor context, int x, int y, GuiMessageTag.Icon icon) {}
    @Shadow private void refreshTrimmedMessages() {}

    @Unique
    private final Map<Long, Long> enough$messageAnimationStarts = new HashMap<>();
    @Unique
    private static final Pattern enough$stackSuffixPattern = Pattern.compile(" \\(x(\\d+)\\)$");
    @Unique

    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private Component enough$reserveGlobalsLogoSpace(Component message) {
        if (!Globals.chatEnabled()) return message;
        Globals.refreshVisibleAliasesFromPlayerList();
        return Globals.withLogoSpace(message);
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("RETURN")
    )
    private void enough$stackDuplicateMessages(Component message, MessageSignature signature, GuiMessageTag indicator, CallbackInfo ci) {
        if (ChatHelper.INSTANCE == null || !ChatHelper.INSTANCE.isEnabled()) return;
        if (allMessages.size() < 2) return;

        GuiMessage current = allMessages.get(0);
        GuiMessage previous = allMessages.get(1);
        if (current == null || previous == null || current.content() == null || previous.content() == null) return;

        String currentText = enough$baseStackText(current.content().getString());
        String previousText = enough$baseStackText(previous.content().getString());
        if (currentText.isBlank() || !currentText.equals(previousText)) return;

        int count = Math.max(1, enough$stackCount(previous.content().getString())) + 1;
        MutableComponent stacked = current.content().copy()
                .append(Component.literal(" (x" + count + ")").withStyle(ChatFormatting.GRAY));

        allMessages.set(0, new GuiMessage(current.addedTime(), stacked, null, current.source(), current.tag()));
        allMessages.remove(1);
        refreshTrimmedMessages();
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void enough$animatedRender(GuiGraphicsExtractor context, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        StencilUtil.resetRenderState();

        Animations animations = Animations.active();
        if (animations == null && !Globals.chatEnabled()) {
            return;
        }

        ci.cancel();
        if (isChatHidden()) {
            StencilUtil.resetRenderState();
            return;
        }

        int visibleLineCount = getLinesPerPage();
        int messageCount = trimmedMessages.size();
        if (messageCount <= 0) {
            StencilUtil.resetRenderState();
            return;
        }

        Font textRenderer = minecraft.font;
        double scale = getScale();
        int width = Mth.ceil(getWidth() / scale);
        int screenHeight = context.guiHeight();
        int lineHeight = getLineHeight();
        int lineSpacingOffset = (int) Math.round(-8.0 * (minecraft.options.chatLineSpacing().get() + 1.0)
                + 4.0 * minecraft.options.chatLineSpacing().get());
        int bottomY = Mth.floor((screenHeight - 40) / scale);
        int hoveredEndIndex = getMessageEndIndexAt(enough$toChatLineX(mouseX), enough$toChatLineY(mouseY));
        double chatOpacity = minecraft.options.chatOpacity().get() * 0.9 + 0.1;
        double backgroundOpacity = minecraft.options.textBackgroundOpacity().get();
        int renderedLines = 0;

        context.pose().pushMatrix();
        context.pose().scale((float) scale, (float) scale);
        context.pose().translate(4.0F, 0.0F);

        for (int lineIndex = 0; lineIndex + chatScrollbarPos < trimmedMessages.size() && lineIndex < visibleLineCount; lineIndex++) {
            int visibleIndex = lineIndex + chatScrollbarPos;
            GuiMessage.Line line = trimmedMessages.get(visibleIndex);
            if (line == null) continue;

            int age = currentTick - line.addedTime();
            if (age >= 200 && !focused) continue;

            double timeAlpha = focused ? 1.0 : getTimeFactor(age);
            int textAlpha = (int) (255.0 * timeAlpha * chatOpacity);
            int bgAlpha = (int) (255.0 * timeAlpha * backgroundOpacity);
            if (textAlpha <= 3) continue;

            renderedLines++;
            int y = bottomY - lineIndex * lineHeight;
            int textY = y + lineSpacingOffset;
            float[] messageAnimation = enough$messageAnimation(currentTick, line, focused, width);

            textAlpha = (int) (textAlpha * messageAnimation[3]);
            bgAlpha = (int) (bgAlpha * messageAnimation[3]);
            if (textAlpha <= 3) continue;

            context.pose().pushMatrix();
            context.pose().translate(messageAnimation[0], messageAnimation[1]);
            if (messageAnimation[2] != 1f) {
                context.pose().translate(0f, textY + 4f);
                context.pose().scale(messageAnimation[2], messageAnimation[2]);
                context.pose().translate(0f, -(textY + 4f));
            }

            context.fill(-4, y - lineHeight, width + 8, y, bgAlpha << 24);

            GuiMessageTag indicator = line.tag();
            if (indicator != null) {
                int indicatorColor = indicator.indicatorColor() | textAlpha << 24;
                context.fill(-4, y - lineHeight, -2, y, indicatorColor);
                if (visibleIndex == hoveredEndIndex && indicator.icon() != null) {
                    int iconX = getTagIconLeft(line);
                    int iconY = textY + 9;
                    drawTagIcon(context, iconX, iconY, indicator.icon());
                }
            }

            context.pose().pushMatrix();
            context.pose().translate(0.0F, 0.0F);
            context.text(textRenderer, line.content(), 0, textY, (textAlpha << 24) | 0xFFFFFF);
            enough$renderGlobalsChatLogo(context, textRenderer, line.content(), textY, textAlpha);
            context.pose().popMatrix();
            context.pose().popMatrix();
        }

        if (focused) {
            int totalHeight = messageCount * lineHeight;
            int renderedHeight = renderedLines * lineHeight;
            int scrollbarY = chatScrollbarPos * renderedHeight / messageCount - bottomY;
            int scrollbarH = renderedHeight * renderedHeight / totalHeight;
            if (totalHeight != renderedHeight) {
                int alpha = scrollbarY > 0 ? 170 : 96;
                int color = newMessageSinceScroll ? 0xCC3333 : 0x3333AA;
                int x = width + 4;
                context.fill(x, -scrollbarY, x + 2, -scrollbarY - scrollbarH, color + (alpha << 24));
                context.fill(x + 2, -scrollbarY, x + 1, -scrollbarY - scrollbarH, 0xCCCCCC + (alpha << 24));
            }
        }

        context.pose().popMatrix();
        StencilUtil.resetRenderState();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void enough$resetStateAfterChat(GuiGraphicsExtractor context, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        StencilUtil.resetRenderState();
    }

    @Unique
    private float[] enough$messageAnimation(int currentTick, GuiMessage.Line line, boolean focused, int width) {
        Animations animations = Animations.active();
        if (animations == null || !animations.chatMessageAnimation.get()) {
            return enough$messageAnimationValues(0f, 0f, 1f, 1f);
        }

        if (focused || chatScrollbarPos > 0) {
            return enough$messageAnimationValues(0f, 0f, 1f, 1f);
        }

        int age = currentTick - line.addedTime();
        if (age < 0 || age > 28) {
            return enough$messageAnimationValues(0f, 0f, 1f, 1f);
        }

        long key = enough$messageKey(line);
        long now = System.currentTimeMillis();
        long startedAt = enough$messageAnimationStarts.computeIfAbsent(key, ignored -> now);
        if (enough$messageAnimationStarts.size() > 256) {
            enough$messageAnimationStarts.clear();
            enough$messageAnimationStarts.put(key, startedAt);
        }

        float raw = Math.max(0f, Math.min(1f, (now - startedAt) / 430f));
        float move = RenderUtil.easeOutCubic(raw);
        float fade = RenderUtil.easeInOutCubic(raw);
        float offsetX = (1f - move) * (-(width + 12f));
        float offsetY = 0f;
        float scale = 1f;
        float alpha = Math.max(0.05f, fade);
        return enough$messageAnimationValues(offsetX, offsetY, scale, alpha);
    }

    @Unique
    private long enough$messageKey(GuiMessage.Line line) {
        long added = line == null ? 0L : line.addedTime();
        int contentHash = line == null || line.content() == null ? 0 : line.content().hashCode();
        return (added << 32) ^ (contentHash & 0xFFFFFFFFL);
    }

    private double enough$toChatLineX(double x) {
        return x / getScale() - 4.0;
    }

    private double enough$toChatLineY(double y) {
        double scaledY = minecraft.getWindow().getGuiScaledHeight() - y - 40.0;
        return scaledY / (getScale() * getLineHeight());
    }

    @Unique
    private float[] enough$messageAnimationValues(float offsetX, float offsetY, float scale, float alpha) {
        return new float[]{offsetX, offsetY, scale, alpha};
    }

    @Unique
    private static String enough$baseStackText(String text) {
        if (text == null) return "";
        return enough$stackSuffixPattern.matcher(text).replaceFirst("");
    }

    @Unique
    private static int enough$stackCount(String text) {
        if (text == null) return 1;
        Matcher matcher = enough$stackSuffixPattern.matcher(text);
        if (!matcher.find()) return 1;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    @Unique
    private void enough$renderGlobalsChatLogo(GuiGraphicsExtractor context, Font textRenderer,
                                              FormattedCharSequence content, int textY, int textAlpha) {
        if (!Globals.chatEnabled() || content == null || textAlpha <= 3) return;
        String line = enough$orderedTextToString(content);
        Globals.Match match = Globals.findEnoughUser(line);
        if (!match.found()) return;

        float beforeWidth = textRenderer.width(line.substring(0, match.start()));
        float iconSize = 9.5f;
        float iconX = Math.max(0f, beforeWidth - iconSize - 1.5f);
        int color = RenderUtil.withAlpha(Globals.LOGO_COLOR, textAlpha / 255f);
        // Flush vanilla text first: the logo uses its own MTSDF atlas/shader.
        
        CustomFontRenderer.drawText(context, Globals.LOGO_ICON, iconX, textY - 1.1f,
                iconSize, color, FontWeight.LOGO);
    }

    @Unique
    private static String enough$orderedTextToString(FormattedCharSequence text) {
        StringBuilder out = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }
}
