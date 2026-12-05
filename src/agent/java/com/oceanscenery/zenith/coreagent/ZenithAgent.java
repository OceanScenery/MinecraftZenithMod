package com.oceanscenery.zenith.coreagent;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;

public final class ZenithAgent {
    private static final String CALLBACK = "com.oceanscenery.agent.ZenithAgentCallback";
    private static final String CALLBACK_PROPERTY = "zenith.agent.callback";
    private static final String CALLBACK_ARGS_PROPERTY = "zenith.agent.callback.args";

    private ZenithAgent() {
    }

    public static void premain(String args, Instrumentation instrumentation) throws Exception {
        agentmain(args, instrumentation);
    }

    public static void agentmain(String args, Instrumentation instrumentation) throws Exception {
        String requestedCallback = System.getProperty(CALLBACK_PROPERTY);
        String callbackArgs = requestedCallback == null ? args : System.getProperty(CALLBACK_ARGS_PROPERTY, args);
        String callbackName = requestedCallback == null ? CALLBACK : requestedCallback;
        try {
            for (Class<?> loaded : instrumentation.getAllLoadedClasses()) {
                if (loaded == null || !callbackName.equals(loaded.getName())) {
                    continue;
                }
                Method callback = loaded.getDeclaredMethod("agentCall", String.class, Instrumentation.class);
                callback.setAccessible(true);
                callback.invoke(null, callbackArgs, instrumentation);
                return;
            }
            throw new IllegalStateException("agent loaded failed because of unloaded agent callback: " + callbackName);
        } finally {
            if (requestedCallback != null) {
                System.clearProperty(CALLBACK_PROPERTY);
                System.clearProperty(CALLBACK_ARGS_PROPERTY);
            }
        }
    }
}
