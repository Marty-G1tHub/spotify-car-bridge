package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Regression suite for Issue #4:
 * - P1: Traditional-to-Simplified Chinese folding in ActiveLyricsFetcher (comparison only)
 * - P2: Cold-start DEX scan caching in ResolvedHookCache, fail-closed reflection validation,
 *       and single-pass SpotifyLyricsDexBundle traversal.
 */
public class Issue4RegressionTest {

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    // ---- P1: Traditional-to-Simplified Chinese folding ----

    @Test
    public void chineseScriptFoldTableInvariantsHold() {
        String pairs = ChineseScriptFold.PAIRS;
        assertEquals("PAIRS must be exact 2-char pairs", 0, pairs.length() % 2);
        Set<Character> seen = new HashSet<>();
        for (int i = 0; i < pairs.length(); i += 2) {
            char src = pairs.charAt(i);
            char dst = pairs.charAt(i + 1);
            assertTrue("source must be CJK: " + src, src >= 0x3400 && src <= 0x9FFF);
            assertTrue("mapping must change char: " + src, src != dst);
            assertTrue("duplicate source key: " + src, seen.add(src));
            assertEquals("lookup mismatch for " + src, dst, ChineseScriptFold.foldChar(src));
        }
        assertEquals(seen.size(), ChineseScriptFold.entryCount());
    }

    @Test
    public void chineseScriptFoldZeroAllocationWhenUnchanged() {
        String ascii = "Bohemian Rhapsody - Queen";
        assertSame(ascii, ChineseScriptFold.fold(ascii));
        String simplified = "爱在西元前 - 周杰伦";
        assertSame(simplified, ChineseScriptFold.fold(simplified));
    }

    @Test
    public void activeLyricsMatcherFoldsTraditionalAndSimplifiedChinese() {
        assertTrue(ActiveLyricsFetcher.titleMatches("愛在西元前", "爱在西元前"));
        assertTrue(ActiveLyricsFetcher.titleMatches("愛在西元前 (Remastered)", "爱在西元前"));
        assertTrue(ActiveLyricsFetcher.titleMatches("紅豆", "红豆"));
        assertTrue(ActiveLyricsFetcher.titleMatches("夢一場", "梦一场"));
        assertFalse(ActiveLyricsFetcher.titleMatches("愛在西元前", "青花瓷"));

        assertTrue(ActiveLyricsFetcher.artistMatches("周杰倫", "周杰伦"));
        assertTrue(ActiveLyricsFetcher.artistMatches("陳奕迅", "陈奕迅"));
        assertTrue(ActiveLyricsFetcher.artistMatches("鄧紫棋", "邓紫棋"));
        assertTrue(ActiveLyricsFetcher.artistMatches("蘇打綠", "苏打绿"));
        assertTrue(ActiveLyricsFetcher.artistMatches("草東沒有派對", "草东没有派对"));
        assertTrue(ActiveLyricsFetcher.artistMatches("林俊傑 / 蔡依林", "林俊杰"));
        assertFalse(ActiveLyricsFetcher.artistMatches("周杰倫", "陈奕迅"));
    }

    @Test
    public void versionTagMismatchDetectsTraditionalChineseTags() {
        assertTrue(ActiveLyricsFetcher.hasVersionTagMismatch("晴天 (現場版)", "晴天", "周杰倫"));
        assertTrue(ActiveLyricsFetcher.hasVersionTagMismatch("稻香", "稻香 (純音樂)", "周杰伦"));
        assertFalse(ActiveLyricsFetcher.hasVersionTagMismatch("晴天 (現場版)", "晴天 (现场版)", "周杰伦"));
    }

    @Test
    public void pickBestSearchResultMatchesTraditionalMetadataWithSimplifiedLrclib() {
        String json = "[{"
                + "\"trackName\":\"爱在西元前\","
                + "\"artistName\":\"周杰伦\","
                + "\"duration\":234.0,"
                + "\"syncedLyrics\":\"[00:12.34]古巴比伦王颁布了汉谟拉比法典\\n[00:18.00]刻在黑色的玄武岩\""
                + "}]";
        String best = ActiveLyricsFetcher.pickBestSearchResult(
                json, "愛在西元前", "周杰倫", 234_000L);
        assertNotNull("Traditional metadata should match Simplified LRCLIB candidate", best);
        assertTrue(best.contains("古巴比伦王"));
    }

    // ---- P2: Cold-start DEX cache & fail-closed reflection validation ----

