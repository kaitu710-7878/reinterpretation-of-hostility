package com.reinterpretation.hostility.datapack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.api.trait.TraitBuilder;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.effect.ModEffects;
import com.reinterpretation.hostility.event.HostilityEventHandler;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Loads datapack trait definitions and overrides from:
 * {@code data/<namespace>/rohostility/traits/<path>.json}
 */
@Mod.EventBusSubscriber(modid = ReinterpretationOfHostility.MODID)
public class TraitDatapackManager extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final String FOLDER = "rohostility/traits";
    private static final List<Runnable> POST_RELOAD_HOOKS = new CopyOnWriteArrayList<>();
    private static final Map<ResourceLocation, JsonObject> CACHED_JSONS = new LinkedHashMap<>();

    private static final Comparator<Map.Entry<ResourceLocation, JsonObject>> ENTRY_COMPARATOR =
            Comparator.comparing((Map.Entry<ResourceLocation, JsonObject> e) -> e.getKey().getNamespace())
                    .thenComparing(e -> e.getKey().getPath());

    private record HitRollState(int attackerId, int targetId, long gameTime, boolean passed) {
    }

    public TraitDatapackManager() {
        super(GSON, FOLDER);
    }

    public static void registerPostReloadHook(Runnable hook) {
        if (hook != null) {
            POST_RELOAD_HOOKS.add(hook);
        }
    }

    public static synchronized void clearCache() {
        CACHED_JSONS.clear();
    }

    public static void reapplyCached() {
        synchronized (TraitDatapackManager.class) {
            TraitRegistry.clearLayer(TraitDefinition.LayerSource.DATAPACK);
            TraitDatapackManager manager = new TraitDatapackManager();
            manager.loadSortedEntries(CACHED_JSONS);
        }
        runPostReloadHooks();
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new TraitDatapackManager());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager, ProfilerFiller profiler) {
        synchronized (TraitDatapackManager.class) {
            CACHED_JSONS.clear();
            TraitRegistry.clearLayer(TraitDefinition.LayerSource.DATAPACK);

            List<Map.Entry<ResourceLocation, JsonObject>> validObjects = new ArrayList<>();
            for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
                ResourceLocation fileId = entry.getKey();
                if (entry.getValue() == null || !entry.getValue().isJsonObject()) {
                    ReinterpretationOfHostility.LOGGER.warn("Ignoring non-object trait datapack JSON: {}", fileId);
                    continue;
                }
                validObjects.add(Map.entry(fileId, entry.getValue().getAsJsonObject()));
            }
            validObjects.sort(ENTRY_COMPARATOR);
            for (Map.Entry<ResourceLocation, JsonObject> entry : validObjects) {
                CACHED_JSONS.put(entry.getKey(), entry.getValue().deepCopy());
            }

            int loadedCount = loadSortedEntries(CACHED_JSONS);
            if (loadedCount > 0) {
                ReinterpretationOfHostility.LOGGER.info("Loaded {} trait definition(s) from datapacks.", loadedCount);
            }
        }

        runPostReloadHooks();
    }

    private static void runPostReloadHooks() {
        for (Runnable hook : POST_RELOAD_HOOKS) {
            try {
                hook.run();
            } catch (Exception ex) {
                ReinterpretationOfHostility.LOGGER.error("Error running post-datapack trait reload hook", ex);
            }
        }
    }

    /**
     * Applies datapack JSONs in two deterministic passes:
     * Pass 1: Primary file definitions (without explicit "target") so new datapack traits are registered first.
     * Pass 2: Explicit "target" overrides/removals so cross-datapack modifications always find Pass 1 traits.
     */
    private int loadSortedEntries(Map<ResourceLocation, JsonObject> entries) {
        List<Map.Entry<ResourceLocation, JsonObject>> primaryEntries = new ArrayList<>();
        List<Map.Entry<ResourceLocation, JsonObject>> targetedOverrides = new ArrayList<>();

        for (Map.Entry<ResourceLocation, JsonObject> entry : entries.entrySet()) {
            if (hasNonNull(entry.getValue(), "target")) {
                targetedOverrides.add(entry);
            } else {
                primaryEntries.add(entry);
            }
        }
        primaryEntries.sort(ENTRY_COMPARATOR);
        targetedOverrides.sort(ENTRY_COMPARATOR);

        int loadedCount = 0;
        for (Map.Entry<ResourceLocation, JsonObject> entry : primaryEntries) {
            if (tryApplyEntry(entry.getKey(), entry.getValue())) {
                loadedCount++;
            }
        }
        for (Map.Entry<ResourceLocation, JsonObject> entry : targetedOverrides) {
            if (tryApplyEntry(entry.getKey(), entry.getValue())) {
                loadedCount++;
            }
        }
        return loadedCount;
    }

    private boolean tryApplyEntry(ResourceLocation fileId, JsonObject json) {
        try {
            applyTraitJson(fileId, json);
            return true;
        } catch (Exception ex) {
            ReinterpretationOfHostility.LOGGER.error("Failed to parse trait datapack JSON {}: {}", fileId, ex.getMessage());
            return false;
        }
    }

    private void applyTraitJson(ResourceLocation fileId, JsonObject json) {
        String rawTarget = hasNonNull(json, "target")
                ? GsonHelper.getAsString(json, "target")
                : fileId.toString();
        boolean hasExplicitTarget = hasNonNull(json, "target");
        String id = TraitRegistry.normalizeId(rawTarget);
        if (id.isEmpty()) {
            throw new JsonParseException("Trait target ID cannot be empty");
        }

        TraitDefinition existing = TraitRegistry.get(id);
        TraitBuilder builder = new TraitBuilder(id);
        boolean isRemove = hasNonNull(json, "remove") && GsonHelper.getAsBoolean(json, "remove", false);

        if (isRemove) {
            builder.disable();
        } else if (hasNonNull(json, "enabled")) {
            builder.enabled(GsonHelper.getAsBoolean(json, "enabled"));
        }

        if (hasNonNull(json, "cost")) {
            builder.cost(Math.max(1, GsonHelper.getAsInt(json, "cost")));
        }
        if (hasNonNull(json, "weight")) {
            builder.weight(Math.max(1, GsonHelper.getAsInt(json, "weight")));
        }
        if (hasNonNull(json, "color")) {
            builder.color(parseColor(json.get("color")));
        }
        if (hasNonNull(json, "display_name")) {
            builder.displayName(parseTextValue(json.get("display_name")));
        }
        if (hasNonNull(json, "description")) {
            builder.description(parseTextValue(json.get("description")));
        }
        if (hasNonNull(json, "replace_behavior") && GsonHelper.getAsBoolean(json, "replace_behavior", false)) {
            builder.replaceBehavior(true);
        }

        JsonObject conditionsObj = getJsonObjectOrNull(json, "conditions");
        if (conditionsObj != null) {
            parseConditions(fileId, builder, conditionsObj);
        }

        JsonArray attributesArr = getJsonArrayOrNull(json, "attributes");
        if (attributesArr != null) {
            parseAttributes(fileId, builder, attributesArr);
        }

        JsonObject onTickObj = getJsonObjectOrNull(json, "on_tick");
        if (onTickObj != null) {
            parseOnTick(fileId, builder, onTickObj);
        }

        JsonObject onHitObj = getJsonObjectOrNull(json, "on_hit");
        if (onHitObj != null) {
            parseOnHit(fileId, builder, onHitObj);
        }

        JsonObject onHurtObj = getJsonObjectOrNull(json, "on_hurt");
        if (onHurtObj != null) {
            parseOnHurt(fileId, builder, onHurtObj);
        }

        JsonObject onDeathObj = getJsonObjectOrNull(json, "on_death");
        if (onDeathObj != null) {
            parseOnDeath(fileId, builder, onDeathObj);
        }

        JsonObject onEffectObj = getJsonObjectOrNull(json, "on_effect");
        if (onEffectObj != null) {
            parseOnEffect(fileId, builder, onEffectObj);
        }

        if (existing == null) {
            if (isRemove) {
                ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: cannot remove unknown target trait '{}'", fileId, rawTarget);
            } else if (hasExplicitTarget) {
                ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: cannot modify unknown target trait '{}'", fileId, rawTarget);
            } else {
                TraitRegistry.register(builder.buildDefinition(TraitDefinition.LayerSource.DATAPACK));
            }
        } else {
            builder.applyToLayer(existing, TraitDefinition.LayerSource.DATAPACK);
        }
    }

    private static boolean hasNonNull(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull();
    }

    @Nullable
    private static JsonObject getJsonObjectOrNull(JsonObject obj, String key) {
        return hasNonNull(obj, key) && obj.get(key).isJsonObject() ? obj.getAsJsonObject(key) : null;
    }

    @Nullable
    private static JsonArray getJsonArrayOrNull(JsonObject obj, String key) {
        return hasNonNull(obj, key) && obj.get(key).isJsonArray() ? obj.getAsJsonArray(key) : null;
    }

    private static String parseTextValue(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        if (element.isJsonObject() || element.isJsonArray()) {
            if (Component.Serializer.fromJson(element) == null) {
                throw new JsonParseException("Invalid text component JSON: " + element);
            }
            return element.toString();
        }
        throw new JsonParseException("Expected string or text component JSON, got: " + element);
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
        return (int) (Long.parseLong(raw, 16) & 0xFFFFFFL);
    }

    private record EntityFilter(Set<EntityType<?>> directTypes, List<TagKey<EntityType<?>>> tags) {
        boolean isEmpty() {
            return directTypes.isEmpty() && tags.isEmpty();
        }

        boolean matches(LivingEntity entity) {
            EntityType<?> type = entity.getType();
            if (directTypes.contains(type)) {
                return true;
            }
            for (TagKey<EntityType<?>> tag : tags) {
                if (type.is(tag)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static EntityFilter parseEntityFilter(ResourceLocation fileId, @Nullable JsonArray array) {
        Set<EntityType<?>> direct = new HashSet<>();
        List<TagKey<EntityType<?>>> tags = new ArrayList<>();
        if (array == null) {
            return new EntityFilter(direct, tags);
        }
        for (JsonElement el : array) {
            if (!el.isJsonPrimitive()) {
                continue;
            }
            String raw = el.getAsString().trim();
            if (raw.isEmpty()) {
                continue;
            }
            if (raw.startsWith("#")) {
                ResourceLocation tagRl = ResourceLocation.tryParse(raw.substring(1));
                if (tagRl != null) {
                    tags.add(TagKey.create(Registries.ENTITY_TYPE, tagRl));
                } else {
                    ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: invalid entity tag '{}'", fileId, raw);
                }
            } else {
                ResourceLocation typeRl = ResourceLocation.tryParse(raw);
                if (typeRl != null && ForgeRegistries.ENTITY_TYPES.containsKey(typeRl)) {
                    EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(typeRl);
                    if (type != null) {
                        direct.add(type);
                    }
                } else {
                    ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: unknown entity type '{}'", fileId, raw);
                }
            }
        }
        return new EntityFilter(direct, tags);
    }

    private static void parseConditions(ResourceLocation fileId, TraitBuilder builder, JsonObject obj) {
        Integer minLevel = hasNonNull(obj, "min_level") ? GsonHelper.getAsInt(obj, "min_level") : null;
        Integer maxLevel = hasNonNull(obj, "max_level") ? GsonHelper.getAsInt(obj, "max_level") : null;
        EntityFilter includeFilter = parseEntityFilter(fileId, getJsonArrayOrNull(obj, "entity_types"));
        EntityFilter excludeFilter = parseEntityFilter(fileId, getJsonArrayOrNull(obj, "excluded_entity_types"));

        if (minLevel == null && maxLevel == null && includeFilter.isEmpty() && excludeFilter.isEmpty()) {
            return;
        }

        builder.canApplyTo((entity, level) -> {
            if (minLevel != null && level < minLevel) {
                return false;
            }
            if (maxLevel != null && level > maxLevel) {
                return false;
            }
            if (!includeFilter.isEmpty() && !includeFilter.matches(entity)) {
                return false;
            }
            if (!excludeFilter.isEmpty() && excludeFilter.matches(entity)) {
                return false;
            }
            return true;
        });
    }

    private static void parseAttributes(ResourceLocation fileId, TraitBuilder builder, JsonArray array) {
        for (JsonElement el : array) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            if (!hasNonNull(obj, "attribute")) {
                ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: attribute entry missing 'attribute' field", fileId);
                continue;
            }
            String rawAttr = GsonHelper.getAsString(obj, "attribute").trim();
            ResourceLocation attrRl = ResourceLocation.tryParse(rawAttr);
            if (attrRl == null || !ForgeRegistries.ATTRIBUTES.containsKey(attrRl)) {
                ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: unknown attribute '{}'", fileId, rawAttr);
                continue;
            }
            Attribute attr = ForgeRegistries.ATTRIBUTES.getValue(attrRl);
            if (attr == null) {
                continue;
            }
            double amount = hasNonNull(obj, "amount") ? GsonHelper.getAsDouble(obj, "amount") : 0.0;
            String opStr = hasNonNull(obj, "operation")
                    ? GsonHelper.getAsString(obj, "operation").trim().toLowerCase(Locale.ROOT)
                    : "addition";
            AttributeModifier.Operation op = switch (opStr) {
                case "addition", "add", "0" -> AttributeModifier.Operation.ADDITION;
                case "multiply_base", "multiply", "1" -> AttributeModifier.Operation.MULTIPLY_BASE;
                case "multiply_total", "total", "2" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
                default -> {
                    ReinterpretationOfHostility.LOGGER.warn(
                            "Trait datapack {}: unknown attribute operation '{}', defaulting to 'addition'", fileId, opStr);
                    yield AttributeModifier.Operation.ADDITION;
                }
            };
            builder.addAttribute(attr, amount, op);
        }
    }

    private record EffectSpec(MobEffect effect, int duration, int amplifier) {
        void applyTo(LivingEntity target) {
            if (target.isAlive()) {
                target.addEffect(new MobEffectInstance(effect, duration, amplifier));
            }
        }
    }

    private static List<EffectSpec> parseEffects(ResourceLocation fileId, @Nullable JsonArray array) {
        List<EffectSpec> list = new ArrayList<>();
        if (array == null) {
            return list;
        }
        for (JsonElement el : array) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            if (!hasNonNull(obj, "effect")) {
                ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: effect entry missing 'effect' field", fileId);
                continue;
            }
            String rawEff = GsonHelper.getAsString(obj, "effect").trim();
            ResourceLocation rl = ResourceLocation.tryParse(rawEff);
            if (rl == null || !ForgeRegistries.MOB_EFFECTS.containsKey(rl)) {
                ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: unknown mob effect '{}'", fileId, rawEff);
                continue;
            }
            MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(rl);
            if (effect == null) {
                continue;
            }
            int duration = Math.max(1, hasNonNull(obj, "duration") ? GsonHelper.getAsInt(obj, "duration") : 100);
            int amplifier = Math.max(0, hasNonNull(obj, "amplifier") ? GsonHelper.getAsInt(obj, "amplifier") : 0);
            list.add(new EffectSpec(effect, duration, amplifier));
        }
        return list;
    }

    private static void parseOnTick(ResourceLocation fileId, TraitBuilder builder, JsonObject obj) {
        int interval = Math.max(1, hasNonNull(obj, "interval") ? GsonHelper.getAsInt(obj, "interval") : 20);
        float chance = Mth.clamp(hasNonNull(obj, "chance") ? GsonHelper.getAsFloat(obj, "chance") : 1.0f, 0.0f, 1.0f);
        float healPercent = hasNonNull(obj, "heal_percent") ? GsonHelper.getAsFloat(obj, "heal_percent") : 0.0f;
        float healFlat = hasNonNull(obj, "heal_flat") ? GsonHelper.getAsFloat(obj, "heal_flat") : 0.0f;
        List<EffectSpec> selfEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "self_effects"));

        if (healPercent <= 0.0f && healFlat <= 0.0f && selfEffects.isEmpty()) {
            return;
        }

        builder.onTick(ctx -> {
            if (ctx.getGameTime() % interval != 0L) {
                return;
            }
            if (chance < 1.0f && ctx.getRandom().nextFloat() >= chance) {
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

    private static void parseOnHit(ResourceLocation fileId, TraitBuilder builder, JsonObject obj) {
        float chance = Mth.clamp(hasNonNull(obj, "chance") ? GsonHelper.getAsFloat(obj, "chance") : 1.0f, 0.0f, 1.0f);
        int igniteSeconds = Math.max(0, hasNonNull(obj, "ignite_seconds") ? GsonHelper.getAsInt(obj, "ignite_seconds") : 0);
        float lifestealPercent = hasNonNull(obj, "lifesteal_percent") ? GsonHelper.getAsFloat(obj, "lifesteal_percent") : 0.0f;
        float healFlat = hasNonNull(obj, "heal_flat") ? GsonHelper.getAsFloat(obj, "heal_flat") : 0.0f;
        float bonusDamage = hasNonNull(obj, "bonus_damage") ? GsonHelper.getAsFloat(obj, "bonus_damage") : 0.0f;
        float dmgMult = hasNonNull(obj, "damage_multiplier") ? GsonHelper.getAsFloat(obj, "damage_multiplier") : 1.0f;
        float armorPierce = Mth.clamp(hasNonNull(obj, "armor_pierce") ? GsonHelper.getAsFloat(obj, "armor_pierce") : 0.0f, 0.0f, 1.0f);
        float protectionPierce = Mth.clamp(hasNonNull(obj, "protection_pierce") ? GsonHelper.getAsFloat(obj, "protection_pierce") : 0.0f, 0.0f, 1.0f);
        List<EffectSpec> targetEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "target_effects"));
        List<EffectSpec> selfEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "self_effects"));

        boolean hasOutgoing = bonusDamage != 0.0f || dmgMult != 1.0f || armorPierce > 0.0f || protectionPierce > 0.0f;
        boolean hasHitEffects = igniteSeconds > 0 || lifestealPercent > 0.0f || healFlat > 0.0f
                || !targetEffects.isEmpty() || !selfEffects.isEmpty();

        ThreadLocal<HitRollState> sharedRoll = (hasOutgoing && hasHitEffects) ? new ThreadLocal<>() : null;

        if (hasOutgoing) {
            builder.onOutgoingHurt(ctx -> {
                boolean passed = chance >= 1.0f || (chance > 0.0f && ctx.getRandom().nextFloat() < chance);
                if (sharedRoll != null && ctx.getAttacker() != null) {
                    sharedRoll.set(new HitRollState(
                            ctx.getAttacker().getId(), ctx.getTarget().getId(), ctx.getGameTime(), passed));
                }
                if (!passed) {
                    return;
                }
                if (dmgMult != 1.0f) {
                    ctx.multiplyAmount(dmgMult);
                }
                if (bonusDamage != 0.0f) {
                    ctx.addAmount(bonusDamage);
                }
                if (armorPierce > 0.0f) {
                    ctx.addArmorPierceRatio(armorPierce);
                }
                if (protectionPierce > 0.0f) {
                    ctx.addProtectionPierceRatio(protectionPierce);
                }
            });
        }

        if (hasHitEffects) {
            builder.onDealDamage(ctx -> {
                boolean passed;
                HitRollState prev = sharedRoll != null ? sharedRoll.get() : null;
                if (prev != null) {
                    sharedRoll.remove();
                    if (prev.attackerId() == ctx.getAttacker().getId()
                            && prev.targetId() == ctx.getTarget().getId()
                            && prev.gameTime() == ctx.getGameTime()) {
                        passed = prev.passed();
                    } else {
                        passed = chance >= 1.0f || (chance > 0.0f && ctx.getRandom().nextFloat() < chance);
                    }
                } else {
                    passed = chance >= 1.0f || (chance > 0.0f && ctx.getRandom().nextFloat() < chance);
                }

                if (!passed) {
                    return;
                }
                if (igniteSeconds > 0) {
                    ctx.igniteTarget(igniteSeconds);
                }
                if (lifestealPercent > 0.0f) {
                    ctx.healSelfPercent(lifestealPercent);
                }
                if (healFlat > 0.0f) {
                    ctx.healSelf(healFlat);
                }
                for (EffectSpec spec : targetEffects) {
                    spec.applyTo(ctx.getTarget());
                }
                for (EffectSpec spec : selfEffects) {
                    spec.applyTo(ctx.getAttacker());
                }
            });
        }
    }

    private static boolean matchesDamageFilter(TraitDamageContext ctx, boolean onlyProjectile, boolean onlyMagic, boolean onlyMelee) {
        if (onlyProjectile && !ctx.isProjectile()) {
            return false;
        }
        if (onlyMagic && !ctx.isMagic()) {
            return false;
        }
        if (onlyMelee && !ctx.isMeleePhysical()) {
            return false;
        }
        return true;
    }

    private static void parseOnHurt(ResourceLocation fileId, TraitBuilder builder, JsonObject obj) {
        float chance = Mth.clamp(hasNonNull(obj, "chance") ? GsonHelper.getAsFloat(obj, "chance") : 1.0f, 0.0f, 1.0f);
        boolean onlyProjectile = hasNonNull(obj, "only_projectile") && GsonHelper.getAsBoolean(obj, "only_projectile", false);
        boolean onlyMagic = hasNonNull(obj, "only_magic") && GsonHelper.getAsBoolean(obj, "only_magic", false);
        boolean onlyMelee = hasNonNull(obj, "only_melee") && GsonHelper.getAsBoolean(obj, "only_melee", false);
        float dmgMult = hasNonNull(obj, "damage_multiplier") ? GsonHelper.getAsFloat(obj, "damage_multiplier") : 1.0f;
        boolean cancelProjectile = hasNonNull(obj, "cancel_projectile") && GsonHelper.getAsBoolean(obj, "cancel_projectile", false);
        boolean cancelDamage = hasNonNull(obj, "cancel_damage") && GsonHelper.getAsBoolean(obj, "cancel_damage", false);
        float reflectDamage = hasNonNull(obj, "reflect_damage") ? GsonHelper.getAsFloat(obj, "reflect_damage") : 0.0f;
        List<EffectSpec> selfEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "self_effects"));
        List<EffectSpec> attackerEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "attacker_effects"));

        if (cancelProjectile) {
            builder.onAttacked(ctx -> {
                if (!ctx.isBypassesInvulnerability()
                        && ctx.isProjectile()
                        && matchesDamageFilter(ctx, onlyProjectile, onlyMagic, onlyMelee)
                        && (chance >= 1.0f || (chance > 0.0f && ctx.getRandom().nextFloat() < chance))) {
                    ctx.cancel();
                }
            });
        }

        boolean hasIncomingActions = cancelDamage || dmgMult != 1.0f || reflectDamage > 0.0f
                || !selfEffects.isEmpty() || !attackerEffects.isEmpty();
        if (!hasIncomingActions) {
            return;
        }

        builder.onIncomingHurt(ctx -> {
            if (!matchesDamageFilter(ctx, onlyProjectile, onlyMagic, onlyMelee)) {
                return;
            }
            if (chance < 1.0f && (chance <= 0.0f || ctx.getRandom().nextFloat() >= chance)) {
                return;
            }
            if (cancelDamage && !ctx.isBypassesInvulnerability()) {
                ctx.cancel();
                return;
            }
            if (dmgMult != 1.0f && (dmgMult > 1.0f || !ctx.isBypassesInvulnerability())) {
                ctx.multiplyAmount(dmgMult);
            }
            if (reflectDamage > 0.0f
                    && ctx.getAttacker() != null
                    && ctx.getAttacker() != ctx.getTarget()
                    && ctx.getAttacker().isAlive()) {
                HostilityEventHandler.executeCounterattack(
                        ctx.getTarget(), ctx.getAttacker(), ctx.getTargetCapability(), reflectDamage, ctx.getGameTime());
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

    private static void parseOnDeath(ResourceLocation fileId, TraitBuilder builder, JsonObject obj) {
        float chance = Mth.clamp(hasNonNull(obj, "chance") ? GsonHelper.getAsFloat(obj, "chance") : 1.0f, 0.0f, 1.0f);
        float reviveHealthPercent = hasNonNull(obj, "revive_health_percent") ? GsonHelper.getAsFloat(obj, "revive_health_percent") : 0.0f;
        List<EffectSpec> selfEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "self_effects"));
        List<EffectSpec> attackerEffects = parseEffects(fileId, getJsonArrayOrNull(obj, "attacker_effects"));

        if (reviveHealthPercent <= 0.0f && selfEffects.isEmpty() && attackerEffects.isEmpty()) {
            return;
        }

        builder.onDeath(ctx -> {
            if (chance < 1.0f && (chance <= 0.0f || ctx.getRandom().nextFloat() >= chance)) {
                return;
            }
            LivingEntity killer = ctx.getSource().getEntity() instanceof LivingEntity living ? living : null;
            if (reviveHealthPercent > 0.0f) {
                MobTraitCapability cap = ctx.getCapability();
                if (cap != null
                        && !cap.reviveUsed
                        && !ctx.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                        && !ctx.getEntity().hasEffect(ModEffects.REVIVE_PREVENTION.get())) {
                    cap.reviveUsed = true;
                    ctx.cancel();
                    ctx.healPercent(reviveHealthPercent);
                    for (EffectSpec spec : selfEffects) {
                        spec.applyTo(ctx.getEntity());
                    }
                    if (killer != null) {
                        for (EffectSpec spec : attackerEffects) {
                            spec.applyTo(killer);
                        }
                    }
                }
            } else if (killer != null) {
                for (EffectSpec spec : attackerEffects) {
                    spec.applyTo(killer);
                }
            }
        });
    }

    private static void parseOnEffect(ResourceLocation fileId, TraitBuilder builder, JsonObject obj) {
        boolean denyBeneficial = hasNonNull(obj, "deny_beneficial") && GsonHelper.getAsBoolean(obj, "deny_beneficial", false);
        boolean denyHarmful = hasNonNull(obj, "deny_harmful") && GsonHelper.getAsBoolean(obj, "deny_harmful", false);
        int maxHarmfulDuration = hasNonNull(obj, "max_harmful_duration") ? GsonHelper.getAsInt(obj, "max_harmful_duration") : 0;

        Set<MobEffect> immuneEffects = new HashSet<>();
        JsonArray immuneArr = getJsonArrayOrNull(obj, "immune_effects");
        if (immuneArr != null) {
            for (JsonElement el : immuneArr) {
                if (!el.isJsonPrimitive()) {
                    continue;
                }
                String rawEff = el.getAsString().trim();
                ResourceLocation rl = ResourceLocation.tryParse(rawEff);
                if (rl == null || !ForgeRegistries.MOB_EFFECTS.containsKey(rl)) {
                    ReinterpretationOfHostility.LOGGER.warn("Trait datapack {}: unknown immune mob effect '{}'", fileId, rawEff);
                    continue;
                }
                MobEffect eff = ForgeRegistries.MOB_EFFECTS.getValue(rl);
                if (eff != null) {
                    immuneEffects.add(eff);
                }
            }
        }

        if (!denyBeneficial && !denyHarmful && maxHarmfulDuration <= 0 && immuneEffects.isEmpty()) {
            return;
        }

        builder.onEffectApplicable(ctx -> {
            MobEffect incoming = ctx.getEffectInstance().getEffect();
            if (immuneEffects.contains(incoming)) {
                ctx.deny();
                return;
            }
            if (denyBeneficial && ctx.isBeneficial()) {
                ctx.deny();
                return;
            }
            if (denyHarmful && ctx.isHarmful()) {
                ctx.deny();
                return;
            }
            if (maxHarmfulDuration > 0 && ctx.isHarmful() && ctx.getDuration() > maxHarmfulDuration) {
                ctx.replaceEffect(maxHarmfulDuration, ctx.getAmplifier());
            }
        });
    }
}
