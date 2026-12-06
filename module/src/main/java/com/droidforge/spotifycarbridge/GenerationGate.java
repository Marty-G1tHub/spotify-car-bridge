package com.droidforge.spotifycarbridge;
/** Also rejects already-dispatched stale timeout callbacks after cancel/rearm. */
final class GenerationGate {
 private long generation;
 synchronized long advance(){return ++generation;}
 synchronized boolean current(long value){return value==generation;}
}
