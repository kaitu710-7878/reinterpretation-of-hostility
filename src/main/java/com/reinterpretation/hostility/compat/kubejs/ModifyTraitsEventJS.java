package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.event.EventResult;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * KubeJS event for modifying, overriding behavior of, creating, or removing hostility traits.
 * Supported in both startup_scripts and server_scripts (reloaded on /reload).
 */
public class ModifyTraitsEventJS extends EventJS {

    private final TraitDefinition.LayerSource layerSource;
    private final List<TraitBuilderJS> pendingCreates = new ArrayList<>();
    private final List<TraitBuilderJS> pendingModifies = new ArrayList<>();

    public ModifyTraitsEventJS(TraitDefinition.LayerSource layerSource) {
        this.layerSource = layerSource;
    }

    public TraitBuilderJS create(String id) {
        TraitBuilderJS builder = new TraitBuilderJS(TraitRegistry.normalizeId(id));
        pendingCreates.add(builder);
        return builder;
    }

    public TraitBuilderJS create(String id, Consumer<TraitBuilderJS> consumer) {
        TraitBuilderJS builder = create(id);
        consumer.accept(builder);
        return builder;
    }

    @Nullable
    public TraitBuilderJS modify(String id) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            ReinterpretationOfHostility.LOGGER.warn("RoHostilityEvents.modifyTraits: Unknown trait '{}'", id);
            return null;
        }
        TraitBuilderJS builder = new TraitBuilderJS(def.getId());
        pendingModifies.add(builder);
        return builder;
    }

    public boolean modify(String id, Consumer<TraitBuilderJS> consumer) {
        TraitBuilderJS builder = modify(id);
        if (builder == null) {
            return false;
        }
        consumer.accept(builder);
        return true;
    }

    public boolean remove(String id) {
        return disable(id);
    }

    public boolean disable(String id) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            ReinterpretationOfHostility.LOGGER.warn("RoHostilityEvents.modifyTraits: Unknown trait '{}'", id);
            return false;
        }
        def.getOrCreateLayer(layerSource).enabled = false;
        return true;
    }

    @Override
    protected void afterPosted(EventResult result) {
        for (TraitBuilderJS builder : pendingCreates) {
            TraitRegistry.register(builder.getDelegate().buildDefinition(layerSource));
        }
        for (TraitBuilderJS builder : pendingModifies) {
            TraitDefinition def = TraitRegistry.get(builder.getDelegate().getId());
            if (def != null) {
                builder.getDelegate().applyToLayer(def, layerSource);
            }
        }
        pendingCreates.clear();
        pendingModifies.clear();
    }
}