    @Test
    public void resolvedHookCacheRoundTripsCarCompatAndCoexistsWithOtherKeys() throws Exception {
        File apk = tmp.newFile("carplus.apk");
        try (FileOutputStream fos = new FileOutputStream(apk)) {
            fos.write("fake-carplus-apk".getBytes(StandardCharsets.UTF_8));
        }
        File cacheFile = new File(tmp.newFolder("car-cache"), "scb-hook-cache-v1.properties");

        ResolvedHookCache.writeCarCycleMethod(cacheFile, apk, 10200, "x");
        Map<Integer, String> comps = new LinkedHashMap<>();
        comps.put(1, "appName");
        comps.put(2, "appPackageName");
        comps.put(3, "appVersion");
        Map<String, String> getters = new LinkedHashMap<>();
        getters.put("getAppName", "appName");
        getters.put("getAppPackageName", "appPackageName");
        getters.put("getAppVersion", "appVersion");

        ResolvedHookCache.CachedCarCompat written = new ResolvedHookCache.CachedCarCompat(
                "com.oplus.ocar.appmanager.impl.OCarApps$a", "emit", comps, getters, "copy");
        ResolvedHookCache.writeCarCompat(cacheFile, apk, 10200, written);

        // Coexistence check
        assertEquals("x", ResolvedHookCache.readCarCycleMethod(cacheFile, apk, 10200));

        ResolvedHookCache.CachedCarCompat read = ResolvedHookCache.readCarCompat(cacheFile, apk, 10200);
        assertNotNull(read);
        assertTrue(read.hasCollector());
        assertTrue(read.hasModel());
        assertEquals("com.oplus.ocar.appmanager.impl.OCarApps$a", read.collectorOwner);
        assertEquals("emit", read.collectorMethod);
        assertEquals(comps, read.modelComponents);
        assertEquals(getters, read.modelGetters);
        assertEquals("copy", read.modelCopyMethod);

        // Module version mismatch invalidates cache
        assertNull(ResolvedHookCache.readCarCompat(cacheFile, apk, 10201));
    }

    @Test
    public void resolvedHookCacheRoundTripsSpotifyLyricsEntriesAndInvalidatesOnApkChange() throws Exception {
        File apk = tmp.newFile("spotify.apk");
        try (FileOutputStream fos = new FileOutputStream(apk)) {
            fos.write("fake-spotify-apk-v1".getBytes(StandardCharsets.UTF_8));
        }
        File cacheFile = new File(tmp.newFolder("sp-cache"), "scb-hook-cache-v1.properties");

        ResolvedHookCache.writeSpotifyLocalLyrics(
                cacheFile, apk, 10200, new ResolvedHookCache.CachedLocalLyrics("p.Entity", "p.Line"));
        ResolvedHookCache.writeSpotifyOnlineLyrics(
                cacheFile, apk, 10200,
                new ResolvedHookCache.CachedOnlineLyrics(
                        "p.Root", "p.Payload", "p.OnLine",
                        "p.Root#a", "p.Payload#b", "p.Payload#c", "p.Payload#d", "p.Payload#e",
                        "p.OnLine#f", "p.OnLine#g",
                        "p.Req", "fetch", "p.Ctx"));
        ResolvedHookCache.writeSpotifyUiLyrics(
                cacheFile, apk, 10200,
                new ResolvedHookCache.CachedUiLyrics(
                        "p.UiModel", "p.UiModel#uri", "p.UiModel#root", "p.UiConsumer", "apply"));

        ResolvedHookCache.CachedLocalLyrics local = ResolvedHookCache.readSpotifyLocalLyrics(cacheFile, apk, 10200);
        assertNotNull(local);
        assertEquals("p.Entity", local.entityClass);
        assertEquals("p.Line", local.lineClass);

        ResolvedHookCache.CachedOnlineLyrics online = ResolvedHookCache.readSpotifyOnlineLyrics(cacheFile, apk, 10200);
        assertNotNull(online);
        assertEquals("p.Root", online.rootClass);
        assertEquals("p.Req", online.requestOwner);
        assertEquals("fetch", online.requestName);
        assertEquals("p.Ctx", online.requestContextClass);

        ResolvedHookCache.CachedUiLyrics ui = ResolvedHookCache.readSpotifyUiLyrics(cacheFile, apk, 10200);
        assertNotNull(ui);
        assertEquals("p.UiModel", ui.modelClass);
        assertEquals("apply", ui.consumerName);

        // Mutating APK size must invalidate all entries (fail-closed)
        try (FileOutputStream fos = new FileOutputStream(apk, true)) {
            fos.write("-updated".getBytes(StandardCharsets.UTF_8));
        }
        assertNull(ResolvedHookCache.readSpotifyLocalLyrics(cacheFile, apk, 10200));
        assertNull(ResolvedHookCache.readSpotifyOnlineLyrics(cacheFile, apk, 10200));
        assertNull(ResolvedHookCache.readSpotifyUiLyrics(cacheFile, apk, 10200));
    }

