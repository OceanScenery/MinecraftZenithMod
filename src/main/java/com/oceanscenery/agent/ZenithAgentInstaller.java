package com.oceanscenery.agent;

import com.oceanscenery.agent.util.MethodConst;
import com.oceanscenery.zenith.TheZenithMod;
import com.sun.jna.*;
import com.sun.jna.ptr.IntByReference;
import sun.misc.Unsafe;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@SuppressWarnings("removal")
public final class ZenithAgentInstaller {
    private static final String AGENT_RESOURCE = "/zenith_agent.jar";
    private static final String AGENT_CALLBACK = "com.oceanscenery.agent.ZenithAgentCallback";
    private static final String CALLBACK_PROPERTY = "zenith.agent.callback";
    private static final String CALLBACK_ARGS_PROPERTY = "zenith.agent.callback.args";
    private static final String SELF_ATTACH_PROPERTY = "jdk.attach.allowAttachSelf";

    private static final boolean FORCE_USE_LOAD_AGENT = Boolean.getBoolean("zenith.agent.config.force_load_agent_without_touch");

    private static boolean failed = false;
    private static boolean attempted = false;
    private static boolean lateAttempted = false;
    private static boolean preAttempted = false;

    private ZenithAgentInstaller() {
    }

    private static class AgentJarHolder {
        private static Path agentJar = null;

        public static Path getAgentJar() {
            if (agentJar != null) {
                return agentJar;
            } else {
                try {
                    agentJar = extractAgentJar();
                    return agentJar;
                } catch (Exception e) {
                    agentJar = null;
                    return null;
                }
            }
        }
    }

    public static synchronized void install() {
        Path agentFile = null;
        if (attempted || failed) {
            return;
        }
        attempted = true;

        try {
            Path agentJar = AgentJarHolder.getAgentJar();
            agentFile = agentJar;
            if (agentFile == null) {
                return;
            }

            if (FORCE_USE_LOAD_AGENT) {
                throw new RuntimeException("调试选项");
            }

            allowSelfAttach();
            attach(agentJar, null);

            TheZenithMod.LOGGER.info("[ZenithAgent] process transformer to bytecode");
        } catch (Throwable t1) {
            TheZenithMod.LOGGER.error("[ZenithAgent] failed to registry agent", t1);
            try {
                if (agentFile == null) {
                    TheZenithMod.LOGGER.error("[ZenithAgent] failed to load agent jar file.");
                    return;
                }

                loadAgentWithoutAttach(agentFile, null);
            } catch (Throwable t2) {
                TheZenithMod.LOGGER.error("[ZenithAgent] in-process loadAgent failed", t2);
                failed = !loadAgentViaNative(agentFile, null);
            }
        }
    }

    public static synchronized void installLateAgent() {
        if (lateAttempted) {
            return;
        }
        lateAttempted = true;

        Path agentJar = AgentJarHolder.getAgentJar();
        if (agentJar == null) {
            TheZenithMod.LOGGER.error("[ZenithAgent] failed to load agent jar file for the late agent.");
            return;
        }

        try {
            allowSelfAttach();
            attach(agentJar, ZenithAgentCallback.LATE_AGENT_ARGS);
            TheZenithMod.LOGGER.info("[ZenithAgent] late agent attached");
        } catch (Throwable t1) {
            TheZenithMod.LOGGER.error("[ZenithAgent] failed to attach the late agent", t1);
            try {
                loadAgentWithoutAttach(agentJar, ZenithAgentCallback.LATE_AGENT_ARGS);
                TheZenithMod.LOGGER.info("[ZenithAgent] late agent loaded in-process");
            } catch (Throwable t2) {
                TheZenithMod.LOGGER.error("[ZenithAgent] in-process late loadAgent failed", t2);
                loadAgentViaNative(agentJar, ZenithAgentCallback.LATE_AGENT_ARGS);
            }
        }
    }

    public static synchronized void installPreAgent() {
        if (preAttempted) {
            return;
        }
        preAttempted = true;
        Path agentJar = AgentJarHolder.getAgentJar();
        if (agentJar == null) {
            TheZenithMod.LOGGER.error("[ZenithAgent] failed to load agent jar file for the pre agent.");
            return;
        }

        try {
            loadAgentWithoutAttach(agentJar, ZenithAgentCallback.PRE_AGENT_ARGS);
            TheZenithMod.LOGGER.info("[ZenithAgent] pre agent loaded in-process");
        } catch (Throwable failure) {
            TheZenithMod.LOGGER.error("[ZenithAgent] in-process pre loadAgent failed", failure);
            loadAgentViaNative(agentJar, ZenithAgentCallback.PRE_AGENT_ARGS);
        }
    }

