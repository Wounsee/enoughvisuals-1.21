package fun.enoughvisuals.systems.modules.modules.utils;

import com.mojang.authlib.GameProfile;
import fun.enoughvisuals.systems.modules.Module;
import fun.enoughvisuals.systems.modules.api.Category;
import fun.enoughvisuals.systems.modules.api.Register;
import fun.enoughvisuals.systems.modules.modules.visual.HitParticles;
import fun.enoughvisuals.systems.modules.modules.visual.TargetESP;
import fun.enoughvisuals.systems.modules.settings.BooleanSetting;
import fun.enoughvisuals.systems.modules.settings.ModeSetting;
import fun.enoughvisuals.systems.modules.settings.SliderSetting;
import fun.enoughvisuals.utils.player.ClientActionUtil;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

@Register(
        name = "FakePlayer",
        id = "fake_player",
        description = "Фейк игрок",
        category = Category.UTILS
)
public class FakePlayer extends Module {
    private static final UUID FAKE_UUID = UUID.fromString("70ee432d-0a96-4137-a2c0-37cc9df67f03");
    private static FakePlayer INSTANCE;

    public static RemotePlayer fakePlayer;
    private static boolean suppressLocalAttackSounds;
    private static long suppressAttackSoundsUntilMs;
    private static boolean suppressSwingHitModules;
    private boolean fakeDead;

    private final BooleanSetting immortal = add(new BooleanSetting("Снятие тотемов", "remove_totems", "Получает урон и использует тотем при смерти", true));
    private final ModeSetting armorType = add(new ModeSetting(
            "Броня",
            "armor_type",
            "Комплект брони фейк-игрока",
            "Копировать",
            "Копировать", "Без брони", "Кожаная", "Кольчужная", "Золотая", "Железная", "Алмазная", "Незеритовая"
    ));
    private final ModeSetting behavior = add(new ModeSetting("Поведение", "behavior", "", "Манекен", "Манекен", "Подвижный"));
    private final SliderSetting activity = add(new SliderSetting("Активность", "activity", "", 1.0, 0.3, 1.5, 0.05));
    private final BooleanSetting jumps = add(new BooleanSetting("Прыжки", "jumps", "", true));
    private final BooleanSetting swings = add(new BooleanSetting("Замахи", "swings", "", true));
    private double moveX, moveY, moveZ;
    private double orbitDistance = 3.0;
    private int orbitDirection = 1, directionTicks, distanceTicks, jumpCooldown, swingCooldown, idleTicks;

    public FakePlayer() {
        INSTANCE = this;
        activity.visibleWhen(() -> behavior.is("Подвижный"));
        jumps.visibleWhen(() -> behavior.is("Подвижный"));
        swings.visibleWhen(() -> behavior.is("Подвижный"));
    }

    public static boolean handleLocalAttack(Entity target) {
        FakePlayer module = INSTANCE;
        if (module == null || !module.isEnabled() || !isLocalWorld()) return false;
        return module.handleLocalAttackInternal(target);
    }

    public static boolean shouldSuppressLocalAttackSound() {
        return suppressLocalAttackSounds || System.currentTimeMillis() < suppressAttackSoundsUntilMs;
    }

    public static boolean shouldSuppressSwingHitModules() {
        return suppressSwingHitModules;
    }

    /** The fake player only exists in a singleplayer (integrated server) world. */
    public static boolean isLocalWorld() {
        return mc.level != null && mc.hasSingleplayerServer();
    }

    @Override
    protected boolean canEnable() {
        return mc.level == null || isLocalWorld();
    }

    @Override
    protected void onEnable() {
        fakeDead = false;
        if (isLocalWorld()) ensureFakePlayer();
    }

    @Override
    protected void onDisable() {
        boolean died = fakeDead;
        fakeDead = false;
        removeFakePlayer(!died);
    }

    @Override
    public void onTick() {
        if (!isInGame() || !isLocalWorld()) {
            removeFakePlayer(false);
            fakeDead = false;
            return;
        }

        if (fakeDead) return;

        ensureFakePlayer();
        if (fakePlayer == null) return;

        syncHands();
        equipArmor();
        if (immortal.get()) {
            tickRegeneration();
        } else {
            tickMortalState();
        }
        tickMovement();
    }

