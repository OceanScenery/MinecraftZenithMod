package com.oceanscenery.zenith.util.entity;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.util.JavaUtil;
import com.oceanscenery.zenith.util.UnsafeUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModFileInfo;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import sun.misc.Unsafe;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodHandles.Lookup.ClassOption;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

//类指针替换操作
public final class EntityKlassSwapper {
    private static final Object LOCK = new Object();
    private static final Map<Class<?>, Class<?>> CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Class<?>> TWINS = new ConcurrentHashMap<>();
    private static final Map<String, byte[]> BYTES = new ConcurrentHashMap<>();
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Boolean> CLEANING = ThreadLocal.withInitial(() -> false);
    private static final KlassSlot KLASS_SLOT = detectKlassSlot();

    private EntityKlassSwapper() {
    }

    private record KlassSlot(long offset, int width) {
    }

    private static final class HeaderProbe {
        @SuppressWarnings("unused")
        private byte value;
    }

    @SuppressWarnings("UnusedReturnValue")
    public static boolean swap(Entity entity) {
        return swap(entity, true);
    }

    @SuppressWarnings("UnusedReturnValue")
    public static boolean swapInheritableOnly(Entity entity) {
        return swap(entity, false);
    }

    // 隐藏类仅在参数/外部允许走兄弟类替换;非隐藏final类直接放弃替换
    @SuppressWarnings("UnusedReturnValue")
    public static boolean swap(Entity entity, boolean allowHiddenSibling) {
        if (entity == null || entity instanceof Player) {
            return false;
        }
        if (CLEANING.get()) {
            return false;
        }

        Class<?> current = entity.getClass();
        if (TWINS.containsKey(current)) {
            return true;
        }
        if (current.isHidden()) {
            if (!allowHiddenSibling) {
                return false;
            }
        } else if (Modifier.isFinal(current.getModifiers())) {
            return false;
        }

        CLEANING.set(true);
        try {
            Class<?> twin = define(current);
            if (twin == null) {
                return false;
            }
            return swap(entity, twin);
        } finally {
            CLEANING.set(false);
        }
    }

    public static boolean swap(Object target, Class<?> replacementClass) {
        if (target == null || replacementClass == null) {
            return false;
        }

        Class<?> originalClass = target.getClass();
        if (originalClass == replacementClass) {
            return true;
        }
        if (TWINS.get(replacementClass) != originalClass) {
            return false;
        }

        Unsafe unsafe = JavaUtil.UNSAFE.get().get();
        if (unsafe == null) {
            return false;
        }

        try {
            KlassSlot slot = KLASS_SLOT;
            if (slot == null) {
                return false;
            }
            MethodHandles.lookup().ensureInitialized(replacementClass);
            Object twin = unsafe.allocateInstance(replacementClass);
            if (twin == null) {
                return false;
            }

            if (slot.width() == Integer.BYTES) {
                int klass = unsafe.getIntVolatile(twin, slot.offset());
                unsafe.putIntVolatile(target, slot.offset(), klass);
            } else {
                long klass = unsafe.getLongVolatile(twin, slot.offset());
                unsafe.putLongVolatile(target, slot.offset(), klass);
            }
            return true;
        } catch (Throwable throwable) {
            TheZenithMod.LOGGER.warn("[Zenith] unable to replace klass with {}", replacementClass.getName(), throwable);
            return false;
        }
    }

    public static boolean isShadowed(Object value) {
        return value != null && TWINS.containsKey(value.getClass());
    }

