package com.oceanscenery.agent.patcher;

import com.oceanscenery.agent.ZenithTransformer;
import com.oceanscenery.agent.util.MethodConst;
import com.oceanscenery.zenith.TheZenithMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class LivingHurtPatcher {
    private static final boolean PATCH_LOG = Boolean.getBoolean("zenith.debug.transformer.patch");
    private final Set<String> targetNames;

    public LivingHurtPatcher(Set<String> targets) {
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
            changed |= transformHurt(classNode, method);
            changed |= transformActuallyHurt(method);
        }
        return changed;
    }

    private boolean transformHurt(ClassNode classNode, MethodNode method) {
        if (!MethodConst.MethodDatas.HURT.compareWith(method)) {
            return false;
        }
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0) {
            return false;
        }

        AbstractInsnNode ins = method.instructions.getFirst();
        if (ins == null) {
            return false;
        }
        //幂等保护,由于TotalPatcher是最后一个转换器,所以用它来检验
        if (LivingTotalPatcher.isPatched(method) || hasHurtHeadHook(method)) {
            return false;
        }
        InsnList patch = new InsnList();

        patch.add(new VarInsnNode(Opcodes.ALOAD, 1));
        patch.add(new VarInsnNode(Opcodes.ALOAD, 0));
        patch.add(MethodConst.MethodDatas.SHOULD_HURT.toStatic());
        LabelNode continueNode = new LabelNode();
        patch.add(new JumpInsnNode(Opcodes.IFNE, continueNode));
        patch.add(new InsnNode(Opcodes.ICONST_0));
        patch.add(new InsnNode(Opcodes.IRETURN));

        patch.add(continueNode);
        patch.add(entryFrame(classNode, method));
        patch.add(new VarInsnNode(Opcodes.ALOAD, 1));
        patch.add(new VarInsnNode(Opcodes.FLOAD, 2));
        patch.add(new VarInsnNode(Opcodes.ALOAD, 0));
        patch.add(MethodConst.MethodDatas.BEFORE_HURT.toStatic());
        patch.add(new VarInsnNode(Opcodes.FSTORE, 2));

        method.instructions.insertBefore(ins, patch);
        return true;
    }

    //插入栈帧
    private static FrameNode entryFrame(ClassNode classNode, MethodNode method) {
        Type[] arguments = Type.getArgumentTypes(method.desc);
        Object[] locals = new Object[arguments.length + 1];
        locals[0] = classNode.name;
        for (int index = 0; index < arguments.length; index++) {
            locals[index + 1] = frameElement(arguments[index]);
        }
        return new FrameNode(Opcodes.F_FULL, locals.length, locals, 0, new Object[0]);
    }

    private static Object frameElement(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> Opcodes.INTEGER;
            case Type.FLOAT -> Opcodes.FLOAT;
            case Type.LONG -> Opcodes.LONG;
            case Type.DOUBLE -> Opcodes.DOUBLE;
            default -> type.getInternalName();
        };
    }

    private boolean transformActuallyHurt(MethodNode method) {
        if (!MethodConst.MethodDatas.ACTUALLY_HURT.compareWith(method)) {
            return false;
        }

        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0) {
            return false;
        }

        List<MethodInsnNode> callSetHealthList = new ArrayList<>();
        for (AbstractInsnNode ins : method.instructions) {
            if (ins instanceof MethodInsnNode mins) {
                if (ins.getOpcode() == Opcodes.INVOKESPECIAL || ins.getOpcode() == Opcodes.INVOKEVIRTUAL) {
                    if (MethodConst.MethodDatas.SET_HEALTH.compareWith(mins) && !hasSetHealthHook(mins)) {
                        callSetHealthList.add(mins);
                    }
                }
            }
        }

        if (callSetHealthList.isEmpty()) {
            return false;
        }
        for (MethodInsnNode mins : callSetHealthList) {
            InsnList patch = new InsnList();
            patch.add(new InsnNode(Opcodes.DUP2));
            patch.add(new VarInsnNode(Opcodes.ALOAD, 0));
            patch.add(MethodConst.MethodDatas.BEFORE_SET_HEALTH_IN_ACT_HURT.toStatic());
            method.instructions.insertBefore(mins, patch);
        }
        if (PATCH_LOG) {
            TheZenithMod.LOGGER.info(
                "[ZenithAgent] patched actuallyHurt body {} with {} health write hook(s)",
                method.name,
                callSetHealthList.size()
            );
        }
        return true;
    }

    private static boolean hasHurtHeadHook(MethodNode method) {
        AbstractInsnNode node = method.instructions.getFirst();
        for (int seen = 0; seen < 4 && node != null; node = node.getNext()) {
            if (node.getOpcode() < 0) {
                continue;
            }
            seen++;
            if (node instanceof MethodInsnNode call
                && call.getOpcode() == Opcodes.INVOKESTATIC
                && MethodConst.ClassName.HOOKS.equals(call.owner)
                && MethodConst.MethodDatas.SHOULD_HURT.compareWith(call)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasSetHealthHook(AbstractInsnNode node) {
        AbstractInsnNode prev = node.getPrevious();
        while (prev != null && prev.getOpcode() < 0) {
            prev = prev.getPrevious();
        }
        return prev instanceof MethodInsnNode call
            && call.getOpcode() == Opcodes.INVOKESTATIC
            && MethodConst.ClassName.HOOKS.equals(call.owner)
            && MethodConst.MethodDatas.BEFORE_SET_HEALTH_IN_ACT_HURT.compareWith(call);
    }
}
