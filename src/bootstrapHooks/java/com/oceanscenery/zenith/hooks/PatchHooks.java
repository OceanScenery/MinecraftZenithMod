package com.oceanscenery.zenith.hooks;

import java.util.Set;

public final class PatchHooks {
    private static final Set<String> EXCLUDED = Set.of(
        "java/", "javax/", "jdk/", "sun/", "com/sun/", "com/oceanscenery"
    );

    private PatchHooks() {
    }

    private static boolean excluded(String className) {
        for (String prefix : EXCLUDED) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public static boolean check(String className) {
        if (className == null) {
            return false;
        }
        return !excluded(className);
    }
}
