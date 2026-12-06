package io.reactivex.rxjava3.core;
import io.reactivex.rxjava3.functions.Consumer;
/** TEST DOUBLE ONLY, never packaged: verifies passive public operator behaviour. */
public class Single {
 public final Object value;public final Throwable failure;public int subscriptions;private final Single source;private final Consumer<Object> success,error;
 public Single(Object v,Throwable t){value=v;failure=t;source=null;success=null;error=null;}
 private Single(Single s,Consumer<Object> good,Consumer<Object> bad){source=s;success=good;error=bad;value=null;failure=null;}
 public Single doOnSuccess(Consumer<Object> c){return new Single(this,c,null);}public Single doOnError(Consumer<Object> c){return new Single(this,null,c);}
 public Object subscribeForTest()throws Throwable{try{Object v;if(source==null){subscriptions++;if(failure!=null)throw failure;v=value;}else v=source.subscribeForTest();if(success!=null)success.accept(v);return v;}catch(Throwable t){if(error!=null)error.accept(t);throw t;}}
}
