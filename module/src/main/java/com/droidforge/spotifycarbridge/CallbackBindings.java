package com.droidforge.spotifycarbridge;
import java.lang.ref.WeakReference;
import java.util.*;
/** Identity-based, bidirectional, weak lifecycle binding. A replaced callback cannot retain authority. */
final class CallbackBindings {
 private static final class Entry {final WeakReference<Object> session,callback;Entry(Object s,Object c){session=new WeakReference<>(s);callback=new WeakReference<>(c);}}
 private final List<Entry> entries=new ArrayList<>();
 synchronized boolean bind(Object session,Object callback){unbind(session);if(callback==null)return true;entries.add(new Entry(session,callback));return armed(session);}
 synchronized void unbind(Object session){entries.removeIf(e->e.session.get()==null||e.callback.get()==null||e.session.get()==session);}
 synchronized boolean armed(Object session){prune();for(Entry e:entries)if(e.session.get()==session){Object callback=e.callback.get();return callback!=null&&uniqueSession(callback)==session;}return false;}
 synchronized Object session(Object callback){prune();return callback==null?null:uniqueSession(callback);}
 private Object uniqueSession(Object callback){Object match=null;for(Entry e:entries)if(e.callback.get()==callback){if(match!=null)return null;match=e.session.get();}return match;}
 synchronized int size(){prune();return entries.size();}
 private void prune(){entries.removeIf(e->e.session.get()==null||e.callback.get()==null);}
}
