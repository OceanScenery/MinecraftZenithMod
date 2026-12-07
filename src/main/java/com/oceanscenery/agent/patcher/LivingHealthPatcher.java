package com.oceanscenery.agent.patcher;

import com.oceanscenery.agent.ZenithTransformer;
import com.oceanscenery.agent.util.MethodConst;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

import java.util.Set;

public final class LivingHealthPatcher {
    private final Set<String> targetNames;

    public LivingHealthPatcher(Set<String> targets) {
        this.targetNames = Set.copyOf(targets);
    }

    public boolean transform(ClassNode classNode, String targetName) {
        if (!this.targetNames.contains(targetName)) {
            return false;
        }
        if (ZenithTransformer.ENTITY.equals(targetName)) {
            return false;
        }

        boolean changed = false;
        for (MethodNode method : classNode.methods) {
            changed |= processGetHealth(method);
            changed |= processIsAlive(method);
            changed |= processSetHealth(method);
            changed |= processIsDeadOrDying(method);
        }
        return changed;
    }

    private boolean processGetHealth(MethodNode method) {
        if (!MethodConst.MethodDatas.GET_HEALTH.compareWith(method)) {
            return false;
        }
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0) {
            return false;
        }
        // 幂等保护,防止特殊情况下被二次插桩导致VerifyError
        if (LivingTotalPatcher.isPatched(method)) {
            return false;
        }

        boolean flag = false;
        for (AbstractInsnNode instruction = method.instructions.getFirst();
             instruction != null;
             instruction = instruction.getNext()) {
            if (instruction.getOpcode() != Opcodes.FRETURN) {
                continue;
            }
            if (isHookCall(previousValidCode(instruction), ZenithTransformer.GET_HEALTH_RETURN, ZenithTransformer.GET_HEALTH_RETURN_DES)) {
                continue;
            }

            InsnList patch = new InsnList();
            patch.add(new VarInsnNode(Opcodes.ALOAD, 0));
            patch.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                ZenithTransformer.HOOKS,
                ZenithTransformer.GET_HEALTH_RETURN,
                ZenithTransformer.GET_HEALTH_RETURN_DES,
                false
            ));

            method.instructions.insertBefore(instruction, patch);
            flag = true;
        }
        return flag;
    }

    private boolean processSetHealth(MethodNode method) {
        if (!MethodConst.MethodDatas.SET_HEALTH.compareWith(method)) {
            return false;
        }

        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0) {
            return false;
        }

        AbstractInsnNode ins = method.instructions.getFirst();
        if (ins == null) {
            return false;
        }
        // 幂等保护,防止误判
        if (LivingTotalPatcher.isPatched(method) || hasHeadHookCall(method, ZenithTransformer.SET_HEALTH_HEAD, ZenithTransformer.SET_HEALTH_HEAD_DES)) {
            return false;
        }

        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.FLOAD, 1));
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new MethodInsnNode(
            Opcodes.INVOKESTATIC,
            ZenithTransformer.HOOKS,
            ZenithTransformer.SET_HEALTH_HEAD,
            ZenithTransformer.SET_HEALTH_HEAD_DES,
            false
        ));

        method.instructions.insertBefore(ins, list);
        return true;
    }

    private boolean processIsDeadOrDying(MethodNode method) {
        if (!MethodConst.MethodDatas.IS_DEAD_OR_DYING.compareWith(method)) {
            return false;
        }

        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0) {
            return false;
        }
        if (LivingTotalPatcher.isPatched(method)) {
            return false;
        }

        boolean flag = false;
        for (AbstractInsnNode instruction = method.instructions.getFirst();
             instruction != null;
             instruction = instruction.getNext()) {
            if (instruction.getOpcode() != Opcodes.IRETURN) {
                continue;
            }
            if (isHookCall(previousValidCode(instruction), ZenithTransformer.IS_DEAD_OR_DYING_RETURN, ZenithTransformer.IS_DEAD_OR_DYING_RETURN_DES)) {
                continue;
            }

            InsnList patch = new InsnList();
            patch.add(new VarInsnNode(Opcodes.ALOAD, 0));
            patch.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                ZenithTransformer.HOOKS,
                ZenithTransformer.IS_DEAD_OR_DYING_RETURN,
                ZenithTransformer.IS_DEAD_OR_DYING_RETURN_DES,
                false
            ));

            method.instructions.insertBefore(instruction, patch);
            flag = true;
        }
        return flag;
    }

    private boolean processIsAlive(MethodNode method) {
        if (!MethodConst.MethodDatas.IS_ALIVE.compareWith(method)) {
            return false;
        }

        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0) {
            return false;
        }
        if (LivingTotalPatcher.isPatched(method)) {
            return false;
        }

        boolean flag = false;
        for (AbstractInsnNode instruction = method.instructions.getFirst();
             instruction != null;
             instruction = instruction.getNext()) {
            if (instruction.getOpcode() != Opcodes.IRETURN) {
                continue;
            }
            if (isHookCall(previousValidCode(instruction), ZenithTransformer.IS_ALIVE_RETURN, ZenithTransformer.IS_ALIVE_RETURN_DES)) {
                continue;
            }

            InsnList patch = new InsnList();
            patch.add(new VarInsnNode(Opcodes.ALOAD, 0));
            patch.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                ZenithTransformer.HOOKS,
                ZenithTransformer.IS_ALIVE_RETURN,
                ZenithTransformer.IS_ALIVE_RETURN_DES,
                false
            ));

            method.instructions.insertBefore(instruction, patch);
            flag = true;
        }
        return flag;
    }

    private static AbstractInsnNode previousValidCode(AbstractInsnNode node) {
        AbstractInsnNode prev = node.getPrevious();
        while (prev != null && prev.getOpcode() < 0) {
            prev = prev.getPrevious();
        }
        return prev;
    }

    private static boolean isHookCall(AbstractInsnNode node, String name, String desc) {
        return node instanceof MethodInsnNode call
            && call.getOpcode() == Opcodes.INVOKESTATIC
            && ZenithTransformer.HOOKS.equals(call.owner)
            && name.equals(call.name)
            && desc.equals(call.desc);
    }

    private static boolean hasHeadHookCall(MethodNode method, String name, String desc) {
        AbstractInsnNode node = method.instructions.getFirst();
        for (int seen = 0; seen < 4 && node != null; node = node.getNext()) {
            if (node.getOpcode() < 0) {
                continue;
            }
            seen++;
            if (isHookCall(node, name, desc)) {
                return true;
            }
        }
        return false;
    }
}