    private static Path extractAgentJar() throws Exception {
        try (InputStream input = ZenithAgentInstaller.class.getResourceAsStream(AGENT_RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("found no inner jar source " + AGENT_RESOURCE + " which may be build error");
            }
            Path target = Files.createTempFile("zenith_agent", ".jar");
            target.toFile().deleteOnExit();
            try (OutputStream output = Files.newOutputStream(target)) {
                input.transferTo(output);
            }
            return target;
        }
    }

    private static void allowSelfAttach() throws Exception {
        if ("true".equalsIgnoreCase(System.getProperty(SELF_ATTACH_PROPERTY))) {
            return;
        }

        Class<?> hotSpotVirtualMachine = Class.forName("sun.tools.attach.HotSpotVirtualMachine");
        Field allowAttachSelf = hotSpotVirtualMachine.getDeclaredField("ALLOW_ATTACH_SELF");

        Unsafe unsafe = getUnsafe();
        var base = unsafe.staticFieldBase(allowAttachSelf);
        long offset = unsafe.staticFieldOffset(allowAttachSelf);
        unsafe.putBoolean(base, offset, true);

        TheZenithMod.LOGGER.info("[ZenithAgent] turn ALLOW_ATTACH_SELF into true.");
    }

    private static void attach(Path agentJar, String options) throws Exception {
        Class<?> virtualMachine = Class.forName("com.sun.tools.attach.VirtualMachine");
        String pid = String.valueOf(ProcessHandle.current().pid());

        TheZenithMod.LOGGER.info("[ZenithAgent] attaching agent to pid {} (options={})", pid, options);
        Object vm = virtualMachine.getMethod("attach", String.class).invoke(null, pid);
        try {
            String path = agentJar.toAbsolutePath().toString();
            if (options == null) {
                virtualMachine.getMethod("loadAgent", String.class).invoke(vm, path);
            } else {
                virtualMachine.getMethod("loadAgent", String.class, String.class).invoke(vm, path, options);
            }
        } finally {
            virtualMachine.getMethod("detach").invoke(vm);
        }
    }

    private static Unsafe getUnsafe() throws Exception {
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field theUnsafe = unsafeType.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        return (Unsafe) unsafe;
    }

    private static MethodHandles.Lookup implLookup() throws Exception {
        Class<?> lookupClass = Class.forName("java.lang.invoke.MethodHandles$Lookup");
        Field f = lookupClass.getDeclaredField("IMPL_LOOKUP");//这个字段没有被过滤
        Unsafe unsafe = getUnsafe();
        Object base = unsafe.staticFieldBase(f);
        long off = unsafe.staticFieldOffset(f);
        return (MethodHandles.Lookup) unsafe.getObject(base, off);
    }

    private static void loadAgentWithoutAttach(Path agentJar, String options) throws Throwable {
        String path = agentJar.toAbsolutePath().toString();
        MethodHandles.Lookup lookup = implLookup();
        ClassLoader system = ClassLoader.getSystemClassLoader();
        MethodHandle append = lookup.findVirtual(
            system.getClass(),
            "appendToClassPathForInstrumentation",
            MethodType.methodType(void.class, String.class)
        );
        append.invoke(system, path);

        Class.forName(AGENT_CALLBACK, false, ZenithAgentInstaller.class.getClassLoader());
        String previousCallback = System.getProperty(CALLBACK_PROPERTY);
        String previousArgs = System.getProperty(CALLBACK_ARGS_PROPERTY);
        System.setProperty(CALLBACK_PROPERTY, AGENT_CALLBACK);
        if (options == null) {
            System.clearProperty(CALLBACK_ARGS_PROPERTY);
        } else {
            System.setProperty(CALLBACK_ARGS_PROPERTY, options);
        }

        try {
            Class<?> instrumentationImpl = Class.forName(MethodConst.ClassName.INSTRUMENTATION_IMPL.replace('/', '.'));
            MethodHandle loadAgent;
            try {
                loadAgent = lookup.findStatic(
                    instrumentationImpl,
                    "loadAgent",
                    MethodType.methodType(void.class, String.class)
                );
            } catch (NoSuchMethodException ignored) {
                loadAgent = lookup.findStatic(
                    instrumentationImpl,
                    "loadAgent0",
                    MethodType.methodType(void.class, String.class)
                );
            }
            loadAgent.invoke(path);
        } finally {
            restoreProperty(CALLBACK_PROPERTY, previousCallback);
            restoreProperty(CALLBACK_ARGS_PROPERTY, previousArgs);
        }
    }

