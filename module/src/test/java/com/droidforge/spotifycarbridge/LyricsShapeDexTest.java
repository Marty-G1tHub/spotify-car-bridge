package com.droidforge.spotifycarbridge;
import org.junit.Test;import org.junit.Assume;import java.io.File;import static org.junit.Assert.*;
public class LyricsShapeDexTest {
 @Test public void goldenApkUniqueEntityAndLineWithoutObfuscatedConstants()throws Exception{String path=System.getenv("SPOTIFY_GOLDEN_APK");if(path==null)path="src/test/resources/spotify-9.1.94.1929.apk";File apk=new File(path);Assume.assumeTrue(apk.isFile());LyricsShapeDex.Result r=LyricsShapeDex.scan(apk);assertEquals(1,r.entity.size());assertEquals(1,r.lines().size());assertEquals("p.xwe0",r.entity.iterator().next());assertEquals("p.kwe0",r.lines().iterator().next());}
 @Test(expected=IllegalArgumentException.class)public void malformedDexRejected(){LyricsShapeDex.scanDex(new byte[112],new LyricsShapeDex.Result());}
 @Test public void intersectionNotLooseSignature(){LyricsShapeDex.Result r=new LyricsShapeDex.Result();r.lineA.add("one");r.lineB.add("other");assertTrue(r.lines().isEmpty());}
}
