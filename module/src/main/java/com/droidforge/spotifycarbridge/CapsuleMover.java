package com.droidforge.spotifycarbridge;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Method;
import java.util.function.Consumer;

/** Only the media activity's own mini-player. Never touches launcher Dock or windows. */
final class CapsuleMover implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    static final String PANEL = "com.oplus.ocar.media.ui.common.view.MediaControlPanel";
    private static final WeakIdentityRegistry<WeakReference<CapsuleMover>> attached=new WeakIdentityRegistry<>();
    private final Rect visible=new Rect();
    private final int[] location=new int[2];
    private final View panel;
    private final Activity activity;
    private final Field launchField;
    private final Method packageGetter;
    private final Consumer<String> log;
    private FrameLayout card;
    private FrameLayout.LayoutParams original;
    private boolean applied, stopped;
    private int notes;

    static synchronized void attach(View panel, Consumer<String> log) {
        log=SafeLog.wrap(log);
        WeakReference<CapsuleMover> prior=attached.get(panel);
        CapsuleMover existing=prior==null?null:prior.get();
        if(existing!=null&&!existing.stopped)return;
        CapsuleMover mover=null;
        try {
            Activity activity = activity(panel);
            if(activity==null || !activity.getClass().getName().equals(
                    "com.oplus.ocar.media.ui.carlink.MediaMainImprovedActivity"))
                throw new IllegalStateException("not media activity");
            Class<?> launch=panel.getClass().getClassLoader().loadClass(
                    "com.oplus.ocar.media.ui.carlink.MediaMainImprovedActivity$MediaUiLaunchParams");
            Field field=CarPlusModeBridge.uniqueField(activity.getClass(),launch);
            Method getter=launch.getMethod("getPackageName");
            mover=new CapsuleMover(panel,activity,field,getter,log);
            panel.getViewTreeObserver().addOnPreDrawListener(mover);
            panel.addOnAttachStateChangeListener(mover);
            attached.put(panel,new WeakReference<>(mover));
            log.accept("CAPSULE_ARMED MediaControlPanel launch-params=unique; Dock untouched");
        } catch(Throwable t) { if(mover!=null)mover.onViewDetachedFromWindow(panel); log.accept("CAPSULE_SKIP " + t.getClass().getSimpleName()+":"+t.getMessage()); }
    }
    private CapsuleMover(View panel, Activity activity, Field launchField, Method getter, Consumer<String> log) {
        this.panel=panel; this.activity=activity; this.launchField=launchField;
        this.packageGetter=getter; this.log=log;
    }
    private static Activity activity(View panel) {
        Context c=panel.getContext();
        for(int i=0;i<12 && c instanceof ContextWrapper && !(c instanceof Activity);i++) {
            Context next=((ContextWrapper)c).getBaseContext(); if(next==c) break; c=next;
        }
        return c instanceof Activity?(Activity)c:null;
    }
    private void note(String s) { if(notes<12) { notes++; log.accept(s); } }
    private static String id(View v) {
        try { return v.getResources().getResourceEntryName(v.getId()); }
        catch(Throwable t) { return ""; }
    }
    static boolean target(String pkg) { return "com.spotify.music".equals(pkg); }
    @Override public boolean onPreDraw() {
        if(stopped) return true;
        try {
            Object launch=launchField.get(activity);
            String pkg=launch==null?null:(String)packageGetter.invoke(launch);
            if(!target(pkg)) { restore(); return true; }
            if(!id(panel).equals("media_control_panel")) { restore(); return true; }
            if(!(panel.getParent() instanceof FrameLayout)) { restore(); return true; }
            FrameLayout host=(FrameLayout)panel.getParent();
            if(!id(host).equals("media_control_panel_parent") || host.getChildCount()!=1
                    || !(host.getParent() instanceof FrameLayout)
                    || !id((View)host.getParent()).equals("media_ui")
                    || !(host.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
                restore(); note("CAPSULE_SKIP parent structure mismatch"); return true;
            }
            if(card!=null && card!=host) { restore(); original=null; }
            card=host;
            FrameLayout parent=(FrameLayout)card.getParent();
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)card.getLayoutParams();
            if(original==null) {
                int horizontal=Gravity.getAbsoluteGravity(lp.gravity,panel.getLayoutDirection())&Gravity.HORIZONTAL_GRAVITY_MASK;
                if((lp.gravity&Gravity.VERTICAL_GRAVITY_MASK)!=Gravity.BOTTOM
                        || (horizontal!=Gravity.RIGHT && horizontal!=Gravity.LEFT)
                        || lp.width!=ViewGroup.LayoutParams.WRAP_CONTENT) {
                    note("CAPSULE_SKIP not bottom wrap-content edge card"); return true;
                }
                original=new FrameLayout.LayoutParams(lp);
            }
            parent.getLocationOnScreen(location);
            if(!parent.getGlobalVisibleRect(visible) || parent.getWidth()<=0 || card.getWidth()<=0) return true;
            int edge=Math.max(original.leftMargin,original.rightMargin);
            edge=Math.max(edge,Math.max(original.getMarginStart(),original.getMarginEnd()));
            int left=CapsulePlacement.leftMargin(parent.getWidth(),parent.getPaddingLeft(),
                    parent.getPaddingRight(),visible.left-location[0],visible.right-location[0],card.getWidth(),edge);
            if(left<0) { restore(); note("CAPSULE_SKIP insufficient visible content width"); return true; }
            int start=panel.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?edge:left;
            int end=panel.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?left:edge;
            if(lp.gravity!=(Gravity.LEFT|Gravity.BOTTOM) || lp.leftMargin!=left
                    || lp.getMarginStart()!=start || lp.getMarginEnd()!=end) {
                FrameLayout.LayoutParams moved=new FrameLayout.LayoutParams(lp);
                moved.gravity=Gravity.LEFT|Gravity.BOTTOM;
                moved.leftMargin=left; moved.rightMargin=edge;
                moved.setMarginStart(start); moved.setMarginEnd(end);
                card.setLayoutParams(moved);
                if(!applied) note("CAPSULE_LEFT Spotify card only margin="+left+" available="+parent.getWidth());
                applied=true;
                return false; // Re-layout before drawing: no frame with stale hit rectangle.
            }
        } catch(Throwable t) { try{restore();}catch(Throwable ignored){} note("CAPSULE_SKIP runtime "+t.getClass().getSimpleName()); }
        return true;
    }
    private void restore() {
        if(!applied || card==null || original==null) return;
        if(card.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams((FrameLayout.LayoutParams)card.getLayoutParams());
            lp.gravity=original.gravity; lp.leftMargin=original.leftMargin; lp.rightMargin=original.rightMargin;
            lp.setMarginStart(original.getMarginStart()); lp.setMarginEnd(original.getMarginEnd());
            card.setLayoutParams(lp); note("CAPSULE_RESTORE non-Spotify/unsupported layout");
        }
        applied=false; original=null;
    }
    @Override public void onViewAttachedToWindow(View v) {}
    @Override public void onViewDetachedFromWindow(View v) {
        stopped=true; attached.remove(panel);
        try{restore();}catch(Throwable ignored){}
        try{if(v.getViewTreeObserver().isAlive())v.getViewTreeObserver().removeOnPreDrawListener(this);}catch(Throwable ignored){}
        try{v.removeOnAttachStateChangeListener(this);}catch(Throwable ignored){}
    }
}
