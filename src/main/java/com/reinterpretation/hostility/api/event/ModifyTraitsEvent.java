package com.reinterpretation.hostility.api.event;

import com.reinterpretation.hostility.ReinterpretationOfHostility;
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
 * Fired across all mods' Mod Event Buses immediately after {@link RegisterTraitsEvent}
 * so addon mods can modify, override behavior of, or disable/remove existing traits without using Mixins.
 */
public class ModifyTraitsEvent extends Event implements IModBusEvent {

    public boolean modify(ResourceLocation id, Consumer<TraitBuilder> configurer) {
        Objects.requireNonNull(id, "id");
        return modify(id.toString(), configurer);
    }

    public boolean modify(String id, Consumer<TraitBuilder> configurer) {
        Objects.requireNonNull(configurer, "configurer");
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            ReinterpretationOfHostility.LOGGER.warn("ModifyTraitsEvent: Unknown trait '{}'", id);
            return false;
        }
        TraitBuilder builder = new TraitBuilder(def.getId());
        configurer.accept(builder);
        builder.applyToLayer(def, TraitDefinition.LayerSource.ADDON);
        return true;
    }

    public boolean remove(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return disable(id.toString());
    }

    public boolean remove(String id) {
        return disable(id);
    }

    public boolean disable(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return disable(id.toString());
    }

    public boolean disable(String id) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            ReinterpretationOfHostility.LOGGER.warn("ModifyTraitsEvent: Cannot disable unknown trait '{}'", id);
            return false;
        }
        def.getOrCreateLayer(TraitDefinition.LayerSource.ADDON).enabled = false;
        return true;
    }

    public boolean contains(ResourceLocation id) {
        return id != null && TraitRegistry.contains(id.toString());
    }

    public boolean contains(String id) {
        return TraitRegistry.contains(id);
    }

    @Nullable
    public TraitDefinition getTrait(ResourceLocation id) {
        return id != null ? TraitRegistry.get(id.toString()) : null;
    }

    @Nullable
    public TraitDefinition getTrait(String id) {
        return TraitRegistry.get(id);
    }
}
