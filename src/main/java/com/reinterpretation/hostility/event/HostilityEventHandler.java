package com.reinterpretation.hostility.event;

import com.reinterpretation.hostility.ReinterpretationOfHostility;
import com.reinterpretation.hostility.api.trait.TraitBehavior;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import com.reinterpretation.hostility.api.trait.context.TraitContext;
import com.reinterpretation.hostility.api.trait.context.TraitDamageContext;
import com.reinterpretation.hostility.api.trait.context.TraitDeathContext;
import com.reinterpretation.hostility.api.trait.context.TraitEffectContext;
import com.reinterpretation.hostility.api.trait.context.TraitHitContext;
import com.reinterpretation.hostility.capability.EntityDebuffCapability;
import com.reinterpretation.hostility.capability.MobTraitCapability;
import com.reinterpretation.hostility.capability.PlayerDifficultyCapability;
import com.reinterpretation.hostility.config.ModConfig;
import com.reinterpretation.hostility.damage.ModDamageTypes;
import com.reinterpretation.hostility.datapack.TraitDatapackManager;
import com.reinterpretation.hostility.effect.ModEffects;
import com.reinterpretation.hostility.item.ModItems;
import com.reinterpretation.hostility.item.SealedItem;
import com.reinterpretation.hostility.logic.HostilityScaler;
import com.reinterpretation.hostility.network.NetworkHandler;
import com.reinterpretation.hostility.network.SyncMobTraitsS2CPacket;
import com.reinterpretation.hostility.network.SyncTraitDefinitionsS2CPacket;
import com.reinterpretation.hostility.trait.UnrealityEnchantHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = ReinterpretationOfHostility.MODID)
public final class HostilityEventHandler {

    private static boolean handlingCounterattack = false;
    private static boolean handlingPierceDamage = false;
    private static boolean handlingImmunityEffect = false;

    private record AttackerSnapshot(int level, Set<String> traitIds) {
    }

