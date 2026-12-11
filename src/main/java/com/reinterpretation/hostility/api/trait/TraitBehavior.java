package com.reinterpretation.hostility.api.trait;

import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitDeathContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import com.reinterpretation.hostility.api.trait.context.TraitHitContext;
import net.minecraft.world.entity.LivingEntity;

/**
 * Behavioral hooks for a hostility trait.
 * Implement any subset of these methods to define custom trait logic without Mixins.
 */
public interface TraitBehavior {

    TraitBehavior EMPTY = new TraitBehavior() {};

    /**
     * Called when the trait is applied to a mob (on spawn or via command/API).
     */
    default void onApply(TraitContext ctx) {
    }

    /**
     * Called when the trait is removed from a mob via API/command.
     */
    default void onRemove(TraitContext ctx) {
    }

    /**
     * Called every server tick while the mob is alive.
     */
    default void onTick(TraitContext ctx) {
    }

    /**
     * Called during LivingAttackEvent when a mob with this trait is attacked (cancellable).
     */
    default void onAttacked(TraitDamageContext ctx) {
    }

    /**
     * Called during LivingHurtEvent when a mob with this trait is taking damage.
     */
    default void onIncomingHurt(TraitDamageContext ctx) {
    }

    /**
     * Called during LivingHurtEvent when a mob with this trait is dealing damage.
     */
    default void onOutgoingHurt(TraitDamageContext ctx) {
    }

    /**
     * Called when an attack (or counterattack) from a mob with this trait hits a target.
     */
    default void onDealDamage(TraitHitContext ctx) {
    }

    /**
     * Called during LivingDeathEvent (HIGHEST priority) when a mob with this trait is about to die.
     */
    default void onDeath(TraitDeathContext ctx) {
    }

    /**
     * Called during MobEffectEvent.Applicable when a potion effect is being applied to a mob with this trait.
     */
    default void onEffectApplicable(TraitEffectContext ctx) {
    }

    /**
     * Optional filter determining whether this trait can roll onto the given entity.
     */
    default boolean canApplyTo(LivingEntity entity, int level) {
        return true;
    }
}
