package com.droidforge.spotifycarbridge;
import org.junit.*;import java.io.*;import java.util.*;import static org.junit.Assert.*;
public class FullScreenLyricsDex010Test {
 static final String ROOT="Lrenamed/Root;";
 static FullScreenLyricsDex.Evidence fixture(){
  FullScreenLyricsDex.Evidence e=new FullScreenLyricsDex.Evidence();
  OnlineLyricsDex.Ctor input=OnlineLyricsDex039Test.ctor("Lrenamed/Input;",OnlineLyricsDex.STR,OnlineLyricsDex.STR,OnlineLyricsDex.STR,ROOT);
  OnlineLyricsDex.Ctor result=OnlineLyricsDex039Test.ctor("Lrenamed/Loaded;",OnlineLyricsDex.STR,ROOT,OnlineLyricsDex.STR);
  OnlineLyricsDex.Ctor wrapper=OnlineLyricsDex039Test.ctor("Lrenamed/Wrapper;",ROOT);
  e.inputs.put(input.method.owner,input);e.results.put(result.method.owner,result);e.wrappers.put(wrapper.method.owner,wrapper);
  e.fullscreenCallers.add("semantic-fullscreen-normal-request");e.requestFields.add(input.fields.get(0).key());
  e.handoffs.add(new FullScreenLyricsDex.Handoff(result.method,OnlineLyricsDex039Test.m("Lrenamed/Mapper;","renamedApply",OnlineLyricsDex.OBJ,OnlineLyricsDex.OBJ),input.fields.get(0),wrapper.fields.get(0)));return e;
 }
 @Test public void renamedTypesAndReorderedFieldNamesBoundByDataFlow(){FullScreenLyricsDex.Plan p=FullScreenLyricsDex.resolve(fixture());assertEquals("Lrenamed/Loaded;",p.model.method.owner);assertEquals("renamed_3",p.model.fields.get(0).name);assertEquals("renamedApply",p.consumer.name);}
 @Test public void duplicateSameEvidenceDoesNotCreateFalseAmbiguity(){FullScreenLyricsDex.Evidence e=fixture();e.handoffs.add(e.handoffs.get(0));assertNotNull(FullScreenLyricsDex.resolve(e));}
 @Test(expected=IllegalStateException.class)public void missingFullscreenAnchorSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.fullscreenCallers.clear();FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void ambiguousFullscreenAnchorSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.fullscreenCallers.add("other");FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void missingRequestUriProvenanceSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.requestFields.clear();FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void imageOrLanguageCannotBeUsedAsUri(){FullScreenLyricsDex.Evidence e=fixture();FullScreenLyricsDex.Handoff h=e.handoffs.get(0);OnlineLyricsDex.Field wrong=e.inputs.values().iterator().next().fields.get(1);e.requestFields.add(wrong.key());e.handoffs.set(0,new FullScreenLyricsDex.Handoff(h.ctor,h.caller,wrong,h.root));FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void unprovenRootWrapperSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.wrappers.clear();FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void inputBranchSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.inputs.values().iterator().next().straight=false;FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void resultBranchSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.results.values().iterator().next().straight=false;FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void wrapperBranchSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.wrappers.values().iterator().next().straight=false;FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void missingFieldBindingSafeFail(){FullScreenLyricsDex.Evidence e=fixture();e.results.values().iterator().next().fields.remove(1);FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalStateException.class)public void sameResultButTwoConsumersIsAmbiguous(){FullScreenLyricsDex.Evidence e=fixture();FullScreenLyricsDex.Handoff h=e.handoffs.get(0);e.handoffs.add(new FullScreenLyricsDex.Handoff(h.ctor,OnlineLyricsDex039Test.m("Lother/Mapper;","apply",OnlineLyricsDex.OBJ,OnlineLyricsDex.OBJ),h.uri,h.root));FullScreenLyricsDex.resolve(e);}
 @Test(expected=IllegalArgumentException.class)public void malformedDexSafeFail(){FullScreenLyricsDex.scanDex(new byte[112],OnlineLyricsDex.resolve(OnlineLyricsDex039Test.fixture()),new FullScreenLyricsDex.Evidence());}
 @Test public void current9202053ActualFullscreenCachePath()throws Exception{String f=System.getenv("SPOTIFY_CURRENT_GOLDEN_APK");Assume.assumeTrue(f!=null&&new File(f).isFile());ResolveStatus nativePlan=SpotifyStructureResolver.resolveApk(new File(f));assertTrue(String.valueOf(nativePlan.detail),nativePlan.isOk());System.out.println("NATIVE_CURRENT_CORE_OK config="+nativePlan.hooks.configuratorClass+" trust="+nativePlan.hooks.trustClass);OnlineLyricsDex.Plan b=OnlineLyricsDex.resolve(OnlineLyricsDex.scan(new File(f)));assertEquals("Lp/c1g0;",b.request.owner);assertEquals("d",b.request.name);FullScreenLyricsDex.Plan p=FullScreenLyricsDex.scan(new File(f),b);assertEquals("Lp/qwf0;",p.model.method.owner);assertEquals("Lp/f3e0;",p.consumer.owner);assertEquals("apply",p.consumer.name);assertEquals(OnlineLyricsDex.STR,p.model.fields.get(0).type);assertEquals(b.root,p.model.fields.get(1).type);System.out.println("FULLSCREEN_CURRENT_9.2.0.2053_OK "+p.consumer.key()+" -> "+p.model.method.key());}
 @Test public void old91941929StillBoundWithoutFixedObfuscatedNames()throws Exception{String f=System.getenv("SPOTIFY_GOLDEN_APK");Assume.assumeTrue(f!=null&&new File(f).isFile());OnlineLyricsDex.Plan b=OnlineLyricsDex.resolve(OnlineLyricsDex.scan(new File(f)));FullScreenLyricsDex.Plan p=FullScreenLyricsDex.scan(new File(f),b);assertEquals("Lp/tze0;",p.model.method.owner);assertEquals("Lp/ua90;",p.consumer.owner);assertEquals(b.root,p.model.fields.get(1).type);}
}
