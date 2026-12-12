# Reinterpretation of Hostility — Customization & Extension API

**[English](#english) | [日本語](#日本語)**

---

<a id="english"></a>
## English

Reinterpretation of Hostility (`rohostility`) provides three non-invasive APIs to **add new traits**, **modify or replace existing trait behaviors**, **adjust trait parameters (cost, weight, color, display name, description)**, and **remove/disable traits**:

1. **KubeJS API** (`RoHostilityEvents`) — Minecraft 1.20.1 (`KubeJS 2001.x`)
2. **Datapack API** (`data/<namespace>/rohostility/traits/<path>.json`)
3. **Addon Mod Java API** (`RegisterTraitsEvent`, `ModifyTraitsEvent`, `HostilityAPI` — no Mixins required)

### Table of Contents (English)
- [Core Concepts & Override Precedence](#en-core)
- [Builder & Hook Reference (KubeJS & Java API)](#en-builder-ref)
- [Context Objects Reference](#en-context-ref)
- [1. KubeJS API (`KubeJS 1.20.1`) & Examples](#en-kubejs)
- [2. Datapack API (`rohostility/traits/*.json`) & Examples](#en-datapack)
- [3. Addon Mod Java API & Examples](#en-java)
- [4. `HostilityAPI` Runtime Reference](#en-hostility-api)

---

<a id="en-core"></a>
### Core Concepts & Override Precedence

#### Override Layer Precedence (lowest → highest)
`Built-in / Config` → `Addon Mod` → `KubeJS (startup_scripts)` → `Datapack` → `KubeJS (server_scripts)`

- **Additive vs. Replacing**: By default, modifying a trait in a higher layer **appends** new hooks/attributes on top of lower layers while overriding only the metadata fields you explicitly set (`cost`, `weight`, `color`, etc.). Call `.replaceBehavior()` (or set `"replace_behavior": true` in JSON) to discard all behaviors and attributes from lower layers before applying yours.
- **Trait ID Normalization**: Built-in traits accept both short IDs (`"regeneration"`) and namespaced IDs (`"rohostility:regeneration"`). Custom traits should always use a namespace (e.g., `"kubejs:frostbite"`, `"mypack:glacial_shell"`, `"myaddon:blood_frenzy"`).
- **Hot-Reloading & Client Sync**: `KubeJS (server_scripts)` and `Datapack` layers are cleared and reapplied on `/reload` (and `/kubejs reload server_scripts`), automatically syncing trait metadata to connected clients.

---

<a id="en-builder-ref"></a>
### Builder & Hook Reference (KubeJS & Java API)

Every method on `TraitBuilder` (Java) and `TraitBuilderJS` (KubeJS) returns the builder itself for fluent chaining.

#### A. Metadata & Pool Parameters

| Method | Signature / Accepted Values | Meaning & Behavior |
| :--- | :--- | :--- |
| `.cost(...)` | `int` (min `1`) | Sets the level-budget cost required for a mob to roll this trait during spawn scaling. Higher cost means the trait appears only on higher-level mobs and consumes more budget. |
| `.weight(...)` | `int` (min `1`) | Sets the random selection weight in the trait pool. Higher weight increases the probability of being chosen when affordable. |
| `.color(...)` | Java: `int` (`0xRRGGBB`)<br>KubeJS: `int`, `'#RRGGBB'`, `'0xRRGGBB'`, named color (`'aqua'`), or `Color` | Sets the RGB display color used in the Hostility info screen, Jade HUD, and mob trait tooltips. |
| `.enabled(...)` | `boolean` | Enables (`true`) or disables (`false`) the trait. Disabled traits are excluded from mob trait rolling and their hooks will not run. |
| `.disable()` | *(no args)* | Shorthand for `.enabled(false)`. Disables the trait in the current layer without deleting lower-layer definitions. |
| `.remove()` | *(no args)* | Alias for `.disable()`. Removes the trait from active rolling and execution. |
| `.displayName(...)` | Java: `String`<br>KubeJS: `String` or `Component` | Overrides the displayed trait name. If omitted, localization key `trait.<namespace>.<id>` (or `trait.rohostility.<id>` for built-in traits) is used. |
| `.description(...)` | Java: `String`<br>KubeJS: `String` or `Component` | Overrides the trait description shown in the UI. If omitted, localization key `trait.<namespace>.<id>.desc` is used. |

#### B. Behavior Control, Attributes & Roll Conditions

| Method | Signature / Accepted Values | Meaning & Behavior |
| :--- | :--- | :--- |
| `.replaceBehavior()` | *(no args)* or `boolean` | When `true`, clears all attributes, `canApplyTo` filters, and lifecycle/combat hooks inherited from lower-precedence layers before applying hooks from this builder. Without it, new hooks/attributes are **appended** to existing ones. |
| `.behavior(...)` | Java only: `TraitBehavior` | Attaches a full `TraitBehavior` implementation object directly. Useful for stateful or complex traits in addon mods. Multiple calls compose sequentially. |
| `.addAttribute(...)` | Java: `(Attribute, double[, Operation])` or `(Attribute, UUID, String name, double, Operation)`<br>KubeJS: `(attrId, double[, 'addition' \| 'multiply_base' \| 'multiply_total'])` | Applies a permanent `AttributeModifier` when the trait is applied to a mob (on spawn or via command/API), and removes it when the trait is removed. Operations: `'addition'` (`0`), `'multiply_base'` (`1`), `'multiply_total'` (`2`). If `max_health` increases on spawn, `HostilityScaler` automatically scales current health proportionally. |
| `.canApplyTo(...)` | `(entity, level) => boolean` | Filters whether this trait can be rolled onto a spawning mob at the given hostility `level`. Returning `false` skips the trait during trait rolling. Calling multiple times combines predicates with logical AND (`.and(...)`). |

#### C. Lifecycle & Combat Hooks

| Hook Method | Context Type | When It Fires & Typical Use Cases |
| :--- | :--- | :--- |
| `.onApply(ctx => ...)` | `TraitContext` | Fires once when the trait is granted to a mob (initial spawn, `/rohostility`, or `HostilityAPI.addTrait`). Use for one-time initialization, healing to full after HP boost, or summoning helpers. |
| `.onRemove(ctx => ...)` | `TraitContext` | Fires when the trait is removed via command or `HostilityAPI.removeTrait` / `clearMobTraits`. Use to clean up custom tags, temporary state, or summoned entities. |
| `.onTick(ctx => ...)` | `TraitContext` | Fires every server tick (`20 ticks = 1s`) while the mob is alive. Gate periodic actions with `ctx.gameTime % 20 == 0` (or `ctx.getGameTime() % 20L == 0L` in Java) to control interval and performance. |
| `.onAttacked(ctx => ...)` | `TraitDamageContext` | Fires during `LivingAttackEvent` **before** hurt/invulnerability/armor calculations when a mob with this trait is attacked. Supports `ctx.cancel()` to completely nullify attacks (e.g., projectile immunity). |
| `.onIncomingHurt(ctx => ...)` | `TraitDamageContext` | Fires during `LivingHurtEvent` when a mob with this trait **takes** damage. Use to scale incoming damage (`multiplyAmount`, `setAmount`), trigger counterattacks, or apply effects to the attacker. |
| `.onOutgoingHurt(ctx => ...)` | `TraitDamageContext` | Fires during `LivingHurtEvent` when a mob with this trait **deals** damage. Use to add flat/percentage bonus damage or apply armor/protection piercing (`addArmorPierceRatio`, `addProtectionPierceRatio`). |
| `.onDealDamage(ctx => ...)` | `TraitHitContext` | Fires after a mob with this trait lands an attack (including counterattack triggers). Ideal for on-hit chance status effects, lifesteal (`healSelfPercent`), and igniting targets (`igniteTarget`). |
| `.onDeath(ctx => ...)` | `TraitDeathContext` | Fires during `LivingDeathEvent` at `HIGHEST` priority when a mob with this trait is about to die. Call `ctx.cancel()` + `ctx.healPercent(...)` / `ctx.setHealth(...)` for revival mechanics, or trigger death explosions/effects. |
| `.onEffectApplicable(ctx => ...)` | `TraitEffectContext` | Fires during `MobEffectEvent.Applicable` when any potion effect is about to be applied to the mob. Use `ctx.deny()` for immunity or `ctx.replaceEffect(ticks, amp)` to cap duration/downgrade amplifier. |

---

<a id="en-context-ref"></a>
### Context Objects Reference

*(In KubeJS, Java bean getters like `getEntity()` can also be accessed as properties like `ctx.entity`.)*

#### `TraitContext` (`onApply`, `onRemove`, `onTick`)
- `getEntity()` / `ctx.entity`: `LivingEntity` — The mob carrying this trait.
- `getLevel()` / `ctx.level`: `int` — The mob's hostility level.
- `getCapability()` / `ctx.capability`: `MobTraitCapability` (nullable) — Internal capability storing trait state.
- `getGameTime()` / `ctx.gameTime`: `long` — Current world game time in ticks.
- `getRandom()` / `ctx.random`: `RandomSource` — Entity's RNG source.
- `hasTrait(traitId)`: `boolean` — Checks whether the mob also has another specified trait.
- `getHealth()` / `ctx.health`, `getMaxHealth()` / `ctx.maxHealth`: `float` — Current / max HP.
- `heal(amount)`: `void` — Heals the mob by a flat HP amount if alive.
- `healPercent(percent)`: `void` — Heals the mob by `maxHealth * percent` (e.g., `0.05` = 5%).
- `addEffect(effectId, durationTicks[, amplifier])`: `void` — Applies a `MobEffect` (e.g., `'minecraft:speed'`) to the mob (`amplifier` defaults to `0`, meaning level I).

#### `TraitDamageContext` (`onAttacked`, `onIncomingHurt`, `onOutgoingHurt`)
- `getTarget()` / `ctx.target`: `LivingEntity` — The entity receiving damage.
- `getAttacker()` / `ctx.attacker`: `LivingEntity` (nullable) — The attacking `LivingEntity` (`source.getEntity()`), or `null` for environmental damage (fall, fire, void, etc.).
- `getTargetLevel()` / `ctx.targetLevel`, `getAttackerLevel()` / `ctx.attackerLevel`: `int` — Hostility levels of target/attacker.
- `hasTargetTrait(traitId)` / `hasAttackerTrait(traitId)`: `boolean` — Checks if target or attacker has a trait.
- `getSource()` / `ctx.source`: `DamageSource` — The Minecraft `DamageSource`.
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `getAmount()` / `ctx.amount`: `float` — Current damage amount.
- `setAmount(float)`, `multiplyAmount(float)`, `addAmount(float)` — Modifies damage (clamped at `>= 0`).
- `isCanceled()` / `ctx.canceled`, `cancel()` — Cancels the attack/hurt event completely.
- `getArmorPierceRatio()` / `addArmorPierceRatio(float)` — Ratio (`0.0`–`1.0`) of damage converted to armor-piercing damage (use in `onOutgoingHurt`).
- `getProtectionPierceRatio()` / `addProtectionPierceRatio(float)` — Ratio (`0.0`–`1.0`) of damage converted to protection/enchantment-piercing damage (use in `onOutgoingHurt`).
- `getPierceRatio()` / `addPierceRatio(float)` — Total pierce ratio / alias for `addArmorPierceRatio`.
- `isProjectile()` / `ctx.projectile`: `boolean` — True if `DamageTypeTags.IS_PROJECTILE`.
- `isBypassesInvulnerability()` / `ctx.bypassesInvulnerability`: `boolean` — True for `/kill`, void, etc.
- `isMagic()` / `ctx.magic`: `boolean` — True for magic/indirect magic/witch-resistant/forge `is_magic` damage (excludes mod's own pierce types).
- `isMeleePhysical()` / `ctx.meleePhysical`: `boolean` — True for direct living-entity melee hits.
- `addTargetEffect(effectId, ticks[, amp])` / `addAttackerEffect(effectId, ticks[, amp])` — Applies status effect to target or attacker.

#### `TraitHitContext` (`onDealDamage`)
- `getAttacker()` / `ctx.attacker`, `getTarget()` / `ctx.target`: `LivingEntity`
- `getAttackerLevel()` / `ctx.attackerLevel`: `int`
- `getAttackerTraits()` / `ctx.attackerTraits`: `Set<String>`
- `hasAttackerTrait(traitId)`: `boolean`
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `addTargetEffect(effectId, ticks[, amp])` / `addSelfEffect(effectId, ticks[, amp])`
- `healSelf(float amount)` / `healSelfPercent(float percent)` — Heals the attacking mob.
- `igniteTarget(int seconds)` — Sets the hit target on fire for `seconds`.

#### `TraitDeathContext` (`onDeath`)
- `getEntity()` / `ctx.entity`: `LivingEntity` — The dying mob.
- `getLevel()` / `ctx.level`, `getCapability()` / `ctx.capability`
- `getSource()` / `ctx.source`: `DamageSource`
- `isBypassesInvulnerability()` / `ctx.bypassesInvulnerability`: `boolean` — True for `/kill`, void, etc.
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `hasTrait(traitId)`: `boolean`
- `isCanceled()` / `ctx.canceled`, `cancel()` — Prevents death (e.g., for revival).
- `setHealth(float health)` / `healPercent(float percent)` — Restores health when cancelling death (`healPercent` clamps to at least `1.0f` HP).

#### `TraitEffectContext` (`onEffectApplicable`)
- `getEntity()` / `ctx.entity`: `LivingEntity`
- `getLevel()` / `ctx.level`, `getCapability()` / `ctx.capability`
- `getEffectInstance()` / `ctx.effectInstance`: `MobEffectInstance`
- `getEffectId()` / `ctx.effectId`: `String` — Registry ID such as `'minecraft:poison'`.
- `getDuration()` / `ctx.duration`, `getAmplifier()` / `ctx.amplifier`: `int`
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `hasTrait(traitId)`: `boolean`
- `isBeneficial()` / `ctx.beneficial`, `isHarmful()` / `ctx.harmful`: `boolean`
- `isDenied()` / `ctx.denied`, `deny()` — Rejects the incoming status effect.
- `getReplacement()` / `ctx.replacement`, `replaceEffect(int durationTicks, int amplifier)` — Denies the original effect and replaces it with a modified `MobEffectInstance` of the same effect type.

---

<a id="en-kubejs"></a>
### 1. KubeJS API (`KubeJS 1.20.1`) & Examples

#### Event Entry Points
- `RoHostilityEvents.registerTraits(event => ...)` — **`startup_scripts` only**.
  - `event.create(id)` / `event.create(id, trait => ...)` — Registers a new trait in `KUBEJS_STARTUP` layer.
- `RoHostilityEvents.modifyTraits(event => ...)` — **`startup_scripts` and `server_scripts`** (`server_scripts` supports `/reload` and `/kubejs reload server_scripts`).
  - `event.create(id[, consumer])` — Creates a trait directly in the current layer (useful for `/reload`-able custom traits in `server_scripts`).
  - `event.modify(id)` / `event.modify(id, trait => ...)` — Modifies parameters or appends/replaces behaviors on an existing trait.
  - `event.remove(id)` / `event.disable(id)` — Disables a trait.

#### Example 1: Registering New Custom Traits (`kubejs/startup_scripts/hostility_traits.js`)
```js
RoHostilityEvents.registerTraits(event => {
    // 1. Frostbite: armor boost + chance to slow on hit (level 60+ undead only)
    event.create('kubejs:frostbite')
        .cost(120)
        .weight(80)
        .color('#55FFFF')
        .displayName('Frostbite')
        .description('Gains +4 Armor and has a 50% chance on hit to inflict Slowness II.')
        .addAttribute('minecraft:generic.armor', 4.0, 'addition')
        .canApplyTo((entity, level) => level >= 60 && entity.isUndead())
        .onDealDamage(ctx => {
            if (ctx.random.nextFloat() < 0.5) {
                ctx.addTargetEffect('minecraft:slowness', 100, 1)
            }
        })

    // 2. Phantom Ward: immune to projectiles & caps harmful potion durations at 10s
    event.create('kubejs:phantom_ward')
        .cost(200)
        .weight(40)
        .color('#AA66FF')
        .displayName('Phantom Ward')
        .description('Nullifies projectile attacks and caps harmful effects at 10 seconds.')
        .onAttacked(ctx => {
            if (ctx.projectile && !ctx.bypassesInvulnerability) {
                ctx.cancel()
            }
        })
        .onEffectApplicable(ctx => {
            if (ctx.harmful && ctx.duration > 200) {
                ctx.replaceEffect(200, ctx.amplifier)
            }
        })
})
```

#### Example 2: Modifying, Replacing & Removing Traits (`kubejs/server_scripts/hostility_balance.js`)
```js
RoHostilityEvents.modifyTraits(event => {
    // Adjust cost/weight of a built-in trait
    event.modify('rohostility:regeneration', trait => {
        trait.cost(80)
        trait.weight(120)
    })

    // Completely replace 'ignite' behavior with stronger fire + bonus damage
    event.modify('ignite', trait => {
        trait.replaceBehavior()
        trait.cost(110)
        trait.onOutgoingHurt(ctx => {
            ctx.addAmount(2.0)
        })
        trait.onDealDamage(ctx => {
            ctx.igniteTarget(8)
        })
    })

    // Add a reloadable trait directly in server_scripts (One-time Phoenix Revival via persistentData)
    event.create('kubejs:phoenix_spark')
        .cost(260)
        .weight(25)
        .color('#FF6600')
        .displayName('Phoenix Spark')
        .description('Revives once at 50% HP and ignites nearby attackers.')
        .onDeath(ctx => {
            let nbt = ctx.entity.persistentData
            if (!nbt.getBoolean('kubejs_phoenix_used') && !ctx.bypassesInvulnerability) {
                nbt.putBoolean('kubejs_phoenix_used', true)
                ctx.cancel()
                ctx.healPercent(0.5)
                if (ctx.source.entity) {
                    ctx.source.entity.setSecondsOnFire(6)
                }
            }
        })

    // Remove (disable) an unwanted built-in trait
    event.remove('seal')
})
```

#### Example 3: Dynamic Mob & Danger Control with `HostilityAPI` (`kubejs/server_scripts/hostility_events.js`)
```js
// Boost danger when a player drinks a specific item or enters a custom challenge
ItemEvents.rightClicked('minecraft:nether_star', event => {
    if (!event.level.isClientSide()) {
        HostilityAPI.unlockHostility(event.player)
        HostilityAPI.addPlayerDanger(event.player, 50.0)
        event.player.tell(`Danger increased! Current: ${HostilityAPI.getPlayerDanger(event.player)}`)
    }
})

// Guarantee a specific trait on Withers
EntityEvents.spawned('minecraft:wither', event => {
    if (!event.level.isClientSide() && HostilityAPI.isHostileMob(event.entity)) {
        HostilityAPI.setMobLevel(event.entity, Math.max(HostilityAPI.getMobLevel(event.entity), 250))
        HostilityAPI.addTrait(event.entity, 'kubejs:phoenix_spark')
    }
})
```

---

<a id="en-datapack"></a>
### 2. Datapack API (`data/<namespace>/rohostility/traits/<path>.json`) & Examples

Datapack trait JSONs are loaded deterministically in two passes on `/reload`:
- **Pass 1**: Files without `"target"` (registers new traits using `<namespace>:<path>`).
- **Pass 2**: Files with `"target"` (modifies or removes existing/Pass-1 traits).

#### JSON Schema Reference

| Key | Type | Default / Meaning |
| :--- | :--- | :--- |
| `"target"` | `string` | Optional. Target trait ID to modify/remove (e.g., `"rohostility:regeneration"`). If omitted, ID is `<file_namespace>:<file_path>`. |
| `"remove"` | `boolean` | `false`. If `true`, disables the target trait. |
| `"enabled"` | `boolean` | Overrides enabled state (`true`/`false`). |
| `"cost"` | `int` | Level cost (clamped `>= 1`). |
| `"weight"` | `int` | Selection weight (clamped `>= 1`). |
| `"color"` | `int` or `string` | RGB color (`16733525`, `"#FF5555"`, or `"0xFF5555"`). |
| `"display_name"` | `string` or JSON Text Component | Display name (e.g., `"Glacial Shell"` or `{"translate": "trait.mypack.glacial_shell"}`). |
| `"description"` | `string` or JSON Text Component | Description text or translation component. |
| `"replace_behavior"` | `boolean` | `false`. When `true`, discards lower-layer hooks/attributes before applying this JSON's sections. |
| `"conditions"` | `object` | Roll filter:<br>• `"min_level"` (`int`), `"max_level"` (`int`)<br>• `"entity_types"` (`string[]`): allowed entity IDs or `#tags`<br>• `"excluded_entity_types"` (`string[]`): blocked entity IDs or `#tags` |
| `"attributes"` | `object[]` | Array of `{ "attribute": "ns:attr", "amount": double, "operation": "addition" \| "multiply_base" \| "multiply_total" }`. |
| `"on_tick"` | `object` | Periodic tick hook:<br>• `"interval"` (`int`, default `20`): tick modulo<br>• `"chance"` (`float`, default `1.0`): `0.0`–`1.0`<br>• `"heal_percent"` (`float`), `"heal_flat"` (`float`)<br>• `"self_effects"` (`Effect[]`) |
| `"on_hit"` | `object` | Outgoing attack & hit hook:<br>• `"chance"` (`float`, default `1.0`)<br>• `"bonus_damage"` (`float`), `"damage_multiplier"` (`float`, default `1.0`)<br>• `"armor_pierce"` (`float` `0..1`), `"protection_pierce"` (`float` `0..1`)<br>• `"ignite_seconds"` (`int`), `"lifesteal_percent"` (`float`), `"heal_flat"` (`float`)<br>• `"target_effects"` (`Effect[]`), `"self_effects"` (`Effect[]`) |
| `"on_hurt"` | `object` | Incoming damage hook:<br>• `"chance"` (`float`, default `1.0`)<br>• `"only_projectile"` (`bool`), `"only_magic"` (`bool`), `"only_melee"` (`bool`)<br>• `"cancel_projectile"` (`bool`), `"cancel_damage"` (`bool`)<br>• `"damage_multiplier"` (`float`, default `1.0`)<br>• `"reflect_damage"` (`float`, uses built-in counterattack cooldown/trigger)<br>• `"self_effects"` (`Effect[]`), `"attacker_effects"` (`Effect[]`) |
| `"on_death"` | `object` | Death hook:<br>• `"chance"` (`float`, default `1.0`)<br>• `"revive_health_percent"` (`float`, one-time per mob, respects Revive Prevention)<br>• `"self_effects"` (`Effect[]`), `"attacker_effects"` (`Effect[]`) |
| `"on_effect"` | `object` | Potion effect filter:<br>• `"deny_beneficial"` (`bool`), `"deny_harmful"` (`bool`)<br>• `"max_harmful_duration"` (`int` ticks; caps duration if `> 0`)<br>• `"immune_effects"` (`string[]`, e.g., `["minecraft:poison", "minecraft:wither"]`) |

Each `Effect` entry is: `{ "effect": "minecraft:slowness", "duration": 100, "amplifier": 0 }`.

#### Example 1: Rebalance & Replace a Built-in Trait (`data/mypack/rohostility/traits/override_regen.json`)
```json
{
  "target": "rohostility:regeneration",
  "cost": 100,
  "weight": 60,
  "replace_behavior": true,
  "on_tick": {
    "interval": 20,
    "chance": 1.0,
    "heal_percent": 0.02,
    "self_effects": [
      { "effect": "minecraft:resistance", "duration": 40, "amplifier": 0 }
    ]
  }
}
```

#### Example 2: Remove a Trait (`data/mypack/rohostility/traits/remove_seal.json`)
```json
{
  "target": "rohostility:seal",
  "remove": true
}
```

#### Example 3: Projectile-Immune Caster Tank (`data/mypack/rohostility/traits/arcane_aegis.json`)
```json
{
  "cost": 180,
  "weight": 50,
  "color": "#55CCFF",
  "display_name": { "translate": "trait.mypack.arcane_aegis" },
  "description": "Blocks projectiles, resists magic by 25%, and is immune to Poison/Wither.",
  "conditions": {
    "min_level": 100,
    "entity_types": ["#minecraft:skeletons", "minecraft:witch", "minecraft:evoker"]
  },
  "on_hurt": {
    "cancel_projectile": true,
    "only_magic": true,
    "damage_multiplier": 0.75
  },
  "on_effect": {
    "max_harmful_duration": 200,
    "immune_effects": ["minecraft:poison", "minecraft:wither"]
  }
}
```

#### Example 4: High-Level Berserker + Revival Trait (`data/mypack/rohostility/traits/undying_warlord.json`)
```json
{
  "cost": 280,
  "weight": 30,
  "color": "#DD3333",
  "display_name": "Undying Warlord",
  "description": "High-level mobs deal piercing lifesteal hits, reflect melee strikes, and revive once.",
  "conditions": {
    "min_level": 200,
    "excluded_entity_types": ["minecraft:slime", "minecraft:magma_cube"]
  },
  "attributes": [
    { "attribute": "minecraft:generic.attack_damage", "amount": 0.2, "operation": "multiply_total" },
    { "attribute": "minecraft:generic.knockback_resistance", "amount": 0.5, "operation": "addition" }
  ],
  "on_hit": {
    "chance": 0.35,
    "bonus_damage": 2.0,
    "armor_pierce": 0.1,
    "lifesteal_percent": 0.02,
    "self_effects": [
      { "effect": "minecraft:strength", "duration": 80, "amplifier": 0 }
    ]
  },
  "on_hurt": {
    "only_melee": true,
    "reflect_damage": 3.0,
    "attacker_effects": [
      { "effect": "minecraft:weakness", "duration": 60, "amplifier": 0 }
    ]
  },
  "on_death": {
    "revive_health_percent": 0.4,
    "self_effects": [
      { "effect": "minecraft:absorption", "duration": 200, "amplifier": 1 }
    ]
  }
}
```

---

<a id="en-java"></a>
### 3. Addon Mod Java API (No Mixins Required) & Examples

Subscribe to `RegisterTraitsEvent` and `ModifyTraitsEvent` on your mod's **Mod Event Bus** (`bus = Mod.EventBusSubscriber.Bus.MOD`). Both events are posted during `FMLCommonSetupEvent` across all loaded mods in Forge dependency order.

#### Example 1: Registering & Modifying Traits via `TraitBuilder`
```java
package com.example.myaddon;

import com.reinterpretation.hostility.api.event.ModifyTraitsEvent;
import com.reinterpretation.hostility.api.event.RegisterTraitsEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "myaddon", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MyAddonHostilityCompat {

    @SubscribeEvent
    public static void onRegisterTraits(RegisterTraitsEvent event) {
        event.register(new ResourceLocation("myaddon", "blood_frenzy"), builder -> builder
            .cost(160)
            .weight(60)
            .color(0xCC2222)
            .displayName("Blood Frenzy")
            .description("Increases attack damage by 15% and heals 1% max HP on hit.")
            .addAttribute(Attributes.ATTACK_DAMAGE, 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .canApplyTo((entity, level) -> level >= 160)
            .onDealDamage(ctx -> ctx.healSelfPercent(0.01f))
        );
    }

    @SubscribeEvent
    public static void onModifyTraits(ModifyTraitsEvent event) {
        // Additive modification: keep built-in behavior, just lower cost and add an extra effect
        event.modify("rohostility:speedy", builder -> builder
            .cost(40)
            .onTick(ctx -> {
                if (ctx.getGameTime() % 100L == 0L) {
                    ctx.addEffect("minecraft:jump_boost", 120, 0);
                }
            })
        );

        // Full replacement: discard lower-layer hooks before applying new ones
        event.modify("rohostility:regeneration", builder -> builder
            .cost(75)
            .replaceBehavior()
            .onTick(ctx -> {
                if (ctx.getGameTime() % 20L == 0L) {
                    ctx.healPercent(0.01f);
                }
            })
        );

        // Remove/disable a built-in trait
        event.remove("rohostility:seal");
    }
}
```

#### Example 2: Implementing `TraitBehavior` Directly for Complex Logic
```java
package com.example.myaddon;

import com.reinterpretation.hostility.api.event.RegisterTraitsEvent;
import com.reinterpretation.hostility.api.trait.TraitBehavior;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "myaddon", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MyAddonAdvancedTraits {

    @SubscribeEvent
    public static void onRegisterTraits(RegisterTraitsEvent event) {
        event.register(new ResourceLocation("myaddon", "mirror_armor"), builder -> builder
            .cost(220)
            .weight(35)
            .color(0xDDEEFF)
            .behavior(new MirrorArmorBehavior())
        );
    }

    private static final class MirrorArmorBehavior implements TraitBehavior {
        @Override
        public boolean canApplyTo(LivingEntity entity, int level) {
            return level >= 180;
        }

        @Override
        public void onIncomingHurt(TraitDamageContext ctx) {
            if (ctx.isMagic() && !ctx.isBypassesInvulnerability()) {
                ctx.multiplyAmount(0.6f);
                if (ctx.getAttacker() != null && ctx.getAttacker().isAlive()) {
                    ctx.addAttackerEffect("minecraft:glowing", 100, 0);
                }
            }
        }

        @Override
        public void onEffectApplicable(TraitEffectContext ctx) {
            if ("minecraft:glowing".equals(ctx.getEffectId())) {
                ctx.deny();
            }
        }
    }
}
```

#### Example 3: Runtime Manipulation via `HostilityAPI` (Forge Event Bus)
```java
package com.example.myaddon;

import com.reinterpretation.hostility.api.HostilityAPI;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "myaddon")
public final class MyAddonRuntimeHooks {

    @SubscribeEvent
    public static void onWardenJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Warden warden) {
            if (HostilityAPI.isHostileMob(warden) && !HostilityAPI.hasTrait(warden, "myaddon:blood_frenzy")) {
                HostilityAPI.setMobLevel(warden, Math.max(HostilityAPI.getMobLevel(warden), 300));
                HostilityAPI.addTrait(warden, "myaddon:blood_frenzy");
            }
        }
    }

    @SubscribeEvent
    public static void onBossKill(LivingDeathEvent event) {
        if (event.getEntity() instanceof Warden && event.getSource().getEntity() instanceof ServerPlayer player) {
            HostilityAPI.unlockHostility(player);
            HostilityAPI.addPlayerDanger(player, 100.0);
        }
    }
}
```

---

<a id="en-hostility-api"></a>
### 4. `HostilityAPI` Runtime Reference (`com.reinterpretation.hostility.api.HostilityAPI`)

Available in both **Addon Mods** and **KubeJS** (`HostilityAPI.*`):

- **Registry Queries & Runtime Registration**
  - `getTrait(String id)` → `@Nullable TraitDefinition`: Looks up a trait definition by ID.
  - `isTraitRegistered(String id)` → `boolean`: Checks if a trait ID exists in the registry.
  - `getAllTraits()` → `Collection<TraitDefinition>`: Returns all registered traits (including disabled ones).
  - `getEnabledTraits()` → `List<TraitDefinition>`: Returns enabled traits sorted by cost/ID.
  - `registerAddonTrait(String id, Consumer<TraitBuilder>)` / `modifyAddonTrait(String id, Consumer<TraitBuilder>)` / `removeTrait(String id)`: Programmatic runtime registration/modification in the `ADDON` layer (auto-syncs to clients if a server is running).
- **Mob Hostility Inspection & Manipulation (Server-side)**
  - `isHostileMob(LivingEntity)` → `boolean`: True if the entity holds `MobTraitCapability`.
  - `getMobLevel(LivingEntity)` → `int`: Returns the mob's hostility level (`0` if none).
  - `setMobLevel(LivingEntity, int level)`: Sets the mob's level, recalculates level stat scaling, and syncs to tracking clients.
  - `getMobTraits(LivingEntity)` → `List<String>`: Returns an immutable snapshot list of trait IDs on the mob (safe to iterate while adding/removing traits).
  - `hasTrait(LivingEntity, String traitId)` → `boolean`: Checks if the mob currently has the trait.
  - `addTrait(LivingEntity, String traitId)` → `boolean`: Grants an enabled trait to the mob, runs `onApply`, and syncs to clients.
  - `removeTrait(LivingEntity, String traitId)` → `boolean`: Removes a trait from the mob, runs `onRemove`, and syncs to clients.
  - `clearMobTraits(LivingEntity)` → `boolean`: Removes all traits from the mob and runs `onRemove` for each.
  - `rerollMobTraits(LivingEntity)` → `boolean`: Clears existing traits and re-rolls traits using the mob's current level.
- **Player Danger & Progression (Server-side)**
  - `getPlayerDanger(Player)` → `double`: Returns the player's current danger points.
  - `getPlayerEffectiveMaxLevel(Player)` → `int`: Returns the player's effective level cap (including dimension bonuses).
  - `setPlayerDanger(Player, double value)`: Sets the player's danger points and syncs to client.
  - `addPlayerDanger(Player, double delta)`: Adds/subtracts danger points (even if hostility is not yet unlocked) and syncs.
  - `isHostilityUnlocked(Player)` → `boolean`: Returns whether the player has started the hostility level system.
  - `unlockHostility(Player)`: Unlocks the hostility level system for the player and syncs.

---

<a id="日本語"></a>
## 日本語

Reinterpretation of Hostility (`rohostility`) は、Mixin を一切使用せずに **新特性の追加**、**既存特性の処理変更・置き換え**、**コスト・重み・色・表示名・説明文などのパラメーター調整**、**特性の削除（無効化）** を行える 3 種類の拡張 API を提供します。

1. **KubeJS API** (`RoHostilityEvents`) — Minecraft 1.20.1 (`KubeJS 2001.x`) 準拠
2. **データパック API** (`data/<namespace>/rohostility/traits/<path>.json`)
3. **アドオン Mod 用 Java API** (`RegisterTraitsEvent`, `ModifyTraitsEvent`, `HostilityAPI` — Mixin 不要)

### 目次（日本語）
- [基本仕様と上書き優先順位](#ja-core)
- [ビルダー・フックメソッド個別リファレンス（KubeJS・Java API 共通）](#ja-builder-ref)
- [コンテキストオブジェクト詳細リファレンス](#ja-context-ref)
- [1. KubeJS API (`KubeJS 1.20.1`) と具体例](#ja-kubejs)
- [2. データパック API (`rohostility/traits/*.json`) と具体例](#ja-datapack)
- [3. アドオン Mod 用 Java API と具体例](#ja-java)
- [4. `HostilityAPI` ランタイム操作リファレンス](#ja-hostility-api)

---

<a id="ja-core"></a>
### 基本仕様と上書き優先順位

#### レイヤー優先順位（下位 → 上位で上書き）
`Built-in / Config` → `アドオンMod` → `KubeJS (startup_scripts)` → `データパック` → `KubeJS (server_scripts)`

- **追記（拡張）と置き換え（置換）**: 既存特性を変更する際、デフォルトでは元の処理・下位レイヤーの処理を残したまま新しいフックや Attribute を **追記** し、指定したメタデータ（`cost`、`weight` 等）のみを上書きします。元の処理を完全に破棄して差し替えたい場合は `.replaceBehavior()`（JSON では `"replace_behavior": true`）を指定してください。
- **特性 ID の表記ルール**: 組み込み特性は名前空間なしの短縮形（`"regeneration"`）と名前空間付き（`"rohostility:regeneration"`）のどちらでも指定できます。新特性を追加する際は必ず任意の名前空間を付けてください（例: `"kubejs:frostbite"`、`"mypack:arcane_aegis"`、`"myaddon:blood_frenzy"`）。
- **リロードとクライアント同期**: `KubeJS (server_scripts)` と `データパック` の変更は `/reload`（および `/kubejs reload server_scripts`）で即座に再読込され、接続中のクライアントへも表示情報が自動同期されます。

---

<a id="ja-builder-ref"></a>
### ビルダー・フックメソッド個別リファレンス（KubeJS・Java API 共通）

`TraitBuilder`（Java）および `TraitBuilderJS`（KubeJS）の各メソッドはすべて自分自身（ビルダー）を返すため、メソッドチェーンで連続して記述できます。

#### A. メタデータ・抽選パラメーター設定

| メソッド | 引数・指定可能な値 | 意味・挙動 |
| :--- | :--- | :--- |
| `.cost(...)` | `int`（最小 `1`） | スポーン時のレベル予算からこの特性を抽選・付与するために必要なコストです。高いほど高レベル帯でしか出現せず、他の特性と併用しづらくなります。 |
| `.weight(...)` | `int`（最小 `1`） | 特性プールからランダムに選ばれる際の重みです。予算内で購入可能な特性の中から、重みに比例した確率で選ばれます。 |
| `.color(...)` | Java: `int` (`0xRRGGBB`)<br>KubeJS: `int`, `'#RRGGBB'`, `'0xRRGGBB'`, 色名 (`'aqua'`), `Color` | 敵対度情報画面、Jade のツールチップ、モブの特性表示に使われる RGB カラーを指定します。 |
| `.enabled(...)` | `boolean` | 特性の有効 (`true`) / 無効 (`false`) を切り替えます。無効化された特性は抽選対象から外れ、既に持っているモブでもフックが実行されなくなります。 |
| `.disable()` | *（引数なし）* | `.enabled(false)` の省略形です。下位レイヤーの定義を残したまま現在のレイヤーで無効化します。 |
| `.remove()` | *（引数なし）* | `.disable()` のエイリアスです。特性を実質的に削除（無効化）します。 |
| `.displayName(...)` | Java: `String`<br>KubeJS: `String` または `Component` | ゲーム内の表示名を直接上書きします。省略した場合は言語ファイルのキー `trait.<namespace>.<id>`（組み込み特性は `trait.rohostility.<id>`）が参照されます。 |
| `.description(...)` | Java: `String`<br>KubeJS: `String` または `Component` | 特性一覧画面などで表示される説明文を直接上書きします。省略した場合は `trait.<namespace>.<id>.desc` が参照されます。 |

#### B. 処理制御・Attribute・出現条件フィルタ

| メソッド | 引数・指定可能な値 | 意味・挙動 |
| :--- | :--- | :--- |
| `.replaceBehavior()` | *（引数なし）* または `boolean` | `true` にすると、下位レイヤー（組み込み処理を含む）の Attribute・出現条件・各種フックをすべて破棄してから、このビルダーで定義した処理を適用します。呼ばない場合は下位レイヤーの処理に **追記** されます。 |
| `.behavior(...)` | Java のみ: `TraitBehavior` | `TraitBehavior` インターフェースを実装した独自クラスを直接登録します。状態管理や複雑なロジックをクラスにまとめたい場合に使用します。複数回呼ぶと順番に合成されます。 |
| `.addAttribute(...)` | Java: `(Attribute, double[, Operation])` または `(Attribute, UUID, String name, double, Operation)`<br>KubeJS: `(attrId, double[, 'addition' \| 'multiply_base' \| 'multiply_total'])` | 特性が付与されたとき（スポーン時やコマンド/API付与時）に永続的な `AttributeModifier` を追加し、特性が削除されたときに解除します。演算方式は `'addition'`（加算 / `0`）、`'multiply_base'`（基礎値乗算 / `1`）、`'multiply_total'`（最終乗算 / `2`）を指定できます。スポーン時に最大HPが増えた場合、現在HPも比率に応じて自動回復されます。 |
| `.canApplyTo(...)` | `(entity, level) => boolean` | スポーン抽選時に、指定されたモブ (`entity`) とレベル (`level`) にこの特性を付与できるか判定するフィルタです。`false` を返すとそのモブには抽選されません。複数回呼ぶと AND 条件（`.and(...)`）で結合されます。 |

#### C. ライフサイクル・戦闘イベントフック

| フックメソッド | コンテキスト型 | 発火タイミングと主な用途 |
| :--- | :--- | :--- |
| `.onApply(ctx => ...)` | `TraitContext` | 特性がモブに付与された瞬間に1度だけ呼ばれます（初回スポーン、`/rohostility`、`HostilityAPI.addTrait`）。初期バフ付与や仲間召喚の初期化などに使います。 |
| `.onRemove(ctx => ...)` | `TraitContext` | コマンドや `HostilityAPI.removeTrait` / `clearMobTraits` で特性が剥がされたときに呼ばれます。独自タグや召喚物の後処理などに使います。 |
| `.onTick(ctx => ...)` | `TraitContext` | 特性を持つモブが生存している間、**毎サーバーティック（1秒＝20 ticks）** 呼ばれます。再生や定期召喚などは `ctx.gameTime % 20 == 0`（Java では `ctx.getGameTime() % 20L == 0L`）で間隔制御するのが定石です。 |
| `.onAttacked(ctx => ...)` | `TraitDamageContext` | 特性持ちモブが攻撃を受けた際、`LivingAttackEvent`（防御計算や無敵時間判定の**前**）で呼ばれます。`ctx.cancel()` で飛び道具無効化などの完全回避を実装できます。 |
| `.onIncomingHurt(ctx => ...)` | `TraitDamageContext` | 特性持ちモブが**ダメージを受ける側**として `LivingHurtEvent` に入ったときに呼ばれます。被ダメージの倍率変更（`multiplyAmount`）、攻撃者への反射・デバフ付与などに使います。 |
| `.onOutgoingHurt(ctx => ...)` | `TraitDamageContext` | 特性持ちモブが**ダメージを与える側**として `LivingHurtEvent` に入ったときに呼ばれます。与ダメージの加算・乗算や、装甲貫通（`addArmorPierceRatio`）・加護貫通（`addProtectionPierceRatio`）の指定に使います。 |
| `.onDealDamage(ctx => ...)` | `TraitHitContext` | 特性持ちモブの攻撃が相手にヒットした後（および「反撃」特性のトリガー発生時）に呼ばれます。確率での状態異常付与、生命吸収（`healSelfPercent`）、着火（`igniteTarget`）に最適です。 |
| `.onDeath(ctx => ...)` | `TraitDeathContext` | 特性持ちモブが死亡する直前（`LivingDeathEvent` の `HIGHEST` 優先度）に呼ばれます。`ctx.cancel()` ＋ `ctx.healPercent(...)` / `ctx.setHealth(...)` による蘇生や、死亡時効果の実装に使います。 |
| `.onEffectApplicable(ctx => ...)` | `TraitEffectContext` | 特性持ちモブにポーション効果が付与されようとしたとき（`MobEffectEvent.Applicable`）に呼ばれます。`ctx.deny()` で特定デバフ無効、`ctx.replaceEffect(ticks, amp)` で効果時間やレベルの短縮・書き換えが可能です。 |

---

<a id="ja-context-ref"></a>
### コンテキストオブジェクト詳細リファレンス

*（KubeJS では `getEntity()` などの Java Getter を `ctx.entity` のようにプロパティ形式で参照できます）*

#### `TraitContext`（`onApply`, `onRemove`, `onTick`）
- `getEntity()` / `ctx.entity`: `LivingEntity` — 特性を持つモブ本体。
- `getLevel()` / `ctx.level`: `int` — モブの敵対レベル。
- `getCapability()` / `ctx.capability`: `MobTraitCapability`（nullable）— モブの敵対度データを保持する内部 Capability。
- `getGameTime()` / `ctx.gameTime`: `long` — ワールドの経過ゲームティック。
- `getRandom()` / `ctx.random`: `RandomSource` — モブの乱数生成器。
- `hasTrait(traitId)`: `boolean` — このモブが別の指定特性を持っているか判定します。
- `getHealth()` / `ctx.health`, `getMaxHealth()` / `ctx.maxHealth`: `float` — 現在HP / 最大HP。
- `heal(amount)`: `void` — 生存中なら指定量だけ固定値回復します。
- `healPercent(percent)`: `void` — 生存中なら `最大HP * percent` だけ割合回復します（例: `0.05` で5%）。
- `addEffect(effectId, durationTicks[, amplifier])`: `void` — 自身にポーション効果を付与します（`amplifier` 省略時は `0`＝レベルI）。

#### `TraitDamageContext`（`onAttacked`, `onIncomingHurt`, `onOutgoingHurt`）
- `getTarget()` / `ctx.target`: `LivingEntity` — ダメージを受ける側。
- `getAttacker()` / `ctx.attacker`: `LivingEntity`（nullable）— 攻撃者（`source.getEntity()`）。落下・火・奈落などの環境ダメージ時は `null`。
- `getTargetLevel()` / `ctx.targetLevel`, `getAttackerLevel()` / `ctx.attackerLevel`: `int` — 被弾側・攻撃側の敵対レベル。
- `hasTargetTrait(traitId)` / `hasAttackerTrait(traitId)`: `boolean` — 被弾側・攻撃側が指定特性を持つか判定します。
- `getSource()` / `ctx.source`: `DamageSource` — Minecraft のダメージソース。
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `getAmount()` / `ctx.amount`: `float` — 現在のダメージ量。
- `setAmount(float)`, `multiplyAmount(float)`, `addAmount(float)` — ダメージ量を変更します（0未満にはなりません）。
- `isCanceled()` / `ctx.canceled`, `cancel()` — 攻撃/ダメージイベント自体をキャンセルします。
- `getArmorPierceRatio()` / `addArmorPierceRatio(float)` — ダメージのうち物理（防具）貫通ダメージへ変換する割合（`0.0`〜`1.0`）。`onOutgoingHurt` で使用します。
- `getProtectionPierceRatio()` / `addProtectionPierceRatio(float)` — ダメージのうち加護（エンチャント・耐性効果）貫通ダメージへ変換する割合（`0.0`〜`1.0`）。`onOutgoingHurt` で使用します。
- `getPierceRatio()` / `addPierceRatio(float)` — 合計貫通割合 / `addArmorPierceRatio` のエイリアス。
- `isProjectile()` / `ctx.projectile`: `boolean` — 飛び道具（`DamageTypeTags.IS_PROJECTILE`）なら `true`。
- `isBypassesInvulnerability()` / `ctx.bypassesInvulnerability`: `boolean` — `/kill` や奈落など無敵貫通なら `true`。
- `isMagic()` / `ctx.magic`: `boolean` — 魔法系ダメージ（本MODの貫通ダメージ型は除外）なら `true`。
- `isMeleePhysical()` / `ctx.meleePhysical`: `boolean` — 直接の近接物理攻撃なら `true`。
- `addTargetEffect(effectId, ticks[, amp])` / `addAttackerEffect(effectId, ticks[, amp])` — 被弾側または攻撃側に状態異常を付与します。

#### `TraitHitContext`（`onDealDamage`）
- `getAttacker()` / `ctx.attacker`, `getTarget()` / `ctx.target`: `LivingEntity` — 攻撃側と被弾側。
- `getAttackerLevel()` / `ctx.attackerLevel`: `int` — 攻撃側のレベル。
- `getAttackerTraits()` / `ctx.attackerTraits`: `Set<String>` — 攻撃側が持つ特性 ID 一覧。
- `hasAttackerTrait(traitId)`: `boolean` — 攻撃側が指定特性を持つか判定します。
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `addTargetEffect(effectId, ticks[, amp])` / `addSelfEffect(effectId, ticks[, amp])` — 相手または自身に状態異常を付与します。
- `healSelf(float amount)` / `healSelfPercent(float percent)` — 攻撃側（自身）を回復します。
- `igniteTarget(int seconds)` — 攻撃対象を指定秒数だけ炎上させます。

#### `TraitDeathContext`（`onDeath`）
- `getEntity()` / `ctx.entity`: `LivingEntity` — 死亡しかけているモブ。
- `getLevel()` / `ctx.level`, `getCapability()` / `ctx.capability`
- `getSource()` / `ctx.source`: `DamageSource` — 致死ダメージのソース。
- `isBypassesInvulnerability()` / `ctx.bypassesInvulnerability`: `boolean` — `/kill` や奈落など無敵貫通なら `true`。
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `hasTrait(traitId)`: `boolean`
- `isCanceled()` / `ctx.canceled`, `cancel()` — 死亡をキャンセルします（蘇生処理に必須）。
- `setHealth(float health)` / `healPercent(float percent)` — 死亡キャンセル後のHPを設定します（`healPercent` は最低 `1.0f` を保証）。

#### `TraitEffectContext`（`onEffectApplicable`）
- `getEntity()` / `ctx.entity`: `LivingEntity`
- `getLevel()` / `ctx.level`, `getCapability()` / `ctx.capability`
- `getEffectInstance()` / `ctx.effectInstance`: `MobEffectInstance` — 付与されようとしているエフェクトインスタンス。
- `getEffectId()` / `ctx.effectId`: `String` — エフェクトのレジストリ ID（例: `'minecraft:poison'`）。
- `getDuration()` / `ctx.duration`, `getAmplifier()` / `ctx.amplifier`: `int` — 持続時間（ticks）と増幅レベル（0始まり）。
- `getGameTime()` / `ctx.gameTime`, `getRandom()` / `ctx.random`
- `hasTrait(traitId)`: `boolean`
- `isBeneficial()` / `ctx.beneficial`, `isHarmful()` / `ctx.harmful`: `boolean` — 有益効果か有害（デバフ）効果か。
- `isDenied()` / `ctx.denied`, `deny()` — このエフェクトの付与を完全に拒否（無効化）します。
- `getReplacement()` / `ctx.replacement`, `replaceEffect(int durationTicks, int amplifier)` — 元のエフェクトを拒否し、同じ効果種別のまま時間とレベルを変更したエフェクトへ差し替えます。

---

<a id="ja-kubejs"></a>
### 1. KubeJS API (`KubeJS 1.20.1`) と具体例

#### イベント入口
- `RoHostilityEvents.registerTraits(event => ...)` — **`startup_scripts` 専用**。
  - `event.create(id)` / `event.create(id, trait => ...)` — `KUBEJS_STARTUP` レイヤーに新特性を登録します。
- `RoHostilityEvents.modifyTraits(event => ...)` — **`startup_scripts` および `server_scripts` 両対応**（`server_scripts` は `/reload` や `/kubejs reload server_scripts` で再読込可能）。
  - `event.create(id[, consumer])` — 現在のレイヤーに新特性を作成します（`server_scripts` 側で `/reload` 対応の特性を作りたい場合にも利用できます）。
  - `event.modify(id)` / `event.modify(id, trait => ...)` — 既存特性のパラメーター変更や処理の追記/置換を行います。
  - `event.remove(id)` / `event.disable(id)` — 既存特性を無効化（削除）します。

#### 具体例 1: `startup_scripts` で新特性を複数登録する (`kubejs/startup_scripts/hostility_traits.js`)
```js
RoHostilityEvents.registerTraits(event => {
    // 例A: 防御力増加 ＋ 攻撃時50%で移動速度低下II（レベル60以上のアンデッド限定）
    event.create('kubejs:frostbite')
        .cost(120)
        .weight(80)
        .color('#55FFFF')
        .displayName('凍傷')
        .description('防御力+4。攻撃ヒット時50%の確率で移動速度低下IIを5秒付与する。')
        .addAttribute('minecraft:generic.armor', 4.0, 'addition')
        .canApplyTo((entity, level) => level >= 60 && entity.isUndead())
        .onDealDamage(ctx => {
            if (ctx.random.nextFloat() < 0.5) {
                ctx.addTargetEffect('minecraft:slowness', 100, 1)
            }
        })

    // 例B: 飛び道具完全無効 ＋ デバフ効果時間を最大10秒に短縮
    event.create('kubejs:phantom_ward')
        .cost(200)
        .weight(40)
        .color('#AA66FF')
        .displayName('幻影の加護')
        .description('飛び道具を無効化し、受けるデバフの持続時間を最大10秒に制限する。')
        .onAttacked(ctx => {
            if (ctx.projectile && !ctx.bypassesInvulnerability) {
                ctx.cancel()
            }
        })
        .onEffectApplicable(ctx => {
            if (ctx.harmful && ctx.duration > 200) {
                ctx.replaceEffect(200, ctx.amplifier)
            }
        })
})
```

#### 具体例 2: `server_scripts` でバランス調整・処理置換・削除・1回限り蘇生特性を追加 (`kubejs/server_scripts/hostility_balance.js`)
```js
RoHostilityEvents.modifyTraits(event => {
    // 既存特性のコストと重みを調整（処理はそのまま残す）
    event.modify('rohostility:regeneration', trait => {
        trait.cost(80)
        trait.weight(120)
    })

    // 'ignite' の元処理を破棄し、追加固定ダメージ＋8秒着火に置き換え
    event.modify('ignite', trait => {
        trait.replaceBehavior()
        trait.cost(110)
        trait.onOutgoingHurt(ctx => {
            ctx.addAmount(2.0)
        })
        trait.onDealDamage(ctx => {
            ctx.igniteTarget(8)
        })
    })

    // server_scripts 側でリロード可能な独自特性を追加（persistentData を使った1度限りの蘇生）
    event.create('kubejs:phoenix_spark')
        .cost(260)
        .weight(25)
        .color('#FF6600')
        .displayName('不死鳥の残り火')
        .description('1度だけHP50%で蘇生し、倒した相手を6秒間炎上させる。')
        .onDeath(ctx => {
            let nbt = ctx.entity.persistentData
            if (!nbt.getBoolean('kubejs_phoenix_used') && !ctx.bypassesInvulnerability) {
                nbt.putBoolean('kubejs_phoenix_used', true)
                ctx.cancel()
                ctx.healPercent(0.5)
                if (ctx.source.entity) {
                    ctx.source.entity.setSecondsOnFire(6)
                }
            }
        })

    // 不要な特性を削除（無効化）
    event.remove('seal')
})
```

#### 具体例 3: `HostilityAPI` を使ったイベント連携 (`kubejs/server_scripts/hostility_events.js`)
```js
// ネザースター右クリックで敵対レベルシステムを強制解放し、危険度を+50する
ItemEvents.rightClicked('minecraft:nether_star', event => {
    if (!event.level.isClientSide()) {
        HostilityAPI.unlockHostility(event.player)
        HostilityAPI.addPlayerDanger(event.player, 50.0)
        event.player.tell(`危険度が上昇しました！現在値: ${HostilityAPI.getPlayerDanger(event.player)}`)
    }
})

// ウィザーのスポーン時に最低レベル250と独自特性を強制付与する
EntityEvents.spawned('minecraft:wither', event => {
    if (!event.level.isClientSide() && HostilityAPI.isHostileMob(event.entity)) {
        HostilityAPI.setMobLevel(event.entity, Math.max(HostilityAPI.getMobLevel(event.entity), 250))
        HostilityAPI.addTrait(event.entity, 'kubejs:phoenix_spark')
    }
})
```

---

<a id="ja-datapack"></a>
### 2. データパック API (`data/<namespace>/rohostility/traits/<path>.json`) と具体例

データパックの JSON は `/reload` 時に決定論的な 2 パス順序で読み込まれます：
- **1パス目**: `"target"` を持たないファイル（`<namespace>:<path>` の ID で新特性を登録）
- **2パス目**: `"target"` を持つファイル（既存特性や1パス目で登録された特性を上書き・削除）

#### JSON キー詳細リファレンス

| キー | 型 | デフォルト / 意味 |
| :--- | :--- | :--- |
| `"target"` | `string` | 任意。変更・削除対象の特性 ID（例: `"rohostility:regeneration"`）。省略時はファイルパスの `<namespace>:<path>` が ID になります。 |
| `"remove"` | `boolean` | `false`。`true` の場合、対象特性を無効化（削除）します。 |
| `"enabled"` | `boolean` | 有効/無効フラグを上書きします。 |
| `"cost"` | `int` | 特性コスト（最小 `1`）。 |
| `"weight"` | `int` | 抽選重み（最小 `1`）。 |
| `"color"` | `int` または `string` | RGB カラー（例: `16733525`, `"#FF5555"`, `"0xFF5555"`）。 |
| `"display_name"` | `string` または JSON テキストコンポーネント | 表示名（例: `"魔導障壁"` または `{"translate": "trait.mypack.arcane_aegis"}`）。 |
| `"description"` | `string` または JSON テキストコンポーネント | 説明文または翻訳コンポーネント。 |
| `"replace_behavior"` | `boolean` | `false`。`true` にすると下位レイヤーの処理・Attribute を破棄してからこの JSON の処理を適用します。 |
| `"conditions"` | `object` | 抽選条件：<br>• `"min_level"` (`int`), `"max_level"` (`int`)<br>• `"entity_types"` (`string[]`): 許可するエンティティ ID または `#タグ`<br>• `"excluded_entity_types"` (`string[]`): 除外するエンティティ ID または `#タグ` |
| `"attributes"` | `object[]` | `{ "attribute": "ns:attr", "amount": double, "operation": "addition" \| "multiply_base" \| "multiply_total" }` の配列。 |
| `"on_tick"` | `object` | 定期実行フック：<br>• `"interval"` (`int`, 既定 `20`): 実行間隔（ticks）<br>• `"chance"` (`float`, 既定 `1.0`): 発動確率 `0.0`〜`1.0`<br>• `"heal_percent"` (`float`), `"heal_flat"` (`float`)<br>• `"self_effects"` (`Effect[]`) |
| `"on_hit"` | `object` | 攻撃与ダメ・ヒット時フック：<br>• `"chance"` (`float`, 既定 `1.0`)<br>• `"bonus_damage"` (`float`), `"damage_multiplier"` (`float`, 既定 `1.0`)<br>• `"armor_pierce"` (`float` `0..1`), `"protection_pierce"` (`float` `0..1`)<br>• `"ignite_seconds"` (`int`), `"lifesteal_percent"` (`float`), `"heal_flat"` (`float`)<br>• `"target_effects"` (`Effect[]`), `"self_effects"` (`Effect[]`) |
| `"on_hurt"` | `object` | 被弾時フック：<br>• `"chance"` (`float`, 既定 `1.0`)<br>• `"only_projectile"` (`bool`), `"only_magic"` (`bool`), `"only_melee"` (`bool`)<br>• `"cancel_projectile"` (`bool`), `"cancel_damage"` (`bool`)<br>• `"damage_multiplier"` (`float`, 既定 `1.0`)<br>• `"reflect_damage"` (`float`: 本MODの反撃クールダウン・特性トリガー処理を経由して反射)<br>• `"self_effects"` (`Effect[]`), `"attacker_effects"` (`Effect[]`) |
| `"on_death"` | `object` | 死亡時フック：<br>• `"chance"` (`float`, 既定 `1.0`)<br>• `"revive_health_percent"` (`float`: 1体につき1回蘇生、復活阻止エフェクトを尊重)<br>• `"self_effects"` (`Effect[]`), `"attacker_effects"` (`Effect[]`) |
| `"on_effect"` | `object` | 状態異常耐性フック：<br>• `"deny_beneficial"` (`bool`), `"deny_harmful"` (`bool`)<br>• `"max_harmful_duration"` (`int` ticks: `>0` の場合デバフ時間の上限)<br>• `"immune_effects"` (`string[]`: 完全無効化するエフェクト ID 配列) |

`Effect` オブジェクトの形式: `{ "effect": "minecraft:slowness", "duration": 100, "amplifier": 0 }`

#### 具体例 1: 既存特性のパラメーター変更と処理置き換え (`data/mypack/rohostility/traits/override_regen.json`)
```json
{
  "target": "rohostility:regeneration",
  "cost": 100,
  "weight": 60,
  "replace_behavior": true,
  "on_tick": {
    "interval": 20,
    "chance": 1.0,
    "heal_percent": 0.02,
    "self_effects": [
      { "effect": "minecraft:resistance", "duration": 40, "amplifier": 0 }
    ]
  }
}
```

#### 具体例 2: 既存特性の削除 (`data/mypack/rohostility/traits/remove_seal.json`)
```json
{
  "target": "rohostility:seal",
  "remove": true
}
```

#### 具体例 3: 飛び道具無効・魔法軽減・状態異常耐性を持つ防衛特性 (`data/mypack/rohostility/traits/arcane_aegis.json`)
```json
{
  "cost": 180,
  "weight": 50,
  "color": "#55CCFF",
  "display_name": { "translate": "trait.mypack.arcane_aegis" },
  "description": "飛び道具を無効化し、魔法ダメージを25%軽減、毒・衰弱を無効化する。",
  "conditions": {
    "min_level": 100,
    "entity_types": ["#minecraft:skeletons", "minecraft:witch", "minecraft:evoker"]
  },
  "on_hurt": {
    "cancel_projectile": true,
    "only_magic": true,
    "damage_multiplier": 0.75
  },
  "on_effect": {
    "max_harmful_duration": 200,
    "immune_effects": ["minecraft:poison", "minecraft:wither"]
  }
}
```

#### 具体例 4: 高レベル専用・貫通吸収・近接反射・1回蘇生のボス級特性 (`data/mypack/rohostility/traits/undying_warlord.json`)
```json
{
  "cost": 280,
  "weight": 30,
  "color": "#DD3333",
  "display_name": "不滅の覇者",
  "description": "攻撃力+20%、確率で防具貫通＆吸血攻撃、近接被弾時に反撃し、1度だけHP40%で蘇生する。",
  "conditions": {
    "min_level": 200,
    "excluded_entity_types": ["minecraft:slime", "minecraft:magma_cube"]
  },
  "attributes": [
    { "attribute": "minecraft:generic.attack_damage", "amount": 0.2, "operation": "multiply_total" },
    { "attribute": "minecraft:generic.knockback_resistance", "amount": 0.5, "operation": "addition" }
  ],
  "on_hit": {
    "chance": 0.35,
    "bonus_damage": 2.0,
    "armor_pierce": 0.1,
    "lifesteal_percent": 0.02,
    "self_effects": [
      { "effect": "minecraft:strength", "duration": 80, "amplifier": 0 }
    ]
  },
  "on_hurt": {
    "only_melee": true,
    "reflect_damage": 3.0,
    "attacker_effects": [
      { "effect": "minecraft:weakness", "duration": 60, "amplifier": 0 }
    ]
  },
  "on_death": {
    "revive_health_percent": 0.4,
    "self_effects": [
      { "effect": "minecraft:absorption", "duration": 200, "amplifier": 1 }
    ]
  }
}
```

---

<a id="ja-java"></a>
### 3. アドオン Mod 用 Java API (Mixin 不要) と具体例

各アドオン Mod 自身の **Mod Event Bus**（`bus = Mod.EventBusSubscriber.Bus.MOD`）上で `RegisterTraitsEvent` および `ModifyTraitsEvent` を購読します。両イベントは `FMLCommonSetupEvent` 時に全ロード済み Mod へ Forge の依存関係順で配信されます。

#### 具体例 1: `TraitBuilder` を使った新特性登録と既存特性の追記・置換・削除
```java
package com.example.myaddon;

import com.reinterpretation.hostility.api.event.ModifyTraitsEvent;
import com.reinterpretation.hostility.api.event.RegisterTraitsEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "myaddon", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MyAddonHostilityCompat {

    @SubscribeEvent
    public static void onRegisterTraits(RegisterTraitsEvent event) {
        event.register(new ResourceLocation("myaddon", "blood_frenzy"), builder -> builder
            .cost(160)
            .weight(60)
            .color(0xCC2222)
            .displayName("血の狂乱")
            .description("攻撃力+15%、攻撃ヒット時に最大HPの1%を回復する。")
            .addAttribute(Attributes.ATTACK_DAMAGE, 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .canApplyTo((entity, level) -> level >= 160)
            .onDealDamage(ctx -> ctx.healSelfPercent(0.01f))
        );
    }

    @SubscribeEvent
    public static void onModifyTraits(ModifyTraitsEvent event) {
        // 追記モード: 既存の迅速処理を残しつつ、コスト調整＋定期跳躍強化を追加
        event.modify("rohostility:speedy", builder -> builder
            .cost(40)
            .onTick(ctx -> {
                if (ctx.getGameTime() % 100L == 0L) {
                    ctx.addEffect("minecraft:jump_boost", 120, 0);
                }
            })
        );

        // 置換モード: 下位レイヤーの処理を破棄して完全差し替え
        event.modify("rohostility:regeneration", builder -> builder
            .cost(75)
            .replaceBehavior()
            .onTick(ctx -> {
                if (ctx.getGameTime() % 20L == 0L) {
                    ctx.healPercent(0.01f);
                }
            })
        );

        // 特性の削除（無効化）
        event.remove("rohostility:seal");
    }
}
```

#### 具体例 2: `TraitBehavior` インターフェースを直接実装した高度な特性
```java
package com.example.myaddon;

import com.reinterpretation.hostility.api.event.RegisterTraitsEvent;
import com.reinterpretation.hostility.api.trait.TraitBehavior;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "myaddon", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MyAddonAdvancedTraits {

    @SubscribeEvent
    public static void onRegisterTraits(RegisterTraitsEvent event) {
        event.register(new ResourceLocation("myaddon", "mirror_armor"), builder -> builder
            .cost(220)
            .weight(35)
            .color(0xDDEEFF)
            .behavior(new MirrorArmorBehavior())
        );
    }

    private static final class MirrorArmorBehavior implements TraitBehavior {
        @Override
        public boolean canApplyTo(LivingEntity entity, int level) {
            return level >= 180;
        }

        @Override
        public void onIncomingHurt(TraitDamageContext ctx) {
            if (ctx.isMagic() && !ctx.isBypassesInvulnerability()) {
                ctx.multiplyAmount(0.6f);
                if (ctx.getAttacker() != null && ctx.getAttacker().isAlive()) {
                    ctx.addAttackerEffect("minecraft:glowing", 100, 0);
                }
            }
        }

        @Override
        public void onEffectApplicable(TraitEffectContext ctx) {
            if ("minecraft:glowing".equals(ctx.getEffectId())) {
                ctx.deny();
            }
        }
    }
}
```

#### 具体例 3: `HostilityAPI` を使ったランタイム制御（Forge Event Bus）
```java
package com.example.myaddon;

import com.reinterpretation.hostility.api.HostilityAPI;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "myaddon")
public final class MyAddonRuntimeHooks {

    @SubscribeEvent
    public static void onWardenJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Warden warden) {
            if (HostilityAPI.isHostileMob(warden) && !HostilityAPI.hasTrait(warden, "myaddon:blood_frenzy")) {
                HostilityAPI.setMobLevel(warden, Math.max(HostilityAPI.getMobLevel(warden), 300));
                HostilityAPI.addTrait(warden, "myaddon:blood_frenzy");
            }
        }
    }

    @SubscribeEvent
    public static void onBossKill(LivingDeathEvent event) {
        if (event.getEntity() instanceof Warden && event.getSource().getEntity() instanceof ServerPlayer player) {
            HostilityAPI.unlockHostility(player);
            HostilityAPI.addPlayerDanger(player, 100.0);
        }
    }
}
```

---

<a id="ja-hostility-api"></a>
### 4. `HostilityAPI` ランタイム操作リファレンス (`com.reinterpretation.hostility.api.HostilityAPI`)

**アドオン Mod** および **KubeJS**（`HostilityAPI.*`）の双方から利用できます。

- **レジストリ参照・ランタイム登録**
  - `getTrait(String id)` → `@Nullable TraitDefinition`: 指定 ID の特性定義を取得します。
  - `isTraitRegistered(String id)` → `boolean`: 特性が登録済みか確認します。
  - `getAllTraits()` → `Collection<TraitDefinition>`: 無効化済みを含む全特性定義を取得します。
  - `getEnabledTraits()` → `List<TraitDefinition>`: 有効な特性をコスト順/ID順で取得します。
  - `registerAddonTrait(String id, Consumer<TraitBuilder>)` / `modifyAddonTrait(String id, Consumer<TraitBuilder>)` / `removeTrait(String id)`: 実行時に `ADDON` レイヤーへ特性を追加・変更・削除します（サーバー稼働中ならクライアントへ自動同期）。
- **モブのレベル・特性操作（サーバー側）**
  - `isHostileMob(LivingEntity)` → `boolean`: `MobTraitCapability` を持つ敵対対象モブか判定します。
  - `getMobLevel(LivingEntity)` → `int`: モブの現在レベルを返します。
  - `setMobLevel(LivingEntity, int level)`: レベルを変更し、レベルに応じたステータス補正を再計算してクライアントへ同期します。
  - `getMobTraits(LivingEntity)` → `List<String>`: モブが持つ特性 ID の不変スナップショット一覧を返します（ループ中の追加・削除も安全です）。
  - `hasTrait(LivingEntity, String traitId)` → `boolean`: モブが指定特性を所持しているか判定します。
  - `addTrait(LivingEntity, String traitId)` → `boolean`: 有効な特性を付与し、`onApply` を実行してクライアントへ同期します。
  - `removeTrait(LivingEntity, String traitId)` → `boolean`: 特性を削除し、`onRemove` を実行してクライアントへ同期します。
  - `clearMobTraits(LivingEntity)` → `boolean`: 全特性を削除し、各特性の `onRemove` を実行します。
  - `rerollMobTraits(LivingEntity)` → `boolean`: 既存特性を消去し、現在のレベルに応じて特性を再抽選します。
- **プレイヤー危険度・進行状況操作（サーバー側）**
  - `getPlayerDanger(Player)` → `double`: プレイヤーの現在危険度を取得します。
  - `getPlayerEffectiveMaxLevel(Player)` → `int`: ディメンションボーナス込みの実効最大レベル上限を返します。
  - `setPlayerDanger(Player, double value)`: 危険度を設定してクライアントへ同期します。
  - `addPlayerDanger(Player, double delta)`: 危険度を加減算して同期します（レベルシステム未開始でも動作）。
  - `isHostilityUnlocked(Player)` → `boolean`: レベルシステムが開始済みか判定します。
  - `unlockHostility(Player)`: プレイヤーのレベルシステムを開始状態にして同期します。
