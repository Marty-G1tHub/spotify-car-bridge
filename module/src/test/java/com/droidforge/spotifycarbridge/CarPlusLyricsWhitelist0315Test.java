package com.droidforge.spotifycarbridge;

import org.junit.Assume;
import org.junit.Test;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Set;
import static org.junit.Assert.*;

public class CarPlusLyricsWhitelist0315Test {

    @Test
    public void matchesOnlyExactSixMusicAppsWhitelist() {
        ArrayList<String> exact = new ArrayList<>(Arrays.asList(
                "com.netease.cloudmusic",
                "cmccwm.mobilemusic",
                "com.heytap.music",
                "com.tencent.qqmusic",
                "com.kugou.android",
                "com.kugou.android.lite"
        ));
        assertTrue(CarPlusLyricsWhitelistBridge.matchesMusicLyricsWhitelist(exact));

        // Broader list containing radio app must NOT match.
        ArrayList<String> withRadio = new ArrayList<>(exact);
        withRadio.add("com.shinyv.cnr");
        assertFalse(CarPlusLyricsWhitelistBridge.matchesMusicLyricsWhitelist(withRadio));

        // Smaller list missing cmccwm.mobilemusic (qc.a.d) must NOT match.
        ArrayList<String> subset = new ArrayList<>(exact);
        subset.remove("cmccwm.mobilemusic");
        assertFalse(CarPlusLyricsWhitelistBridge.matchesMusicLyricsWhitelist(subset));

        assertFalse(CarPlusLyricsWhitelistBridge.matchesMusicLyricsWhitelist(new ArrayList<>()));
        assertFalse(CarPlusLyricsWhitelistBridge.matchesMusicLyricsWhitelist("not-a-list"));
    }

    @Test
    public void scansRealCarPlusApkWhenProvided() throws Exception {
        String path = System.getProperty("carplus.goldenApk");
        Assume.assumeTrue("carplus.goldenApk not provided; skipped", path != null && !path.isEmpty());
        File apk = new File(path);
        Assume.assumeTrue("carplus.goldenApk missing; skipped", apk.isFile());

        Set<CarPlusLyricsWhitelistBridge.FieldRef> refs = CarPlusLyricsWhitelistBridge.scanApk(apk);
        assertFalse("Expected at least one ArrayList sget-object ref", refs.isEmpty());
        // On Car+ 17.33.1 this uniquely resolves qc.a#f27089c (obfuscated name may vary across builds).
        assertEquals("Expected exact 1 static ArrayList field referenced by Fragment/ImmersiveVM: " + refs, 1, refs.size());
    }
}
