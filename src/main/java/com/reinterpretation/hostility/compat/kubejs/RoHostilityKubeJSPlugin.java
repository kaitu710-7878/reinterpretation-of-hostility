package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.HostilityAPI;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.datapack.TraitDatapackManager;
import com.reinterpretation.hostility.network.SyncTraitDefinitionsS2CPacket;
import com.reinterpretation.hostility.trait.BuiltinTraitBehaviors;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.event.EventExit;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.ClassFilter;
import dev.latvian.mods.rhino.WrappedException;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * KubeJS 1.20.1 plugin for Reinterpretation of Hostility.
 * Loaded automatically by KubeJS via {@code kubejs.plugins.txt} when KubeJS is installed.
 */
public class RoHostilityKubeJSPlugin extends KubeJSPlugin {

    @Override
    public void init() {
        BuiltinTraitBehaviors.registerAll();
        TraitDatapackManager.registerPostReloadHook(RoHostilityKubeJSPlugin::applyServerTraits);
    }

    @Override
    public void registerEvents() {
        RoHostilityKubeJSEvents.GROUP.register();
    }

    @Override
    public void registerClasses(ScriptType type, ClassFilter filter) {
        filter.allow("com.reinterpretation.hostility.api");
        filter.allow("com.reinterpretation.hostility.compat.kubejs");
        filter.allow("com.reinterpretation.hostility.capability");
    }

    @Override
    public void registerBindings(BindingsEvent event) {
        event.add("HostilityAPI", HostilityAPI.class);

        // Support in-game '/kubejs reload server_scripts' and '/kubejs reload startup_scripts'
        if (!event.manager.firstLoad) {
            ScriptType type = event.getType();
            if (type == ScriptType.SERVER) {
                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                if (server != null) {
                    server.execute(() -> {
                        applyServerTraits();
                        SyncTraitDefinitionsS2CPacket.sendToAll();
                    });
                }
            } else if (type == ScriptType.STARTUP) {
                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                if (server != null) {
                    server.execute(() -> {
                        applyStartupTraits();
                        TraitDatapackManager.reapplyCached();
                        SyncTraitDefinitionsS2CPacket.sendToAll();
                    });
                }
            }
        }
    }

    @Override
    public void afterInit() {
        // Runs during FMLLoadCompleteEvent after all Forge registries (Attributes, MobEffects)
        // and addon mod events (RegisterTraitsEvent, ModifyTraitsEvent) have finished.
        applyStartupTraits();
    }

    @Override
    public void onServerReload() {
        // ServerScriptManager.wrapResourceManager runs before SimpleJsonResourceReloadListeners;
        // clear the previous KUBEJS_SERVER layer here, and applyServerTraits() will run immediately
        // after TraitDatapackManager finishes loading datapack traits.
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_SERVER);
    }

    public static synchronized void applyStartupTraits() {
        BuiltinTraitBehaviors.registerAll();
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_STARTUP);

        RegisterTraitsEventJS registerEvent = new RegisterTraitsEventJS();
        postExclusive(RoHostilityKubeJSEvents.REGISTER_TRAITS, ScriptType.STARTUP, registerEvent);
        registerEvent.applyPending();

        ModifyTraitsEventJS modifyEvent = new ModifyTraitsEventJS(TraitDefinition.LayerSource.KUBEJS_STARTUP);
        postExclusive(RoHostilityKubeJSEvents.MODIFY_TRAITS, ScriptType.STARTUP, modifyEvent);
        modifyEvent.applyPending();
    }

    public static synchronized void applyServerTraits() {
        BuiltinTraitBehaviors.registerAll();
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_SERVER);

        ModifyTraitsEventJS modifyEvent = new ModifyTraitsEventJS(TraitDefinition.LayerSource.KUBEJS_SERVER);
        postExclusive(RoHostilityKubeJSEvents.MODIFY_TRAITS, ScriptType.SERVER, modifyEvent);
        modifyEvent.applyPending();
    }

    /**
     * Dispatches an event exclusively to listeners registered under the given {@link ScriptType}.
     * Avoids {@link EventHandler#post(dev.latvian.mods.kubejs.script.ScriptTypeHolder, EventJS)}
     * re-invoking {@code STARTUP} listeners when posting {@code SERVER} events.
     */
    private static void postExclusive(EventHandler handler, ScriptType scriptType, EventJS event) {
        handler.forEachListener(scriptType, container -> {
            try {
                container.handler.onEvent(event);
            } catch (EventExit exit) {
                if (exit.result.value() instanceof Throwable err) {
                    scriptType.console.error("Error in '" + handler + "' (" + container + ")", err);
                }
            } catch (Throwable ex) {
                Throwable cause = ex;
                while (cause instanceof WrappedException wrapped) {
                    cause = wrapped.getWrappedException();
                }
                if (cause instanceof EventExit exit) {
                    if (exit.result.value() instanceof Throwable err) {
                        scriptType.console.error("Error in '" + handler + "' (" + container + ")", err);
                    }
                    return;
                }
                scriptType.console.error("Error in '" + handler + "' (" + container + ")", cause);
            }
        });
    }
}
