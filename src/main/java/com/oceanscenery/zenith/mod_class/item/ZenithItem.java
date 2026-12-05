package com.oceanscenery.zenith.mod_class.item;

import com.oceanscenery.zenith.event.ServerTickTask;
import com.oceanscenery.zenith.mod_class.data_component.AttackMode;
import com.oceanscenery.zenith.mod_class.data_component.Distance;
import com.oceanscenery.zenith.mod_class.data_component.LastUseTime;
import com.oceanscenery.zenith.mod_class.entity.ZenithProjectile;
import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.registry.ZenithDataComponents;
import com.oceanscenery.zenith.registry.ZenithEntities;
import com.oceanscenery.zenith.registry.ZenithItems;
import com.oceanscenery.zenith.util.*;
import com.oceanscenery.zenith.util.DamageHandler.AttackFilter;
import com.oceanscenery.zenith.util.scanner.EntityRegistrations;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

public class ZenithItem extends Item {
    public static final int TYPE_AMOUNT = 21;
    public static final int USE_INTERVAL = 4;
    public static final Random random = new Random();

    public ZenithItem(Properties properties) {
        super(properties);
    }

    public static Tool createToolProperties() {
        return new Tool(List.of(), 1.0F, 0);
    }

    @Override
    public @NotNull ItemAttributeModifiers getDefaultAttributeModifiers(@NotNull ItemStack stack) {
        return ConfigUtil.defaultAttributeModifiersByConfig();
    }

    @Override
    public boolean canAttackBlock(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity entity) {
        return 0;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        if (stack.get(ZenithDataComponents.DISTANCE) == null) {
            stack.set(ZenithDataComponents.DISTANCE, new Distance(20));
        }
        if (stack.get(ZenithDataComponents.ATTACK_MODE) == null) {
            stack.set(ZenithDataComponents.ATTACK_MODE, AttackMode.LIVING_ENTITY);
        }
        double dist = Optional.ofNullable(stack.get(ZenithDataComponents.DISTANCE))
            .map(Distance::dist).orElse(20d);
        String atk = Optional.ofNullable(stack.get(ZenithDataComponents.ATTACK_MODE))
            .map(AttackMode::entityMode).orElse("living_entity");
        tooltipComponents.add(Component.translatable("the_zenith_sword.item.distance.tooltip_pre").append(":" + dist));
        tooltipComponents.add(Component.translatable("the_zenith_sword.item.distance.tooltip_post"));
        tooltipComponents.add(Component.translatable("the_zenith_sword.item.attack_mode.tooltip_pre").append(":" + atk));
        tooltipComponents.add(Component.translatable("the_zenith_sword.item.attack_mode.tooltip_post"));
    }

    @Override
    public @NotNull InteractionResult useOn(@NotNull UseOnContext context) {
        return InteractionResult.PASS;
    }

    public boolean canAttack(@NotNull ItemStack usedItem, @NotNull LivingEntity attacker) {
        if (!attacker.level().isClientSide()) {
            LastUseTime lastUseTime = usedItem.get(ZenithDataComponents.LAST_USE_TIME);
            if (lastUseTime == null) {
                return true;
            }
            long lastTick = lastUseTime.tickTime();
            long thisTick = attacker.level().getGameTime();
            return thisTick >= lastTick + USE_INTERVAL || thisTick < lastTick;
        }
        return false;
    }

    public void attack(@NotNull ItemStack usedItem, LivingEntity attacker, Level level, InteractionHand hand) {
        this.attack(usedItem, attacker, level, hand, DamageHandler.DEFAULT_FILTER);
    }

