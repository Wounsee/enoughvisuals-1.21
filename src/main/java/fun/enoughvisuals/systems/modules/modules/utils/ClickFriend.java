package fun.enoughvisuals.systems.modules.modules.utils;

import fun.enoughvisuals.systems.friends.FriendRepo;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.mixins.minecraft.client.MouseMixin;
import com.mojang.blaze3d.platform.InputConstants;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BindSetting;
import fun.enoughvisuals.utils.system.BindKeyUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import com.mojang.blaze3d.platform.InputConstants;
import fun.enoughvisuals.mixins.minecraft.client.MouseMixin;

@Register(
        name = "Click Friend",
        id = "click_friend",
        description = "Добавляет или удаляет друга кликом по игроку",
        category = Category.UTILS
)
public class ClickFriend extends Module {

    public final BindSetting button = add(new BindSetting(
            "Кнопка",
            "button",
            "Кнопка добавления или удаления друга",
            BindKeyUtil.mouseButtonToCode(InputConstants.MOUSE_BUTTON_MIDDLE)
    ));

    private boolean bindPressed;

    @Override
    public void onTick() {
        if (!isInGame() || mc.screen != null) {
            bindPressed = false;
            return;
        }

        boolean pressed = isBindPressed();
        if (!pressed) {
            bindPressed = false;
            return;
        }

        if (bindPressed) {
            return;
        }

        bindPressed = true;

        if (!(mc.hitResult instanceof EntityHitResult hitResult)) {
            return;
        }

        Entity entity = hitResult.getEntity();
        if (!(entity instanceof Player playerEntity)) {
            return;
        }

        if (mc.player != null && playerEntity == mc.player) {
            return;
        }

        FriendRepo.toggleFriend(playerEntity.getName().getString());
    }

    private boolean isBindPressed() {
        if (!button.isBound()) {
            return false;
        }

        int bindCode = button.get();
        if (bindCode >= 1000) {
            return MouseMixin.enough$isMouseButtonDown(bindCode - 1000);
        }

        return InputConstants.isKeyDown(bindCode);
    }
}
