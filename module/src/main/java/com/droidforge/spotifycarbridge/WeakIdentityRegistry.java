package com.droidforge.spotifycarbridge;
import java.lang.ref.WeakReference;
import java.util.*;
/** Small identity registry: Kotlin data-class equality must not merge independent matchers. */
final class WeakIdentityRegistry<V> {
 private final List<Entry<V>> entries=new ArrayList<>();
 private static final class Entry<V>{final WeakReference<Object> key;V value;Entry(Object k,V v){key=new WeakReference<>(k);value=v;}}
 synchronized void put(Object key,V value){prune();for(Entry<V> e:entries)if(e.key.get()==key){e.value=value;return;}entries.add(new Entry<>(key,value));}
 synchronized V get(Object key){prune();for(Entry<V> e:entries)if(e.key.get()==key)return e.value;return null;}
 synchronized List<Object> keys(){prune();List<Object> out=new ArrayList<>();for(Entry<V> e:entries){Object k=e.key.get();if(k!=null)out.add(k);}return out;}
 synchronized void remove(Object key){prune();entries.removeIf(e->e.key.get()==key);}
 private void prune(){entries.removeIf(e->e.key.get()==null);}
}