    public static Class<?> define(Class<?> originalClass) {
        if (originalClass == null) {
            return null;
        }
        if (TWINS.containsKey(originalClass)) {
            return originalClass;
        }
        if (!originalClass.isHidden() && Modifier.isFinal(originalClass.getModifiers())) {
            return null;
        }

        Class<?> cached = CACHE.get(originalClass);
        if (cached != null) {
            return cached;
        }
        if (FAILED.contains(originalClass)) {
            return null;
        }

        synchronized (LOCK) {
            cached = CACHE.get(originalClass);
            if (cached != null) {
                return cached;
            }
            if (FAILED.contains(originalClass)) {
                return null;
            }

            try {
                Class<?> lookupAnchor = originalClass;
                ClassNode node;
                if (originalClass.isHidden()) {
                    // 隐藏类优先获取自身字节码修改为兄弟类；拿不到字节码时创建父类的新子类并补齐原类实例字段
                    byte[] bytes = bytesOf(originalClass);
                    if (bytes != null) {
                        node = hiddenCopy(originalClass, bytes);
                    } else {
                        Class<?> superClass = originalClass.getSuperclass();
                        if (superClass == null || superClass == Object.class
                            || superClass.isHidden() || Modifier.isFinal(superClass.getModifiers())) {
                            throw new IllegalStateException("Cannot create sibling subclass for hidden class " + originalClass.getName());
                        }
                        lookupAnchor = superClass;
                        node = hiddenSuperSubclass(originalClass, superClass);
                    }
                } else {
                    node = shadowSubclass(originalClass);
                }

                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                Lookup lookup = MethodHandles.privateLookupIn(lookupAnchor, JavaUtil.IMPL.get().get());
                Class<?> twin = lookup.defineHiddenClass(writer.toByteArray(), true, ClassOption.STRONG)
                    .lookupClass();

                // 校验字段偏移的一致性,防止原生错误
                if (originalClass.isHidden() && !verifyLayoutCompatible(originalClass, twin)) {
                    throw new IllegalStateException("Field layout mismatch between " + originalClass.getName() + " and " + twin.getName());
                }

                CACHE.put(originalClass, twin);
                TWINS.put(twin, originalClass);
                return twin;
            } catch (Throwable throwable) {
                FAILED.add(originalClass);
                TheZenithMod.LOGGER.warn("[Zenith] unable to create inert class for {}", originalClass.getName(), throwable);
                return null;
            }
        }
    }

