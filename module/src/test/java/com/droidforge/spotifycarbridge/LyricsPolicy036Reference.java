package com.droidforge.spotifycarbridge;
import java.util.*;
/** Transcription of genuine timestamps only. Never creates timing for unsynchronised text. */
final class LyricsPolicy036Reference {
 static final String WHOLE="ucar.media.metadata.LYRICS_WHOLE", STATUS="ucar.media.metadata.LYRICS_STATUS", LINE="ucar.media.metadata.LYRICS_LINE", MARK="com.droidforge.spotifycarbridge.LYRICS_V036";
 static final class Line {final long time;final String text;Line(long t,String s){time=t;text=s;}}
 static String lrc(String uri,int sync,List<Line> lines){
  if(!CollectionPolicy.track(uri)||(sync!=2&&sync!=3)||lines==null||lines.size()<2||lines.size()>600)return null;
  long previous=-1;boolean distinct=false;StringBuilder out=new StringBuilder();
  for(Line line:lines){
   if(line==null||line.time<0||line.time>=100L*60000||line.time<previous||line.text==null||line.text.length()>4096||line.text.indexOf('\0')>=0||line.text.matches("(?s).*\\[\\d+(?::\\d+)+(?:\\.\\d+)?\\].*"))return null;
   if(previous>=0&&line.time>previous)distinct=true;previous=line.time;
   out.append(String.format(Locale.ROOT,"[%02d:%02d.%03d]",line.time/60000,(line.time/1000)%60,line.time%1000));
   out.append(line.text.replace('\r',' ').replace('\n',' ')).append('\n');
   if(out.length()>96000)return null;
  }
  return distinct?out.toString():null;
 }
}
