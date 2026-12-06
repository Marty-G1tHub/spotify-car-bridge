package com.droidforge.spotifycarbridge;
import io.github.libxposed.api.XposedInterface;
import org.junit.Test;
import static org.junit.Assert.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.*;
public class HookGroup037Test {
 public static void target(){}
 static class FakeInstaller implements HookGroup036.Installer {
  final List<XposedInterface.Hooker> hooks=new ArrayList<>();final List<Integer> removed=new ArrayList<>();int failAt=-1;
  public XposedInterface.HookHandle add(Executable e,XposedInterface.Hooker h){int id=hooks.size();if(id==failAt)throw new IllegalStateException("injected install failure");hooks.add(h);return new XposedInterface.HookHandle(){public Executable getExecutable(){return e;}public void unhook(){removed.add(id);if(id==1)throw new IllegalStateException("injected unhook failure");}public String getId(){return ""+id;}public XposedInterface.HookHandle replaceHook(XposedInterface.Hooker n){throw new UnsupportedOperationException();}};}
 }
 static XposedInterface.Chain chain(AtomicInteger original){return (XposedInterface.Chain)Proxy.newProxyInstance(HookGroup037Test.class.getClassLoader(),new Class<?>[]{XposedInterface.Chain.class},(p,m,a)->{if(m.getName().equals("proceed")){original.incrementAndGet();return "native";}if(m.getName().equals("getArgs"))return Collections.emptyList();return null;});}
 @Test public void realGroupStagedPassesThroughThenCommits()throws Throwable{FakeInstaller i=new FakeInstaller();HookGroup036 g=new HookGroup036(i);AtomicInteger orig=new AtomicInteger(),custom=new AtomicInteger();g.add(HookGroup037Test.class.getMethod("target"),c->{custom.incrementAndGet();return "adapted";});assertEquals("native",i.hooks.get(0).intercept(chain(orig)));assertEquals(1,orig.get());assertEquals(0,custom.get());g.commit();assertEquals("adapted",i.hooks.get(0).intercept(chain(orig)));assertEquals(1,custom.get());}
 @Test public void rollbackIsReverseBestEffortAndDisablesOrphans()throws Throwable{FakeInstaller i=new FakeInstaller();HookGroup036 g=new HookGroup036(i);for(int n=0;n<3;n++)g.add(HookGroup037Test.class.getMethod("target"),c->"adapted");g.commit();g.rollback();assertEquals(Arrays.asList(2,1,0),i.removed);AtomicInteger orig=new AtomicInteger();assertEquals("native",i.hooks.get(1).intercept(chain(orig)));assertEquals(1,orig.get());g.rollback();assertEquals(3,i.removed.size());}
 @Test public void partialInstallationNeverBecomesActive()throws Throwable{FakeInstaller i=new FakeInstaller();i.failAt=1;HookGroup036 g=new HookGroup036(i);g.add(HookGroup037Test.class.getMethod("target"),c->"adapted");try{g.add(HookGroup037Test.class.getMethod("target"),c->"wrong");fail();}catch(IllegalStateException expected){g.rollback();}assertEquals(Arrays.asList(0),i.removed);assertEquals("native",i.hooks.get(0).intercept(chain(new AtomicInteger())));}
 @Test(expected=IllegalStateException.class) public void dynamicCallbackCannotInstallAfterRollback()throws Exception{HookGroup036 g=new HookGroup036(new FakeInstaller());g.rollback();g.add(HookGroup037Test.class.getMethod("target"),c->null);}
 @Test public void dynamicCallbackCanJoinCommittedGroup()throws Throwable{FakeInstaller i=new FakeInstaller();HookGroup036 g=new HookGroup036(i);g.commit();g.add(HookGroup037Test.class.getMethod("target"),c->"adapted");assertEquals("adapted",i.hooks.get(0).intercept(chain(new AtomicInteger())));}
 @Test public void externalUnhookDoesNotHoldGroupMonitor()throws Exception{java.util.concurrent.atomic.AtomicReference<HookGroup036> ref=new java.util.concurrent.atomic.AtomicReference<>();AtomicBoolean held=new AtomicBoolean(true);HookGroup036 g=new HookGroup036((e,h)->new XposedInterface.HookHandle(){public Executable getExecutable(){return e;}public void unhook(){held.set(Thread.holdsLock(ref.get()));}public String getId(){return "lock-check";}public XposedInterface.HookHandle replaceHook(XposedInterface.Hooker n){throw new UnsupportedOperationException();}});ref.set(g);g.add(HookGroup037Test.class.getMethod("target"),c->null);g.commit();g.rollback();assertFalse(held.get());}
}