    private static ClassNode shadowSubclass(Class<?> originalClass) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC;
        node.name = shadowName(originalClass);
        node.superName = Type.getInternalName(originalClass);
        node.interfaces = new ArrayList<>();
        addOverrides(node, originalClass);
        return node;
    }

    private static ClassNode hiddenCopy(Class<?> originalClass, byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        node.access &= ~Opcodes.ACC_FINAL;
        node.nestHostClass = null;
        node.nestMembers = null;

        for (MethodNode method : node.methods) {
            if ("<init>".equals(method.name)
                || "<clinit>".equals(method.name)
                || (method.access & Opcodes.ACC_STATIC) != 0
                || isZenithControlMethod(method.name)) {
                continue;
            }

            Type returnType = Type.getReturnType(method.desc);
            if (returnType.getSort() == Type.VOID
                || returnType.getSort() == Type.BOOLEAN
                || isSpecialFloatMethod(method.name, returnType)) {
                stub(method);
            }
        }
        return node;
    }

    // 拿不到隐藏类自身字节码时的回退;构造父类的新子类并复制原隐藏类声明的非静态实例字段(不重复父类字段)
    private static ClassNode hiddenSuperSubclass(Class<?> originalClass, Class<?> superClass) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC;
        node.name = shadowNameInPackage(superClass, originalClass);
        node.superName = Type.getInternalName(superClass);
        node.interfaces = new ArrayList<>();
        for (Class<?> iface : originalClass.getInterfaces()) {
            if (!iface.isHidden()) {
                node.interfaces.add(Type.getInternalName(iface));
            }
        }

        for (Field field : instanceFields(originalClass)) {
            int fieldAccess = field.getModifiers() & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE
                | Opcodes.ACC_PROTECTED | Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT);
            node.fields.add(new FieldNode(
                fieldAccess,
                field.getName(),
                Type.getDescriptor(field.getType()),
                null,
                null
            ));
        }

        Set<String> signatures = addOverrides(node, superClass);
        addInterfaceMethodStubs(node, originalClass, signatures);
        return node;
    }

    private static String shadowNameInPackage(Class<?> packageAnchor, Class<?> originalClass) {
        String packageName = packageAnchor.getPackageName();
        String className = originalClass.getName().replace('.', '_')
            .replace('/', '_')
            .replace('$', '_');
        String simpleName = "ZenithShadow_" + className;
        return packageName.isEmpty() ? simpleName : packageName.replace('.', '/') + "/" + simpleName;
    }

    private static List<Field> instanceFields(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                fields.add(field);
            }
        }
        return fields;
    }

    private static long fieldOffset(Field field) {
        try {
            return UnsafeUtil.objectFieldOffset(field);
        } catch (Throwable ignored) {
        }
        Unsafe unsafe = JavaUtil.UNSAFE.get().get();
        if (unsafe != null && !field.getDeclaringClass().isHidden()) {
            return unsafe.objectFieldOffset(field);
        }
        return -1L;
    }

    private static boolean verifyLayoutCompatible(Class<?> originalClass, Class<?> twinClass) {
        if (originalClass.getSuperclass() != twinClass.getSuperclass()) {
            return false;
        }
        List<Field> origFields = instanceFields(originalClass);
        List<Field> twinFields = instanceFields(twinClass);
        if (origFields.size() != twinFields.size()) {
            return false;
        }
        if (origFields.isEmpty()) {
            return true;
        }
        for (int i = 0; i < origFields.size(); i++) {
            Field orig = origFields.get(i);
            Field twin = twinFields.get(i);
            if (!orig.getName().equals(twin.getName()) || orig.getType() != twin.getType()) {
                return false;
            }
            try {
                long origOffset = fieldOffset(orig);
                long twinOffset = fieldOffset(twin);
                if (origOffset < 0L || origOffset != twinOffset) {
                    return false;
                }
            } catch (Throwable throwable) {
                return false;
            }
        }
        return true;
    }

    private static void addInterfaceMethodStubs(ClassNode node, Class<?> originalClass, Set<String> signatures) {
        for (Class<?> iface : originalClass.getInterfaces()) {
            if (iface.isHidden()) {
                continue;
            }
            Method[] methods;
            try {
                methods = iface.getMethods();
            } catch (Throwable throwable) {
                continue;
            }
            for (Method method : methods) {
                int modifiers = method.getModifiers();
                if (Modifier.isStatic(modifiers) || Modifier.isPrivate(modifiers) || method.getDeclaringClass() == Object.class) {
                    continue;
                }
                String descriptor;
                try {
                    descriptor = Type.getMethodDescriptor(method);
                } catch (Throwable throwable) {
                    continue;
                }
                if (!signatures.add(method.getName() + descriptor) || isZenithControlMethod(method.getName())) {
                    continue;
                }
                int access = Opcodes.ACC_PUBLIC;
                MethodNode stubNode = new MethodNode(access, method.getName(), descriptor, null, exceptionNames(method));
                stub(stubNode);
                node.methods.add(stubNode);
            }
        }
    }

    //专属名字
    private static String shadowName(Class<?> originalClass) {
        String packageName = originalClass.getPackageName();
        String className = originalClass.getName().replace('.', '_')
            .replace('/', '_')
            .replace('$', '_');
        String simpleName = "ZenithShadow_" + className;
        return packageName.isEmpty() ? simpleName : packageName.replace('.', '/') + "/" + simpleName;
    }

    /**
     * 给生成类加上重写的方法
     */
    private static Set<String> addOverrides(ClassNode node, Class<?> originalClass) {
        Set<String> signatures = new HashSet<>();
        for (Class<?> type = originalClass; type != null && type != Object.class;
             type = type.getSuperclass()) {
            Method[] declared;
            try {
                declared = type.getDeclaredMethods();
            } catch (Throwable throwable) {
                continue;
            }

            for (Method method : declared) {
                int modifiers = method.getModifiers();
                if (Modifier.isStatic(modifiers) || Modifier.isPrivate(modifiers)) {
                    continue;
                }

                String descriptor;
                try {
                    descriptor = Type.getMethodDescriptor(method);
                } catch (Throwable throwable) {
                    continue;
                }

                if (!signatures.add(method.getName() + descriptor)
                    || Modifier.isFinal(modifiers)
                    || !isVisibleFromTwin(originalClass, method)
                    || isZenithControlMethod(method.getName())) {
                    continue;
                }

                Type returnType = Type.getReturnType(descriptor);
                int access = modifiers & ~(Modifier.STATIC | Modifier.PRIVATE | Modifier.FINAL
                    | Modifier.ABSTRACT | Modifier.NATIVE);
                if (returnType.getSort() == Type.VOID
                    || returnType.getSort() == Type.BOOLEAN
                    || isSpecialFloatMethod(method.getName(), returnType)) {
                    MethodNode stub = new MethodNode(
                        access, method.getName(), descriptor, null, exceptionNames(method)
                    );
                    stub(stub);
                    node.methods.add(stub);
                } else if (returnType.getSort() == Type.OBJECT || returnType.getSort() == Type.ARRAY) {
                    node.methods.add(callSuperMethod(originalClass, method, descriptor, access));
                }
            }
        }
        return signatures;
    }

    /**
     * 为引用返回类型生成调用父类的方法
     */
    private static MethodNode callSuperMethod(
        Class<?> originalClass, Method method, String descriptor, int access) {
        MethodNode childMethod = new MethodNode(access, method.getName(), descriptor, null,
            exceptionNames(method));
        childMethod.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));

        int slot = 1;
        for (Type argument : Type.getArgumentTypes(descriptor)) {
            childMethod.instructions.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
            slot += argument.getSize();
        }

        childMethod.instructions.add(new MethodInsnNode(
            Opcodes.INVOKESPECIAL,
            Type.getInternalName(originalClass),
            method.getName(),
            descriptor,
            false
        ));
        childMethod.instructions.add(new InsnNode(Type.getReturnType(descriptor).getOpcode(Opcodes.IRETURN)));
        childMethod.maxStack = slot + 1;
        childMethod.maxLocals = slot;
        return childMethod;
    }

    //已经处理过private,static方法
    private static boolean isVisibleFromTwin(Class<?> originalClass, Method method) {
        int modifiers = method.getModifiers();
        if (Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers)) {
            return true;
        }
        return packageName(originalClass).equals(packageName(method.getDeclaringClass()));
    }

    private static String packageName(Class<?> type) {
        String name = type.getName();
        int separator = name.lastIndexOf('.');
        return separator < 0 ? "" : name.substring(0, separator);
    }

    private static String[] exceptionNames(Method method) {
        Class<?>[] exceptionTypes;
        try {
            exceptionTypes = method.getExceptionTypes();
        } catch (Throwable throwable) {
            return new String[0];
        }

        ArrayList<String> names = new ArrayList<>(exceptionTypes.length);
        for (Class<?> exceptionType : exceptionTypes) {
            names.add(Type.getInternalName(exceptionType));
        }
        return names.toArray(new String[0]);
    }

    /**
     * 给方法安上返回值
     */
    private static void stub(MethodNode method) {
        method.instructions.clear();
        method.tryCatchBlocks.clear();
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;
        method.access &= ~(Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE);

        Type returnType = Type.getReturnType(method.desc);
        switch (returnType.getSort()) {
            case Type.VOID -> method.instructions.add(new InsnNode(Opcodes.RETURN));
            case Type.BOOLEAN -> {
                method.instructions.add(new InsnNode(booleanValue(method.name)
                    ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                method.instructions.add(new InsnNode(Opcodes.IRETURN));
            }
            case Type.BYTE, Type.CHAR, Type.SHORT, Type.INT ->
                addReturn(method, Opcodes.ICONST_0, Opcodes.IRETURN);
            case Type.FLOAT -> addReturn(method, Opcodes.FCONST_0, Opcodes.FRETURN);
            case Type.LONG -> addReturn(method, Opcodes.LCONST_0, Opcodes.LRETURN);
            case Type.DOUBLE -> addReturn(method, Opcodes.DCONST_0, Opcodes.DRETURN);
            default -> {
                method.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
                method.instructions.add(new InsnNode(Opcodes.ARETURN));
            }
        }

        method.maxStack = 2;
        method.maxLocals = argumentSlots(method) + ((method.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0);
    }

    private static boolean isZenithControlMethod(String name) {
        return name.startsWith("zenith$");
    }

    /**
     * 对生命值类型的方法作特殊处理
     */
    private static boolean isSpecialFloatMethod(String name, Type returnType) {
        return returnType.getSort() == Type.FLOAT
            && ("getHealth".equals(name) || "m_21223_".equals(name)
            || "getMaxHealth".equals(name) || "m_21233_".equals(name));
    }

    private static void addReturn(MethodNode method, int instruction, int returnInstruction) {
        method.instructions.add(new InsnNode(instruction));
        method.instructions.add(new InsnNode(returnInstruction));
    }

    private static int argumentSlots(MethodNode method) {
        int slots = 0;
        for (Type argument : Type.getArgumentTypes(method.desc)) {
            slots += argument.getSize();
        }
        return slots;
    }

    private static boolean booleanValue(String name) {
        return "isRemoved".equals(name)
            || "m_213877_".equals(name)
            || "isRemove".equals(name)
            || "isDeadOrDying".equals(name)
            || "m_21224_".equals(name)
            || "isInvisible".equals(name)
            || "m_20145_".equals(name)
            || "isInvulnerable".equals(name)
            || "m_20147_".equals(name);
    }

    /**
     * 尝试通过缓存获取一个类的字节码
     *
     * @param type 类
     * @return 字节码(找不到就返回null)
     */
    private static byte[] bytesOf(Class<?> type) {
        String binaryName = type.getName();
        int hiddenSuffix = binaryName.indexOf('/');
        if (hiddenSuffix >= 0) {
            binaryName = binaryName.substring(0, hiddenSuffix);
        }

        String resource = binaryName.replace('.', '/') + ".class";
        byte[] cached = BYTES.get(resource);
        if (cached != null) {
            return cached;
        }

        byte[] bytes = read(type.getClassLoader(), resource);
        if (bytes == null) {
            bytes = read(ClassLoader.getSystemClassLoader(), resource);
        }
        if (bytes == null) {
            bytes = readFromMods(resource);
        }
        if (bytes == null) {
            return null;
        }

        try {
            String expected = resource.substring(0, resource.length() - ".class".length());
            if (!expected.equals(new ClassReader(bytes).getClassName())) {
                return null;
            }
        } catch (Throwable throwable) {
            return null;
        }

        BYTES.put(resource, bytes);
        return bytes;
    }

    /**
     * 通过类加载器获取字节码
     */
    private static byte[] read(ClassLoader loader, String resource) {
        if (loader == null) {
            return null;
        }
        try (InputStream input = loader.getResourceAsStream(resource)) {
            return input == null ? null : input.readAllBytes();
        } catch (Throwable throwable) {
            return null;
        }
    }

    /**
     * 通过模组信息获取字节码
     */
    private static byte[] readFromMods(String resource) {
        try {
            for (IModFileInfo modFile : ModList.get().getModFiles()) {
                try {
                    File path = modFile.getFile().getFilePath().toFile();
                    if (path.isFile()) {
                        try (JarFile jar = new JarFile(path)) {
                            JarEntry entry = jar.getJarEntry(resource);
                            if (entry != null) {
                                try (InputStream input = jar.getInputStream(entry)) {
                                    return input.readAllBytes();
                                }
                            }
                        }
                    } else {
                        File file = new File(path, resource);
                        if (file.isFile()) {
                            try (InputStream input = new FileInputStream(file)) {
                                return input.readAllBytes();
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 通过探针检测klass偏移大小
     */
    private static KlassSlot detectKlassSlot() {
        Unsafe unsafe = JavaUtil.UNSAFE.get().get();
        if (unsafe == null) {
            return null;
        }

        try {
            long firstFieldOffset = unsafe.objectFieldOffset(
                HeaderProbe.class.getDeclaredField("value")
            );
            int addressSize = unsafe.addressSize();

            if (addressSize == Integer.BYTES && firstFieldOffset == 8L) {
                return new KlassSlot(4L, Integer.BYTES);
            }
            if (addressSize == Long.BYTES && firstFieldOffset == 12L) {
                return new KlassSlot(8L, Integer.BYTES);
            }
            if (addressSize == Long.BYTES && firstFieldOffset == 16L) {
                return new KlassSlot(8L, Long.BYTES);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
