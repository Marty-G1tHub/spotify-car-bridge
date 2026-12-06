package com.droidforge.spotifycarbridge;

import java.util.LinkedHashMap;
import java.util.List;

/** Pure public-service eligibility policy. No service implementation names or persistent cache. */
final class ServiceRoutePolicy {
    static final String PACKAGE = "com.spotify.music";
    static final String ACTION = "android.media.browse.MediaBrowserService";
    static final int LIMIT = 64;
    static final class Candidate {
        final String pkg, name;
        final int uid;
        final boolean enabled, appEnabled, exported, permission;
        Candidate(String pkg, String name, int uid, boolean enabled, boolean appEnabled,
                  boolean exported, boolean permission) {
            this.pkg=pkg; this.name=name; this.uid=uid; this.enabled=enabled;
            this.appEnabled=appEnabled; this.exported=exported; this.permission=permission;
        }
        String componentName() { return name.startsWith(".") ? pkg+name : name; }
    }
    static final class Decision {
        final Candidate selected;
        final String reason;
        Decision(Candidate selected, String reason) { this.selected=selected; this.reason=reason; }
    }
    static boolean enabled(boolean manifest, int override) {
        return override==0 ? manifest : override==1;
    }
    static boolean eligibleCall(String pkg, boolean mbs, boolean resolve, String configuredClass,
                                String configuredAction, String resultPackage, String resultAction) {
        return PACKAGE.equals(pkg) && mbs && resolve && configuredClass==null
                && (configuredAction==null || ACTION.equals(configuredAction))
                && (resultPackage==null || PACKAGE.equals(resultPackage))
                && (resultAction==null || ACTION.equals(resultAction));
    }
    static Decision select(List<Candidate> candidates, int expectedUid) {
        if(candidates==null || candidates.size()>LIMIT || expectedUid<0)
            return new Decision(null,"invalid_query");
        LinkedHashMap<String,Candidate> valid=new LinkedHashMap<>();
        for(Candidate c:candidates) {
            if(c==null) return new Decision(null,"invalid_query");
            if(!PACKAGE.equals(c.pkg) || c.uid!=expectedUid || !c.enabled || !c.appEnabled
                    || !c.exported || !c.permission || c.name==null || c.name.isEmpty()
                    || c.name.length()>512 || c.name.indexOf('/')>=0
                    || !c.name.equals(c.name.trim())) continue;
            valid.put(c.componentName(),c);
        }
        if(valid.size()!=1) return new Decision(null,valid.isEmpty()?"no_candidate":"ambiguous");
        return new Decision(valid.values().iterator().next(),"unique");
    }
}
