package com.droidforge.spotifycarbridge;
import org.junit.Test;
import java.lang.reflect.Constructor;
import java.util.*;
import static org.junit.Assert.*;

public class HomeConfigShapeTest {
 static class Matcher {final List a,b;final int flags;Matcher(List a,List b,int flags){this.a=a;this.b=b;this.flags=flags;}}
 static class Limits {final int flags;Limits(int flags){this.flags=flags;}}
 static class Titles {final String title;Titles(String title){this.title=title;}}
 static class LimitsFloat {LimitsFloat(float flags){}}
 static class TitlesInt {TitlesInt(int title){}}
 static class Actual {
  final String pkg;final Matcher home,library,browse,extra,favorites,recent;final Map fallback;final int head,max,flags;final Limits limits;final List chart;final Titles titles;
  Actual(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,Limits limits,List chart,Matcher favorites,Matcher recent,Titles titles,int flags){
   this.pkg=pkg;this.home=a;this.library=b;this.browse=c;this.extra=d;this.fallback=fallback;this.head=head;this.max=max;this.limits=limits;this.chart=chart;this.favorites=favorites;this.recent=recent;this.titles=titles;this.flags=flags;
  }
 }
 /** Car+ 17.33.1 exact layout: limits removed, List shifts to index 8, titles to 11, flags to 12. */
 static class Actual13 {
  final String pkg;final Matcher home,library,browse,extra,favorites,recent;final Map fallback;final int head,max,flags;final List chart;final Titles titles;
  Actual13(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,List chart,Matcher favorites,Matcher recent,Titles titles,int flags){
   this.pkg=pkg;this.home=a;this.library=b;this.browse=c;this.extra=d;this.fallback=fallback;this.head=head;this.max=max;this.chart=chart;this.favorites=favorites;this.recent=recent;this.titles=titles;this.flags=flags;
  }
 }
 static class Wrong {Wrong(String pkg,String a,String b,String c,String d,Map fallback,int head,int max,Limits limits,List chart,String favorites,String recent,Titles titles,int flags){}}
 static class Wrong13 {Wrong13(String pkg,String a,String b,String c,String d,Map fallback,int head,int max,List chart,String favorites,String recent,Titles titles,int flags){}}
 static class Wrong13Titles {Wrong13Titles(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,List chart,Matcher favorites,Matcher recent,TitlesInt titles,int flags){}}
 static class Wrong14Limits {Wrong14Limits(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,LimitsFloat limits,List chart,Matcher favorites,Matcher recent,Titles titles,int flags){}}
 static class Arg12 {Arg12(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,List chart,Matcher favorites,Matcher recent,Titles titles){}}
 static class Arg15 {Arg15(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,Limits limits,List chart,Matcher favorites,Matcher recent,Titles titles,int flags,int extra){}}
 /** 13-arg look-alike that still has a limits-like object at index 8 instead of List. */
 static class Arg13LimitsInPlace {Arg13LimitsInPlace(String pkg,Matcher a,Matcher b,Matcher c,Matcher d,Map fallback,int head,int max,Limits limits,Matcher favorites,Matcher recent,Titles titles,int flags){}}
 static class Vm14 {String ignored;static Limits unused;Actual u;}
 static class Vm13 {Actual13 u;}
 static class VmNone {String u;}
 static class VmAmbiguous {Actual a;Actual13 b;}
 static class VmMalformed {Wrong u;Arg12 v;Arg15 w;}

 static Constructor<?> ctor(Class<?> type){return type.getDeclaredConstructors()[0];}
 static List<SpotifyTreePolicy.Node> wrappedRoots(){
  return Arrays.asList(
   new SpotifyTreePolicy.Node("com.oplus.ocar---spotify:home",true,false),
   new SpotifyTreePolicy.Node("com.oplus.ocar---spotify:collection",true,false),
   new SpotifyTreePolicy.Node("com.oplus.ocar---spotify:browse",true,false),
   new SpotifyTreePolicy.Node("com.oplus.ocar---spotify:recently-played",true,false)
  );
 }
 static Set<String> ids(Matcher m){return m==null?null:new HashSet<>(m.b);}

