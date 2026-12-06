package com.droidforge.spotifycarbridge;
import org.junit.Test;
import static org.junit.Assert.*;
public class FeatureReflectionTest {
    static class Single { String a; static String ignored; public static void first(Single a,String b) {} public void second(Integer v,String s) {} }
    static class Ambiguous { String a,b; public static void first(Ambiguous a,String b) {} public static void second(Ambiguous a,String b) {} }
    @Test public void oneFieldOnly() throws Exception { assertEquals("a",CarPlusModeBridge.uniqueField(Single.class,String.class).getName()); }
    @Test(expected=IllegalStateException.class) public void ambiguousFieldRejects() throws Exception { CarPlusModeBridge.uniqueField(Ambiguous.class,String.class); }
    @Test public void oneStaticSignatureOnly() throws Exception { assertEquals("first",CarPlusModeBridge.uniqueMethod(Single.class,true,void.class,Single.class,String.class).getName()); }
    @Test(expected=IllegalStateException.class) public void ambiguousMethodsReject() throws Exception { CarPlusModeBridge.uniqueMethod(Ambiguous.class,true,void.class,Ambiguous.class,String.class); }
    @Test(expected=NoSuchMethodException.class) public void absentMethodRejects() throws Exception { CarPlusModeBridge.uniqueMethod(Single.class,false,void.class,Single.class,String.class); }
}
