package com.droidforge.spotifycarbridge;
import android.media.MediaMetadata;import android.media.session.MediaController;import android.media.session.MediaSession;import android.os.Bundle;
import java.lang.ref.WeakReference;import java.lang.reflect.*;import java.util.*;import java.util.function.Consumer;
/** Two exact Car+ boundaries, never a global Android callback or a package-manager hook. */
final class CarPlusLyricsDiagnostics {
 private final Consumer<String> log;private final LyricsDiagnosticGate gate;
 private final Class<?> owner,manager,compat;private final Field browserField,activeField,callbackController,callbackManager;
 private final Method update,central,packageName,sessionToken,tokenObject,getBundle,ownerPackage;
 private final List<WeakReference<Object>> managers=new ArrayList<>(),browsers=new ArrayList<>();
 CarPlusLyricsDiagnostics(ClassLoader cl,Consumer<String> sink)throws Exception{
  log=SafeLog.wrap(sink);gate=new LyricsDiagnosticGate(log);
  owner=cl.loadClass(CarPlusModeBridge.OWNER);manager=cl.loadClass("com.oplus.ocar.media.core.MediaSessionManager");
  compat=cl.loadClass("android.support.v4.media.session.MediaControllerCompat");Class<?> md=cl.loadClass("android.support.v4.media.MediaMetadataCompat");
  browserField=CarPlusModeBridge.uniqueField(owner,compat);activeField=CarPlusModeBridge.uniqueField(manager,MediaController.class);
  ownerPackage=owner.getMethod("getPackageName");if(ownerPackage.getReturnType()!=String.class)throw new IllegalStateException("owner package shape");
  update=CarPlusModeBridge.uniqueMethod(owner,true,void.class,owner,md);getBundle=md.getMethod("getBundle");if(getBundle.getReturnType()!=Bundle.class)throw new IllegalStateException("metadata bundle shape");
  packageName=compat.getMethod("getPackageName");sessionToken=compat.getMethod("getSessionToken");tokenObject=sessionToken.getReturnType().getMethod("getToken");
  if(packageName.getReturnType()!=String.class)throw new IllegalStateException("package getter shape");
  Class<?> chosen=null;Method method=null;Field cc=null,cm=null;
  for(Class<?> c:manager.getDeclaredClasses())if(MediaController.Callback.class.isAssignableFrom(c)){
   try{Method m=c.getDeclaredMethod("onMetadataChanged",MediaMetadata.class);if(Modifier.isStatic(m.getModifiers())||m.getReturnType()!=void.class)continue;
    Field controller=CarPlusModeBridge.uniqueField(c,MediaController.class),parent=CarPlusModeBridge.uniqueField(c,manager);
    if(chosen!=null)throw new IllegalStateException("ambiguous central callbacks");chosen=c;method=m;cc=controller;cm=parent;
   }catch(NoSuchMethodException absent){}
  }
  if(chosen==null)throw new IllegalStateException("missing central callback");central=method;callbackController=cc;callbackManager=cm;
  for(AccessibleObject a:new AccessibleObject[]{browserField,activeField,update,central,callbackController,callbackManager})a.setAccessible(true);
 }
 void install(HookGroup036.Installer installer)throws Exception{
  HookGroup036 group=new HookGroup036(installer);try{
   group.add(update,chain->{try{browser(chain.getArg(0),chain.getArg(1));}catch(Throwable failure){error(chain.getArg(0),"BROWSER",failure);}return chain.proceed();});
   group.add(central,chain->{try{central(chain.getThisObject(),(MediaMetadata)chain.getArg(0));}catch(Throwable failure){error(chain.getThisObject(),"CENTRAL",failure);}return chain.proceed();});
   group.commit();log.accept("LYRICS_DIAG_CAR_INSTALLED browserRaw=true centralRaw=true nativeTokenEquals=true independentINFO=true noDexScan=true");
  }catch(Throwable failure){group.rollback();throw new IllegalStateException("Car diagnostic installation",failure);}
 }
 private void error(Object subject,String lane,Throwable failure){try{LyricsDiagnosticGate.Ticket t=gate.take(subject,"ERROR",null,lane+":"+failure.getClass().getSimpleName());if(t!=null)log.accept("LYRICS_DIAG_ERROR "+t.label()+" lane="+lane+" type="+failure.getClass().getSimpleName()+" originalUnchanged=true");}catch(Throwable ignored){}}
 static String reason(Throwable t){String m=t.getMessage();if("ambiguous central callbacks".equals(m))return "AMBIGUOUS_CENTRAL";if("missing central callback".equals(m))return "MISSING_CENTRAL";if(t instanceof ClassNotFoundException)return "MISSING_CLASS";if(t instanceof NoSuchMethodException)return "MISSING_METHOD";return "BIND_OR_INSTALL_"+t.getClass().getSimpleName();}
 private synchronized void remember(List<WeakReference<Object>> list,Object value){list.removeIf(r->r.get()==null);for(WeakReference<Object> r:list)if(r.get()==value)return;if(list.size()<4)list.add(new WeakReference<>(value));}
 private synchronized Object unique(List<WeakReference<Object>> list){list.removeIf(r->r.get()==null);return list.size()==1?list.get(0).get():null;}
 private synchronized String missing(List<WeakReference<Object>> list){list.removeIf(r->r.get()==null);return list.isEmpty()?"UNAVAILABLE_NOT_OBSERVED":"UNAVAILABLE_AMBIGUOUS";}
 private boolean spotify(Object c)throws Exception{return c!=null&&compat.isInstance(c)&&"com.spotify.music".equals(packageName.invoke(c));}
 private Object browserToken(Object c)throws Exception{Object t=sessionToken.invoke(c);return t==null?null:tokenObject.invoke(t);}
 private static String compare(Object a,Object b){if(a==null||b==null)return "UNAVAILABLE_NULL_TOKEN";if(!(a instanceof MediaSession.Token)||!(b instanceof MediaSession.Token))return "UNAVAILABLE_TOKEN_TYPE";return LyricsDiagnosticShape.tokens(a,b);}
 private String toCentral(Object browser)throws Exception{
  Object m=unique(managers);if(m==null)return missing(managers);MediaController active=(MediaController)activeField.get(m);
  if(active==null)return "UNAVAILABLE_NO_ACTIVE";if(!"com.spotify.music".equals(active.getPackageName()))return "UNAVAILABLE_ACTIVE_OTHER_PACKAGE";
  return compare(active.getSessionToken(),browserToken(browser));
 }
 private String toBrowser(MediaController centralController)throws Exception{
  Object b=unique(browsers);if(b==null)return missing(browsers);Object c=browserField.get(b);if(!spotify(c))return "UNAVAILABLE_BROWSER_OTHER_PACKAGE";
  return compare(centralController.getSessionToken(),browserToken(c));
 }
 private void browser(Object o,Object raw)throws Exception{
  if(o==null||!owner.isInstance(o))return;Object c=browserField.get(o);if(!spotify(c))return;
  if(!"com.spotify.music".equals(ownerPackage.invoke(o)))return;remember(browsers,o);
  Bundle b=raw==null?null:(Bundle)getBundle.invoke(raw);String shape=LyricsDiagnosticShape.describe(LyricsDiagnosticMetadata.values(b));String token;
  try{token=toCentral(c);}catch(Throwable ignored){token="UNAVAILABLE_ERROR";}
  String uri=null;try{if(b!=null){uri=b.getString("com.spotify.music.extra.TRACK_URI");if(!CollectionPolicy.track(uri))uri=b.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);}}catch(Throwable ignored){}
  LyricsDiagnosticGate.Ticket ticket=gate.take(o,"RX_BROWSER",uri,shape+":"+token);if(ticket!=null)log.accept("LYRICS_RX_BROWSER "+ticket.label()+" "+shape+" centralBrowserToken="+token+" unchanged=true");
 }
 private void central(Object callback,MediaMetadata raw)throws Exception{
  MediaController c=(MediaController)callbackController.get(callback);if(c==null||!"com.spotify.music".equals(c.getPackageName()))return;
  Object m=callbackManager.get(callback);if(m==null||!manager.isInstance(m))return;remember(managers,m);String token;
  try{token=toBrowser(c);}catch(Throwable ignored){token="UNAVAILABLE_ERROR";}
  LyricsDiagnosticGate.Ticket ticket=gate.take(c,"RX_CENTRAL",LyricsDiagnosticMetadata.track(raw),LyricsDiagnosticMetadata.cheap(raw)+":"+token);
  if(ticket!=null)log.accept("LYRICS_RX_CENTRAL "+ticket.label()+" "+LyricsDiagnosticMetadata.snapshot(raw)+" callbackBrowserToken="+token+" unchanged=true");
 }
}
