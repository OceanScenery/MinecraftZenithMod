package com.oceanscenery.agent.util;

import java.util.Optional;

public final class IgnoreRunner {
    @FunctionalInterface
    public interface ThrowableRunnable {
        void run() throws Throwable;
    }

    @FunctionalInterface
    public interface ThrowableCaller<T> {
        T call() throws Throwable;
    }

    public static boolean ignoreRun(ThrowableRunnable r) {
        try {
            r.run();
        } catch (Throwable ignored) {
            return false;
        }
        return true;
    }

    public static <T> Optional<T> ignoreCall(ThrowableCaller<T> caller) {
        try {
            return Optional.of(caller.call());
        } catch (Throwable t) {
            return Optional.empty();
        }
    }
}
