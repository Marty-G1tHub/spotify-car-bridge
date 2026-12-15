package com.droidforge.spotifycarbridge;

import android.content.pm.ApplicationInfo;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Structurally locates Car+'s static ArrayList&lt;String&gt; lyrics UI whitelist
 * (referenced by MediaPlayImprovedFragment / ImmersiveModeSelectViewModel) without
 * hardcoding obfuscated class or field names, verifies its exact music-app fingerprint,
 * and idempotently adds com.spotify.music so Car+ shows LrcView instead of the
 * hardcoded "current app does not support lyrics" placeholder.
 */
final class CarPlusLyricsWhitelistBridge {
    static final String FRAGMENT_DESC = "Lcom/oplus/ocar/media/ui/carlink/MediaPlayImprovedFragment;";
    static final String IMMERSIVE_VM_DESC = "Lcom/oplus/ocar/media/ui/carlink/ImmersiveModeSelectViewModel;";
    static final String ARRAY_LIST_DESC = "Ljava/util/ArrayList;";

    private static final List<String> REQUIRED_APPS = Arrays.asList(
            "com.netease.cloudmusic",
            "cmccwm.mobilemusic",
            "com.heytap.music",
            "com.tencent.qqmusic",
            "com.kugou.android"
    );
    private static final String EXCLUDED_RADIO_APP = "com.shinyv.cnr";

    static final class FieldRef {
        final String ownerBinary;
        final String name;

