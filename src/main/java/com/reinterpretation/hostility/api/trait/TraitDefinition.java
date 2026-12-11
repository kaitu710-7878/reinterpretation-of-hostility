package com.reinterpretation.hostility.api.trait;

import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.config.ModConfig;
import com.reinterpretation.hostility.trait.TraitType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Complete runtime definition of a hostility trait, supporting layered overrides
 * from Builtin, Addon Mods, KubeJS, Datapacks, and Server->Client synchronization.
 */
public class TraitDefinition {

    public enum LayerSource {
        BUILTIN,
        ADDON,
        KUBEJS_STARTUP,
        DATAPACK,
        KUBEJS_SERVER,
        REMOTE_SYNC
    }

    public static final class OverrideLayer {
        @Nullable
        public Integer cost;
        @Nullable
        public Integer weight;
        @Nullable
        public Integer color;
        @Nullable
        public Boolean enabled;
        @Nullable
        public String displayName;
        @Nullable
        public String description;
        public boolean replaceBehavior;
        @Nullable
        public TraitBehavior behavior;
        public int appliedCount;

        public boolean isEmpty() {
            return cost == null
                    && weight == null
                    && color == null
                    && enabled == null
                    && displayName == null
                    && description == null
                    && !replaceBehavior
                    && behavior == null;
        }
    }

    private final String id;
    private final LayerSource origin;
    @Nullable
    private final TraitType builtinType;

    private final int baseCost;
    private final int baseWeight;
    private final int baseColor;
    private final boolean baseEnabled;
    @Nullable
    private final String baseDisplayName;
    @Nullable
    private final String baseDescription;
    private final TraitBehavior baseBehavior;

    private final Map<LayerSource, OverrideLayer> layers = new EnumMap<>(LayerSource.class);

    public TraitDefinition(
            String id,
            int baseCost,
            int baseWeight,
            int baseColor,
            @Nullable TraitBehavior baseBehavior
    ) {
        this(TraitRegistry.normalizeId(id), LayerSource.ADDON, null, baseCost, baseWeight, baseColor, true, null, null, baseBehavior);
    }

    public TraitDefinition(
            String id,
            LayerSource origin,
            @Nullable TraitType builtinType,
            int baseCost,
            int baseWeight,
            int baseColor,
            boolean baseEnabled,
            @Nullable String baseDisplayName,
            @Nullable String baseDescription,
            @Nullable TraitBehavior baseBehavior
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.origin = origin != null ? origin : LayerSource.ADDON;
        this.builtinType = builtinType;
        this.baseCost = Math.max(1, baseCost);
        this.baseWeight = Math.max(1, baseWeight);
        this.baseColor = baseColor & 0xFFFFFF;
        this.baseEnabled = baseEnabled;
        this.baseDisplayName = baseDisplayName;
        this.baseDescription = baseDescription;
        this.baseBehavior = baseBehavior != null ? baseBehavior : TraitBehavior.EMPTY;
    }

    public String getId() {
        return id;
    }

    public LayerSource getOrigin() {
        return origin;
    }

    @Nullable
    public TraitType getBuiltinType() {
        return builtinType;
    }

    public boolean isBuiltin() {
        return builtinType != null;
    }

    public TraitBehavior getBaseBehavior() {
        return baseBehavior;
    }

    public void setLayer(LayerSource source, OverrideLayer layer) {
        if (layer == null || layer.isEmpty()) {
            layers.remove(source);
        } else {
            layers.put(source, layer);
        }
    }

    public OverrideLayer getOrCreateLayer(LayerSource source) {
        return layers.computeIfAbsent(source, k -> new OverrideLayer());
    }

    public void clearLayer(LayerSource source) {
        layers.remove(source);
    }

    @Nullable
    public OverrideLayer getLayer(LayerSource source) {
        return layers.get(source);
    }

    public void copyHigherLayersFrom(TraitDefinition previous, LayerSource aboveSource) {
        for (LayerSource src : LayerSource.values()) {
            if (src.ordinal() > aboveSource.ordinal()) {
                OverrideLayer prevLayer = previous.layers.get(src);
                if (prevLayer != null && !prevLayer.isEmpty()) {
                    layers.put(src, prevLayer);
                }
            }
        }
    }

