package com.droidforge.spotifycarbridge;
import java.lang.reflect.*;
import java.util.*;
/** Stable type/relationship selection. Never pick the first method after a name lookup fails. */
final class CarPlusMethodShapes {
 static Method funnel(Class<?> apps,Class<?> continuation)throws Exception{return method(apps,true,Object.class,apps,List.class,continuation);}
 static Method typedCollector(Class<?> collector,Class<?> apps,Class<?> info,Class<?> continuation,boolean requireGeneric)throws Exception{
  int captured=0;for(Field f:collector.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&f.getType()==apps)captured++;if(captured!=1)throw new IllegalStateException("collector owner capture");
  boolean flow=false;for(Class<?> c:collector.getInterfaces())if(c.getName().equals("kotlinx.coroutines.flow.FlowCollector"))flow=true;if(!flow)throw new IllegalStateException("collector interface");
  Method m=method(collector,false,Object.class,List.class,continuation);
  if(requireGeneric){Type t=m.getGenericParameterTypes()[0];if(!(t instanceof ParameterizedType)||!Arrays.equals(((ParameterizedType)t).getActualTypeArguments(),new Type[]{info}))throw new IllegalStateException("collector generic model identity unavailable; awaiting dex proof");}
  return m;
 }
 static Method override(Class<?> child,Class<?> base,String name,Class<?> returns,Class<?>...args)throws Exception{
  if(!base.isAssignableFrom(child))throw new IllegalStateException("callback base identity");
  Method contract=base.getMethod(name,args),actual=child.getDeclaredMethod(contract.getName(),contract.getParameterTypes());
  if(contract.getReturnType()!=returns||Modifier.isStatic(actual.getModifiers())||Modifier.isAbstract(actual.getModifiers())||actual.getReturnType()!=returns)throw new IllegalStateException("callback override shape");actual.setAccessible(true);return actual;
 }
 static Method method(Class<?> owner,boolean stat,Class<?> returns,Class<?>...args)throws Exception{
  List<Method> found=new ArrayList<>();for(Method m:owner.getDeclaredMethods())if(Modifier.isStatic(m.getModifiers())==stat&&(returns==null?m.getReturnType()!=void.class:m.getReturnType()==returns)&&Arrays.equals(args,m.getParameterTypes()))found.add(m);
  Method out=CarPlusCompatDex.unique(found,"method shape");if(out==null)throw new NoSuchMethodException("method shape");out.setAccessible(true);return out;
 }
}