    private boolean handleLocalAttackInternal(Entity target) {
        if (!(target instanceof RemotePlayer attacked) || attacked != fakePlayer) return false;
        if (!isInGame()) return false;
        if (fakePlayer.hurtTime > 0) return true;

        float cooldown = mc.player.getAttackStrengthScale(0.5f);
        float damage = getWeaponDamage(mc.player.getMainHandItem());
        damage *= 0.2f + cooldown * cooldown * 0.8f;

        boolean crit = isCriticalHit(mc.player, cooldown);
        if (crit) {
            damage *= 1.5f;
        }

        DamageSource source = mc.level.damageSources().playerAttack(mc.player);
        float afterArmor = CombatRules.getDamageAfterAbsorb(
                fakePlayer,
                damage,
                source,
                computeArmorValue(),
                computeArmorToughness()
        );

        fakePlayer.handleDamageEvent(source);
        fakePlayer.hurtTime = 10;
        fakePlayer.hurtDuration = 10;
        fakePlayer.animateHurt(fakePlayer.getYRot());
        suppressSwingHitModules = true;
        try {
            mc.player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        } finally {
            suppressSwingHitModules = false;
        }

        suppressLocalAttackSounds = HitSound.INSTANCE != null && HitSound.INSTANCE.isEnabled();
        if (suppressLocalAttackSounds) {
            suppressAttackSoundsUntilMs = System.currentTimeMillis() + 250L;
        }
        try {
            playHurtAndAttackFeedback(crit, cooldown);
        } finally {
            suppressLocalAttackSounds = false;
        }
        TargetESP.onAttack(target);
        notifyHitModules(target);

        float nextHealth = fakePlayer.getHealth() - afterArmor;
        if (nextHealth <= 0.0f) {
            if (immortal.get()) {
                popTotem();
            } else {
                fakePlayer.setHealth(fakePlayer.getMaxHealth());
                fakePlayer.setAbsorptionAmount(0.0f);
            }
        } else {
            fakePlayer.setHealth(nextHealth);
        }
        return true;
    }

    private void ensureFakePlayer() {
        if (fakeDead) return;
        if (!isInGame()) return;
        if (fakePlayer != null && fakePlayer.level() == mc.level && !fakePlayer.isRemoved()) return;

        removeFakePlayer(false);

        GameProfile profile = new GameProfile(FAKE_UUID, "FakePlayer");
        profile.properties().putAll(mc.player.getGameProfile().properties());
        fakePlayer = new RemotePlayer(mc.level, profile);
        Vec3 look = mc.player.getViewVector(1.0f).multiply(1.0, 0.0, 1.0);
        look = look.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : look.normalize();
        float yaw = mc.player.getYRot() + 180.0f;
        fakePlayer.setPos(mc.player.getX() + look.x * 2.5, mc.player.getY(), mc.player.getZ() + look.z * 2.5);
        fakePlayer.setYRot(yaw);
        fakePlayer.setXRot(0.0f);
        fakePlayer.setYHeadRot(yaw);
        fakePlayer.setYBodyRot(yaw);
        fakePlayer.setHealth(20.0f);
        fakePlayer.setAbsorptionAmount(0.0f);
        syncHands();
        equipArmor();
        mc.level.addEntity(fakePlayer);
        moveX = moveY = moveZ = 0.0;
        directionTicks = distanceTicks = jumpCooldown = swingCooldown = idleTicks = 0;
        ClientActionUtil.clientMessage("FakePlayer включён");
    }