        FieldRef(String ownerBinary, String name) {
            this.ownerBinary = ownerBinary;
            this.name = name;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof FieldRef)) return false;
            FieldRef other = (FieldRef) o;
            return ownerBinary.equals(other.ownerBinary) && name.equals(other.name);
        }

        @Override
        public int hashCode() {
            return ownerBinary.hashCode() * 31 + name.hashCode();
        }

        @Override
        public String toString() {
            return ownerBinary + "#" + name;
        }
    }

    private CarPlusLyricsWhitelistBridge() {}

    static void installAsync(ApplicationInfo ai, ClassLoader cl, Consumer<String> sink) {
        Consumer<String> log = SafeLog.wrap(sink);
        if (ai == null || ai.sourceDir == null) {
            log.accept("LYRICS_WHITELIST_SKIP no APK");
            return;
        }
        File apk = new File(ai.sourceDir);
        File cacheFile = ResolvedHookCache.cacheFileForDataDir(ai.dataDir);
        // Fast path: if cached field still passes full music-app fingerprint check, inject immediately (<1ms).
        if (tryInstallFromCache(apk, cacheFile, cl, log)) {
            return;
        }
        Thread worker = new Thread(() -> {
            try {
                installNow(apk, cacheFile, cl, log);
            } catch (Throwable t) {
                log.accept("LYRICS_WHITELIST_SKIP " + t.getClass().getSimpleName() + " " + t.getMessage());
            }
        }, "scb-car-lyrics-whitelist");
        worker.setDaemon(true);
        worker.start();
    }

    private static boolean tryInstallFromCache(File apk, File cacheFile, ClassLoader cl, Consumer<String> log) {
        try {
            FieldRef ref = ResolvedHookCache.readCarWhitelistRef(cacheFile, apk, BridgeConfig.MODULE_VERSION_CODE);
            if (ref == null) return false;
            Class<?> owner = cl.loadClass(ref.ownerBinary);
            Field field = owner.getDeclaredField(ref.name);
            if (!Modifier.isStatic(field.getModifiers())) return false;
            field.setAccessible(true);
            Object val = field.get(null);
            if (!matchesMusicLyricsWhitelist(val)) return false;
            @SuppressWarnings("unchecked")
            List<String> target = (List<String>) val;
            return injectIntoList(target, ref, log, true);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean installNow(File apk, ClassLoader cl, Consumer<String> log) throws Exception {
        return installNow(apk, null, cl, log);
    }

    static boolean installNow(File apk, File cacheFile, ClassLoader cl, Consumer<String> log) throws Exception {
        Set<FieldRef> refs = scanApk(apk);
        List<FieldRef> matchedRefs = new ArrayList<>();
        List<List<String>> matchedLists = new ArrayList<>();
        for (FieldRef ref : refs) {
            try {
                Class<?> owner = cl.loadClass(ref.ownerBinary);
                Field field = owner.getDeclaredField(ref.name);
                if (!Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                Object val = field.get(null);
                if (matchesMusicLyricsWhitelist(val)) {
                    @SuppressWarnings("unchecked")
                    List<String> list = (List<String>) val;
                    matchedRefs.add(ref);
                    matchedLists.add(list);
                }
            } catch (Throwable ignored) {
                // Ignore unrelated candidate fields.
            }
        }
        if (matchedLists.size() != 1) {
            log.accept("LYRICS_WHITELIST_SKIP unique_match_required candidates=" + refs.size() + " matched=" + matchedLists.size());
            return false;
        }
        List<String> target = matchedLists.get(0);
        FieldRef chosen = matchedRefs.get(0);
        ResolvedHookCache.writeCarWhitelistRef(cacheFile, apk, BridgeConfig.MODULE_VERSION_CODE, chosen);
        return injectIntoList(target, chosen, log, false);
    }

    private static boolean injectIntoList(List<String> target, FieldRef chosen, Consumer<String> log, boolean cached) {
        boolean added;
        int size;
        synchronized (target) {
            if (target.contains(BridgeConfig.SPOTIFY_PACKAGE)) {
                added = false;
            } else {
                target.add(BridgeConfig.SPOTIFY_PACKAGE);
                added = true;
            }
            size = target.size();
        }
        log.accept("LYRICS_WHITELIST_OK target=" + chosen + " added=" + added + " size=" + size + (cached ? " cached=true" : ""));
        return true;
    }

    static boolean matchesMusicLyricsWhitelist(Object value) {
        if (!(value instanceof List)) return false;
        List<?> list = (List<?>) value;
        if (list.size() < REQUIRED_APPS.size() || list.size() > 32) return false;
        for (Object item : list) {
            if (!(item instanceof String)) return false;
        }
        for (String req : REQUIRED_APPS) {
            if (!list.contains(req)) return false;
        }
        return !list.contains(EXCLUDED_RADIO_APP);
    }

    static Set<FieldRef> scanApk(File apk) throws IOException {
        Set<FieldRef> out = new LinkedHashSet<>();
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int count = 0;
            long total = 0;
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex")) continue;
                if (++count > 80 || e.getSize() < 0 || e.getSize() > 64L * 1024 * 1024 || (total += e.getSize()) > 512L * 1024 * 1024) {
                    throw new IOException("carplus whitelist dex limits");
                }
                try (InputStream in = zip.getInputStream(e); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                    byte[] b = new byte[32768];
                    int n;
                    long read = 0;
                    while ((n = in.read(b)) != -1) {
                        if ((read += n) > 64L * 1024 * 1024) throw new IOException("carplus whitelist dex read limit");
                        bytes.write(b, 0, n);
                    }
                    scanDex(bytes.toByteArray(), out);
                }
            }
        }
        return out;
    }

    static void scanDex(byte[] data, Set<FieldRef> out) {
        if (data == null || data.length < 112 || data[0] != 'd' || data[1] != 'e' || data[2] != 'x' || data[3] != '\n') {
            throw new IllegalArgumentException("not dex");
        }
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int ns = b.getInt(56), so = b.getInt(60);
        int nt = b.getInt(64), to = b.getInt(68);
        int nf = b.getInt(80), fo = b.getInt(84);
        int nc = b.getInt(96), co = b.getInt(100);

        String[] strings = new String[ns];
        for (int i = 0; i < ns; i++) {
            int[] p = {b.getInt(so + 4 * i)};
            readUleb(data, p);
            int start = p[0], end = start;
            while (end < data.length && data[end] != 0) end++;
            strings[i] = new String(data, start, end - start, StandardCharsets.UTF_8);
        }
        String[] types = new String[nt];
        for (int i = 0; i < nt; i++) {
            types[i] = strings[b.getInt(to + 4 * i)];
        }

        // Fast skip: only parse DEX files containing either target UI class.
        boolean relevant = false;
        for (int ci = 0; ci < nc; ci++) {
            String desc = types[b.getInt(co + 32 * ci)];
            if (FRAGMENT_DESC.equals(desc) || IMMERSIVE_VM_DESC.equals(desc)) {
                relevant = true;
                break;
            }
        }
        if (!relevant) return;

        for (int ci = 0; ci < nc; ci++) {
            String desc = types[b.getInt(co + 32 * ci)];
            if (!FRAGMENT_DESC.equals(desc) && !IMMERSIVE_VM_DESC.equals(desc)) continue;
            int classDataOff = b.getInt(co + 32 * ci + 24);
            if (classDataOff == 0) continue;
            int[] p = {classDataOff};
            int sf = readUleb(data, p);
            int inf = readUleb(data, p);
            int dm = readUleb(data, p);
            int vm = readUleb(data, p);
            for (int j = 0; j < sf + inf; j++) {
                readUleb(data, p);
                readUleb(data, p);
            }
            for (int g = 0; g < 2; g++) {
                int n = g == 0 ? dm : vm;
                for (int j = 0; j < n; j++) {
                    readUleb(data, p); // method_idx_diff
                    readUleb(data, p); // access_flags
                    int codeOff = readUleb(data, p);
                    if (codeOff != 0) {
                        scanCodeForArrayListSget(data, b, codeOff, fo, nf, types, strings, out);
                    }
                }
            }
        }
    }

    private static void scanCodeForArrayListSget(
            byte[] data, ByteBuffer b, int codeOff, int fieldOff, int fieldCount,
            String[] types, String[] strings, Set<FieldRef> out) {
        int insnsSize = b.getInt(codeOff + 12);
        if (insnsSize <= 0 || codeOff + 16 + 2L * insnsSize > data.length) return;
        int start = codeOff + 16;
        int end = start + 2 * insnsSize;
        for (int pc = start; pc < end; ) {
            int word = b.getShort(pc) & 0xffff;
            int op = word & 0xff;
            if (op == 0 && (word >>> 8) != 0) {
                int kind = word >>> 8;
                int size = b.getShort(pc + 2) & 0xffff;
                long units;
                if (kind == 1) units = 4L + 2L * size;
                else if (kind == 2) units = 2L + 4L * size;
                else if (kind == 3) {
                    long len = b.getInt(pc + 4) & 0xffffffffL;
                    units = 4L + (len * size + 1) / 2;
                } else return;
                if (units <= 0 || pc + units * 2 > end) return;
                pc += (int) units * 2;
                continue;
            }
            int w = CarPlusFeatureDex.insnWidthUnits(op);
            if (w < 1 || pc + 2L * w > end) return;
            // 0x62 = sget-object vAA, field@BBBB
            if (op == 0x62) {
                int fieldIdx = b.getShort(pc + 2) & 0xffff;
                if (fieldIdx < fieldCount) {
                    int fPos = fieldOff + 8 * fieldIdx;
                    int ownerIdx = b.getShort(fPos) & 0xffff;
                    int typeIdx = b.getShort(fPos + 2) & 0xffff;
                    int nameIdx = b.getInt(fPos + 4);
                    if (ARRAY_LIST_DESC.equals(types[typeIdx])) {
                        String ownerDesc = types[ownerIdx];
                        if (ownerDesc.startsWith("L") && ownerDesc.endsWith(";")) {
                            String ownerBin = ownerDesc.substring(1, ownerDesc.length() - 1).replace('/', '.');
                            out.add(new FieldRef(ownerBin, strings[nameIdx]));
                        }
                    }
                }
            }
            pc += 2 * w;
        }
    }

    private static int readUleb(byte[] data, int[] pos) {
        int result = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int x = data[pos[0]++] & 0xff;
            result |= (x & 0x7f) << shift;
            if ((x & 0x80) == 0) return result;
        }
        throw new IllegalArgumentException("uleb overflow");
    }
}
