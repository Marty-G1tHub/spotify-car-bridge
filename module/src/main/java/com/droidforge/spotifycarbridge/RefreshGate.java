package com.droidforge.spotifycarbridge;
/** One pending refresh message per burst; enqueue failure permits retry. */
final class RefreshGate {
 private boolean queued;
 synchronized boolean request(){if(queued)return false;queued=true;return true;}
 synchronized void taken(){queued=false;}
}
