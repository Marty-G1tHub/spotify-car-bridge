package com.droidforge.spotifycarbridge;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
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

    private static final String K_CAR_COMPAT_COL_CLS = "car.compat.collector.cls";
    private static final String K_CAR_COMPAT_COL_MET = "car.compat.collector.met";
    private static final String K_CAR_COMPAT_MOD_COMP = "car.compat.model.components";
    private static final String K_CAR_COMPAT_MOD_GET = "car.compat.model.getters";
    private static final String K_CAR_COMPAT_MOD_COPY = "car.compat.model.copy";

    private static final String K_SP_LYR_LOC_ENTITY = "sp.lyr.local.entity";
    private static final String K_SP_LYR_LOC_LINE = "sp.lyr.local.line";

    private static final String K_SP_LYR_ON_ROOT = "sp.lyr.on.root";
    private static final String K_SP_LYR_ON_PAYLOAD = "sp.lyr.on.payload";
    private static final String K_SP_LYR_ON_LINE = "sp.lyr.on.line";
    private static final String K_SP_LYR_ON_PAYLOAD_FLD = "sp.lyr.on.payload.fld";
    private static final String K_SP_LYR_ON_LINES_FLD = "sp.lyr.on.lines.fld";
    private static final String K_SP_LYR_ON_SYNC_FLD = "sp.lyr.on.sync.fld";
    private static final String K_SP_LYR_ON_LANG_FLD = "sp.lyr.on.lang.fld";
    private static final String K_SP_LYR_ON_CAP_FLD = "sp.lyr.on.cap.fld";
    private static final String K_SP_LYR_ON_TIME_FLD = "sp.lyr.on.time.fld";
    private static final String K_SP_LYR_ON_TEXT_FLD = "sp.lyr.on.text.fld";
    private static final String K_SP_LYR_ON_REQ_CLS = "sp.lyr.on.req.cls";
    private static final String K_SP_LYR_ON_REQ_MET = "sp.lyr.on.req.met";
    private static final String K_SP_LYR_ON_REQ_CTX = "sp.lyr.on.req.ctx";

    private static final String K_SP_LYR_UI_MODEL = "sp.lyr.ui.model";
    private static final String K_SP_LYR_UI_URI_FLD = "sp.lyr.ui.uri.fld";
    private static final String K_SP_LYR_UI_ROOT_FLD = "sp.lyr.ui.root.fld";
    private static final String K_SP_LYR_UI_CONS_CLS = "sp.lyr.ui.cons.cls";
    private static final String K_SP_LYR_UI_CONS_MET = "sp.lyr.ui.cons.met";

    static final class CachedCarCompat {
        final String collectorOwner;
        final String collectorMethod;
        final Map<Integer, String> modelComponents;
        final Map<String, String> modelGetters;
        final String modelCopyMethod;

        CachedCarCompat(
                String collectorOwner,
                String collectorMethod,
                Map<Integer, String> modelComponents,
                Map<String, String> modelGetters,
                String modelCopyMethod) {
            this.collectorOwner = collectorOwner;
            this.collectorMethod = collectorMethod;
            this.modelComponents = modelComponents == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(modelComponents));
            this.modelGetters = modelGetters == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(modelGetters));
            this.modelCopyMethod = modelCopyMethod;
        }

        boolean hasCollector() {
            return collectorOwner != null && collectorMethod != null;
        }

        boolean hasModel() {
            return modelComponents != null && !modelComponents.isEmpty()
                    && modelGetters != null && !modelGetters.isEmpty()
                    && modelCopyMethod != null;
        }
    }

    static final class CachedLocalLyrics {
        final String entityClass;
        final String lineClass;

        CachedLocalLyrics(String entityClass, String lineClass) {
            this.entityClass = entityClass;
            this.lineClass = lineClass;
        }
    }

    static final class CachedOnlineLyrics {
        final String rootClass;
        final String payloadClass;
        final String lineClass;
        final String payloadField;
        final String linesField;
        final String syncField;
        final String languageField;
        final String capField;
        final String timeField;
        final String textField;
        final String requestOwner;
        final String requestName;
        final String requestContextClass;

        CachedOnlineLyrics(
                String rootClass, String payloadClass, String lineClass,
                String payloadField, String linesField, String syncField,
                String languageField, String capField, String timeField, String textField,
                String requestOwner, String requestName, String requestContextClass) {
            this.rootClass = rootClass;
            this.payloadClass = payloadClass;
            this.lineClass = lineClass;
            this.payloadField = payloadField;
            this.linesField = linesField;
            this.syncField = syncField;
            this.languageField = languageField;
            this.capField = capField;
            this.timeField = timeField;
            this.textField = textField;
            this.requestOwner = requestOwner;
            this.requestName = requestName;
            this.requestContextClass = requestContextClass;
        }
    }

    static final class CachedUiLyrics {
        final String modelClass;
        final String uriField;
        final String rootField;
        final String consumerOwner;
        final String consumerName;

        CachedUiLyrics(String modelClass, String uriField, String rootField, String consumerOwner, String consumerName) {
            this.modelClass = modelClass;
            this.uriField = uriField;
            this.rootField = rootField;
            this.consumerOwner = consumerOwner;
            this.consumerName = consumerName;
        }
    }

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

    static CachedCarCompat readCarCompat(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        if (p == null) return null;
        String colCls = nonEmpty(p.getProperty(K_CAR_COMPAT_COL_CLS));
        String colMet = nonEmpty(p.getProperty(K_CAR_COMPAT_COL_MET));
        if (colCls == null || colMet == null) {
            colCls = null;
            colMet = null;
        }
        Map<Integer, String> comps = decodeIntMap(p.getProperty(K_CAR_COMPAT_MOD_COMP));
        Map<String, String> getters = decodeStringMap(p.getProperty(K_CAR_COMPAT_MOD_GET));
        String copyMet = nonEmpty(p.getProperty(K_CAR_COMPAT_MOD_COPY));
        if (comps == null || getters == null || copyMet == null) {
            comps = null;
            getters = null;
            copyMet = null;
        }
        if (colCls == null && comps == null) return null;
        return new CachedCarCompat(colCls, colMet, comps, getters, copyMet);
    }

    static void writeCarCompat(File cacheFile, File apk, int moduleVersionCode, CachedCarCompat compat) {
        if (cacheFile == null || apk == null || compat == null) return;
        if (!compat.hasCollector() && !compat.hasModel()) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            if (compat.hasCollector()) {
                p.setProperty(K_CAR_COMPAT_COL_CLS, compat.collectorOwner);
                p.setProperty(K_CAR_COMPAT_COL_MET, compat.collectorMethod);
            }
            if (compat.hasModel()) {
                p.setProperty(K_CAR_COMPAT_MOD_COMP, encodeIntMap(compat.modelComponents));
                p.setProperty(K_CAR_COMPAT_MOD_GET, encodeStringMap(compat.modelGetters));
                p.setProperty(K_CAR_COMPAT_MOD_COPY, compat.modelCopyMethod);
            }
            saveAtomic(cacheFile, p);
        }
    }

    static CachedLocalLyrics readSpotifyLocalLyrics(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        if (p == null) return null;
        String entity = nonEmpty(p.getProperty(K_SP_LYR_LOC_ENTITY));
        String line = nonEmpty(p.getProperty(K_SP_LYR_LOC_LINE));
        if (entity == null || line == null) return null;
        return new CachedLocalLyrics(entity, line);
    }

    static void writeSpotifyLocalLyrics(File cacheFile, File apk, int moduleVersionCode, CachedLocalLyrics local) {
        if (cacheFile == null || apk == null || local == null) return;
        if (nonEmpty(local.entityClass) == null || nonEmpty(local.lineClass) == null) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            p.setProperty(K_SP_LYR_LOC_ENTITY, local.entityClass);
            p.setProperty(K_SP_LYR_LOC_LINE, local.lineClass);
            saveAtomic(cacheFile, p);
        }
    }

    static CachedOnlineLyrics readSpotifyOnlineLyrics(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        if (p == null) return null;
        String root = nonEmpty(p.getProperty(K_SP_LYR_ON_ROOT));
        String payload = nonEmpty(p.getProperty(K_SP_LYR_ON_PAYLOAD));
        String line = nonEmpty(p.getProperty(K_SP_LYR_ON_LINE));
        String payloadFld = nonEmpty(p.getProperty(K_SP_LYR_ON_PAYLOAD_FLD));
        String linesFld = nonEmpty(p.getProperty(K_SP_LYR_ON_LINES_FLD));
        String syncFld = nonEmpty(p.getProperty(K_SP_LYR_ON_SYNC_FLD));
        String langFld = nonEmpty(p.getProperty(K_SP_LYR_ON_LANG_FLD));
        String capFld = nonEmpty(p.getProperty(K_SP_LYR_ON_CAP_FLD));
        String timeFld = nonEmpty(p.getProperty(K_SP_LYR_ON_TIME_FLD));
        String textFld = nonEmpty(p.getProperty(K_SP_LYR_ON_TEXT_FLD));
        String reqCls = nonEmpty(p.getProperty(K_SP_LYR_ON_REQ_CLS));
        String reqMet = nonEmpty(p.getProperty(K_SP_LYR_ON_REQ_MET));
        String reqCtx = nonEmpty(p.getProperty(K_SP_LYR_ON_REQ_CTX));
        if (root == null || payload == null || line == null
                || payloadFld == null || linesFld == null || syncFld == null
                || langFld == null || capFld == null || timeFld == null || textFld == null
                || reqCls == null || reqMet == null || reqCtx == null) {
            return null;
        }
        return new CachedOnlineLyrics(
                root, payload, line,
                payloadFld, linesFld, syncFld, langFld, capFld, timeFld, textFld,
                reqCls, reqMet, reqCtx);
    }

    static void writeSpotifyOnlineLyrics(File cacheFile, File apk, int moduleVersionCode, CachedOnlineLyrics online) {
        if (cacheFile == null || apk == null || online == null) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            p.setProperty(K_SP_LYR_ON_ROOT, online.rootClass);
            p.setProperty(K_SP_LYR_ON_PAYLOAD, online.payloadClass);
            p.setProperty(K_SP_LYR_ON_LINE, online.lineClass);
            p.setProperty(K_SP_LYR_ON_PAYLOAD_FLD, online.payloadField);
            p.setProperty(K_SP_LYR_ON_LINES_FLD, online.linesField);
            p.setProperty(K_SP_LYR_ON_SYNC_FLD, online.syncField);
            p.setProperty(K_SP_LYR_ON_LANG_FLD, online.languageField);
            p.setProperty(K_SP_LYR_ON_CAP_FLD, online.capField);
            p.setProperty(K_SP_LYR_ON_TIME_FLD, online.timeField);
            p.setProperty(K_SP_LYR_ON_TEXT_FLD, online.textField);
            p.setProperty(K_SP_LYR_ON_REQ_CLS, online.requestOwner);
            p.setProperty(K_SP_LYR_ON_REQ_MET, online.requestName);
            p.setProperty(K_SP_LYR_ON_REQ_CTX, online.requestContextClass);
            saveAtomic(cacheFile, p);
        }
    }

    static CachedUiLyrics readSpotifyUiLyrics(File cacheFile, File apk, int moduleVersionCode) {
        Properties p = loadMatching(cacheFile, apk, moduleVersionCode);
        if (p == null) return null;
        String model = nonEmpty(p.getProperty(K_SP_LYR_UI_MODEL));
        String uriFld = nonEmpty(p.getProperty(K_SP_LYR_UI_URI_FLD));
        String rootFld = nonEmpty(p.getProperty(K_SP_LYR_UI_ROOT_FLD));
        String consCls = nonEmpty(p.getProperty(K_SP_LYR_UI_CONS_CLS));
        String consMet = nonEmpty(p.getProperty(K_SP_LYR_UI_CONS_MET));
        if (model == null || uriFld == null || rootFld == null || consCls == null || consMet == null) {
            return null;
        }
        return new CachedUiLyrics(model, uriFld, rootFld, consCls, consMet);
    }

    static void writeSpotifyUiLyrics(File cacheFile, File apk, int moduleVersionCode, CachedUiLyrics ui) {
        if (cacheFile == null || apk == null || ui == null) return;
        synchronized (IO_LOCK) {
            Properties p = loadOrFresh(cacheFile, apk, moduleVersionCode);
            p.setProperty(K_SP_LYR_UI_MODEL, ui.modelClass);
            p.setProperty(K_SP_LYR_UI_URI_FLD, ui.uriField);
            p.setProperty(K_SP_LYR_UI_ROOT_FLD, ui.rootField);
            p.setProperty(K_SP_LYR_UI_CONS_CLS, ui.consumerOwner);
            p.setProperty(K_SP_LYR_UI_CONS_MET, ui.consumerName);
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

    private static Properties loadOrFresh(File cacheFile, File apk, int moduleVersionCode) {
        Properties existing = loadMatching(cacheFile, apk, moduleVersionCode);
        if (existing != null) return existing;
        Properties p = new Properties();
        p.setProperty(K_APK_PATH, apk.getAbsolutePath());
        p.setProperty(K_APK_SIZE, Long.toString(apk.length()));
        p.setProperty(K_APK_MTIME, Long.toString(apk.lastModified()));
        p.setProperty(K_MOD_VCODE, Integer.toString(moduleVersionCode));
        return p;
    }

    private static void saveAtomic(File cacheFile, Properties p) {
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

    private static String encodeIntMap(Map<Integer, String> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, String> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    private static Map<Integer, String> decodeIntMap(String raw) {
        String s = nonEmpty(raw);
        if (s == null) return null;
        Map<Integer, String> out = new LinkedHashMap<>();
        for (String part : s.split(",")) {
            int sep = part.indexOf(':');
            if (sep <= 0 || sep >= part.length() - 1) return null;
            try {
                int idx = Integer.parseInt(part.substring(0, sep).trim());
                String val = nonEmpty(part.substring(sep + 1));
                if (idx <= 0 || val == null || out.put(idx, val) != null) return null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return out.isEmpty() ? null : out;
    }

    private static String encodeStringMap(Map<String, String> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    private static Map<String, String> decodeStringMap(String raw) {
        String s = nonEmpty(raw);
        if (s == null) return null;
        Map<String, String> out = new LinkedHashMap<>();
        for (String part : s.split(",")) {
            int sep = part.indexOf(':');
            if (sep <= 0 || sep >= part.length() - 1) return null;
            String k = nonEmpty(part.substring(0, sep));
            String v = nonEmpty(part.substring(sep + 1));
            if (k == null || v == null || out.put(k, v) != null) return null;
        }
        return out.isEmpty() ? null : out;
    }
}
