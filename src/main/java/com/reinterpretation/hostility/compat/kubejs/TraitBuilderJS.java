package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitDeathContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import com.reinterpretation.hostility.api.trait.context.TraitHitContext;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.rhino.WrappedException;
import dev.latvian.mods.rhino.mod.util.color.Color;
import dev.latvian.mods.rhino.mod.wrapper.ColorWrapper;
import dev.latvian.mods.rhino.util.HideFromJS;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * JS-friendly fluent builder wrapper around {@link TraitBuilder}.
 * Avoids same-arity overloads across KubeJS TypeWrapper types (e.g. String vs int/Attribute)
 * and isolates JS callback exceptions so script errors are reported to KubeJS logs without crashing the server.
 */
public class TraitBuilderJS {

    private final TraitBuilder delegate;
    private final ScriptType scriptType;

    public TraitBuilderJS(String id) {
        this(id, ScriptType.STARTUP);
    }

    public TraitBuilderJS(String id, ScriptType scriptType) {
        this.delegate = new TraitBuilder(id);
        this.scriptType = scriptType != null ? scriptType : ScriptType.STARTUP;
    }

    @HideFromJS
    public TraitBuilder getDelegate() {
        return delegate;
    }

    @Info("Sets the level budget cost required to roll this trait (minimum 1).")
    public TraitBuilderJS cost(int cost) {
        delegate.cost(cost);
        return this;
    }

    @Info("Sets the random selection weight of this trait (minimum 1).")
    public TraitBuilderJS weight(int weight) {
        delegate.weight(weight);
        return this;
    }

    @Info("Sets the RGB display color (accepts 0xRRGGBB number, '#RRGGBB' string, named color, or KubeJS Color).")
    public TraitBuilderJS color(@Nullable Object colorValue) {
        if (colorValue == null) {
            return this;
        }
        if (colorValue instanceof Color kjsColor) {
            delegate.color(kjsColor.getRgbJS() & 0xFFFFFF);
            return this;
        }
        if (colorValue instanceof Number number) {
            delegate.color(number.intValue() & 0xFFFFFF);
            return this;
        }
        String raw = colorValue.toString().trim();
        if (raw.isEmpty()) {
            return this;
        }
        Color mapped = ColorWrapper.MAP.get(raw.toLowerCase(Locale.ROOT));
        if (mapped != null) {
            delegate.color(mapped.getRgbJS() & 0xFFFFFF);
            return this;
        }
        if (raw.startsWith("#")) {
            raw = raw.substring(1);
        } else if (raw.startsWith("0x") || raw.startsWith("0X")) {
            raw = raw.substring(2);
        }
        try {
            int parsed = (int) (Long.parseLong(raw, 16) & 0xFFFFFFL);
            delegate.color(parsed);
        } catch (NumberFormatException ex) {
            scriptType.console.warn("Invalid color '" + colorValue + "' for trait '" + delegate.getId() + "'");
        }
        return this;
    }

    @Info("Enables or disables this trait.")
    public TraitBuilderJS enabled(boolean enabled) {
        delegate.enabled(enabled);
        return this;
    }

    @Info("Disables this trait.")
    public TraitBuilderJS disable() {
        delegate.disable();
        return this;
    }

    @Info("Alias for disable(); removes this trait from active pool and execution.")
    public TraitBuilderJS remove() {
        delegate.remove();
        return this;
    }

    @Info("Sets a custom display name (String or Text Component), overriding localization keys.")
    public TraitBuilderJS displayName(@Nullable Object displayName) {
        if (displayName instanceof Component component) {
            delegate.displayName(component.getString());
        } else if (displayName != null) {
            delegate.displayName(displayName.toString());
        }
        return this;
    }

    @Info("Sets a custom description (String or Text Component), overriding localization keys.")
    public TraitBuilderJS description(@Nullable Object description) {
        if (description instanceof Component component) {
            delegate.description(component.getString());
        } else if (description != null) {
            delegate.description(description.toString());
        }
        return this;
    }

    @Info("Clears all behaviors from lower-precedence layers before applying hooks defined on this builder.")
    public TraitBuilderJS replaceBehavior() {
        delegate.replaceBehavior();
        return this;
    }

    public TraitBuilderJS replaceBehavior(boolean replace) {
        delegate.replaceBehavior(replace);
        return this;
    }

    @Info("Adds a permanent attribute modifier with 'addition' operation when the trait is applied.")
    public TraitBuilderJS addAttribute(Object attribute, double amount) {
        return addAttribute(attribute, amount, "addition");
    }

    @Info("Adds a permanent attribute modifier ('addition', 'multiply_base', or 'multiply_total') when the trait is applied.")
    public TraitBuilderJS addAttribute(@Nullable Object attribute, double amount, @Nullable Object operation) {
        Attribute resolvedAttr = resolveAttribute(attribute);
        if (resolvedAttr == null) {
            scriptType.console.warn("Unknown attribute '" + attribute + "' in trait '" + delegate.getId() + "'");
            return this;
        }
        AttributeModifier.Operation resolvedOp = resolveOperation(operation);
        delegate.addAttribute(resolvedAttr, amount, resolvedOp);
        return this;
    }

