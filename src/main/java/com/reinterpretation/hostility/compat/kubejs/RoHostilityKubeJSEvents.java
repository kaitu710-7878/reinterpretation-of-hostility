package com.reinterpretation.hostility.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.script.ScriptTypePredicate;

/**
 * KubeJS EventGroup for Reinterpretation of Hostility.
 * Usage in startup_scripts / server_scripts:
 * <pre>
 * RoHostilityEvents.registerTraits(event => { ... })
 * RoHostilityEvents.modifyTraits(event => { ... })
 * </pre>
 */
public interface RoHostilityKubeJSEvents {

    EventGroup GROUP = EventGroup.of("RoHostilityEvents");

    EventHandler REGISTER_TRAITS = GROUP.startup("registerTraits", () -> RegisterTraitsEventJS.class);
    EventHandler MODIFY_TRAITS = GROUP.add("modifyTraits", ScriptTypePredicate.STARTUP_OR_SERVER, () -> ModifyTraitsEventJS.class);
}
