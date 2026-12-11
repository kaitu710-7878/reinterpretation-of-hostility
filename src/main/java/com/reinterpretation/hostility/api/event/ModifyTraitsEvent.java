package com.reinterpretation.hostility.api.event;

import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

import java.util.function.Consumer;

/**
 * Fired on the Mod Event Bus after RegisterTraitsEvent so addon mods can modify,
 * override behavior of, or disable/remove existing traits without using Mixins.
 */
public class ModifyTraitsEvent extends Event implements IModBusEvent {

    public boolean modify(String id, Consumer<TraitBuilder> configurer) {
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

    public boolean remove(String id) {
        return disable(id);
    }

    public boolean disable(String id) {
        TraitDefinition def = TraitRegistry.get(id);
        if (def == null) {
            return false;
        }
        def.getOrCreateLayer(TraitDefinition.LayerSource.ADDON).enabled = false;
        return true;
    }
}
