package com.droidforge.spotifycarbridge;
import android.media.MediaMetadata;import android.media.session.MediaSession;import android.media.session.MediaController;import java.lang.reflect.Method;import java.util.function.Consumer;
/** Spotify-process observer only. Original setter is called exactly once; errors/return untouched. */
final class LyricsSessionDiagnostics {
 static void install(HookGroup036.Installer installer,Consumer<String> sink)throws Exception{
  Consumer<String> log=SafeLog.wrap(sink);LyricsDiagnosticGate gate=new LyricsDiagnosticGate(log);Method setter=MediaSession.class.getDeclaredMethod("setMetadata",MediaMetadata.class);
  HookGroup036 group=new HookGroup036(installer);try{group.add(setter,chain->{
   MediaSession session=(MediaSession)chain.getThisObject();MediaMetadata argument=(MediaMetadata)chain.getArg(0);MediaController controller=null;LyricsDiagnosticGate.Ticket ticket=null;
   try{controller=session.getController();if(controller!=null&&"com.spotify.music".equals(controller.getPackageName()))ticket=gate.take(session,"TX",LyricsDiagnosticMetadata.track(argument),LyricsDiagnosticMetadata.cheap(argument));else controller=null;}catch(Throwable ignored){controller=null;}
   Object result;try{result=chain.proceed();}catch(Throwable original){
    try{if(controller!=null){LyricsDiagnosticGate.Ticket failure=gate.take(session,"ERROR",null,original.getClass().getSimpleName());if(failure!=null)log.accept("LYRICS_TX_ERROR "+failure.label()+" originalException="+original.getClass().getSimpleName()+" unchanged=true");}}catch(Throwable ignored){}throw original;
   }
   try{if(ticket!=null&&controller!=null){log.accept("LYRICS_TX_RETURN "+ticket.label()+" setterReturned=true argument "+LyricsDiagnosticMetadata.snapshot(argument)+" nesting=OBSERVER_ARGUMENT_NOT_PREPARE_ACK");
    try{MediaMetadata read=controller.getMetadata();log.accept("LYRICS_ACK "+ticket.label()+" readbackAvailable="+(read!=null)+" sameTrack="+sameTrack(argument,read)+" "+LyricsDiagnosticMetadata.snapshot(read)+" scope=SAME_SESSION_LOCAL_READ_NOT_CAR_CONFIRMATION");}
    catch(Throwable failure){log.accept("LYRICS_ACK "+ticket.label()+" readback=ERROR type="+failure.getClass().getSimpleName());}
   }}catch(Throwable ignored){}return result;
  });group.commit();log.accept("LYRICS_DIAG_SPOTIFY_INSTALLED setterReturn=true localReadback=true noScan=true");}
  catch(Throwable failure){group.rollback();throw new IllegalStateException("Spotify diagnostic binding",failure);}
 }
 private static String sameTrack(MediaMetadata a,MediaMetadata b){String x=LyricsDiagnosticMetadata.track(a),y=LyricsDiagnosticMetadata.track(b);return !CollectionPolicy.track(x)||!CollectionPolicy.track(y)?"UNKNOWN":Boolean.toString(x.equals(y));}
}
