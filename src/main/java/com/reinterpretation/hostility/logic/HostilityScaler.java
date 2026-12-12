package com.reinterpretation.hostility.logic;

import com.reinterpretation.hostility.api.trait.TraitBehavior;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.capability.PlayerDifficultyCapability;
import com.reinterpretation.hostility.config.ModConfig;
import com.reinterpretation.hostility.network.NetworkHandler;
import com.reinterpretation.hostility.network.SyncMobTraitsS2CPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.ForgeMod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class HostilityScaler {

    private static final UUID LEVEL_HEALTH_UUID =
            UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0001");
    private static final UUID LEVEL_DAMAGE_UUID =
            UUID.fromString("7a1c4b20-1122-4334-9556-88aabbcc0002");

    private HostilityScaler() {
    }

    public static void tryInitializeMob(LivingEntity entity) {
        if (entity.level().isClientSide() || !MobTraitCapability.hasCap(entity)) {
            return;
        }
        MobTraitCapability cap = MobTraitCapability.get(entity);
        if (cap.initialized) {
            return;
        }
        cap.initialized = true;
        cap.lastDamageTick = entity.level().getGameTime();
        cap.lastInspireTick = entity.level().getGameTime();

        if (cap.inspireSummoned) {
            cap.level = 0;
            return;
        }

        if (cap.isGuardianZombie) {
            return;
        }

        if (!(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ServerPlayer nearest = findNearestUnlockedPlayer(serverLevel, entity);
        if (nearest == null) {
            cap.level = 0;
            return;
        }

        PlayerDifficultyCapability playerCap = PlayerDifficultyCapability.get(nearest);
        double danger = playerCap.getDangerPoints();

        RandomSource random = entity.getRandom();
        double factor = 0.85 + random.nextDouble() * 0.30;
        int variance = ModConfig.COMMON.levelRandomVariance.get();
        int offset = variance > 0 ? random.nextInt(variance * 2 + 1) - variance : 0;

        int maxLevel = playerCap.getEffectiveMaxLevel();
        int level = Mth.clamp((int) Math.round(danger * factor) + offset, 0, maxLevel);
        cap.level = level;

        if (level > 0) {
            applyLevelStats(entity, level);
        }

        if (level >= ModConfig.COMMON.traitMinLevel.get()) {
            rollTraits(entity, cap, level, random);
            applyTraitSpawnAttributes(entity, cap);
        }

        syncToTracking(entity, cap);
    }

    public static void cacheToPersistentData(LivingEntity entity, MobTraitCapability cap) {
        CompoundTag pdata = entity.getPersistentData();
        pdata.putInt("rohostility_lv", cap.level);
        ListTag list = new ListTag();
        for (String id : cap.getTraitIds()) {
            list.add(StringTag.valueOf(id));
        }
        pdata.put("rohostility_traits", list);
    }

    public static void applyTraitSpawnAttributes(LivingEntity entity, MobTraitCapability cap) {
        TraitContext ctx = new TraitContext(entity, cap.level, cap, entity.level().getGameTime());
        for (String id : List.copyOf(cap.getTraitIds())) {
            TraitDefinition def = TraitRegistry.get(id);
            if (def == null || !def.isEnabled()) {
                continue;
            }
            for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                behavior.onApply(ctx);
            }
        }
    }

    private static ServerPlayer findNearestUnlockedPlayer(ServerLevel level, LivingEntity entity) {
        ServerPlayer best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (!PlayerDifficultyCapability.get(player).isUnlocked()) {
                continue;
            }
            double distSq = player.distanceToSqr(entity);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = player;
            }
        }
        return best;
    }

    public static void applyLevelStats(LivingEntity entity, int level) {
        double modifier = ModConfig.COMMON.statScalingModifier.get();
        AttributeInstance healthAttr = entity.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttr != null) {
            float prevMax = entity.getMaxHealth();
            float prevHp = entity.getHealth();
            float hpRatio = prevMax > 0.0f ? Mth.clamp(prevHp / prevMax, 0.0f, 1.0f) : 1.0f;

            healthAttr.removeModifier(LEVEL_HEALTH_UUID);
            if (modifier > 0.0 && level > 0) {
                double healthBonus = level * ModConfig.COMMON.healthBonusPerLevel.get() * modifier;
                if (healthBonus > 0.0) {
                    healthAttr.addPermanentModifier(new AttributeModifier(
                            LEVEL_HEALTH_UUID,
                            "rohostility_level_health",
                            healthBonus,
                            AttributeModifier.Operation.MULTIPLY_TOTAL
                    ));
                }
            }
            if (entity.isAlive() && prevHp > 0.0f) {
                float newMax = entity.getMaxHealth();
                entity.setHealth(Mth.clamp(newMax * hpRatio, Math.min(1.0f, newMax), newMax));
            }
        }

        AttributeInstance damageAttr = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damageAttr != null) {
            damageAttr.removeModifier(LEVEL_DAMAGE_UUID);
            if (modifier > 0.0 && level > 0) {
                double damageBonus = level * ModConfig.COMMON.damageBonusPerLevel.get() * modifier;
                if (damageBonus > 0.0) {
                    damageAttr.addPermanentModifier(new AttributeModifier(
                            LEVEL_DAMAGE_UUID,
                            "rohostility_level_damage",
                            damageBonus,
                            AttributeModifier.Operation.MULTIPLY_TOTAL
                    ));
                }
            }
        }
    }

    public static void clearTraitsFromMob(LivingEntity entity, MobTraitCapability cap) {
        List<String> snapshot = new ArrayList<>(cap.getTraitIds());
        if (snapshot.isEmpty()) {
            return;
        }
        TraitContext ctx = new TraitContext(entity, cap.level, cap, entity.level().getGameTime());
        for (String id : snapshot) {
            cap.removeTraitId(id);
            TraitDefinition def = TraitRegistry.get(id);
            if (def != null) {
                for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                    behavior.onRemove(ctx);
                }
            }
        }
    }

    public static void rerollMobTraits(LivingEntity entity, MobTraitCapability cap) {
        clearTraitsFromMob(entity, cap);
        if (cap.level >= ModConfig.COMMON.traitMinLevel.get()) {
            rollTraits(entity, cap, cap.level, entity.getRandom());
            applyTraitSpawnAttributes(entity, cap);
        }
        syncToTracking(entity, cap);
    }

    private static void rollTraits(LivingEntity entity, MobTraitCapability cap, int level, RandomSource random) {
        int budget = level;
        int maxTraits = ModConfig.COMMON.maxTraitCount.get();

        while (cap.getTraitIds().size() < maxTraits && budget > 0) {
            List<TraitDefinition> candidates = new ArrayList<>();
            int totalWeight = 0;

            for (TraitDefinition def : TraitRegistry.getEnabledTraits()) {
                if (cap.hasTrait(def.getId())) {
                    continue;
                }
                int cost = def.getCost();
                if (cost <= budget && canApplyAll(def, entity, level)) {
                    candidates.add(def);
                    totalWeight += Math.max(1, def.getWeight());
                }
            }

            if (candidates.isEmpty() || totalWeight <= 0) {
                break;
            }

            int pick = random.nextInt(totalWeight);
            TraitDefinition chosen = null;
            int acc = 0;
            for (TraitDefinition def : candidates) {
                acc += Math.max(1, def.getWeight());
                if (pick < acc) {
                    chosen = def;
                    break;
                }
            }

            if (chosen == null) {
                break;
            }

            cap.addTraitId(chosen.getId());
            budget -= chosen.getCost();
        }
    }

    private static boolean canApplyAll(TraitDefinition def, LivingEntity entity, int level) {
        for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
            if (!behavior.canApplyTo(entity, level)) {
                return false;
            }
        }
        return true;
    }

    public static void syncToTracking(LivingEntity entity, MobTraitCapability cap) {
        cacheToPersistentData(entity, cap);
        NetworkHandler.sendToTracking(entity, new SyncMobTraitsS2CPacket(
                entity.getId(), cap.level, new ArrayList<>(cap.getTraitIds())
        ));
    }
}
