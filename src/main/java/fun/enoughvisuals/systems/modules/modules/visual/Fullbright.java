package fun.enoughvisuals.systems.modules.modules.visual;

import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

@Register(name="Fullbright", id="fullbright", description="Ночное зрение", category = Category.VISUAL)
public class Fullbright extends Module {

    @Override
    public void onTick() {
        if (!isInGame()) return;

        mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 67676767, 0, false, false, false));
    }

    @Override
    public void onDisable() {
        if (!isInGame()) return;

        mc.player.removeEffect(MobEffects.NIGHT_VISION);
    }
}
