package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 0.3.4: full-field media clone keeps all 21 fields, changes only launchType/params. */
public class CertifiedInfoClonerTest {

    /** Same 21-field shape as Car+ 17.32.1 CertifiedAppInfo (primary ctor + getters). */
    public static final class Full {
        final String appName, appPackageName, appVersion;
        final int status, launchType;
        final String launchParams, appType, secondaryAppType;
        final boolean drive, carPlus, fusion, dblOpen, ent, exp;
        final String dblMin, icon;
        final Long size;
        final String dev, verName, display;
        final boolean localLab;

        public Full(String a, String b, String c, int st, int lt, String lp, String at, String sat,
                    boolean z1, boolean z2, boolean z3, boolean z4, boolean z5, boolean z6,
                    String s4, String s5, Long l, String s6, String s7, String s8, boolean z7) {
            appName = a; appPackageName = b; appVersion = c; status = st; launchType = lt;
            launchParams = lp; appType = at; secondaryAppType = sat;
            drive = z1; carPlus = z2; fusion = z3; dblOpen = z4; ent = z5; exp = z6;
            dblMin = s4; icon = s5; size = l; dev = s6; verName = s7; display = s8; localLab = z7;
        }
        public String getAppName() { return appName; }
        public String getAppPackageName() { return appPackageName; }
        public String getAppVersion() { return appVersion; }
        public int getStatus() { return status; }
        public int getLaunchType() { return launchType; }
        public String getLaunchParams() { return launchParams; }
        public String getAppType() { return appType; }
        public String getSecondaryAppType() { return secondaryAppType; }
        public boolean getSupportDriveMode() { return drive; }
        public boolean getSupportCarPlusMode() { return carPlus; }
        public boolean getSupportCarFusion() { return fusion; }
        public boolean getSupportDoubleOpen() { return dblOpen; }
        public boolean getEntertainmentApp() { return ent; }
        public boolean getExperimentalApp() { return exp; }
        public String getDoubleOpenMinVersion() { return dblMin; }
        public String getIconUrl() { return icon; }
        public Long getSize() { return size; }
        public String getDeveloper() { return dev; }
        public String getVerName() { return verName; }
        public String getDisplayParams() { return display; }
        public boolean getLocalLabApp() { return localLab; }
    }

    /** Only the 11-arg shape (no full ctor) → cloner must return null (caller falls back). */
    public static final class Only11 {
        public Only11(String a, String b, String c, int st, int lt, String lp, String at, String sat,
                      boolean z1, boolean z2, boolean z3) { }
        public String getAppName() { return "x"; }
    }

    private static Full vdSpotify() {
        return new Full("Spotify", BridgeConfig.SPOTIFY_PACKAGE, "123", 7, 0,
                "{\"displayId\":3}", "media", "music",
                true, false, true, true, false, true,
                "100", "https://icon", 42L, "Spotify AB", "9.1", "{\"w\":1}", true);
    }

    @Test
    public void fullClone_keepsAllFields_changesOnlyLaunch() throws Exception {
        Full orig = vdSpotify();
        CertifiedInfoCloner.Result r = CertifiedInfoCloner.cloneAsMedia(orig, Full.class, "999");
        assertNotNull(r);
        Full c = (Full) r.clone;
        assertEquals(1, c.launchType);
        assertEquals(BridgeConfig.SPOTIFY_LAUNCH_PARAMS, c.launchParams);
        assertEquals(7, c.status);                 // status untouched
        assertEquals("Spotify", c.appName);
        assertEquals(BridgeConfig.SPOTIFY_PACKAGE, c.appPackageName);
        assertEquals("123", c.appVersion);         // original version kept
        assertEquals("media", c.appType);
        assertEquals("music", c.secondaryAppType);
        assertTrue(c.drive && !c.carPlus && c.fusion && c.dblOpen && !c.ent && c.exp);
        assertEquals("100", c.dblMin);
        assertEquals("https://icon", c.icon);
        assertEquals(Long.valueOf(42L), c.size);
        assertEquals("Spotify AB", c.dev);
        assertEquals("9.1", c.verName);
        assertEquals("{\"w\":1}", c.display);
        assertTrue(c.localLab);
        // original untouched
        assertEquals(0, orig.launchType);
        assertEquals("{\"displayId\":3}", orig.launchParams);
        // before / after recorded for the state log
        assertEquals(0, r.before[CertifiedInfoCloner.IDX_LAUNCH_TYPE]);
        assertEquals(1, r.after[CertifiedInfoCloner.IDX_LAUNCH_TYPE]);
        String d = CertifiedInfoCloner.describe(r.before);
        assertTrue(d, d.contains("status=7") && d.contains("lt=0") && d.contains("icon=set"));
    }

    @Test
    public void emptyTypeAndVersion_getSameFallbacksAs037() throws Exception {
        Full orig = new Full("", BridgeConfig.SPOTIFY_PACKAGE, "", 4, 0, null, "", null,
                false, false, false, false, false, false, null, null, null, null, null, null, false);
        CertifiedInfoCloner.Result r = CertifiedInfoCloner.cloneAsMedia(orig, Full.class, "555");
        assertNotNull(r);
        Full c = (Full) r.clone;
        assertEquals("Spotify", c.appName);
        assertEquals("555", c.appVersion);
        assertEquals("media", c.appType);
        assertNull(c.secondaryAppType);            // full clone keeps original null
        assertEquals(4, c.status);
        CertifiedInfoCloner.Result r2 = CertifiedInfoCloner.cloneAsMedia(orig, Full.class, null);
        assertEquals("1", ((Full) r2.clone).appVersion);
    }

    @Test
    public void shapeMismatch_returnsNull() throws Exception {
        assertNull(CertifiedInfoCloner.cloneAsMedia(
                new Only11("a", "b", "c", 4, 0, null, null, null, true, true, true),
                Only11.class, "1"));
        assertNull(CertifiedInfoCloner.cloneAsMedia(null, Full.class, "1"));
        assertNull(CertifiedInfoCloner.cloneAsMedia("not info", Full.class, "1"));
    }

    @Test
    public void getterOrder_matchesCtorTypes() {
        assertEquals(21, CertifiedInfoCloner.GETTERS.length);
        assertEquals(21, CertifiedInfoCloner.CTOR_TYPES.length);
    }
}
