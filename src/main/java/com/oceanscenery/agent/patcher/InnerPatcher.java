package com.oceanscenery.agent.patcher;

import com.oceanscenery.agent.util.MethodConst;
import com.oceanscenery.zenith.TheZenithMod;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public final class InnerPatcher implements ClassFileTransformer {
    private static final String ENTITY = MethodConst.ClassName.ENTITY;
    private static final String MISSING_PARENT = "";
    private static final Map<ClassLoader, Map<String, String>> PARENTS = new WeakHashMap<>();
    private static final String[] EXCLUDED_PREFIXES = {
        "java/", "javax/", "jdk/", "sun/", "com/sun/",
        "cpw/mods/", "net/minecraftforge/", "org/spongepowered/asm/", "org/objectweb/asm/",
        "com/oceanscenery/zenith/", "com/oceanscenery/agent/"
    };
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
        if (className == null || classfileBuffer == null || classfileBuffer.length == 0) {
            return null;
        }
        if (MethodConst.ClassName.INSTRUMENTATION_IMPL.equals(className) || MethodConst.ClassName.TRANSFORMER_MANAGER.equals(className)) {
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
        if (classBeingRedefined == null) {
            return stripEntityFinal(loader, className, classfileBuffer);
        }
        return null;
    }

    //去除可能的final标签
    static byte[] stripEntityFinal(ClassLoader loader, String className, byte[] classfileBuffer) {
        if (loader == null || loader == ClassLoader.getPlatformClassLoader() || isExcluded(className) || className.startsWith("net/minecraft/")) {
            return null;
        }
        try {
            ClassReader reader = new ClassReader(classfileBuffer);
            int access = reader.getAccess();
            if ((access & (Opcodes.ACC_FINAL | Opcodes.ACC_INTERFACE | Opcodes.ACC_ENUM | Opcodes.ACC_RECORD | Opcodes.ACC_ANNOTATION)) != Opcodes.ACC_FINAL) {
                return null;
            }
            String superName = reader.getSuperName();
            if (superName == null || "java/lang/Object".equals(superName) || !isEntitySubclass(superName, loader)) {
                return null;
            }
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                @Override
                public void visit(int version, int clsAccess, String name, String signature, String superType, String[] interfaces) {
                    super.visit(version, clsAccess & ~Opcodes.ACC_FINAL, name, signature, superType, interfaces);
                }

                @Override
                public void visitInnerClass(String name, String outerName, String innerName, int innerAccess) {
                    if (className.equals(name)) {
                        innerAccess &= ~Opcodes.ACC_FINAL;
                    }
                    super.visitInnerClass(name, outerName, innerName, innerAccess);
                }
            }, 0);
            return writer.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isExcluded(String className) {
        for (String prefix : EXCLUDED_PREFIXES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isEntitySubclass(String superName, ClassLoader loader) {
        for (String current = superName; current != null && !"java/lang/Object".equals(current); current = parentOf(current, loader)) {
            if (ENTITY.equals(current)) {
                return true;
            }
            if (MISSING_PARENT.equals(current)) {
                return false;
            }
        }
        return false;
    }

    private static String parentOf(String internalName, ClassLoader loader) {
        Map<String, String> cache;
        synchronized (PARENTS) {
            cache = PARENTS.computeIfAbsent(loader, ignored -> new ConcurrentHashMap<>());
        }
        return cache.computeIfAbsent(internalName, key -> {
            try (InputStream in = loader.getResourceAsStream(key + ".class")) {
                if (in == null) {
                    return MISSING_PARENT;
                }
                String parent = new ClassReader(in).getSuperName();
                return parent == null ? MISSING_PARENT : parent;
            } catch (IOException | IllegalArgumentException e) {
                return MISSING_PARENT;
            }
        });
    }

    private boolean patch(ClassNode clz) {
        for (MethodNode method : clz.methods) {
            boolean shouldPatch = (MethodConst.ClassName.INSTRUMENTATION_IMPL.equals(clz.name)
                && MethodConst.MethodDatas.INST_TRANSFORM.compareWith(method))
                || (MethodConst.ClassName.TRANSFORMER_MANAGER.equals(clz.name)
                && MethodConst.MethodDatas.TRANS_MANAGER_TRANSFORM.compareWith(method));
            if (shouldPatch) {
                return patchMethod(clz, method);
            }
        }
        return false;
    }

    private boolean patchMethod(ClassNode classNode, MethodNode method) {
        if (alreadyPatched(method)) {
            return false;
        }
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

    private static boolean alreadyPatched(MethodNode method) {
        AbstractInsnNode node = method.instructions.getFirst();
        for (int seen = 0; seen < 3 && node != null; node = node.getNext()) {
            if (node.getOpcode() < 0) {
                continue;
            }
            seen++;
            if (node instanceof MethodInsnNode call
                && call.getOpcode() == Opcodes.INVOKESTATIC
                && "com/oceanscenery/zenith/hooks/PatchHooks".equals(call.owner)
                && "check".equals(call.name)
                && "(Ljava/lang/String;)Z".equals(call.desc)) {
                return true;
            }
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
