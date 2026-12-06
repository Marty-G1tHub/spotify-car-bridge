package com.droidforge.spotifycarbridge;
import org.junit.Test;import static org.junit.Assert.*;
public class WeakIdentityRegistryTest {
 @Test public void equalKotlinStyleValuesRemainDistinctInstances(){WeakIdentityRegistry<String> r=new WeakIdentityRegistry<>();String a=new String("same"),b=new String("same");r.put(a,"home");r.put(b,"library");assertEquals("home",r.get(a));assertEquals("library",r.get(b));assertNull(r.get(new String("same")));assertEquals(2,r.keys().size());}
}
