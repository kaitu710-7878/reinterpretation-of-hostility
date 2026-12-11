package com.reinterpretation.hostility.api.trait;

import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitDeathContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import com.reinterpretation.hostility.api.trait.context.TraitHitContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * Fluent builder for registering new traits or modifying existing traits
 * across Addon Mods, KubeJS, and Datapacks.
 */
public class TraitBuilder {

    public record AttributeEntry(Attribute attribute, double amount, AttributeModifier.Operation operation, UUID uuid, String name) {
    }

    private final String id;
    @Nullable
    private Integer cost;
    @Nullable
    private Integer weight;
    @Nullable
    private Integer color;
    @Nullable
    private Boolean enabled;
    @Nullable
    private String displayName;
    @Nullable
    private String description;
    private boolean replaceBehavior;

    private final List<AttributeEntry> attributes = new ArrayList<>();
    private final List<Consumer<TraitContext>> onApplyHandlers = new ArrayList<>();
    private final List<Consumer<TraitContext>> onRemoveHandlers = new ArrayList<>();
    private final List<Consumer<TraitContext>> onTickHandlers = new ArrayList<>();
    private final List<Consumer<TraitDamageContext>> onAttackedHandlers = new ArrayList<>();
    private final List<Consumer<TraitDamageContext>> onIncomingHurtHandlers = new ArrayList<>();
    private final List<Consumer<TraitDamageContext>> onOutgoingHurtHandlers = new ArrayList<>();
    private final List<Consumer<TraitHitContext>> onDealDamageHandlers = new ArrayList<>();
    private final List<Consumer<TraitDeathContext>> onDeathHandlers = new ArrayList<>();
    private final List<Consumer<TraitEffectContext>> onEffectApplicableHandlers = new ArrayList<>();
    @Nullable
    private BiPredicate<LivingEntity, Integer> canApplyPredicate;
    @Nullable
    private TraitBehavior customBehavior;

