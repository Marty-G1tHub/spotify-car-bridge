package com.droidforge.spotifycarbridge;
import java.util.*;
/** Normal application requests only: later callbacks cannot overwrite a newer request for that URI. */
final class LyricsRequestGate {
 private final LinkedHashMap<String,Long> latest=new LinkedHashMap<>();private long serial;
 synchronized long begin(String uri){if(!CollectionPolicy.track(uri))return -1;long token=++serial;latest.remove(uri);latest.put(uri,token);while(latest.size()>4)latest.remove(latest.keySet().iterator().next());return token;}
 synchronized boolean current(String uri,long token){Long v=latest.get(uri);return token>0&&v!=null&&v==token;}
 synchronized int size(){return latest.size();}
}
