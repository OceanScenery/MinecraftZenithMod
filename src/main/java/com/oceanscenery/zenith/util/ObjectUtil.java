package com.oceanscenery.zenith.util;

public class ObjectUtil {
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public static boolean checkNonNull(Object... objects) {
        if (objects == null) {
            return false;
        }
        for (Object o : objects) {
            if (o == null) {
                return false;
            }
        }
        return true;
    }

    public static boolean equalsAny(Object value, Object... matched) {
        if (value == null) {
            return !checkNonNull(matched);
        }
        if (!checkNonNull(matched)) {
            return false;
        }
        for (Object o : matched) {
            if (value.equals(o)) {
                return true;
            }
        }
        return false;
    }

    public static boolean referMatchAny(Object value, Object... matched) {
        if (matched == null) {
            return false;
        }
        for (Object o : matched) {
            if (value == o) {
                return true;
            }
        }
        return false;
    }
}