    public void attack(@NotNull ItemStack usedItem, LivingEntity attacker, Level level, InteractionHand hand, AttackFilter filter) {
        if (this.canAttack(usedItem, attacker)) {
            attacker.swing(hand, true);
            usedItem.set(ZenithDataComponents.LAST_USE_TIME, new LastUseTime(level.getGameTime()));
            Vector3[] relative = Vector3.getReferFromAngle(attacker.getXRot(), attacker.getYRot());
            Vec3 initial = new Vector3(0, 0, 100).VecInNewRefer(relative, Vector3.WORLD).toVec3();
            double distance;
            AABB box = new AABB(attacker.getEyePosition().add(initial.normalize().multiply(-1, -1, -1)), attacker.getEyePosition().add(initial)).inflate(1);
            List<Entity> list = level.getEntitiesOfClass(Entity.class, box, entity -> !(entity instanceof ZenithProjectile) && !entity.is(attacker));
            double farest = -1, nearest = 200;
            ArrayList<Entity> victim = new ArrayList<>();

            if (!level.isClientSide) {
                EntityRegistrations.appendStaticEntities(level, box, list);
            }
            for (Entity entity : list) {
                AABB aabb = entity.getBoundingBox().inflate(2);
                if (aabb.clip(attacker.getEyePosition(), attacker.getEyePosition().add(initial)).isPresent()) {
                    if (DamageHandler.DEFAULT_FILTER.canAttack(attacker, entity, usedItem)) {
                        victim.add(entity);
                        Vec3 hitPos = entity.getBoundingBox().getCenter();
                        farest = Math.max(farest, hitPos.distanceTo(attacker.getEyePosition()));
                        nearest = Math.min(nearest, hitPos.distanceTo(attacker.getEyePosition()));
                    }
                }
            }
            double dist;
            if (usedItem.get(ZenithDataComponents.DISTANCE) == null) {
                usedItem.set(ZenithDataComponents.DISTANCE, new Distance(20));
                dist = 20;
            } else {
                dist = usedItem.get(ZenithDataComponents.DISTANCE).dist();
            }

            if (ZenithConfigs.ZENITH_CONFIG.sort_farest.get()) {
                distance = farest < 0 ? dist : farest;
            } else {
                distance = nearest > 150 ? dist : nearest;
            }

            if (distance < 8) {
                distance = 8;
            }

            distance += 1;

            for (Entity entity : victim) {
                DamageHandler.applyDirectDamage(attacker, entity, usedItem, 3, (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE));
            }

            int type1 = random.nextInt(1, TYPE_AMOUNT);
            int type2 = random.nextInt(1, TYPE_AMOUNT);

            this.addEntity(level, attacker, usedItem, distance, 0, filter);
            double finalDistance = distance;
            StaticCollections.taskList.add(new ServerTickTask(
                2,
                () -> this.addEntity(level, attacker, usedItem, finalDistance, type1, filter)
            ));
            StaticCollections.taskList.add(new ServerTickTask(
                4,
                () -> this.addEntity(level, attacker, usedItem, finalDistance, type2, filter)
            ));
        }
    }

    public void attackWithTarget(ItemStack usedItem, LivingEntity attacker, Entity target, Level level, InteractionHand hand, AttackFilter filter) {
        if (this.canAttack(usedItem, attacker)) {
            double distance = target.getBoundingBox().getCenter().distanceTo(attacker.getEyePosition());
            if (distance > 100) {
                return;
            }

            attacker.swing(hand, true);
            usedItem.set(ZenithDataComponents.LAST_USE_TIME, new LastUseTime(attacker.level().getGameTime()));
            Vector3[] relative = Vector3.getReferFromVec(
                Vector3.of(target.getBoundingBox().getCenter().subtract(attacker.getEyePosition()))
            );
            Vec3 initial = new Vector3(0, 0, 100).VecInNewRefer(relative, Vector3.WORLD).toVec3();
            AABB box = new AABB(attacker.getEyePosition().add(initial.normalize().multiply(-1, -1, -1)), attacker.getEyePosition().add(initial)).inflate(1);
            List<Entity> list = new ArrayList<>(level.getEntitiesOfClass(Entity.class, box,
                entity -> !(entity instanceof ZenithProjectile) && !entity.is(attacker)));
            if (!level.isClientSide) {
                EntityRegistrations.appendStaticEntities(level, box, list);
            }
            ArrayList<Entity> victim = new ArrayList<>();

            for (Entity entity : list) {
                AABB aabb = entity.getBoundingBox().inflate(2);
                if (aabb.clip(attacker.getEyePosition(), attacker.getEyePosition().add(initial)).isPresent()) {
                    if (filter.canAttack(attacker, entity, usedItem)) {
                        victim.add(entity);
                    }
                }
            }

            if (distance < 8) {
                distance = 8;
            }

            distance += 1;

            for (Entity entity : victim) {
                DamageHandler.applyDirectDamage(attacker, entity, usedItem, 3, (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE));
            }

            int type1 = random.nextInt(1, TYPE_AMOUNT);
            int type2 = random.nextInt(1, TYPE_AMOUNT);

            this.addEntity(level, attacker, target, usedItem, distance, 0, filter);
            double finalDistance = distance;
            StaticCollections.taskList.add(new ServerTickTask(
                2,
                () -> this.addEntity(level, attacker, target, usedItem, finalDistance, type1, filter)
            ));
            StaticCollections.taskList.add(new ServerTickTask(
                4,
                () -> this.addEntity(level, attacker, target, usedItem, finalDistance, type2, filter)
            ));
        }
    }