    private void syncHands() {
        if (fakePlayer == null || mc.player == null) return;
        fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().copy());
        fakePlayer.setItemInHand(InteractionHand.OFF_HAND, immortal.get() ? new ItemStack(Items.TOTEM_OF_UNDYING) : ItemStack.EMPTY);
        fakePlayer.setMainArm(mc.player.getMainArm());
    }

    private void tickMovement() {
        if (!behavior.is("Подвижный")) {
            moveX = moveZ = 0.0;
            fakePlayer.setSprinting(false);
            if (fakePlayer.onGround()) {
                moveY = 0.0;
                fakePlayer.setDeltaMovement(Vec3.ZERO);
            } else {
                moveY = (moveY - 0.08) * 0.98;
                fakePlayer.move(MoverType.SELF, new Vec3(0.0, moveY, 0.0));
                fakePlayer.setDeltaMovement(0.0, moveY, 0.0);
            }
            return;
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        double dx = mc.player.getX() - fakePlayer.getX();
        double dz = mc.player.getZ() - fakePlayer.getZ();
        double distance = Math.hypot(dx, dz);
        if (fakePlayer.getY() < mc.player.getY() - 24.0 || distance > 16.0) {
            double angle = random.nextDouble(Math.PI * 2.0);
            fakePlayer.setPos(mc.player.getX() + Math.cos(angle) * 3.0, mc.player.getY(), mc.player.getZ() + Math.sin(angle) * 3.0);
            fakePlayer.setXRot(0.0f);
            moveX = moveY = moveZ = 0.0;
            return;
        }

        float active = activity.get().floatValue();
        if (--directionTicks <= 0) {
            orbitDirection = random.nextBoolean() ? 1 : -1;
            directionTicks = random.nextInt(18, 60);
        }
        if (--distanceTicks <= 0) {
            orbitDistance = random.nextDouble(1.6, 4.4);
            distanceTicks = random.nextInt(40, 110);
        }
        if (idleTicks > 0) idleTicks--; else if (random.nextFloat() < 0.005f) idleTicks = random.nextInt(6, 18);

        double inv = distance < 1.0E-4 ? 0.0 : 1.0 / distance;
        double nx = dx * inv, nz = dz * inv;
        double radial = Mth.clamp((distance - orbitDistance) * 0.45, -1.0, 1.0);
        double wantedX = nx * radial - nz * orbitDirection * 0.9;
        double wantedZ = nz * radial + nx * orbitDirection * 0.9;
        double wantedLength = Math.hypot(wantedX, wantedZ);
        if (wantedLength > 1.0) { wantedX /= wantedLength; wantedZ /= wantedLength; }
        double speed = idleTicks > 0 ? 0.0 : 0.26 * active;
        double easing = fakePlayer.onGround() ? 0.3 : 0.1;
        moveX += (wantedX * speed - moveX) * easing;
        moveZ += (wantedZ * speed - moveZ) * easing;
        if (jumpCooldown > 0) jumpCooldown--;
        if (fakePlayer.onGround()) {
            moveY = -0.0784;
            if (jumps.get() && jumpCooldown == 0 && (fakePlayer.horizontalCollision || random.nextFloat() < 0.035f * active)) {
                moveY = 0.42;
                jumpCooldown = random.nextInt(25, 70);
            }
        } else moveY = (moveY - 0.08) * 0.98;

        fakePlayer.setSprinting(Math.hypot(moveX, moveZ) > 0.18);
        fakePlayer.move(MoverType.SELF, new Vec3(moveX, moveY, moveZ));
        fakePlayer.setDeltaMovement(moveX, moveY, moveZ);
        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        double eyeDy = mc.player.getEyeY() - fakePlayer.getEyeY();
        float targetPitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(eyeDy, Math.max(distance, 1.0E-4))), -60.0, 60.0);
        fakePlayer.yHeadRot += Mth.clamp(Mth.wrapDegrees(targetYaw - fakePlayer.yHeadRot), -30.0f, 30.0f);
        fakePlayer.setYRot(fakePlayer.yHeadRot);
        fakePlayer.setXRot(fakePlayer.getXRot() + Mth.clamp(targetPitch - fakePlayer.getXRot(), -15.0f, 15.0f));
        if (swingCooldown > 0) swingCooldown--;
        if (swings.get() && swingCooldown == 0 && distance < 3.2 && random.nextFloat() < 0.3f) {
            fakePlayer.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            swingCooldown = random.nextInt(11, 22);
        }
    }

    private void tickRegeneration() {
        if (fakePlayer.getHealth() < fakePlayer.getMaxHealth()) {
            fakePlayer.setHealth(Math.min(fakePlayer.getMaxHealth(), fakePlayer.getHealth() + 0.1f));
        }
    }

    private void tickMortalState() {
        if (fakePlayer.hasEffect(MobEffects.REGENERATION)) {
            fakePlayer.removeEffect(MobEffects.REGENERATION);
        }
        if (fakePlayer.hasEffect(MobEffects.ABSORPTION)) {
            fakePlayer.removeEffect(MobEffects.ABSORPTION);
        }
        if (fakePlayer.hasEffect(MobEffects.FIRE_RESISTANCE)) {
            fakePlayer.removeEffect(MobEffects.FIRE_RESISTANCE);
        }
        if (fakePlayer.getAbsorptionAmount() > 0.0f) {
            fakePlayer.setAbsorptionAmount(0.0f);
        }
        fakePlayer.setHealth(fakePlayer.getMaxHealth());
    }

    private void equipArmor() {
        if (fakePlayer == null) return;
        if (armorType.is("Копировать")) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                fakePlayer.setItemSlot(slot, mc.player.getItemBySlot(slot).copy());
            return;
        }
        String type = armorType.get();
        fakePlayer.setItemSlot(EquipmentSlot.HEAD, armorStack(type, "helmet"));
        fakePlayer.setItemSlot(EquipmentSlot.CHEST, armorStack(type, "chestplate"));
        fakePlayer.setItemSlot(EquipmentSlot.LEGS, armorStack(type, "leggings"));
        fakePlayer.setItemSlot(EquipmentSlot.FEET, armorStack(type, "boots"));
    }

    private void playHurtAndAttackFeedback(boolean crit, float cooldown) {
        mc.level.playSound(mc.player, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(),
                SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (crit) {
            if (!isReplacingAttackSound()) {
                mc.level.playSound(mc.player, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(),
                        SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
            mc.player.crit(fakePlayer);
            mc.particleEngine.createTrackingEmitter(fakePlayer, ParticleTypes.CRIT, 3);
            new ClientboundEntityEventPacket(fakePlayer, (byte) 36).handle(mc.player.connection);
        } else if (cooldown > 0.9f) {
            if (!isReplacingAttackSound()) {
                mc.level.playSound(mc.player, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(),
                        SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
        } else {
            if (!isReplacingAttackSound()) {
                mc.level.playSound(mc.player, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(),
                        SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
        }
    }

    private static boolean isReplacingAttackSound() {
        return HitSound.INSTANCE != null && HitSound.INSTANCE.isEnabled();
    }

    private void notifyHitModules(Entity target) {
        HitSound.playHit();
        HitParticles.onHit(target);
    }

    private void popTotem() {
        new ClientboundEntityEventPacket(fakePlayer, (byte) 35).handle(mc.player.connection);
        fakePlayer.removeAllEffects();
        fakePlayer.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1, false, true));
        fakePlayer.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 880, 1, false, true));
        fakePlayer.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0, false, true));
        fakePlayer.setAbsorptionAmount(8.0f);
        fakePlayer.setHealth(1.0f);
    }

    private void killFakePlayer(DamageSource source) {
        if (fakePlayer == null || mc.level == null || mc.player == null) return;

        fakePlayer.setHealth(0.0f);
        fakePlayer.setAbsorptionAmount(0.0f);
        fakePlayer.removeAllEffects();
        fakePlayer.die(source);
        fakePlayer.handleEntityEvent((byte) 3);
        mc.level.playSound(mc.player, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(),
                SoundEvents.PLAYER_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
        removeFakePlayer(false, Entity.RemovalReason.KILLED);
        fakeDead = true;
        disableSilent();
    }

    private static boolean isCriticalHit(Player player, float cooldown) {
        return cooldown > 0.9f
                && (player.fallDistance > 0.0f || player.getDeltaMovement().y < -0.08)
                && !player.onGround()
                && !player.onClimbable()
                && !player.isInWater()
                && !player.hasEffect(MobEffects.BLINDNESS)
                && !player.isPassenger();
    }

    private static float getWeaponDamage(ItemStack stack) {
        float damage = (float) mc.player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (damage > 1.0f) return damage;
        if (stack.is(Items.WOODEN_SWORD)) return 4.0f;
        if (stack.is(Items.STONE_SWORD)) return 5.0f;
        if (stack.is(Items.IRON_SWORD)) return 6.0f;
        if (stack.is(Items.DIAMOND_SWORD)) return 7.0f;
        if (stack.is(Items.NETHERITE_SWORD)) return 8.0f;
        if (stack.is(Items.WOODEN_AXE)) return 7.0f;
        if (stack.is(Items.STONE_AXE)) return 9.0f;
        if (stack.is(Items.IRON_AXE) || stack.is(Items.DIAMOND_AXE)) return 9.0f;
        if (stack.is(Items.NETHERITE_AXE)) return 10.0f;
        return 1.0f;
    }

    private float computeArmorValue() {
        return armorValue(fakePlayer.getItemBySlot(EquipmentSlot.HEAD))
                + armorValue(fakePlayer.getItemBySlot(EquipmentSlot.CHEST))
                + armorValue(fakePlayer.getItemBySlot(EquipmentSlot.LEGS))
                + armorValue(fakePlayer.getItemBySlot(EquipmentSlot.FEET));
    }

    private float computeArmorToughness() {
        float toughness = 0.0f;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = fakePlayer.getItemBySlot(slot);
            if (stack.is(Items.NETHERITE_HELMET) || stack.is(Items.NETHERITE_CHESTPLATE)
                    || stack.is(Items.NETHERITE_LEGGINGS) || stack.is(Items.NETHERITE_BOOTS)) toughness += 3.0f;
            else if (stack.is(Items.DIAMOND_HELMET) || stack.is(Items.DIAMOND_CHESTPLATE)
                    || stack.is(Items.DIAMOND_LEGGINGS) || stack.is(Items.DIAMOND_BOOTS)) toughness += 2.0f;
        }
        return toughness;
    }

    private static float armorValue(ItemStack stack) {
        if (stack.is(Items.LEATHER_HELMET) || stack.is(Items.GOLDEN_HELMET) || stack.is(Items.CHAINMAIL_BOOTS) || stack.is(Items.LEATHER_BOOTS) || stack.is(Items.GOLDEN_BOOTS)) return 1.0f;
        if (stack.is(Items.IRON_HELMET) || stack.is(Items.DIAMOND_HELMET) || stack.is(Items.NETHERITE_HELMET) || stack.is(Items.CHAINMAIL_HELMET) || stack.is(Items.IRON_BOOTS) || stack.is(Items.DIAMOND_BOOTS) || stack.is(Items.NETHERITE_BOOTS)) return 2.0f;
        if (stack.is(Items.LEATHER_LEGGINGS)) return 2.0f;
        if (stack.is(Items.GOLDEN_LEGGINGS) || stack.is(Items.CHAINMAIL_LEGGINGS)) return 3.0f;
        if (stack.is(Items.IRON_LEGGINGS)) return 5.0f;
        if (stack.is(Items.DIAMOND_LEGGINGS) || stack.is(Items.NETHERITE_LEGGINGS)) return 6.0f;
        if (stack.is(Items.LEATHER_CHESTPLATE)) return 3.0f;
        if (stack.is(Items.GOLDEN_CHESTPLATE) || stack.is(Items.CHAINMAIL_CHESTPLATE)) return 5.0f;
        if (stack.is(Items.IRON_CHESTPLATE)) return 6.0f;
        if (stack.is(Items.DIAMOND_CHESTPLATE) || stack.is(Items.NETHERITE_CHESTPLATE)) return 8.0f;
        return 0.0f;
    }

    private static ItemStack armorStack(String type, String piece) {
        if (type.equals("Без брони")) return ItemStack.EMPTY;
        Item item = getArmorItem(type, piece);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static Item getArmorItem(String type, String piece) {
        return switch (type) {
            case "Кожаная" -> switch (piece) {
                case "helmet" -> Items.LEATHER_HELMET;
                case "chestplate" -> Items.LEATHER_CHESTPLATE;
                case "leggings" -> Items.LEATHER_LEGGINGS;
                default -> Items.LEATHER_BOOTS;
            };
            case "Кольчужная" -> switch (piece) {
                case "helmet" -> Items.CHAINMAIL_HELMET;
                case "chestplate" -> Items.CHAINMAIL_CHESTPLATE;
                case "leggings" -> Items.CHAINMAIL_LEGGINGS;
                default -> Items.CHAINMAIL_BOOTS;
            };
            case "Железная" -> switch (piece) {
                case "helmet" -> Items.IRON_HELMET;
                case "chestplate" -> Items.IRON_CHESTPLATE;
                case "leggings" -> Items.IRON_LEGGINGS;
                default -> Items.IRON_BOOTS;
            };
            case "Золотая" -> switch (piece) {
                case "helmet" -> Items.GOLDEN_HELMET;
                case "chestplate" -> Items.GOLDEN_CHESTPLATE;
                case "leggings" -> Items.GOLDEN_LEGGINGS;
                default -> Items.GOLDEN_BOOTS;
            };
            case "Алмазная" -> switch (piece) {
                case "helmet" -> Items.DIAMOND_HELMET;
                case "chestplate" -> Items.DIAMOND_CHESTPLATE;
                case "leggings" -> Items.DIAMOND_LEGGINGS;
                default -> Items.DIAMOND_BOOTS;
            };
            case "Незеритовая" -> switch (piece) {
                case "helmet" -> Items.NETHERITE_HELMET;
                case "chestplate" -> Items.NETHERITE_CHESTPLATE;
                case "leggings" -> Items.NETHERITE_LEGGINGS;
                default -> Items.NETHERITE_BOOTS;
            };
            default -> null;
        };
    }

    private void removeFakePlayer(boolean notify) {
        removeFakePlayer(notify, Entity.RemovalReason.DISCARDED);
    }

    private void removeFakePlayer(boolean notify, Entity.RemovalReason reason) {
        if (fakePlayer != null) {
            fakePlayer.remove(reason);
            if (mc.level != null) {
                mc.level.removeEntity(fakePlayer.getId(), reason);
            }
            fakePlayer = null;
            if (notify) ClientActionUtil.clientMessage("FakePlayer выключен");
        }
    }
}
