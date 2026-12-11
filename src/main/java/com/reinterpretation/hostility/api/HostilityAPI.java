package com.reinterpretation.hostility.api;

import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.capability.PlayerDifficultyCapability;
import com.reinterpretation.hostility.logic.HostilityScaler;
import com.reinterpretation.hostility.network.SyncTraitDefinitionsS2CPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Public API facade for addon mods and KubeJS scripts to interact with Reinterpretation of Hostility
 * without requiring Mixins.
 */
public final class HostilityAPI {

    private HostilityAPI() {
    }

    @Nullable
    public static TraitDefinition getTrait(String id) {
        return TraitRegistry.get(id);
    }

    public static boolean isTraitRegistered(String id) {
        return TraitRegistry.contains(id);
    }

    public static Collection<TraitDefinition> getAllTraits() {
        return TraitRegistry.getAll();
    }

    public static List<TraitDefinition> getEnabledTraits() {
        return TraitRegistry.getSortedEnabledTraits();
    }

    public static TraitDefinition registerAddonTrait(String id, Consumer<TraitBuilder> configurer) {
        Objects.requireNonNull(configurer, "configurer");
        String normalized = TraitRegistry.normalizeId(id);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Trait ID cannot be null or empty");
        }
        TraitBuilder builder = new TraitBuilder(normalized);
        configurer.accept(builder);
        TraitDefinition built = builder.buildDefinition(TraitDefinition.LayerSource.ADDON);
        TraitRegistry.register(built);
        syncDefinitionsIfServerActive();
        TraitDefinition registered = TraitRegistry.get(normalized);
        return registered != null ? registered : built;
    }

    public static boolean modifyAddonTrait(String id, Consumer<TraitBuilder> configurer) {
        Objects.requireNonNull(configurer, "configurer");
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            return false;
        }
        TraitBuilder builder = new TraitBuilder(def.getId());
        configurer.accept(builder);
        builder.applyToLayer(def, TraitDefinition.LayerSource.ADDON);
        syncDefinitionsIfServerActive();
        return true;
    }

    public static boolean removeTrait(String id) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            return false;
        }
        def.getOrCreateLayer(TraitDefinition.LayerSource.ADDON).enabled = false;
        syncDefinitionsIfServerActive();
        return true;
    }

    private static void syncDefinitionsIfServerActive() {
        if (ServerLifecycleHooks.getCurrentServer() != null) {
            SyncTraitDefinitionsS2CPacket.sendToAll();
        }
    }

    public static boolean isHostileMob(LivingEntity entity) {
        return entity != null && MobTraitCapability.hasCap(entity);
    }

    public static int getMobLevel(LivingEntity entity) {
        MobTraitCapability cap = entity != null ? MobTraitCapability.getOrNull(entity) : null;
        return cap != null ? cap.level : 0;
    }

    public static void setMobLevel(LivingEntity entity, int level) {
        if (entity == null || entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap == null) {
            return;
        }
        cap.initialized = true;
        cap.level = Math.max(0, level);
        HostilityScaler.applyLevelStats(entity, cap.level);
        HostilityScaler.syncToTracking(entity, cap);
    }

    public static List<String> getMobTraits(LivingEntity entity) {
        MobTraitCapability cap = entity != null ? MobTraitCapability.getOrNull(entity) : null;
        return cap != null ? List.copyOf(cap.getTraitIds()) : Collections.emptyList();
    }

    public static boolean hasTrait(LivingEntity entity, String traitId) {
        MobTraitCapability cap = entity != null ? MobTraitCapability.getOrNull(entity) : null;
        return cap != null && cap.hasTrait(TraitRegistry.normalizeId(traitId));
    }

    public static boolean addTrait(LivingEntity entity, String traitId) {
        if (entity == null || entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return false;
        }
        TraitDefinition def = TraitRegistry.get(traitId);
        if (def == null || !def.isEnabled()) {
            return false;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap == null) {
            return false;
        }
        cap.initialized = true;
        String normalized = def.getId();
        if (!cap.hasTrait(normalized)) {
            cap.addTraitId(normalized);
            TraitContext ctx = new TraitContext(entity, cap.level, cap, entity.level().getGameTime());
            for (var behavior : def.getEffectiveBehaviors()) {
                behavior.onApply(ctx);
            }
            HostilityScaler.syncToTracking(entity, cap);
        }
        return true;
    }

    public static boolean removeTrait(LivingEntity entity, String traitId) {
        if (entity == null || entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return false;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap == null) {
            return false;
        }
        String normalized = TraitRegistry.normalizeId(traitId);
        if (cap.removeTraitId(normalized)) {
            TraitDefinition def = TraitRegistry.get(normalized);
            if (def != null) {
                TraitContext ctx = new TraitContext(entity, cap.level, cap, entity.level().getGameTime());
                for (var behavior : def.getEffectiveBehaviors()) {
                    behavior.onRemove(ctx);
                }
            }
            HostilityScaler.syncToTracking(entity, cap);
            return true;
        }
        return false;
    }

    public static boolean clearMobTraits(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return false;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap == null || cap.getTraitIds().isEmpty()) {
            return false;
        }
        HostilityScaler.clearTraitsFromMob(entity, cap);
        HostilityScaler.syncToTracking(entity, cap);
        return true;
    }

    public static boolean rerollMobTraits(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return false;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap == null) {
            return false;
        }
        cap.initialized = true;
        HostilityScaler.rerollMobTraits(entity, cap);
        return true;
    }

    public static double getPlayerDanger(Player player) {
        return player != null ? PlayerDifficultyCapability.get(player).getDangerPoints() : 0.0;
    }

    public static int getPlayerEffectiveMaxLevel(Player player) {
        return player != null ? PlayerDifficultyCapability.get(player).getEffectiveMaxLevel() : 0;
    }

    public static void setPlayerDanger(Player player, double value) {
        if (player instanceof ServerPlayer serverPlayer) {
            PlayerDifficultyCapability.get(serverPlayer).setDangerPoints(serverPlayer, value);
        }
    }

    public static void addPlayerDanger(Player player, double delta) {
        if (player instanceof ServerPlayer serverPlayer) {
            PlayerDifficultyCapability.get(serverPlayer).addDangerPointsUnchecked(serverPlayer, delta);
        }
    }

    public static boolean isHostilityUnlocked(Player player) {
        return player != null && PlayerDifficultyCapability.get(player).isUnlocked();
    }

    public static void unlockHostility(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            PlayerDifficultyCapability.get(serverPlayer).unlock(serverPlayer);
        }
    }
}
