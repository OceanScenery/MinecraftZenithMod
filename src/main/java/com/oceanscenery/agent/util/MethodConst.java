package com.oceanscenery.agent.util;

import com.oceanscenery.agent.util.MethodData.ParamType;

import static com.oceanscenery.agent.util.MethodConst.ClassName.*;

public interface MethodConst {
    interface ClassName {
        String OBJECT = "java/lang/Object";
        String LIVING_ENTITY = "net/minecraft/world/entity/LivingEntity";
        String ENTITY = "net/minecraft/world/entity/Entity";
        String REMOVAL_REASON = "net/minecraft/world/entity/Entity$RemovalReason";
        String DAMAGE_SOURCE = "net/minecraft/world/damagesource/DamageSource";
        String SERVER_LEVEL = "net/minecraft/server/level/ServerLevel";
        String INSTRUMENTATION_IMPL = "sun/instrument/InstrumentationImpl";
        String MODULE = "java/lang/Module";
        String CLASS_LOADER = "java/lang/ClassLoader";
        String STRING = "java/lang/String";
        String CLASS = "java/lang/Class";
        String PROTECTION_DOMAIN = "java/security/ProtectionDomain";
        String TRANSFORMER_MANAGER = "sun/instrument/TransformerManager";
        String HOOKS = "com/oceanscenery/zenith/hooks/Hooks";
        String FORCED_LOOT = "com/oceanscenery/zenith/util/entity/ForcedLoot";
        String ENTITY_MARK_HOOK = "com/oceanscenery/zenith/hooks/EntityMarkHook";
        String I_ZENITH_ENTITY_EXTENSION = "com/oceanscenery/zenith/mixin_extension/IZenithEntityExtension";
    }

    interface FieldName {
        String DEATH_TIME_NAME = "deathTime";
        String DEATH_TIME_SRG_NAME = "f_20919_";
    }

