package com.droidforge.spotifycarbridge;
import org.junit.*; import static org.junit.Assert.*; import java.io.*;import java.util.*;
public class CarPlusServiceRouteGoldenTest {
 void check(String env)throws Exception {
  String path=System.getenv(env);Assume.assumeTrue(path!=null && new File(path).isFile());
  CarPlusCompatDex.ClassInfo owner=CarPlusCompatDex.scan(new File(path)).classes.get(CarPlusCompatDex.APPS);
  List<String> args=Arrays.asList("Ljava/lang/String;","Ljava/lang/String;","Lcom/oplus/ocar/appmanager/LaunchType;","Lcom/oplus/ocar/carcontrol/LaunchParams;","Lcom/oplus/ocar/appmanager/AppPrimaryCategory;","Z");
  List<CarPlusCompatDex.MethodRef> found=new ArrayList<>();
  for(CarPlusCompatDex.MethodRef m:owner.methods)if(m.stat()&&m.ret.equals("Landroid/content/Intent;")&&m.args.equals(args))found.add(m);
  assertEquals(1,found.size());CarPlusCompatDex.MethodRef route=found.get(0);
  assertTrue(route.calls.contains("Landroid/content/pm/PackageManager;#resolveService["+"Landroid/content/Intent;, I]Landroid/content/pm/ResolveInfo;"));
  boolean builderCalls=false;
  for(CarPlusCompatDex.MethodRef m:owner.methods)if(!m.stat() && m.args.equals(Arrays.asList(CarPlusCompatDex.MODEL)) && m.calls.contains(route.key()))builderCalls=true;
  assertTrue("native app-info builder must consume the route",builderCalls);
 }
 @Test public void old17321ExactBoundary()throws Exception{check("CARPLUS_GOLDEN_APK");}
 @Test public void new17324ExactBoundary()throws Exception{check("CARPLUS_NEW_GOLDEN_APK");}
}
