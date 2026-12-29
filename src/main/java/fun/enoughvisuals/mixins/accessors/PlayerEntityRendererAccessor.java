package fun.enoughvisuals.mixins.accessors;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AvatarRenderer.class)
public interface PlayerEntityRendererAccessor {

    @Invoker("renderRightHand")
    void enoughvisuals$renderRightArm(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skinTexture, boolean hasSleeve);

    @Invoker("renderLeftHand")
    void enoughvisuals$renderLeftArm(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skinTexture, boolean hasSleeve);
}
