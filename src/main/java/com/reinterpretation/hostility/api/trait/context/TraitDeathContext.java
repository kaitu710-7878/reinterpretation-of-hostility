package com.reinterpretation.hostility.api.trait.context;

import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * Context passed to trait death hooks.
 */
public class TraitDeathContext {

    private final LivingEntity entity;
    private final int level;
    @Nullable
    private final MobTraitCapability capability;
    private final DamageSource source;
    private boolean canceled;

    public TraitDeathContext(LivingEntity entity, int level, @Nullable MobTraitCapability capability, DamageSource source) {
        this.entity = entity;
        this.level = level;
        this.capability = capability;
        this.source = source;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public int getLevel() {
        return level;
    }

    @Nullable
    public MobTraitCapability getCapability() {
        return capability;
    }

    public DamageSource getSource() {
        return source;
    }

    public boolean isBypassesInvulnerability() {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    public long getGameTime() {
        return entity.level().getGameTime();
    }

    public RandomSource getRandom() {
        return entity.getRandom();
    }

    public boolean hasTrait(String traitId) {
        return capability != null && capability.hasTrait(TraitRegistry.normalizeId(traitId));
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void cancel() {
        this.canceled = true;
    }

    public void setHealth(float health) {
        entity.setHealth(health);
    }

    public void healPercent(float percent) {
        entity.setHealth(Math.max(1.0f, entity.getMaxHealth() * percent));
    }
}
