package fun.enoughvisuals.systems.modules.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;

@Register(name = "SwingAnimation", id = "swing_animation", description = "Плавные анимации руки", category = Category.VISUAL)
public final class SwingAnimation extends Module {
    public static SwingAnimation INSTANCE;
    public final ModeSetting mode=add(new ModeSetting("Анимация","mode","","Smooth","Smooth","Swipe","Swipe back","SwipeD","Down","Spin","Off"));
    public final SliderSetting speed=add(new SliderSetting("Скорость анимации","speed","",1.0,.1,3.0,.1));
    public final SliderSetting animationSize=add(new SliderSetting("Размер анимации","animation_size","",3.7,1.0,10.0,.1));
    public SwingAnimation(){INSTANCE=this;animationSize.visibleWhen(()->!mode.is("Off"));}
    public boolean shouldApplyAnimation(ItemStack stack){if(mode.is("Off")||stack==null||stack.isEmpty())return false;
        if(stack.is(Items.FILLED_MAP)||stack.is(Items.BOW)||stack.is(Items.CROSSBOW)||stack.is(Items.TRIDENT))return false;
        ItemUseAnimation action=stack.getItem().getUseAnimation(stack);return action!=ItemUseAnimation.EAT&&action!=ItemUseAnimation.DRINK;}
    public float getSpeedMultiplier(){return speed.get().floatValue();}
    public float itemScale(HumanoidArm arm){return 1.0f;}

    public void applyTransform(PoseStack matrices,float swing,HumanoidArm arm){
        int side=arm==HumanoidArm.RIGHT?1:-1;float f=Mth.clamp(swing,0,1);float sin=(float)Math.sin(f*Math.PI);float root=Mth.sin(Mth.sqrt(f)*(float)Math.PI);float amount=animationSize.get().floatValue();
        switch(mode.get()){
            case "Swipe"->{matrices.translate(side*.67F,-.32F,-1);matrices.mulPose(Axis.YP.rotationDegrees(90*side));matrices.mulPose(Axis.ZP.rotationDegrees(-60*side));matrices.mulPose(Axis.XP.rotationDegrees(sin*-amount*10));matrices.mulPose(Axis.XP.rotationDegrees(-90));}
            case "Swipe back"->{matrices.translate(side*.67F,-.32F,-1);matrices.mulPose(Axis.YP.rotationDegrees(90*side));matrices.mulPose(Axis.ZP.rotationDegrees(-60*side));matrices.mulPose(Axis.XP.rotationDegrees(sin*amount*10));matrices.mulPose(Axis.XP.rotationDegrees(-90));}
            case "SwipeD"->{matrices.translate(side*.67F,-.32F,-1);matrices.translate(root*-amount/35F,0,root*-amount/35F);matrices.mulPose(Axis.YP.rotationDegrees(25));matrices.mulPose(Axis.XP.rotationDegrees(root*-amount*5));matrices.mulPose(Axis.YP.rotationDegrees(30));matrices.mulPose(Axis.XP.rotationDegrees(-90));matrices.mulPose(Axis.YP.rotationDegrees(50));}
            case "Down"->{matrices.translate(side*.67F,-.32F,-1);matrices.mulPose(Axis.YP.rotationDegrees(80*side));matrices.mulPose(Axis.ZP.rotationDegrees(-30*side));matrices.mulPose(Axis.XP.rotationDegrees(sin*-amount*10));matrices.mulPose(Axis.XP.rotationDegrees(-100));}
            case "Spin"->{matrices.translate(side*.56F,-.42F,-.72F);matrices.mulPose(Axis.XP.rotationDegrees(f*360));matrices.translate(0,-.1,0);}
            default->{matrices.translate(side*.56F,-.42F,-.72F);matrices.mulPose(Axis.YP.rotationDegrees(side*(45+sin*-amount*3)));matrices.mulPose(Axis.ZP.rotationDegrees(side*sin*-amount*2));matrices.mulPose(Axis.XP.rotationDegrees(sin*-amount*10));matrices.mulPose(Axis.YP.rotationDegrees(side*-45));matrices.translate(0,-.1,0);}
        }
    }
    public void applyHandOffset(PoseStack matrices,HumanoidArm arm){}
}
