package com.oceanscenery.zenith.util;

import com.oceanscenery.agent.ZenithAgentCallback;
import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.event.CapabilitiesHandler;
import com.oceanscenery.zenith.event.ServerEvents;
import com.oceanscenery.zenith.event.ServerTickTask;
import com.oceanscenery.zenith.hooks.Hooks;
import com.oceanscenery.zenith.mixin.accessor.*;
import com.oceanscenery.zenith.mixin_extension.IZenithEntityExtension;
import com.oceanscenery.zenith.mod_class.ZenithDamageSource;
import com.oceanscenery.zenith.mod_class.capabilities.cap_interface.IZenithHealthMark;
import com.oceanscenery.zenith.mod_class.entity.ZenithProjectile;
import com.oceanscenery.zenith.mod_class.saved_data.RemovedEntitiesData;
import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.registry.ZenithItems;
import com.oceanscenery.zenith.server.ZenithNetworkHandler;
import com.oceanscenery.zenith.util.entity.EntityUtil;
import com.oceanscenery.zenith.util.entity.ForcedLoot;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraftforge.entity.PartEntity;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class DamageHandler {
    private static final ThreadLocal<Boolean> inMethod = ThreadLocal.withInitial(() -> false);

    public static final AttackFilter DEFAULT_FILTER = (attacker, victim, weapon) -> {
        if (weapon == null || attacker == null || victim == null) {
            return false;
        }
        Entity target = victim instanceof PartEntity<?> part && part.getParent() != null ? part.getParent() : victim;
        boolean markedForRemoval = !(target instanceof Player) &&
            (IZenithEntityExtension.of(victim).zenith$isAllReturn()
                || (target != victim && IZenithEntityExtension.of(target).zenith$isAllReturn())
        );
        if (markedForRemoval && !ConfigUtil.forceRemoval()) {
            return false;
        }
        if (weapon.is(ZenithItems.ZENITH.get())) {
            if (victim instanceof ZenithProjectile) {
                return false;
            }
            if (markedForRemoval) {
                return true;
            }
            if ((victim instanceof ItemEntity || victim instanceof ExperienceOrb) && !ZenithConfigs.ZENITH_CONFIG.enable_attack_item.get()) {
                return false;
            }
            int atk = ItemUtil.getAttackMode(weapon);
            if (!victim.isAttackable() && atk != 2) {
                return false;
            }
            if (!(victim instanceof LivingEntity) && !(atk > 0)) {
                return false;
            }
            if (victim instanceof ArmorStand && atk != 2) {
                return false;
            }
            if (!CapabilitiesHandler.checkCanAttack(attacker, victim)) {
                return false;
            }
            return true;
        }
        return false;
    };

    public interface AttackFilter {
        boolean canAttack(Entity attacker, Entity victim, ItemStack weapon);
    }

    public static class VictimRecord {
        public VictimRecord(float health, float damage, float extra) {
            expectedDamage = damage;
            extraDamage = extra;
            initialHealth = health;
        }

        public float extraDamage = 0f;
        public float expectedDamage = 0f;
        public float initialHealth;
    }

    public static void addLivingVictim(LivingEntity livingVictim, float currDamage) {
        addLivingVictim(livingVictim, currDamage, 0f);
    }

    public static void addLivingVictim(LivingEntity livingVictim, float currDamage, float extraDamage) {
        if (StaticCollections.checkedVictims.containsKey(livingVictim)) {
            VictimRecord rec = StaticCollections.checkedVictims.get(livingVictim);
            rec.expectedDamage += currDamage;
            rec.extraDamage += extraDamage;

        } else {
            StaticCollections.checkedVictims.put(livingVictim, new VictimRecord(livingVictim.getHealth(), currDamage, extraDamage));
        }
    }

    private static boolean applyDamageAmount(Entity victim, ZenithDamageSource source, float damage, ItemStack weapon, float scale) {
        if (inMethod.get()) {
            return false;
        }
        inMethod.set(true);
        try {
            if (victim == null) {
                return false;
            }
            if (ConfigUtil.forceRemoval()) {
                if (!(victim instanceof Player) && IZenithEntityExtension.of(victim).zenith$isAllReturn()) {
                    tryRemove(victim);
                    return true;
                } else if (victim instanceof PartEntity<?> part && part.getParent() != null
                    && !(part.getParent() instanceof Player)
                    && IZenithEntityExtension.of(part.getParent()).zenith$isAllReturn()) {
                    tryRemove(part.getParent());
                    return true;
                } else if (!(victim instanceof LivingEntity) && !(victim instanceof PartEntity<?>)) {
                    tryRemove(victim);
                    return true;
                }
            }

            StaticCollections.CURRENT_DAMAGED_ENTITY.get().clear();
            Entity attacker = source.getEntity();

            if (attacker == null || !(attacker.level() instanceof ServerLevel)) {
                return false;
            }
            if (attacker instanceof LivingEntity livingAttacker) {
                EnchantmentHelper.doPostHurtEffects(livingAttacker, victim);
                EnchantmentHelper.doPostDamageEffects(livingAttacker, victim);
            }
            if (victim instanceof LivingEntity living) {
                damage += EnchantmentHelper.getDamageBonus(weapon, living.getMobType());
            }
            damage = damage * (float) (Math.min(ConfigUtil.rangedFactor() * ((TheZenithMod.TERRA_LOADED && ZenithConfigs.ZENITH_CONFIG.enable_terra_damage_modifier.get()) ? 10 : 1), 1)) * scale;
            victim.invulnerableTime = 0;

            StaticCollections.checkedVictims.clear();

            IZenithHealthMark mark = CapabilitiesHandler.getHealth(victim);
            if (victim instanceof LivingEntity living) {
                if (mark != null && !mark.valid(living)) {
                    float value = living.getHealth();
                    if (Float.isNaN(value) || Float.isInfinite(value)) {
                        value = -1f;
                    }
                    CapabilitiesHandler.setHealth(living, value);
                }
            }

            CapabilitiesHandler.setHitByZenith(victim, origin -> true);
            victim.hurt(source.setDamage(damage), damage);

            if (victim instanceof LivingEntity livingVictim && !StaticCollections.checkedVictims.containsKey(livingVictim)) {
                try {
                    var damageMark = CapabilitiesHandler.getMark(livingVictim);
                    if (damageMark != null || ConfigUtil.forceRemoval()) {
                        float extra = damageMark == null ? 0f
                            : Optional.ofNullable(damageMark.getMap().remove(attacker.getUUID())).orElse(0f);
                        addLivingVictim(livingVictim, damage + ConfigUtil.healthPercentage() * livingVictim.getMaxHealth(), extra);
                    }
                } catch (Exception e) {
                    TheZenithMod.LOGGER.error("Capability registered error", e);
                }
            }

            for (Map.Entry<LivingEntity, VictimRecord> current : new ArrayList<>(StaticCollections.checkedVictims.entrySet())) {
                float factor = (float) ConfigUtil.ensuredDamageFor(current.getKey());

                LivingEntity currVictim = current.getKey();
                VictimRecord currRecord = current.getValue();
                float realDamage = currRecord.initialHealth - currVictim.getHealth();
                float expectedDamage = currRecord.expectedDamage * factor + currRecord.extraDamage;

                if (realDamage < expectedDamage) {
                    setHealthAndHurt(currVictim, currRecord.initialHealth - expectedDamage, source);
                } else {
                    setHealthAndHurt(currVictim, currVictim.getHealth() - 0.1f, source);
                }
            }

            StaticCollections.checkedVictims.clear();

            victim.invulnerableTime = 0;
            return true;
        } finally {
            inMethod.set(false);
            StaticCollections.CURRENT_DAMAGED_ENTITY.get().clear();
        }
    }

    public static boolean applyDamage(ZenithProjectile projectile, Entity victim, @NotNull ItemStack weapon, float scale, AttackFilter filter) {
        if (!projectile.level().isClientSide()) {
            float damage = projectile.getDamage();
            Entity attacker = projectile.getOwner();
            ZenithDamageSource source;

            if (!filter.canAttack(attacker, victim, weapon)) {
                return false;
            }

            source = ZenithDamageSource.getRightSource(
                Optional.ofNullable(attacker).orElse(projectile),
                filter, weapon
            );
            return applyDamageAmount(victim, source, damage, weapon, scale);
        }
        return false;
    }

    public static boolean applyDamage(ZenithProjectile projectile, Entity victim, @NotNull ItemStack weapon, float scale) {
        return applyDamage(projectile, victim, weapon, scale, DEFAULT_FILTER);
    }

    public static boolean applyDirectDamage(@NotNull Entity attacker, Entity victim, ItemStack weapon, float scale, float damage, AttackFilter filter) {
        if (!attacker.level().isClientSide()) {
            ZenithDamageSource source;

            if (!filter.canAttack(attacker, victim, weapon)) {
                return false;
            }

            source = ZenithDamageSource.getRightSource(attacker, filter, weapon);
            return applyDamageAmount(victim, source, damage, weapon, scale);
        }
        return false;
    }

    public static boolean applyDirectDamage(@NotNull Entity attacker, Entity victim, ItemStack weapon, float scale, float damage) {
        return applyDirectDamage(attacker, victim, weapon, scale, damage, DEFAULT_FILTER);
    }

    public static void setHealthAndHurt(LivingEntity livingVictim, float health, DamageSource source) {
        Entity attacker = source.getEntity();
        float prevCheckedHealth = livingVictim.getHealth();
        if (attacker instanceof Player player) {
            livingVictim.setLastHurtByPlayer(player);
        } else if (attacker instanceof LivingEntity livingAttacker) {
            livingVictim.setLastHurtByMob(livingAttacker);
        }
        float damage = livingVictim.getHealth() - health;
        livingVictim.getCombatTracker().recordDamage(source, damage);
        attacker.level().broadcastDamageEvent(livingVictim, source);

        SynchedEntityData data = ((EntityAccessor) livingVictim).getRealEntityData();
        EntityDataAccessor<Float> healthId = LivingEntityAccessor.getHealthId();

        boolean shouldCheck = false;
        IZenithHealthMark healthMark = CapabilitiesHandler.getHealth(livingVictim);
        if (data.get(healthId) > 0f || livingVictim.getHealth() > 0f || (healthMark != null && healthMark.value() > 0f)) {
            shouldCheck = true;
        }

        if (!StaticCollections.CURRENT_DAMAGED_ENTITY.get().contains(livingVictim)) {
            livingVictim.setHealth(health);
            if (CapabilitiesHandler.getHealth(livingVictim) != null) {
                CapabilitiesHandler.setHealth(livingVictim, health);
            }
        }
        float postCheckedHealth = livingVictim.getHealth();

        if (stateMismatch(livingVictim)) {
            ZenithAgentCallback.onMismatch(livingVictim.getClass());
        }

        boolean forceRemoval = StaticCollections.CURRENT_DAMAGED_ENTITY.get().contains(livingVictim) ?
            true : ConfigUtil.redirectDamageAction(livingVictim, prevCheckedHealth, postCheckedHealth, damage, source);

        if (shouldCheck && livingVictim.level() instanceof ServerLevel serverLevel) {
            checkDeath(livingVictim, serverLevel, source);
        }
        if (forceRemoval) {
            deathProcess(livingVictim, source);
        }
    }

    public static boolean decideDeath(
        LivingEntity livingVictim, float prevCheckedHealth,
        float postCheckedHealth, float damage, DamageSource source) {
        if (postCheckedHealth >= prevCheckedHealth && !livingVictim.isDeadOrDying()) {
            return true;
        } else if (livingVictim.isDeadOrDying() || livingVictim.getHealth() <= 0f) {
            return true;
        }
        return false;
    }

    public static void deathProcess(LivingEntity livingVictim, DamageSource source) {
        var state = IZenithEntityExtension.of(livingVictim);
        if (!ConfigUtil.forceRemoval() || state.zenith$inRemoval() || state.zenith$isAllReturn()
            || !(livingVictim.level() instanceof ServerLevel level)) {
            return;
        }

        state.zenith$setInRemoval(true);
        try {
            if (!(livingVictim instanceof Player)
                && !RemovedEntitiesData.record(level, state.zenith$rawId())) {
                return;
            }

            try {
                finishDeath(livingVictim, source);
            } finally {
                finishRemoval(livingVictim);
            }
        } finally {
            state.zenith$setInRemoval(false);
        }
    }

    private static void tryRemove(Entity entity) {
        if (entity == null || (entity instanceof ZenithProjectile) || !(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        var state = IZenithEntityExtension.of(entity);
        if(state.zenith$inRemoval()){
            return;
        }
        state.zenith$setInRemoval(true);
        try {
            if (!(entity instanceof Player)) {
                UUID rawId = state.zenith$rawId();
                if (rawId != null) {
                    RemovedEntitiesData.record(serverLevel, rawId);
                }
                finishRemoval(entity);
            }
        } catch (Exception e) {
            TheZenithMod.LOGGER.debug("Forced removal failed for {}", entity, e);
        } finally {
            state.zenith$setInRemoval(false);
        }
    }

    private static void finishRemoval(Entity victim) {
        if (victim instanceof Player) {
            EntityUtil.remove(victim);
            return;
        }
        try {
            ZenithNetworkHandler.syncForcedRemoval(victim);
        } finally {
            try {
                try {
                    var server = (ServerLevelAccessor) victim.level();
                    var manager = (PersistentEntitySectionManagerAccessor) server.zenith$getEntityManager();
                    ServerEvents.registrations.begin(victim, IZenithEntityExtension.of(victim).zenith$rawId(),
                        server.zenith$getEntityTickList(), manager.zenith$getVisibleEntityStorage(), manager.zenith$getSectionStorage()
                    );
                } finally {
                    EntityUtil.remove(victim);
                }
            } finally {
                IZenithEntityExtension.of(victim).zenith$setAllReturn(true);
            }
        }
    }

    private static void finishDeath(LivingEntity livingVictim, DamageSource source) {
        if (livingVictim.level() instanceof ServerLevel serverLevel) {
            if (!(livingVictim instanceof ServerPlayer sp) || !sp.isSpectator()) {
                ForcedLoot.drop(livingVictim, source);
            }
        }

        if (!(livingVictim instanceof ServerPlayer)) {
            LivingEntity killer = livingVictim.getKillCredit();
            if (killer != null) {
                killer.awardKillScore(livingVictim, ((LivingEntityAccessor) livingVictim).zenith$getDeathScore(), source);
            }
            if (livingVictim.isSleeping()) {
                livingVictim.stopSleeping();
            }
            livingVictim.stopUsingItem();
            ((LivingEntityAccessor) livingVictim).setDead(true);
            if (livingVictim.level() instanceof ServerLevel serverLevel) {
                if (source.getEntity() == null || source.getEntity().killedEntity(serverLevel, livingVictim)) {
                    livingVictim.gameEvent(GameEvent.ENTITY_DIE);
                }
                serverLevel.broadcastEntityEvent(livingVictim, (byte) 3);
            }
        }

        if (livingVictim instanceof ServerPlayer serverPlayer) {
            serverPlayer.gameEvent(GameEvent.ENTITY_DIE);

            ((PlayerAccessor) serverPlayer).zenith$removeEntitiesOnShoulder();
            if (serverPlayer.level().getGameRules().getBoolean(GameRules.RULE_FORGIVE_DEAD_PLAYERS)) {
                ((ServerPlayerAccessor) serverPlayer).zenith$tellNeutralMobsThatIDied();
            }

            serverPlayer.getScoreboard().forAllObjectives(
                ObjectiveCriteria.DEATH_COUNT, serverPlayer.getScoreboardName(), Score::increment
            );
            LivingEntity livingentity = serverPlayer.getKillCredit();
            if (livingentity != null) {
                serverPlayer.awardStat(Stats.ENTITY_KILLED_BY.get(livingentity.getType()));
                livingentity.awardKillScore(
                    serverPlayer, ((LivingEntityAccessor) serverPlayer).zenith$getDeathScore(), source
                );
            }

            serverPlayer.level().broadcastEntityEvent(serverPlayer, (byte) 3);
            serverPlayer.awardStat(Stats.DEATHS);
            serverPlayer.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_DEATH));
            serverPlayer.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
            serverPlayer.clearFire();
            serverPlayer.setTicksFrozen(0);
            serverPlayer.setSharedFlagOnFire(false);
            serverPlayer.getCombatTracker().recheckStatus();
            serverPlayer.setLastDeathLocation(
                Optional.of(GlobalPos.of(serverPlayer.level().dimension(), serverPlayer.blockPosition()))
            );
        }

    }

    public static void checkDeath(LivingEntity livingEntity, ServerLevel serverLevel, DamageSource source) {
        if (IZenithEntityExtension.of(livingEntity).zenith$isAllReturn()) {
            return;
        }
        SynchedEntityData data = ((EntityAccessor) livingEntity).getRealEntityData();
        EntityDataAccessor<Float> healthId = LivingEntityAccessor.getHealthId();

        IZenithHealthMark healthMark = CapabilitiesHandler.getHealth(livingEntity);
        if ((data.get(healthId) <= 0f || livingEntity.getHealth() <= 0f
            || (healthMark != null && healthMark.value() <= 0f)) && !livingEntity.isRemoved()) {
            if (!((LivingEntityAccessor) livingEntity).callCheckTotemDeathProtection(source)) {
                livingEntity.die(source);
                int time = Hooks.SPECIAL_TIME.apply(livingEntity).orElse(30);
                if (time < 1000 && !ConfigUtil.forceRemoval()) {
                    StaticCollections.taskList.add(
                        new ServerTickTask(
                            time + 1, () -> {
                            if (livingEntity.isRemoved()) {
                                return;
                            }
                            EntityUtil.commonRemove(livingEntity, Entity.RemovalReason.KILLED);
                        }
                        )
                    );
                }
                ((LivingEntityAccessor) livingEntity).setDead(true);
            } else {
                CapabilitiesHandler.setHealth(livingEntity, Math.min(20f, livingEntity.getMaxHealth()));
                livingEntity.setHealth(20f);
            }
        }
    }

    private static boolean stateMismatch(LivingEntity living) {
        IZenithHealthMark mark = CapabilitiesHandler.getHealth(living);
        if (mark != null && mark.valid(living)) {
            if (Float.compare(living.getHealth(), Math.max(0f, mark.value())) != 0) {
                return true;
            }
            float real = Math.max(0f, mark.value());
            if (real <= 0f && (living.isAlive() || !living.isDeadOrDying())) {
                return true;
            }
        }
        return false;
    }
}