    public void addEntity(Level level, LivingEntity livingEntity, ItemStack stack, double distance, int type, AttackFilter filter) {
        if (!level.isClientSide && stack.is(ZenithItems.ZENITH.get())) {
            ZenithProjectile zenith = new ZenithProjectile(
                ZenithEntities.ZENITH_PROJECTILE.get(),
                level,
                livingEntity,
                false,
                Math.toRadians(random.nextFloat() * 360),
                type,
                distance,
                stack
            );
            zenith.setFilter(filter);
            Vector3[] reference = Vector3.getReferFromAngle(livingEntity.getXRot(), livingEntity.getYRot());

            zenith.setPos(new Vector3(0, 0, -1).VecInNewRefer(
                reference,
                Vector3.WORLD
            ).toVec3().add(livingEntity.getEyePosition()));
            zenith.setDamage((float) livingEntity.getAttributeValue(Attributes.ATTACK_DAMAGE));

            level.addFreshEntity(zenith);
        }
    }

    public void addEntity(Level level, LivingEntity attacker, Entity target, ItemStack stack, double distance, int type, AttackFilter filter) {
        if (level.isClientSide || !stack.is(ZenithItems.ZENITH.get())) {
            return;
        }

        ZenithProjectile zenith = new ZenithProjectile(
            ZenithEntities.ZENITH_PROJECTILE.get(),
            level,
            attacker,
            false,
            Math.toRadians(random.nextFloat() * 360),
            type,
            distance,
            stack
        );
        zenith.setFilter(filter);

        Vec3 aimDirection = target.getBoundingBox().getCenter().subtract(attacker.getEyePosition());
        Vector3[] ref = Vector3.getReferFromVec(Vector3.of(aimDirection));
        zenith.setPos(
            new Vector3(0, 0, -1).VecInNewRefer(
                ref, Vector3.WORLD
            ).toVec3().add(attacker.getEyePosition())
        );
        zenith.setIniRot(PosUtil.rotationFromDirection(aimDirection));
        zenith.setDamage((float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE));

        level.addFreshEntity(zenith);
    }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        stack.set(ZenithDataComponents.ATTACK_MODE, AttackMode.LIVING_ENTITY);
        stack.set(ZenithDataComponents.DISTANCE, new Distance(20));
        stack.set(ZenithDataComponents.LAST_USE_TIME, new LastUseTime(0));
        return stack;
    }

    public @NotNull ItemStack instanceOf(int distance, AttackMode attackMode) {
        ItemStack stack = new ItemStack(this);
        if (distance % 20 != 0 || distance <= 0 || distance > 100) {
            distance = 20;
        }
        stack.set(ZenithDataComponents.LAST_USE_TIME, new LastUseTime(0));
        stack.set(ZenithDataComponents.DISTANCE, new Distance(distance));
        stack.set(ZenithDataComponents.ATTACK_MODE, attackMode);
        return stack;
    }

    @Override
    public boolean isEnchantable(@NotNull ItemStack stack) {
        if (!ObjectUtil.checkNonNull(stack)) {
            return false;
        }
        return stack.getItem() instanceof ZenithItem;
    }

    @Override
    public int getEnchantmentValue(@NotNull ItemStack stack) {
        if (!ObjectUtil.checkNonNull(stack)) {
            return 0;
        }
        return stack.getItem() instanceof ZenithItem ? 50 : 0;
    }
}
