package fun.enoughvisuals.systems.emotions.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.HumanoidArm;

/** Render-thread scope that lets held items consume the BOBJ forearm instead of the upper arm. */
@Environment(EnvType.CLIENT)
public final class EmotionAttachmentContext {
    private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();

    private EmotionAttachmentContext() {
    }

    public static void begin(PlayerModel model, BobjRig.Pose pose,
                             PartPose rightArmBase, PartPose leftArmBase) {
        if (model == null || pose == null) {
            CURRENT.remove();
            return;
        }
        CURRENT.set(new State(model, pose, rightArmBase, leftArmBase));
    }

    public static HandScope beginHand(PlayerModel model, HumanoidArm arm) {
        State state = CURRENT.get();
        if (state == null || state.model != model) return null;

        ModelPart part = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        String boneName = arm == HumanoidArm.LEFT ? "low_left_arm" : "low_right_arm";
        org.joml.Matrix4f skinning = state.pose.skinningMatrix(boneName).orElse(null);
        if (skinning == null) return null;

        PartPose original = part.storePose();
        PartPose base = arm == HumanoidArm.LEFT ? state.leftArmBase : state.rightArmBase;
        part.loadPose(base);
        BobjSpace.applySkinningToPart(skinning, part);
        return new HandScope(part, original);
    }

    public static void clear() {
        CURRENT.remove();
    }

    private record State(PlayerModel model, BobjRig.Pose pose,
                         PartPose rightArmBase, PartPose leftArmBase) {
    }

    public static final class HandScope {
        private ModelPart part;
        private PartPose original;

        private HandScope(ModelPart part, PartPose original) {
            this.part = part;
            this.original = original;
        }

        public void restore() {
            if (part == null || original == null) return;
            part.loadPose(original);
            part = null;
            original = null;
        }
    }
}
