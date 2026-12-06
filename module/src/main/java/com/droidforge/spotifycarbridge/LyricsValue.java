package com.droidforge.spotifycarbridge;
import java.util.*;
/** A genuine timed WHOLE value or explicitly unsynchronised LINE text. Never invents timing. */
final class LyricsValue {
 final String whole,line;private LyricsValue(String w,String l){whole=w;line=l;}
 static boolean mayPublish(LyricsValue value,boolean status,boolean whole,boolean line){return value!=null&&!status&&!whole&&!line;}
 static LyricsValue synced(String lrc){return lrc==null?null:new LyricsValue(lrc,null);}
 static LyricsValue loaded(String uri,int sync,int cap,String language,List<LyricsPolicy.Line> lines){
  if(!CollectionPolicy.track(uri)||(cap!=1&&cap!=2)||language==null||language.length()>32||lines==null||lines.isEmpty()||lines.size()>600)return null;
  if(sync==2||sync==3){boolean any=false;for(LyricsPolicy.Line l:lines)if(l!=null&&l.text!=null&&l.text.length()<=4096&&!l.text.trim().isEmpty())any=true;return any?synced(LyricsPolicy.lrc(uri,sync,lines)):null;}
  if(sync!=1)return null;
  StringBuilder text=new StringBuilder();boolean nonblank=false;
  for(LyricsPolicy.Line l:lines){if(l==null||l.text==null||l.text.length()>4096||l.text.indexOf('\0')>=0)return null;String s=l.text.replace('\r',' ').replace('\n',' ');nonblank|=!s.trim().isEmpty();text.append(s).append('\n');if(text.length()>96000)return null;}
  return nonblank?new LyricsValue(null,text.toString()):null;
 }
 public boolean equals(Object other){if(!(other instanceof LyricsValue))return false;LyricsValue o=(LyricsValue)other;return Objects.equals(whole,o.whole)&&Objects.equals(line,o.line);}
 public int hashCode(){return Objects.hash(whole,line);}
}
