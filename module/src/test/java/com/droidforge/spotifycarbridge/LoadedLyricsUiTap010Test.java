package com.droidforge.spotifycarbridge;
import org.junit.Test;import java.lang.reflect.Field;import java.util.concurrent.atomic.*;import static org.junit.Assert.*;
public class LoadedLyricsUiTap010Test {
 static final String URI="spotify:track:0123456789ABCDEFGHIJKL";
 static final class Other {final String uri="not used";}
 static final class Ui {final String uri;final Object root;Ui(String u,Object r){uri=u;root=r;}}
 static Field f(String name)throws Exception{Field f=Ui.class.getDeclaredField(name);f.setAccessible(true);return f;}
 @Test public void normalLoadedCacheResultIdentityAndAssociationPreserved()throws Exception{Object root=new Object();Ui ui=new Ui(URI,root);AtomicInteger n=new AtomicInteger();Object out=LoadedLyricsUiTap.after(ui,Ui.class,f("uri"),f("root"),(u,v)->{assertEquals(URI,u);assertSame(root,v);n.incrementAndGet();},s->fail(s));assertSame(ui,out);assertEquals(1,n.get());assertSame(root,ui.root);}
 @Test public void otherMapperBranchNeverInspected()throws Exception{Object untouched=new Object();assertSame(untouched,LoadedLyricsUiTap.after(untouched,Ui.class,f("uri"),f("root"),(u,v)->fail(),s->fail()));}
 @Test public void nullResultUnchanged()throws Exception{assertNull(LoadedLyricsUiTap.after(null,Ui.class,f("uri"),f("root"),(u,v)->fail(),s->fail()));}
 @Test public void invalidTrackCannotBorrowCurrentSession()throws Exception{AtomicInteger rejected=new AtomicInteger();for(String uri:new String[]{null,"",URI+"?x=1","spotify:album:0123456789ABCDEFGHIJKL","https://example.test/art"}){Ui ui=new Ui(uri,new Object());assertSame(ui,LoadedLyricsUiTap.after(ui,Ui.class,f("uri"),f("root"),(u,v)->fail(),s->{assertFalse(s.contains("example"));rejected.incrementAndGet();}));}assertEquals(5,rejected.get());}
 @Test public void nullLoadedBodyIsForwardedForSafeEmpty()throws Exception{Ui ui=new Ui(URI,null);AtomicBoolean called=new AtomicBoolean();assertSame(ui,LoadedLyricsUiTap.after(ui,Ui.class,f("uri"),f("root"),(u,v)->{assertNull(v);called.set(true);},s->fail()));assertTrue(called.get());}
 @Test public void captureFailureNeverChangesNativeUiResult()throws Exception{Ui ui=new Ui(URI,new Object());AtomicReference<String> note=new AtomicReference<>();assertSame(ui,LoadedLyricsUiTap.after(ui,Ui.class,f("uri"),f("root"),(u,v)->{throw new IllegalStateException("test");},note::set));assertTrue(note.get().contains("IllegalStateException"));}
 @Test public void brokenDiagnosticCallbackAlsoIsolated()throws Exception{Ui ui=new Ui("invalid",null);assertSame(ui,LoadedLyricsUiTap.after(ui,Ui.class,f("uri"),f("root"),(u,v)->fail(),s->{throw new AssertionError();}));}
 @Test public void reflectionMismatchLeavesOriginalResultUntouched()throws Exception{Ui ui=new Ui(URI,new Object());AtomicReference<String> note=new AtomicReference<>();Field other=Other.class.getDeclaredField("uri");assertSame(ui,LoadedLyricsUiTap.after(ui,Ui.class,other,f("root"),(u,v)->fail(),note::set));assertNotNull(note.get());}
}
