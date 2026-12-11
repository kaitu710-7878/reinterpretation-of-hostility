package com.reinterpretation.hostility.api.event;

import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Fired across all mods' Mod Event Buses during {@code FMLCommonSetupEvent} so addon mods
 * can register custom hostility traits without using Mixins.
 */
public class RegisterTraitsEvent extends Event implements IModBusEvent {

    public TraitDefinition register(ResourceLocation id, Consumer<TraitBuilder> configurer) {
        Objects.requireNonNull(id, "id");
        return register(id.toString(), configurer);
    }

    public TraitDefinition register(String id, Consumer<TraitBuilder> configurer) {
        Objects.requireNonNull(configurer, "configurer");
        String normalized = TraitRegistry.normalizeId(id);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Trait ID cannot be null or empty");
        }
        TraitBuilder builder = new TraitBuilder(normalized);
        configurer.accept(builder);
        TraitDefinition built = builder.buildDefinition(TraitDefinition.LayerSource.ADDON);
        TraitRegistry.register(built);
        TraitDefinition registered = TraitRegistry.get(normalized);
        return registered != null ? registered : built;
    }

    public void register(TraitDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        TraitRegistry.register(definition);
    }

    public boolean contains(String id) {
        return TraitRegistry.contains(id);
    }

    @Nullable
    public TraitDefinition getTrait(String id) {
        return TraitRegistry.get(id);
    }
}
