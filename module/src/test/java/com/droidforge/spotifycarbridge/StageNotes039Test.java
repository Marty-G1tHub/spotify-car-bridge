package com.droidforge.spotifycarbridge;
import org.junit.Test;import static org.junit.Assert.*;import java.util.concurrent.*;
public class StageNotes039Test {
 @Test public void busySuccessDoesNotEatFailure(){StageNotes n=new StageNotes(2,"HIT","MISS");assertTrue(n.allow("HIT"));assertTrue(n.allow("HIT"));assertFalse(n.allow("HIT"));assertTrue(n.allow("MISS"));}
 @Test public void unknownStagesCannotGrowMap(){StageNotes n=new StageNotes(1,"HIT");for(int i=0;i<10000;i++)assertFalse(n.allow("unknown"+i));assertTrue(n.allow("HIT"));assertFalse(n.allow("HIT"));}
 @Test public void concurrentBudgetIsBounded()throws Exception{StageNotes n=new StageNotes(8,"A");java.util.concurrent.atomic.AtomicInteger hits=new java.util.concurrent.atomic.AtomicInteger();ExecutorService e=Executors.newFixedThreadPool(4);for(int i=0;i<100;i++)e.submit(()->{if(n.allow("A"))hits.incrementAndGet();});e.shutdown();assertTrue(e.awaitTermination(5,TimeUnit.SECONDS));assertEquals(8,hits.get());}
 @Test(expected=IllegalArgumentException.class) public void rejectUnboundedLane(){new StageNotes(100,"X");}
}