    interface MethodDatas {
        MethodData TICK_DEATH = MethodData.of(
            LIVING_ENTITY, "tickDeath", "m_6153_",
            ParamType.of(ParamType.VOID)
        );
        MethodData REMOVE = MethodData.of(
            ENTITY, "remove", "m_142687_",
            ParamType.of(ParamType.ofClass(REMOVAL_REASON), ParamType.VOID)
        );
        MethodData SET_REMOVED = MethodData.of(
            ENTITY, "setRemoved", "m_142467_",
            ParamType.of(ParamType.ofClass(REMOVAL_REASON), ParamType.VOID)
        );
        MethodData KILL = MethodData.of(
            ENTITY, "kill", "m_6074_",
            ParamType.of(ParamType.ofClass(SERVER_LEVEL), ParamType.VOID)
        );
        MethodData DISCARD = MethodData.of(
            ENTITY, "discard", "m_146870_",
            ParamType.of(ParamType.VOID)
        );
        MethodData DIE = MethodData.of(
            LIVING_ENTITY, "die", "m_6667_",
            ParamType.of(ParamType.ofClass(DAMAGE_SOURCE), ParamType.VOID)
        );
        MethodData DROP_ALL_DEATH_LOOT = MethodData.of(
            LIVING_ENTITY, "dropAllDeathLoot", "m_6668_",
            ParamType.of(ParamType.ofClass(SERVER_LEVEL), ParamType.ofClass(DAMAGE_SOURCE), ParamType.VOID)
        );
        MethodData DROP_CUSTOM_LOOT = MethodData.of(
            LIVING_ENTITY, "dropCustomDeathLoot", "m_7472_",
            ParamType.of(ParamType.ofClass(SERVER_LEVEL), ParamType.ofClass(DAMAGE_SOURCE), ParamType.BOOL, ParamType.VOID)
        );
        //sun.instrument.InstrumentationImpl.transform
        MethodData INST_TRANSFORM = MethodData.of(
            INSTRUMENTATION_IMPL, "transform", "transform",
            ParamType.of(
                ParamType.ofClass(MODULE), ParamType.ofClass(CLASS_LOADER), ParamType.ofClass(STRING),
                ParamType.ofClass(CLASS), ParamType.ofClass(PROTECTION_DOMAIN), ParamType.ofArray(ParamType.BYTE),
                ParamType.BOOL, ParamType.ofArray(ParamType.BYTE)
            )
        );
        MethodData TRANS_MANAGER_TRANSFORM = MethodData.of(
            TRANSFORMER_MANAGER, "transform", "transform",
            ParamType.of(
                ParamType.ofClass(MODULE), ParamType.ofClass(CLASS_LOADER), ParamType.ofClass(STRING),
                ParamType.ofClass(CLASS), ParamType.ofClass(PROTECTION_DOMAIN), ParamType.ofArray(ParamType.BYTE),
                ParamType.ofArray(ParamType.BYTE)
            )
        );
        MethodData HURT = MethodData.of(
            LIVING_ENTITY, "hurtServer", "m_6469_",
            ParamType.of(ParamType.ofClass(SERVER_LEVEL), ParamType.ofClass(DAMAGE_SOURCE), ParamType.FLOAT, ParamType.BOOL)
        );
        MethodData ACTUALLY_HURT = MethodData.of(
            LIVING_ENTITY, "actuallyHurt", "m_6475_",
            ParamType.of(ParamType.ofClass(SERVER_LEVEL), ParamType.ofClass(DAMAGE_SOURCE), ParamType.FLOAT, ParamType.VOID)
        );
        MethodData SET_HEALTH = MethodData.of(
            LIVING_ENTITY, "setHealth", "m_21153_",
            ParamType.of(ParamType.FLOAT, ParamType.VOID)
        );
        MethodData BEFORE_HURT = MethodData.of(
            HOOKS, "beforeHurt", "beforeHurt",
            ParamType.of(ParamType.ofClass(DAMAGE_SOURCE), ParamType.FLOAT, ParamType.ofClass(LIVING_ENTITY), ParamType.FLOAT)
        );
        MethodData SHOULD_HURT = MethodData.of(
            HOOKS, "shouldHurt", "shouldHurt",
            ParamType.of(ParamType.ofClass(DAMAGE_SOURCE), ParamType.ofClass(LIVING_ENTITY), ParamType.BOOL)
        );
        MethodData BEFORE_SET_HEALTH_IN_ACT_HURT = MethodData.of(
            HOOKS, "beforeSetHealthInActHurt", "beforeSetHealthInActHurt",
            ParamType.of(ParamType.ofClass(OBJECT), ParamType.FLOAT, ParamType.ofClass(OBJECT), ParamType.VOID)
        );
        MethodData JUMP_BRANCH = new MethodData(
            HOOKS, "jumpBranch", "jumpBranch",
            "(ILjava/lang/Object;II)I"
        );
        MethodData COMPARE_BRANCH = new MethodData(
            HOOKS, "compareBranch", "compareBranch",
            "(IILjava/lang/Object;II)I"
        );
        MethodData NULL_BRANCH = new MethodData(
            HOOKS, "nullBranch", "nullBranch",
            "(Ljava/lang/Object;Ljava/lang/Object;II)I"
        );
        MethodData REF_COMPARE_BRANCH = new MethodData(
            HOOKS, "refCompareBranch", "refCompareBranch",
            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;II)I"
        );
        MethodData SWITCH_BRANCH = new MethodData(
            HOOKS, "switchBranch", "switchBranch",
            "(ILjava/lang/Object;II)I"
        );
        MethodData DEATH_TIME_MODIFY = new MethodData(
            HOOKS,"deathTimeModify","deathTimeModify",
            "(ILjava/lang/Object;)I"
        );
        MethodData ON_TICK_DEATH = new MethodData(
            HOOKS,"onTickDeath","onTickDeath",
            "(Ljava/lang/Object;)V"
        );
        MethodData GET_HEALTH = new MethodData(
            LIVING_ENTITY,"getHealth","m_21223_",
            "()F"
        );
        MethodData IS_DEAD_OR_DYING = new MethodData(
            LIVING_ENTITY,"isDeadOrDying","m_21224_",
            "()Z"
        );
        MethodData IS_ALIVE = new MethodData(
            LIVING_ENTITY,"isAlive","m_6084_",
            "()Z"
        );
        MethodData DROP_FROM_LOOT_TABLE = MethodData.of(
            LIVING_ENTITY,"dropFromLootTable","m_7625_",
            ParamType.of(ParamType.ofClass(SERVER_LEVEL), ParamType.ofClass(DAMAGE_SOURCE), ParamType.BOOL, ParamType.VOID)
        );
    }
}
