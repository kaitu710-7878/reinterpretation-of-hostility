package com.reinterpretation.hostility.api.trait.context;

import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Context passed to trait lifecycle and tick hooks.
 */
public class TraitContext {

    private final LivingEntity entity;
    private final int level;
    private final MobTraitCapability capability;
    private final long gameTime;

    public TraitContext(LivingEntity entity, int level, MobTraitCapability capability, long gameTime) {
        this.entity = entity;
        this.level = level;
        this.capability = capability;
        this.gameTime = gameTime;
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

    public long getGameTime() {
        return gameTime;
    }

    public RandomSource getRandom() {
        return entity.getRandom();
    }

    public boolean hasTrait(String traitId) {
        return capability != null && capability.hasTrait(TraitRegistry.normalizeId(traitId));
    }

    public float getHealth() {
        return entity.getHealth();
    }

    public float getMaxHealth() {
        return entity.getMaxHealth();
    }

    public void heal(float amount) {
        if (amount > 0.0f && entity.isAlive()) {
            entity.heal(amount);
        }
    }

    public void healPercent(float percent) {
        if (percent > 0.0f && entity.isAlive()) {
            entity.heal(entity.getMaxHealth() * percent);
        }
    }

    public void addEffect(String effectId, int durationTicks) {
        addEffect(effectId, durationTicks, 0);
    }

    public void addEffect(String effectId, int durationTicks, int amplifier) {
        ResourceLocation rl = ResourceLocation.tryParse(effectId);
        if (rl == null) {
            return;
        }
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(rl);
        if (effect != null) {
            entity.addEffect(new MobEffectInstance(effect, durationTicks, amplifier));
        }
    }
}
