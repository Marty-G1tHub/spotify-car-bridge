package com.droidforge.spotifycarbridge;
import android.os.Bundle;
import java.lang.reflect.*;
import java.util.function.Consumer;
/** Uses the real session state supplied by the Spotify relay, not a decorative heart. */
final class CarPlusCollectionBridge {
 private final Field controller;
 private final Method collect;
 private final Class<?> metadata;
 private final Consumer<String> log;
 private int notes;
 CarPlusCollectionBridge(ClassLoader cl,Consumer<String> log)throws Exception {
  this.log=SafeLog.wrap(log);Class<?> owner=cl.loadClass(CarPlusModeBridge.OWNER);
  Class<?> session=cl.loadClass("android.support.v4.media.session.MediaControllerCompat");
  metadata=cl.loadClass("android.support.v4.media.MediaMetadataCompat");
  controller=CarPlusModeBridge.uniqueField(owner,session);
  collect=CarPlusModeBridge.uniqueMethod(owner,false,Object.class,boolean.class,cl.loadClass("kotlin.coroutines.Continuation"));
 }
 private synchronized void note(String s){if(notes<40){notes++;log.accept(s);}}
 private static Object call(Object o,String name)throws Exception{return o.getClass().getMethod(name).invoke(o);}
 void install(HookGroup036.Installer installer){
  HookGroup036 group=new HookGroup036(installer);
  try{group.add(collect,chain->{
   Integer handled=command(chain.getThisObject(),(Boolean)chain.getArg(0));
   return handled==null?chain.proceed():handled;
  });group.commit();log.accept("COLLECT_CAR_HOOK_OK native metadata support/state + guarded command");}
  catch(Throwable t){group.rollback();log.accept("COLLECT_CAR_SKIP atomic rollback "+t.getClass().getSimpleName());}
 }
 private Integer command(Object owner,boolean wanted){boolean owned=false;
  try{
   if(!"com.spotify.music".equals(call(owner,"getPackageName")))return null;
   Object c=controller.get(owner);if(c==null||!"com.spotify.music".equals(call(c,"getPackageName")))return null;
   Object md=call(c,"getMetadata");if(md==null)return null;
   Bundle bundle=(Bundle)metadata.getMethod("getBundle").invoke(md);
   owned=bundle.getLong(CollectionPolicy.MARK,0)==1;if(!owned)return null;
   String id=bundle.getString("android.media.metadata.MEDIA_ID"),state=bundle.getString(CollectionPolicy.STATE);
   if(id==null||(!"0".equals(state)&&!"1".equals(state)))return -1;
   if(("1".equals(state))==wanted)return 0;
   Object controls=call(c,"getTransportControls");
   Method send=controls.getClass().getMethod("sendCustomAction",String.class,Bundle.class);send.setAccessible(true);
   Bundle args=new Bundle();args.putBoolean("wanted",wanted);args.putString("expected_media_id",id);
   send.invoke(controls,CollectionPolicy.ACTION,args);
   note("COLLECT_CAR_SEND wanted="+wanted+" awaiting session confirmation (not success)");
   return 0;
  }catch(Throwable t){note("COLLECT_CAR_FAIL "+t.getClass().getSimpleName());return owned?Integer.valueOf(-1):null;}
 }

}
