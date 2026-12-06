package com.droidforge.spotifycarbridge;
import java.util.*;
/** Fixed diagnostic lanes: a chatty success stage cannot consume error/availability evidence. */
final class StageNotes {
 private final Map<String,Integer> counts=new HashMap<>();private final Set<String> allowed;private final int limit;
 StageNotes(int perStage,String...stages){if(perStage<1||perStage>16||stages.length>16)throw new IllegalArgumentException("diagnostic limits");limit=perStage;allowed=new HashSet<>(Arrays.asList(stages));}
 synchronized boolean allow(String stage){if(!allowed.contains(stage))return false;int n=counts.getOrDefault(stage,0);if(n>=limit)return false;counts.put(stage,n+1);return true;}
}