    public int getCost() {
        Integer override = resolveLast(l -> l.cost);
        if (override != null) {
            return Math.max(1, override);
        }
        if (builtinType != null && ModConfig.COMMON_SPEC.isLoaded()) {
            ModConfig.TraitConfigEntry entry = ModConfig.COMMON.traits.get(builtinType);
            if (entry != null) {
                return Math.max(1, entry.cost().get());
            }
        }
        return baseCost;
    }

    public int getWeight() {
        Integer override = resolveLast(l -> l.weight);
        if (override != null) {
            return Math.max(1, override);
        }
        if (builtinType != null && ModConfig.COMMON_SPEC.isLoaded()) {
            ModConfig.TraitConfigEntry entry = ModConfig.COMMON.traits.get(builtinType);
            if (entry != null) {
                return Math.max(1, entry.weight().get());
            }
        }
        return baseWeight;
    }

    public int getColor() {
        Integer override = resolveLast(l -> l.color);
        return override != null ? (override & 0xFFFFFF) : baseColor;
    }

    public boolean isEnabled() {
        Boolean override = resolveLast(l -> l.enabled);
        if (override != null) {
            return override;
        }
        if (builtinType != null && ModConfig.COMMON_SPEC.isLoaded()) {
            ModConfig.TraitConfigEntry entry = ModConfig.COMMON.traits.get(builtinType);
            if (entry != null) {
                return entry.enabled().get();
            }
        }
        return baseEnabled;
    }

    @Nullable
    public String getCustomDisplayName() {
        String override = resolveLast(l -> l.displayName);
        return override != null ? override : baseDisplayName;
    }

    @Nullable
    public String getCustomDescription() {
        String override = resolveLast(l -> l.description);
        return override != null ? override : baseDescription;
    }

    public String getTranslationKey() {
        String sanitized = id.replace('/', '.');
        if (sanitized.contains(":")) {
            return "trait." + sanitized.replace(':', '.');
        }
        return "trait." + ReinterpretationOfHostility.MODID + "." + sanitized;
    }

    public String getDescTranslationKey() {
        return getTranslationKey() + ".desc";
    }

    public MutableComponent getDisplayName() {
        int color = getColor();
        String custom = getCustomDisplayName();
        if (custom != null && !custom.isEmpty()) {
            return parseCustomComponent(custom).withStyle(style -> style.withColor(color));
        }
        return Component.translatable(getTranslationKey()).withStyle(style -> style.withColor(color));
    }

    public MutableComponent getDescription() {
        String custom = getCustomDescription();
        if (custom != null && !custom.isEmpty()) {
            return parseCustomComponent(custom);
        }
        return Component.translatable(getDescTranslationKey());
    }

    private static MutableComponent parseCustomComponent(String raw) {
        String trimmed = raw.trim();
        if ((trimmed.startsWith("{") && trimmed.endsWith("}"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
            try {
                MutableComponent parsed = Component.Serializer.fromJson(trimmed);
                if (parsed != null) {
                    return parsed;
                }
            } catch (Exception ignored) {
            }
        }
        return Component.literal(raw);
    }

    public List<TraitBehavior> getEffectiveBehaviors() {
        if (!isEnabled()) {
            return Collections.emptyList();
        }
        List<TraitBehavior> active = new ArrayList<>();
        active.add(baseBehavior);

        for (LayerSource src : LayerSource.values()) {
            if (src == LayerSource.BUILTIN || src == LayerSource.REMOTE_SYNC) {
                continue;
            }
            OverrideLayer layer = layers.get(src);
            if (layer == null) {
                continue;
            }
            if (layer.replaceBehavior) {
                active.clear();
            }
            if (layer.behavior != null) {
                active.add(layer.behavior);
            }
        }
        return active;
    }

    @Nullable
    private <T> T resolveLast(java.util.function.Function<OverrideLayer, T> getter) {
        T result = null;
        for (LayerSource src : LayerSource.values()) {
            OverrideLayer layer = layers.get(src);
            if (layer != null) {
                T val = getter.apply(layer);
                if (val != null) {
                    result = val;
                }
            }
        }
        return result;
    }
}
