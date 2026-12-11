package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.event.StartupEventJS;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.rhino.util.HideFromJS;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * KubeJS startup event for registering custom hostility traits.
 */
public class RegisterTraitsEventJS extends StartupEventJS {

    private final List<TraitBuilderJS> pending = new ArrayList<>();

    @Info("Creates and registers a new hostility trait with the given ID.")
    public TraitBuilderJS create(String id) {
        String normalized = TraitRegistry.normalizeId(id);
        if (normalized.isEmpty()) {
            ScriptType.STARTUP.console.warn("RoHostilityEvents.registerTraits: Trait ID cannot be empty");
            return new TraitBuilderJS("invalid", ScriptType.STARTUP);
        }
        TraitBuilderJS builder = new TraitBuilderJS(normalized, ScriptType.STARTUP);
        pending.add(builder);
        return builder;
    }

    @Info("Creates and configures a new hostility trait with the given ID.")
    public TraitBuilderJS create(String id, Consumer<TraitBuilderJS> consumer) {
        String normalized = TraitRegistry.normalizeId(id);
        if (normalized.isEmpty()) {
            ScriptType.STARTUP.console.warn("RoHostilityEvents.registerTraits: Trait ID cannot be empty");
            return new TraitBuilderJS("invalid", ScriptType.STARTUP);
        }
        TraitBuilderJS builder = new TraitBuilderJS(normalized, ScriptType.STARTUP);
        pending.add(builder);
        if (consumer != null) {
            consumer.accept(builder);
        }
        return builder;
    }

    @HideFromJS
    public void applyPending() {
        for (TraitBuilderJS builder : pending) {
            TraitRegistry.register(builder.getDelegate().buildDefinition(TraitDefinition.LayerSource.KUBEJS_STARTUP));
        }
        pending.clear();
    }

    @Override
    protected void afterPosted(EventResult result) {
        applyPending();
    }
}
