package com.reinterpretation.hostility.compat.kubejs;

import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.rhino.util.HideFromJS;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * KubeJS event for modifying, overriding behavior of, creating, or removing hostility traits.
 * Supported in both startup_scripts and server_scripts (reloaded on /reload and /kubejs reload).
 */
public class ModifyTraitsEventJS extends EventJS {

    private sealed interface PendingAction {
        record Create(TraitBuilderJS builder) implements PendingAction {
        }

        record Modify(TraitBuilderJS builder) implements PendingAction {
        }

        record Disable(String id) implements PendingAction {
        }
    }

    private final TraitDefinition.LayerSource layerSource;
    private final ScriptType scriptType;
    private final List<PendingAction> actions = new ArrayList<>();
    private final Set<String> pendingCreatedIds = new HashSet<>();

    public ModifyTraitsEventJS(TraitDefinition.LayerSource layerSource) {
        this.layerSource = layerSource;
        this.scriptType = layerSource == TraitDefinition.LayerSource.KUBEJS_STARTUP
                ? ScriptType.STARTUP
                : ScriptType.SERVER;
    }

    @Info("Creates a new hostility trait in the current KubeJS layer.")
    public TraitBuilderJS create(String id) {
        String normalized = TraitRegistry.normalizeId(id);
        if (normalized.isEmpty()) {
            scriptType.console.warn("RoHostilityEvents.modifyTraits: Trait ID cannot be empty");
            return new TraitBuilderJS("invalid", scriptType);
        }
        TraitBuilderJS builder = new TraitBuilderJS(normalized, scriptType);
        pendingCreatedIds.add(normalized);
        actions.add(new PendingAction.Create(builder));
        return builder;
    }

    @Info("Creates and configures a new hostility trait in the current KubeJS layer.")
    public TraitBuilderJS create(String id, Consumer<TraitBuilderJS> consumer) {
        String normalized = TraitRegistry.normalizeId(id);
        if (normalized.isEmpty()) {
            scriptType.console.warn("RoHostilityEvents.modifyTraits: Trait ID cannot be empty");
            return new TraitBuilderJS("invalid", scriptType);
        }
        TraitBuilderJS builder = new TraitBuilderJS(normalized, scriptType);
        pendingCreatedIds.add(normalized);
        actions.add(new PendingAction.Create(builder));
        if (consumer != null) {
            consumer.accept(builder);
        }
        return builder;
    }

    @Info("Returns a fluent builder to modify an existing trait.")
    public TraitBuilderJS modify(String id) {
        String resolvedId = resolveExistingOrPendingId(id);
        if (resolvedId == null) {
            scriptType.console.warn("RoHostilityEvents.modifyTraits: Unknown trait '" + id + "'");
            return new TraitBuilderJS(TraitRegistry.normalizeId(id), scriptType);
        }
        TraitBuilderJS builder = new TraitBuilderJS(resolvedId, scriptType);
        actions.add(new PendingAction.Modify(builder));
        return builder;
    }

    @Info("Modifies an existing trait using a configuration callback.")
    public boolean modify(String id, Consumer<TraitBuilderJS> consumer) {
        String resolvedId = resolveExistingOrPendingId(id);
        if (resolvedId == null) {
            scriptType.console.warn("RoHostilityEvents.modifyTraits: Unknown trait '" + id + "'");
            return false;
        }
        TraitBuilderJS builder = new TraitBuilderJS(resolvedId, scriptType);
        actions.add(new PendingAction.Modify(builder));
        if (consumer != null) {
            consumer.accept(builder);
        }
        return true;
    }

    @Info("Removes (disables) an existing trait.")
    public boolean remove(String id) {
        return disable(id);
    }

    @Info("Disables an existing trait.")
    public boolean disable(String id) {
        String resolvedId = resolveExistingOrPendingId(id);
        if (resolvedId == null) {
            scriptType.console.warn("RoHostilityEvents.modifyTraits: Unknown trait '" + id + "'");
            return false;
        }
        actions.add(new PendingAction.Disable(resolvedId));
        return true;
    }

    private String resolveExistingOrPendingId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        TraitDefinition existing = TraitRegistry.get(rawId);
        if (existing != null) {
            return existing.getId();
        }
        String normalized = TraitRegistry.normalizeId(rawId);
        if (!normalized.isEmpty() && pendingCreatedIds.contains(normalized)) {
            return normalized;
        }
        return null;
    }

    @HideFromJS
    public void applyPending() {
        for (PendingAction action : actions) {
            if (action instanceof PendingAction.Create createAction) {
                TraitRegistry.register(createAction.builder().getDelegate().buildDefinition(layerSource));
            } else if (action instanceof PendingAction.Modify modifyAction) {
                TraitDefinition def = TraitRegistry.get(modifyAction.builder().getDelegate().getId());
                if (def != null) {
                    modifyAction.builder().getDelegate().applyToLayer(def, layerSource);
                }
            } else if (action instanceof PendingAction.Disable disableAction) {
                TraitDefinition def = TraitRegistry.get(disableAction.id());
                if (def != null) {
                    def.getOrCreateLayer(layerSource).enabled = false;
                }
            }
        }
        actions.clear();
        pendingCreatedIds.clear();
    }

    @Override
    protected void afterPosted(EventResult result) {
        applyPending();
    }
}
