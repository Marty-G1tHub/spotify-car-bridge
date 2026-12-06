package com.droidforge.spotifycarbridge;
import java.util.*;import java.util.function.LongSupplier;
/** Process-only, two-track cache; exact URI isolation, monotonic expiry, no persistence. */
final class LyricsMemoryCache {
 static final long MAX_AGE_MS=15*60*1000L;
 private static final class Entry{final LyricsValue value;final long at;final int priority;Entry(LyricsValue v,long t,int p){value=v;at=t;priority=p;}}
 private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();private final LongSupplier clock;private final int maxEntries;
 LyricsMemoryCache(){this(()->System.nanoTime()/1000000L,2);}LyricsMemoryCache(int max){this(()->System.nanoTime()/1000000L,max);}LyricsMemoryCache(LongSupplier c){this(c,2);}LyricsMemoryCache(LongSupplier c,int max){clock=c;maxEntries=Math.max(1,max);}
 private void prune(){long now=clock.getAsLong();entries.values().removeIf(e->now<e.at||now-e.at>=MAX_AGE_MS);}
 synchronized LyricsValue get(String uri){prune();Entry e=entries.get(uri);return e==null?null:e.value;}
 synchronized int size(){prune();return entries.size();}
 synchronized boolean update(String uri,LyricsValue value){return update(uri,value,1);}
 synchronized boolean update(String uri,LyricsValue value,int priority){if(!CollectionPolicy.track(uri)||(priority!=1&&priority!=2))return false;prune();Entry old=entries.get(uri);if(old!=null&&old.priority>priority)return false;entries.remove(uri);if(value!=null||priority==2)entries.put(uri,new Entry(value,clock.getAsLong(),priority));while(entries.size()>maxEntries)entries.remove(entries.keySet().iterator().next());return !Objects.equals(old==null?null:old.value,value);}

 synchronized void clear(){entries.clear();}
}