    private static void restoreProperty(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private static Pointer javaVm() {
        NativeLibrary jvm = NativeLibrary.getInstance("jvm");
        Function getCreatedJavaVms = jvm.getFunction("JNI_GetCreatedJavaVMs");

        Memory vmBuffer = new Memory(Native.POINTER_SIZE);
        vmBuffer.clear();
        IntByReference vmCount = new IntByReference();

        int result = getCreatedJavaVms.invokeInt(new Object[]{vmBuffer, 1, vmCount.getPointer()});

        Pointer vm = vmBuffer.getPointer(0);
        if (result != 0 || vmCount.getValue() == 0 || vm == null) {
            throw new IllegalStateException("Failed to get vm: " + result);
        }
        return vm;
    }

    private static NativeLibrary instruments() throws ClassNotFoundException {
        Class.forName(MethodConst.ClassName.INSTRUMENTATION_IMPL.replace('/', '.'));
        try {
            return NativeLibrary.getInstance("instrument");
        } catch (UnsatisfiedLinkError ignored) {
        }

        String fileName = System.mapLibraryName("instrument");
        Path javaHome = Path.of(System.getProperty("java.home"));
        List<Path> candidates = List.of(
            javaHome.resolve("bin").resolve(fileName),
            javaHome.resolve("lib").resolve(fileName),
            javaHome.resolve("lib/server").resolve(fileName)
        );
        for (Path possible : candidates) {
            if (Files.isRegularFile(possible)) {
                return NativeLibrary.getInstance(possible.toAbsolutePath().toString());
            }
        }

        throw new UnsatisfiedLinkError(
            "Cannot find native instrument library: " + fileName
        );
    }

    private static boolean loadAgentViaNative(Path agentJar, String options) {
        if (agentJar == null) {
            return false;
        }
        String path = agentJar.toAbsolutePath().normalize().toString();

        try {
            Pointer javaVm = javaVm();
            NativeLibrary inst = instruments();
            Function agentOnAttach = inst.getFunction("Agent_OnAttach");

            Class.forName(AGENT_CALLBACK, false, ZenithAgentInstaller.class.getClassLoader());

            String previousCallback = System.getProperty(CALLBACK_PROPERTY);
            String previousArgs = System.getProperty(CALLBACK_ARGS_PROPERTY);

            System.setProperty(CALLBACK_PROPERTY, AGENT_CALLBACK);
            if (options == null) {
                System.clearProperty(CALLBACK_ARGS_PROPERTY);
            } else {
                System.setProperty(CALLBACK_ARGS_PROPERTY, options);
            }

            try {
                int result = agentOnAttach.invokeInt(new Object[]{
                    javaVm,
                    path,
                    Pointer.NULL
                });

                if (result != 0) {
                    throw new IllegalStateException("Agent_OnAttach failed: " + result);
                }
            } finally {
                restoreProperty(CALLBACK_PROPERTY, previousCallback);
                restoreProperty(CALLBACK_ARGS_PROPERTY, previousArgs);
            }
            return true;
        } catch (Throwable t) {
            TheZenithMod.LOGGER.error("[ZenithAgent] failed to load agent via native instrument.", t);
            return false;
        }
    }

    /*
    private static void loadAgentViaJmx(Path agentJar) throws Throwable {
        if (ModuleLayer.boot().findModule("jdk.management").isEmpty()) {
            throw new IllegalStateException("jdk.management未加载");
        }
        Path tmp = Files.createTempDirectory("zenith-instrument");
        String libName = System.getProperty("os.name").toLowerCase().contains("win") ? "instrument.dll" : "libinstrument.so";
        Path instrument = tmp.resolve(libName);

        Files.copy(
            Path.of(System.getProperty("java.home"), "bin", libName),
            instrument,
            StandardCopyOption.REPLACE_EXISTING
        );

        MBeanServer server = ManagementFactory.getPlatformMBeanServer();
        ObjectName name = new ObjectName("com.sun.management:type=DiagnosticCommand");

        Object result = server.invoke(
            name, "jvmtiAgentLoad", new Object[]{new String[]{instrument.toString(), agentJar.toString()}},
            new String[]{"[Ljava.lang.String;"}
        );

        TheZenithMod.LOGGER.info("[ZenithAgent] jvmtiAgentLoad => {}", result);
        if (!String.valueOf(result).contains("0")) {
            throw new RuntimeException("jmx加载agent失败");
        }
    }
    */
}
