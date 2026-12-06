package com.droidforge.spotifycarbridge;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager.RemoteUserInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.Parcel;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Consumer;

/**
 * Reuses ONLY Spotify's already-created immutable notification save/remove PendingIntent.
 * No manufactured intents, HTTP, credentials, rating reinterpretation, or optimistic heart.
 * Scalars travel on the existing media session; the PendingIntent never leaves Spotify.
 */
final class SpotifyCollectionRelay {
 private static final String SPOTIFY="com.spotify.music", CAR="com.oplus.ocar";
 private final Consumer<String> log;
 private final HookGroup036 hooks;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final Map<MediaSession,MediaMetadata> raw=new WeakHashMap<>();
 private final CallbackBindings bindings=new CallbackBindings();
 private final Set<Method> callbackMethods=new HashSet<>();
 private final RefreshGate refreshGate=new RefreshGate();
 private final LinkedHashMap<PendingIntent,NativeAction> pending=new LinkedHashMap<>();
 private final LinkedHashMap<NotificationKey,Posted> posted=new LinkedHashMap<>();
 private final ThreadLocal<Boolean> publishing=new ThreadLocal<>();
 private final LyricsMemoryCache lyrics=new LyricsMemoryCache(32);
 private volatile ActiveLyricsFetcher activeFetcher;
 private Context context;
 private final StageNotes lyricsNotes=new StageNotes(8,"CACHE","MISS","NATIVE","PUBLISH","ERROR");
 private int notes; private long serial; private volatile boolean nativeCollectionAllowed;
 private static final class NativeAction {
  final String uri; final int state; final PendingIntent intent;
  NativeAction(String u,int s,PendingIntent i){uri=u;state=s;intent=i;}
 }
 private static final class Posted {
  NativeAction action; final WeakReference<MediaSession> source; final long serial;
  final CollectionTransition transition; final GenerationGate deadline=new GenerationGate(); Runnable timeout;
  Posted(NativeAction a,MediaSession s,long n){action=a;source=new WeakReference<>(s);serial=n;transition=new CollectionTransition(a.state);}
 }
 SpotifyCollectionRelay(HookGroup036.Installer install,Consumer<String> log){this.hooks=new HookGroup036(install);this.log=SafeLog.wrap(log);}
 private synchronized void note(String msg){if(notes<100){notes++;log.accept(msg);}}
 void install(ClassLoader cl)throws Exception {
  try {
   Class<?> receiver=cl.loadClass(CollectionPolicy.RECEIVER);
   if(!android.content.BroadcastReceiver.class.isAssignableFrom(receiver))throw new IllegalStateException("native receiver shape");
   receiver.getDeclaredMethod("onReceive",Context.class,Intent.class);nativeCollectionAllowed=true;
  }catch(Throwable unavailable){note("COLLECT_NATIVE_RECEIVER_SKIP collection disabled; lyrics relay remains independent");}
  // Bind every necessary platform method before adding any hook.
  Method pi=PendingIntent.class.getDeclaredMethod("getBroadcast",Context.class,int.class,Intent.class,int.class);
  Method cb=MediaSession.class.getDeclaredMethod("setCallback",MediaSession.Callback.class,Handler.class);
  Method md=MediaSession.class.getDeclaredMethod("setMetadata",MediaMetadata.class);
  Method release=MediaSession.class.getDeclaredMethod("release");
  Method notify=NotificationManager.class.getDeclaredMethod("notify",String.class,int.class,Notification.class);
  Method cancel=NotificationManager.class.getDeclaredMethod("cancel",String.class,int.class);
  Method all=NotificationManager.class.getDeclaredMethod("cancelAll");
  try {
   hooks.add(pi,chain->{
    Context c=(Context)chain.getArg(0);Intent intent=(Intent)chain.getArg(2);int flags=((Number)chain.getArg(3)).intValue();
    boolean relevant=false;try{relevant=nativeIntent(c,intent,flags);}catch(Throwable ignored){}
    if(!relevant)return chain.proceed();
    // UPDATE_CURRENT may retarget the same native PI. Serialize original mutation + capture
    // with final command validation/send, not merely the Java cache update afterwards.
    synchronized(this){Object out=chain.proceed();try{capture(c,intent,flags,out);}catch(Throwable t){note("COLLECT_CAPTURE_SKIP "+t.getClass().getSimpleName());}return out;}
   });
   hooks.add(cb,chain->{synchronized(this){Object out=chain.proceed();try{callback((MediaSession)chain.getThisObject(),(MediaSession.Callback)chain.getArg(0));}catch(Throwable t){note("COLLECT_CALLBACK_SKIP "+t.getClass().getSimpleName());}return out;}});
   hooks.add(md,chain->{
    if(Boolean.TRUE.equals(publishing.get()))return chain.proceed();
    MediaSession session=(MediaSession)chain.getThisObject();MediaMetadata source=(MediaMetadata)chain.getArg(0);
    synchronized(this){
     boolean had=raw.containsKey(session);MediaMetadata old=raw.get(session),adapted=source;boolean prepared=false;
     try{MediaMetadata clean=stripOwn(source);raw.put(session,clean);adapted=decorate(session,clean);prepared=true;}
     catch(Throwable t){if(had)raw.put(session,old);else raw.remove(session);note("COLLECT_METADATA_SKIP "+t.getClass().getSimpleName());}
     try{return adapted==source?chain.proceed():chain.proceed(new Object[]{adapted});}
     catch(Throwable nativeFailure){if(prepared){if(had)raw.put(session,old);else raw.remove(session);}throw nativeFailure;}
    }
   });
   hooks.add(release,chain->{synchronized(this){Object out=chain.proceed();try{remove((MediaSession)chain.getThisObject());}catch(Throwable ignored){}return out;}});
   hooks.add(notify,chain->{synchronized(this){Object out=chain.proceed();try{notification((String)chain.getArg(0),((Number)chain.getArg(1)).intValue(),(Notification)chain.getArg(2));}catch(Throwable t){note("COLLECT_POST_SKIP "+t.getClass().getSimpleName());}return out;}});
   hooks.add(cancel,chain->{synchronized(this){Object out=chain.proceed();try{cancelled((String)chain.getArg(0),((Number)chain.getArg(1)).intValue());}catch(Throwable ignored){}return out;}});
   hooks.add(all,chain->{synchronized(this){Object out=chain.proceed();for(Posted p:posted.values())cancelTimeout(p);posted.clear();refresh();return out;}});
   hooks.commit();
   note("COLLECT_RELAY_HOOKS_OK native posted-action gates; standard rating is NOT library saving");
  } catch(Throwable t){hooks.rollback();throw new IllegalStateException("collection atomic rollback",t);}
 }
 private boolean nativeIntent(Context c,Intent intent,int flags){
  return nativeCollectionAllowed&&c!=null&&intent!=null&&SPOTIFY.equals(c.getPackageName())
   &&CollectionPolicy.current(intent.getAction())>=0&&intent.getComponent()!=null
   &&SPOTIFY.equals(intent.getComponent().getPackageName())&&CollectionPolicy.RECEIVER.equals(intent.getComponent().getClassName())
   &&CollectionPolicy.track(intent.getStringExtra("uri"))&&(flags&PendingIntent.FLAG_IMMUTABLE)!=0;
 }
 private synchronized void capture(Context c,Intent intent,int flags,Object out){
  if(!nativeIntent(c,intent,flags)||!(out instanceof PendingIntent))return;
  int state=CollectionPolicy.current(intent.getAction());String uri=intent.getStringExtra("uri");PendingIntent pi=(PendingIntent)out;
  if(!SPOTIFY.equals(pi.getCreatorPackage())||pi.getCreatorUid()!=Process.myUid())return;
  if(context==null)context=c.getApplicationContext();
  NativeAction previous=pending.remove(pi);
  NativeAction next=previous!=null&&previous.uri.equals(uri)&&previous.state==state?previous:new NativeAction(uri,state,pi);
  pending.put(pi,next);
  while(pending.size()>8)pending.remove(pending.keySet().iterator().next());
  note("COLLECT_NATIVE_ACTION observed state="+state+" immutable=true (no URI logged)");
 }

