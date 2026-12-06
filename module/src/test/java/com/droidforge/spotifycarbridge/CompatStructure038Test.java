package com.droidforge.spotifycarbridge;
import org.junit.*;import static org.junit.Assert.*;import java.util.*;
public class CompatStructure038Test {
 static final String TASK=CarPlusCompatDex.APPS.replace(";","$renamedTask;"),COL=CarPlusCompatDex.APPS.replace(";","$renumbered99;");
 static CarPlusCompatDex.Result fixture(){CarPlusCompatDex.Result r=new CarPlusCompatDex.Result();CarPlusCompatDex.ClassInfo apps=new CarPlusCompatDex.ClassInfo(CarPlusCompatDex.APPS);CarPlusCompatDex.MethodRef f=new CarPlusCompatDex.MethodRef(CarPlusCompatDex.APPS,"anyFunnel",CarPlusCompatDex.OBJ,Arrays.asList(CarPlusCompatDex.APPS,CarPlusCompatDex.LIST,CarPlusCompatDex.CONT),8);apps.methods.add(f);r.classes.put(apps.owner,apps);CarPlusCompatDex.ClassInfo c=collector(COL);c.methods.get(0).created.add(TASK);r.classes.put(c.owner,c);CarPlusCompatDex.ClassInfo t=new CarPlusCompatDex.ClassInfo(TASK);CarPlusCompatDex.MethodRef m=new CarPlusCompatDex.MethodRef(TASK,"anySuspend",CarPlusCompatDex.OBJ,Collections.singletonList(CarPlusCompatDex.OBJ),0);m.calls.add(f.key());t.methods.add(m);r.classes.put(t.owner,t);return r;}
 static CarPlusCompatDex.ClassInfo collector(String name){CarPlusCompatDex.ClassInfo c=new CarPlusCompatDex.ClassInfo(name);c.interfaces.add("Lkotlinx/coroutines/flow/FlowCollector;");c.fields.add(new CarPlusCompatDex.FieldRef(name,"renamedCapture",CarPlusCompatDex.APPS));c.methods.add(new CarPlusCompatDex.MethodRef(name,"renamedEmit",CarPlusCompatDex.OBJ,Arrays.asList(CarPlusCompatDex.LIST,CarPlusCompatDex.CONT),0));return c;}
 @Test public void innerClassAndMethodRenameUseCallRelation(){assertEquals(COL,fixture().collector().owner);assertEquals("renamedEmit",fixture().collector().name);assertEquals("anyFunnel",fixture().funnel().name);}
 @Test public void directFunnelRelationAlsoWorks(){CarPlusCompatDex.Result r=fixture();CarPlusCompatDex.MethodRef m=r.classes.get(COL).methods.get(0);m.created.clear();m.calls.add(r.funnel().key());assertNotNull(r.collector());}
 @Test(expected=IllegalStateException.class) public void duplicateLinkedCollectorsReject(){CarPlusCompatDex.Result r=fixture();CarPlusCompatDex.ClassInfo c=collector(COL+"other");c.methods.get(0).created.add(TASK);r.classes.put(c.owner,c);r.collector();}
 @Test(expected=IllegalStateException.class) public void duplicateFunnelRejects(){CarPlusCompatDex.Result r=fixture();CarPlusCompatDex.MethodRef f=r.funnel();r.classes.get(CarPlusCompatDex.APPS).methods.add(new CarPlusCompatDex.MethodRef(f.owner,"second",f.ret,f.args,8));r.collector();}
 @Test public void missingCallRelationDoesNotGuess(){CarPlusCompatDex.Result r=fixture();r.classes.get(TASK).methods.get(0).calls.clear();assertNull(r.collector());}
 @Test public void wrongCapturedOwnerRejects(){CarPlusCompatDex.Result r=fixture();r.classes.get(COL).fields.clear();assertNull(r.collector());}
 @Test public void wrongInterfaceRejects(){CarPlusCompatDex.Result r=fixture();r.classes.get(COL).interfaces.clear();assertNull(r.collector());}
 @Test public void unrelatedTypedCollectorNotHooked(){CarPlusCompatDex.Result r=fixture();CarPlusCompatDex.ClassInfo other=collector(COL+"other");r.classes.put(other.owner,other);assertEquals(COL,r.collector().owner);}
 @Test(expected=IllegalArgumentException.class) public void truncatedDexRejects(){CarPlusCompatDex.scanDex(new byte[20],new CarPlusCompatDex.Result());}
 @Test(expected=IllegalArgumentException.class) public void oversizedTableCountRejects(){byte[] b=new byte[112];b[0]='d';b[1]='e';b[2]='x';b[3]='\n';java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(56,Integer.MAX_VALUE);CarPlusCompatDex.scanDex(b,new CarPlusCompatDex.Result());}
 public static class Cont {}
 public static class Apps {public static Object renamed(Apps a,List<?> l,Cont c){return null;}public static String noise(Apps a,List<?> l,Cont c){return "";}}
 public static class Ambiguous {public static Object first(Ambiguous a,List<?> l,Cont c){return null;}public static Object second(Ambiguous a,List<?> l,Cont c){return null;}}
 public static class Collector implements kotlinx.coroutines.flow.FlowCollector {Apps capture;public Object renamed(List<KotlinCopyPlan038Test.Renamed> l,Cont c){return null;}}
 public static class Wrong implements kotlinx.coroutines.flow.FlowCollector {Apps capture;public Object renamed(List<String> l,Cont c){return null;}}
 @Test public void reflectedFunnelNotNameDependent()throws Exception{assertEquals("renamed",CarPlusMethodShapes.funnel(Apps.class,Cont.class).getName());}
 @Test(expected=IllegalStateException.class) public void reflectedFunnelAmbiguityRejects()throws Exception{CarPlusMethodShapes.funnel(Ambiguous.class,Cont.class);}
 @Test public void reflectedCollectorChecksActualGenericIdentity()throws Exception{assertEquals("renamed",CarPlusMethodShapes.typedCollector(Collector.class,Apps.class,KotlinCopyPlan038Test.Renamed.class,Cont.class,true).getName());}
 @Test(expected=IllegalStateException.class) public void wrongGenericIdentityNotAccepted()throws Exception{CarPlusMethodShapes.typedCollector(Wrong.class,Apps.class,KotlinCopyPlan038Test.Renamed.class,Cont.class,true);}

