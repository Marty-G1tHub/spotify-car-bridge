package com.droidforge.spotifycarbridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One exact Car+ return boundary; never hooks PackageManager or changes component settings. */
final class CarPlusServiceRoute {
    private final ConcurrentHashMap<String,AtomicInteger> notes=new ConcurrentHashMap<>();
    private final Consumer<String> log;
    CarPlusServiceRoute(Consumer<String> log) { this.log=SafeLog.wrap(log); }
    private void note(String reason) {
        if(notes.computeIfAbsent(reason,k->new AtomicInteger()).getAndIncrement()<4)
            log.accept("SERVICE_ROUTE_"+reason);
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    void install(ClassLoader cl, HookGroup036.Installer installer, Supplier<Context> context)
            throws Exception {
        Class<?> owner=cl.loadClass(BridgeConfig.OCAR_APPS);
        Class<?> launch=cl.loadClass("com.oplus.ocar.appmanager.LaunchType");
        Class<?> params=cl.loadClass("com.oplus.ocar.carcontrol.LaunchParams");
        Class<?> category=cl.loadClass("com.oplus.ocar.appmanager.AppPrimaryCategory");
        Object mbs=Enum.valueOf((Class)launch,"MEDIA_BROWSER_SERVICE");
        Method target=CarPlusMethodShapes.method(owner,true,Intent.class,
                String.class,String.class,launch,params,category,boolean.class);
        Method className=params.getMethod("getClassName");
        Method actionName=params.getMethod("getActionName");
        if(className.getReturnType()!=String.class || actionName.getReturnType()!=String.class)
            throw new NoSuchMethodException("launch params contract");
        HookGroup036 group=new HookGroup036(installer);
        try {
            group.add(target,chain->{
                Object original=chain.proceed(); // Original exceptions and non-target behavior preserved.
                if(!ServiceRoutePolicy.PACKAGE.equals(chain.getArg(1)) || chain.getArg(2)!=mbs
                        || !Boolean.TRUE.equals(chain.getArg(5))) return original;
                try {
                    if(original!=null && !(original instanceof Intent)) return original;
                    Object bean=chain.getArg(3);
                    String configuredClass=bean==null?null:(String)className.invoke(bean);
                    String configuredAction=bean==null?null:(String)actionName.invoke(bean);
                    Intent before=(Intent)original;
                    ComponentName old=before==null?null:before.getComponent();
                    if(old!=null && !ServiceRoutePolicy.PACKAGE.equals(old.getPackageName())) return original;
                    if(!ServiceRoutePolicy.eligibleCall((String)chain.getArg(1),true,true,
                            configuredClass,configuredAction,before==null?null:before.getPackage(),
                            before==null?null:before.getAction())) return original;
                    Context ctx=context.get();
                    if(ctx==null) { note("NO_CONTEXT"); return original; }
                    return resolve(ctx,before);
                } catch(Throwable t) { note("QUERY_FAILED"); return original; }
            });
            group.commit();
            note("HOOK_OK");
        } catch(Throwable t) {
            group.rollback();
            if(t instanceof Exception) throw (Exception)t;
            throw new IllegalStateException("service hook installation failed",t);
        }
    }
    private Intent resolve(Context ctx,Intent original) throws Exception {
        PackageManager pm=ctx.getPackageManager();
        ApplicationInfo app=pm.getApplicationInfo(ServiceRoutePolicy.PACKAGE,0);
        if(app==null || !ServiceRoutePolicy.PACKAGE.equals(app.packageName)) {
            note("INVALID_APP"); return original;
        }
        // Current user's enabled query on EVERY invocation: no stale version/component cache.
        List<ResolveInfo> found=pm.queryIntentServices(new Intent(ServiceRoutePolicy.ACTION)
                .setPackage(ServiceRoutePolicy.PACKAGE),0);
        if(found==null || found.size()>ServiceRoutePolicy.LIMIT) {
            note("INVALID_QUERY"); return original;
        }
        List<ServiceRoutePolicy.Candidate> candidates=new ArrayList<>();
        for(ResolveInfo info:found) {
            ServiceInfo s=info==null?null:info.serviceInfo;
            if(s==null || s.applicationInfo==null) { note("INVALID_QUERY"); return original; }
            if(!ServiceRoutePolicy.PACKAGE.equals(s.packageName)
                    || !ServiceRoutePolicy.PACKAGE.equals(s.applicationInfo.packageName)) {
                note("INVALID_QUERY"); return original;
            }
            if(s.name==null || s.name.isEmpty()) { note("INVALID_QUERY"); return original; }
            ComponentName component=new ComponentName(s.packageName,
                    s.name.startsWith(".")?s.packageName+s.name:s.name);
            boolean enabled=ServiceRoutePolicy.enabled(s.enabled,pm.getComponentEnabledSetting(component));
            boolean appEnabled=ServiceRoutePolicy.enabled(s.applicationInfo.enabled,
                    pm.getApplicationEnabledSetting(s.packageName));
            boolean permission=s.permission==null || s.permission.isEmpty()
                    || ctx.checkSelfPermission(s.permission)==PackageManager.PERMISSION_GRANTED;
            candidates.add(new ServiceRoutePolicy.Candidate(s.packageName,s.name,s.applicationInfo.uid,
                    enabled,appEnabled,s.exported,permission));
        }
        ServiceRoutePolicy.Decision decision=ServiceRoutePolicy.select(candidates,app.uid);
        if(decision.selected==null) { note(decision.reason.toUpperCase(java.util.Locale.ROOT)); return original; }
        ServiceRoutePolicy.Candidate selected=decision.selected;
        ComponentName component=new ComponentName(selected.pkg,selected.componentName());
        if(original!=null && component.equals(original.getComponent())) {
            note("CURRENT_VALID"); return original;
        }
        // Clone rather than mutate Car+'s original/cached object. No bind/start/enable side effects.
        Intent replacement=original==null
                ? new Intent(ServiceRoutePolicy.ACTION).setPackage(ServiceRoutePolicy.PACKAGE)
                : new Intent(original);
        replacement.setComponent(component);
        note("SELECTED");
        return replacement;
    }
}
