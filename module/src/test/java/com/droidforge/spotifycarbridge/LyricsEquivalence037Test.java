package com.droidforge.spotifycarbridge;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class LyricsEquivalence037Test {
 static String uri="spotify:track:0123456789ABCDEFGHIJKL";
 static void check(List<LyricsPolicy.Line> input,int sync){List<LyricsPolicy036Reference.Line> old=new ArrayList<>();for(LyricsPolicy.Line l:input)old.add(l==null?null:new LyricsPolicy036Reference.Line(l.time,l.text));assertEquals(LyricsPolicy036Reference.lrc(uri,sync,old),LyricsPolicy.lrc(uri,sync,input));}
 @Test public void randomizedTimestampAndTextEquivalence(){Random r=new Random(37);String[] text={"fixture","\r\n","[01:02]","hello [1:2.03] end","[x:y]","中 文","[１２:３４]","","[01:02:03]","\0"};for(int n=0;n<1800;n++){List<LyricsPolicy.Line> a=new ArrayList<>();long time=r.nextInt(5000000);for(int k=0;k<2+n%7;k++){time+=r.nextInt(1000);a.add(new LyricsPolicy.Line(time,text[r.nextInt(text.length)]));}check(a,n%5);}}
 @Test public void extremeTimesAndZeroPaddingEquivalent(){for(long v:new long[]{0,1,9,10,99,100,999,1000,9999,59999,60000,5999998,5999999,6000000,-1})check(Arrays.asList(new LyricsPolicy.Line(v,"a"),new LyricsPolicy.Line(v+1,"b")),2);}
 @Test public void characterGrammarAndLengthEdgesEquivalent(){for(String s:Arrays.asList("\n[1:2]\n","[1:2.3]","[1:2:3.4]","[1:2.3.4]","x".repeat(4096),"x".repeat(4097),"[".repeat(200)+"1:2]"))check(Arrays.asList(new LyricsPolicy.Line(1,s),new LyricsPolicy.Line(2,"b")),3);}
}