    private HostilityEventHandler() {
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) {
            HostilityScaler.tryInitializeMob(living);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getTarget() instanceof LivingEntity living) {
            MobTraitCapability cap = MobTraitCapability.getOrNull(living);
            if (cap != null && cap.initialized) {
                NetworkHandler.sendToPlayer(player, new SyncMobTraitsS2CPacket(
                        living.getId(), cap.level, new ArrayList<>(cap.getTraitIds())
                ));
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerDifficultyCapability.get(player).onDimensionVisited(player, player.level());
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerDifficultyCapability.get(player).onDimensionVisited(player, player.level());
            PlayerDifficultyCapability.HOLDER.network.toClientSyncAll(player);
            SyncTraitDefinitionsS2CPacket.sendToPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            SyncTraitDefinitionsS2CPacket.sendToPlayer(event.getPlayer());
        } else {
            SyncTraitDefinitionsS2CPacket.sendToAll();
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TraitDatapackManager.clearCache();
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.DATAPACK);
        TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_SERVER);
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            EntityDebuffCapability debuffCap = EntityDebuffCapability.getOrNull(event.getEntity());
            if (debuffCap != null) {
                debuffCap.clearAll(event.getEntity());
            }
        }
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        ItemStack stack = event.getEntity().getItem();
        if (stack.is(ModItems.SEALED_ITEM.get())) {
            event.getEntity().setItem(SealedItem.unwrap(stack));
        }
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (stack.is(ModItems.SEALED_ITEM.get())) {
                drop.setItem(SealedItem.unwrap(stack));
            }
        }
    }

    @SubscribeEvent
    public static void onLivingUseTotem(LivingUseTotemEvent event) {
        if (event.getEntity().hasEffect(ModEffects.REVIVE_PREVENTION.get())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        if (event.getEntity().hasEffect(ModEffects.CURSE.get())) {
            event.setAmount(event.getAmount() * 0.5f);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || entity.isRemoved()) {
            return;
        }
        long gameTime = entity.level().getGameTime();

        EntityDebuffCapability debuffCap = EntityDebuffCapability.getOrNull(entity);
        if (debuffCap != null) {
            debuffCap.tick(entity);
        }
        UnrealityEnchantHelper.restoreExpiredOnEntity(entity, gameTime);

        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap != null) {
            if (entity.isAlive() && !cap.getTraitIds().isEmpty()) {
                TraitContext ctx = new TraitContext(entity, cap.level, cap, gameTime);
                for (String id : List.copyOf(cap.getTraitIds())) {
                    TraitDefinition def = TraitRegistry.get(id);
                    if (def == null || !def.isEnabled()) {
                        continue;
                    }
                    for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                        behavior.onTick(ctx);
                    }
                }
            }

            if (cap.isGuardianZombie && entity.isAlive() && entity instanceof Mob zombie) {
                tickGuardianZombie(zombie, cap);
            }
        }
    }

    private static void tickGuardianZombie(Mob zombie, MobTraitCapability cap) {
        if (!(zombie.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        zombie.setNoActionTime(zombie.getNoActionTime() + 2);

        if (zombie.isInWall()) {
            zombie.discard();
            return;
        }
        if (zombie.getTarget() == null || !zombie.getTarget().isAlive()) {
            zombie.discard();
            return;
        }
        Entity owner = null;
        if (cap.guardianOwnerUuid != null && !cap.guardianOwnerUuid.isEmpty()) {
            try {
                owner = serverLevel.getEntity(UUID.fromString(cap.guardianOwnerUuid));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (!(owner instanceof LivingEntity livingOwner) || !livingOwner.isAlive()
                || zombie.distanceToSqr(livingOwner) > 32.0 * 32.0) {
            zombie.discard();
            return;
        }

        if (zombie.tickCount - cap.guardianLastCheckTick >= 20) {
            double distMovedSq = zombie.distanceToSqr(cap.lastGuardianX, cap.lastGuardianY, cap.lastGuardianZ);
            if (cap.guardianLastCheckTick > 0
                    && distMovedSq < 0.01
                    && zombie.distanceToSqr(zombie.getTarget()) > 6.25) {
                cap.guardianStuckCounter++;
                if (cap.guardianStuckCounter >= 2) {
                    zombie.discard();
                    return;
                }
            } else {
                cap.guardianStuckCounter = 0;
            }
            cap.lastGuardianX = zombie.getX();
            cap.lastGuardianY = zombie.getY();
            cap.lastGuardianZ = zombie.getZ();
            cap.guardianLastCheckTick = zombie.tickCount;
        }
    }

    @SubscribeEvent
    public static void onMobEffectApplicable(MobEffectEvent.Applicable event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || handlingImmunityEffect) {
            return;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap == null || cap.getTraitIds().isEmpty()) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst == null) {
            return;
        }
        TraitEffectContext ctx = new TraitEffectContext(entity, cap.level, cap, inst);
        for (String id : List.copyOf(cap.getTraitIds())) {
            TraitDefinition def = TraitRegistry.get(id);
            if (def == null || !def.isEnabled()) {
                continue;
            }
            for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                behavior.onEffectApplicable(ctx);
            }
        }
        if (ctx.isDenied()) {
            event.setResult(Event.Result.DENY);
            MobEffectInstance replacement = ctx.getReplacement();
            if (replacement != null) {
                handlingImmunityEffect = true;
                try {
                    entity.addEffect(replacement);
                } finally {
                    handlingImmunityEffect = false;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || handlingCounterattack || handlingPierceDamage) {
            return;
        }
        DamageSource source = event.getSource();
        MobTraitCapability cap = MobTraitCapability.getOrNull(target);
        if (cap == null || cap.getTraitIds().isEmpty()) {
            return;
        }
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
        AttackerSnapshot inAttackerSnap = attacker != null ? getAttackerSnapshot(attacker) : null;
        long gameTime = target.level().getGameTime();
        TraitDamageContext ctx = new TraitDamageContext(
                target,
                attacker,
                cap.level,
                inAttackerSnap != null ? inAttackerSnap.level() : 0,
                cap,
                inAttackerSnap != null ? inAttackerSnap.traitIds() : Set.of(),
                source,
                event.getAmount(),
                gameTime
        );
        for (String id : List.copyOf(cap.getTraitIds())) {
            TraitDefinition def = TraitRegistry.get(id);
            if (def == null || !def.isEnabled()) {
                continue;
            }
            for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                behavior.onAttacked(ctx);
                if (ctx.isCanceled()) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    public static void executeCounterattack(LivingEntity target, LivingEntity attacker, MobTraitCapability cap, long gameTime) {
        executeCounterattack(target, attacker, cap, 3.0f, gameTime);
    }

    public static void executeCounterattack(LivingEntity target, LivingEntity attacker, @javax.annotation.Nullable MobTraitCapability cap, float amount, long gameTime) {
        if (handlingCounterattack) {
            return;
        }
        handlingCounterattack = true;
        try {
            attacker.hurt(target.damageSources().mobAttack(target), amount);
            AttackerSnapshot snapshot = cap != null
                    ? new AttackerSnapshot(cap.level, new LinkedHashSet<>(cap.getTraitIds()))
                    : getAttackerSnapshot(target);
            if (snapshot != null) {
                triggerOnHitTraits(target, snapshot, attacker, gameTime);
            }
        } finally {
            handlingCounterattack = false;
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        long gameTime = target.level().getGameTime();
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;

        // Defensive traits on target mob
        MobTraitCapability targetCap = MobTraitCapability.getOrNull(target);
        if (targetCap != null) {
            targetCap.lastDamageTick = gameTime;
            if (!targetCap.getTraitIds().isEmpty()) {
                AttackerSnapshot inAttackerSnap = attacker != null ? getAttackerSnapshot(attacker) : null;
                TraitDamageContext inCtx = new TraitDamageContext(
                        target,
                        attacker,
                        targetCap.level,
                        inAttackerSnap != null ? inAttackerSnap.level() : 0,
                        targetCap,
                        inAttackerSnap != null ? inAttackerSnap.traitIds() : Set.of(),
                        source,
                        event.getAmount(),
                        gameTime
                );
                for (String id : List.copyOf(targetCap.getTraitIds())) {
                    TraitDefinition def = TraitRegistry.get(id);
                    if (def == null || !def.isEnabled()) {
                        continue;
                    }
                    for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                        behavior.onIncomingHurt(inCtx);
                        if (inCtx.isCanceled()) {
                            event.setCanceled(true);
                            return;
                        }
                    }
                }
                event.setAmount(inCtx.getAmount());
            }
        }

        if (handlingPierceDamage) {
            return;
        }

        // Offensive traits from attacker mob (supports discarded Creepers via PersistentData fallback)
        if (attacker != null && MobTraitCapability.isHostileCandidate(attacker)) {
            AttackerSnapshot attackerSnap = getAttackerSnapshot(attacker);
            if (attackerSnap == null) {
                return;
            }

            if (needsLevelDamageScaling(attacker, source) && attackerSnap.level() > 0) {
                double mod = ModConfig.COMMON.statScalingModifier.get();
                if (mod > 0.0) {
                    double bonus = attackerSnap.level() * ModConfig.COMMON.damageBonusPerLevel.get() * mod;
                    event.setAmount((float) (event.getAmount() * (1.0 + bonus)));
                }
            }

            TraitDamageContext outCtx = new TraitDamageContext(
                    target,
                    attacker,
                    targetCap != null ? targetCap.level : 0,
                    attackerSnap.level(),
                    targetCap,
                    attackerSnap.traitIds(),
                    source,
                    event.getAmount(),
                    gameTime
            );
            for (String id : attackerSnap.traitIds()) {
                TraitDefinition def = TraitRegistry.get(id);
                if (def == null || !def.isEnabled()) {
                    continue;
                }
                for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                    behavior.onOutgoingHurt(outCtx);
                    if (outCtx.isCanceled()) {
                        event.setCanceled(true);
                        return;
                    }
                }
            }
            event.setAmount(outCtx.getAmount());

            if (!handlingCounterattack) {
                triggerOnHitTraits(attacker, attackerSnap, target, gameTime);
            }

            float armorPierce = outCtx.getArmorPierceRatio();
            float protPierce = outCtx.getProtectionPierceRatio();
            float totalPierce = Math.min(1.0f, armorPierce + protPierce);
            if (totalPierce > 0.0f) {
                float baseAmount = event.getAmount();
                event.setAmount(baseAmount * (1.0f - totalPierce));

                handlingPierceDamage = true;
                int prevInvul = target.invulnerableTime;
                try {
                    if (armorPierce > 0.0f) {
                        target.invulnerableTime = 0;
                        target.hurt(ModDamageTypes.armorPierce(target.level(), attacker), baseAmount * armorPierce);
                    }
                    if (protPierce > 0.0f) {
                        target.invulnerableTime = 0;
                        target.hurt(ModDamageTypes.protectionPierce(target.level(), attacker), baseAmount * protPierce);
                    }
                } finally {
                    target.invulnerableTime = prevInvul;
                    handlingPierceDamage = false;
                }
            }
        }
    }

    private static AttackerSnapshot getAttackerSnapshot(LivingEntity attacker) {
        MobTraitCapability cap = MobTraitCapability.getOrNull(attacker);
        if (cap != null) {
            return new AttackerSnapshot(cap.level, new LinkedHashSet<>(cap.getTraitIds()));
        }
        CompoundTag pdata = attacker.getPersistentData();
        if (pdata.contains("rohostility_lv")) {
            int lv = pdata.getInt("rohostility_lv");
            Set<String> traits = new LinkedHashSet<>();
            if (pdata.contains("rohostility_traits", Tag.TAG_LIST)) {
                ListTag list = pdata.getList("rohostility_traits", Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    String normalized = TraitRegistry.normalizeId(list.getString(i));
                    if (!normalized.isEmpty()) {
                        traits.add(normalized);
                    }
                }
            }
            return new AttackerSnapshot(lv, traits);
        }
        return null;
    }

    private static void triggerOnHitTraits(LivingEntity attacker, AttackerSnapshot snap, LivingEntity target, long gameTime) {
        if (snap.traitIds().isEmpty()) {
            return;
        }
        TraitHitContext ctx = new TraitHitContext(attacker, target, snap.level(), snap.traitIds(), gameTime);
        for (String id : snap.traitIds()) {
            TraitDefinition def = TraitRegistry.get(id);
            if (def == null || !def.isEnabled()) {
                continue;
            }
            for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                behavior.onDealDamage(ctx);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeathRevive(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        MobTraitCapability cap = MobTraitCapability.getOrNull(entity);
        if (cap != null && !cap.getTraitIds().isEmpty()) {
            TraitDeathContext ctx = new TraitDeathContext(entity, cap.level, cap, event.getSource());
            for (String id : List.copyOf(cap.getTraitIds())) {
                TraitDefinition def = TraitRegistry.get(id);
                if (def == null || !def.isEnabled()) {
                    continue;
                }
                for (TraitBehavior behavior : def.getEffectiveBehaviors()) {
                    behavior.onDeath(ctx);
                    if (ctx.isCanceled()) {
                        event.setCanceled(true);
                        return;
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeathFinalize(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }

        EntityDebuffCapability debuffCap = EntityDebuffCapability.getOrNull(entity);
        if (debuffCap != null) {
            debuffCap.clearAll(entity);
        }

        MobTraitCapability mobCap = MobTraitCapability.getOrNull(entity);
        if (mobCap != null && event.getSource().getEntity() instanceof ServerPlayer killer) {
            PlayerDifficultyCapability playerCap = PlayerDifficultyCapability.get(killer);
            if (playerCap.isUnlocked()) {
                playerCap.addKillCredit(killer, mobCap.level);
            }
        }
    }

    public static boolean needsLevelDamageScaling(LivingEntity attacker, DamageSource source) {
        if (attacker == null) {
            return false;
        }
        if (attacker.getAttribute(Attributes.ATTACK_DAMAGE) == null) {
            return true;
        }
        if (source.getDirectEntity() != attacker) {
            return true;
        }
        return !(source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypes.PLAYER_ATTACK));
    }
}
