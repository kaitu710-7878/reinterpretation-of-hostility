package com.reinterpretation.hostility.api.trait.context;

import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.damage.ModDamageTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;

/**
 * Context passed to trait damage hooks (attacked, incoming hurt, outgoing hurt).
 */
public class TraitDamageContext {

    private final LivingEntity target;
    @Nullable
    private final LivingEntity attacker;
    private final int targetLevel;
    private final int attackerLevel;
    @Nullable
    private final MobTraitCapability targetCapability;
    private final Set<String> attackerTraits;
    private final DamageSource source;
    private final long gameTime;

    private float amount;
    private boolean canceled;
    private float armorPierceRatio;
    private float protectionPierceRatio;

    public TraitDamageContext(
            LivingEntity target,
            @Nullable LivingEntity attacker,
            int targetLevel,
            int attackerLevel,
            @Nullable MobTraitCapability targetCapability,
            Set<String> attackerTraits,
            DamageSource source,
            float amount,
            long gameTime
    ) {
        this.target = target;
        this.attacker = attacker;
        this.targetLevel = targetLevel;
        this.attackerLevel = attackerLevel;
        this.targetCapability = targetCapability;
        this.attackerTraits = attackerTraits != null ? attackerTraits : Collections.emptySet();
        this.source = source;
        this.amount = amount;
        this.gameTime = gameTime;
    }

    public LivingEntity getTarget() {
        return target;
    }

    @Nullable
    public LivingEntity getAttacker() {
        return attacker;
    }

    public int getTargetLevel() {
        return targetLevel;
    }

    public int getAttackerLevel() {
        return attackerLevel;
    }

    @Nullable
    public MobTraitCapability getTargetCapability() {
        return targetCapability;
    }

    public Set<String> getAttackerTraits() {
        return attackerTraits;
    }

    public boolean hasTargetTrait(String traitId) {
        return targetCapability != null && targetCapability.hasTrait(TraitRegistry.normalizeId(traitId));
    }

    public boolean hasAttackerTrait(String traitId) {
        return attackerTraits.contains(TraitRegistry.normalizeId(traitId));
    }

    public DamageSource getSource() {
        return source;
    }

    public long getGameTime() {
        return gameTime;
    }

    public RandomSource getRandom() {
        return attacker != null ? attacker.getRandom() : target.getRandom();
    }

    public float getAmount() {
        return amount;
    }

    public void setAmount(float amount) {
        this.amount = Math.max(0.0f, amount);
    }

    public void multiplyAmount(float multiplier) {
        this.amount = Math.max(0.0f, this.amount * multiplier);
    }

    public void addAmount(float delta) {
        this.amount = Math.max(0.0f, this.amount + delta);
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void cancel() {
        this.canceled = true;
    }

    public float getPierceRatio() {
        return Math.min(1.0f, armorPierceRatio + protectionPierceRatio);
    }

    public float getArmorPierceRatio() {
        return armorPierceRatio;
    }

    public float getProtectionPierceRatio() {
        return protectionPierceRatio;
    }

    public void addPierceRatio(float ratio) {
        addArmorPierceRatio(ratio);
    }

    public void addArmorPierceRatio(float ratio) {
        this.armorPierceRatio = Math.min(1.0f, Math.max(0.0f, this.armorPierceRatio + ratio));
    }

    public void addProtectionPierceRatio(float ratio) {
        this.protectionPierceRatio = Math.min(1.0f, Math.max(0.0f, this.protectionPierceRatio + ratio));
    }

    public boolean isProjectile() {
        return source.is(DamageTypeTags.IS_PROJECTILE);
    }

    public boolean isBypassesInvulnerability() {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    private static final TagKey<DamageType> TAG_FORGE_MAGIC =
            TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("forge", "is_magic"));

    public boolean isMagic() {
        if (source.is(ModDamageTypes.PROTECTION_PIERCE) || source.is(ModDamageTypes.ARMOR_PIERCE)) {
            return false;
        }
        return source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                || source.is(TAG_FORGE_MAGIC);
    }

    public boolean isMeleePhysical() {
        if (source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.BYPASSES_ARMOR)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)) {
            return false;
        }
        return source.getEntity() instanceof LivingEntity
                && source.getDirectEntity() == source.getEntity();
    }

    public void addTargetEffect(String effectId, int durationTicks) {
        addTargetEffect(effectId, durationTicks, 0);
    }

    public void addTargetEffect(String effectId, int durationTicks, int amplifier) {
        addEffectTo(target, effectId, durationTicks, amplifier);
    }

    public void addAttackerEffect(String effectId, int durationTicks) {
        addAttackerEffect(effectId, durationTicks, 0);
    }

    public void addAttackerEffect(String effectId, int durationTicks, int amplifier) {
        if (attacker != null) {
            addEffectTo(attacker, effectId, durationTicks, amplifier);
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
