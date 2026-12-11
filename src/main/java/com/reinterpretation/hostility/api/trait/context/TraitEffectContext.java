package com.reinterpretation.hostility.api.trait.context;

import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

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

    public String getEffectId() {
        ResourceLocation key = ForgeRegistries.MOB_EFFECTS.getKey(effectInstance.getEffect());
        return key != null ? key.toString() : "";
    }

    public int getDuration() {
        return effectInstance.getDuration();
    }

    public int getAmplifier() {
        return effectInstance.getAmplifier();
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

    public boolean isBeneficial() {
        return effectInstance.getEffect().isBeneficial();
    }

    public boolean isHarmful() {
        return effectInstance.getEffect().getCategory() == MobEffectCategory.HARMFUL;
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
