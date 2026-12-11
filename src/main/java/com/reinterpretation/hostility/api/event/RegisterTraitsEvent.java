package com.reinterpretation.hostility.api.event;

import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

import java.util.function.Consumer;

/**
 * Fired on the Mod Event Bus during common setup so addon mods can register custom hostility traits
 * without using Mixins.
 */
public class RegisterTraitsEvent extends Event implements IModBusEvent {

    public TraitBuilder register(String id, Consumer<TraitBuilder> configurer) {
        TraitBuilder builder = new TraitBuilder(TraitRegistry.normalizeId(id));
        configurer.accept(builder);
        TraitRegistry.register(builder.buildDefinition(TraitDefinition.LayerSource.ADDON));
        return builder;
    }

    public void register(TraitDefinition definition) {
        TraitRegistry.register(definition);
    }
}
