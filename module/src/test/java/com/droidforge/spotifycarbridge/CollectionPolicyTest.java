package com.droidforge.spotifycarbridge;
import org.junit.Test;import static org.junit.Assert.*;
public class CollectionPolicyTest {
 @Test public void nativeSaveRemoveMeansRealState(){assertEquals(0,CollectionPolicy.current(CollectionPolicy.ADD));assertEquals(1,CollectionPolicy.current(CollectionPolicy.REMOVE));}
 @Test public void ratingAndAmbiguousActionsAreNotSaving(){for(String s:new String[]{"ADD_TO","CHECK_FILL","SET_RATING","like",null})assertEquals(-1,CollectionPolicy.current(s));}
 @Test public void exactRealCarUidOnly(){assertTrue(CollectionPolicy.caller("com.oplus.ocar",123,123,new String[]{"com.oplus.ocar"}));assertFalse(CollectionPolicy.caller("com.oplus.ocar",124,123,new String[]{"com.oplus.ocar"}));assertFalse(CollectionPolicy.caller("spoof",123,123,new String[]{"com.oplus.ocar"}));assertFalse(CollectionPolicy.caller("com.oplus.ocar",123,123,new String[]{"other"}));}
 @Test public void staleTrackRejects(){assertFalse(CollectionPolicy.command("com.spotify.music","old","new",0,true,true));}
 @Test public void noCapabilityRejects(){assertFalse(CollectionPolicy.command("com.spotify.music","same","same",0,true,false));assertFalse(CollectionPolicy.command("com.spotify.music","same","same",-1,true,true));}
 @Test public void otherApplicationRejected(){assertFalse(CollectionPolicy.command("com.tencent.qqmusic","same","same",0,true,true));}
 @Test public void onlyOppositeNativeAction(){assertTrue(CollectionPolicy.command("com.spotify.music","same","same",0,true,true));assertTrue(CollectionPolicy.command("com.spotify.music","same","same",1,false,true));assertFalse(CollectionPolicy.command("com.spotify.music","same","same",1,true,true));}
 @Test public void onlyTrackUrisNoAccountsOrArbitraryUris(){assertTrue(CollectionPolicy.track("spotify:track:0123456789abcdefghijkl"));assertFalse(CollectionPolicy.track("spotify:user:someone"));assertFalse(CollectionPolicy.track("http://example.org"));assertFalse(CollectionPolicy.track("spotify:track:short"));}
 @Test public void sendDoesNotTurnHeartOn(){CollectionTransition t=new CollectionTransition(0);assertTrue(t.begin(true));assertEquals(0,t.state());assertTrue(t.waiting());assertFalse(t.begin(true));assertFalse(t.nativeState(0));assertTrue(t.waiting());assertTrue(t.nativeState(1));assertEquals(1,t.state());assertFalse(t.waiting());}
 @Test public void failureAndTimeoutRetainLastRealStateAndDisable(){CollectionTransition t=new CollectionTransition(1);assertTrue(t.begin(false));t.fail();assertEquals(1,t.state());assertFalse(t.valid());assertFalse(t.begin(false));}
 @Test public void freshTrackHasNoInheritedPendingState(){CollectionTransition old=new CollectionTransition(0);old.begin(true);CollectionTransition next=new CollectionTransition(1);assertFalse(next.waiting());assertTrue(next.begin(false));}
 @Test(expected=IllegalArgumentException.class)public void unknownNativeStateCannotBeInvented(){new CollectionTransition(-1);}
}
