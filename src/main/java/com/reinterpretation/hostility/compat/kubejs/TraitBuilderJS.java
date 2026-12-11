package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitDeathContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import com.reinterpretation.hostility.api.trait.context.TraitHitContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Consumer;

/**
 * JS-friendly fluent builder wrapper around {@link TraitBuilder}.
 */
public class TraitBuilderJS {

    private final TraitBuilder delegate;

    public TraitBuilderJS(String id) {
        this.delegate = new TraitBuilder(id);
    }

    public TraitBuilder getDelegate() {
        return delegate;
    }

    public TraitBuilderJS cost(int cost) {
        delegate.cost(cost);
        return this;
    }

    public TraitBuilderJS weight(int weight) {
        delegate.weight(weight);
        return this;
    }

    public TraitBuilderJS color(int color) {
        delegate.color(color);
        return this;
    }

    public TraitBuilderJS color(String hexColor) {
        String raw = hexColor.trim();
        if (raw.startsWith("#")) {
            raw = raw.substring(1);
        } else if (raw.startsWith("0x") || raw.startsWith("0X")) {
            raw = raw.substring(2);
        }
        delegate.color(Integer.parseInt(raw, 16) & 0xFFFFFF);
        return this;
    }

    public TraitBuilderJS enabled(boolean enabled) {
        delegate.enabled(enabled);
        return this;
    }

    public TraitBuilderJS disable() {
        delegate.disable();
        return this;
    }

    public TraitBuilderJS remove() {
        delegate.remove();
        return this;
    }

    public TraitBuilderJS displayName(String displayName) {
        delegate.displayName(displayName);
        return this;
    }

    public TraitBuilderJS description(String description) {
        delegate.description(description);
        return this;
    }

    public TraitBuilderJS replaceBehavior() {
        delegate.replaceBehavior();
        return this;
    }

    public TraitBuilderJS replaceBehavior(boolean replace) {
        delegate.replaceBehavior(replace);
        return this;
    }

    public TraitBuilderJS addAttribute(String attributeId, double amount, String operation) {
        ResourceLocation rl = ResourceLocation.tryParse(attributeId);
        if (rl != null) {
            Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(rl);
            if (attr != null) {
                AttributeModifier.Operation op = switch (operation.toLowerCase()) {
                    case "multiply_base" -> AttributeModifier.Operation.MULTIPLY_BASE;
                    case "multiply_total" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
                    default -> AttributeModifier.Operation.ADDITION;
                };
                delegate.addAttribute(attr, amount, op);
            }
        }
        return this;
    }

    public TraitBuilderJS addAttribute(Attribute attribute, double amount, AttributeModifier.Operation operation) {
        delegate.addAttribute(attribute, amount, operation);
        return this;
    }

    public TraitBuilderJS onApply(Consumer<TraitContext> handler) {
        delegate.onApply(handler);
        return this;
    }

    public TraitBuilderJS onRemove(Consumer<TraitContext> handler) {
        delegate.onRemove(handler);
        return this;
    }

    public TraitBuilderJS onTick(Consumer<TraitContext> handler) {
        delegate.onTick(handler);
        return this;
    }

    public TraitBuilderJS onAttacked(Consumer<TraitDamageContext> handler) {
        delegate.onAttacked(handler);
        return this;
    }

    public TraitBuilderJS onIncomingHurt(Consumer<TraitDamageContext> handler) {
        delegate.onIncomingHurt(handler);
        return this;
    }

    public TraitBuilderJS onOutgoingHurt(Consumer<TraitDamageContext> handler) {
        delegate.onOutgoingHurt(handler);
        return this;
    }

    public TraitBuilderJS onDealDamage(Consumer<TraitHitContext> handler) {
        delegate.onDealDamage(handler);
        return this;
    }

    public TraitBuilderJS onDeath(Consumer<TraitDeathContext> handler) {
        delegate.onDeath(handler);
        return this;
    }

    public TraitBuilderJS onEffectApplicable(Consumer<TraitEffectContext> handler) {
        delegate.onEffectApplicable(handler);
        return this;
    }
}
