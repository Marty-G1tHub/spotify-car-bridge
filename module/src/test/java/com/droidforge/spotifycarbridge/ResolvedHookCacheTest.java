package com.droidforge.spotifycarbridge;

import static org.junit.Assert.*;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ResolvedHookCacheTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void spotifyHooksRoundTripAndInvalidateOnApkOrModuleChange() throws Exception {
        File apk = tmp.newFile("base.apk");
        try (FileOutputStream fos = new FileOutputStream(apk)) {
            fos.write("fake-apk-v1".getBytes(StandardCharsets.UTF_8));
        }
        File cache = new File(tmp.newFolder("cache"), "scb-hook-cache-v1.properties");
        ResolvedSpotifyHooks hooks = new ResolvedSpotifyHooks("p.rg4", "b", "p.gbh1", "e", "b");

        assertNull(ResolvedHookCache.readSpotifyHooks(cache, apk, 302));

        ResolvedHookCache.writeSpotifyHooks(cache, apk, 302, hooks);
        ResolvedSpotifyHooks read = ResolvedHookCache.readSpotifyHooks(cache, apk, 302);
        assertNotNull(read);
        assertEquals("p.rg4", read.configuratorClass);
        assertEquals("b", read.configuratorMethod);
        assertEquals("p.gbh1", read.trustClass);
        assertEquals("e", read.trustMethod);
        assertEquals("b", read.onGetRootMethod);

        // Module versionCode mismatch -> fail-closed null
        assertNull(ResolvedHookCache.readSpotifyHooks(cache, apk, 303));

        // APK mtime change -> fail-closed null
        assertTrue(apk.setLastModified(apk.lastModified() + 5000L));
        assertNull(ResolvedHookCache.readSpotifyHooks(cache, apk, 302));

        // Re-write and test APK size change -> fail-closed null
        ResolvedHookCache.writeSpotifyHooks(cache, apk, 302, hooks);
        assertNotNull(ResolvedHookCache.readSpotifyHooks(cache, apk, 302));
        try (FileOutputStream fos = new FileOutputStream(apk, true)) {
            fos.write("-extended".getBytes(StandardCharsets.UTF_8));
        }
        assertNull(ResolvedHookCache.readSpotifyHooks(cache, apk, 302));
    }

    @Test
    public void carPlusCycleAndWhitelistCoexistInSameCacheFile() throws Exception {
        File apk = tmp.newFile("carplus.apk");
        try (FileOutputStream fos = new FileOutputStream(apk)) {
            fos.write("fake-carplus".getBytes(StandardCharsets.UTF_8));
        }
        File cache = new File(tmp.newFolder("cache2"), "scb-hook-cache-v1.properties");

        ResolvedHookCache.writeCarCycleMethod(cache, apk, 302, "o0");
        ResolvedHookCache.writeCarWhitelistRef(cache, apk, 302,
                new CarPlusLyricsWhitelistBridge.FieldRef("rc.a", "c"));

        assertEquals("o0", ResolvedHookCache.readCarCycleMethod(cache, apk, 302));
        CarPlusLyricsWhitelistBridge.FieldRef ref =
                ResolvedHookCache.readCarWhitelistRef(cache, apk, 302);
        assertNotNull(ref);
        assertEquals("rc.a", ref.ownerBinary);
        assertEquals("c", ref.name);

        ResolvedHookCache.invalidate(cache);
        assertNull(ResolvedHookCache.readCarCycleMethod(cache, apk, 302));
        assertNull(ResolvedHookCache.readCarWhitelistRef(cache, apk, 302));
    }

    @Test
    public void corruptCacheReturnsNullFailClosed() throws Exception {
        File apk = tmp.newFile("corrupt.apk");
        File cache = tmp.newFile("bad-cache.properties");
        try (FileOutputStream fos = new FileOutputStream(cache)) {
            fos.write("apk.path=wrong\nsp.cfg.cls=p.a\n".getBytes(StandardCharsets.UTF_8));
        }
        assertNull(ResolvedHookCache.readSpotifyHooks(cache, apk, 302));
    }
}
