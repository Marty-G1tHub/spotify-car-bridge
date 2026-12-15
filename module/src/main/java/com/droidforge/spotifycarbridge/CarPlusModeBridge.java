package com.droidforge.spotifycarbridge;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.io.File;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;

/** Car+-local conversion only; no hooks or changes in Spotify's session implementation. */
final class CarPlusModeBridge {
    static final String OWNER="com.oplus.ocar.media.core.UCarMediaBrowserController";
    static final String MODE="com.oplus.ocar.media.data.MediaPlayMode";
    static final String KEY="ucar.media.metadata.PLAY_MODE";
    final Class<?> owner, metadata, state, callback;
    final Method update, cycle, select, capabilities, changed, playbackChanged, repeatChanged, shuffleChanged, ready;
    final Method ownerGetPackage, controllerGetPackage, controllerGetPlaybackState, controllerGetRepeatMode,
            controllerGetShuffleMode, controllerGetMetadata, controllerGetTransportControls,
            stateGetActions, metadataGetBundle;
    final Constructor<?> metadataCtor;
    final Field controllerField, callbackOwner;
    private final Consumer<String> log;
    private int notes;
    private boolean metadataShapeLogged;
    private String lastModeCapSignature;
    private final WeakIdentityRegistry<String> lastRefreshByController = new WeakIdentityRegistry<>();
    private final Handler main=new Handler(Looper.getMainLooper());

    CarPlusModeBridge(ClassLoader cl,File apk,Consumer<String> log) throws Exception {
        this(cl, apk, null, log);
    }

    CarPlusModeBridge(ClassLoader cl,File apk,File cacheFile,Consumer<String> log) throws Exception {
        this.log=log;
        owner=cl.loadClass(OWNER); metadata=cl.loadClass("android.support.v4.media.MediaMetadataCompat");
        state=cl.loadClass("android.support.v4.media.session.PlaybackStateCompat");
        Class<?> controller=cl.loadClass("android.support.v4.media.session.MediaControllerCompat");
        Class<?> mode=cl.loadClass(MODE);
        callback=cl.loadClass(OWNER+"$MediaControllerCallback");
        Class<?> base=cl.loadClass("android.support.v4.media.session.MediaControllerCompat$Callback");
        controllerField=uniqueField(owner,controller); callbackOwner=uniqueField(callback,owner);
        update=uniqueMethod(owner,true,void.class,owner,metadata);
        select=uniqueMethod(owner,false,void.class,mode);
        capabilities=uniqueMethod(owner,false,void.class,state,metadata);
        String cycleName = resolveCycleName(owner, apk, cacheFile);
        cycle=owner.getDeclaredMethod(cycleName);
        if(cycle.getReturnType()!=void.class || Modifier.isStatic(cycle.getModifiers()))
            throw new IllegalStateException("cycle signature mismatch");
        changed=callback.getDeclaredMethod("onMetadataChanged",metadata);
        playbackChanged=callback.getDeclaredMethod("onPlaybackStateChanged",state);
        repeatChanged=base.getDeclaredMethod("onRepeatModeChanged",int.class);
        shuffleChanged=base.getDeclaredMethod("onShuffleModeChanged",int.class);
        ready=base.getDeclaredMethod("onSessionReady");
        ownerGetPackage=owner.getMethod("getPackageName");
        controllerGetPackage=controller.getMethod("getPackageName");
        controllerGetPlaybackState=controller.getMethod("getPlaybackState");
        controllerGetRepeatMode=controller.getMethod("getRepeatMode");
        controllerGetShuffleMode=controller.getMethod("getShuffleMode");
        controllerGetMetadata=controller.getMethod("getMetadata");
        controllerGetTransportControls=controller.getMethod("getTransportControls");
        stateGetActions=state.getMethod("getActions");
        metadataGetBundle=metadata.getMethod("getBundle");
        metadataCtor=metadata.getDeclaredConstructor(Bundle.class);
        metadataCtor.setAccessible(true);
        for(Method m:new Method[]{update,cycle,select,changed,playbackChanged,repeatChanged,shuffleChanged,ready,
                ownerGetPackage,controllerGetPackage,controllerGetPlaybackState,controllerGetRepeatMode,
                controllerGetShuffleMode,controllerGetMetadata,controllerGetTransportControls,
                stateGetActions,metadataGetBundle}) m.setAccessible(true);
    }

