package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.platform.InputConstants;
import fun.enoughvisuals.mixins.minecraft.client.MouseMixin;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.BindSetting;
import fun.enoughvisuals.utils.system.BindKeyUtil;
import net.minecraft.client.CameraType;
import net.minecraft.util.Mth;

@Register(
        name = "FreeLook",
        id = "free_look",
        description = "Свободный обзор от третьего лица",
        category = Category.VISUAL
)
public final class FreeLook extends Module {
    private static FreeLook instance;

    private final BindSetting activationBind = add(new BindSetting(
            "Клавиша", "activation_bind", "", InputConstants.KEY_LALT));

    private boolean active;
    private static boolean mouseActivationHeld;
    private float cameraYaw;
    private float cameraPitch;
    private CameraType previousPerspective = CameraType.FIRST_PERSON;

    public FreeLook() {
        instance = this;
    }

    public static boolean isActive() {
        return instance != null && instance.isEnabled() && instance.active;
    }

    public static float cameraYaw() {
        return instance == null ? 0f : instance.cameraYaw;
    }

    public static float cameraPitch() {
        return instance == null ? 0f : instance.cameraPitch;
    }

    public static boolean handleLookDelta(double yawDelta, double pitchDelta) {
        if (!isActive()) return false;
        instance.cameraYaw += (float) (yawDelta * 0.15);
        instance.cameraPitch = Mth.clamp(
                instance.cameraPitch + (float) (pitchDelta * 0.15), -90f, 90f);
        return true;
    }

    @Override
    public void onTick() {
        boolean shouldBeActive = isInGame()
                && mc.gui.screen() == null
                && activationBind.isBound()
                && isHeld(activationBind.get());

        if (shouldBeActive && !active) activateCamera();
        else if (!shouldBeActive && active) deactivateCamera();

        if (active && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    @Override
    protected void onDisable() {
        mouseActivationHeld = false;
        deactivateCamera();
    }

    public static void handleMouseButton(int button, int action) {
        FreeLook module = instance;
        if (module == null) return;
        int bind = module.activationBind.get();
        if (bind >= 1000 && bind - 1000 == button) {
            mouseActivationHeld = action == InputConstants.PRESS;
        }
    }

    private void activateCamera() {
        if (mc.player == null || mc.options == null) return;
        previousPerspective = mc.options.getCameraType();
        cameraYaw = mc.player.getYRot();
        cameraPitch = mc.player.getXRot();
        active = true;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private void deactivateCamera() {
        if (!active) return;
        active = false;
        if (mc.options != null) mc.options.setCameraType(previousPerspective);
    }

    private static boolean isHeld(int bind) {
        if (mc.getWindow() == null || bind == BindKeyUtil.NONE) return false;
        if (bind >= 1000) {
            return MouseMixin.enough$isMouseButtonDown(bind - 1000);
        }
        return InputConstants.isKeyDown(bind);
    }
}
