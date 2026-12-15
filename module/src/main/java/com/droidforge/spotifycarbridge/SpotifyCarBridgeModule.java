package com.droidforge.spotifycarbridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * SpotifyCarBridge — libxposed API 102.
 *
 * <p>Car+: inject Spotify into certified MBS list (stable names).
 * Spotify: background structural resolve → atomic install of configurator +
 * trust (+ optional onGetRoot diag). Fail-closed; never leaves a half-installed
 * Spotify hook set. Ordinary Spotify use stays stock until/unless resolve OK.
 *
 * <p>0.3.1: diagnostic-focused — reliable version logs, inject before/after,
 * read-only OCarApps.h peek for Spotify, trust/configurator path insight.
 * Behavioural change limited to CertifiedAppInfo ctor (11-arg, carFusion=true
 * matching NetEase/QQ media templates; 10-arg hard-coded carFusion=false).
 *
 * <p>0.3.2: every module message is dual-written via {@code trace()} to
 * {@code android.util.Log} (adb logcat) AND {@code XposedInterface.log}
 * (framework / manager Xposed log). Official libxposed docs: {@code log()}
 * writes the <em>Xposed log</em>, which may never appear in plain logcat —
 * absence of SpotifyCarBridge in adb dumps is therefore not proof the module
 * is inactive. Lifecycle entry points are wrapped so load failures cannot
 * vanish silently.
 *
 * <p>0.3.3: Car+ StateFlowImpl.setValue/tryEmit inject (covers AuthConfig cache
 * load, not only collector emit); file breadcrumbs (OPPO LOG_FLOWCTRL drops
 * com.oplus.ocar logcat); Spotify 45s watchdog if Car+ never hits MBS trust.
 *
 * <p>0.3.5: Spotify-only media-activity capsule left alignment, plus capability-
 * gated standard repeat/shuffle conversion. Native 0.3.4 MBS/trust hooks unchanged.
 * No volume/lyrics data fabrication; no launcher Dock or account changes.
 *
 * <p>0.3.4:
 * OCarApps.f updateAppList funnel hook; one patchCertifiedList for emit / funnel /
 * StateFlow with INJECT, ALREADY_MEDIA and REPLACE_VD (existing non-MBS Spotify
 * entry -> media clone keeping all 21 fields, status untouched; 0.3.7 11-arg clone
 * as recorded fallback); installed Spotify versionCode in appVersion; pipeline
 * constructor watch; per-hook OK/FAIL breadcrumbs; MBS_CONTACT; separately capped
 * diagnostics; breadcrumb writes on one background thread with 256 KB rotation.
 */

public class SpotifyCarBridgeModule extends XposedModule {

