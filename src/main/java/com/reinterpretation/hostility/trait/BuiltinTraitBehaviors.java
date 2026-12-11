package com.reinterpretation.hostility.trait;

import com.reinterpretation.hostility.api.trait.TraitBehavior;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitDeathContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import com.reinterpretation.hostility.api.trait.context.TraitHitContext;
import com.reinterpretation.hostility.capability.EntityDebuffCapability;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.effect.ModEffects;
import com.reinterpretation.hostility.event.HostilityEventHandler;
import com.reinterpretation.hostility.logic.HostilityScaler;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraftforge.common.ForgeMod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Registers all 36 built-in hostility traits and their default TraitBehavior implementations
 * into TraitRegistry so addons, datapacks, and KubeJS scripts can override or disable them uniformly.
 */
public final class BuiltinTraitBehaviors {

    private static final UUID STEP_UP_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0003");
    private static final UUID STURDY_ARMOR_ADD_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0004");
    private static final UUID STURDY_ARMOR_MULT_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0005");
    private static final UUID STURDY_TOUGH_ADD_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0006");
    private static final UUID STURDY_TOUGH_MULT_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0007");
    private static final UUID VITALITY_HEALTH_ADD_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0008");
    private static final UUID VITALITY_HEALTH_MULT_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0009");
    private static final UUID SWIFT_SPEED_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc000a");
    private static final UUID HEAVY_SPEED_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc000b");
    private static final UUID HEAVY_KB_RES_UUID = UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc000c");
    private static final UUID HEAVY_DMG_UUID = UUID.fromString("7a1c4b20-4334-1122-9556-88aabbcc000d");

    private static final UUID BERSERKER_DMG_UUID = UUID.fromString("8b2c1000-0001-4000-8000-000000000001");
    private static final UUID BERSERKER_SPD_UUID = UUID.fromString("8b2c1000-0001-4000-8000-000000000002");
    private static final UUID BERSERKER_RNG_UUID = UUID.fromString("8b2c1000-0001-4000-8000-000000000003");

    private static final UUID INSPIRE_DMG_UUID = UUID.fromString("8b2c1000-0002-4000-8000-000000000001");
    private static final UUID INSPIRE_MOV_UUID = UUID.fromString("8b2c1000-0002-4000-8000-000000000002");
    private static final UUID INSPIRE_ARM_UUID = UUID.fromString("8b2c1000-0002-4000-8000-000000000003");

    private static boolean registered = false;

    private BuiltinTraitBehaviors() {
    }

