package com.oceanscenery.agent.util;

import com.oceanscenery.agent.util.MethodData.ParamType;

public interface MethodConst {
    String LIVING_ENTITY = "net/minecraft/world/entity/LivingEntity";
    String ENTITY = "net/minecraft/world/entity/Entity";
    String REMOVAL_REASON = "net/minecraft/world/entity/Entity$RemovalReason";
    String DAMAGE_SOURCE = "net/minecraft/world/damagesource/DamageSource";
    String INSTRUMENTATION_IMPL = "sun/instrument/InstrumentationImpl";
    String MODULE = "java/lang/Module";
    String CLASS_LOADER = "java/lang/ClassLoader";
    String STRING = "java/lang/String";
    String CLASS = "java/lang/Class";
    String PROTECTION_DOMAIN = "java/security/ProtectionDomain";
    String TRANSFORMER_MANAGER = "sun/instrument/TransformerManager";
    String SERVER_LEVEL = "net.minecraft.server.level.ServerLevel".replace('.', '/');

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
        ParamType.of(ParamType.VOID)
    );
    MethodData DISCARD = MethodData.of(
        ENTITY, "discard", "m_146870_",
        ParamType.of(ParamType.VOID)
    );
    MethodData DIE = MethodData.of(
        LIVING_ENTITY, "die", "m_6667_",
        ParamType.of(ParamType.ofClass(DAMAGE_SOURCE), ParamType.VOID)
    );
    MethodData DROP_LOOT = MethodData.of(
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
}