    private final AtomicBoolean serviceRouteStarted = new AtomicBoolean(false);
    private final AtomicBoolean carCompatStarted = new AtomicBoolean(false);
    private volatile KotlinCopyPlan carModelPlan;
    private final java.util.Set<Method> certifiedHooked = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private final AtomicBoolean features036Started = new AtomicBoolean(false);
    private final AtomicBoolean extraFeaturesStarted = new AtomicBoolean(false);
    private final AtomicBoolean spotifyResolveStarted = new AtomicBoolean(false);
    private final AtomicBoolean spotifyHooksInstalled = new AtomicBoolean(false);
    private final AtomicBoolean carPlusEmitDiagOnce = new AtomicBoolean(false);
    private final AtomicBoolean carPlusMbsContacted = new AtomicBoolean(false);
    private final AtomicBoolean stateFlowHookInstalled = new AtomicBoolean(false);
    private final AtomicBoolean pipelineWatchInstalled = new AtomicBoolean(false);
    // 0.3.4: diagnostics caps - certified-list decisions vs unrelated lists counted apart.
    private final AtomicInteger emitCertNotes = new AtomicInteger(0);
    private final AtomicInteger emitOtherNotes = new AtomicInteger(0);
    private final AtomicInteger funnelCertNotes = new AtomicInteger(0);
    private final AtomicInteger funnelOtherNotes = new AtomicInteger(0);
    private final AtomicInteger flowCertNotes = new AtomicInteger(0);
    private final AtomicInteger flowOtherNotes = new AtomicInteger(0);
    private final AtomicInteger hOtherNotes = new AtomicInteger(0);
    private final AtomicInteger hSpotifyNotes = new AtomicInteger(0);
    private final AtomicInteger replaceDetailNotes = new AtomicInteger(0);
    private final AtomicInteger spotifyProcessNotes = new AtomicInteger(0);
    private final AtomicInteger spotifyLyricsNotes = new AtomicInteger(0);
    /** Single background writer for breadcrumb file I/O (never blocks hooked threads). */
    private static final ExecutorService BREADCRUMB_IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "spotify-car-bridge-io");
        t.setDaemon(true);
        return t;
    });
    private final ThreadLocal<Boolean> injectingStateFlow = ThreadLocal.withInitial(() -> false);
    private final AtomicReference<ResolvedSpotifyHooks> resolved = new AtomicReference<>();

    @Override
    public void onModuleLoaded(@NonNull ModuleLoadedParam param) {
        try {
            android.util.Log.i(BridgeConfig.TAG,
                    "onModuleLoaded ENTER module=" + BridgeConfig.MODULE_VERSION
                            + " process=" + param.getProcessName());
            trace(Log.INFO,
                    "module loaded in " + param.getProcessName()
                            + " module=" + BridgeConfig.MODULE_VERSION
                            + " (vcode " + BridgeConfig.MODULE_VERSION_CODE + ")"
                            + " framework=" + getFrameworkName()
                            + " api=" + getApiVersion());
        } catch (Throwable t) {
            try {
                android.util.Log.e(BridgeConfig.TAG,
                        "onModuleLoaded FAILED: "
                                + android.util.Log.getStackTraceString(t));
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    @RequiresApi(Build.VERSION_CODES.Q)
    public void onPackageLoaded(@NonNull PackageLoadedParam param) {
        try {
            final String pkg = param.getPackageName();
            final ClassLoader cl = param.getDefaultClassLoader();

            final String proc = currentProcessName();
            // Always hit logcat first so a filtered dump proves load+scope.
            // Also write a breadcrumb file: OPPO LOG_FLOWCTRL can drop com.oplus.ocar
            // logcat lines even when the module is active.
            android.util.Log.i(BridgeConfig.TAG,
                    "onPackageLoaded ENTER pkg=" + pkg
                            + " process=" + proc
                            + " module=" + BridgeConfig.MODULE_VERSION);
            writeBreadcrumb(pkg, proc, "ENTER");

            logPackageLoaded(param);

            if (BridgeConfig.CARPLUS_PACKAGE.equals(pkg)) {
                installCarPlusHooks(cl);
                startCarCompatAsync(param, cl);
                installCarPlusExtras(param, cl);
                install036Features(param, cl, false);
                android.util.Log.i(BridgeConfig.TAG,
                        "onPackageLoaded Car+ hooks install attempted process=" + proc);
            } else if (BridgeConfig.SPOTIFY_PACKAGE.equals(pkg)) {
                // Never block Spotify startup on dex parse — resolve off the load thread.
                startSpotifyResolveAsync(param, cl);
                install036Features(param, cl, true);
                writeBreadcrumb(pkg, proc, "SPOTIFY_RESOLVE_STARTED");
                android.util.Log.i(BridgeConfig.TAG,
                        "onPackageLoaded Spotify resolve kicked off process=" + proc);
            } else {
                android.util.Log.i(BridgeConfig.TAG,
                        "onPackageLoaded ignore (not in module interest): " + pkg
                                + " process=" + proc);
            }
        } catch (Throwable t) {
            try {
                android.util.Log.e(BridgeConfig.TAG,
                        "onPackageLoaded FAILED: "
                                + android.util.Log.getStackTraceString(t));
            } catch (Throwable ignored) {
            }
            try {
                trace(Log.ERROR, "onPackageLoaded FAILED", t);
            } catch (Throwable ignored) {
            }
        }
    }

    private void startCarCompatAsync(PackageLoadedParam param,ClassLoader cl){
        if(!carCompatStarted.compareAndSet(false,true))return;
        ApplicationInfo ai=param.getApplicationInfo();if(ai==null||ai.sourceDir==null)return;
        Thread worker=new Thread(()->{try{
            long started=android.os.SystemClock.elapsedRealtime();
            File apk=new File(ai.sourceDir);
            File cacheFile=ResolvedHookCache.cacheFileForDataDir(ai.dataDir);
            boolean modelBound=false;
            boolean collectorBound=false;
            String cachedCollectorOwner=null;
            String cachedCollectorMethod=null;
            java.util.Map<Integer,String> cachedModelComponents=null;
            java.util.Map<String,String> cachedModelGetters=null;
            String cachedModelCopy=null;

            ResolvedHookCache.CachedCarCompat cached=ResolvedHookCache.readCarCompat(
                    cacheFile,apk,BridgeConfig.MODULE_VERSION_CODE);
            if(cached!=null){
                boolean cacheFailed=false;
                if(cached.hasModel()){
                    try{
                        KotlinCopyPlan plan=KotlinCopyPlan.bindCached(
                                cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO),
                                cached.modelComponents,cached.modelGetters,cached.modelCopyMethod);
                        carModelPlan=plan;
                        modelBound=true;
                        cachedModelComponents=cached.modelComponents;
                        cachedModelGetters=cached.modelGetters;
                        cachedModelCopy=cached.modelCopyMethod;
                        trace(Log.INFO,"CAR_COMPAT_MODEL_OK cache=hit fields="+plan.components.length+" full-field copy/defaults");
                    }catch(Throwable t){
                        cacheFailed=true;
                        trace(Log.WARN,"CAR_COMPAT_MODEL_CACHE_STALE "+t.getClass().getSimpleName()+"; rescanning");
                    }
                }
                if(cached.hasCollector()){
                    try{
                        Method method=CarPlusMethodShapes.typedCollector(
                                cl.loadClass(cached.collectorOwner),
                                cl.loadClass(BridgeConfig.OCAR_APPS),
                                cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO),
                                cl.loadClass(BridgeConfig.KOTLIN_CONTINUATION),false);
                        if(!method.getName().equals(cached.collectorMethod))throw new IllegalStateException("cached collector method differs");
                        if(!installCertifiedListHook(cl,method))throw new IllegalStateException("collector group install failed");
                        collectorBound=true;
                        cachedCollectorOwner=cached.collectorOwner;
                        cachedCollectorMethod=cached.collectorMethod;
                        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE,currentProcessName(),"CARPLUS_HOOK_COLLECTOR_OK_STRUCTURAL");
                        trace(Log.INFO,"CAR_COMPAT_COLLECTOR_OK cache=hit ms="+(android.os.SystemClock.elapsedRealtime()-started));
                    }catch(Throwable t){
                        cacheFailed=true;
                        trace(Log.WARN,"CAR_COMPAT_COLLECTOR_CACHE_STALE "+t.getClass().getSimpleName()+"; rescanning");
                    }
                }
                if(cacheFailed){
                    ResolvedHookCache.invalidate(cacheFile);
                }
                if(modelBound&&collectorBound){
                    return;
                }
            }

            CarPlusCompatDex.Result scan=CarPlusCompatDex.scan(apk);
            if(!modelBound){
                try{KotlinCopyPlan plan=KotlinCopyPlan.bind(cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO),scan.model());
                    carModelPlan=plan;
                    cachedModelComponents=KotlinCopyPlan.extractComponentMap(scan.model());
                    cachedModelGetters=KotlinCopyPlan.extractGetterMap(scan.model());
                    cachedModelCopy=plan.copy.getName();
                    trace(Log.INFO,"CAR_COMPAT_MODEL_OK fields="+plan.components.length+" full-field copy/defaults; no ordered constructor assumption");
                }catch(Throwable t){trace(Log.WARN,"CAR_COMPAT_MODEL_SKIP "+t.getClass().getSimpleName()+"; verified legacy path unchanged");}
            }
            if(!collectorBound){
                try{CarPlusCompatDex.MethodRef target=scan.collector();if(target==null)throw new IllegalStateException("collector relation missing");
                    String ownerBinary=CarPlusCompatDex.binary(target.owner);
                    Method method=CarPlusMethodShapes.typedCollector(cl.loadClass(ownerBinary),
                            cl.loadClass(BridgeConfig.OCAR_APPS),cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO),cl.loadClass(BridgeConfig.KOTLIN_CONTINUATION),false);
                    if(!method.getName().equals(target.name))throw new IllegalStateException("collector reflected method differs from dex");
                    if(!installCertifiedListHook(cl,method))throw new IllegalStateException("collector group install failed");
                    cachedCollectorOwner=ownerBinary;
                    cachedCollectorMethod=target.name;
                    writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE,currentProcessName(),"CARPLUS_HOOK_COLLECTOR_OK_STRUCTURAL");
                    trace(Log.INFO,"CAR_COMPAT_COLLECTOR_OK relation=owner+FlowCollector+typed-list+funnel-call; dex="+scan.dexCount+" ms="+(android.os.SystemClock.elapsedRealtime()-started));
                }catch(Throwable t){trace(Log.WARN,"CAR_COMPAT_COLLECTOR_SKIP "+t.getClass().getSimpleName()+"; no candidate guessed");}
            }
            ResolvedHookCache.writeCarCompat(cacheFile,apk,BridgeConfig.MODULE_VERSION_CODE,
                    new ResolvedHookCache.CachedCarCompat(
                            cachedCollectorOwner,cachedCollectorMethod,
                            cachedModelComponents,cachedModelGetters,cachedModelCopy));
        }catch(Throwable t){trace(Log.WARN,"CAR_COMPAT_SCAN_SKIP "+t.getClass().getSimpleName()+"; bounded scan failed closed");}},"car-compat-structure-resolver");
        worker.setDaemon(true);worker.start();
    }

    private void logPackageLoaded(PackageLoadedParam param) {
        String pkg = param.getPackageName();
        String src = null;
        try {
            ApplicationInfo ai = param.getApplicationInfo();
            if (ai != null) {
                src = ai.sourceDir;
            }
        } catch (Throwable ignored) {
        }
        String ver = resolveVersionName(pkg);
        StringBuilder sb = new StringBuilder(160);
        sb.append("onPackageLoaded called for ").append(pkg);
        sb.append(" ver=").append(ver != null ? ver : "?");
        sb.append(" module=").append(BridgeConfig.MODULE_VERSION);
        if (src != null) {
            sb.append(" apk=").append(src);
        }
        if (BridgeConfig.CARPLUS_PACKAGE.equals(pkg)
                && ver != null
                && !ver.equals(BridgeConfig.EXPECTED_CARPLUS_VERSION)
                && !ver.startsWith(BridgeConfig.EXPECTED_CARPLUS_VERSION)) {
            sb.append(" (Car+ != analysed ")
                    .append(BridgeConfig.EXPECTED_CARPLUS_VERSION)
                    .append("; hooks still attempted)");
            trace(Log.WARN, sb.toString());
        } else if (BridgeConfig.SPOTIFY_PACKAGE.equals(pkg) && ver != null) {
            sb.append(" (golden ").append(BridgeConfig.GOLDEN_SPOTIFY_VERSION)
                    .append("; structural resolve)");
            trace(Log.INFO, sb.toString());
        } else {
            trace(Log.INFO, sb.toString());
        }
    }

    // ---------------------------------------------------------------------
    // A) Car+
    // ---------------------------------------------------------------------
    private void installCarPlusHooks(ClassLoader cl) {
        // Install before native app-list consumers construct/cache their launch intents.
        if (serviceRouteStarted.compareAndSet(false,true)) try {
            new CarPlusServiceRoute(event -> {
                trace(Log.INFO,event);
                writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE,currentProcessName(),event);
            }).install(cl,(target,interceptor)->hook(target).intercept(interceptor),
                    SpotifyCarBridgeModule::currentApplication);
        } catch(Throwable t) {
            trace(Log.WARN,"SERVICE_ROUTE_HOOK_SKIP "+t.getClass().getSimpleName());
            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE,currentProcessName(),"SERVICE_ROUTE_HOOK_SKIP");
        }
        // The third, redundant collector route waits for exact bounded DEX relationship proof.
        // Funnel + certified StateFlow remain installed synchronously, preserving cache/startup coverage.
        boolean collector = false;
        boolean funnel = installUpdateAppListHook(cl);
        boolean flow = installStateFlowInjectHook(cl);
        boolean diag = installBuildAppInfoDiagHook(cl);
        boolean pipeline = installPipelineWatchHooks(cl);
        String proc = currentProcessName();
        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc,
                "CARPLUS_HOOK_COLLECTOR_DEFERRED_STRUCTURAL");
        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc,
                "CARPLUS_HOOK_FUNNEL_" + (funnel ? "OK" : "FAIL"));
        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc,
                "CARPLUS_HOOK_STATEFLOW_" + (flow ? "OK" : "FAIL"));
        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc,
                "CARPLUS_HOOK_DIAG_" + (diag ? "OK" : "FAIL"));
        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc,
                "CARPLUS_HOOK_PIPELINE_" + (pipeline ? "OK" : "FAIL"));
        if (collector || funnel || flow) {
            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc, "CARPLUS_HOOKS_INSTALLED");
        } else {
            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, proc, "CARPLUS_HOOKS_FAILED");
            trace(Log.ERROR, "Car+: NO injection path armed"
                    + " — module present but ineffective in this process");
        }
    }

    /** Independent additions: failures never undo or broaden the stable native bridge. */
    private void installCarPlusExtras(PackageLoadedParam param, ClassLoader cl) {
        if (!extraFeaturesStarted.compareAndSet(false, true)) return;
        java.util.function.Consumer<String> note = SafeLog.wrap(event -> {
            trace(Log.INFO, event);
            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(), event);
        });
        try {
            Class<?> panel = cl.loadClass(CapsuleMover.PANEL);
            Method attach = panel.getDeclaredMethod("onAttachedToWindow");
            attach.setAccessible(true);
            hook(attach).intercept(chain -> {
                Object result = chain.proceed();
                try { CapsuleMover.attach((android.view.View)chain.getThisObject(), note); }
                catch (Throwable t) { note.accept("CAPSULE_SKIP attach " + t.getClass().getSimpleName()); }
                return result;
            });
            note.accept("CAPSULE_HOOK_OK MediaControlPanel only");
        } catch (Throwable t) { note.accept("CAPSULE_HOOK_SKIP " + t); }
        final ApplicationInfo ai = param.getApplicationInfo();
        if (ai == null || ai.sourceDir == null) { note.accept("MODE_HOOK_SKIP no APK"); return; }
        Thread worker = new Thread(() -> {
            List<XposedInterface.HookHandle> added = new ArrayList<>();
            try {
                File cacheFile = ResolvedHookCache.cacheFileForDataDir(ai.dataDir);
                CarPlusModeBridge bridge = new CarPlusModeBridge(cl, new File(ai.sourceDir), cacheFile, note);
                added.add(hook(bridge.update).intercept(chain -> {
                    Object raw=chain.getArg(1);
                    Object adapted=bridge.decorate(chain.getArg(0),raw);
                    Object result = adapted==raw ? chain.proceed()
                            : chain.proceed(new Object[]{chain.getArg(0),adapted});
                    // E may short-circuit on equal track metadata. Still update capability
                    // visibility after mode/actions change; never keep a stale enabled button.
                    bridge.reconcile(chain.getArg(0),adapted);
                    return result;
                }));
                added.add(hook(bridge.cycle).intercept(chain -> {
                    if (bridge.command(chain.getThisObject(),null)) return null;
                    return chain.proceed();
                }));
                added.add(hook(bridge.select).intercept(chain -> {
                    Integer wanted=bridge.enumMode(chain.getArg(0));
                    if (wanted!=null && bridge.command(chain.getThisObject(),wanted)) return null;
                    return chain.proceed();
                }));
                for (Method event : new Method[]{bridge.repeatChanged,bridge.shuffleChanged,bridge.ready}) {
                    added.add(hook(event).intercept(chain -> {
                        Object result=chain.proceed();
                        bridge.refresh(chain.getThisObject(), false);
                        return result;
                    }));
                }
                added.add(hook(bridge.playbackChanged).intercept(chain -> {
                    Object result=chain.proceed();
                    bridge.refresh(chain.getThisObject(), true);
                    return result;
                }));
                note.accept("MODE_HOOKS_OK cycle="+bridge.cycle.getName()
                        +" update="+bridge.update.getName()+" runtime capability gates active");
            } catch (Throwable t) {
                unhookAll(added);
                note.accept("MODE_HOOK_SKIP atomic rollback " + t);
            }
        }, "spotify-car-feature-resolver");
        worker.setDaemon(true);
        worker.start();
    }

    /** 0.3.6 groups are independent: native 0.3.4 and verified 0.3.5 code stays frozen. */
    private void install036Features(PackageLoadedParam param, ClassLoader cl, boolean spotify) {
        if (!features036Started.compareAndSet(false, true)) return;
        java.util.function.Consumer<String> note = SafeLog.wrap(event -> {
            trace(Log.INFO, event);
            writeBreadcrumb(spotify ? BridgeConfig.SPOTIFY_PACKAGE : BridgeConfig.CARPLUS_PACKAGE,
                    currentProcessName(), event);
        });
        HookGroup036.Installer installer = (target, interceptor) -> hook(target).intercept(interceptor);
        if (spotify) {
            // 0.3.18: independent stability guard (SystemUI MBS anti-ANR + early-play crash).
            try { new SpotifyMediaGuard(installer, note).install(cl); }
            catch (Throwable t) { note.accept("GUARD_SKIP " + t.getClass().getSimpleName()); }
            try {
                SpotifyCollectionRelay relay = new SpotifyCollectionRelay(installer, note);
                relay.install(cl);
                try {
                    relay.setActiveFetcher(new ActiveLyricsFetcher(relay::lyricsActive, note));
                    note.accept("LYRICS_ACTIVE_INIT_OK source=lrclib");
                } catch (Throwable t) {
                    note.accept("LYRICS_ACTIVE_INIT_SKIP " + t.getClass().getSimpleName());
                }
                ApplicationInfo app = param.getApplicationInfo();
                if (app != null && app.sourceDir != null) {
                    Thread lyrics = new Thread(() -> {
                        File apk = new File(app.sourceDir);
                        File cacheFile = ResolvedHookCache.cacheFileForDataDir(app.dataDir);
                        int vcode = BridgeConfig.MODULE_VERSION_CODE;
                        boolean localInstalled = false;
                        boolean onlineInstalled = false;
                        java.util.function.Consumer<ResolvedHookCache.CachedUiLyrics> uiWriter =
                                ui -> ResolvedHookCache.writeSpotifyUiLyrics(cacheFile, apk, vcode, ui);

                        ResolvedHookCache.CachedLocalLyrics cachedLocal =
                                ResolvedHookCache.readSpotifyLocalLyrics(cacheFile, apk, vcode);
                        if (cachedLocal != null) {
                            try {
                                new SpotifyLyricsCapture(cachedLocal, cl, note).install(installer, relay);
                                localInstalled = true;
                                note.accept("LYRICS_LOCAL_CACHE_HIT verified by reflection");
                            } catch (Throwable t) {
                                ResolvedHookCache.invalidate(cacheFile);
                                note.accept("LYRICS_LOCAL_CACHE_STALE " + t.getClass().getSimpleName() + "; rescanning");
                            }
                        }

                        ResolvedHookCache.CachedOnlineLyrics cachedOnline =
                                ResolvedHookCache.readSpotifyOnlineLyrics(cacheFile, apk, vcode);
                        ResolvedHookCache.CachedUiLyrics cachedUi =
                                ResolvedHookCache.readSpotifyUiLyrics(cacheFile, apk, vcode);
                        if (cachedOnline != null) {
                            try {
                                new SpotifyOnlineLyricsCapture(cachedOnline, cachedUi, apk, cl, note, uiWriter)
                                        .install(installer, relay);
                                onlineInstalled = true;
                                note.accept("LYRICS_ONLINE_CACHE_HIT verified by reflection");
                            } catch (Throwable t) {
                                ResolvedHookCache.invalidate(cacheFile);
                                note.accept("LYRICS_ONLINE_CACHE_STALE " + t.getClass().getSimpleName() + "; rescanning");
                            }
                        }

                        if (!localInstalled || !onlineInstalled) {
                            SpotifyLyricsDexBundle.ScanResult bundle = null;
                            try {
                                bundle = SpotifyLyricsDexBundle.scan(apk, !localInstalled, !onlineInstalled);
                            } catch (Throwable t) {
                                note.accept("LYRICS_BUNDLE_SCAN_SKIP " + t.getClass().getSimpleName());
                            }
                            if (!localInstalled && bundle != null && bundle.local != null) {
                                try {
                                    SpotifyLyricsCapture cap = new SpotifyLyricsCapture(bundle.local, cl, note);
                                    cap.install(installer, relay);
                                    ResolvedHookCache.writeSpotifyLocalLyrics(cacheFile, apk, vcode, cap.toCached());
                                } catch (Throwable t) {
                                    note.accept("LYRICS_RESOLVE_SKIP " + t.getClass().getSimpleName()
                                            + (t.getMessage() != null ? ":" + t.getMessage() : ""));
                                }
                            }
                            if (!onlineInstalled && bundle != null && bundle.online != null) {
                                try {
                                    SpotifyOnlineLyricsCapture cap = new SpotifyOnlineLyricsCapture(
                                            bundle.online, apk, cl, note, cachedUi, uiWriter);
                                    cap.install(installer, relay);
                                    ResolvedHookCache.writeSpotifyOnlineLyrics(cacheFile, apk, vcode, cap.toCachedOnline());
                                } catch (Throwable t) {
                                    note.accept("LYRICS_ONLINE_RESOLVE_SKIP " + t.getClass().getSimpleName());
                                }
                            }
                        }
                    }, "spotify-local-lyrics-resolver");
                    lyrics.setDaemon(true);
                    lyrics.start();
                }
            } catch (Throwable t) { note.accept("COLLECT_RELAY_SKIP " + t.getClass().getSimpleName()); }
            try { LyricsSessionDiagnostics.install(installer, note); }
            catch (Throwable t) { note.accept("LYRICS_DIAG_SPOTIFY_SKIP type=" + t.getClass().getSimpleName()); }
        } else {
            CarPlusLyricsWhitelistBridge.installAsync(param.getApplicationInfo(), cl, note);
            try { new CarPlusTreeBridge(cl, note).install(installer); }
            catch (Throwable t) { note.accept("TREE_RESOLVE_SKIP " + t.getClass().getSimpleName()); }
            try { new CarPlusCollectionBridge(cl, note).install(installer); }
            catch (Throwable t) { note.accept("COLLECT_CAR_RESOLVE_SKIP " + t.getClass().getSimpleName()); }
            Thread diagnostics = new Thread(() -> {
                try { new CarPlusLyricsDiagnostics(cl, note).install(installer); }
                catch (Throwable t) { note.accept("LYRICS_DIAG_CAR_SKIP reason=" + CarPlusLyricsDiagnostics.reason(t)); }
            }, "scb-lyrics-diagnostics");
            diagnostics.setDaemon(true);
            diagnostics.start();
        }
    }

    /** 0.3.7 port: constructor breadcrumbs only (pipeline liveness), result untouched. */
    private boolean installPipelineWatchHooks(ClassLoader cl) {
        if (!pipelineWatchInstalled.compareAndSet(false, true)) {
            return true;
        }
        boolean any = false;
        try {
            Class<?> mgr = cl.loadClass(BridgeConfig.OCAR_APP_MANAGER_IMPL);
            for (Constructor<?> c : mgr.getDeclaredConstructors()) {
                c.setAccessible(true);
                hook(c).intercept(chain -> {
                    Object r = chain.proceed();
                    writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                            "MANAGER_CREATED");
                    return r;
                });
                any = true;
            }
        } catch (Throwable t) {
            trace(Log.WARN, "Car+: manager watch unavailable: " + t);
        }
        try {
            Class<?> apps = cl.loadClass(BridgeConfig.OCAR_APPS);
            for (Constructor<?> c : apps.getDeclaredConstructors()) {
                c.setAccessible(true);
                hook(c).intercept(chain -> {
                    Object r = chain.proceed();
                    writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                            "OCARAPPS_CREATED");
                    return r;
                });
                any = true;
            }
        } catch (Throwable t) {
            trace(Log.WARN, "Car+: OCarApps watch unavailable: " + t);
        }
        if (!any) {
            pipelineWatchInstalled.set(false);
        }
        return any;
    }

    /** 0.3.7 port: capped CALL_* breadcrumb describing a hook decision. */
    private void noteCall(String kind, AtomicInteger counter, int cap, Object arg, String decision) {
        try {
            int n = counter.incrementAndGet();
            if (n > cap) {
                return;
            }
            int size = -1;
            String elem = "notalist";
            if (arg instanceof List) {
                List<?> l = (List<?>) arg;
                size = l.size();
                elem = "empty";
                for (Object o : l) {
                    if (o != null) {
                        elem = o.getClass().getName();
                        break;
                    }
                }
            }
            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                    "CALL_" + kind + " n=" + n + " size=" + size + " elem=" + elem
                            + " decision=" + decision);
        } catch (Throwable ignored) {
        }
    }

    private boolean installCertifiedListHook(ClassLoader cl, Method resolved) {
        try {
            final Class<?> infoClz = cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO);
            final Method getPkg = infoClz.getMethod("getAppPackageName");
            final Method getLaunchType = infoClz.getMethod("getLaunchType");
            final Method getAppType = infoClz.getMethod("getAppType");
            final CertifiedListInjector.PackageReader reader =
                    e -> (String) getPkg.invoke(e);

            if(resolved==null)throw new IllegalArgumentException("collector requires DEX relationship proof");
            final Method emit = resolved;
            synchronized(certifiedHooked){if(certifiedHooked.contains(emit))return true;
            HookGroup036 group=new HookGroup036((target,interceptor)->hook(target).intercept(interceptor));
            try { group.add(emit,chain -> {
                try {
                    Object arg = chain.getArg(0);
                    if (!CertifiedListInjector.looksLikeCertifiedList(arg, infoClz)) {
                        noteCall("EMIT", emitOtherNotes, BridgeConfig.NOTE_CAP_EMIT_OTHER,
                                arg, "SKIP_NOT_CERTIFIED");
                        if (carPlusEmitDiagOnce.compareAndSet(false, true)) {
                            trace(Log.INFO, "Car+: emit typed path skipped once"
                                            + " (empty / not CertifiedAppInfo list)"
                                            + " — may be overloaded non-certified flow");
                        }
                        return chain.proceed();
                    }
                    @SuppressWarnings("unchecked")
                    List<Object> list = (List<Object>) arg;
                    String beforeSummary = summarizeCertifiedList(
                            list, reader, getLaunchType, getAppType);
                    List<Object> patched = patchCertifiedList(list, infoClz, reader,
                            getLaunchType, "EMIT", emitCertNotes,
                            BridgeConfig.NOTE_CAP_EMIT_CERT);
                    if (patched == null) {
                        trace(Log.INFO, "Car+: certified list kept as-is. before={"
                                + beforeSummary + "}");
                        return chain.proceed();
                    }
                    trace(Log.INFO, "Car+: patching certified list (Spotify media entry)."
                                    + " before={" + beforeSummary + "}"
                                    + " count " + list.size() + " -> " + patched.size());
                    Object cont = chain.getArg(1);
                    Object result = chain.proceed(new Object[]{patched, cont});
                    trace(Log.INFO, "Car+: MBS injection accepted"
                                    + " (patched list provided to emit)");
                    return result;
                } catch (Throwable t) {
                    trace(Log.WARN, "Car+: inject skipped, original kept: " + t);
                    return chain.proceed();
                }
            });
            group.commit();certifiedHooked.add(emit);
            } catch(Throwable failure){group.rollback();throw failure;}}
            trace(Log.INFO, "Car+: certified collector structurally bound " + emit.getDeclaringClass().getName()+"."+emit.getName());
            return true;
        } catch (Throwable t) {
            trace(Log.ERROR, "Car+: collector hook unavailable (Car+ unaffected): " + t);
            return false;
        }
    }

    /**
     * 0.3.7 port: static {@code OCarApps.f(OCarApps, List, Continuation)} is the
     * updateAppList funnel (Car+ 17.32.1). Patches the List argument only.
     */
    private boolean installUpdateAppListHook(ClassLoader cl) {
        try {
            final Class<?> infoClz = cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO);
            final Method getPkg = infoClz.getMethod("getAppPackageName");
            final Method getLaunchType = infoClz.getMethod("getLaunchType");
            final CertifiedListInjector.PackageReader reader =
                    e -> (String) getPkg.invoke(e);
            Class<?> appsClz = cl.loadClass(BridgeConfig.OCAR_APPS);
            Method f = CarPlusMethodShapes.funnel(appsClz,cl.loadClass(BridgeConfig.KOTLIN_CONTINUATION));
            f.setAccessible(true);
            hook(f).intercept(chain -> {
                try {
                    Object arg = chain.getArg(1);
                    if (!CertifiedListInjector.looksLikeCertifiedList(arg, infoClz)) {
                        noteCall("FUNNEL", funnelOtherNotes, BridgeConfig.NOTE_CAP_FUNNEL_OTHER,
                                arg, "SKIP_NOT_CERTIFIED");
                        return chain.proceed();
                    }
                    @SuppressWarnings("unchecked")
                    List<Object> list = (List<Object>) arg;
                    List<Object> patched = patchCertifiedList(list, infoClz, reader,
                            getLaunchType, "FUNNEL", funnelCertNotes,
                            BridgeConfig.NOTE_CAP_FUNNEL_CERT);
                    if (patched == null) {
                        return chain.proceed();
                    }
                    trace(Log.INFO, "Car+: updateAppList funnel patch Spotify "
                            + list.size() + " -> " + patched.size());
                    writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                            patched.size() > list.size() ? "FUNNEL_INJECT" : "FUNNEL_REPLACE");
                    return chain.proceed(new Object[]{chain.getArg(0), patched, chain.getArg(2)});
                } catch (Throwable t) {
                    trace(Log.WARN, "Car+: funnel inject skipped, original kept: " + t);
                    return chain.proceed();
                }
            });
            trace(Log.INFO, "Car+: hooked " + BridgeConfig.OCAR_APPS + "."
                    + f.getName() + " updateAppList funnel (unique typed shape)");
            return true;
        } catch (Throwable t) {
            trace(Log.ERROR, "Car+: funnel hook unavailable (Car+ unaffected): " + t);
            return false;
        }
    }

    /**
     * Read-only peek at OCarApps.h for Spotify: confirms launchType mapping
     * (1→MBS / else VD) and whether launch Intent resolved. Does not alter
     * return value. 0.3.7: H_CALL breadcrumbs (0.3.4: Spotify and other apps
     * capped separately).
     */
    private boolean installBuildAppInfoDiagHook(ClassLoader cl) {
        try {
            final Class<?> infoClz = cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO);
            final Class<?> appsClz = cl.loadClass(BridgeConfig.OCAR_APPS);
            final Method h = CarPlusMethodShapes.method(appsClz,false,null,infoClz);
            h.setAccessible(true);

            final Method getPkg = infoClz.getMethod("getAppPackageName");
            final Method getLt = infoClz.getMethod("getLaunchType");
            final Method getAt = infoClz.getMethod("getAppType");
            final Method getDrive = infoClz.getMethod("getSupportDriveMode");
            final Method getCarPlus = infoClz.getMethod("getSupportCarPlusMode");
            final Method getFusion = infoClz.getMethod("getSupportCarFusion");
            final Method getStatus = infoClz.getMethod("getStatus");
            final Method getParams = infoClz.getMethod("getLaunchParams");

            hook(h).intercept(chain -> {
                Object info = chain.getArg(0);
                Object result = chain.proceed();
                try {
                    String pkg = info != null ? (String) getPkg.invoke(info) : null;
                    if (!BridgeConfig.SPOTIFY_PACKAGE.equals(pkg)) {
                        if (hOtherNotes.incrementAndGet() <= BridgeConfig.NOTE_CAP_H_OTHER) {
                            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                                    "H_CALL pkg=" + pkg + " outLt=" + readOutLaunchType(result));
                        }
                        return result;
                    }
                    int lt = info != null ? (Integer) getLt.invoke(info) : -1;
                    String at = info != null ? (String) getAt.invoke(info) : null;
                    int st = info != null ? (Integer) getStatus.invoke(info) : -1;
                    boolean drive = info != null && Boolean.TRUE.equals(getDrive.invoke(info));
                    boolean carPlus = info != null && Boolean.TRUE.equals(getCarPlus.invoke(info));
                    boolean fusion = info != null && Boolean.TRUE.equals(getFusion.invoke(info));
                    String params = info != null ? (String) getParams.invoke(info) : null;

                    String outLt = null;
                    String intentSummary = "result=null";
                    if (result != null) {
                        try {
                            Method rLt = result.getClass().getMethod("getLaunchType");
                            Object enumLt = rLt.invoke(result);
                            outLt = enumLt != null ? String.valueOf(enumLt) : "null";
                        } catch (Throwable ignored) {
                        }
                        try {
                            Method rIntent = result.getClass().getMethod("getLaunchIntent");
                            Object intent = rIntent.invoke(result);
                            if (intent == null) {
                                intentSummary = "intent=null (MBS resolve may have failed)";
                            } else if (intent instanceof Intent) {
                                Intent i = (Intent) intent;
                                intentSummary = "intent action=" + i.getAction()
                                        + " cmp=" + i.getComponent();
                            } else {
                                intentSummary = "intent=" + intent.getClass().getName();
                            }
                        } catch (Throwable t) {
                            intentSummary = "intent-read-fail:" + t.getClass().getSimpleName();
                        }
                    }
                    trace(Log.INFO, "Car+: app-info Spotify"
                                    + " in={lt=" + lt + " status=" + st
                                    + " appType=" + at
                                    + " drive=" + drive
                                    + " carPlus=" + carPlus
                                    + " fusion=" + fusion
                                    + " params=" + params + "}"
                                    + " out={launchType=" + outLt
                                    + " " + intentSummary + "}");
                    if (hSpotifyNotes.incrementAndGet() <= BridgeConfig.NOTE_CAP_H_SPOTIFY) {
                        String cmp = "noresult";
                        if (result != null) {
                            try {
                                Object intent = result.getClass().getMethod("getLaunchIntent")
                                        .invoke(result);
                                if (intent == null) {
                                    cmp = "null";
                                } else if (intent instanceof Intent) {
                                    ComponentName c = ((Intent) intent).getComponent();
                                    cmp = c != null ? c.getClassName() : "nocomponent";
                                } else {
                                    cmp = "other";
                                }
                            } catch (Throwable t) {
                                cmp = "readfail";
                            }
                        }
                        writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                                "H_CALL pkg=" + pkg + " outLt=" + outLt + " intent=" + cmp);
                    }
                } catch (Throwable t) {
                    trace(Log.WARN, "Car+: app-info diag error: " + t);
                }
                return result;
            });
            trace(Log.INFO, "Car+: hooked " + BridgeConfig.OCAR_APPS + "."
                            + h.getName()
                            + "(CertifiedAppInfo) diag-only");
            return true;
        } catch (Throwable t) {
            trace(Log.WARN, "Car+: app-info diag hook unavailable: " + t);
            return false;
        }
    }

    private static String readOutLaunchType(Object result) {
        if (result == null) {
            return "?";
        }
        try {
            Object v = result.getClass().getMethod("getLaunchType").invoke(result);
            return v != null ? String.valueOf(v) : "null";
        } catch (Throwable t) {
            return "?";
        }
    }

    /**
     * Concise list insight: total, media count, lt histogram, Spotify present,
     * up to 3 media package names (not full user list).
     */
    private static String summarizeCertifiedList(
            List<Object> list,
            CertifiedListInjector.PackageReader reader,
            Method getLaunchType,
            Method getAppType) {
        int total = list.size();
        int media = 0;
        int lt0 = 0;
        int lt1 = 0;
        int ltOther = 0;
        boolean hasSpotify = false;
        List<String> mediaSample = new ArrayList<>(3);
        for (Object e : list) {
            if (e == null) {
                continue;
            }
            try {
                String pkg = reader.packageOf(e);
                if (BridgeConfig.SPOTIFY_PACKAGE.equals(pkg)) {
                    hasSpotify = true;
                }
                String at = (String) getAppType.invoke(e);
                int lt = (Integer) getLaunchType.invoke(e);
                if (lt == 0) {
                    lt0++;
                } else if (lt == 1) {
                    lt1++;
                } else {
                    ltOther++;
                }
                if (at != null && "media".equalsIgnoreCase(at)) {
                    media++;
                    if (mediaSample.size() < 3 && pkg != null) {
                        mediaSample.add(pkg);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return "n=" + total
                + " media=" + media
                + " lt0(VD)=" + lt0
                + " lt1(MBS)=" + lt1
                + " ltOther=" + ltOther
                + " spotify=" + hasSpotify
                + " mediaSample=" + mediaSample;
    }

    private Object buildSpotifyInfo(Class<?> infoClz) {
        try {
            KotlinCopyPlan plan=carModelPlan;if(plan!=null&&plan.type==infoClz){Object fresh=plan.freshSpotify(resolveInstalledVersionCode(BridgeConfig.SPOTIFY_PACKAGE));if(fresh!=null)return fresh;}
            // 11-arg: drive + carPlus + carFusion (10-arg hard-codes carFusion=false;
            // NetEase/QQ media templates use carFusion=true).
            Constructor<?> c = infoClz.getDeclaredConstructor(
                    String.class, String.class, String.class,
                    int.class, int.class,
                    String.class, String.class, String.class,
                    boolean.class, boolean.class, boolean.class);
            c.setAccessible(true);
            // 0.3.7: installed Spotify versionCode instead of a fixed "1".
            String ver = resolveInstalledVersionCode(BridgeConfig.SPOTIFY_PACKAGE);
            if (ver == null || ver.isEmpty()) {
                ver = "1";
            }
            Object fresh=c.newInstance(
                    "Spotify",
                    BridgeConfig.SPOTIFY_PACKAGE,
                    ver,
                    4,
                    1,
                    BridgeConfig.SPOTIFY_LAUNCH_PARAMS,
                    "media",
                    "media",
                    true,
                    true,
                    true);
            if(!BridgeConfig.SPOTIFY_PACKAGE.equals(infoClz.getMethod("getAppPackageName").invoke(fresh))
                    ||!Integer.valueOf(1).equals(infoClz.getMethod("getLaunchType").invoke(fresh))
                    ||!Integer.valueOf(4).equals(infoClz.getMethod("getStatus").invoke(fresh))
                    ||!BridgeConfig.SPOTIFY_LAUNCH_PARAMS.equals(infoClz.getMethod("getLaunchParams").invoke(fresh))
                    ||!"Spotify".equals(infoClz.getMethod("getAppName").invoke(fresh))
                    ||!ver.equals(infoClz.getMethod("getAppVersion").invoke(fresh))
                    ||!"media".equals(infoClz.getMethod("getAppType").invoke(fresh))
                    ||!"media".equals(infoClz.getMethod("getSecondaryAppType").invoke(fresh))
                    ||!Boolean.TRUE.equals(infoClz.getMethod("getSupportDriveMode").invoke(fresh))
                    ||!Boolean.TRUE.equals(infoClz.getMethod("getSupportCarPlusMode").invoke(fresh))
                    ||!Boolean.TRUE.equals(infoClz.getMethod("getSupportCarFusion").invoke(fresh)))return null;
            return fresh;
        } catch (Throwable t) {
            trace(Log.ERROR, "Car+: build CertifiedAppInfo failed", t);
            return null;
        }
    }

    /**
     * 0.3.7 port, shared by emit / funnel / StateFlow:
     * absent → append new MBS entry (INJECT); present with launchType 1 →
     * unchanged (ALREADY_MEDIA, returns null); present otherwise → replace with
     * a media clone (REPLACE_VD). Returns null to keep the original list.
     */
    @Nullable
    private List<Object> patchCertifiedList(
            List<Object> list,
            Class<?> infoClz,
            CertifiedListInjector.PackageReader reader,
            Method getLaunchType,
            String kind,
            AtomicInteger certNotes,
            int cap) {
        int idx = CertifiedListInjector.indexOfPackage(list, BridgeConfig.SPOTIFY_PACKAGE, reader);
        if (idx < 0) {
            Object spotify = buildSpotifyInfo(infoClz);
            if (spotify == null) {
                noteCall(kind, certNotes, cap, list, "BUILD_FAIL");
                return null;
            }
            noteCall(kind, certNotes, cap, list, "INJECT");
            return CertifiedListInjector.appendedCopy(list, spotify);
        }
        Object existing = list.get(idx);
        int lt;
        try {
            Object v = getLaunchType.invoke(existing);
            lt = v instanceof Integer ? (Integer) v : Integer.MIN_VALUE;
        } catch (Throwable t) {
            lt = Integer.MIN_VALUE;
        }
        if (lt == 1) {
            noteCall(kind, certNotes, cap, list, "ALREADY_MEDIA");
            return null;
        }
        Object replacement = buildMediaClone(existing, infoClz, kind);
        // Unknown native fields must never be replaced by a lossy fresh/11-arg entry.
        if (replacement == null) {
            noteCall(kind, certNotes, cap, list, "BUILD_FAIL");
            return null;
        }
        noteCall(kind, certNotes, cap, list, "REPLACE_VD");
        trace(Log.INFO, "Car+: replacing existing Spotify certified entry (launchType="
                + lt + ") with media entry via " + kind);
        return CertifiedListInjector.replacedCopy(list, idx, replacement);
    }

    /**
     * Full-field structural copy, or verified legacy21 before async binding.
     * Never replace a native entry through a lossy short constructor; keep it if unknown.
     */
    @Nullable
    private Object buildMediaClone(Object existing, Class<?> infoClz, String kind) {
        String reason;
        try {
            KotlinCopyPlan plan=carModelPlan;
            if(plan!=null&&plan.type==infoClz){Object copy=plan.cloneMedia(existing,resolveInstalledVersionCode(BridgeConfig.SPOTIFY_PACKAGE));
                if(copy!=null){trace(Log.INFO,"REPLACE_DETAIL via="+kind+" mode=STRUCTURAL fields="+plan.components.length+" all components verified");return copy;}}
            CertifiedInfoCloner.Result r = CertifiedInfoCloner.cloneAsMedia(existing, infoClz,
                    resolveInstalledVersionCode(BridgeConfig.SPOTIFY_PACKAGE));
            if (r != null) {
                String detail = "REPLACE_DETAIL via=" + kind + " mode=FULL21"
                        + " origStatus=" + r.before[CertifiedInfoCloner.IDX_STATUS]
                        + " before={" + CertifiedInfoCloner.describe(r.before) + "}"
                        + " after={" + CertifiedInfoCloner.describe(r.after) + "}";
                trace(Log.INFO, "Car+: " + detail);
                if (replaceDetailNotes.incrementAndGet() <= BridgeConfig.NOTE_CAP_REPLACE_DETAIL) {
                    writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(), detail);
                }
                return r.clone;
            }
            reason = "shape mismatch (21-arg ctor/getters)";
        } catch (Throwable t) {
            reason = String.valueOf(t);
        }
        trace(Log.WARN,"REPLACE_DETAIL via="+kind+" mode=KEEP_NATIVE_UNKNOWN_SCHEMA reason="+reason);
        return null;
    }

    // ---------------------------------------------------------------------
    // B) Spotify — async resolve + atomic install
    // ---------------------------------------------------------------------
    private void startSpotifyResolveAsync(PackageLoadedParam param, ClassLoader cl) {
        if (!spotifyResolveStarted.compareAndSet(false, true)) {
            return;
        }
        final File apk = spotifyApkFile(param);
        if (apk == null) {
            trace(Log.WARN, "Spotify: APK path unavailable — hooks not installed (fail-closed)");
            return;
        }
        final ApplicationInfo ai = param.getApplicationInfo();
        final File cacheFile = ai != null ? ResolvedHookCache.cacheFileForDataDir(ai.dataDir) : null;
        trace(Log.INFO, "Spotify: resolve APK path=" + apk.getAbsolutePath()
                        + " bytes=" + apk.length());
        // 0.3.17: Fast synchronous path via APK-fingerprinted cache (<1-2ms) eliminates
        // cold-start race where Car+ calls onGetRoot ~200-500ms before background DEX scan finishes.
        long cacheT0 = System.currentTimeMillis();
        ResolvedSpotifyHooks cached = ResolvedHookCache.readSpotifyHooks(
                cacheFile, apk, BridgeConfig.MODULE_VERSION_CODE);
        if (cached != null) {
            if (installResolvedHooksAtomic(cl, cached)) {
                resolved.set(cached);
                trace(Log.INFO, "Spotify: resolved from cache in "
                        + (System.currentTimeMillis() - cacheT0) + "ms → " + cached);
                return;
            }
            ResolvedHookCache.invalidate(cacheFile);
            trace(Log.WARN, "Spotify: cached hooks failed signature verify — falling back to DEX scan");
        }
        Thread t = new Thread(() -> {
            try {
                long t0 = System.currentTimeMillis();
                ResolveStatus status = SpotifyStructureResolver.resolveApk(apk);
                long dt = System.currentTimeMillis() - t0;
                if (!status.isOk()) {
                    trace(Log.WARN, "Spotify: structural resolve " + status.kind
                                    + " in " + dt + "ms — " + status.detail
                                    + " — hooks NOT installed (Spotify unchanged)");
                    return;
                }
                ResolvedSpotifyHooks hooks = status.hooks;
                resolved.set(hooks);
                trace(Log.INFO, "Spotify: resolved in " + dt + "ms → " + hooks);
                if (installResolvedHooksAtomic(cl, hooks)) {
                    ResolvedHookCache.writeSpotifyHooks(
                            cacheFile, apk, BridgeConfig.MODULE_VERSION_CODE, hooks);
                }
            } catch (Throwable e) {
                trace(Log.ERROR, "Spotify: resolver thread failed — hooks NOT installed: " + e);
            }
        }, "spotify-car-bridge-resolver");
        t.setDaemon(true);
        t.start();
        trace(Log.INFO, "Spotify: structural resolve started in background (startup not blocked)");
    }

    /**
     * Look up every required Method first. Only if lookup succeeds for
     * configurator + trust (and onGetRoot when the resolve named one) do we
     * call {@code hook()}. On any later hook failure, unhook already-installed
     * handles so we never leave a partial set.
     */
    private boolean installResolvedHooksAtomic(ClassLoader cl, ResolvedSpotifyHooks targets) {
        if (spotifyHooksInstalled.get()) {
            return true;
        }
        Method cfgMethod;
        Method trustMethod;
        Method onGetRootMethod = null;
        try {
            Class<?> cfgClz = cl.loadClass(targets.configuratorClass);
            cfgMethod = cfgClz.getDeclaredMethod(targets.configuratorMethod, String.class);
            if (cfgMethod.getReturnType() != boolean.class
                    && cfgMethod.getReturnType() != Boolean.class) {
                throw new NoSuchMethodException("configurator return not boolean");
            }
            cfgMethod.setAccessible(true);

            Class<?> trustClz = cl.loadClass(targets.trustClass);
            trustMethod = trustClz.getDeclaredMethod(
                    targets.trustMethod, int.class, String.class);
            if (trustMethod.getReturnType() != boolean.class
                    && trustMethod.getReturnType() != Boolean.class) {
                throw new NoSuchMethodException("trust return not boolean");
            }
            trustMethod.setAccessible(true);

            if (targets.onGetRootMethod != null) {
                onGetRootMethod = findUniqueOnGetRoot(trustClz, targets.onGetRootMethod);
                if (onGetRootMethod == null) {
                    throw new NoSuchMethodException(
                            "onGetRoot '" + targets.onGetRootMethod
                                    + "' not uniquely bindable");
                }
                onGetRootMethod.setAccessible(true);
            }
        } catch (Throwable t) {
            trace(Log.WARN, "Spotify: method bind failed — hooks NOT installed: " + t);
            return false;
        }

        List<XposedInterface.HookHandle> handles = new ArrayList<>(3);
        try {
            handles.add(hook(cfgMethod).intercept(chain -> {
                Object orig = chain.proceed();
                try {
                    String pkg = (String) chain.getArg(0);
                    if (!BridgeConfig.CARPLUS_PACKAGE.equals(pkg)) {
                        return orig;
                    }
                    if (Boolean.TRUE.equals(orig)) {
                        markCarPlusContact();
                        trace(Log.INFO, "Spotify: configurator Car+ already true (no change)");
                        return orig;
                    }
                    markCarPlusContact();
                    trace(Log.INFO, "Spotify: configurator Car+ forced true (was false)");
                    return Boolean.TRUE;
                } catch (Throwable e) {
                    trace(Log.WARN, "Spotify: configurator logic skipped: " + e);
                }
                return orig;
            }));

            handles.add(hook(trustMethod).intercept(chain -> {
                Object orig = chain.proceed();
                try {
                    int uid = (int) chain.getArg(0);
                    String pkg = (String) chain.getArg(1);
                    if (!BridgeConfig.CARPLUS_PACKAGE.equals(pkg)) {
                        return orig;
                    }
                    if (Boolean.TRUE.equals(orig)) {
                        markCarPlusContact();
                        trace(Log.INFO, "Spotify: trust Car+ already true uid=" + uid
                                        + " (no change)");
                        return orig;
                    }
                    if (!uidOwnsPackage(uid, BridgeConfig.CARPLUS_PACKAGE)) {
                        trace(Log.WARN, "Spotify: trust skip — uid=" + uid
                                        + " does not own Car+");
                        return orig;
                    }
                    markCarPlusContact();
                    trace(Log.INFO, "Spotify: trusting verified Car+ MBS caller uid=" + uid
                                    + " (was false)");
                    return Boolean.TRUE;
                } catch (Throwable e) {
                    trace(Log.WARN, "Spotify: trust logic skipped: " + e);
                    return orig;
                }
            }));

            if (onGetRootMethod != null) {
                handles.add(hook(onGetRootMethod).intercept(chain -> {
                    Object result = chain.proceed();
                    try {
                        String pkg = (String) chain.getArg(0);
                        if (!BridgeConfig.CARPLUS_PACKAGE.equals(pkg)) {
                            return result;
                        }
                        if (result == null) {
                            trace(Log.WARN, "Spotify: onGetRoot null for Car+"
                                            + " — trust/configurator path");
                        } else {
                            String rootId = null;
                            try {
                                Method getRootId = result.getClass().getMethod("getRootId");
                                Object id = getRootId.invoke(result);
                                rootId = id != null ? String.valueOf(id) : null;
                            } catch (Throwable ignored) {
                            }
                            trace(Log.INFO, "Spotify: onGetRoot connected Car+"
                                            + " (BrowserRoot non-null"
                                            + (rootId != null
                                            ? " rootId=" + rootId : "")
                                            + ")");
                        }
                    } catch (Throwable e) {
                        trace(Log.WARN, "Spotify: onGetRoot diag error: " + e);
                    }
                    return result;
                }));
            }

            if (!spotifyHooksInstalled.compareAndSet(false, true)) {
                unhookAll(handles);
                return true;
            }
            trace(Log.INFO, "Spotify: hooked " + targets.configuratorClass + "."
                            + targets.configuratorMethod + " + "
                            + targets.trustClass + "." + targets.trustMethod
                            + (onGetRootMethod != null
                            ? " + " + targets.onGetRootMethod + "(diag)"
                            : " (no onGetRoot diag)")
                            + " — waiting for Car+ MBS events");
            writeBreadcrumb(BridgeConfig.SPOTIFY_PACKAGE, currentProcessName(),
                    "SPOTIFY_HOOKS_INSTALLED");
            startCarPlusContactWatchdog();
            return true;
        } catch (Throwable t) {
            unhookAll(handles);
            trace(Log.WARN, "Spotify: hook install aborted + rolled back"
                            + " — Spotify unchanged: " + t);
            return false;
        }
    }

    private static void unhookAll(List<XposedInterface.HookHandle> handles) {
        for (int i = handles.size() - 1; i >= 0; i--) {
            try {
                handles.get(i).unhook();
            } catch (Throwable ignored) {
                // best-effort rollback
            }
        }
        handles.clear();
    }

    @Nullable
    private Method findUniqueOnGetRoot(Class<?> handler, String name) {
        Method found = null;
        int matches = 0;
        for (Method m : handler.getDeclaredMethods()) {
            if (!name.equals(m.getName())) {
                continue;
            }
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length == 3
                    && pt[0] == String.class
                    && (pt[1] == int.class || pt[1] == Integer.TYPE)) {
                matches++;
                found = m;
            }
        }
        return matches == 1 ? found : null;
    }

    private boolean uidOwnsPackage(int uid, String expectedPkg) {
        try {
            Context ctx = currentApplication();
            if (ctx == null) {
                ctx = systemContext();
            }
            if (ctx == null) {
                return false;
            }
            String[] pkgs = ctx.getPackageManager().getPackagesForUid(uid);
            if (pkgs == null) {
                return false;
            }
            for (String p : pkgs) {
                if (expectedPkg.equals(p)) {
                    return true;
                }
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Prefer PackageLoadedParam ApplicationInfo; fall back to PM. */
    @Nullable
    private File spotifyApkFile(PackageLoadedParam param) {
        try {
            ApplicationInfo ai = param.getApplicationInfo();
            if (ai != null && ai.sourceDir != null) {
                File f = new File(ai.sourceDir);
                if (f.isFile()) {
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Context ctx = currentApplication();
            if (ctx == null) {
                ctx = systemContext();
            }
            if (ctx == null) {
                return null;
            }
            ApplicationInfo ai = ctx.getPackageManager()
                    .getApplicationInfo(BridgeConfig.SPOTIFY_PACKAGE, 0);
            if (ai == null || ai.sourceDir == null) {
                return null;
            }
            File f = new File(ai.sourceDir);
            return f.isFile() ? f : null;
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    private String resolveVersionName(String pkg) {
        try {
            Context ctx = systemContext();
            if (ctx == null) {
                ctx = currentApplication();
            }
            if (ctx == null) {
                return null;
            }
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
            return pi != null ? pi.versionName : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 0.3.7 port: installed versionCode as string (Car+ appVersion), or null. */
    @Nullable
    private String resolveInstalledVersionCode(String pkg) {
        try {
            Context ctx = currentApplication();
            if (ctx == null) {
                ctx = systemContext();
            }
            if (ctx == null) {
                return null;
            }
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
            return pi != null ? String.valueOf(pi.getLongVersionCode()) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    private static Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) {
                return null;
            }
            Object ctx = at.getMethod("getSystemContext").invoke(thread);
            return (Context) ctx;
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    private static Context currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            return (Context) app;
        } catch (Throwable t) {
            return null;
        }
    }


    // ---------------------------------------------------------------------
    // Car+ StateFlow inject (covers cache load / remote fetch, not only emit)
    // ---------------------------------------------------------------------
    /**
     * OCarAppAuthConfig.c is a MutableStateFlow&lt;List&lt;CertifiedAppInfo&gt;&gt;.
     * loadCache / fetchFromRemote call StateFlowImpl.setValue — if our collector
     * emit hook misses a race, this still injects Spotify into every certified
     * list written to that flow.
     */
    private boolean installStateFlowInjectHook(ClassLoader cl) {
        if (!stateFlowHookInstalled.compareAndSet(false, true)) {
            return true;
        }
        try {
            final Class<?> infoClz = cl.loadClass(BridgeConfig.CERTIFIED_APP_INFO);
            final Method getPkg = infoClz.getMethod("getAppPackageName");
            final Method getLaunchType = infoClz.getMethod("getLaunchType");
            final CertifiedListInjector.PackageReader reader =
                    e -> (String) getPkg.invoke(e);
            Class<?> flowClz = cl.loadClass(BridgeConfig.STATE_FLOW_IMPL);
            Method setValue = flowClz.getDeclaredMethod("setValue", Object.class);
            setValue.setAccessible(true);
            Method tryEmit = null;
            try {
                tryEmit = flowClz.getDeclaredMethod("tryEmit", Object.class);
                tryEmit.setAccessible(true);
            } catch (NoSuchMethodException ignored) {
            }

            hook(setValue).intercept(chain -> {
                Object arg = chain.getArg(0);
                Object patched = maybeInjectCertifiedList(arg, infoClz, reader, getLaunchType, "setValue");
                if (patched != null) {
                    return chain.proceed(new Object[]{patched});
                }
                return chain.proceed();
            });
            if (tryEmit != null) {
                Method tryEmitFinal = tryEmit;
                hook(tryEmitFinal).intercept(chain -> {
                    Object arg = chain.getArg(0);
                    Object patched = maybeInjectCertifiedList(arg, infoClz, reader, getLaunchType, "tryEmit");
                    if (patched != null) {
                        return chain.proceed(new Object[]{patched});
                    }
                    return chain.proceed();
                });
            }
            trace(Log.INFO, "Car+: hooked StateFlowImpl.setValue/tryEmit"
                    + " for CertifiedAppInfo lists (cache+remote path)");
            return true;
        } catch (Throwable t) {
            stateFlowHookInstalled.set(false);
            trace(Log.WARN, "Car+: StateFlow inject hook unavailable: " + t);
            return false;
        }
    }

    /**
     * @return patched list to pass to proceed, or null to leave args unchanged.
     */
    @Nullable
    private Object maybeInjectCertifiedList(
            Object arg,
            Class<?> infoClz,
            CertifiedListInjector.PackageReader reader,
            Method getLaunchType,
            String via) {
        if (Boolean.TRUE.equals(injectingStateFlow.get())) {
            return null;
        }
        if (!CertifiedListInjector.looksLikeCertifiedList(arg, infoClz)) {
            if (arg instanceof List) {
                noteCall("FLOW", flowOtherNotes, BridgeConfig.NOTE_CAP_FLOW_OTHER,
                        arg, "SKIP_NOT_CERTIFIED");
            }
            return null;
        }
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) arg;
        try {
            injectingStateFlow.set(true);
            List<Object> patched = patchCertifiedList(list, infoClz, reader, getLaunchType,
                    "FLOW", flowCertNotes, BridgeConfig.NOTE_CAP_FLOW_CERT);
            if (patched == null) {
                return null;
            }
            trace(Log.INFO, "Car+: StateFlow." + via + " patch Spotify "
                    + list.size() + " -> " + patched.size());
            writeBreadcrumb(BridgeConfig.CARPLUS_PACKAGE, currentProcessName(),
                    (patched.size() > list.size() ? "STATEFLOW_INJECT_" : "STATEFLOW_REPLACE_")
                            + via);
            return patched;
        } catch (Throwable t) {
            trace(Log.WARN, "Car+: StateFlow patch skipped: " + t);
            return null;
        } finally {
            injectingStateFlow.set(false);
        }
    }

    /** 0.3.7 port: first Car+ MBS contact -> one MBS_CONTACT breadcrumb. */
    private void markCarPlusContact() {
        if (carPlusMbsContacted.compareAndSet(false, true)) {
            writeBreadcrumb(BridgeConfig.SPOTIFY_PACKAGE, currentProcessName(), "MBS_CONTACT");
        }
    }

    /**
     * Spotify logcat works; Car+ often does not (OPPO LOG_FLOWCTRL). If Car+
     * never hits configurator/trust after hooks install, scream on the Spotify
     * side with the exact next step: force-stop com.oplus.ocar.
     */
    private void startCarPlusContactWatchdog() {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(45_000L);
            } catch (InterruptedException e) {
                return;
            }
            if (carPlusMbsContacted.get()) {
                trace(Log.INFO, "Spotify: watchdog — Car+ MBS contact observed OK");
                return;
            }
            String msg = "Spotify: watchdog — Car+ NEVER contacted MBS in 45s. "
                    + "Inject likely missing in com.oplus.ocar process. "
                    + "Do: adb shell am force-stop com.oplus.ocar "
                    + "&& reconnect car && reopen Spotify. "
                    + "Also check breadcrumb "
                    + BridgeConfig.BREADCRUMB_REL
                    + " (OPPO may drop ocar logcat).";
            // Prefer Log.e so it survives noisy filters.
            try {
                android.util.Log.e(BridgeConfig.TAG, msg);
            } catch (Throwable ignored) {
            }
            trace(Log.ERROR, msg);
            writeBreadcrumb(BridgeConfig.SPOTIFY_PACKAGE, currentProcessName(),
                    "WATCHDOG_NO_CARPLUS_MBS");
        }, "spotify-car-bridge-watchdog");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Survive OPPO per-process logcat quota drops for com.oplus.ocar.
     * 0.3.4: the line is formatted on the caller thread (timestamp = event time),
     * file I/O runs on one daemon thread; loaded.txt rotates at ~256 KB;
     * the Spotify process is capped at NOTE_CAP_SPOTIFY_PROCESS lines.
     */
    private void writeBreadcrumb(String pkg, String process, String event) {
        try {
            if (BridgeConfig.SPOTIFY_PACKAGE.equals(pkg)) {
                boolean lyricEvent = event != null && event.startsWith("LYRICS_");
                AtomicInteger lane = lyricEvent ? spotifyLyricsNotes : spotifyProcessNotes;
                int cap = lyricEvent ? 192 : BridgeConfig.NOTE_CAP_SPOTIFY_PROCESS;
                if (lane.incrementAndGet() > cap) return;
            }
            final String line = System.currentTimeMillis()
                    + " module=" + BridgeConfig.MODULE_VERSION
                    + " pkg=" + pkg
                    + " process=" + process
                    + " event=" + event
                    + "\n";
            BREADCRUMB_IO.execute(() -> writeBreadcrumbNow(line, event));
        } catch (Throwable t) {
            try {
                android.util.Log.w(BridgeConfig.TAG,
                        "breadcrumb dropped: " + t.getClass().getSimpleName());
            } catch (Throwable ignored) {
            }
        }
    }

    private static volatile java.io.File cachedBreadcrumbDir;
    private static final List<String> pendingBreadcrumbs = new ArrayList<>();
    private static final int MAX_PENDING_BREADCRUMBS = 32;

    private static void writeBreadcrumbNow(String line, String event) {
        try {
            java.io.File dir = cachedBreadcrumbDir;
            if (dir == null) {
                Context ctx = currentApplication();
                if (ctx == null) {
                    // 0.3.17: Never call getExternalFilesDir on systemContext or write to /sdcard/Download
                    // during early process init (avoids ContextImpl stacktraces & MediaProvider EACCES).
                    if (pendingBreadcrumbs.size() < MAX_PENDING_BREADCRUMBS) {
                        pendingBreadcrumbs.add(line);
                    }
                    return;
                }
                java.io.File base = null;
                try {
                    base = ctx.getExternalFilesDir(null);
                } catch (Throwable ignored) {
                }
                if (base == null) {
                    try {
                        base = ctx.getFilesDir();
                    } catch (Throwable ignored) {
                    }
                }
                if (base == null) {
                    return;
                }
                dir = new java.io.File(base, "SpotifyCarBridge");
                cachedBreadcrumbDir = dir;
            }
            if (!pendingBreadcrumbs.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (String p : pendingBreadcrumbs) {
                    sb.append(p);
                }
                pendingBreadcrumbs.clear();
                sb.append(line);
                java.io.File f = BreadcrumbFile.append(dir, sb.toString(), BridgeConfig.BREADCRUMB_MAX_BYTES);
                android.util.Log.i(BridgeConfig.TAG,
                        "breadcrumb written " + f.getAbsolutePath() + " event=" + event);
            } else {
                java.io.File f = BreadcrumbFile.append(dir, line, BridgeConfig.BREADCRUMB_MAX_BYTES);
                android.util.Log.i(BridgeConfig.TAG,
                        "breadcrumb written " + f.getAbsolutePath() + " event=" + event);
            }
        } catch (Throwable t) {
            try {
                android.util.Log.w(BridgeConfig.TAG,
                        "breadcrumb failed: " + t.getClass().getSimpleName());
            } catch (Throwable ignored) {
            }
        }
    }

    @Nullable
    private static String currentProcessName() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object name = at.getMethod("currentProcessName").invoke(null);
            return name != null ? String.valueOf(name) : "?";
        } catch (Throwable t) {
            return "?";
        }
    }

    // ---------------------------------------------------------------------
    // Dual-write trace: android logcat + Xposed framework log
    // ---------------------------------------------------------------------
    /**
     * Guaranteed visibility path for field diagnosis. {@link #log} alone goes
     * to the Xposed log (manager / framework), which often never shows up in
     * {@code adb logcat -d}. Always write both.
     */
    private void trace(int priority, String msg) {
        try {
            android.util.Log.println(priority, BridgeConfig.TAG, msg);
        } catch (Throwable ignored) {
            // never throw from logging
        }
        try {
            log(priority, BridgeConfig.TAG, msg);
        } catch (Throwable ignored) {
            // framework may be unavailable very early; logcat already has it
        }
    }

    private void trace(int priority, String msg, Throwable t) {
        try {
            android.util.Log.println(
                    priority,
                    BridgeConfig.TAG,
                    msg + '\n' + android.util.Log.getStackTraceString(t));
        } catch (Throwable ignored) {
        }
        try {
            log(priority, BridgeConfig.TAG, msg, t);
        } catch (Throwable ignored) {
        }
    }
}
