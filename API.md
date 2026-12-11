# Reinterpretation of Hostility — Customization & Extension API

**[English](#english) | [日本語](#日本語)**

---

<a id="english"></a>
## English

Reinterpretation of Hostility (`rohostility`) provides three non-invasive APIs to **add new traits**, **override existing trait behaviors**, **adjust trait parameters (cost, weight, color, display name, description)**, and **remove/disable traits**:
1. **KubeJS API** (`RoHostilityEvents`) — Minecraft 1.20.1 (`KubeJS 2001.x`)
2. **Datapack API** (`data/<namespace>/rohostility/traits/<id>.json`)
3. **Addon Mod Java API** (`RegisterTraitsEvent`, `ModifyTraitsEvent`, `HostilityAPI` — no Mixins required)

Override precedence (lowest to highest):
`Built-in / Config` → `Addon Mod` → `KubeJS (startup_scripts)` → `Datapack` → `KubeJS (server_scripts)`

---

### 1. KubeJS API (`KubeJS 1.20.1`)

#### A. Registering a New Trait (`kubejs/startup_scripts/*.js`)
```js
RoHostilityEvents.registerTraits(event => {
    event.create('kubejs:frostbite')
        .cost(120)
        .weight(80)
        .color('#55FFFF')
        .displayName('Frostbite')
        .description('50% chance on hit to apply Slowness II for 5s.')
        .addAttribute('minecraft:generic.armor', 4.0, 'addition')
        .onDealDamage(ctx => {
            if (ctx.random.nextFloat() < 0.5) {
                ctx.addTargetEffect('minecraft:slowness', 100, 1)
            }
        })
})
```

#### B. Modifying, Overriding, or Removing Traits (`startup_scripts` or `server_scripts`)
Scripts in `server_scripts` support `/reload` and `/kubejs reload server_scripts` (and `startup_scripts` support `/kubejs reload startup_scripts`), automatically syncing metadata to clients.
```js
RoHostilityEvents.modifyTraits(event => {
    // Adjust parameters of an existing trait
    event.modify('rohostility:regeneration', trait => {
        trait.cost(80)
        trait.weight(120)
    })

    // Replace an existing trait's behavior completely
    event.modify('ignite', trait => {
        trait.replaceBehavior()
        trait.cost(90)
        trait.onDealDamage(ctx => {
            ctx.igniteTarget(8)
        })
    })

    // Remove / disable a trait
    event.remove('seal')
})
```

#### C. Available Builder & Hook Methods
- Metadata: `.cost(int)`, `.weight(int)`, `.color(int | '#RRGGBB' | Color)`, `.enabled(boolean)`, `.disable()`, `.remove()`, `.displayName(string | Component)`, `.description(string | Component)`
- Behavior control: `.replaceBehavior()` (clears lower-layer behaviors before applying new hooks), `.addAttribute(attrId, amount[, 'addition' | 'multiply_base' | 'multiply_total'])`, `.canApplyTo((entity, level) => boolean)`
- Hooks:
  - `.onApply(ctx => ...)` / `.onRemove(ctx => ...)` / `.onTick(ctx => ...)` (`TraitContext`: `ctx.entity`, `ctx.level`, `ctx.gameTime`, `ctx.random`, `ctx.hasTrait(id)`, `ctx.heal(amount)`, `ctx.healPercent(pct)`, `ctx.addEffect(id, ticks[, amp])`)
  - `.onAttacked(ctx => ...)` / `.onIncomingHurt(ctx => ...)` / `.onOutgoingHurt(ctx => ...)` (`TraitDamageContext`: `ctx.target`, `ctx.attacker`, `ctx.amount`, `ctx.setAmount(v)`, `ctx.multiplyAmount(m)`, `ctx.addAmount(d)`, `ctx.cancel()`, `ctx.hasTargetTrait(id)`, `ctx.hasAttackerTrait(id)`, `ctx.addTargetEffect(id, ticks[, amp])`, `ctx.addAttackerEffect(id, ticks[, amp])`)
  - `.onDealDamage(ctx => ...)` (`TraitHitContext`: `ctx.attacker`, `ctx.target`, `ctx.random`, `ctx.hasAttackerTrait(id)`, `ctx.addTargetEffect(id, ticks[, amp])`, `ctx.addSelfEffect(id, ticks[, amp])`, `ctx.healSelf(v)`, `ctx.healSelfPercent(pct)`, `ctx.igniteTarget(sec)`)
  - `.onDeath(ctx => ...)` (`TraitDeathContext`: `ctx.entity`, `ctx.source`, `ctx.random`, `ctx.hasTrait(id)`, `ctx.cancel()`, `ctx.setHealth(v)`, `ctx.healPercent(pct)`)
  - `.onEffectApplicable(ctx => ...)` (`TraitEffectContext`: `ctx.entity`, `ctx.effectId`, `ctx.duration`, `ctx.amplifier`, `ctx.beneficial`, `ctx.harmful`, `ctx.deny()`, `ctx.replaceEffect(ticks, amp)`)
- Global binding: `HostilityAPI` (`HostilityAPI.getMobLevel(entity)`, `HostilityAPI.setMobLevel(entity, lv)`, `HostilityAPI.addTrait(entity, id)`, `HostilityAPI.removeTrait(entity, id)`, `HostilityAPI.getPlayerDanger(player)`, `HostilityAPI.setPlayerDanger(player, val)`, `HostilityAPI.addPlayerDanger(player, delta)`, `HostilityAPI.unlockHostility(player)`, etc.)

---

### 2. Datapack API (`data/<namespace>/rohostility/traits/<path>.json`)

Datapack files are reloaded deterministically in two passes (primary trait definitions first, then explicit `"target"` overrides) on `/reload` and synced to connected clients.
- To modify a built-in trait, place the file at `data/rohostility/rohostility/traits/<id>.json` **or** set `"target": "rohostility:<id>"` in any namespace.
- To add a new data-driven trait, place it at `data/<your_namespace>/rohostility/traits/<trait_id>.json`.
- `"display_name"` and `"description"` accept plain strings or Minecraft JSON Text Components (e.g. `{"translate": "trait.mypack.glacial_shell"}`). If omitted, localization keys `trait.<namespace>.<id>` and `trait.<namespace>.<id>.desc` are used.

Example (modifying `regeneration`):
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

Example (removing a trait):
```json
{
  "target": "rohostility:seal",
  "remove": true
}
```

Example (adding a new trait with roll conditions, status immunity, and hit/hurt/death hooks):
```json
{
  "cost": 140,
  "weight": 70,
  "color": "#55CCFF",
  "display_name": { "translate": "trait.mypack.glacial_shell" },
  "description": "Gains +6 Armor, resists poison, and slows attackers.",
  "conditions": {
    "min_level": 100,
    "entity_types": ["#minecraft:skeletons", "minecraft:zombie"],
    "excluded_entity_types": ["minecraft:husk"]
  },
  "attributes": [
    { "attribute": "minecraft:generic.armor", "amount": 6.0, "operation": "addition" }
  ],
  "on_hurt": {
    "chance": 0.5,
    "only_melee": false,
    "only_projectile": false,
    "only_magic": false,
    "cancel_projectile": false,
    "cancel_damage": false,
    "damage_multiplier": 0.9,
    "reflect_damage": 2.0,
    "attacker_effects": [
      { "effect": "minecraft:slowness", "duration": 80, "amplifier": 1 }
    ]
  },
  "on_hit": {
    "chance": 0.4,
    "bonus_damage": 2.0,
    "damage_multiplier": 1.0,
    "armor_pierce": 0.0,
    "protection_pierce": 0.0,
    "ignite_seconds": 0,
    "lifesteal_percent": 0.0,
    "heal_flat": 0.0,
    "target_effects": [
      { "effect": "minecraft:slowness", "duration": 60, "amplifier": 0 }
    ]
  },
  "on_death": {
    "chance": 1.0,
    "revive_health_percent": 0.0,
    "self_effects": [],
    "attacker_effects": []
  },
  "on_effect": {
    "deny_beneficial": false,
    "deny_harmful": false,
    "max_harmful_duration": 0,
    "immune_effects": ["minecraft:poison"]
  }
}
```

---

### 3. Addon Mod Java API (No Mixins Required)

Listen to `RegisterTraitsEvent` and `ModifyTraitsEvent` on your mod's **Mod Event Bus** (`bus = Mod.EventBusSubscriber.Bus.MOD`). Both events are dispatched across all loaded mods in Forge dependency order during `FMLCommonSetupEvent`:
```java
@Mod.EventBusSubscriber(modid = "myaddon", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MyAddonHostilityCompat {

    @SubscribeEvent
    public static void onRegisterTraits(RegisterTraitsEvent event) {
        event.register(new ResourceLocation("myaddon", "blood_frenzy"), builder -> builder
            .cost(160)
            .weight(60)
            .color(0xCC2222)
            .addAttribute(Attributes.ATTACK_DAMAGE, 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .canApplyTo((entity, level) -> level >= 160)
            .onDealDamage(ctx -> ctx.healSelfPercent(0.01f))
        );
    }

    @SubscribeEvent
    public static void onModifyTraits(ModifyTraitsEvent event) {
        event.modify("rohostility:regeneration", builder -> builder
            .cost(75)
            .replaceBehavior()
            .onTick(ctx -> {
                if (ctx.getGameTime() % 20L == 0L) {
                    ctx.healPercent(0.01f);
                }
            })
        );
        event.remove("rohostility:seal");
    }
}
```
Runtime queries and entity/player manipulation are available via `com.reinterpretation.hostility.api.HostilityAPI`:
- Registry queries & runtime addon hooks: `getTrait(id)`, `isTraitRegistered(id)`, `getAllTraits()`, `getEnabledTraits()`, `registerAddonTrait(id, consumer)`, `modifyAddonTrait(id, consumer)`, `removeTrait(id)`
- Mob manipulation: `isHostileMob(entity)`, `getMobLevel(entity)`, `setMobLevel(entity, level)`, `getMobTraits(entity)` (safe immutable snapshot), `hasTrait(entity, id)`, `addTrait(entity, id)`, `removeTrait(entity, id)`, `clearMobTraits(entity)`, `rerollMobTraits(entity)`
- Player difficulty state: `getPlayerDanger(player)`, `getPlayerEffectiveMaxLevel(player)`, `setPlayerDanger(player, value)`, `addPlayerDanger(player, delta)`, `isHostilityUnlocked(player)`, `unlockHostility(player)`

---

<a id="日本語"></a>
## 日本語

Reinterpretation of Hostility (`rohostility`) は、Mixin を使用せずに **新特性の追加**、**既存特性の処理変更**、**コスト・重み・色・表示名・説明文などのパラメーター調整**、**特性の削除（無効化）** を行える 3 種類の拡張 API を提供します。
1. **KubeJS API** (`RoHostilityEvents`) — Minecraft 1.20.1 (`KubeJS 2001.x`) 準拠
2. **データパック API** (`data/<namespace>/rohostility/traits/<id>.json`)
3. **アドオン Mod 用 Java API** (`RegisterTraitsEvent`, `ModifyTraitsEvent`, `HostilityAPI` — Mixin 不要)

優先順位（下位 → 上位で上書き）:
`Built-in / Config` → `アドオンMod` → `KubeJS (startup_scripts)` → `データパック` → `KubeJS (server_scripts)`

---

### 1. KubeJS API (`KubeJS 1.20.1`)

#### A. 新特性の登録 (`kubejs/startup_scripts/*.js`)
```js
RoHostilityEvents.registerTraits(event => {
    event.create('kubejs:frostbite')
        .cost(120)
        .weight(80)
        .color('#55FFFF')
        .displayName('凍傷')
        .description('攻撃時50%の確率で移動速度低下IIを5秒付与する。')
        .addAttribute('minecraft:generic.armor', 4.0, 'addition')
        .onDealDamage(ctx => {
            if (ctx.random.nextFloat() < 0.5) {
                ctx.addTargetEffect('minecraft:slowness', 100, 1)
            }
        })
})
```

#### B. 既存特性の処理変更・パラメーター調整・削除 (`startup_scripts` / `server_scripts`)
`server_scripts` での変更は `/reload` および `/kubejs reload server_scripts`（`startup_scripts` は `/kubejs reload startup_scripts`）に対応しており、クライアントへも自動同期されます。
```js
RoHostilityEvents.modifyTraits(event => {
    // 既存特性のパラメーター調整
    event.modify('rohostility:regeneration', trait => {
        trait.cost(80)
        trait.weight(120)
    })

    // 既存特性の処理を完全に置き換え
    event.modify('ignite', trait => {
        trait.replaceBehavior()
        trait.cost(90)
        trait.onDealDamage(ctx => {
            ctx.igniteTarget(8)
        })
    })

    // 特性の削除（無効化）
    event.remove('seal')
})
```

#### C. 主なビルダー・フックメソッド一覧
- パラメーター: `.cost(int)`, `.weight(int)`, `.color(int | '#RRGGBB' | Color)`, `.enabled(boolean)`, `.disable()`, `.remove()`, `.displayName(string | Component)`, `.description(string | Component)`
- 処理制御: `.replaceBehavior()`（元の処理・下位レイヤーの処理を破棄して置き換える）, `.addAttribute(attrId, amount[, 'addition' | 'multiply_base' | 'multiply_total'])`, `.canApplyTo((entity, level) => boolean)`
- フック:
  - `.onApply(ctx => ...)` / `.onRemove(ctx => ...)` / `.onTick(ctx => ...)` (`TraitContext`: `ctx.entity`, `ctx.level`, `ctx.gameTime`, `ctx.random`, `ctx.hasTrait(id)`, `ctx.heal(amount)`, `ctx.healPercent(pct)`, `ctx.addEffect(id, ticks[, amp])`)
  - `.onAttacked(ctx => ...)` / `.onIncomingHurt(ctx => ...)` / `.onOutgoingHurt(ctx => ...)` (`TraitDamageContext`: `ctx.target`, `ctx.attacker`, `ctx.amount`, `ctx.setAmount(v)`, `ctx.multiplyAmount(m)`, `ctx.addAmount(d)`, `ctx.cancel()`, `ctx.hasTargetTrait(id)`, `ctx.hasAttackerTrait(id)`, `ctx.addTargetEffect(id, ticks[, amp])`, `ctx.addAttackerEffect(id, ticks[, amp])`)
  - `.onDealDamage(ctx => ...)` (`TraitHitContext`: `ctx.attacker`, `ctx.target`, `ctx.random`, `ctx.hasAttackerTrait(id)`, `ctx.addTargetEffect(id, ticks[, amp])`, `ctx.addSelfEffect(id, ticks[, amp])`, `ctx.healSelf(v)`, `ctx.healSelfPercent(pct)`, `ctx.igniteTarget(sec)`)
  - `.onDeath(ctx => ...)` (`TraitDeathContext`: `ctx.entity`, `ctx.source`, `ctx.random`, `ctx.hasTrait(id)`, `ctx.cancel()`, `ctx.setHealth(v)`, `ctx.healPercent(pct)`)
  - `.onEffectApplicable(ctx => ...)` (`TraitEffectContext`: `ctx.entity`, `ctx.effectId`, `ctx.duration`, `ctx.amplifier`, `ctx.beneficial`, `ctx.harmful`, `ctx.deny()`, `ctx.replaceEffect(ticks, amp)`)
- グローバルバインディング: `HostilityAPI` (`HostilityAPI.getMobLevel(entity)`, `HostilityAPI.setMobLevel(entity, lv)`, `HostilityAPI.addTrait(entity, id)`, `HostilityAPI.removeTrait(entity, id)`, `HostilityAPI.getPlayerDanger(player)`, `HostilityAPI.setPlayerDanger(player, val)`, `HostilityAPI.addPlayerDanger(player, delta)`, `HostilityAPI.unlockHostility(player)` 等)

---

### 2. データパック API (`data/<namespace>/rohostility/traits/<path>.json`)

データパックの定義は `/reload` 時に決定論的な2パス順序（1パス目: 新規・基本定義ファイル、2パス目: `"target"` 指定による上書き・削除ファイル）で再読み込みされ、接続中のクライアントにも自動同期されます。
- 既存特性を変更・削除する場合は `data/rohostility/rohostility/traits/<id>.json` に配置するか、任意のファイル内で `"target": "rohostility:<id>"` を指定します。
- 新特性を追加する場合は `data/<任意の名前空間>/rohostility/traits/<特性ID>.json` に配置します。
- `"display_name"` および `"description"` にはプレーン文字列のほか、Minecraft 標準の JSON テキストコンポーネント（`{"translate": "trait.mypack.glacial_shell"}` 等）を指定できます。省略時は言語ファイルの `trait.<namespace>.<id>` / `trait.<namespace>.<id>.desc` が参照されます。

既存特性の処理とパラメーターを変更する例 (`regeneration`):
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

特性を削除する例 (`seal`):
```json
{
  "target": "rohostility:seal",
  "remove": true
}
```

新特性を追加する例（抽選条件・状態異常耐性・被弾/攻撃/死亡フック対応）:
```json
{
  "cost": 140,
  "weight": 70,
  "color": "#55CCFF",
  "display_name": { "translate": "trait.mypack.glacial_shell" },
  "description": "防御力+6、毒無効。被弾・攻撃時に移動速度低下を付与する。",
  "conditions": {
    "min_level": 100,
    "entity_types": ["#minecraft:skeletons", "minecraft:zombie"],
    "excluded_entity_types": ["minecraft:husk"]
  },
  "attributes": [
    { "attribute": "minecraft:generic.armor", "amount": 6.0, "operation": "addition" }
  ],
  "on_hurt": {
    "chance": 0.5,
    "only_melee": false,
    "only_projectile": false,
    "only_magic": false,
    "cancel_projectile": false,
    "cancel_damage": false,
    "damage_multiplier": 0.9,
    "reflect_damage": 2.0,
    "attacker_effects": [
      { "effect": "minecraft:slowness", "duration": 80, "amplifier": 1 }
    ]
  },
  "on_hit": {
    "chance": 0.4,
    "bonus_damage": 2.0,
    "damage_multiplier": 1.0,
    "armor_pierce": 0.0,
    "protection_pierce": 0.0,
    "ignite_seconds": 0,
    "lifesteal_percent": 0.0,
    "heal_flat": 0.0,
    "target_effects": [
      { "effect": "minecraft:slowness", "duration": 60, "amplifier": 0 }
    ]
  },
  "on_death": {
    "chance": 1.0,
    "revive_health_percent": 0.0,
    "self_effects": [],
    "attacker_effects": []
  },
  "on_effect": {
    "deny_beneficial": false,
    "deny_harmful": false,
    "max_harmful_duration": 0,
    "immune_effects": ["minecraft:poison"]
  }
}
```

---

### 3. アドオン Mod 用 Java API (Mixin 不要)

各アドオン Mod 自身の **Mod Event Bus**（`bus = Mod.EventBusSubscriber.Bus.MOD`）上で `RegisterTraitsEvent` および `ModifyTraitsEvent` を購読することで、Mixin を使わずに特性の追加・処理変更・パラメーター調整・削除を行えます（`FMLCommonSetupEvent` 時に全ロード済み Mod へ依存順で配信されます）。
```java
@Mod.EventBusSubscriber(modid = "myaddon", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MyAddonHostilityCompat {

    @SubscribeEvent
    public static void onRegisterTraits(RegisterTraitsEvent event) {
        event.register(new ResourceLocation("myaddon", "blood_frenzy"), builder -> builder
            .cost(160)
            .weight(60)
            .color(0xCC2222)
            .addAttribute(Attributes.ATTACK_DAMAGE, 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
            .canApplyTo((entity, level) -> level >= 160)
            .onDealDamage(ctx -> ctx.healSelfPercent(0.01f))
        );
    }

    @SubscribeEvent
    public static void onModifyTraits(ModifyTraitsEvent event) {
        event.modify("rohostility:regeneration", builder -> builder
            .cost(75)
            .replaceBehavior()
            .onTick(ctx -> {
                if (ctx.getGameTime() % 20L == 0L) {
                    ctx.healPercent(0.01f);
                }
            })
        );
        event.remove("rohostility:seal");
    }
}
```
実行時のレジストリ参照およびモブ・プレイヤー操作は `com.reinterpretation.hostility.api.HostilityAPI` を利用できます：
- レジストリ参照・操作: `getTrait(id)`, `isTraitRegistered(id)`, `getAllTraits()`, `getEnabledTraits()`, `registerAddonTrait(id, consumer)`, `modifyAddonTrait(id, consumer)`, `removeTrait(id)`
- モブ操作: `isHostileMob(entity)`, `getMobLevel(entity)`, `setMobLevel(entity, level)`, `getMobTraits(entity)`（イテレート安全な不変スナップショット）, `hasTrait(entity, id)`, `addTrait(entity, id)`, `removeTrait(entity, id)`, `clearMobTraits(entity)`, `rerollMobTraits(entity)`
- プレイヤー危険度操作: `getPlayerDanger(player)`, `getPlayerEffectiveMaxLevel(player)`, `setPlayerDanger(player, value)`, `addPlayerDanger(player, delta)`, `isHostilityUnlocked(player)`, `unlockHostility(player)`
