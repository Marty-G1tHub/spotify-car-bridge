package com.droidforge.spotifycarbridge;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
/** Observes only a lyrics entity that Spotify itself has already materialised. Never queries the DB or network. */
final class SpotifyLyricsCapture {
 private final Constructor<?> entity;
 private final Class<?> line;
 private final Field time,text;
 private final String entityClassName,lineClassName;
 private final Consumer<String> log;
 private int notes;
 private synchronized void note(String message){if(notes<25){notes++;log.accept(message);}}
 SpotifyLyricsCapture(File apk,ClassLoader cl,Consumer<String> log)throws Exception {
  this(LyricsShapeDex.scan(apk),cl,log);
 }
 SpotifyLyricsCapture(LyricsShapeDex.Result scan,ClassLoader cl,Consumer<String> log)throws Exception {
  this(extractUnique(scan),cl,log);
 }
 SpotifyLyricsCapture(ResolvedHookCache.CachedLocalLyrics cached,ClassLoader cl,Consumer<String> log)throws Exception {
  this.log=SafeLog.wrap(log);
  if(cached==null||cached.entityClass==null||cached.lineClass==null)throw new IllegalStateException("lyrics cached coordinates missing");
  this.entityClassName=cached.entityClass;this.lineClassName=cached.lineClass;
  Class<?> data=cl.loadClass(cached.entityClass);line=cl.loadClass(cached.lineClass);
  Constructor<?> found=null;for(Constructor<?> c:data.getDeclaredConstructors()){Class<?>[] t=c.getParameterTypes();if(t.length==9&&t[0]==String.class&&t[1]==List.class&&t[2]==int.class&&t[3]==List.class&&t[4]==String.class&&t[5]==boolean.class){if(found!=null)throw new IllegalStateException("lyrics entity constructor ambiguous");found=c;}}
  if(found==null)throw new NoSuchMethodException("lyrics entity constructor");entity=found;entity.setAccessible(true);
  int fields=0;for(Field f:data.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers()))fields++;if(fields!=9)throw new IllegalStateException("entity field shape");
  int lineFields=0;for(Field f:line.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers()))lineFields++;if(lineFields!=3)throw new IllegalStateException("line field shape");
  time=CarPlusModeBridge.uniqueField(line,long.class);text=CarPlusModeBridge.uniqueField(line,String.class);CarPlusModeBridge.uniqueField(line,List.class);
  // Verify the stable Kotlin serializer identity, not merely a long/String/List-shaped DTO.
  Object companion=line.getField("Companion").get(null);
  Object serializer=companion.getClass().getMethod("serializer").invoke(companion);
  Object descriptor=serializer.getClass().getMethod("getDescriptor").invoke(serializer);
  Method name=null;for(Method m:descriptor.getClass().getDeclaredMethods())if(!Modifier.isStatic(m.getModifiers())&&m.getReturnType()==String.class&&m.getParameterCount()==0&&!m.getName().equals("toString")){if(name!=null)throw new IllegalStateException("serial name ambiguous");name=m;}
  if(name==null)throw new NoSuchMethodException("serial name");name.setAccessible(true);
  if(!"com.spotify.lyrics.offlineimpl.database.LyricsDatabaseEntity.Line".equals(name.invoke(descriptor)))throw new IllegalStateException("not Spotify lyrics lines");
 }
 private static ResolvedHookCache.CachedLocalLyrics extractUnique(LyricsShapeDex.Result scan){
  if(scan==null||scan.entity.size()!=1||scan.lines().size()!=1)throw new IllegalStateException("lyrics shapes entity="+(scan==null?0:scan.entity.size())+" line="+(scan==null?0:scan.lines().size()));
  return new ResolvedHookCache.CachedLocalLyrics(scan.entity.iterator().next(),scan.lines().iterator().next());
 }
 ResolvedHookCache.CachedLocalLyrics toCached(){return new ResolvedHookCache.CachedLocalLyrics(entityClassName,lineClassName);}
 void install(HookGroup036.Installer installer,SpotifyCollectionRelay relay){HookGroup036 group=new HookGroup036(installer);
  try{group.add(entity,chain->{Object out=chain.proceed();String uri=null;try{
    uri=(String)chain.getArg(0);List<?> source=(List<?>)chain.getArg(1);int sync=((Number)chain.getArg(2)).intValue();
    List<LyricsPolicy.Line> lines=new ArrayList<>();
    if(CollectionPolicy.track(uri)&&source!=null&&source.size()<=600)for(Object value:source){if(value==null||value.getClass()!=line){lines.clear();break;}lines.add(new LyricsPolicy.Line(time.getLong(value),(String)text.get(value)));}
    String lrc=LyricsPolicy.lrc(uri,sync,lines);
    if(CollectionPolicy.track(uri))relay.lyrics(uri,lrc);
    note("LYRICS_LOCAL observed lines="+(source==null?0:source.size())+" sync="+sync+" timed="+(lrc!=null)+" (no text/URI logged)");
   }catch(Throwable t){try{if(CollectionPolicy.track(uri))relay.lyrics(uri,null);}catch(Throwable ignored){}note("LYRICS_CAPTURE_SKIP "+t.getClass().getSimpleName());}return out;});
   group.commit();
   log.accept("LYRICS_HOOK_OK unique local entity + serializer identity; only already-loaded data, no fetch");
  }catch(Throwable t){group.rollback();log.accept("LYRICS_HOOK_SKIP atomic rollback "+t.getClass().getSimpleName());}
 }
}