    @Info("Hook called when the trait is applied to a mob.")
    public TraitBuilderJS onApply(Consumer<TraitContext> handler) {
        if (handler != null) {
            delegate.onApply(safeConsumer("onApply", handler));
        }
        return this;
    }

    @Info("Hook called when the trait is removed from a mob.")
    public TraitBuilderJS onRemove(Consumer<TraitContext> handler) {
        if (handler != null) {
            delegate.onRemove(safeConsumer("onRemove", handler));
        }
        return this;
    }

    @Info("Hook called every server tick while a mob with this trait is alive.")
    public TraitBuilderJS onTick(Consumer<TraitContext> handler) {
        if (handler != null) {
            delegate.onTick(safeConsumer("onTick", handler));
        }
        return this;
    }

    @Info("Hook called during LivingAttackEvent when a mob with this trait is attacked (cancellable).")
    public TraitBuilderJS onAttacked(Consumer<TraitDamageContext> handler) {
        if (handler != null) {
            delegate.onAttacked(safeConsumer("onAttacked", handler));
        }
        return this;
    }

    @Info("Hook called during LivingHurtEvent when a mob with this trait takes damage.")
    public TraitBuilderJS onIncomingHurt(Consumer<TraitDamageContext> handler) {
        if (handler != null) {
            delegate.onIncomingHurt(safeConsumer("onIncomingHurt", handler));
        }
        return this;
    }

    @Info("Hook called during LivingHurtEvent when a mob with this trait deals damage.")
    public TraitBuilderJS onOutgoingHurt(Consumer<TraitDamageContext> handler) {
        if (handler != null) {
            delegate.onOutgoingHurt(safeConsumer("onOutgoingHurt", handler));
        }
        return this;
    }

    @Info("Hook called when an attack or counterattack from a mob with this trait hits a target.")
    public TraitBuilderJS onDealDamage(Consumer<TraitHitContext> handler) {
        if (handler != null) {
            delegate.onDealDamage(safeConsumer("onDealDamage", handler));
        }
        return this;
    }

    @Info("Hook called at HIGHEST priority during LivingDeathEvent when a mob with this trait is about to die.")
    public TraitBuilderJS onDeath(Consumer<TraitDeathContext> handler) {
        if (handler != null) {
            delegate.onDeath(safeConsumer("onDeath", handler));
        }
        return this;
    }

    @Info("Hook called during MobEffectEvent.Applicable when a status effect is being applied to a mob with this trait.")
    public TraitBuilderJS onEffectApplicable(Consumer<TraitEffectContext> handler) {
        if (handler != null) {
            delegate.onEffectApplicable(safeConsumer("onEffectApplicable", handler));
        }
        return this;
    }

    @Info("Filter predicate (entity, level) => boolean determining whether this trait can roll onto a mob.")
    public TraitBuilderJS canApplyTo(BiPredicate<LivingEntity, Integer> predicate) {
        if (predicate != null) {
            delegate.canApplyTo(safeBiPredicate("canApplyTo", predicate));
        }
        return this;
    }

    @Nullable
    private static Attribute resolveAttribute(@Nullable Object attribute) {
        if (attribute == null) {
            return null;
        }
        if (attribute instanceof Attribute attr) {
            return attr;
        }
        ResourceLocation rl = attribute instanceof ResourceLocation loc
                ? loc
                : ResourceLocation.tryParse(attribute.toString().trim());
        return rl != null ? ForgeRegistries.ATTRIBUTES.getValue(rl) : null;
    }

    private AttributeModifier.Operation resolveOperation(@Nullable Object operation) {
        if (operation == null) {
            return AttributeModifier.Operation.ADDITION;
        }
        if (operation instanceof AttributeModifier.Operation op) {
            return op;
        }
        if (operation instanceof Number num) {
            return AttributeModifier.Operation.fromValue(Mth.clamp(num.intValue(), 0, 2));
        }
        String raw = operation.toString().trim().toLowerCase(Locale.ROOT);
        return switch (raw) {
            case "addition", "add", "0" -> AttributeModifier.Operation.ADDITION;
            case "multiply_base", "multiply", "1" -> AttributeModifier.Operation.MULTIPLY_BASE;
            case "multiply_total", "total", "2" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
            default -> {
                scriptType.console.warn("Unknown attribute operation '" + operation + "' in trait '" + delegate.getId() + "', defaulting to 'addition'");
                yield AttributeModifier.Operation.ADDITION;
            }
        };
    }

    private <T> Consumer<T> safeConsumer(String hookName, Consumer<T> handler) {
        return ctx -> {
            try {
                handler.accept(ctx);
            } catch (Throwable ex) {
                logCallbackError(hookName, ex);
            }
        };
    }

    private BiPredicate<LivingEntity, Integer> safeBiPredicate(String hookName, BiPredicate<LivingEntity, Integer> predicate) {
        return (entity, level) -> {
            try {
                return predicate.test(entity, level);
            } catch (Throwable ex) {
                logCallbackError(hookName, ex);
                return false;
            }
        };
    }

    private void logCallbackError(String hookName, Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof WrappedException wrapped) {
            cause = wrapped.getWrappedException();
        }
        scriptType.console.error("Error in trait '" + delegate.getId() + "' " + hookName + " callback", cause);
    }
}
