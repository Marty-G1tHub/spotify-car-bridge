package com.droidforge.spotifycarbridge;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Single-pass APK DEX scanner that feeds each {@code classes*.dex} byte array to both
 * {@link LyricsShapeDex} and {@link OnlineLyricsDex} in one {@link ZipFile} traversal.
 *
 * <p>Eliminates redundant APK decompression passes on cold-start cache misses while
 * preserving the exact per-DEX bounds and fail-closed parser logic of both scanners.
 */
final class SpotifyLyricsDexBundle {

    private static final int MAX_DEX_COUNT = 80;
    private static final long MAX_SINGLE_DEX_BYTES = 64L * 1024 * 1024;
    private static final long MAX_TOTAL_DEX_BYTES = 512L * 1024 * 1024;

    static final class ScanResult {
        final LyricsShapeDex.Result local;
        final OnlineLyricsDex.Result online;
        final int dexCount;

        ScanResult(LyricsShapeDex.Result local, OnlineLyricsDex.Result online, int dexCount) {
            this.local = local;
            this.online = online;
            this.dexCount = dexCount;
        }
    }

    private SpotifyLyricsDexBundle() {}

    static ScanResult scan(File apk, boolean scanLocal, boolean scanOnline) throws IOException {
        LyricsShapeDex.Result local = scanLocal ? new LyricsShapeDex.Result() : null;
        OnlineLyricsDex.Result online = scanOnline ? new OnlineLyricsDex.Result() : null;
        if (!scanLocal && !scanOnline) {
            return new ScanResult(null, null, 0);
        }
        int dexCount = 0;
        long totalBytes = 0;
        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            byte[] buf = new byte[32768];
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex")) {
                    continue;
                }
                long declaredSize = entry.getSize();
                if (++dexCount > MAX_DEX_COUNT
                        || declaredSize < 0
                        || declaredSize > MAX_SINGLE_DEX_BYTES
                        || (totalBytes += declaredSize) > MAX_TOTAL_DEX_BYTES) {
                    throw new IOException("lyrics bundle dex limits");
                }
                byte[] dexBytes;
                try (InputStream in = zip.getInputStream(entry);
                     ByteArrayOutputStream out = new ByteArrayOutputStream(
                             declaredSize > 0 && declaredSize <= Integer.MAX_VALUE ? (int) declaredSize : 65536)) {
                    int n;
                    long read = 0;
                    while ((n = in.read(buf)) != -1) {
                        if ((read += n) > MAX_SINGLE_DEX_BYTES) {
                            throw new IOException("lyrics bundle dex read limit");
                        }
                        out.write(buf, 0, n);
                    }
                    dexBytes = out.toByteArray();
                }
                if (local != null) {
                    LyricsShapeDex.scanDex(dexBytes, local);
                }
                if (online != null) {
                    OnlineLyricsDex.scanDex(dexBytes, online);
                }
            }
        }
        return new ScanResult(local, online, dexCount);
    }
}
