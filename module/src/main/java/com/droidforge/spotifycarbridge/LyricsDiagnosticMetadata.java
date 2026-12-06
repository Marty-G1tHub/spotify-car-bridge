package com.droidforge.spotifycarbridge;
import android.media.MediaMetadata;import android.os.Bundle;import android.os.Parcel;
/** Public Parcelable copy only after cheap change/periodic admission; never walks arbitrary objects. */
final class LyricsDiagnosticMetadata {
 static LyricsDiagnosticShape.Values values(Bundle b){if(b==null)return null;return new LyricsDiagnosticShape.Values(){public boolean has(String k){return b.containsKey(k);}public Object get(String k){return b.get(k);}};}
 static String snapshot(MediaMetadata md){if(md==null)return "metadata=NULL";Parcel p=Parcel.obtain();try{md.writeToParcel(p,0);p.setDataPosition(0);return LyricsDiagnosticShape.describe(values(p.readBundle(MediaMetadata.class.getClassLoader())));}catch(Throwable ignored){return "metadata=UNREADABLE";}finally{p.recycle();}}
 static String track(MediaMetadata md){if(md==null)return null;try{String s=md.getString("com.spotify.music.extra.TRACK_URI");return CollectionPolicy.track(s)?s:md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);}catch(Throwable ignored){return null;}}
 static String cheap(MediaMetadata md){if(md==null)return "NULL";try{return md.containsKey(LyricsPolicy.STATUS)+":"+md.getLong(LyricsPolicy.STATUS)+":"+md.containsKey(LyricsPolicy.WHOLE)+":"+length(md.getString(LyricsPolicy.WHOLE))+":"+md.containsKey(LyricsPolicy.LINE)+":"+length(md.getString(LyricsPolicy.LINE));}catch(Throwable ignored){return "UNREADABLE";}}
 private static int length(String s){return s==null?-1:s.length();}
}
