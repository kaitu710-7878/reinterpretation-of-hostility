package com.reinterpretation.hostility.api;

import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.capability.PlayerDifficultyCapability;
import com.reinterpretation.hostility.logic.HostilityScaler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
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

    public static Collection<TraitDefinition> getAllTraits() {
        return TraitRegistry.getAll();
    }

    public static List<TraitDefinition> getEnabledTraits() {
        return TraitRegistry.getSortedEnabledTraits();
    }

    public static void registerAddonTrait(String id, Consumer<TraitBuilder> configurer) {
        TraitBuilder builder = new TraitBuilder(TraitRegistry.normalizeId(id));
        configurer.accept(builder);
        TraitRegistry.register(builder.buildDefinition(TraitDefinition.LayerSource.ADDON));
    }

    public static boolean modifyAddonTrait(String id, Consumer<TraitBuilder> configurer) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            return false;
        }
        TraitBuilder builder = new TraitBuilder(def.getId());
        configurer.accept(builder);
        builder.applyToLayer(def, TraitDefinition.LayerSource.ADDON);
        return true;
    }

    public static boolean removeTrait(String id) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            return false;
        }
        def.getOrCreateLayer(TraitDefinition.LayerSource.ADDON).enabled = false;
        return true;
    }

    public static int getMobLevel(LivingEntity entity) {
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        return cap != null ? cap.level : 0;
    }

    public static void setMobLevel(LivingEntity entity, int level) {
        if (entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return;
        }
        MobTraitCapability cap = MobTraitCapability.get(entity);
        cap.initialized = true;
        cap.level = Math.max(0, level);
        HostilityScaler.syncToTracking(entity, cap);
    }

    public static List<String> getMobTraits(LivingEntity entity) {
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        return cap != null ? Collections.unmodifiableList(cap.getTraitIds()) : Collections.emptyList();
    }

    public static boolean hasTrait(LivingEntity entity, String traitId) {
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        return cap != null && cap.hasTrait(TraitRegistry.normalizeId(traitId));
    }

    public static boolean addTrait(LivingEntity entity, String traitId) {
        if (entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
            return false;
        }
        TraitDefinition def = TraitRegistry.get(traitId);
        if (def == null || !def.isEnabled()) {
            return false;
        }
        MobTraitCapability cap = MobTraitCapability.get(entity);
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
        if (entity.level().isClientSide() || !MobTraitCapability.isHostileCandidate(entity)) {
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

    public static double getPlayerDanger(Player player) {
        return PlayerDifficultyCapability.get(player).getDangerPoints();
    }

    public static boolean isHostilityUnlocked(Player player) {
        return PlayerDifficultyCapability.get(player).isUnlocked();
    }
}