 @Test public void exactHomeColumnConstructorBindsWithoutNames(){assertTrue(CarPlusTreeBridge.configShape(ctor(Actual.class)));}
 @Test public void lookAlikeWithoutMatcherContractRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Wrong.class)));}

 @Test public void exactThirteenArgConstructorBindsWithoutNames(){
  assertTrue(CarPlusTreeBridge.configShape(ctor(Actual13.class)));
  CarPlusTreeBridge.HomeConfigShape shape=CarPlusTreeBridge.HomeConfigShape.resolve(ctor(Actual13.class));
  assertNotNull(shape);assertEquals(13,shape.arity);assertFalse(shape.hasLimits());assertNull(shape.limits);
 }
 @Test public void thirteenArgLookAlikeWithoutMatcherContractRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Wrong13.class)));}
 @Test public void thirteenArgLookAlikeWithoutTitlesContractRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Wrong13Titles.class)));}
 @Test public void fourteenArgLookAlikeWithoutLimitsContractRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Wrong14Limits.class)));}
 @Test public void twelveArgConstructorRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Arg12.class)));}
 @Test public void fifteenArgConstructorRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Arg15.class)));}
 @Test public void thirteenArgWithLimitsObjectInsteadOfListRejected(){assertFalse(CarPlusTreeBridge.configShape(ctor(Arg13LimitsInPlace.class)));}

 @Test public void fourteenArgFieldExtractionUsesOriginalIndexes(){
  CarPlusTreeBridge.HomeConfigShape shape=CarPlusTreeBridge.HomeConfigShape.resolve(ctor(Actual.class));
  assertNotNull(shape);assertEquals(14,shape.arity);assertTrue(shape.hasLimits());
  Class<?>[] t=shape.config.getParameterTypes();
  assertEquals(String.class,t[0]);assertEquals(Matcher.class,t[1]);assertEquals(Matcher.class,t[4]);
  assertEquals(Map.class,t[5]);assertEquals(int.class,t[6]);assertEquals(int.class,t[7]);
  assertEquals(Limits.class,t[8]);assertEquals(List.class,t[9]);
  assertEquals(Matcher.class,t[10]);assertEquals(Matcher.class,t[11]);
  assertEquals(Titles.class,t[12]);assertEquals(int.class,t[13]);
  assertEquals(Limits.class,shape.limits.getDeclaringClass());
  assertEquals(Titles.class,shape.titles.getDeclaringClass());
  assertEquals(Matcher.class,shape.matcher.getDeclaringClass());
 }

 @Test public void thirteenArgFieldExtractionUsesShiftedIndexes(){
  CarPlusTreeBridge.HomeConfigShape shape=CarPlusTreeBridge.HomeConfigShape.resolve(ctor(Actual13.class));
  assertNotNull(shape);assertEquals(13,shape.arity);assertFalse(shape.hasLimits());assertNull(shape.limits);
  Class<?>[] t=shape.config.getParameterTypes();
  assertEquals(String.class,t[0]);assertEquals(Matcher.class,t[1]);assertEquals(Matcher.class,t[4]);
  assertEquals(Map.class,t[5]);assertEquals(int.class,t[6]);assertEquals(int.class,t[7]);
  assertEquals(List.class,t[8]);
  assertEquals(Matcher.class,t[9]);assertEquals(Matcher.class,t[10]);
  assertEquals(Titles.class,t[11]);assertEquals(int.class,t[12]);
  assertEquals(Titles.class,shape.titles.getDeclaringClass());
  assertEquals(Matcher.class,shape.matcher.getDeclaringClass());
 }

 @Test public void fourteenArgInjectsExactFourMenuIds()throws Exception{
  List<SpotifyTreePolicy.Node> nodes=wrappedRoots();
  assertTrue(SpotifyTreePolicy.homeReady("com.spotify.music",nodes));
  Actual cfg=(Actual)CarPlusTreeBridge.makeConfig(CarPlusTreeBridge.HomeConfigShape.resolve(ctor(Actual.class)),nodes);
  assertEquals("com.spotify.music",cfg.pkg);
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:home"),ids(cfg.home));
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:collection"),ids(cfg.library));
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:browse"),ids(cfg.browse));
  assertNull(cfg.extra);
  assertEquals(Collections.emptyMap(),cfg.fallback);
  assertEquals(8,cfg.head);assertEquals(50,cfg.max);
  assertEquals(0,cfg.limits.flags);
  assertEquals(Collections.emptyList(),cfg.chart);
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:collection:tracks"),ids(cfg.favorites));
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:recently-played"),ids(cfg.recent));
  assertEquals("Spotify 浏览",cfg.titles.title);
  assertEquals(256|512,cfg.flags);
 }

 @Test public void thirteenArgInjectsExactFourMenuIdsWithoutLimits()throws Exception{
  List<SpotifyTreePolicy.Node> nodes=wrappedRoots();
  Actual13 cfg=(Actual13)CarPlusTreeBridge.makeConfig(CarPlusTreeBridge.HomeConfigShape.resolve(ctor(Actual13.class)),nodes);
  assertEquals("com.spotify.music",cfg.pkg);
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:home"),ids(cfg.home));
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:collection"),ids(cfg.library));
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:browse"),ids(cfg.browse));
  assertNull(cfg.extra);
  assertEquals(Collections.emptyMap(),cfg.fallback);
  assertEquals(8,cfg.head);assertEquals(50,cfg.max);
  assertEquals(Collections.emptyList(),cfg.chart);
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:collection:tracks"),ids(cfg.favorites));
  assertEquals(Collections.singleton("com.oplus.ocar---spotify:recently-played"),ids(cfg.recent));
  assertEquals("Spotify 浏览",cfg.titles.title);
  assertEquals(256|512,cfg.flags);
 }

 @Test public void bindUniqueFourteenArgViewModelField()throws Exception{
  CarPlusTreeBridge.HomeConfigBinding bound=CarPlusTreeBridge.HomeConfigBinding.on(Vm14.class);
  assertEquals("u",bound.field.getName());
  assertEquals(Actual.class,bound.field.getType());
  assertEquals(14,bound.shape.arity);
  assertTrue(bound.shape.hasLimits());
 }

 @Test public void bindUniqueThirteenArgViewModelField()throws Exception{
  CarPlusTreeBridge.HomeConfigBinding bound=CarPlusTreeBridge.HomeConfigBinding.on(Vm13.class);
  assertEquals("u",bound.field.getName());
  assertEquals(Actual13.class,bound.field.getType());
  assertEquals(13,bound.shape.arity);
  assertFalse(bound.shape.hasLimits());
 }

 @Test public void missingShapeFailsClosedWithNoSuchField(){
  try{CarPlusTreeBridge.HomeConfigBinding.on(VmNone.class);fail("expected NoSuchFieldException");}
  catch(NoSuchFieldException e){assertEquals("home config shape",e.getMessage());}
  catch(Exception e){fail(e.getClass().getName());}
 }

 @Test public void malformedOnlyConstructorsFailClosedWithNoSuchField(){
  try{CarPlusTreeBridge.HomeConfigBinding.on(VmMalformed.class);fail("expected NoSuchFieldException");}
  catch(NoSuchFieldException e){assertEquals("home config shape",e.getMessage());}
  catch(Exception e){fail(e.getClass().getName());}
 }

 @Test public void bothShapesOnOneViewModelAreAmbiguous(){
  try{CarPlusTreeBridge.HomeConfigBinding.on(VmAmbiguous.class);fail("expected IllegalStateException");}
  catch(IllegalStateException e){assertEquals("home config ambiguous",e.getMessage());}
  catch(Exception e){fail(e.getClass().getName());}
 }

 @Test public void eachExactShapeIsUniqueOnItsOwnType(){
  assertEquals(1,countShapes(Actual.class));
  assertEquals(1,countShapes(Actual13.class));
  assertEquals(0,countShapes(Wrong.class));
  assertEquals(0,countShapes(Arg12.class));
  assertEquals(0,countShapes(Arg15.class));
 }

 static int countShapes(Class<?> type){
  int n=0;for(Constructor<?> c:type.getDeclaredConstructors())if(CarPlusTreeBridge.configShape(c))n++;return n;
 }
}