    public TraitBuilder(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public TraitBuilder cost(int cost) {
        this.cost = cost;
        return this;
    }

    public TraitBuilder weight(int weight) {
        this.weight = weight;
        return this;
    }

    public TraitBuilder color(int color) {
        this.color = color;
        return this;
    }

    public TraitBuilder enabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public TraitBuilder disable() {
        this.enabled = false;
        return this;
    }

    public TraitBuilder remove() {
        this.enabled = false;
        return this;
    }

    public TraitBuilder displayName(String displayName) {
        this.displayName = displayName;
        return this;
    }

    public TraitBuilder description(String description) {
        this.description = description;
        return this;
    }

    public TraitBuilder replaceBehavior() {
        this.replaceBehavior = true;
        return this;
    }

    public TraitBuilder replaceBehavior(boolean replace) {
        this.replaceBehavior = replace;
        return this;
    }

    public TraitBuilder behavior(TraitBehavior behavior) {
        this.customBehavior = behavior;
        return this;
    }

    public TraitBuilder addAttribute(Attribute attribute, double amount, AttributeModifier.Operation operation) {
        if (attribute != null) {
            int idx = attributes.size();
            var attrKey = ForgeRegistries.ATTRIBUTES.getKey(attribute);
            String keyStr = attrKey != null ? attrKey.toString() : attribute.getDescriptionId();
            UUID uuid = UUID.nameUUIDFromBytes(("rohostility:trait:" + id + ":" + keyStr + ":" + idx).getBytes(StandardCharsets.UTF_8));
            String modName = "rohostility_trait_" + id.replace(':', '_') + "_" + idx;
            attributes.add(new AttributeEntry(attribute, amount, operation, uuid, modName));
        }
        return this;
    }

    public TraitBuilder onApply(Consumer<TraitContext> handler) {
        this.onApplyHandlers.add(handler);
        return this;
    }

    public TraitBuilder onRemove(Consumer<TraitContext> handler) {
        this.onRemoveHandlers.add(handler);
        return this;
    }

    public TraitBuilder onTick(Consumer<TraitContext> handler) {
        this.onTickHandlers.add(handler);
        return this;
    }

    public TraitBuilder onAttacked(Consumer<TraitDamageContext> handler) {
        this.onAttackedHandlers.add(handler);
        return this;
    }

    public TraitBuilder onIncomingHurt(Consumer<TraitDamageContext> handler) {
        this.onIncomingHurtHandlers.add(handler);
        return this;
    }

    public TraitBuilder onOutgoingHurt(Consumer<TraitDamageContext> handler) {
        this.onOutgoingHurtHandlers.add(handler);
        return this;
    }

    public TraitBuilder onDealDamage(Consumer<TraitHitContext> handler) {
        this.onDealDamageHandlers.add(handler);
        return this;
    }

    public TraitBuilder onDeath(Consumer<TraitDeathContext> handler) {
        this.onDeathHandlers.add(handler);
        return this;
    }

    public TraitBuilder onEffectApplicable(Consumer<TraitEffectContext> handler) {
        this.onEffectApplicableHandlers.add(handler);
        return this;
    }

    public TraitBuilder canApplyTo(BiPredicate<LivingEntity, Integer> predicate) {
        this.canApplyPredicate = predicate;
        return this;
    }

    @Nullable
    public TraitBehavior buildBehaviorOrNull() {
        boolean hasHooks = customBehavior != null
                || !attributes.isEmpty()
                || !onApplyHandlers.isEmpty()
                || !onRemoveHandlers.isEmpty()
                || !onTickHandlers.isEmpty()
                || !onAttackedHandlers.isEmpty()
                || !onIncomingHurtHandlers.isEmpty()
                || !onOutgoingHurtHandlers.isEmpty()
                || !onDealDamageHandlers.isEmpty()
                || !onDeathHandlers.isEmpty()
                || !onEffectApplicableHandlers.isEmpty()
                || canApplyPredicate != null;

        if (!hasHooks) {
            return null;
        }

        final TraitBehavior base = customBehavior;
        final List<AttributeEntry> attrs = List.copyOf(attributes);
        final List<Consumer<TraitContext>> applyList = List.copyOf(onApplyHandlers);
        final List<Consumer<TraitContext>> removeList = List.copyOf(onRemoveHandlers);
        final List<Consumer<TraitContext>> tickList = List.copyOf(onTickHandlers);
        final List<Consumer<TraitDamageContext>> attackedList = List.copyOf(onAttackedHandlers);
        final List<Consumer<TraitDamageContext>> inHurtList = List.copyOf(onIncomingHurtHandlers);
        final List<Consumer<TraitDamageContext>> outHurtList = List.copyOf(onOutgoingHurtHandlers);
        final List<Consumer<TraitHitContext>> dealList = List.copyOf(onDealDamageHandlers);
        final List<Consumer<TraitDeathContext>> deathList = List.copyOf(onDeathHandlers);
        final List<Consumer<TraitEffectContext>> effectList = List.copyOf(onEffectApplicableHandlers);
        final BiPredicate<LivingEntity, Integer> predicate = canApplyPredicate;

        return new TraitBehavior() {
            @Override
            public void onApply(TraitContext ctx) {
                for (AttributeEntry entry : attrs) {
                    AttributeInstance inst = ctx.getEntity().getAttribute(entry.attribute());
                    if (inst != null) {
                        inst.removeModifier(entry.uuid());
                        inst.addPermanentModifier(new AttributeModifier(
                                entry.uuid(), entry.name(), entry.amount(), entry.operation()));
                    }
                }
                if (base != null) {
                    base.onApply(ctx);
                }
                for (Consumer<TraitContext> c : applyList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onRemove(TraitContext ctx) {
                for (AttributeEntry entry : attrs) {
                    AttributeInstance inst = ctx.getEntity().getAttribute(entry.attribute());
                    if (inst != null) {
                        inst.removeModifier(entry.uuid());
                    }
                }
                if (base != null) {
                    base.onRemove(ctx);
                }
                for (Consumer<TraitContext> c : removeList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onTick(TraitContext ctx) {
                if (base != null) {
                    base.onTick(ctx);
                }
                for (Consumer<TraitContext> c : tickList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onAttacked(TraitDamageContext ctx) {
                if (base != null) {
                    base.onAttacked(ctx);
                }
                for (Consumer<TraitDamageContext> c : attackedList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onIncomingHurt(TraitDamageContext ctx) {
                if (base != null) {
                    base.onIncomingHurt(ctx);
                }
                for (Consumer<TraitDamageContext> c : inHurtList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onOutgoingHurt(TraitDamageContext ctx) {
                if (base != null) {
                    base.onOutgoingHurt(ctx);
                }
                for (Consumer<TraitDamageContext> c : outHurtList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onDealDamage(TraitHitContext ctx) {
                if (base != null) {
                    base.onDealDamage(ctx);
                }
                for (Consumer<TraitHitContext> c : dealList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onDeath(TraitDeathContext ctx) {
                if (base != null) {
                    base.onDeath(ctx);
                }
                for (Consumer<TraitDeathContext> c : deathList) {
                    c.accept(ctx);
                }
            }

            @Override
            public void onEffectApplicable(TraitEffectContext ctx) {
                if (base != null) {
                    base.onEffectApplicable(ctx);
                }
                for (Consumer<TraitEffectContext> c : effectList) {
                    c.accept(ctx);
                }
            }

            @Override
            public boolean canApplyTo(LivingEntity entity, int level) {
                if (base != null && !base.canApplyTo(entity, level)) {
                    return false;
                }
                return predicate == null || predicate.test(entity, level);
            }
        };
    }

    public TraitDefinition buildDefinition(TraitDefinition.LayerSource origin) {
        return new TraitDefinition(
                id,
                origin,
                null,
                cost != null ? cost : 100,
                weight != null ? weight : 50,
                color != null ? color : 0xFFFFFF,
                enabled != null ? enabled : true,
                displayName,
                description,
                buildBehaviorOrNull()
        );
    }

    public void applyToLayer(TraitDefinition def, TraitDefinition.LayerSource source) {
        TraitDefinition.OverrideLayer layer = def.getOrCreateLayer(source);
        if (cost != null) {
            layer.cost = cost;
        }
        if (weight != null) {
            layer.weight = weight;
        }
        if (color != null) {
            layer.color = color;
        }
        if (enabled != null) {
            layer.enabled = enabled;
        }
        if (displayName != null) {
            layer.displayName = displayName;
        }
        if (description != null) {
            layer.description = description;
        }
        if (replaceBehavior) {
            layer.replaceBehavior = true;
        }
        TraitBehavior built = buildBehaviorOrNull();
        if (built != null) {
            layer.behavior = built;
        }
    }
}