 public static class Options {}
 public static class BaseCb {public void onChildrenLoaded(String parent,List<?> list){}public void onChildrenLoaded(String parent,List<?> list,Options options){}}
 public static class RealCb extends BaseCb {public void renamedPrivateHelper(String p,List<?> l,Options o){}@Override public void onChildrenLoaded(String p,List<?> l){}@Override public void onChildrenLoaded(String p,List<?> l,Options o){}}
 @Test public void publicChildrenOverrideNotConfusedWithSameShapeHelper()throws Exception{assertEquals("onChildrenLoaded",CarPlusMethodShapes.override(RealCb.class,BaseCb.class,"onChildrenLoaded",void.class,String.class,List.class,Options.class).getName());}
 @Test public void noOptionsChildrenCallbackAlsoBound()throws Exception{assertEquals(2,CarPlusMethodShapes.override(RealCb.class,BaseCb.class,"onChildrenLoaded",void.class,String.class,List.class).getParameterCount());}
 @Test(expected=IllegalStateException.class) public void unrelatedCallbackTypeRejects()throws Exception{CarPlusMethodShapes.override(Collector.class,BaseCb.class,"onChildrenLoaded",void.class,String.class,List.class);}
 @Test(expected=IllegalStateException.class) public void wrongOverrideReturnRejects()throws Exception{CarPlusMethodShapes.override(RealCb.class,BaseCb.class,"onChildrenLoaded",Object.class,String.class,List.class);}
}
