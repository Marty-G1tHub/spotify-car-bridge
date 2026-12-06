package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Android-free tests for the injection decision + copy logic:
 *  - type / non-empty fail-safe
 *  - idempotence
 *  - immutability of the original list
 *  - correct "launch params" semantics (no faked component)
 */
public class CertifiedListInjectorTest {

    /** Stand-in for com.oplus.ocar.carcontrol.CertifiedAppInfo. */
    static class FakeInfo {
        final String pkg;
        FakeInfo(String pkg) { this.pkg = pkg; }
        public String getAppPackageName() { return pkg; }
    }

    static class OtherType {
        public String getAppPackageName() { return "x"; }
    }

    private static final CertifiedListInjector.PackageReader READER =
            e -> ((FakeInfo) e).getAppPackageName();

    @Test
    public void emptyList_isNotCandidate() {
        assertFalse(CertifiedListInjector.looksLikeCertifiedList(
                Collections.emptyList(), FakeInfo.class));
    }

    @Test
    public void nonListArg_isNotCandidate() {
        assertFalse(CertifiedListInjector.looksLikeCertifiedList(
                "not a list", FakeInfo.class));
        assertFalse(CertifiedListInjector.looksLikeCertifiedList(
                null, FakeInfo.class));
    }

    @Test
    public void wrongElementType_isNotCandidate() {
        List<OtherType> list = new ArrayList<>();
        list.add(new OtherType());
        assertFalse(CertifiedListInjector.looksLikeCertifiedList(list, FakeInfo.class));
    }

    @Test
    public void genuineNonEmptyList_isCandidate() {
        List<FakeInfo> list = new ArrayList<>();
        list.add(new FakeInfo("com.tencent.qqmusic"));
        assertTrue(CertifiedListInjector.looksLikeCertifiedList(list, FakeInfo.class));
    }

    @Test
    public void containsPackage_detectsSpotify() {
        List<FakeInfo> list = new ArrayList<>();
        list.add(new FakeInfo("com.tencent.qqmusic"));
        list.add(new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE));
        assertTrue(CertifiedListInjector.containsPackage(
                list, BridgeConfig.SPOTIFY_PACKAGE, READER));
    }

    @Test
    public void containsPackage_absentWhenMissing() {
        List<FakeInfo> list = new ArrayList<>();
        list.add(new FakeInfo("com.tencent.qqmusic"));
        assertFalse(CertifiedListInjector.containsPackage(
                list, BridgeConfig.SPOTIFY_PACKAGE, READER));
    }

    @Test
    public void appendedCopy_doesNotMutateOriginal() {
        List<FakeInfo> original = new ArrayList<>();
        original.add(new FakeInfo("com.tencent.qqmusic"));
        int before = original.size();

        FakeInfo spotify = new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE);
        List<Object> copy = CertifiedListInjector.appendedCopy(original, spotify);

        assertEquals(before, original.size());         // original untouched
        assertEquals(before + 1, copy.size());
        assertNotSame(original, copy);
        assertSame(spotify, copy.get(copy.size() - 1));
    }

    @Test
    public void injectionFlow_isIdempotent() {
        // Simulate two consecutive flow emissions (cache then remote).
        List<FakeInfo> emission = new ArrayList<>();
        emission.add(new FakeInfo("com.tencent.qqmusic"));

        // First pass: not present -> would inject.
        boolean present1 = CertifiedListInjector.containsPackage(
                emission, BridgeConfig.SPOTIFY_PACKAGE, READER);
        assertFalse(present1);
        List<Object> patched =
                CertifiedListInjector.appendedCopy(emission, new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE));

        // Second pass over an already-patched list -> present -> no re-inject.
        List<Object> asFakeList = patched;
        boolean present2 = false;
        for (Object o : asFakeList) {
            if (BridgeConfig.SPOTIFY_PACKAGE.equals(((FakeInfo) o).getAppPackageName())) {
                present2 = true;
                break;
            }
        }
        assertTrue(present2);
    }

    @Test
    public void launchParams_noFakedComponent() {
        assertFalse(BridgeConfig.SPOTIFY_LAUNCH_PARAMS.contains("className"));
        assertFalse(BridgeConfig.SPOTIFY_LAUNCH_PARAMS.contains("QQMusic"));
        assertTrue(BridgeConfig.SPOTIFY_LAUNCH_PARAMS.contains("\"appType\":\"media\""));
    }

    @Test
    public void targets_arePinned() {
        assertEquals("com.oplus.ocar", BridgeConfig.CARPLUS_PACKAGE);
        assertEquals("com.spotify.music", BridgeConfig.SPOTIFY_PACKAGE);
    }
    // ---- 0.3.4: helpers ported from 0.3.7 ----

    @Test
    public void indexOfPackage_findsPosition() {
        List<Object> list = new ArrayList<>();
        list.add(new FakeInfo("com.tencent.qqmusic"));
        list.add(null);
        list.add(new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE));
        assertEquals(2, CertifiedListInjector.indexOfPackage(
                list, BridgeConfig.SPOTIFY_PACKAGE, READER));
    }

    @Test
    public void indexOfPackage_absentNullOrThrowing() {
        List<Object> list = new ArrayList<>();
        list.add(new FakeInfo("com.tencent.qqmusic"));
        assertEquals(-1, CertifiedListInjector.indexOfPackage(
                list, BridgeConfig.SPOTIFY_PACKAGE, READER));
        assertEquals(-1, CertifiedListInjector.indexOfPackage(
                null, BridgeConfig.SPOTIFY_PACKAGE, READER));
        list.add(new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE));
        CertifiedListInjector.PackageReader thrower = e -> {
            throw new Exception("boom");
        };
        assertEquals(-1, CertifiedListInjector.indexOfPackage(
                list, BridgeConfig.SPOTIFY_PACKAGE, thrower));
    }

    @Test
    public void replacedCopy_doesNotMutateOriginal() {
        List<Object> original = new ArrayList<>();
        FakeInfo q = new FakeInfo("com.tencent.qqmusic");
        FakeInfo oldSpotify = new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE);
        original.add(q);
        original.add(oldSpotify);
        FakeInfo media = new FakeInfo(BridgeConfig.SPOTIFY_PACKAGE);
        List<Object> copy = CertifiedListInjector.replacedCopy(original, 1, media);
        assertNotSame(original, copy);
        assertEquals(2, copy.size());
        assertSame(q, copy.get(0));
        assertSame(media, copy.get(1));
        assertSame(oldSpotify, original.get(1));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void replacedCopy_outOfRangeThrows() {
        List<Object> original = new ArrayList<>();
        original.add(new FakeInfo("a"));
        CertifiedListInjector.replacedCopy(original, 3, new FakeInfo("b"));
    }
}
