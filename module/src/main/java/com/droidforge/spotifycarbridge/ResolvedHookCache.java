package com.droidforge.spotifycarbridge;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

/**
 * Fail-closed, APK-fingerprinted persistent cache for structural DEX resolve results.
 *
 * <p>Stores resolved hook coordinates in the target app's private cache directory keyed by
 * exact {@code (apkPath, apkSize, apkLastModified, moduleVersionCode)}. Any mismatch
 * (app update, module update, missing/corrupt entry) invalidates the cache immediately.
 * Callers MUST still verify reflected class/method/field signatures before installing hooks.
 */
final class ResolvedHookCache {
    private static final String CACHE_FILE_NAME = "scb-hook-cache-v1.properties";

    private static final String K_APK_PATH = "apk.path";
    private static final String K_APK_SIZE = "apk.size";
    private static final String K_APK_MTIME = "apk.mtime";
    private static final String K_MOD_VCODE = "mod.vcode";

    private static final String K_SP_CFG_CLS = "sp.cfg.cls";
    private static final String K_SP_CFG_MET = "sp.cfg.met";
    private static final String K_SP_TRUST_CLS = "sp.trust.cls";
    private static final String K_SP_TRUST_MET = "sp.trust.met";
    private static final String K_SP_ONGET = "sp.onget.met";

    private static final String K_CAR_CYCLE = "car.mode.cycle";
    private static final String K_CAR_WL_CLS = "car.wl.cls";
    private static final String K_CAR_WL_FLD = "car.wl.fld";

    /** Guards entire read-modify-write and invalidate cycles against lost updates across resolver threads. */
    private static final Object IO_LOCK = new Object();

    private ResolvedHookCache() {}

    static File cacheFileForDataDir(String dataDir) {
        if (dataDir == null || dataDir.isEmpty()) return null;
        File dir = new File(dataDir, "cache");
        return new File(dir, CACHE_FILE_NAME);
    }

    static ResolvedSpotifyHooks readSpotifyHooks(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        if (p == null) return null;
        String cfgCls = nonEmpty(p.getProperty(K_SP_CFG_CLS));
        String cfgMet = nonEmpty(p.getProperty(K_SP_CFG_MET));
        String trustCls = nonEmpty(p.getProperty(K_SP_TRUST_CLS));
        String trustMet = nonEmpty(p.getProperty(K_SP_TRUST_MET));
        String onGet = nonEmpty(p.getProperty(K_SP_ONGET));
        if (cfgCls == null || cfgMet == null || trustCls == null || trustMet == null) {
            return null;
        }
        return new ResolvedSpotifyHooks(cfgCls, cfgMet, trustCls, trustMet, onGet);
    }

    static void writeSpotifyHooks(File cacheFile, File apk, int moduleVersionCode, ResolvedSpotifyHooks hooks) {
        if (cacheFile == null || apk == null || hooks == null) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            p.setProperty(K_SP_CFG_CLS, hooks.configuratorClass);
            p.setProperty(K_SP_CFG_MET, hooks.configuratorMethod);
            p.setProperty(K_SP_TRUST_CLS, hooks.trustClass);
            p.setProperty(K_SP_TRUST_MET, hooks.trustMethod);
            if (hooks.onGetRootMethod != null && !hooks.onGetRootMethod.isEmpty()) {
                p.setProperty(K_SP_ONGET, hooks.onGetRootMethod);
            } else {
                p.remove(K_SP_ONGET);
            }
            saveAtomic(cacheFile, p);
        }
    }

    static String readCarCycleMethod(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        return p == null ? null : nonEmpty(p.getProperty(K_CAR_CYCLE));
    }

    static void writeCarCycleMethod(File cacheFile, File apk, int moduleVersionCode, String methodName) {
        if (cacheFile == null || apk == null || methodName == null || methodName.isEmpty()) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            p.setProperty(K_CAR_CYCLE, methodName);
            saveAtomic(cacheFile, p);
        }
    }

    static CarPlusLyricsWhitelistBridge.FieldRef readCarWhitelistRef(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        if (p == null) return null;
        String cls = nonEmpty(p.getProperty(K_CAR_WL_CLS));
        String fld = nonEmpty(p.getProperty(K_CAR_WL_FLD));
        if (cls == null || fld == null) return null;
        return new CarPlusLyricsWhitelistBridge.FieldRef(cls, fld);
    }

    static void writeCarWhitelistRef(File cacheFile, File apk, int moduleVersionCode, CarPlusLyricsWhitelistBridge.FieldRef ref) {
        if (cacheFile == null || apk == null || ref == null) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            p.setProperty(K_CAR_WL_CLS, ref.ownerBinary);
            p.setProperty(K_CAR_WL_FLD, ref.name);
            saveAtomic(cacheFile, p);
        }
    }

    static void invalidate(File cacheFile) {
        if (cacheFile == null) return;
        synchronized (IO_LOCK) {
            try {
                if (cacheFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheFile.delete();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static Properties loadMatching(File cacheFile, File apk, int moduleVersionCode) {
        if (cacheFile == null || apk == null || !apk.isFile()) return null;
        synchronized (IO_LOCK) {
            if (!cacheFile.isFile()) return null;
            Properties p = new Properties();
            try (FileInputStream fis = new FileInputStream(cacheFile)) {
                p.load(fis);
            } catch (Throwable t) {
                return null;
            }
            String wantPath = apk.getAbsolutePath();
            String wantSize = Long.toString(apk.length());
            String wantMtime = Long.toString(apk.lastModified());
            String wantVcode = Integer.toString(moduleVersionCode);
            if (!wantPath.equals(p.getProperty(K_APK_PATH))) return null;
            if (!wantSize.equals(p.getProperty(K_APK_SIZE))) return null;
            if (!wantMtime.equals(p.getProperty(K_APK_MTIME))) return null;
            if (!wantVcode.equals(p.getProperty(K_MOD_VCODE))) return null;
            return p;
        }
    }

    private static synchronized Properties loadOrFresh(File cacheFile, File apk, int moduleVersionCode) {
        Properties existing = loadMatching(cacheFile, apk, moduleVersionCode);
        if (existing != null) return existing;
        Properties p = new Properties();
        p.setProperty(K_APK_PATH, apk.getAbsolutePath());
        p.setProperty(K_APK_SIZE, Long.toString(apk.length()));
        p.setProperty(K_APK_MTIME, Long.toString(apk.lastModified()));
        p.setProperty(K_MOD_VCODE, Integer.toString(moduleVersionCode));
        return p;
    }

    private static synchronized void saveAtomic(File cacheFile, Properties p) {
        try {
            File parent = cacheFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            File tmp = new File(parent, cacheFile.getName() + ".tmp." + Thread.currentThread().getId());
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                p.store(fos, "SpotifyCarBridge structural cache");
                fos.flush();
            }
            if (!tmp.renameTo(cacheFile)) {
                try (FileOutputStream fos = new FileOutputStream(cacheFile)) {
                    p.store(fos, "SpotifyCarBridge structural cache");
                    fos.flush();
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Throwable ignored) {
            // Best-effort cache; never disrupt host process.
        }
    }

    private static String nonEmpty(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
