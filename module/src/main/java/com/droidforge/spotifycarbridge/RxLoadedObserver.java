package com.droidforge.spotifycarbridge;
import java.lang.reflect.*;import java.util.function.Consumer;
/** Public Rx observer operators only. No subscribe(), blockingGet(), request creation or retry. */
final class RxLoadedObserver {
 final Class<?> single,consumer;final Method success,error;
 RxLoadedObserver(ClassLoader cl)throws Exception{single=cl.loadClass("io.reactivex.rxjava3.core.Single");consumer=cl.loadClass("io.reactivex.rxjava3.functions.Consumer");if(!consumer.isInterface()||consumer.getMethod("accept",Object.class).getReturnType()!=void.class)throw new IllegalStateException("Rx consumer shape");success=single.getMethod("doOnSuccess",consumer);error=single.getMethod("doOnError",consumer);if(success.getReturnType()!=single||error.getReturnType()!=single)throw new IllegalStateException("Rx observer return");}
 private Object observer(Consumer<Object> sink){return Proxy.newProxyInstance(consumer.getClassLoader(),new Class<?>[]{consumer},(proxy,m,args)->{
  if(m.getDeclaringClass()==Object.class){if(m.getName().equals("equals"))return proxy==args[0];if(m.getName().equals("hashCode"))return System.identityHashCode(proxy);return "SCB039LoadedObserver";}
  if(m.getName().equals("accept")&&args!=null&&args.length==1){try{sink.accept(args[0]);}catch(Throwable ignored){}}
  return null;
 });}
 Object watch(Object original,Consumer<Object> good,Consumer<Object> bad)throws Exception{if(original==null||!single.isInstance(original))throw new IllegalArgumentException("Rx source shape");Object next=success.invoke(original,observer(good));return error.invoke(next,observer(bad));}
}
