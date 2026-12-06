package com.droidforge.spotifycarbridge;
import org.junit.Test;import java.util.*;import static org.junit.Assert.*;
public class LyricsPolicyTest {
 private static final String URI="spotify:track:0123456789abcdefghijkl";
 private List<LyricsPolicy.Line> good(){return Arrays.asList(new LyricsPolicy.Line(1234,"一行"),new LyricsPolicy.Line(62345,"next"));}
 @Test public void genuineMillisecondsPreserved(){assertEquals("[00:01.234]一行\n[01:02.345]next\n",LyricsPolicy.lrc(URI,2,good()));}
 @Test public void syllableSyncedUsesExistingLineTimesNotSynthesized(){assertNotNull(LyricsPolicy.lrc(URI,3,good()));}
 @Test public void emptyAndUnknownSafe(){assertNull(LyricsPolicy.lrc(URI,2,Collections.emptyList()));assertNull(LyricsPolicy.lrc(URI,0,good()));assertNull(LyricsPolicy.lrc(URI,4,good()));}
 @Test public void unsynchronisedTextNeverGetsInventedTiming(){assertNull(LyricsPolicy.lrc(URI,1,good()));}
 @Test public void allZeroTimelineRejected(){assertNull(LyricsPolicy.lrc(URI,2,Arrays.asList(new LyricsPolicy.Line(0,"a"),new LyricsPolicy.Line(0,"b"))));}
 @Test public void backwardOrNegativeRejected(){assertNull(LyricsPolicy.lrc(URI,2,Arrays.asList(new LyricsPolicy.Line(3,"a"),new LyricsPolicy.Line(2,"b"))));assertNull(LyricsPolicy.lrc(URI,2,Arrays.asList(new LyricsPolicy.Line(-1,"a"),new LyricsPolicy.Line(2,"b"))));}
 @Test public void noCrossTrackOrAccountInference(){assertNull(LyricsPolicy.lrc("spotify:user:someone",2,good()));assertNull(LyricsPolicy.lrc(null,2,good()));}
 @Test public void duplicateTimesRetainedWhenRealTimelineExists(){assertNotNull(LyricsPolicy.lrc(URI,2,Arrays.asList(new LyricsPolicy.Line(0,"a"),new LyricsPolicy.Line(0,"b"),new LyricsPolicy.Line(2,"c"))));}
 @Test public void giantPayloadBounded(){List<LyricsPolicy.Line> many=new ArrayList<>();for(int i=0;i<601;i++)many.add(new LyricsPolicy.Line(i,"line"));assertNull(LyricsPolicy.lrc(URI,2,many));}
 @Test public void textNewlineCannotInjectAdditionalLrcEntry(){String out=LyricsPolicy.lrc(URI,2,Arrays.asList(new LyricsPolicy.Line(0,"a\nb"),new LyricsPolicy.Line(5,"c")));assertEquals("[00:00.000]a b\n[00:00.005]c\n",out);}
 @Test public void actualCarPlusRegexRoundTripKeepsMilliseconds(){
  java.util.regex.Pattern p=java.util.regex.Pattern.compile("\\[(((\\d+):)*(([0-9][0-9])|[0-9]):(([0-5][0-9])|[0-9])(\\.(\\d{1,3}))*)](.*)");
  String[] rows=LyricsPolicy.lrc(URI,2,good()).split("\n");long[] expected={1234,62345};
  for(int i=0;i<rows.length;i++){java.util.regex.Matcher m=p.matcher(rows[i]);assertTrue(m.matches());long h=m.group(3)==null?0:Long.parseLong(m.group(3));assertEquals(expected[i],h*3600000+Long.parseLong(m.group(4))*60000+Long.parseLong(m.group(6))*1000+Long.parseLong(m.group(9)));}
 }
 @Test public void embeddedFakeTimeTagRejected(){assertNull(LyricsPolicy.lrc(URI,2,Arrays.asList(new LyricsPolicy.Line(0,"[12:34.000]fake"),new LyricsPolicy.Line(5,"real"))));}

}
