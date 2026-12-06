package com.droidforge.spotifycarbridge;
import org.junit.Test;import java.util.*;import static org.junit.Assert.*;
public class SpotifyTreePolicyTest {
 private SpotifyTreePolicy.Node n(String id){return new SpotifyTreePolicy.Node(id,true,false);}
 private List<SpotifyTreePolicy.Node> roots(){return new ArrayList<>(Arrays.asList(n(SpotifyTreePolicy.HOME),n(SpotifyTreePolicy.RECENT),n(SpotifyTreePolicy.BROWSE),n(SpotifyTreePolicy.LIBRARY)));}
 @Test public void allFourActualRoots(){List<SpotifyTreePolicy.Node> n=roots();assertTrue(SpotifyTreePolicy.homeReady("com.spotify.music",n));assertTrue(SpotifyTreePolicy.has(n,SpotifyTreePolicy.RECENT));}
 @Test public void noTitleGuessAndNoPrefixMatch(){List<SpotifyTreePolicy.Node> n=roots();n.set(0,n("spotify:home:other"));assertFalse(SpotifyTreePolicy.homeReady("com.spotify.music",n));assertEquals("OTHER",SpotifyTreePolicy.role("Homepage"));}
 @Test public void noDroppedChildrenOrIdRewrite(){List<SpotifyTreePolicy.Node> n=roots();SpotifyTreePolicy.Node original=n( "opaque---spotify:track:00?x=1");n.add(original);List<SpotifyTreePolicy.Node> copy=new ArrayList<>(n);assertTrue(SpotifyTreePolicy.homeReady("com.spotify.music",n));assertEquals(copy,n);for(int i=0;i<n.size();i++)assertSame(copy.get(i),n.get(i));assertEquals("opaque---spotify:track:00?x=1",original.id);}
 @Test public void noFakeFallbackWhenLibraryMissing(){List<SpotifyTreePolicy.Node> n=roots();n.remove(3);assertFalse(SpotifyTreePolicy.homeReady("com.spotify.music",n));}
 @Test public void duplicateSemanticNodeRejects(){List<SpotifyTreePolicy.Node> n=roots();n.add(n(SpotifyTreePolicy.HOME));assertFalse(SpotifyTreePolicy.homeReady("com.spotify.music",n));}
 @Test public void nonBrowsableDoesNotBecomeMenu(){List<SpotifyTreePolicy.Node> n=roots();n.set(2,new SpotifyTreePolicy.Node(SpotifyTreePolicy.BROWSE,false,true));assertFalse(SpotifyTreePolicy.homeReady("com.spotify.music",n));}
 @Test public void otherAppsIsolated(){assertFalse(SpotifyTreePolicy.homeReady("com.netease.cloudmusic",roots()));assertFalse(SpotifyTreePolicy.homeReady(null,roots()));}
 @Test public void recentOptionalAndHierarchyRetained(){List<SpotifyTreePolicy.Node> n=roots();n.remove(1);n.add(n(SpotifyTreePolicy.TRACKS));assertTrue(SpotifyTreePolicy.homeReady("com.spotify.music",n));assertFalse(SpotifyTreePolicy.has(n,SpotifyTreePolicy.RECENT));assertEquals("SAVED_TRACKS",SpotifyTreePolicy.role(SpotifyTreePolicy.TRACKS));}
 @Test public void unknownAndOversizedRootFallsBack(){assertFalse(SpotifyTreePolicy.homeReady("com.spotify.music",Collections.emptyList()));List<SpotifyTreePolicy.Node> n=roots();while(n.size()<=512)n.add(n("opaque"+n.size()));assertFalse(SpotifyTreePolicy.homeReady("com.spotify.music",n));}
}
