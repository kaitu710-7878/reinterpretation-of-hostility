package com.reinterpretation.hostility.api.trait.context;

import com.reinterpretation.hostility.api.trait.TraitRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Collections;
import java.util.Set;

/**
 * Context passed to on-hit trait hooks (normal attacks and counterattack triggers).
 */
public class TraitHitContext {

    private final LivingEntity attacker;
    private final LivingEntity target;
    private final int attackerLevel;
    private final Set<String> attackerTraits;
    private final long gameTime;

    public TraitHitContext(
            LivingEntity attacker,
            LivingEntity target,
            int attackerLevel,
            Set<String> attackerTraits,
            long gameTime
    ) {
        this.attacker = attacker;
        this.target = target;
        this.attackerLevel = attackerLevel;
        this.attackerTraits = attackerTraits != null ? attackerTraits : Collections.emptySet();
        this.gameTime = gameTime;
    }

    public LivingEntity getAttacker() {
        return attacker;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public int getAttackerLevel() {
        return attackerLevel;
    }

    public Set<String> getAttackerTraits() {
        return attackerTraits;
    }

    public boolean hasAttackerTrait(String traitId) {
        return attackerTraits.contains(TraitRegistry.normalizeId(traitId));
    }

    public long getGameTime() {
        return gameTime;
    }

    public RandomSource getRandom() {
        return attacker.getRandom();
    }

    public void addTargetEffect(String effectId, int durationTicks) {
        addTargetEffect(effectId, durationTicks, 0);
    }

    public void addTargetEffect(String effectId, int durationTicks, int amplifier) {
        addEffectTo(target, effectId, durationTicks, amplifier);
    }

    public void addSelfEffect(String effectId, int durationTicks) {
        addSelfEffect(effectId, durationTicks, 0);
    }

    public void addSelfEffect(String effectId, int durationTicks, int amplifier) {
        addEffectTo(attacker, effectId, durationTicks, amplifier);
    }

    public void healSelf(float amount) {
        if (amount > 0.0f && attacker.isAlive()) {
            attacker.heal(amount);
        }
    }

    public void healSelfPercent(float percent) {
        if (percent > 0.0f && attacker.isAlive()) {
            attacker.heal(attacker.getMaxHealth() * percent);
        }
    }

    public void igniteTarget(int seconds) {
        if (seconds > 0) {
            target.setSecondsOnFire(seconds);
        }
    }

    private static void addEffectTo(LivingEntity living, String effectId, int durationTicks, int amplifier) {
        ResourceLocation rl = ResourceLocation.tryParse(effectId);
        if (rl == null) {
            return;
        }
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(rl);
        if (effect != null) {
            living.addEffect(new MobEffectInstance(effect, durationTicks, amplifier));
        }
    }
}
