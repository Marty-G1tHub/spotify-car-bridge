package com.droidforge.spotifycarbridge;
/** Pure state machine: beginning a command never changes the last native heart state. */
final class CollectionTransition {
 private int state;private Boolean wanted;private boolean valid=true;
 CollectionTransition(int state){if(state<0||state>1)throw new IllegalArgumentException("unknown native state");this.state=state;}
 int state(){return state;} boolean waiting(){return wanted!=null;} boolean valid(){return valid;}
 boolean begin(boolean next){if(!valid||wanted!=null||(state==1)==next)return false;wanted=next;return true;}
 boolean nativeState(int next){if(next<0||next>1)throw new IllegalArgumentException("unknown native state");state=next;boolean confirmed=wanted!=null&&wanted.booleanValue()==(next==1);if(confirmed)wanted=null;return confirmed;}
 void fail(){valid=false;wanted=null;}
}