    private static String resolveCycleName(Class<?> owner, File apk, File cacheFile) throws Exception {
        String cached = ResolvedHookCache.readCarCycleMethod(cacheFile, apk, BridgeConfig.MODULE_VERSION_CODE);
        if (cached != null) {
            try {
                Method m = owner.getDeclaredMethod(cached);
                if (m.getReturnType() == void.class && !Modifier.isStatic(m.getModifiers())) {
                    return cached;
                }
            } catch (Throwable ignored) {
                // Fall through to full DEX scan.
            }
        }
        List<String> names=cycleNames(apk);
        if(names.size()!=1) throw new IllegalStateException("cycle dex matches="+names.size());
        String found = names.get(0);
        ResolvedHookCache.writeCarCycleMethod(cacheFile, apk, BridgeConfig.MODULE_VERSION_CODE, found);
        return found;
    }
    private void note(String s) { if(notes++<60) log.accept(s); }
    static Field uniqueField(Class<?> c,Class<?> type) throws Exception {
        Field out=null;
        for(Field f:c.getDeclaredFields()) if(!Modifier.isStatic(f.getModifiers()) && f.getType()==type) {
            if(out!=null) throw new IllegalStateException("ambiguous field "+type.getName()); out=f;
        }
        if(out==null) throw new NoSuchFieldException(type.getName()); out.setAccessible(true); return out;
    }
    static Method uniqueMethod(Class<?> c,boolean stat,Class<?> ret,Class<?>... args) throws Exception {
        Method out=null;
        for(Method m:c.getDeclaredMethods()) if(m.getReturnType()==ret && Modifier.isStatic(m.getModifiers())==stat
                && java.util.Arrays.equals(m.getParameterTypes(),args)) {
            if(out!=null) throw new IllegalStateException("ambiguous method "+c.getName()); out=m;
        }
        if(out==null) throw new NoSuchMethodException(c.getName()); out.setAccessible(true); return out;
    }
    static List<String> cycleNames(File apk) throws Exception {
        List<String> names=new ArrayList<>();
        try(ZipFile zip=new ZipFile(apk)) {
            java.util.Enumeration<? extends ZipEntry> all=zip.entries(); int count=0; long total=0;
            while(all.hasMoreElements()) {
                ZipEntry e=all.nextElement();
                if(!e.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex")) continue;
                if(++count>80 || e.getSize()<0 || e.getSize()>64L*1024*1024 || (total+=e.getSize())>512L*1024*1024)
                    throw new IllegalStateException("dex limits");
                try(InputStream in=zip.getInputStream(e); ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                    byte[] b=new byte[32768]; int n; long read=0;
                    while((n=in.read(b))!=-1) { if((read+=n)>64L*1024*1024) throw new IllegalStateException("dex limit"); bytes.write(b,0,n); }
                    names.addAll(CarPlusFeatureDex.scan(bytes.toByteArray()));
                }
            }
        }
        return names;
    }
    private String pkg(Object c) throws Exception { return (String)controllerGetPackage.invoke(c); }
    private String ownerPkg(Object o) throws Exception { return (String)ownerGetPackage.invoke(o); }
    private String capabilitySignature(Object c) throws Exception {
        Object s=controllerGetPlaybackState.invoke(c);
        long actions=s==null?0:((Number)stateGetActions.invoke(s)).longValue();
        int repeat=((Number)controllerGetRepeatMode.invoke(c)).intValue();
        int shuffle=((Number)controllerGetShuffleMode.invoke(c)).intValue();
        return actions+":"+repeat+":"+shuffle;
    }
    private int mode(Object c) throws Exception {
        Object s=controllerGetPlaybackState.invoke(c);
        long actions=s==null?0:((Number)stateGetActions.invoke(s)).longValue();
        int repeat=((Number)controllerGetRepeatMode.invoke(c)).intValue();
        int shuffle=((Number)controllerGetShuffleMode.invoke(c)).intValue();
        String pkg=pkg(c);
        int mode=PlayModePolicy.mode(pkg,actions,repeat,shuffle);
        if("com.spotify.music".equals(pkg)) {
            String sig = actions+":"+repeat+":"+shuffle+":"+mode;
            if (!sig.equals(lastModeCapSignature)) {
                lastModeCapSignature = sig;
                note("MODE_CAP actions="+actions+" repeat="+repeat+" shuffle="+shuffle+" mapped="+mode);
            }
        }
        return mode;
    }
    Object decorate(Object o,Object raw) {
        try {
            if(o==null || raw==null) return raw;
            Object c=controllerField.get(o); if(c==null || !"com.spotify.music".equals(pkg(c))) return raw;
            // An owner/session mismatch must never alter another application's UI.
            if(!"com.spotify.music".equals(ownerPkg(o))) return raw;
            Bundle source=(Bundle)metadataGetBundle.invoke(raw);
            if(!metadataShapeLogged) {
                metadataShapeLogged=true;
                note("METADATA_CAP lyricsWhole="+source.containsKey("ucar.media.metadata.LYRICS_WHOLE")
                        +" lyricsLine="+source.containsKey("ucar.media.metadata.LYRICS_LINE")
                        +" lyric="+source.containsKey("android.media.metadata.LYRIC")
                        +" lyrics="+source.containsKey("android.media.metadata.LYRICS"));
            }
            int m=mode(c); if(m<0) return raw;
            Bundle bundle=new Bundle(source);
            bundle.putLong(KEY,m);
            return metadataCtor.newInstance(bundle);
        } catch(Throwable t) { note("MODE_SKIP decorate "+t.getClass().getSimpleName()); return raw; }
    }
    void reconcile(Object o,Object raw) {
        try {
            if(o!=null && "com.spotify.music".equals(ownerPkg(o)))
                capabilities.invoke(o,null,raw);
        } catch(Throwable t) { note("MODE_SKIP reconcile "+t.getClass().getSimpleName()); }
    }
    boolean command(Object o,Integer requested) {
        Object controls=null;
        try {
            if(!"com.spotify.music".equals(ownerPkg(o))) return false;
            Object c=controllerField.get(o); if(c==null) return false;
            int current=mode(c); if(current<0) return false;
            int wanted=requested==null?PlayModePolicy.next(current):requested;
            if(wanted<0 || wanted>2) return false;
            controls=controllerGetTransportControls.invoke(c); if(controls==null) return false;
            Method repeat=controls.getClass().getMethod("setRepeatMode",int.class);
            Method shuffle=controls.getClass().getMethod("setShuffleMode",int.class);
            repeat.setAccessible(true); shuffle.setAccessible(true);
            // No optimistic state assignment: session callbacks are the source of truth.
            repeat.invoke(controls,PlayModePolicy.repeatFor(wanted));
            shuffle.invoke(controls,PlayModePolicy.shuffleFor(wanted));
            note("MODE_SEND target="+wanted+" awaiting session confirmation");
            return true;
        } catch(Throwable t) {
            note("MODE_SEND_FAIL "+t.getClass().getSimpleName());
            return controls!=null; // Never issue a second private custom action after partial send.
        }
    }
    Integer enumMode(Object value) {
        if(!(value instanceof Enum)) return null;
        String n=((Enum<?>)value).name();
        if(n.equals("PLAY_MODE_RANDOM")) return 0;
        if(n.equals("PLAY_MODE_SINGLE")) return 1;
        if(n.equals("PLAY_MODE_LIST")) return 2;
        return null;
    }
    private String mediaKey(Object raw) {
        try {
            Bundle b = (Bundle) metadataGetBundle.invoke(raw);
            if (b == null) return "";
            String id = b.getString("android.media.metadata.MEDIA_ID");
            if (id != null && !id.isEmpty()) return id;
            String title = b.getString("android.media.metadata.TITLE");
            String artist = b.getString("android.media.metadata.ARTIST");
            return (title == null ? "" : title) + "\0" + (artist == null ? "" : artist);
        } catch (Throwable ignored) {
            return "";
        }
    }
    void refresh(Object cb) {
        refresh(cb, false);
    }
    void refresh(Object cb, boolean onlyIfCapabilityChanged) {
        if(cb==null || cb.getClass()!=callback) return;
        main.post(()->{
            try {
                Object o=callbackOwner.get(cb),c=controllerField.get(o);
                if(c!=null && "com.spotify.music".equals(pkg(c))) {
                    // Per controller and media id. A restart or a new track still refreshes.
                    // Unchanged playback-state callbacks do not rebuild the same metadata.
                    Object raw=controllerGetMetadata.invoke(c);
                    if(raw==null) return;
                    String sig = capabilitySignature(c) + "|" + mediaKey(raw);
                    if (onlyIfCapabilityChanged && sig.equals(lastRefreshByController.get(c))) {
                        return;
                    }
                    lastRefreshByController.put(c, sig);
                    changed.invoke(cb,raw);
                }
            } catch(Throwable t) { note("MODE_SKIP refresh "+t.getClass().getSimpleName()); }
        });
    }
}
