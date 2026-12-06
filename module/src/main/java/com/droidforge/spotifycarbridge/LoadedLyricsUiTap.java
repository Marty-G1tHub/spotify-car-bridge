package com.droidforge.spotifycarbridge;
import java.lang.reflect.Field;import java.util.function.BiConsumer;import java.util.function.Consumer;
/** Read-only, fail-isolated tap AFTER exactly one normal UI mapper invocation. */
final class LoadedLyricsUiTap {
 static Object after(Object original,Class<?> expected,Field uri,Field root,BiConsumer<String,Object> loaded,Consumer<String> note){
  if(original==null||original.getClass()!=expected)return original;
  try{Object track=uri.get(original);if(!(track instanceof String)||!CollectionPolicy.track((String)track)){safe(note,"resultTrackValid=false unchanged=true");return original;}
   loaded.accept((String)track,root.get(original));
  }catch(Throwable t){safe(note,"captureFailed="+t.getClass().getSimpleName()+" originalUiPreserved=true");}
  return original;
 }
 private static void safe(Consumer<String> out,String text){try{out.accept(text);}catch(Throwable ignored){}}
}
