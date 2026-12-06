package com.droidforge.spotifycarbridge;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class ServiceRoutePolicyTest {
 static final String P="com.spotify.music"; static final int U=1234;
 static ServiceRoutePolicy.Candidate c(String n){return new ServiceRoutePolicy.Candidate(P,n,U,true,true,true,true);}
 static ServiceRoutePolicy.Decision pick(ServiceRoutePolicy.Candidate... c){return ServiceRoutePolicy.select(Arrays.asList(c),U);}
 @Test public void enabledAndDisabled(){assertEquals("New",pick(c("New"),new ServiceRoutePolicy.Candidate(P,"Old",U,false,true,true,true)).selected.name);}
 @Test public void zero(){assertEquals("no_candidate",pick().reason);}
 @Test public void ambiguous(){assertEquals("ambiguous",pick(c("A"),c("B")).reason);}
 @Test public void disabled(){assertNull(pick(new ServiceRoutePolicy.Candidate(P,"A",U,false,true,true,true)).selected);}
 @Test public void disabledApp(){assertNull(pick(new ServiceRoutePolicy.Candidate(P,"A",U,true,false,true,true)).selected);}
 @Test public void notExported(){assertNull(pick(new ServiceRoutePolicy.Candidate(P,"A",U,true,true,false,true)).selected);}
 @Test public void permissionDenied(){assertNull(pick(new ServiceRoutePolicy.Candidate(P,"A",U,true,true,true,false)).selected);}
 @Test public void wrongPackage(){assertNull(pick(new ServiceRoutePolicy.Candidate("other","A",U,true,true,true,true)).selected);}
 @Test public void wrongUid(){assertNull(pick(new ServiceRoutePolicy.Candidate(P,"A",U+1,true,true,true,true)).selected);}
 @Test public void unknownUid(){assertNull(ServiceRoutePolicy.select(Arrays.asList(c("A")),-1).selected);}
 @Test public void nullQuery(){assertEquals("invalid_query",ServiceRoutePolicy.select(null,U).reason);}
 @Test public void malformed(){assertEquals("invalid_query",pick((ServiceRoutePolicy.Candidate)null).reason);}
 @Test public void overLimit(){assertEquals("invalid_query",ServiceRoutePolicy.select(Collections.nCopies(65,c("A")),U).reason);}
 @Test public void atLimitDeduplicated(){assertNotNull(ServiceRoutePolicy.select(Collections.nCopies(64,c("A")),U).selected);}
 @Test public void relativeName(){assertEquals(P+".A",pick(c(".A")).selected.componentName());}
 @Test public void duplicatesSameComponent(){assertNotNull(pick(c(".A"),c(P+".A")).selected);}
 @Test public void blankName(){assertNull(pick(c("")).selected);}
 @Test public void nullName(){assertNull(pick(c(null)).selected);}
 @Test public void slashName(){assertNull(pick(c("bad/name")).selected);}
 @Test public void whitespaceName(){assertNull(pick(c(" A")).selected);}
 @Test public void longName(){assertNull(pick(c(String.join("",Collections.nCopies(513,"A")))).selected);}
 @Test public void arbitraryImplementationNamespace(){assertEquals("vendor.library.AnyService",pick(c("vendor.library.AnyService")).selected.name);}
 @Test public void oldServiceStillSupported(){assertSame(cached,pick(cached).selected);}
 static final ServiceRoutePolicy.Candidate cached=c("OpaqueOldService");
 @Test public void upgradeDoesNotCache(){assertEquals("Old",pick(c("Old")).selected.name);assertEquals("New",pick(c("New")).selected.name);assertNull(pick().selected);}
 @Test public void toggleReevaluated(){assertNotNull(pick(c("A")).selected);assertNull(pick(new ServiceRoutePolicy.Candidate(P,"A",U,false,true,true,true)).selected);assertNotNull(pick(c("A")).selected);}
 @Test public void manifestDefaultEnabled(){assertTrue(ServiceRoutePolicy.enabled(true,0));}
 @Test public void manifestDefaultDisabled(){assertFalse(ServiceRoutePolicy.enabled(false,0));}
 @Test public void enabledOverride(){assertTrue(ServiceRoutePolicy.enabled(false,1));}
 @Test public void disabledOverrides(){for(int x:new int[]{2,3,4,-1,99})assertFalse(ServiceRoutePolicy.enabled(true,x));}
 static boolean call(String pkg,boolean mbs,boolean resolve,String cls,String action,String outPkg,String outAction){return ServiceRoutePolicy.eligibleCall(pkg,mbs,resolve,cls,action,outPkg,outAction);}
 @Test public void spotifyOnly(){assertFalse(call("other",true,true,null,null,null,null));}
 @Test public void mbsOnly(){assertFalse(call(P,false,true,null,null,null,null));}
 @Test public void resolveContractOnly(){assertFalse(call(P,true,false,null,null,null,null));}
 @Test public void explicitConfigPreserved(){assertFalse(call(P,true,true,"Custom",null,null,null));}
 @Test public void differentConfiguredActionPreserved(){assertFalse(call(P,true,true,null,"other",null,null));}
 @Test public void wrongReturnedPackagePreserved(){assertFalse(call(P,true,true,null,null,"other",null));}
 @Test public void wrongReturnedActionPreserved(){assertFalse(call(P,true,true,null,null,P,"other"));}
 @Test public void missingResultMayBeResolved(){assertTrue(call(P,true,true,null,null,null,null));}
 @Test public void standardActionAccepted(){assertTrue(call(P,true,true,null,ServiceRoutePolicy.ACTION,P,ServiceRoutePolicy.ACTION));}
 static class Fixture {static Object renamed(String a,String b,Integer x,Long p,Double c,boolean r){return null;}}
 static class Ambiguous {static Object a(String a,String b,Integer x,Long p,Double c,boolean r){return null;}static Object b(String a,String b,Integer x,Long p,Double c,boolean r){return null;}}
 @Test public void renamedMethodFound()throws Exception{assertEquals("renamed",CarPlusMethodShapes.method(Fixture.class,true,Object.class,String.class,String.class,Integer.class,Long.class,Double.class,boolean.class).getName());}
 @Test(expected=IllegalStateException.class) public void ambiguousMethodRejected()throws Exception{CarPlusMethodShapes.method(Ambiguous.class,true,Object.class,String.class,String.class,Integer.class,Long.class,Double.class,boolean.class);}
 @Test(expected=NoSuchMethodException.class) public void wrongReturnRejected()throws Exception{CarPlusMethodShapes.method(Fixture.class,true,String.class,String.class,String.class,Integer.class,Long.class,Double.class,boolean.class);}
}
