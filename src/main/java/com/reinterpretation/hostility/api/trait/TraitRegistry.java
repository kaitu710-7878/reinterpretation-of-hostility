package com.reinterpretation.hostility.api.trait;

import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.trait.TraitType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Central runtime registry for all hostility traits (built-in, addon, KubeJS, datapack).
 */
public final class TraitRegistry {

    private static final Map<String, TraitDefinition> TRAITS = new LinkedHashMap<>();

    private TraitRegistry() {
    }

    /**
     * Normalizes a trait ID. Built-in traits accept both "id" and "rohostility:id".
     */
    public static String normalizeId(String rawId) {
        if (rawId == null) {
            return "";
        }
        String trimmed = rawId.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith(ReinterpretationOfHostility.MODID + ":")) {
            String stripped = trimmed.substring(ReinterpretationOfHostility.MODID.length() + 1);
            if (TraitType.byId(stripped) != null || TRAITS.containsKey(stripped)) {
                return stripped;
            }
        }
        return trimmed;
    }

    public static synchronized void registerBuiltin(TraitType type, TraitBehavior behavior) {
        TraitDefinition def = new TraitDefinition(
                type.getId(),
                TraitDefinition.LayerSource.BUILTIN,
                type,
                type.getDefaultCost(),
                type.getDefaultWeight(),
                type.getColor(),
                true,
                null,
                null,
                behavior
        );
        TRAITS.put(type.getId(), def);
    }

    public static synchronized void register(TraitDefinition definition) {
        String id = normalizeId(definition.getId());
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Trait ID cannot be empty");
        }
        TraitDefinition existing = TRAITS.get(id);
        if (existing != null) {
            if (existing.getOrigin().ordinal() < definition.getOrigin().ordinal()) {
                ReinterpretationOfHostility.LOGGER.warn(
                        "Trait '{}' already exists in lower layer '{}'; applying '{}' definition as a layer override instead of replacing base definition.",
                        id, existing.getOrigin(), definition.getOrigin());
                TraitDefinition.OverrideLayer layer = existing.getOrCreateLayer(definition.getOrigin());
                layer.cost = definition.getCost();
                layer.weight = definition.getWeight();
                layer.color = definition.getColor();
                layer.enabled = definition.isEnabled();
                layer.displayName = definition.getCustomDisplayName();
                layer.description = definition.getCustomDescription();
                layer.replaceBehavior = true;
                layer.behavior = definition.getBaseBehavior();
                layer.appliedCount = 1;
                return;
            }
            ReinterpretationOfHostility.LOGGER.warn("Trait '{}' is already registered in layer '{}'; overwriting definition.", id, existing.getOrigin());
            definition.copyHigherLayersFrom(existing, definition.getOrigin());
        }
        TRAITS.put(id, definition);
    }

    @Nullable
    public static TraitDefinition get(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String normalized = normalizeId(id);
        TraitDefinition def = TRAITS.get(normalized);
        if (def == null && !normalized.equals(id)) {
            def = TRAITS.get(id);
        }
        return def;
    }

    public static boolean contains(String id) {
        return get(id) != null;
    }

    public static synchronized Collection<TraitDefinition> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(TRAITS.values()));
    }

    public static synchronized List<TraitDefinition> getEnabledTraits() {
        List<TraitDefinition> list = new ArrayList<>();
        for (TraitDefinition def : TRAITS.values()) {
            if (def.isEnabled()) {
                list.add(def);
            }
        }
        return list;
    }

    public static synchronized List<TraitDefinition> getSortedEnabledTraits() {
        List<TraitDefinition> list = getEnabledTraits();
        list.sort(Comparator.comparingInt(TraitDefinition::getCost).thenComparing(TraitDefinition::getId));
        return list;
    }

    public static synchronized List<TraitDefinition> getSortedAllTraits() {
        List<TraitDefinition> list = new ArrayList<>(TRAITS.values());
        list.sort(Comparator.comparingInt(TraitDefinition::getCost).thenComparing(TraitDefinition::getId));
        return list;
    }

    /**
     * Clears all overrides and dynamically-added traits originating from the specified layer.
     */
    public static synchronized void clearLayer(TraitDefinition.LayerSource source) {
        Iterator<Map.Entry<String, TraitDefinition>> it = TRAITS.entrySet().iterator();
        while (it.hasNext()) {
            TraitDefinition def = it.next().getValue();
            if (def.getOrigin() == source) {
                it.remove();
            } else {
                def.clearLayer(source);
            }
        }
    }
}
