package com.droidforge.spotifycarbridge;
import java.lang.ref.WeakReference;import java.util.*;import java.util.function.*;
/** Eight weak subjects, fixed lanes and24 probes/lane; subject/generation IDs are PROCESS LOCAL. */
final class LyricsDiagnosticGate {
 private static final List<String> LANES=Arrays.asList("TX","ACK","RX_BROWSER","RX_CENTRAL","ERROR");
 private static final class Slot{final WeakReference<Object> key;final int id;String track;int generation;final Map<String,String> last=new HashMap<>();final Map<String,Long> at=new HashMap<>();Slot(Object k,int id){key=new WeakReference<>(k);this.id=id;}}
 static final class Ticket{final int subject,generation;Ticket(int s,int g){subject=s;generation=g;}String label(){return "subject="+subject+" generation="+generation+" ids=PROCESS_LOCAL";}}
 private final List<Slot> slots=new ArrayList<>();private final Map<String,Integer> counts=new HashMap<>();private final LongSupplier clock;private final Consumer<String> log;private int serial;private boolean full;
 LyricsDiagnosticGate(Consumer<String> log){this(log,()->System.nanoTime()/1000000L);}
 LyricsDiagnosticGate(Consumer<String> log,LongSupplier clock){this.log=SafeLog.wrap(log);this.clock=clock;}
 synchronized Ticket take(Object key,String lane,String track,String shape){
  if(key==null||!LANES.contains(lane))return null;
  slots.removeIf(s->s.key.get()==null);Slot found=null;for(Slot s:slots)if(s.key.get()==key)found=s;
  if(found==null){if(slots.size()>=8){if(!full){full=true;log.accept("LYRICS_DIAG SUBJECT_LIMIT bounded=8");}return null;}found=new Slot(key,++serial);slots.add(found);}
  String safe=CollectionPolicy.track(track)?track:null;if(!Objects.equals(found.track,safe)){found.track=safe;found.generation++;}
  long now=clock.getAsLong();String signature=found.generation+":"+shape;Long before=found.at.get(lane);
  if(signature.equals(found.last.get(lane))&&before!=null&&now>=before&&now-before<30000)return null;
  int count=counts.getOrDefault(lane,0);if(count>=24){if(count==24){counts.put(lane,25);log.accept("LYRICS_DIAG BUDGET lane="+lane+" max=24 furtherSuppressed=true");}return null;}
  counts.put(lane,count+1);found.last.put(lane,signature);found.at.put(lane,now);return new Ticket(found.id,found.generation);
 }
}
