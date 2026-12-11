package com.reinterpretation.hostility.api.trait.context;

import com.reinterpretation.hostility.capability.MobTraitCapability;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * Context passed to trait potion-effect application hooks.
 */
public class TraitEffectContext {

    private final LivingEntity entity;
    private final int level;
    @Nullable
    private final MobTraitCapability capability;
    private final MobEffectInstance effectInstance;
    private boolean denied;
    @Nullable
    private MobEffectInstance replacement;

    public TraitEffectContext(
            LivingEntity entity,
            int level,
            @Nullable MobTraitCapability capability,
            MobEffectInstance effectInstance
    ) {
        this.entity = entity;
        this.level = level;
        this.capability = capability;
        this.effectInstance = effectInstance;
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

    public MobEffectInstance getEffectInstance() {
        return effectInstance;
    }

    public boolean isBeneficial() {
        return effectInstance.getEffect().isBeneficial();
    }

    public boolean isDenied() {
        return denied;
    }

    public void deny() {
        this.denied = true;
    }

    @Nullable
    public MobEffectInstance getReplacement() {
        return replacement;
    }

    public void replaceEffect(int durationTicks, int amplifier) {
        this.denied = true;
        this.replacement = new MobEffectInstance(
                effectInstance.getEffect(),
                durationTicks,
                amplifier,
                effectInstance.isAmbient(),
                effectInstance.isVisible(),
                effectInstance.showIcon()
        );
    }
}
