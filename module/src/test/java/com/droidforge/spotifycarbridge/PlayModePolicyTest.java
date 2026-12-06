package com.droidforge.spotifycarbridge;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlayModePolicyTest {
    private static final long BOTH=PlayModePolicy.REPEAT|PlayModePolicy.SHUFFLE;
    @Test public void onlySpotify() { assertEquals(-1,PlayModePolicy.mode("com.qq",BOTH,2,0)); assertEquals(-1,PlayModePolicy.mode(null,BOTH,2,0)); }
    @Test public void bothActionsRequired() { assertEquals(-1,PlayModePolicy.mode("com.spotify.music",PlayModePolicy.REPEAT,2,0)); assertEquals(-1,PlayModePolicy.mode("com.spotify.music",PlayModePolicy.SHUFFLE,2,0)); }
    @Test public void unknownAndGroupAreNotInvented() { assertEquals(-1,PlayModePolicy.mode("com.spotify.music",BOTH,-1,0)); assertEquals(-1,PlayModePolicy.mode("com.spotify.music",BOTH,2,-1)); assertEquals(-1,PlayModePolicy.mode("com.spotify.music",BOTH,3,0)); assertEquals(-1,PlayModePolicy.mode("com.spotify.music",BOTH,2,2)); }
    @Test public void combinedOneAndShuffleIsNotMislabelled() { assertEquals(-1,PlayModePolicy.mode("com.spotify.music",BOTH,1,1)); }
    @Test public void noLoopIsNotListLoop() { assertEquals(-1,PlayModePolicy.mode("com.spotify.music",BOTH,0,0)); }
    @Test public void truthfulMapping() { assertEquals(0,PlayModePolicy.mode("com.spotify.music",BOTH,2,1)); assertEquals(1,PlayModePolicy.mode("com.spotify.music",BOTH,1,0)); assertEquals(2,PlayModePolicy.mode("com.spotify.music",BOTH,2,0)); }
    @Test public void completeCycle() { assertEquals(1,PlayModePolicy.next(0)); assertEquals(2,PlayModePolicy.next(1)); assertEquals(0,PlayModePolicy.next(2)); assertEquals(-1,PlayModePolicy.next(-1)); }
    @Test public void commandMapping() { for(int i=0;i<3;i++) assertEquals(i,PlayModePolicy.mode("com.spotify.music",BOTH,PlayModePolicy.repeatFor(i),PlayModePolicy.shuffleFor(i))); }
}
