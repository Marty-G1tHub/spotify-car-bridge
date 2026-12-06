package com.droidforge.spotifycarbridge;

/**
 * Static configuration for the SpotifyCarBridge LSPosed module.
 *
 * <p>Car+ hooks use stable (non-obfuscated) class names verified on 17.32.1 and 17.32.4; internal methods resolve by shape.
 * Spotify hooks are located at runtime by {@link SpotifyStructureResolver}
 * using MediaBrowser marker strings / method shapes — obfuscated {@code p.*}
 * names are never hardcoded in the installer.
 */
public final class BridgeConfig {

    public static final String TAG = "SpotifyCarBridge";

    /** Must match module versionName / versionCode in build.gradle.kts. */
    public static final String MODULE_VERSION = "1.0.0";
    public static final int MODULE_VERSION_CODE = 10000;

    public static final String CARPLUS_PACKAGE = "com.oplus.ocar";
    public static final String SPOTIFY_PACKAGE = "com.spotify.music";

    /** Car+ analysed build (diagnostics). */
    public static final String EXPECTED_CARPLUS_VERSION = "17.32.1";

    /**
     * Golden Spotify build used for unit tests of the structural resolver.
     * Runtime does not require this version; it resolves by structure.
     */
    public static final String GOLDEN_SPOTIFY_VERSION = "9.1.94.1929";

    // ---- Car+ side (stable names) ----
    public static final String OCAR_APPS =
            "com.oplus.ocar.appmanager.impl.OCarApps";
    /** Car+ OCarAppManagerImpl (pipeline watch: constructor breadcrumb only). */
    public static final String OCAR_APP_MANAGER_IMPL =
            "com.oplus.ocar.appmanager.impl.OCarAppManagerImpl";
    public static final String CERTIFIED_APP_INFO =
            "com.oplus.ocar.carcontrol.CertifiedAppInfo";
    public static final String KOTLIN_CONTINUATION = "kotlin.coroutines.Continuation";
    /** kotlinx MutableStateFlow impl — OCarAppAuthConfig.c is this type. */
    public static final String STATE_FLOW_IMPL =
            "kotlinx.coroutines.flow.StateFlowImpl";
    /** Breadcrumb dir (bypasses OPPO per-process logcat LOG_FLOWCTRL drops). */
    public static final String BREADCRUMB_REL =
            "SpotifyCarBridge/loaded.txt";

    /**
     * launchParams mirrors 网易云音乐 exactly (media, no hard-coded className) so
     * Car+ resolves Spotify's real MediaBrowserService via PackageManager
     * ({@code OCarApps.n} MBS path).
     */
    public static final String SPOTIFY_LAUNCH_PARAMS =
            "{\"appType\":\"media\",\"continuable\": false}";

    // ---- diagnostics limits (breadcrumb file only; trace() unaffected; same caps as 0.3.4) ----
    /** loaded.txt is rotated to loaded.txt.1 once it exceeds this size. */
    public static final long BREADCRUMB_MAX_BYTES = 256L * 1024L;
    /** Per-hook caps, certified-list decisions and unrelated lists counted separately. */
    public static final int NOTE_CAP_EMIT_CERT = 25;
    public static final int NOTE_CAP_EMIT_OTHER = 25;
    public static final int NOTE_CAP_FUNNEL_CERT = 25;
    public static final int NOTE_CAP_FUNNEL_OTHER = 25;
    public static final int NOTE_CAP_FLOW_CERT = 40;
    public static final int NOTE_CAP_FLOW_OTHER = 40;
    public static final int NOTE_CAP_H_OTHER = 80;
    public static final int NOTE_CAP_H_SPOTIFY = 80;
    public static final int NOTE_CAP_REPLACE_DETAIL = 20;
    /** Max breadcrumb lines written by the Spotify process (pkg=com.spotify.music). */
    public static final int NOTE_CAP_SPOTIFY_PROCESS = 60;

    private BridgeConfig() {
    }
}
