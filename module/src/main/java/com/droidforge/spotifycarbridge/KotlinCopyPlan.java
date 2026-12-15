package com.droidforge.spotifycarbridge;
import java.lang.reflect.*;
import java.util.*;

/** Full-field Kotlin data copy, linked by DEX getter identity rather than constructor/field order. */
final class KotlinCopyPlan {
 final Class<?> type;final Method[] components;final Method copy;final Map<String,Integer> semantic;final Constructor<?> defaults;final Map<String,Method> readers;
 private KotlinCopyPlan(Class<?> t,Method[] c,Method m,Map<String,Integer>s,Constructor<?> d,Map<String,Method> r){type=t;components=c;copy=m;semantic=Collections.unmodifiableMap(s);defaults=d;readers=Collections.unmodifiableMap(r);}
 static KotlinCopyPlan bind(Class<?> type,CarPlusCompatDex.ClassInfo info)throws Exception {
  if(info==null)throw new IllegalStateException("model missing");Map<Integer,String> components=new HashMap<>();Map<String,String> getters=new HashMap<>();Set<String> fields=new HashSet<>();
  for(CarPlusCompatDex.FieldRef f:info.fields)if(!fields.add(f.name))throw new IllegalStateException("model duplicate field identity");
  for(CarPlusCompatDex.MethodRef m:info.methods)if(m.getterField!=null){if(m.name.matches("component[1-9][0-9]*")){int n=Integer.parseInt(m.name.substring(9));if(components.put(n,m.getterField)!=null)throw new IllegalStateException("model component ambiguous");}if(m.name.startsWith("get")&&getters.put(m.name,m.getterField)!=null)throw new IllegalStateException("model getter ambiguous");}
  if(components.size()<3||components.size()>64||!new HashSet<>(components.values()).equals(fields)||components.size()!=fields.size())throw new IllegalStateException("model fields not completely covered");
  for(CarPlusCompatDex.FieldRef f:info.fields){Field runtime=type.getDeclaredField(f.name);if(Modifier.isStatic(runtime.getModifiers())||!descriptor(runtime.getType()).equals(f.type))throw new IllegalStateException("runtime/dex model field mismatch");}
  KotlinCopyPlan plan=bind(type,components,getters,fields.size());
  List<String> args=new ArrayList<>();for(Method m:plan.components)args.add(descriptor(m.getReturnType()));
  String constructor=new CarPlusCompatDex.MethodRef(info.owner,"<init>","V",args,0).key();
  List<CarPlusCompatDex.MethodRef> copies=new ArrayList<>();for(CarPlusCompatDex.MethodRef m:info.methods)if(!m.stat()&&m.ret.equals(info.owner)&&m.args.equals(args)&&m.created.contains(info.owner)&&m.calls.contains(constructor))copies.add(m);
  CarPlusCompatDex.MethodRef proved=CarPlusCompatDex.unique(copies,"model full-copy constructor relation");if(proved==null||!proved.name.equals(plan.copy.getName()))throw new IllegalStateException("model copy relation not proven");return plan;
 }
 /** Re-binds a cached model coordinate set with full fail-closed reflection verification. */
 static KotlinCopyPlan bindCached(Class<?> type,Map<Integer,String> fields,Map<String,String> getters,String expectedCopyName)throws Exception {
  if(fields==null||getters==null||expectedCopyName==null||expectedCopyName.isEmpty())throw new IllegalStateException("cached model incomplete");
  for(String fieldName:fields.values()){
   Field runtime=type.getDeclaredField(fieldName);
   if(Modifier.isStatic(runtime.getModifiers()))throw new IllegalStateException("cached model static field");
  }
  KotlinCopyPlan plan=bind(type,fields,getters,fields.size());
  if(!expectedCopyName.equals(plan.copy.getName()))throw new IllegalStateException("cached model copy method mismatch");
  return plan;
 }
 static Map<Integer,String> extractComponentMap(CarPlusCompatDex.ClassInfo info){
  if(info==null)return null;
  Map<Integer,String> components=new LinkedHashMap<>();
  for(CarPlusCompatDex.MethodRef m:info.methods){
   if(m.getterField!=null&&m.name.matches("component[1-9][0-9]*")){
    int n=Integer.parseInt(m.name.substring(9));
    components.put(n,m.getterField);
   }
  }
  return components.isEmpty()?null:components;
 }
 static Map<String,String> extractGetterMap(CarPlusCompatDex.ClassInfo info){
  if(info==null)return null;
  Map<String,String> getters=new LinkedHashMap<>();
  for(CarPlusCompatDex.MethodRef m:info.methods){
   if(m.getterField!=null&&m.name.startsWith("get")){
    getters.put(m.name,m.getterField);
   }
  }
  return getters.isEmpty()?null:getters;
 }
 // Android-free shape binding is shared by golden and renamed/reordered fixture tests.
 static KotlinCopyPlan bind(Class<?> type,Map<Integer,String> fields,Map<String,String> getters,int expectedCount)throws Exception {
  int n=fields.size();if(n<3||n>64||n!=expectedCount||new HashSet<>(fields.values()).size()!=n)throw new IllegalStateException("model component coverage");
  int declared=0;for(Field f:type.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers()))declared++;if(declared!=n)throw new IllegalStateException("runtime model fields changed");
  Method[] parts=new Method[n];Class<?>[] types=new Class<?>[n];Map<String,Integer> map=new HashMap<>();Map<String,Method> readers=new HashMap<>();
  for(int i=0;i<n;i++){if(!fields.containsKey(i+1))throw new IllegalStateException("model component gap");parts[i]=type.getDeclaredMethod("component"+(i+1));if(Modifier.isStatic(parts[i].getModifiers())||parts[i].getReturnType()==void.class)throw new IllegalStateException("model component shape");parts[i].setAccessible(true);types[i]=parts[i].getReturnType();for(Map.Entry<String,String> e:getters.entrySet())if(e.getValue().equals(fields.get(i+1))){Method getter=type.getMethod(e.getKey());if(getter.getReturnType()!=types[i])throw new IllegalStateException("model getter type");map.put(e.getKey(),i);getter.setAccessible(true);readers.put(e.getKey(),getter);}}
  require(map,types,"getAppName",String.class);require(map,types,"getAppPackageName",String.class);require(map,types,"getAppVersion",String.class);require(map,types,"getStatus",int.class);require(map,types,"getLaunchType",int.class);require(map,types,"getLaunchParams",String.class);require(map,types,"getAppType",String.class);
  List<Method> matches=new ArrayList<>();for(Method m:type.getDeclaredMethods())if(!Modifier.isStatic(m.getModifiers())&&m.getReturnType()==type&&Arrays.equals(m.getParameterTypes(),types))matches.add(m);
  Method copy=CarPlusCompatDex.unique(matches,"model full copy");if(copy==null)throw new NoSuchMethodException("model full copy");copy.setAccessible(true);
  Constructor<?> defaults=null;int masks=(n+31)/32;for(Constructor<?> c:type.getDeclaredConstructors()){Class<?>[] a=c.getParameterTypes();if(a.length!=n+masks+1||!a[a.length-1].getName().equals("kotlin.jvm.internal.DefaultConstructorMarker"))continue;boolean valid=true;for(int i=0;i<n;i++)valid&=a[i]==types[i];for(int i=0;i<masks;i++)valid&=a[n+i]==int.class;if(valid){if(defaults!=null)throw new IllegalStateException("model defaults ambiguous");defaults=c;c.setAccessible(true);}}
  return new KotlinCopyPlan(type,parts,copy,map,defaults,readers);
 }
 private static String descriptor(Class<?> t){if(t.isArray())return t.getName().replace('.','/');if(!t.isPrimitive())return "L"+t.getName().replace('.','/')+";";if(t==int.class)return "I";if(t==boolean.class)return "Z";if(t==long.class)return "J";if(t==float.class)return "F";if(t==double.class)return "D";if(t==short.class)return "S";if(t==byte.class)return "B";if(t==char.class)return "C";return "V";}
 private void verifySemantic(Object instance,Object[] a)throws Exception{for(Map.Entry<String,Method> e:readers.entrySet())if(!Objects.deepEquals(e.getValue().invoke(instance),a[semantic.get(e.getKey())]))throw new IllegalStateException("runtime/dex semantic mapping differs");}
 private static void require(Map<String,Integer> m,Class<?>[] t,String key,Class<?> expected){Integer i=m.get(key);if(i==null||t[i]!=expected)throw new IllegalStateException("model semantic getter missing/type: "+key);}
 private static boolean empty(Object o){return o==null||"".equals(o);}
 private Object[] values(Object instance)throws Exception{Object[] a=new Object[components.length];for(int i=0;i<a.length;i++)a[i]=components[i].invoke(instance);return a;}
 private void set(Object[] args,String key,Object value){Integer i=semantic.get(key);if(i==null)throw new IllegalStateException("model semantic not bound: "+key);args[i]=value;}
 private Object get(Object[] args,String key){return args[semantic.get(key)];}
 Object cloneMedia(Object source,String fallback)throws Exception {
  if(!type.isInstance(source))return null;Object[] a=values(source);verifySemantic(source,a);if(!BridgeConfig.SPOTIFY_PACKAGE.equals(get(a,"getAppPackageName")))return null;set(a,"getLaunchType",1);set(a,"getLaunchParams",BridgeConfig.SPOTIFY_LAUNCH_PARAMS);
  if(empty(get(a,"getAppType")))set(a,"getAppType","media");if(empty(get(a,"getAppName")))set(a,"getAppName","Spotify");if(empty(get(a,"getAppVersion")))set(a,"getAppVersion",empty(fallback)?"1":fallback);
  Object out=copy.invoke(source,a);Object[] after=values(out);for(int i=0;i<a.length;i++)if(!Objects.deepEquals(a[i],after[i]))throw new IllegalStateException("model copy verification mismatch");verifySemantic(out,a);return out;
 }
 private static Object zero(Class<?> t){if(!t.isPrimitive())return null;if(t==boolean.class)return false;if(t==long.class)return 0L;if(t==double.class)return 0D;if(t==float.class)return 0F;if(t==byte.class)return (byte)0;if(t==short.class)return (short)0;if(t==char.class)return (char)0;return 0;}
 Object freshSpotify(String version)throws Exception {
  if(defaults==null)return null;int n=components.length,masks=(n+31)/32;Object[] a=new Object[n+masks+1];int[] bits=new int[masks];Arrays.fill(bits,-1);
  for(int i=0;i<n;i++)a[i]=zero(components[i].getReturnType());
  Map<String,Object> wanted=new LinkedHashMap<>();wanted.put("getAppName","Spotify");wanted.put("getAppPackageName",BridgeConfig.SPOTIFY_PACKAGE);wanted.put("getAppVersion",empty(version)?"1":version);wanted.put("getStatus",4);wanted.put("getLaunchType",1);wanted.put("getLaunchParams",BridgeConfig.SPOTIFY_LAUNCH_PARAMS);wanted.put("getAppType","media");wanted.put("getSecondaryAppType","media");wanted.put("getSupportDriveMode",true);wanted.put("getSupportCarPlusMode",true);wanted.put("getSupportCarFusion",true);
  for(Map.Entry<String,Object> e:wanted.entrySet()){Integer i=semantic.get(e.getKey());if(i==null)return null;a[i]=e.getValue();bits[i/32]&=~(1<<(i%32));}
  for(int i=0;i<masks;i++)a[n+i]=bits[i];Object fresh=defaults.newInstance(a);Object[] verified=values(fresh);verifySemantic(fresh,verified);for(Map.Entry<String,Object> e:wanted.entrySet())if(!Objects.equals(verified[semantic.get(e.getKey())],e.getValue()))throw new IllegalStateException("model fresh verification mismatch");return fresh;
 }
}
