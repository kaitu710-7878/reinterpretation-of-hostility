package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.HostilityAPI;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.ClassFilter;

/**
 * KubeJS 1.20.1 plugin for Reinterpretation of Hostility.
 * Loaded automatically by KubeJS via {@code kubejs.plugins.txt} when KubeJS is installed.
 */
public class RoHostilityKubeJSPlugin extends KubeJSPlugin {

    @Override
    public void registerEvents() {
        RoHostilityKubeJSEvents.GROUP.register();
    }

    @Override
    public void registerClasses(ScriptType type, ClassFilter filter) {
        filter.allow("com.reinterpretation.hostility.api");
        filter.allow("com.reinterpretation.hostility.compat.kubejs");
    }

    @Override
    public void registerBindings(BindingsEvent event) {
        event.add("HostilityAPI", HostilityAPI.class);
    }

    @Override
    public void initStartup() {
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_STARTUP);
        RoHostilityKubeJSEvents.REGISTER_TRAITS.post(ScriptType.STARTUP, new RegisterTraitsEventJS());
    }

    @Override
    public void afterInit() {
        RoHostilityKubeJSEvents.MODIFY_TRAITS.post(ScriptType.STARTUP,
                new ModifyTraitsEventJS(TraitDefinition.LayerSource.KUBEJS_STARTUP));
    }

    @Override
    public void onServerReload() {
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_SERVER);
        RoHostilityKubeJSEvents.MODIFY_TRAITS.post(ScriptType.SERVER,
                new ModifyTraitsEventJS(TraitDefinition.LayerSource.KUBEJS_SERVER));
    }
}
