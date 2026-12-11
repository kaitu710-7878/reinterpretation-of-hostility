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
Scripts in `server_scripts` support `/reload` and automatically sync metadata to clients.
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
- Metadata: `.cost(int)`, `.weight(int)`, `.color(int | '#RRGGBB')`, `.enabled(boolean)`, `.disable()`, `.remove()`, `.displayName(string)`, `.description(string)`
- Behavior control: `.replaceBehavior()` (clears lower-layer behaviors before applying new hooks), `.addAttribute(attrId, amount, 'addition' | 'multiply_base' | 'multiply_total')`
- Hooks:
  - `.onApply(ctx => ...)` / `.onRemove(ctx => ...)` / `.onTick(ctx => ...)` (`TraitContext`)
  - `.onAttacked(ctx => ...)` / `.onIncomingHurt(ctx => ...)` / `.onOutgoingHurt(ctx => ...)` (`TraitDamageContext`)
  - `.onDealDamage(ctx => ...)` (`TraitHitContext`)
  - `.onDeath(ctx => ...)` (`TraitDeathContext`)
  - `.onEffectApplicable(ctx => ...)` (`TraitEffectContext`)
- Global binding: `HostilityAPI` (`HostilityAPI.getMobLevel(entity)`, `HostilityAPI.addTrait(entity, id)`, etc.)

---

### 2. Datapack API (`data/<namespace>/rohostility/traits/<path>.json`)

Datapack files are reloaded on `/reload` and synced to connected clients.
- To modify a built-in trait, place the file at `data/rohostility/rohostility/traits/<id>.json` **or** set `"target": "rohostility:<id>"` in any namespace.
- To add a new data-driven trait, place it at `data/<your_namespace>/rohostility/traits/<trait_id>.json`.

Example (modifying `regeneration`):
```json
{
  "target": "rohostility:regeneration",
  "cost": 100,
  "weight": 60,
  "replace_behavior": true,
  "on_tick": {
    "interval": 20,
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

Example (adding a new trait):
```json
{
  "cost": 140,
  "weight": 70,
  "color": "#55CCFF",
  "display_name": "Glacial Shell",
  "description": "Gains +6 Armor and slows attackers on hit.",
  "attributes": [
    { "attribute": "minecraft:generic.armor", "amount": 6.0, "operation": "addition" }
  ],
  "on_hurt": {
    "chance": 0.5,
    "damage_multiplier": 0.9,
    "attacker_effects": [
      { "effect": "minecraft:slowness", "duration": 80, "amplifier": 1 }
    ]
  },
  "on_hit": {
    "chance": 0.4,
    "ignite_seconds": 0,
    "lifesteal_percent": 0.0,
    "bonus_damage": 2.0,
    "target_effects": [
      { "effect": "minecraft:slowness", "duration": 60, "amplifier": 0 }
    ]
  },
  "on_death": {
    "revive_health_percent": 0.0
  }
}
```

---

### 3. Addon Mod Java API (No Mixins Required)

Listen to `RegisterTraitsEvent` and `ModifyTraitsEvent` on your mod's **Mod Event Bus**:
```java
@SubscribeEvent
public static void onRegisterTraits(RegisterTraitsEvent event) {
    event.register("myaddon:blood_frenzy", builder -> builder
        .cost(160)
        .weight(60)
        .color(0xCC2222)
        .addAttribute(Attributes.ATTACK_DAMAGE, 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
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
```
Runtime queries and entity manipulation are available via `com.reinterpretation.hostility.api.HostilityAPI`.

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
`server_scripts` での変更は `/reload` に対応しており、クライアントへも自動同期されます。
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
- パラメーター: `.cost(int)`, `.weight(int)`, `.color(int | '#RRGGBB')`, `.enabled(boolean)`, `.disable()`, `.remove()`, `.displayName(string)`, `.description(string)`
- 処理制御: `.replaceBehavior()`（元の処理・下位レイヤーの処理を破棄して置き換える）, `.addAttribute(attrId, amount, 'addition' | 'multiply_base' | 'multiply_total')`
- フック:
  - `.onApply(ctx => ...)` / `.onRemove(ctx => ...)` / `.onTick(ctx => ...)` (`TraitContext`)
  - `.onAttacked(ctx => ...)` / `.onIncomingHurt(ctx => ...)` / `.onOutgoingHurt(ctx => ...)` (`TraitDamageContext`)
  - `.onDealDamage(ctx => ...)` (`TraitHitContext`)
  - `.onDeath(ctx => ...)` (`TraitDeathContext`)
  - `.onEffectApplicable(ctx => ...)` (`TraitEffectContext`)
- グローバルバインディング: `HostilityAPI` (`HostilityAPI.getMobLevel(entity)`, `HostilityAPI.addTrait(entity, id)` 等)

---

### 2. データパック API (`data/<namespace>/rohostility/traits/<path>.json`)

データパックの定義は `/reload` で再読み込みされ、接続中のクライアントにも自動同期されます。
- 既存特性を変更・削除する場合は `data/rohostility/rohostility/traits/<id>.json` に配置するか、任意のファイル内で `"target": "rohostility:<id>"` を指定します。
- 新特性を追加する場合は `data/<任意の名前空間>/rohostility/traits/<特性ID>.json` に配置します。

既存特性の処理とパラメーターを変更する例 (`regeneration`):
```json
{
  "target": "rohostility:regeneration",
  "cost": 100,
  "weight": 60,
  "replace_behavior": true,
  "on_tick": {
    "interval": 20,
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

新特性を追加する例:
```json
{
  "cost": 140,
  "weight": 70,
  "color": "#55CCFF",
  "display_name": "氷結の外殻",
  "description": "防御力+6。被弾時50%の確率で攻撃者に移動速度低下IIを付与し、攻撃時にも低下を付与。",
  "attributes": [
    { "attribute": "minecraft:generic.armor", "amount": 6.0, "operation": "addition" }
  ],
  "on_hurt": {
    "chance": 0.5,
    "damage_multiplier": 0.9,
    "attacker_effects": [
      { "effect": "minecraft:slowness", "duration": 80, "amplifier": 1 }
    ]
  },
  "on_hit": {
    "chance": 0.4,
    "bonus_damage": 2.0,
    "target_effects": [
      { "effect": "minecraft:slowness", "duration": 60, "amplifier": 0 }
    ]
  }
}
```

---

### 3. アドオン Mod 用 Java API (Mixin 不要)

Mod Event Bus 上で `RegisterTraitsEvent` および `ModifyTraitsEvent` を購読することで、Mixin を使わずに特性の追加・処理変更・パラメーター調整・削除を行えます。
```java
@SubscribeEvent
public static void onRegisterTraits(RegisterTraitsEvent event) {
    event.register("myaddon:blood_frenzy", builder -> builder
        .cost(160)
        .weight(60)
        .color(0xCC2222)
        .addAttribute(Attributes.ATTACK_DAMAGE, 0.15, AttributeModifier.Operation.MULTIPLY_TOTAL)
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
```
実行時のエンティティ操作や特性参照は `com.reinterpretation.hostility.api.HostilityAPI` を利用できます。
