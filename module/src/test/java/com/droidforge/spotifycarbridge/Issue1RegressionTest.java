package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Regression suite for v1.2.0 guard install, cache concurrency, lyrics mismatch, and DEX payload fixes.
 */
public class Issue1RegressionTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    // ---- 1. SpotifyMediaGuard: superclass lookup, unwrap, generation gate ----

    static class FakeApi21 {
        public Object onGetRoot(String pkg, int uid, Bundle hints) {
            return null;
        }
    }

    static class FakeApi23 extends FakeApi21 {
        public void onLoadItem(String id) {}
    }

    static class FakeNoOverride {}

    @Test
    public void findOnGetRootWalksSuperclassChain() throws Exception {
        Method m = SpotifyMediaGuard.findOnGetRootMethod(FakeApi23.class);
        assertEquals(FakeApi21.class, m.getDeclaringClass());
        assertEquals("onGetRoot", m.getName());
    }

    @Test(expected = NoSuchMethodException.class)
    public void findOnGetRootFailsClosedWhenMissing() throws Exception {
        SpotifyMediaGuard.findOnGetRootMethod(FakeNoOverride.class);
    }

    @Test
    public void unwrapCauseExposesNestedTargetException() {
        IllegalStateException root = new IllegalStateException("boom");
        InvocationTargetException inner = new InvocationTargetException(root);
        InvocationTargetException outer = new InvocationTargetException(inner);
        assertEquals(root, SpotifyMediaGuard.unwrapCause(outer));
    }

    @Test
    public void generationGateAdvancesMonotonically() {
        SpotifyMediaGuard guard = new SpotifyMediaGuard(null, s -> {});
        long g0 = guard.currentGeneration();
        long g1 = guard.advanceGeneration();
        long g2 = guard.advanceGeneration();
        assertTrue(g1 > g0 && g2 > g1);
        assertEquals(g2, guard.currentGeneration());
    }

    // ---- 2. ResolvedHookCache: concurrent writeCarCycleMethod + writeCarWhitelistRef ----

    @Test
    public void concurrentCarCacheWritesDoNotLoseUpdates() throws Exception {
        File apk = tmp.newFile("carplus.apk");
        try (FileOutputStream fos = new FileOutputStream(apk)) {
            fos.write("fake-apk-bytes".getBytes(StandardCharsets.UTF_8));
        }
        File cacheFile = new File(tmp.newFolder("cache"), "scb-hook-cache-v1.properties");
        int vcode = BridgeConfig.MODULE_VERSION_CODE;

        for (int round = 0; round < 20; round++) {
            ResolvedHookCache.invalidate(cacheFile);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(2);
            List<Throwable> errors = new ArrayList<>();

            Thread t1 = new Thread(() -> {
                try {
                    start.await(5, TimeUnit.SECONDS);
                    ResolvedHookCache.writeCarCycleMethod(cacheFile, apk, vcode, "g");
                } catch (Throwable t) {
                    synchronized (errors) { errors.add(t); }
                } finally {
                    done.countDown();
                }
            });
            Thread t2 = new Thread(() -> {
                try {
                    start.await(5, TimeUnit.SECONDS);
                    ResolvedHookCache.writeCarWhitelistRef(
                            cacheFile, apk, vcode,
                            new CarPlusLyricsWhitelistBridge.FieldRef("rc.a", "c"));
                } catch (Throwable t) {
                    synchronized (errors) { errors.add(t); }
                } finally {
                    done.countDown();
                }
            });
            t1.start();
            t2.start();
            start.countDown();
            assertTrue("concurrent writers timed out", done.await(10, TimeUnit.SECONDS));
            assertTrue("unexpected errors: " + errors, errors.isEmpty());

            assertEquals("lost car.mode.cycle on round " + round,
                    "g", ResolvedHookCache.readCarCycleMethod(cacheFile, apk, vcode));
            CarPlusLyricsWhitelistBridge.FieldRef ref =
                    ResolvedHookCache.readCarWhitelistRef(cacheFile, apk, vcode);
            assertNotNull("lost car.wl ref on round " + round, ref);
            assertEquals("rc.a", ref.ownerBinary);
            assertEquals("c", ref.name);
        }
    }

    // ---- 3. ActiveLyricsFetcher: artist name with version word, /api/get 8s bound, supersede ----

    @Test
    public void artistNameWithVersionWordIsNotFalselyRejected() {
        assertFalse(ActiveLyricsFetcher.hasVersionTagMismatch("Lightning Crashes", "Lightning Crashes", "Live"));
        assertFalse(ActiveLyricsFetcher.hasVersionTagMismatch("Twilight", "Twilight", "Cover Drive"));
        assertFalse(ActiveLyricsFetcher.hasVersionTagMismatch("Mr. Chow", "Mr. Chow", "Acoustic Alchemy"));
        // Title version mismatch must still be rejected.
        assertTrue(ActiveLyricsFetcher.hasVersionTagMismatch("Yellow", "Yellow (Live)", "Coldplay"));
        assertTrue(ActiveLyricsFetcher.hasVersionTagMismatch("Yellow", "Yellow (Cover)", "Someone"));
    }

    @Test
    public void parseGetResponseEnforcesConsistentSyncedAndPlainDurationBounds() {
        String uri = "spotify:track:1234567890abcdef123456";
        String body = "{\"duration\":209.0,\"instrumental\":false,"
                + "\"syncedLyrics\":\"[00:10.00]Hello\\n[00:20.00]World\","
                + "\"plainLyrics\":\"Hello\\nWorld\"}";
        // Expected 200s vs candidate 209s -> diff=9s (> 8s synced limit, <= 10s plain limit): drop synced, keep plain.
        LyricsValue v9 = ActiveLyricsFetcher.parseGetResponse(uri, body, 200_000L);
        assertNotNull(v9);
        assertNull("synced lyrics exceeding 8s diff must be dropped", v9.whole);
        assertNotNull("plain lyrics within 10s diff may remain", v9.line);

        // Expected 198s vs candidate 209s -> diff=11s (> 10s plain limit): reject completely.
        assertNull(ActiveLyricsFetcher.parseGetResponse(uri, body, 198_000L));

        // Expected 205s vs candidate 209s -> diff=4s (<= 8s): keep synced lyrics.
        LyricsValue v4 = ActiveLyricsFetcher.parseGetResponse(uri, body, 205_000L);
        assertNotNull(v4);
        assertNotNull(v4.whole);
    }

    @Test
    public void activeLyricsSupersedeDetectsRapidTrackSkip() {
        ActiveLyricsFetcher fetcher = new ActiveLyricsFetcher((u, v) -> {}, s -> {});
        String u1 = "spotify:track:1111111111111111111111";
        String u2 = "spotify:track:2222222222222222222222";
        fetcher.requestIfNeeded(u1, "Song A", "Artist A", "", 180_000L);
        fetcher.requestIfNeeded(u2, "Song B", "Artist B", "", 180_000L);
        assertTrue(fetcher.isSuperseded(u1));
        assertFalse(fetcher.isSuperseded(u2));
    }

    // ---- 4. DexStructureScanner: payload skipping (0x0100/0x0200/0x0300) & bounds safety ----

    @Test
    public void collectCodeRefsSkipsSwitchAndArrayPayloadsSafely() {
        // Build a synthetic code_item at offset 16:
        // header (16 bytes) + insns:
        //   const-string v0, str#7            (2 units: 0x001a, 0x0007)
        //   packed-switch-payload size=1      (6 units: 0x0100, 0x0001, fake 0x001a, 0x0063, fake 0x001c, 0x0064)
        //   sparse-switch-payload size=1      (6 units: 0x0200, 0x0001, fake 0x001a, 0x0065, fake 0x001c, 0x0066)
        //   fill-array-data-payload w=2,sz=2  (6 units: 0x0300, 0x0002, 0x0002, 0x0000, fake 0x001a, 0x0067)
        //   const-class v1, type#42           (2 units: 0x011c, 0x002a)
        short[] insns = new short[] {
                0x001a, 0x0007,
                0x0100, 0x0001, 0x001a, 0x0063, 0x001c, 0x0064,
                0x0200, 0x0001, 0x001a, 0x0065, 0x001c, 0x0066,
                0x0300, 0x0002, 0x0002, 0x0000, 0x001a, 0x0067,
                0x011c, 0x002a
        };
        int codeOff = 16;
        ByteBuffer buf = ByteBuffer.allocate(codeOff + 16 + insns.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(codeOff + 12, insns.length);
        for (int i = 0; i < insns.length; i++) {
            buf.putShort(codeOff + 16 + i * 2, insns[i]);
        }

        Set<Integer> strs = new HashSet<>();
        Set<Integer> types = new HashSet<>();
        DexStructureScanner.collectCodeRefs(buf.array(), codeOff, strs, types);

        assertEquals("only real const-string should be collected", Set.of(7), strs);
        assertEquals("only real const-class should be collected", Set.of(42), types);

        // Truncated/out-of-bounds code_item must fail cleanly without throwing.
        byte[] truncated = new byte[codeOff + 16 + 4];
        ByteBuffer.wrap(truncated).order(ByteOrder.LITTLE_ENDIAN).putInt(codeOff + 12, 9999);
        Set<Integer> emptyStrs = new HashSet<>();
        Set<Integer> emptyTypes = new HashSet<>();
        DexStructureScanner.collectCodeRefs(truncated, codeOff, emptyStrs, emptyTypes);
        assertTrue(emptyStrs.isEmpty() && emptyTypes.isEmpty());
    }

    // ---- 5. Version drift guard: BridgeConfig vs module/build.gradle.kts ----

    @Test
    public void bridgeConfigMatchesGradleVersion() throws Exception {
        File gradle = new File("build.gradle.kts");
        if (!gradle.isFile()) {
            gradle = new File("module/build.gradle.kts");
        }
        assertTrue("module/build.gradle.kts must exist", gradle.isFile());
        String content = new String(Files.readAllBytes(gradle.toPath()), StandardCharsets.UTF_8);

        Matcher mName = Pattern.compile("versionName\\s*=\\s*\"([^\"]+)\"").matcher(content);
        Matcher mCode = Pattern.compile("versionCode\\s*=\\s*(\\d+)").matcher(content);
        assertTrue("versionName not found in build.gradle.kts", mName.find());
        assertTrue("versionCode not found in build.gradle.kts", mCode.find());

        assertEquals(mName.group(1), BridgeConfig.MODULE_VERSION);
        assertEquals(Integer.parseInt(mCode.group(1)), BridgeConfig.MODULE_VERSION_CODE);
    }
}
