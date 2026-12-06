package com.droidforge.spotifycarbridge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * 0.3.4: Android-free clone of a Car+ {@code CertifiedAppInfo} into an MBS media
 * entry that keeps EVERY field of the original (21-arg primary constructor of
 * Car+ 17.32.1, values read through the public Kotlin getters), changing only
 * {@code launchType=1} and {@code launchParams=SPOTIFY_LAUNCH_PARAMS} (plus an
 * empty appType → "media", same rule as 0.3.7). {@code status} is never changed.
 *
 * <p>Returns {@code null} when the shape does not match exactly (missing getter,
 * getter/parameter type mismatch, missing constructor) so the caller keeps
 * the native entry unchanged until a full-field structural plan is available.
 */
final class CertifiedInfoCloner {

    /** Getter order == Car+ 17.32.1 primary constructor parameter order. */
    static final String[] GETTERS = {
            "getAppName", "getAppPackageName", "getAppVersion",
            "getStatus", "getLaunchType", "getLaunchParams",
            "getAppType", "getSecondaryAppType",
            "getSupportDriveMode", "getSupportCarPlusMode", "getSupportCarFusion",
            "getSupportDoubleOpen", "getEntertainmentApp", "getExperimentalApp",
            "getDoubleOpenMinVersion", "getIconUrl", "getSize",
            "getDeveloper", "getVerName", "getDisplayParams", "getLocalLabApp",
    };

    static final Class<?>[] CTOR_TYPES = {
            String.class, String.class, String.class,
            int.class, int.class, String.class,
            String.class, String.class,
            boolean.class, boolean.class, boolean.class,
            boolean.class, boolean.class, boolean.class,
            String.class, String.class, Long.class,
            String.class, String.class, String.class, boolean.class,
    };

    static final int IDX_APP_NAME = 0;
    static final int IDX_PKG = 1;
    static final int IDX_VERSION = 2;
    static final int IDX_STATUS = 3;
    static final int IDX_LAUNCH_TYPE = 4;
    static final int IDX_LAUNCH_PARAMS = 5;
    static final int IDX_APP_TYPE = 6;
    static final int IDX_SECONDARY = 7;

    static final class Result {
        final Object clone;
        final Object[] before;
        final Object[] after;

        Result(Object clone, Object[] before, Object[] after) {
            this.clone = clone;
            this.before = before;
            this.after = after;
        }
    }

    private CertifiedInfoCloner() {
    }

    /**
     * @param fallbackVersion used only when the original appVersion is null/empty
     *                        (Kotlin non-null parameter); may be null → "1".
     * @return full-field media clone, or null when the 21-field shape does not match.
     * @throws Exception only from the reflective calls of a matched shape.
     */
    static Result cloneAsMedia(Object original, Class<?> infoClz, String fallbackVersion)
            throws Exception {
        if (original == null || infoClz == null || !infoClz.isInstance(original)) {
            return null;
        }
        int fieldCount=0;for(java.lang.reflect.Field field:infoClz.getDeclaredFields())if(!java.lang.reflect.Modifier.isStatic(field.getModifiers()))fieldCount++;
        if(fieldCount!=GETTERS.length)return null; // Never drop newly added fields before async schema binding.
        Constructor<?> ctor;
        try {
            ctor = infoClz.getDeclaredConstructor(CTOR_TYPES);
        } catch (NoSuchMethodException e) {
            return null;
        }
        Method[] getters = new Method[GETTERS.length];
        for (int i = 0; i < GETTERS.length; i++) {
            Method m;
            try {
                m = infoClz.getMethod(GETTERS[i]);
            } catch (NoSuchMethodException e) {
                return null;
            }
            if (m.getReturnType() != CTOR_TYPES[i]) {
                return null;
            }
            getters[i] = m;
        }
        Object[] before = new Object[GETTERS.length];
        for (int i = 0; i < getters.length; i++) {
            before[i] = getters[i].invoke(original);
        }
        Object[] args = before.clone();
        args[IDX_LAUNCH_TYPE] = 1;
        args[IDX_LAUNCH_PARAMS] = BridgeConfig.SPOTIFY_LAUNCH_PARAMS;
        if (isEmpty(args[IDX_APP_TYPE])) {
            args[IDX_APP_TYPE] = "media";
        }
        // Kotlin non-null parameters (checkNotNullParameter) — same fallbacks as 0.3.7.
        if (isEmpty(args[IDX_APP_NAME])) {
            args[IDX_APP_NAME] = "Spotify";
        }
        if (isEmpty(args[IDX_PKG])) {
            args[IDX_PKG] = BridgeConfig.SPOTIFY_PACKAGE;
        }
        if (isEmpty(args[IDX_VERSION])) {
            args[IDX_VERSION] = isEmpty(fallbackVersion) ? "1" : fallbackVersion;
        }
        ctor.setAccessible(true);
        Object clone = ctor.newInstance(args);
        for(int i=0;i<getters.length;i++)if(!java.util.Objects.deepEquals(args[i],getters[i].invoke(clone)))return null;
        return new Result(clone, before, args);
    }

    /** Key fields for the state log (no icon URL / display params content). */
    static String describe(Object[] v) {
        if (v == null || v.length != GETTERS.length) {
            return "?";
        }
        return "lt=" + v[IDX_LAUNCH_TYPE]
                + " status=" + v[IDX_STATUS]
                + " appType=" + v[IDX_APP_TYPE]
                + " secType=" + v[IDX_SECONDARY]
                + " ver=" + v[IDX_VERSION]
                + " params=" + v[IDX_LAUNCH_PARAMS]
                + " drive=" + v[8] + " carPlus=" + v[9] + " fusion=" + v[10]
                + " dblOpen=" + v[11]
                + " icon=" + (v[15] != null ? "set" : "null")
                + " verName=" + v[18]
                + " display=" + (v[19] != null ? "set" : "null")
                + " localLab=" + v[20];
    }

    private static boolean isEmpty(Object o) {
        return o == null || (o instanceof String && ((String) o).isEmpty());
    }
}
