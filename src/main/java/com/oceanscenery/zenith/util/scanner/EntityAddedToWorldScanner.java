package com.oceanscenery.zenith.util.scanner;

import com.oceanscenery.zenith.TheZenithMod;
import net.minecraft.world.entity.Entity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Modifier;
import java.util.*;

final class EntityAddedToWorldScanner {
    private static final String MAP_WRITE = "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String COLLECTION_ADD = "(Ljava/lang/Object;)Z";

    private EntityAddedToWorldScanner() {
    }

    static List<RegisterTable> discoverAdder(Class<?> entityType) {
        Set<RegisterTable> tables = new LinkedHashSet<>();
        for (Class<?> type = entityType;
             type != null && Entity.class.isAssignableFrom(type) && !type.getName().startsWith("net.minecraft.");
             type = type.getSuperclass()) {
            discover(type, tables);
        }
        return List.copyOf(tables);
    }

    /**
     * 尝试读取对应的类文件,然后获取注册项
     */
    private static void discover(Class<?> type, Set<RegisterTable> result) {
        String name = headBefore(type.getName()).replace('.', '/');
        try (InputStream stream = type.getResourceAsStream("/" + name + ".class")) {
            if (stream == null) {
                return;
            }
            ClassNode node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            if (!name.equals(node.name)) {
                return;
            }
            for (MethodNode method : node.methods) {
                if ((!"onAddedToLevel".equals(method.name) && !"onAddedToWorld".equals(method.name))
                    || !"()V".equals(method.desc)) {
                    continue;
                }
                Frame<SourceValue>[] frames = new Analyzer<>(new SourceInterpreter()).analyze(name, method);
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < frames.length; i++) {
                    if (!(method.instructions.get(i) instanceof MethodInsnNode insertCall)
                        || frames[i] == null
                        || insertCall.getOpcode() == Opcodes.INVOKESTATIC) {
                        continue;
                    }
                    Frame<SourceValue> frame = frames[i];
                    boolean isMap = MAP_WRITE.equals(insertCall.desc)
                        && ("put".equals(insertCall.name) || "putIfAbsent".equals(insertCall.name));
                    boolean isCollection = COLLECTION_ADD.equals(insertCall.desc)
                        && ("add".equals(insertCall.name) || "offer".equals(insertCall.name));
                    boolean valid;
                    if (isMap) {
                        valid = usesOwnUuid(method, frames, frame);
                    } else {
                        valid = isCollection && loadsThis(sourceOf(frame, 1));
                    }
                    if (!valid) {
                        continue;
                    }

                    AbstractInsnNode origin = sourceOf(frame, isMap ? 3 : 2);
                    int index = -1;
                    if (origin != null && origin.getOpcode() == Opcodes.AALOAD) {
                        Frame<SourceValue> array = frames[method.instructions.indexOf(origin)];
                        AbstractInsnNode slot = sourceOf(array, 1);
                        if (slot == null || slot.getOpcode() < Opcodes.ICONST_0 || slot.getOpcode() > Opcodes.ICONST_5) {
                            continue;
                        }
                        index = slot.getOpcode() - Opcodes.ICONST_0;
                        origin = sourceOf(array, 2);
                    }
                    if (!(origin instanceof FieldInsnNode containerField)
                        || containerField.getOpcode() != Opcodes.GETSTATIC) {
                        continue;
                    }

                    String location = containerField.owner + "." + containerField.name + ":" + index;
                    if (seen.contains(location)) {
                        continue;
                    }
                    try {
                        ClassLoader loader = type.getClassLoader();
                        Class<?> owner = Class.forName(containerField.owner.replace('/', '.'), false, loader);
                        if (owner.getModule() != type.getModule() || owner.getClassLoader() != loader) {
                            continue;
                        }
                        Class<?> fieldType = MethodType.fromMethodDescriptorString(
                            "()" + containerField.desc,
                            loader
                        ).returnType();
                        Class<?> containerType = index < 0 ? fieldType : fieldType.getComponentType();
                        Class<?> superClass = isMap ? Map.class : Collection.class;
                        if (containerType == null || !superClass.isAssignableFrom(containerType)
                            || !superClass.isAssignableFrom(
                            Class.forName(insertCall.owner.replace('/', '.'), false, loader)
                        )) {
                            continue;
                        }
                        MethodHandles.Lookup lookup = MethodHandles.lookup();
                        MethodHandle getter = lookup.findStaticGetter(owner, containerField.name, fieldType);
                        result.add(new RegisterTable(
                            getter.asType(MethodType.methodType(Object.class)),
                            index,
                            containerType,
                            index < 0 ? replacementHandle(lookup, owner, containerField.name, fieldType) : null
                        ));
                        seen.add(location);
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                        TheZenithMod.LOGGER.debug("Cannot get entity registration in {}", name, ex);
                    }
                }
            }
        } catch (IOException | AnalyzerException | RuntimeException | LinkageError ex) {
            TheZenithMod.LOGGER.debug("Cannot analyze entity registration in {}", name, ex);
        }
    }

    /**
     * 获取用来替换字段的var handle对象
     */
    private static VarHandle replacementHandle(
        MethodHandles.Lookup lookup, Class<?> owner, String fieldName, Class<?> fieldType) {
        try {
            int modifiers = owner.getDeclaredField(fieldName).getModifiers();
            if (Modifier.isVolatile(modifiers) && !Modifier.isFinal(modifiers)) {
                return lookup.findStaticVarHandle(owner, fieldName, fieldType);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        return null;
    }

    private static boolean usesOwnUuid(
        MethodNode method, Frame<SourceValue>[] frames, Frame<SourceValue> frame) {
        return sourceOf(frame, 2) instanceof MethodInsnNode key
            && key.getOpcode() != Opcodes.INVOKESTATIC
            && ("getUUID".equals(key.name) || "m_20148_".equals(key.name))
            && "()Ljava/util/UUID;".equals(key.desc)
            && loadsThis(sourceOf(frames[method.instructions.indexOf(key)], 1));
    }

    private static boolean loadsThis(AbstractInsnNode source) {
        return source instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && load.var == 0;
    }

    /**
     * 获取某一条语句栈中元素的可信来源
     *
     * @param frame 语句的栈帧
     * @param depth 栈深度(1代表栈顶)
     * @return 来源(无来源或者来源有多个返回null)
     */
    private static AbstractInsnNode sourceOf(Frame<SourceValue> frame, int depth) {
        if (frame == null || depth > frame.getStackSize()) {
            return null;
        }
        var sources = frame.getStack(frame.getStackSize() - depth).insns;
        return sources.size() == 1 ? sources.iterator().next() : null;
    }

    private static String headBefore(String origin) {
        StringBuilder builder = new StringBuilder();
        for (char ch : origin.toCharArray()) {
            if (ch == '/') {
                return builder.toString();
            }
            builder.append(ch);
        }
        return builder.toString();
    }
}

