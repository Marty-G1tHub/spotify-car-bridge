package com.droidforge.spotifycarbridge;
/** Staged hook group is inactive until commit; rollback is terminal. */
final class HookState {
 private volatile boolean active;private boolean closed;
 boolean active(){return active;}
 synchronized void checkOpen(){if(closed)throw new IllegalStateException("hook group closed");}
 synchronized void commit(){checkOpen();active=true;}
 synchronized void close(){active=false;closed=true;}
}