    public static synchronized void registerAll() {
        if (registered) {
            return;
        }
        registered = true;

        TraitRegistry.registerBuiltin(TraitType.REVIVE, new TraitBehavior() {
            @Override
            public void onDeath(TraitDeathContext ctx) {
                MobTraitCapability cap = ctx.getCapability();
                LivingEntity entity = ctx.getEntity();
                if (cap != null && !cap.reviveUsed) {
                    cap.reviveUsed = true;
                    ctx.cancel();
                    entity.setHealth(entity.getMaxHealth());
                    if (entity.level() instanceof ServerLevel serverLevel) {
                        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                                SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 0.8f, 1.0f);
                        serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                                entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(),
                                24, 0.4, 0.5, 0.4, 0.2);
                    }
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.REGENERATION, new TraitBehavior() {
            @Override
            public void onTick(TraitContext ctx) {
                MobTraitCapability cap = ctx.getCapability();
                LivingEntity entity = ctx.getEntity();
                if (cap != null && entity.getHealth() < entity.getMaxHealth()
                        && ctx.getGameTime() - cap.lastDamageTick >= 160L) {
                    entity.heal(entity.getMaxHealth() * 0.001f);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.ADAPTATION, new TraitBehavior() {
            @Override
            public void onIncomingHurt(TraitDamageContext ctx) {
                MobTraitCapability cap = ctx.getTargetCapability();
                if (cap != null) {
                    String damageId = ctx.getSource().typeHolder().unwrapKey()
                            .map(key -> key.location().toString())
                            .orElse(ctx.getSource().getMsgId());
                    double mult = cap.applyAdaptationAndGetMultiplier(damageId);
                    ctx.multiplyAmount((float) mult);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.APOCALYPSE, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                EntityDebuffCapability targetDebuff = EntityDebuffCapability.getOrNull(ctx.getTarget());
                if (targetDebuff != null && ctx.getRandom().nextFloat() < 0.30f) {
                    List<String> slots = EntityDebuffCapability.collectWeakenableSlots(ctx.getTarget());
                    if (!slots.isEmpty()) {
                        String chosen = slots.get(ctx.getRandom().nextInt(slots.size()));
                        targetDebuff.applyApocalypse(ctx.getTarget(), chosen, ctx.getGameTime());
                    }
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.DESTRUCTION, new TraitBehavior() {
            @Override
            public void onOutgoingHurt(TraitDamageContext ctx) {
                LivingEntity target = ctx.getTarget();
                List<MobEffect> beneficial = new ArrayList<>();
                for (MobEffectInstance inst : target.getActiveEffects()) {
                    if (inst.getEffect().isBeneficial()) {
                        beneficial.add(inst.getEffect());
                    }
                }
                if (ctx.getRandom().nextFloat() < 0.40f) {
                    if (!beneficial.isEmpty()) {
                        MobEffect toRemove = beneficial.get(ctx.getRandom().nextInt(beneficial.size()));
                        target.removeEffect(toRemove);
                    }
                } else if (!beneficial.isEmpty()) {
                    ctx.multiplyAmount(1.0f + 0.10f * beneficial.size());
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.UNREALITY, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getRandom().nextFloat() < 0.40f) {
                    UnrealityEnchantHelper.weakenRandomEnchantment(ctx.getTarget(), ctx.getGameTime());
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.FORTITUDE, new TraitBehavior() {
            @Override
            public void onIncomingHurt(TraitDamageContext ctx) {
                if (ctx.isMeleePhysical()) {
                    ctx.multiplyAmount(0.30f);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.PROTECTION, new TraitBehavior() {
            @Override
            public void onIncomingHurt(TraitDamageContext ctx) {
                if (ctx.isMagic()) {
                    ctx.multiplyAmount(0.30f);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.PLUNDER, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                EntityDebuffCapability targetDebuff = EntityDebuffCapability.getOrNull(ctx.getTarget());
                if (targetDebuff != null && ctx.getRandom().nextFloat() < 0.25f) {
                    targetDebuff.addPlunderStack(ctx.getTarget(), ctx.getGameTime());
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.BERSERKER, new TraitBehavior() {
            @Override
            public void onTick(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                MobTraitCapability cap = ctx.getCapability();
                long gameTime = ctx.getGameTime();
                boolean active = entity.getHealth() < entity.getMaxHealth() * 0.5f;
                if (active) {
                    setTransientModifier(entity, Attributes.ATTACK_DAMAGE, BERSERKER_DMG_UUID,
                            "rohostility_berserker_dmg", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
                    setTransientModifier(entity, Attributes.ATTACK_SPEED, BERSERKER_SPD_UUID,
                            "rohostility_berserker_spd", 0.10, AttributeModifier.Operation.ADDITION);
                    setTransientModifier(entity, ForgeMod.ENTITY_REACH.get(), BERSERKER_RNG_UUID,
                            "rohostility_berserker_rng", 1.0, AttributeModifier.Operation.ADDITION);
                    if (cap != null && gameTime % 20L == 0L
                            && gameTime - cap.lastDamageTick >= 60L
                            && entity.getHealth() < entity.getMaxHealth()) {
                        entity.heal(entity.getMaxHealth() * 0.001f);
                    }
                } else {
                    removeModifier(entity, Attributes.ATTACK_DAMAGE, BERSERKER_DMG_UUID);
                    removeModifier(entity, Attributes.ATTACK_SPEED, BERSERKER_SPD_UUID);
                    removeModifier(entity, ForgeMod.ENTITY_REACH.get(), BERSERKER_RNG_UUID);
                }
            }

            @Override
            public void onRemove(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                removeModifier(entity, Attributes.ATTACK_DAMAGE, BERSERKER_DMG_UUID);
                removeModifier(entity, Attributes.ATTACK_SPEED, BERSERKER_SPD_UUID);
                removeModifier(entity, ForgeMod.ENTITY_REACH.get(), BERSERKER_RNG_UUID);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.SEAL, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                EntityDebuffCapability targetDebuff = EntityDebuffCapability.getOrNull(ctx.getTarget());
                if (targetDebuff != null && ctx.getRandom().nextFloat() < 0.10f) {
                    List<String> slots = EntityDebuffCapability.collectAllEquippedSlots(ctx.getTarget());
                    if (!slots.isEmpty()) {
                        String chosen = slots.get(ctx.getRandom().nextInt(slots.size()));
                        targetDebuff.applySeal(ctx.getTarget(), chosen, ctx.getGameTime());
                    }
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.LIFESTEAL, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getAttacker().isAlive()) {
                    ctx.healSelfPercent(0.005f);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.ARMOR_PIERCE, new TraitBehavior() {
            @Override
            public void onOutgoingHurt(TraitDamageContext ctx) {
                ctx.addArmorPierceRatio(0.05f);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.PROTECTION_PIERCE, new TraitBehavior() {
            @Override
            public void onOutgoingHurt(TraitDamageContext ctx) {
                ctx.addProtectionPierceRatio(0.05f);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.STEP_UP, new TraitBehavior() {
            @Override
            public void onApply(TraitContext ctx) {
                addPermanentModifier(ctx.getEntity(), ForgeMod.STEP_HEIGHT_ADDITION.get(), STEP_UP_UUID,
                        "rohostility_step_up", 100.0, AttributeModifier.Operation.ADDITION);
            }

            @Override
            public void onRemove(TraitContext ctx) {
                removeModifier(ctx.getEntity(), ForgeMod.STEP_HEIGHT_ADDITION.get(), STEP_UP_UUID);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.UNIVERSAL_RESISTANCE, new TraitBehavior() {
            @Override
            public void onIncomingHurt(TraitDamageContext ctx) {
                if (!ctx.isBypassesInvulnerability()) {
                    ctx.multiplyAmount(0.80f);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.STURDY, new TraitBehavior() {
            @Override
            public void onApply(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                addPermanentModifier(entity, Attributes.ARMOR, STURDY_ARMOR_ADD_UUID,
                        "rohostility_sturdy_armor_add", 8.0, AttributeModifier.Operation.ADDITION);
                addPermanentModifier(entity, Attributes.ARMOR, STURDY_ARMOR_MULT_UUID,
                        "rohostility_sturdy_armor_mult", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
                addPermanentModifier(entity, Attributes.ARMOR_TOUGHNESS, STURDY_TOUGH_ADD_UUID,
                        "rohostility_sturdy_tough_add", 8.0, AttributeModifier.Operation.ADDITION);
                addPermanentModifier(entity, Attributes.ARMOR_TOUGHNESS, STURDY_TOUGH_MULT_UUID,
                        "rohostility_sturdy_tough_mult", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
            }

            @Override
            public void onRemove(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                removeModifier(entity, Attributes.ARMOR, STURDY_ARMOR_ADD_UUID);
                removeModifier(entity, Attributes.ARMOR, STURDY_ARMOR_MULT_UUID);
                removeModifier(entity, Attributes.ARMOR_TOUGHNESS, STURDY_TOUGH_ADD_UUID);
                removeModifier(entity, Attributes.ARMOR_TOUGHNESS, STURDY_TOUGH_MULT_UUID);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.VITALITY, new TraitBehavior() {
            @Override
            public void onApply(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                addPermanentModifier(entity, Attributes.MAX_HEALTH, VITALITY_HEALTH_ADD_UUID,
                        "rohostility_vitality_health_add", 10.0, AttributeModifier.Operation.ADDITION);
                addPermanentModifier(entity, Attributes.MAX_HEALTH, VITALITY_HEALTH_MULT_UUID,
                        "rohostility_vitality_health_mult", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
                entity.setHealth(entity.getMaxHealth());
            }

            @Override
            public void onRemove(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                removeModifier(entity, Attributes.MAX_HEALTH, VITALITY_HEALTH_ADD_UUID);
                removeModifier(entity, Attributes.MAX_HEALTH, VITALITY_HEALTH_MULT_UUID);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.ANTI_REVIVE, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getRandom().nextFloat() < 0.50f) {
                    ctx.getTarget().addEffect(new MobEffectInstance(ModEffects.REVIVE_PREVENTION.get(), 160, 0));
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.COUNTERATTACK, new TraitBehavior() {
            @Override
            public void onAttacked(TraitDamageContext ctx) {
                LivingEntity attacker = ctx.getAttacker();
                LivingEntity target = ctx.getTarget();
                MobTraitCapability cap = ctx.getTargetCapability();
                if (attacker == null || attacker == target || cap == null) {
                    return;
                }
                long gameTime = ctx.getGameTime();
                if (gameTime - cap.lastCounterTick < 120L) {
                    return;
                }
                cap.lastCounterTick = gameTime;
                HostilityEventHandler.executeCounterattack(target, attacker, cap, gameTime);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.INSPIRE, new TraitBehavior() {
            @Override
            public void onTick(TraitContext ctx) {
                if (ctx.getEntity() instanceof Mob mob && ctx.getCapability() != null) {
                    tickInspire(mob, ctx.getCapability(), ctx.getGameTime());
                }
            }

            @Override
            public void onRemove(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                removeModifier(entity, Attributes.ATTACK_DAMAGE, INSPIRE_DMG_UUID);
                removeModifier(entity, Attributes.MOVEMENT_SPEED, INSPIRE_MOV_UUID);
                removeModifier(entity, Attributes.ARMOR, INSPIRE_ARM_UUID);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.POISON_STRIKE, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getRandom().nextFloat() < 0.50f) {
                    ctx.getTarget().addEffect(new MobEffectInstance(MobEffects.POISON, 120, 0));
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.WEAKNESS_STRIKE, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getRandom().nextFloat() < 0.50f) {
                    ctx.getTarget().addEffect(new MobEffectInstance(MobEffects.WITHER, 120, 0));
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.RESENTMENT, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getRandom().nextFloat() < 0.40f) {
                    ctx.getTarget().addEffect(new MobEffectInstance(ModEffects.CURSE.get(), 160, 0));
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.SWIFT, new TraitBehavior() {
            @Override
            public void onApply(TraitContext ctx) {
                addPermanentModifier(ctx.getEntity(), Attributes.MOVEMENT_SPEED, SWIFT_SPEED_UUID,
                        "rohostility_swift_speed", 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL);
            }

            @Override
            public void onRemove(TraitContext ctx) {
                removeModifier(ctx.getEntity(), Attributes.MOVEMENT_SPEED, SWIFT_SPEED_UUID);
            }
        });

        TraitRegistry.registerBuiltin(TraitType.IGNITE, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (ctx.getRandom().nextFloat() < 0.45f) {
                    ctx.igniteTarget(4);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.PULL, new TraitBehavior() {
            @Override
            public void onTick(TraitContext ctx) {
                if (ctx.getEntity() instanceof Mob mob && ctx.getCapability() != null) {
                    MobTraitCapability cap = ctx.getCapability();
                    LivingEntity target = mob.getTarget();
                    if (target != null && target.isAlive()
                            && mob.distanceToSqr(target) <= 32.0 * 32.0
                            && ctx.getGameTime() - cap.lastPullTick >= 180L) {
                        cap.lastPullTick = ctx.getGameTime();
                        applyVectorImpulse(mob, target, true);
                    }
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.REPULSE, new TraitBehavior() {
            @Override
            public void onTick(TraitContext ctx) {
                if (ctx.getEntity() instanceof Mob mob && ctx.getCapability() != null) {
                    MobTraitCapability cap = ctx.getCapability();
                    LivingEntity target = mob.getTarget();
                    if (target != null && target.isAlive()
                            && mob.distanceToSqr(target) <= 32.0 * 32.0
                            && ctx.getGameTime() - cap.lastRepulseTick >= 180L) {
                        cap.lastRepulseTick = ctx.getGameTime();
                        applyVectorImpulse(mob, target, false);
                    }
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.HEAVY, new TraitBehavior() {
            @Override
            public void onApply(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                addPermanentModifier(entity, Attributes.MOVEMENT_SPEED, HEAVY_SPEED_UUID,
                        "rohostility_heavy_speed", -0.15, AttributeModifier.Operation.MULTIPLY_TOTAL);
                addPermanentModifier(entity, Attributes.KNOCKBACK_RESISTANCE, HEAVY_KB_RES_UUID,
                        "rohostility_heavy_kb_res", 0.30, AttributeModifier.Operation.ADDITION);
                addPermanentModifier(entity, Attributes.ATTACK_DAMAGE, HEAVY_DMG_UUID,
                        "rohostility_heavy_dmg", 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
            }

            @Override
            public void onRemove(TraitContext ctx) {
                LivingEntity entity = ctx.getEntity();
                removeModifier(entity, Attributes.MOVEMENT_SPEED, HEAVY_SPEED_UUID);
                removeModifier(entity, Attributes.KNOCKBACK_RESISTANCE, HEAVY_KB_RES_UUID);
                removeModifier(entity, Attributes.ATTACK_DAMAGE, HEAVY_DMG_UUID);
            }

            @Override
            public void onOutgoingHurt(TraitDamageContext ctx) {
                if (HostilityEventHandler.needsLevelDamageScaling(ctx.getAttacker(), ctx.getSource())) {
                    ctx.multiplyAmount(1.10f);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.IMMUNITY, new TraitBehavior() {
            @Override
            public void onEffectApplicable(TraitEffectContext ctx) {
                MobEffectInstance inst = ctx.getEffectInstance();
                if (inst == null || ctx.isBeneficial()) {
                    return;
                }
                int newAmp = inst.getAmplifier();
                if (ctx.getEntity().getRandom().nextFloat() < 0.50f) {
                    newAmp = Math.max(0, newAmp - 1);
                }
                int newDur = inst.getDuration() >= 600 ? 600 : inst.getDuration();
                if (newAmp != inst.getAmplifier() || newDur != inst.getDuration()) {
                    ctx.replaceEffect(newDur, newAmp);
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.CORROSION, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                EntityDebuffCapability targetDebuff = EntityDebuffCapability.getOrNull(ctx.getTarget());
                if (targetDebuff != null && ctx.getRandom().nextFloat() < 0.30f) {
                    targetDebuff.addCorrosionStack(ctx.getTarget(), ctx.getGameTime());
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.MENTAL_DISRUPTION, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                EntityDebuffCapability targetDebuff = EntityDebuffCapability.getOrNull(ctx.getTarget());
                if (targetDebuff != null && ctx.getRandom().nextFloat() < 0.40f) {
                    targetDebuff.addMentalDisruptionStack(ctx.getTarget(), ctx.getGameTime());
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.PARALYSIS, new TraitBehavior() {
            @Override
            public void onDealDamage(TraitHitContext ctx) {
                EntityDebuffCapability targetDebuff = EntityDebuffCapability.getOrNull(ctx.getTarget());
                if (targetDebuff != null && ctx.getRandom().nextFloat() < 0.35f) {
                    targetDebuff.addParalysisStack(ctx.getTarget(), ctx.getGameTime());
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.ENDER, new TraitBehavior() {
            @Override
            public void onAttacked(TraitDamageContext ctx) {
                if (ctx.isProjectile()) {
                    ctx.cancel();
                }
            }
        });

        TraitRegistry.registerBuiltin(TraitType.ILLUSION, TraitBehavior.EMPTY);

        TraitRegistry.registerBuiltin(TraitType.GUARDIAN_SEAL, new TraitBehavior() {
            @Override
            public void onTick(TraitContext ctx) {
                if (ctx.getEntity() instanceof Mob mob && ctx.getCapability() != null) {
                    tickGuardianSeal(mob, ctx.getCapability(), ctx.getGameTime());
                }
            }

            @Override
            public void onIncomingHurt(TraitDamageContext ctx) {
                MobTraitCapability cap = ctx.getTargetCapability();
                if (cap != null && !ctx.isBypassesInvulnerability()
                        && ctx.getTarget().level() instanceof ServerLevel serverLevel
                        && hasAliveGuardianZombie(serverLevel, cap)) {
                    ctx.multiplyAmount(0.25f);
                }
            }
        });
    }

    private static void tickInspire(Mob mob, MobTraitCapability cap, long gameTime) {
        if (!(mob.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Iterator<String> it = cap.inspiredVexUuids.iterator();
        int aliveCount = 0;
        while (it.hasNext()) {
            try {
                UUID uuid = UUID.fromString(it.next());
                Entity e = serverLevel.getEntity(uuid);
                if (e instanceof Vex vex && vex.isAlive()) {
                    aliveCount++;
                } else {
                    it.remove();
                }
            } catch (IllegalArgumentException ex) {
                it.remove();
            }
        }

        if (aliveCount > 0) {
            double bonus = 0.05 * aliveCount;
            setTransientModifier(mob, Attributes.ATTACK_DAMAGE, INSPIRE_DMG_UUID,
                    "rohostility_inspire_dmg", bonus, AttributeModifier.Operation.MULTIPLY_TOTAL);
            setTransientModifier(mob, Attributes.MOVEMENT_SPEED, INSPIRE_MOV_UUID,
                    "rohostility_inspire_mov", bonus, AttributeModifier.Operation.MULTIPLY_TOTAL);
            setTransientModifier(mob, Attributes.ARMOR, INSPIRE_ARM_UUID,
                    "rohostility_inspire_arm", bonus, AttributeModifier.Operation.MULTIPLY_TOTAL);
        } else {
            removeModifier(mob, Attributes.ATTACK_DAMAGE, INSPIRE_DMG_UUID);
            removeModifier(mob, Attributes.MOVEMENT_SPEED, INSPIRE_MOV_UUID);
            removeModifier(mob, Attributes.ARMOR, INSPIRE_ARM_UUID);
        }

        if (gameTime - cap.lastInspireTick >= 400L && mob.getTarget() != null) {
            cap.lastInspireTick = gameTime;
            RandomSource rand = mob.getRandom();
            for (int i = 0; i < 3; i++) {
                Vex vex = EntityType.VEX.create(serverLevel);
                if (vex != null) {
                    double vx = mob.getX() + (rand.nextDouble() - 0.5) * 3.0;
                    double vy = mob.getY() + 1.0 + rand.nextDouble();
                    double vz = mob.getZ() + (rand.nextDouble() - 0.5) * 3.0;
                    vex.moveTo(vx, vy, vz, mob.getYRot(), 0.0f);
                    vex.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(mob.blockPosition()),
                            MobSpawnType.MOB_SUMMONED, null, null);
                    vex.setOwner(mob);
                    vex.setTarget(mob.getTarget());
                    MobTraitCapability vexCap = MobTraitCapability.getOrNull(vex);
                    if (vexCap != null) {
                        vexCap.inspireSummoned = true;
                        vexCap.initialized = true;
                        vexCap.level = 0;
                    }
                    serverLevel.addFreshEntity(vex);
                    cap.inspiredVexUuids.add(vex.getUUID().toString());
                }
            }
        }
    }

    private static void tickGuardianSeal(Mob mob, MobTraitCapability cap, long gameTime) {
        if (!(mob.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        hasAliveGuardianZombie(serverLevel, cap);
        if (gameTime - cap.lastGuardianTick >= 800L && mob.getTarget() != null && mob.getTarget().isAlive()) {
            cap.lastGuardianTick = gameTime;
            RandomSource rand = mob.getRandom();
            for (int i = 0; i < 3; i++) {
                Zombie zombie = EntityType.ZOMBIE.create(serverLevel);
                if (zombie != null) {
                    double zx = mob.getX() + (rand.nextDouble() - 0.5) * 3.0;
                    double zy = mob.getY();
                    double zz = mob.getZ() + (rand.nextDouble() - 0.5) * 3.0;
                    zombie.moveTo(zx, zy, zz, mob.getYRot(), 0.0f);
                    zombie.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(mob.blockPosition()),
                            MobSpawnType.MOB_SUMMONED, null, null);
                    zombie.setGlowingTag(true);
                    zombie.setTarget(mob.getTarget());
                    MobTraitCapability zCap = MobTraitCapability.getOrNull(zombie);
                    if (zCap != null) {
                        zCap.isGuardianZombie = true;
                        zCap.guardianOwnerUuid = mob.getUUID().toString();
                        zCap.initialized = true;
                        zCap.level = cap.level;
                        if (cap.level > 0) {
                            HostilityScaler.applyLevelStats(zombie, cap.level);
                        }
                        HostilityScaler.syncToTracking(zombie, zCap);
                    }
                    serverLevel.addFreshEntity(zombie);
                    cap.guardianZombieUuids.add(zombie.getUUID().toString());
                }
            }
        }
    }

    private static boolean hasAliveGuardianZombie(ServerLevel serverLevel, MobTraitCapability cap) {
        Iterator<String> it = cap.guardianZombieUuids.iterator();
        int aliveCount = 0;
        while (it.hasNext()) {
            try {
                UUID uuid = UUID.fromString(it.next());
                Entity e = serverLevel.getEntity(uuid);
                if (e instanceof Zombie zombie && zombie.isAlive()) {
                    aliveCount++;
                } else {
                    it.remove();
                }
            } catch (IllegalArgumentException ex) {
                it.remove();
            }
        }
        return aliveCount > 0;
    }

    private static void applyVectorImpulse(Mob mob, LivingEntity target, boolean pull) {
        double dx = pull ? (mob.getX() - target.getX()) : (target.getX() - mob.getX());
        double dz = pull ? (mob.getZ() - target.getZ()) : (target.getZ() - mob.getZ());
        double horizSq = dx * dx + dz * dz;
        if (horizSq < 1.0E-5) {
            return;
        }
        double horiz = Math.sqrt(horizSq);
        double strength = 1.4;
        target.setDeltaMovement(target.getDeltaMovement().add(
                (dx / horiz) * strength,
                0.0,
                (dz / horiz) * strength
        ));
        target.hurtMarked = true;
    }

    private static void addPermanentModifier(LivingEntity entity, Attribute attr, UUID uuid,
                                             String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst != null) {
            inst.removeModifier(uuid);
            inst.addPermanentModifier(new AttributeModifier(uuid, name, amount, op));
        }
    }

    private static void setTransientModifier(LivingEntity entity, Attribute attr, UUID uuid,
                                             String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) {
            return;
        }
        AttributeModifier existing = inst.getModifier(uuid);
        if (existing != null && Double.compare(existing.getAmount(), amount) == 0 && existing.getOperation() == op) {
            return;
        }
        inst.removeModifier(uuid);
        inst.addTransientModifier(new AttributeModifier(uuid, name, amount, op));
    }

    private static void removeModifier(LivingEntity entity, Attribute attr, UUID uuid) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst != null && inst.getModifier(uuid) != null) {
            inst.removeModifier(uuid);
        }
    }
}
