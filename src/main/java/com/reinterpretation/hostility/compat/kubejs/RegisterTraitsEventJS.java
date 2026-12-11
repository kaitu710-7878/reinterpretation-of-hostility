package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.event.StartupEventJS;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * KubeJS startup event for registering custom hostility traits.
 */
public class RegisterTraitsEventJS extends StartupEventJS {

    private final List<TraitBuilderJS> pending = new ArrayList<>();

    public TraitBuilderJS create(String id) {
        TraitBuilderJS builder = new TraitBuilderJS(TraitRegistry.normalizeId(id));
        pending.add(builder);
        return builder;
    }

    public TraitBuilderJS create(String id, Consumer<TraitBuilderJS> consumer) {
        TraitBuilderJS builder = create(id);
        consumer.accept(builder);
        return builder;
    }

    @Override
    protected void afterPosted(EventResult result) {
        for (TraitBuilderJS builder : pending) {
            TraitRegistry.register(builder.getDelegate().buildDefinition(TraitDefinition.LayerSource.KUBEJS_STARTUP));
        }
        pending.clear();
    }
}