    @Test
    public void cachedLyricsConstructorsFailClosedOnInvalidReflectedClasses() {
        ClassLoader cl = Issue4RegressionTest.class.getClassLoader();
        try {
            new SpotifyLyricsCapture(
                    new ResolvedHookCache.CachedLocalLyrics("java.lang.String", "java.lang.Integer"),
                    cl, s -> {});
            fail("Expected fail-closed exception for wrong local lyrics classes");
        } catch (Exception expected) {
            // expected
        }

        try {
            new SpotifyOnlineLyricsCapture(
                    new ResolvedHookCache.CachedOnlineLyrics(
                            "java.lang.String", "java.lang.Integer", "java.lang.Long",
                            "java.lang.String#a", "java.lang.Integer#b", "java.lang.Integer#c",
                            "java.lang.Integer#d", "java.lang.Integer#e",
                            "java.lang.Long#f", "java.lang.Long#g",
                            "java.lang.Object", "toString", "java.lang.String"),
                    null, null, cl, s -> {}, null);
            fail("Expected fail-closed exception for wrong online lyrics classes");
        } catch (Exception expected) {
            // expected
        }
    }

    @SuppressWarnings("unused")
    static final class FakeCertifiedModel {
        final String a;
        final String b;
        final String c;
        final int d;
        final int e;
        final String f;
        final String g;

        FakeCertifiedModel(String a, String b, String c, int d, int e, String f, String g) {
            this.a = a; this.b = b; this.c = c; this.d = d; this.e = e; this.f = f; this.g = g;
        }

        String component1() { return a; }
        String component2() { return b; }
        String component3() { return c; }
        int component4() { return d; }
        int component5() { return e; }
        String component6() { return f; }
        String component7() { return g; }

        public String getAppName() { return a; }
        public String getAppPackageName() { return b; }
        public String getAppVersion() { return c; }
        public int getStatus() { return d; }
        public int getLaunchType() { return e; }
        public String getLaunchParams() { return f; }
        public String getAppType() { return g; }

        FakeCertifiedModel copy(String a, String b, String c, int d, int e, String f, String g) {
            return new FakeCertifiedModel(a, b, c, d, e, f, g);
        }
    }

    @Test
    public void kotlinCopyPlanBindCachedVerifiesFieldsAndCopyMethodFailClosed() throws Exception {
        Map<Integer, String> comps = new LinkedHashMap<>();
        comps.put(1, "a"); comps.put(2, "b"); comps.put(3, "c");
        comps.put(4, "d"); comps.put(5, "e"); comps.put(6, "f"); comps.put(7, "g");
        Map<String, String> getters = new LinkedHashMap<>();
        getters.put("getAppName", "a");
        getters.put("getAppPackageName", "b");
        getters.put("getAppVersion", "c");
        getters.put("getStatus", "d");
        getters.put("getLaunchType", "e");
        getters.put("getLaunchParams", "f");
        getters.put("getAppType", "g");

        KotlinCopyPlan ok = KotlinCopyPlan.bindCached(FakeCertifiedModel.class, comps, getters, "copy");
        assertNotNull(ok);
        assertEquals("copy", ok.copy.getName());

        try {
            KotlinCopyPlan.bindCached(FakeCertifiedModel.class, comps, getters, "wrongCopyName");
            fail("Expected fail-closed exception on copy method name mismatch");
        } catch (IllegalStateException expected) {
            // expected
        }

        Map<Integer, String> badComps = new LinkedHashMap<>(comps);
        badComps.put(7, "nonExistentField");
        try {
            KotlinCopyPlan.bindCached(FakeCertifiedModel.class, badComps, getters, "copy");
            fail("Expected fail-closed exception on missing field");
        } catch (NoSuchFieldException expected) {
            // expected
        }
    }

    @Test
    public void spotifyLyricsDexBundleScansSinglePassAndFailsClosedOnCorruptDex() throws Exception {
        File badApk = tmp.newFile("corrupt.apk");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(badApk))) {
            zos.putNextEntry(new ZipEntry("classes.dex"));
            zos.write("not-a-valid-dex".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        try {
            SpotifyLyricsDexBundle.scan(badApk, true, true);
            fail("Expected fail-closed exception on corrupt DEX");
        } catch (IllegalArgumentException | IOException expected) {
            // expected
        }

        File emptyApk = tmp.newFile("empty.apk");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(emptyApk))) {
            zos.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            zos.write(new byte[] {1, 2, 3});
            zos.closeEntry();
        }
        SpotifyLyricsDexBundle.ScanResult res = SpotifyLyricsDexBundle.scan(emptyApk, true, true);
        assertEquals(0, res.dexCount);
        assertNotNull(res.local);
        assertNotNull(res.online);
    }
}
