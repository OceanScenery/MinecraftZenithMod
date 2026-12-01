package com.oceanscenery.agent.patcher;

import com.oceanscenery.zenith.TheZenithMod;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.io.IOException;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

public final class InnerPatcher implements ClassFileTransformer {
    static final String INSTRUMENTATION_IMPL = "sun/instrument/InstrumentationImpl";
    static final String TRANSFORMER_MANAGER = "sun/instrument/TransformerManager";

    private static final String COMMON_ARGUMENTS =
        "(Ljava/lang/Module;Ljava/lang/ClassLoader;Ljava/lang/String;Ljava/lang/Class;Ljava/security/ProtectionDomain;[B";

    //尝试一下能否正常转换
    public void tryTargets(Class<?>... targets) {
        for (Class<?> target : targets) {
            try (var input = target.getResourceAsStream(target.getSimpleName() + ".class")) {
                if (input == null) {
                    throw new IOException("Failed to read class file.");
                }
                if (transform(null, Type.getInternalName(target), target, null, input.readAllBytes()) == null) {
                    throw new IllegalStateException("Unable to transform: " + target.getName());
                }
            } catch (IOException io) {
                TheZenithMod.LOGGER.error("Failed to read class file.", io);
            }
        }
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined, ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (!INSTRUMENTATION_IMPL.equals(className) && !TRANSFORMER_MANAGER.equals(className)) {
            return null;
        }

        ClassNode classNode = new ClassNode();
        ClassReader reader = new ClassReader(classfileBuffer);
        reader.accept(classNode, 0);
        if (!patch(classNode)) {
            return null;
        }
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        classNode.accept(writer);
        return writer.toByteArray();
    }

    private boolean patch(ClassNode clz) {
        String descriptor = COMMON_ARGUMENTS + (INSTRUMENTATION_IMPL.equals(clz.name) ? "Z)[B" : ")[B");
        for (MethodNode method : clz.methods) {
            if ("transform".equals(method.name) && descriptor.equals(method.desc)) {
                return patchMethod(clz, method);
            }
        }
        return false;
    }

    private boolean patchMethod(ClassNode classNode, MethodNode method) {
        if ((method.access & (Opcodes.ACC_NATIVE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE | Opcodes.ACC_STATIC)) == 0) {
            InsnList ins = new InsnList();
            ins.add(new VarInsnNode(Opcodes.ALOAD, 3));
            ins.add(new MethodInsnNode(
                Opcodes.INVOKESTATIC,
                "com/oceanscenery/zenith/hooks/PatchHooks",
                "check",
                "(Ljava/lang/String;)Z",
                false
            ));
            LabelNode conti = new LabelNode();
            ins.add(new JumpInsnNode(Opcodes.IFNE, conti));
            ins.add(new InsnNode(Opcodes.ACONST_NULL));
            ins.add(new InsnNode(Opcodes.ARETURN));
            ins.add(conti);
            ins.add(entryFrame(classNode, method));
            method.maxStack += 1;
            method.instructions.insert(ins);
            return true;
        }
        return false;
    }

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
}
