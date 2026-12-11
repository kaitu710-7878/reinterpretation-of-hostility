package com.reinterpretation.hostility.datapack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loads datapack trait definitions and overrides from:
 * {@code data/<namespace>/rohostility/traits/<path>.json}
 */
@Mod.EventBusSubscriber(modid = ReinterpretationOfHostility.MODID)
public class TraitDatapackManager extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final String FOLDER = "rohostility/traits";

    public TraitDatapackManager() {
        super(GSON, FOLDER);
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new TraitDatapackManager());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager, ProfilerFiller profiler) {
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.DATAPACK);

        int loadedCount = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            ResourceLocation fileId = entry.getKey();
            if (!entry.getValue().isJsonObject()) {
                ReinterpretationOfHostility.LOGGER.warn("Ignoring non-object trait datapack JSON: {}", fileId);
                continue;
            }
            try {
                applyTraitJson(fileId, entry.getValue().getAsJsonObject());
                loadedCount++;
            } catch (Exception ex) {
                ReinterpretationOfHostility.LOGGER.error("Failed to parse trait datapack JSON {}: {}", fileId, ex.getMessage());
            }
        }
        if (loadedCount > 0) {
            ReinterpretationOfHostility.LOGGER.info("Loaded {} trait definition(s) from datapacks.", loadedCount);
        }
    }

    private void applyTraitJson(ResourceLocation fileId, JsonObject json) {
        String rawTarget = json.has("target")
                ? GsonHelper.getAsString(json, "target")
                : (ReinterpretationOfHostility.MODID.equals(fileId.getNamespace())
                        ? fileId.getPath()
                        : fileId.toString());
        String id = TraitRegistry.normalizeId(rawTarget);

        TraitDefinition existing = TraitRegistry.get(id);
        TraitBuilder builder = new TraitBuilder(id);

        if (GsonHelper.getAsBoolean(json, "remove", false)) {
            builder.disable();
        } else if (json.has("enabled")) {
            builder.enabled(GsonHelper.getAsBoolean(json, "enabled"));
        }

        if (json.has("cost")) {
            builder.cost(GsonHelper.getAsInt(json, "cost"));
        }
        if (json.has("weight")) {
            builder.weight(GsonHelper.getAsInt(json, "weight"));
        }
        if (json.has("color")) {
            builder.color(parseColor(json.get("color")));
        }
        if (json.has("display_name")) {
            builder.displayName(GsonHelper.getAsString(json, "display_name"));
        }
        if (json.has("description")) {
            builder.description(GsonHelper.getAsString(json, "description"));
        }
        if (GsonHelper.getAsBoolean(json, "replace_behavior", false)) {
            builder.replaceBehavior(true);
        }

        if (json.has("attributes") && json.get("attributes").isJsonArray()) {
            parseAttributes(builder, json.getAsJsonArray("attributes"));
        }
        if (json.has("on_tick") && json.get("on_tick").isJsonObject()) {
            parseOnTick(builder, json.getAsJsonObject("on_tick"));
        }
        if (json.has("on_hit") && json.get("on_hit").isJsonObject()) {
            parseOnHit(builder, json.getAsJsonObject("on_hit"));
        }
        if (json.has("on_hurt") && json.get("on_hurt").isJsonObject()) {
            parseOnHurt(builder, json.getAsJsonObject("on_hurt"));
        }
        if (json.has("on_death") && json.get("on_death").isJsonObject()) {
            parseOnDeath(builder, json.getAsJsonObject("on_death"));
        }

        if (existing == null) {
            if (!GsonHelper.getAsBoolean(json, "remove", false)) {
                TraitRegistry.register(builder.buildDefinition(TraitDefinition.LayerSource.DATAPACK));
            }
        } else {
            builder.applyToLayer(existing, TraitDefinition.LayerSource.DATAPACK);
        }
    }

    private static int parseColor(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsInt() & 0xFFFFFF;
        }
        String raw = element.getAsString().trim();
        if (raw.startsWith("#")) {
            raw = raw.substring(1);
        } else if (raw.startsWith("0x") || raw.startsWith("0X")) {
            raw = raw.substring(2);
        }
        return Integer.parseInt(raw, 16) & 0xFFFFFF;
    }

    private static void parseAttributes(TraitBuilder builder, JsonArray array) {
        for (JsonElement el : array) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            ResourceLocation attrRl = ResourceLocation.tryParse(GsonHelper.getAsString(obj, "attribute"));
            if (attrRl == null) {
                continue;
            }
            Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(attrRl);
            if (attr == null) {
                continue;
            }
            double amount = GsonHelper.getAsDouble(obj, "amount", 0.0);
            String opStr = GsonHelper.getAsString(obj, "operation", "addition").toLowerCase();
            AttributeModifier.Operation op = switch (opStr) {
                case "multiply_base" -> AttributeModifier.Operation.MULTIPLY_BASE;
                case "multiply_total" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
                default -> AttributeModifier.Operation.ADDITION;
            };
            builder.addAttribute(attr, amount, op);
        }
    }

    private record EffectSpec(MobEffect effect, int duration, int amplifier) {
        void applyTo(LivingEntity target) {
            target.addEffect(new MobEffectInstance(effect, duration, amplifier));
        }
    }

    private static List<EffectSpec> parseEffects(@Nullable JsonArray array) {
        List<EffectSpec> list = new ArrayList<>();
        if (array == null) {
            return list;
        }
        for (JsonElement el : array) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            ResourceLocation rl = ResourceLocation.tryParse(GsonHelper.getAsString(obj, "effect"));
            if (rl == null) {
                continue;
            }
            MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(rl);
            if (effect == null) {
                continue;
            }
            int duration = GsonHelper.getAsInt(obj, "duration", 100);
            int amplifier = GsonHelper.getAsInt(obj, "amplifier", 0);
            list.add(new EffectSpec(effect, duration, amplifier));
        }
        return list;
    }

    private static void parseOnTick(TraitBuilder builder, JsonObject obj) {
        int interval = Math.max(1, GsonHelper.getAsInt(obj, "interval", 20));
        float healPercent = GsonHelper.getAsFloat(obj, "heal_percent", 0.0f);
        float healFlat = GsonHelper.getAsFloat(obj, "heal_flat", 0.0f);
        List<EffectSpec> selfEffects = parseEffects(obj.has("self_effects") ? obj.getAsJsonArray("self_effects") : null);

        builder.onTick(ctx -> {
            if (ctx.getGameTime() % interval != 0L) {
                return;
            }
            if (healPercent > 0.0f) {
                ctx.healPercent(healPercent);
            }
            if (healFlat > 0.0f) {
                ctx.heal(healFlat);
            }
            for (EffectSpec spec : selfEffects) {
                spec.applyTo(ctx.getEntity());
            }
        });
    }

    private static void parseOnHit(TraitBuilder builder, JsonObject obj) {
        float chance = GsonHelper.getAsFloat(obj, "chance", 1.0f);
        int igniteSeconds = GsonHelper.getAsInt(obj, "ignite_seconds", 0);
        float lifestealPercent = GsonHelper.getAsFloat(obj, "lifesteal_percent", 0.0f);
        float bonusDamage = GsonHelper.getAsFloat(obj, "bonus_damage", 0.0f);
        List<EffectSpec> targetEffects = parseEffects(obj.has("target_effects") ? obj.getAsJsonArray("target_effects") : null);
        List<EffectSpec> selfEffects = parseEffects(obj.has("self_effects") ? obj.getAsJsonArray("self_effects") : null);

        if (bonusDamage != 0.0f) {
            builder.onOutgoingHurt(ctx -> {
                if (chance >= 1.0f || ctx.getRandom().nextFloat() < chance) {
                    ctx.addAmount(bonusDamage);
                }
            });
        }

        builder.onDealDamage(ctx -> {
            if (chance < 1.0f && ctx.getRandom().nextFloat() >= chance) {
                return;
            }
            if (igniteSeconds > 0) {
                ctx.igniteTarget(igniteSeconds);
            }
            if (lifestealPercent > 0.0f) {
                ctx.healSelfPercent(lifestealPercent);
            }
            for (EffectSpec spec : targetEffects) {
                spec.applyTo(ctx.getTarget());
            }
            for (EffectSpec spec : selfEffects) {
                spec.applyTo(ctx.getAttacker());
            }
        });
    }

    private static void parseOnHurt(TraitBuilder builder, JsonObject obj) {
        float chance = GsonHelper.getAsFloat(obj, "chance", 1.0f);
        float dmgMult = GsonHelper.getAsFloat(obj, "damage_multiplier", 1.0f);
        boolean cancelProjectile = GsonHelper.getAsBoolean(obj, "cancel_projectile", false);
        float reflectDamage = GsonHelper.getAsFloat(obj, "reflect_damage", 0.0f);
        List<EffectSpec> selfEffects = parseEffects(obj.has("self_effects") ? obj.getAsJsonArray("self_effects") : null);
        List<EffectSpec> attackerEffects = parseEffects(obj.has("attacker_effects") ? obj.getAsJsonArray("attacker_effects") : null);

        if (cancelProjectile) {
            builder.onAttacked(ctx -> {
                if (ctx.isProjectile() && (chance >= 1.0f || ctx.getRandom().nextFloat() < chance)) {
                    ctx.cancel();
                }
            });
        }

        builder.onIncomingHurt(ctx -> {
            if (chance < 1.0f && ctx.getRandom().nextFloat() >= chance) {
                return;
            }
            if (dmgMult != 1.0f) {
                ctx.multiplyAmount(dmgMult);
            }
            if (reflectDamage > 0.0f && ctx.getAttacker() != null && ctx.getAttacker() != ctx.getTarget()) {
                ctx.getAttacker().hurt(ctx.getTarget().damageSources().mobAttack(ctx.getTarget()), reflectDamage);
            }
            for (EffectSpec spec : selfEffects) {
                spec.applyTo(ctx.getTarget());
            }
            if (ctx.getAttacker() != null) {
                for (EffectSpec spec : attackerEffects) {
                    spec.applyTo(ctx.getAttacker());
                }
            }
        });
    }

    private static void parseOnDeath(TraitBuilder builder, JsonObject obj) {
        float reviveHealthPercent = GsonHelper.getAsFloat(obj, "revive_health_percent", 0.0f);
        if (reviveHealthPercent > 0.0f) {
            builder.onDeath(ctx -> {
                MobTraitCapability cap = ctx.getCapability();
                if (cap != null && !cap.reviveUsed) {
                    cap.reviveUsed = true;
                    ctx.cancel();
                    ctx.healPercent(reviveHealthPercent);
                }
            });
        }
    }
}
