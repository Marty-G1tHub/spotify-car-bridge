package com.droidforge.spotifycarbridge;
import org.junit.Test;
import static org.junit.Assert.*;
import java.lang.ref.Reference;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class Audit037Test {
 static final class EqualObject { public boolean equals(Object o){return o instanceof EqualObject;}public int hashCode(){return 1;} }
 @Test public void replacementRevokesOldCallback(){CallbackBindings b=new CallbackBindings();Object s=new Object(),a=new Object(),c=new Object();assertTrue(b.bind(s,a));assertTrue(b.bind(s,c));assertNull(b.session(a));assertSame(s,b.session(c));assertEquals(1,b.size());}
 @Test public void nullCallbackUnregisters(){CallbackBindings b=new CallbackBindings();Object s=new Object(),c=new Object();b.bind(s,c);assertTrue(b.bind(s,null));assertFalse(b.armed(s));assertNull(b.session(c));assertEquals(0,b.size());}
 @Test public void releaseRevokes(){CallbackBindings b=new CallbackBindings();Object s=new Object(),c=new Object();b.bind(s,c);b.unbind(s);b.unbind(s);assertNull(b.session(c));assertEquals(0,b.size());}
 @Test public void callbackIdentityNotEquality(){CallbackBindings b=new CallbackBindings();Object s=new EqualObject(),t=new EqualObject(),a=new EqualObject(),c=new EqualObject();assertTrue(b.bind(s,a));assertTrue(b.bind(t,c));assertSame(s,b.session(a));assertSame(t,b.session(c));}
 @Test public void sharedCallbackDisarmsBoth(){CallbackBindings b=new CallbackBindings();Object s=new Object(),t=new Object(),c=new Object();assertTrue(b.bind(s,c));assertFalse(b.bind(t,c));assertFalse(b.armed(s));assertFalse(b.armed(t));assertNull(b.session(c));}
 @Test public void thirdSharedCallbackCannotRearm(){CallbackBindings b=new CallbackBindings();Object s=new Object(),t=new Object(),u=new Object(),c=new Object();b.bind(s,c);b.bind(t,c);assertFalse(b.bind(u,c));assertFalse(b.armed(s));assertFalse(b.armed(t));assertFalse(b.armed(u));assertNull(b.session(c));}
 @Test public void realUnregisterRestoresUniqueBinding(){CallbackBindings b=new CallbackBindings();Object s=new Object(),t=new Object(),c=new Object();b.bind(s,c);b.bind(t,c);b.unbind(t);assertTrue(b.armed(s));assertSame(s,b.session(c));}
 @Test public void clearedWeakCallbackIsPruned()throws Exception{CallbackBindings b=new CallbackBindings();Object s=new Object();b.bind(s,new Object());Field f=CallbackBindings.class.getDeclaredField("entries");f.setAccessible(true);Object entry=((List<?>)f.get(b)).get(0);Field ref=entry.getClass().getDeclaredField("callback");ref.setAccessible(true);((Reference<?>)ref.get(entry)).clear();assertEquals(0,b.size());assertFalse(b.armed(s));}
 @Test public void nullNotificationTagIsNotLiteralNull(){assertNotEquals(new NotificationKey(null,1),new NotificationKey("null",1));Map<NotificationKey,Integer> m=new HashMap<>();m.put(new NotificationKey(null,1),1);m.put(new NotificationKey("null",1),2);assertEquals(2,m.size());assertEquals(Integer.valueOf(1),m.remove(new NotificationKey(null,1)));assertEquals(1,m.size());}
 @Test public void notificationTagAndIdBothParticipate(){assertEquals(new NotificationKey("a",1),new NotificationKey("a",1));assertEquals(new NotificationKey("a",1).hashCode(),new NotificationKey("a",1).hashCode());assertNotEquals(new NotificationKey("a",1),new NotificationKey("a",2));assertNotEquals(new NotificationKey("a",1),new NotificationKey("b",1));}
 @Test public void dispatchedOldTimeoutCannotFailNewCommand(){GenerationGate g=new GenerationGate();CollectionTransition t=new CollectionTransition(0);assertTrue(t.begin(true));long old=g.advance();assertTrue(t.nativeState(1));g.advance();assertTrue(t.begin(false));long next=g.advance();if(g.current(old))t.fail();assertTrue(t.valid());assertTrue(t.waiting());assertTrue(g.current(next));}
 @Test public void cancelInvalidatesTimeout(){GenerationGate g=new GenerationGate();long old=g.advance();g.advance();assertFalse(g.current(old));}
 @Test public void refreshBurstHasSinglePendingMessage(){RefreshGate g=new RefreshGate();assertTrue(g.request());for(int i=0;i<10000;i++)assertFalse(g.request());g.taken();assertTrue(g.request());}
 @Test public void failedEnqueueAllowsRetry(){RefreshGate g=new RefreshGate();assertTrue(g.request());g.taken();assertTrue(g.request());}
 @Test public void concurrentRefreshHasOneWinner()throws Exception{RefreshGate g=new RefreshGate();AtomicInteger n=new AtomicInteger();ExecutorService e=Executors.newFixedThreadPool(8);try{List<Future<?>> f=new ArrayList<>();for(int i=0;i<100;i++)f.add(e.submit(()->{if(g.request())n.incrementAndGet();}));for(Future<?> x:f)x.get();assertEquals(1,n.get());}finally{e.shutdownNow();}}
 @Test public void stagedHooksInactiveUntilCommit(){HookState s=new HookState();assertFalse(s.active());s.commit();assertTrue(s.active());s.close();assertFalse(s.active());}
 @Test(expected=IllegalStateException.class) public void rolledBackHooksCannotCommit(){HookState s=new HookState();s.close();s.commit();}
 @Test(expected=IllegalStateException.class) public void rolledBackHooksCannotAdd(){HookState s=new HookState();s.close();s.checkOpen();}
 @Test public void registryRemoveUsesIdentity(){WeakIdentityRegistry<Integer> r=new WeakIdentityRegistry<>();Object a=new EqualObject(),b=new EqualObject();r.put(a,1);r.put(b,2);r.remove(a);assertNull(r.get(a));assertEquals(Integer.valueOf(2),r.get(b));}
 @Test public void diagnosticFailureNeverEscapes(){AtomicInteger n=new AtomicInteger();SafeLog.wrap(x->{n.incrementAndGet();throw new IllegalStateException();}).accept("no private data");assertEquals(1,n.get());}
 @Test public void trackValidatorExactlyMatchesPreviousGrammar(){Random r=new Random(37);String chars="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_:- /\n中";assertFalse(CollectionPolicy.track(null));for(int n=0;n<12000;n++){int len=n%3==0?22:r.nextInt(45);StringBuilder b=new StringBuilder(n%7==0?"SPOTIFY:TRACK:":"spotify:track:");for(int i=0;i<len;i++)b.append(chars.charAt(r.nextInt(chars.length())));String value=b.toString();assertEquals(value,value.matches("spotify:track:[A-Za-z0-9]{22}"),CollectionPolicy.track(value));}assertTrue(CollectionPolicy.track("spotify:track:0123456789ABCDEFGHIJKL"));}
}