 private synchronized void callback(MediaSession session,MediaSession.Callback cb)throws Exception {
  bindings.unbind(session);
  try{
   if(cb==null)return;
   Method method=cb.getClass().getMethod("onCustomAction",String.class,Bundle.class);
   if(!callbackMethods.contains(method)){
    method.setAccessible(true);
    hooks.add(method,chain->{String action=(String)chain.getArg(0);
     if(!CollectionPolicy.ACTION.equals(action))return chain.proceed();
     try{command((MediaSession.Callback)chain.getThisObject(),(Bundle)chain.getArg(1));}catch(Throwable t){note("COLLECT_SEND_FAIL "+t.getClass().getSimpleName());}
     return null;});
    callbackMethods.add(method);
   }
   if(!bindings.bind(session,cb))note("COLLECT_CALLBACK_SKIP shared callback disarmed");
  }finally{refresh();}
 }
 private static String id(MediaMetadata md){return md==null?null:md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);}
 private static String track(MediaMetadata md){
  if(md==null)return null;
  String uri=md.getString("com.spotify.music.extra.TRACK_URI");
  if(CollectionPolicy.track(uri))return uri;
  uri=id(md);return CollectionPolicy.track(uri)?uri:null;
 }
 private static boolean matches(MediaMetadata md,String uri){return uri!=null&&(uri.equals(track(md))||uri.equals(md==null?null:md.getString("com.spotify.music.extra.TRACK_SAVE_TRACK_URI")));}
 private synchronized Posted available(MediaMetadata md){
  Posted match=null;
  for(Posted p:posted.values()){
   MediaSession source=p.source.get();NativeAction a=p.action;
   if(source==null||pending.get(a.intent)!=a||!matches(raw.get(source),a.uri)||!matches(md,a.uri))continue;
   if(match!=null&&match!=p)return null;match=p;
  }
  return match;
 }
 private static String firstNonEmpty(MediaMetadata md,String... keys){
  if(md==null||keys==null)return null;
  for(String k:keys){String v=md.getString(k);if(v!=null&&!v.trim().isEmpty())return v;}
  return null;
 }
 private MediaMetadata decorate(MediaSession session,MediaMetadata source){
  if(source==null)return null;
  MediaMetadata.Builder out=null;
  if(!source.containsKey(CollectionPolicy.STATE)&&bindings.armed(session)&&id(source)!=null){
   Posted p=available(source);
   if(p!=null)out=new MediaMetadata.Builder(source).putString(CollectionPolicy.STATE,Integer.toString(p.action.state)).putLong(CollectionPolicy.MARK,1);
  }
  String currentTrack=track(source);LyricsValue lyric=lyrics.get(currentTrack);
  if(lyric==null&&lyricsNotes.allow("MISS"))log.accept("LYRICS_RELAY cacheHit=false trackValid="+CollectionPolicy.track(currentTrack)+" cached="+lyrics.size()+" (no URI/text)");
  if(lyric==null&&CollectionPolicy.track(currentTrack)){
   ActiveLyricsFetcher fetcher=activeFetcher;
   if(fetcher!=null)fetcher.requestIfNeeded(currentTrack,firstNonEmpty(source,MediaMetadata.METADATA_KEY_TITLE,MediaMetadata.METADATA_KEY_DISPLAY_TITLE),firstNonEmpty(source,MediaMetadata.METADATA_KEY_ARTIST,MediaMetadata.METADATA_KEY_ALBUM_ARTIST,MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),source.getString(MediaMetadata.METADATA_KEY_ALBUM),source.getLong(MediaMetadata.METADATA_KEY_DURATION));
  }
  // A native status (including a rights/availability denial) always wins over our optional bridge.
  if(LyricsValue.mayPublish(lyric,source.containsKey(LyricsPolicy.STATUS),source.containsKey(LyricsPolicy.WHOLE),source.containsKey(LyricsPolicy.LINE))){
   if(out==null)out=new MediaMetadata.Builder(source);
   out.putLong(LyricsPolicy.STATUS,0).putLong(LyricsPolicy.MARK,1);
   if(lyric.whole!=null)out.putString(LyricsPolicy.WHOLE,lyric.whole);else out.putString(LyricsPolicy.LINE,lyric.line);
   if(lyricsNotes.allow("PUBLISH"))log.accept("LYRICS_RELAY cacheHit=true trackMatch=true publishWhole="+(lyric.whole!=null)+" publishPlainLine="+(lyric.line!=null)+" nativePreserved=true (no URI/text)");
  }
  if(lyric!=null&&(source.containsKey(LyricsPolicy.STATUS)||source.containsKey(LyricsPolicy.WHOLE)||source.containsKey(LyricsPolicy.LINE))&&lyricsNotes.allow("NATIVE"))log.accept("LYRICS_RELAY nativeFieldsPresent=true bridgeSkipped=true");
  return out==null?source:out.build();
 }
 private static MediaMetadata stripOwn(MediaMetadata source){
  if(source==null||(!source.containsKey(CollectionPolicy.MARK)&&!source.containsKey(LyricsPolicy.MARK)))return source;
  Parcel p=Parcel.obtain(),out=Parcel.obtain();
  try{
   // Public Parcelable round trip: no hidden-field access to MediaMetadata's bundle.
   source.writeToParcel(p,0);p.setDataPosition(0);Bundle b=p.readBundle(MediaMetadata.class.getClassLoader());
   if(b==null)throw new IllegalStateException("metadata parcel bundle");
   int tail=p.dataPosition(),tailSize=p.dataSize()-tail;
   if(b.getLong(CollectionPolicy.MARK,0)==1){b.remove(CollectionPolicy.MARK);b.remove(CollectionPolicy.STATE);}
   if(b.getLong(LyricsPolicy.MARK,0)==1){b.remove(LyricsPolicy.MARK);b.remove(LyricsPolicy.STATUS);b.remove(LyricsPolicy.WHOLE);b.remove(LyricsPolicy.LINE);}
   out.writeBundle(b);if(tailSize>0)out.appendFrom(p,tail,tailSize);out.setDataPosition(0);return MediaMetadata.CREATOR.createFromParcel(out);
  }finally{p.recycle();out.recycle();}
 }
 void setActiveFetcher(ActiveLyricsFetcher fetcher){activeFetcher=fetcher;}
 void lyricsActive(String uri,LyricsValue value){if(value!=null)lyricsLoaded(uri,-1,null,value);}
 void lyrics(String uri,String lrc){lyricsValue(uri,LyricsValue.synced(lrc));}
 void lyricsValue(String uri,LyricsValue value){lyricsLoaded(uri,-1,null,value);}
 void lyricsLoaded(String uri,long token,LyricsRequestGate gate,LyricsValue value){synchronized(this){
  // Validate generation INSIDE the relay lock. A newer completion cannot be overwritten by an older one.
  if(gate!=null&&!gate.current(uri,token))return;
  if(!lyrics.update(uri,value,gate==null?1:2))return;
  if(lyricsNotes.allow("CACHE"))log.accept("LYRICS_RELAY cacheUpdate=true timed="+(value!=null&&value.whole!=null)+" plain="+(value!=null&&value.line!=null)+" cached="+lyrics.size()+" (no URI/text)");
 }refresh();}

 private void notification(String tag,int id,Notification n){
  synchronized(this){
   NotificationKey key=new NotificationKey(tag,id);Posted old=posted.remove(key);
   if(n==null||n.extras==null||n.actions==null){if(old!=null){cancelTimeout(old);refresh();}return;}
   Object token=n.extras.getParcelable("android.mediaSession");
   MediaSession source=null;int matches=0;
   for(MediaSession s:raw.keySet())if(s!=null&&s.getSessionToken().equals(token)){source=s;matches++;}
   if(matches!=1){if(old!=null){cancelTimeout(old);refresh();}return;}
   NativeAction found=null;int count=0;
   for(Notification.Action action:n.actions)if(action!=null){NativeAction a=pending.get(action.actionIntent);if(a!=null&&matches(raw.get(source),a.uri)){found=a;count++;}}
   if(count==1){
    Posted next;
    if(old!=null&&old.source.get()==source&&old.action.uri.equals(found.uri)){
     boolean confirmed=old.transition.nativeState(found.state);old.action=found;next=old;
     if(confirmed){cancelTimeout(old);note("COLLECT_CONFIRMED native posted state="+found.state);}
    }else{if(old!=null)cancelTimeout(old);next=new Posted(found,source,++serial);}
    posted.put(key,next);note("COLLECT_POSTED native state="+found.state+" actions="+n.actions.length);
   }
   if(count!=1&&old!=null)cancelTimeout(old);
   while(posted.size()>4)cancelTimeout(posted.remove(posted.keySet().iterator().next()));
   if(count==0&&old==null)return;
  }
  refresh();
 }
 private void cancelTimeout(Posted p){if(p==null)return;p.deadline.advance();if(p.timeout!=null){main.removeCallbacks(p.timeout);p.timeout=null;}}
 private void discard(Posted p){cancelTimeout(p);posted.values().removeIf(v->v==p);}
 private void cancelled(String tag,int id){synchronized(this){Posted p=posted.remove(new NotificationKey(tag,id));if(p==null)return;cancelTimeout(p);}refresh();}
 private synchronized void remove(MediaSession session){
  raw.remove(session);bindings.unbind(session);
  if(raw.isEmpty())lyrics.clear();
  for(Iterator<Posted> i=posted.values().iterator();i.hasNext();){Posted p=i.next();if(p.source.get()==null||p.source.get()==session){cancelTimeout(p);i.remove();}}
  refresh();
 }
 private void refresh(){
  if(!refreshGate.request())return;
  if(!main.post(()->{
   refreshGate.taken();
   synchronized(this){
    // Serialize raw snapshot + original setter completion. A new track cannot be
    // overwritten by a refresh that captured the previous song before this lock.
    for(MediaSession s:new ArrayList<>(raw.keySet()))try{
     MediaMetadata src=raw.get(s);if(src==null)continue;MediaMetadata adapted=decorate(s,src);
     publishing.set(true);try{s.setMetadata(adapted);}finally{publishing.remove();}
    }catch(Throwable t){note("COLLECT_REFRESH_SKIP "+t.getClass().getSimpleName());}
   }
  }))refreshGate.taken();
 }
 private void command(MediaSession.Callback callback,Bundle args)throws Exception {
  final Posted p;final MediaSession session;
  synchronized(this){
   session=(MediaSession)bindings.session(callback);if(session==null||args==null||context==null)return;
   RemoteUserInfo who=session.getCurrentControllerInfo();
   int expected=context.getPackageManager().getApplicationInfo(CAR,0).uid;
   if(who==null||!CollectionPolicy.caller(who.getPackageName(),who.getUid(),expected,context.getPackageManager().getPackagesForUid(who.getUid()))){note("COLLECT_DENIED real Car+ controller required");return;}
   MediaMetadata md=raw.get(session);p=available(md);
   boolean wanted=args.getBoolean("wanted");String expectedId=args.getString("expected_media_id");
   if(p==null||!p.transition.valid()||p.transition.waiting()||!bindings.armed(session)||!args.containsKey("wanted")||!CollectionPolicy.command(SPOTIFY,expectedId,id(md),p.action.state,wanted,true)){note("COLLECT_REJECT changed track/state or missing native action");return;}
   if(!p.transition.begin(wanted))return;
   try{p.action.intent.send();note("COLLECT_SEND native PendingIntent; awaiting native notification state");}
   catch(Exception e){p.transition.fail();discard(p);refresh();note("COLLECT_SEND_FAIL "+e.getClass().getSimpleName()+"; capability withdrawn");return;}
   // Confirmation/cancel/rearm invalidates the old generation even if its Runnable was already dispatched.
   if(!posted.containsValue(p)||!p.transition.waiting())return;
   cancelTimeout(p);long generation=p.deadline.advance();
   p.timeout=()->{synchronized(this){if(!p.deadline.current(generation))return;p.timeout=null;if(!posted.containsValue(p)||!p.transition.waiting())return;p.transition.fail();discard(p);note("COLLECT_TIMEOUT no fresh native state; capability withdrawn");}refresh();};
   if(!main.postDelayed(p.timeout,8000)){p.transition.fail();discard(p);refresh();}
  }
 }
}
