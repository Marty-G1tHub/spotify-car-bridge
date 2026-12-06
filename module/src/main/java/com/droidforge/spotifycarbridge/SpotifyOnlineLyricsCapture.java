package com.droidforge.spotifycarbridge;
import java.io.File;import java.lang.reflect.*;import java.util.*;import java.util.function.Consumer;
/** Observes the application's ALREADY requested normal lyrics Single, bound to its request URI.
 * Never calls the repository, a network interface, subscribe, a getter that fetches, or a database. */
final class SpotifyOnlineLyricsCapture {
 private final Method request;private final Class<?> root,payload,line;private final Field payloadField,lines,sync,language,cap,time,text;
 private final File sourceApk;private final ClassLoader loader;private final OnlineLyricsDex.Plan normalPlan;
 private Method uiConsumer;private Class<?> uiModel;private Field uiUri,uiRoot;
 private final StageNotes uiNotes=new StageNotes(12,"RESULT","SKIP","ERROR");
 private final RxLoadedObserver rx;private final LyricsRequestGate requests=new LyricsRequestGate();private final Consumer<String> log;
 private final StageNotes notes=new StageNotes(8,"REQUEST","RESULT","SKIP","ERROR","STALE");
 private void note(String stage,String msg){if(notes.allow(stage))log.accept("LYRICS_ONLINE "+msg);}
 SpotifyOnlineLyricsCapture(File apk,ClassLoader cl,Consumer<String> sink)throws Exception{
  sourceApk=apk;loader=cl;log=SafeLog.wrap(sink);OnlineLyricsDex.Result result;
  try{result=OnlineLyricsDex.scan(apk);}catch(Exception e){log.accept("LYRICS_ONLINE_SCAN_SKIP type="+e.getClass().getSimpleName());throw e;}
  OnlineLyricsDex.Plan p;try{p=OnlineLyricsDex.resolve(result);}catch(IllegalStateException e){log.accept("LYRICS_ONLINE_PLAN_SKIP "+e.getMessage());throw e;}
  log.accept("LYRICS_ONLINE_PLAN_OK unique normal request; sync/cap enum semantics statically proven; constructor roles bound");
  normalPlan=p;root=cl.loadClass(OnlineLyricsDex.binary(p.root));payload=cl.loadClass(OnlineLyricsDex.binary(p.payload.method.owner));line=cl.loadClass(OnlineLyricsDex.binary(p.line.method.owner));
  Class<?> parcel=cl.loadClass("android.os.Parcelable");if(!parcel.isAssignableFrom(root)||!parcel.isAssignableFrom(payload)||!parcel.isAssignableFrom(line))throw new IllegalStateException("online Parcelable relationship");
  payloadField=bind(p.payloadField,cl);if(payloadField.getDeclaringClass()!=root||payloadField.getType()!=payload)throw new IllegalStateException("online root payload binding");
  lines=bind(p.payload.fields.get(0),cl);sync=bind(p.payload.fields.get(1),cl);language=bind(p.payload.fields.get(3),cl);cap=bind(p.payload.fields.get(7),cl);time=bind(p.line.fields.get(0),cl);text=bind(p.line.fields.get(1),cl);
  if(!List.class.isAssignableFrom(lines.getType())||sync.getType()!=int.class||cap.getType()!=int.class||language.getType()!=String.class||time.getType()!=long.class||text.getType()!=String.class)throw new IllegalStateException("online field roles");
  Class<?> owner=cl.loadClass(OnlineLyricsDex.binary(p.request.owner));Class<?> context=cl.loadClass(OnlineLyricsDex.binary(p.request.args.get(2)));
  request=owner.getDeclaredMethod(p.request.name,String.class,String.class,context,String.class);rx=new RxLoadedObserver(cl);
  if(Modifier.isStatic(request.getModifiers())||request.getReturnType()!=rx.single)throw new IllegalStateException("normal request signature");request.setAccessible(true);

 }
 /** Optional UI discovery must never delay installation of the already-bound normal observer. */
 private void prepareUi(){
  File apk=sourceApk;ClassLoader cl=loader;OnlineLyricsDex.Plan p=normalPlan;
  // Separate optional group: the phone fullscreen UI may reuse cached lyrics and never call request.
  try{FullScreenLyricsDex.Plan ui=FullScreenLyricsDex.scan(apk,p);
   Class<?> model=cl.loadClass(OnlineLyricsDex.binary(ui.model.method.owner));
   Field uri=bind(ui.model.fields.get(0),cl),body=bind(ui.model.fields.get(1),cl);
   if(uri.getType()!=String.class||body.getType()!=root||!Modifier.isFinal(uri.getModifiers())||!Modifier.isFinal(body.getModifiers()))throw new IllegalStateException("fullscreen result field semantics");
   Class<?> ownerUi=cl.loadClass(OnlineLyricsDex.binary(ui.consumer.owner));Method consumer=ownerUi.getDeclaredMethod(ui.consumer.name,Object.class);
   if(Modifier.isStatic(consumer.getModifiers())||consumer.getReturnType()!=Object.class)throw new IllegalStateException("fullscreen consumer signature");consumer.setAccessible(true);
   // Publish bindings only after all fields/methods are validated.
   uiModel=model;uiUri=uri;uiRoot=body;uiConsumer=consumer;
   log.accept("LYRICS_UI_PLAN_OK unique fullscreen normal/cache result; request-URI field flow + loaded-root wrapper proven");
  }catch(Throwable t){log.accept("LYRICS_UI_PLAN_SKIP "+t.getClass().getSimpleName()+" "+t.getMessage()+"; normal request observer retained");}
 }
 private static Field bind(OnlineLyricsDex.Field f,ClassLoader cl)throws Exception{if(f==null)throw new IllegalStateException("missing constructor field flow");Class<?> owner=cl.loadClass(OnlineLyricsDex.binary(f.owner));Field out=owner.getDeclaredField(f.name);if(Modifier.isStatic(out.getModifiers()))throw new IllegalStateException("static lyrics field");out.setAccessible(true);return out;}
 void install(HookGroup036.Installer installer,SpotifyCollectionRelay relay){HookGroup036 group=new HookGroup036(installer);try{
  group.add(request,chain->{Object original=chain.proceed();try{
   Object arg=chain.getArg(0);if(!(arg instanceof String)||!CollectionPolicy.track((String)arg)){note("SKIP","requestTrackValid=false unchanged=true");return original;}
   final String uri=(String)arg;final long token=requests.begin(uri);note("REQUEST","normalRequestObserved=true trackValid=true noSubscribe=true");
   return rx.watch(original,value->{try{if(!requests.current(uri,token)){note("STALE","staleRequest=true ignored=true");return;}capture(uri,token,value,relay);}catch(Throwable t){try{relay.lyricsLoaded(uri,token,requests,null);}catch(Throwable ignored){}note("ERROR","captureFailed="+t.getClass().getSimpleName()+" currentBridgeLyricsCleared=true originalResultPreserved=true");}},failure->{try{relay.lyricsLoaded(uri,token,requests,null);note("ERROR","normalRequestFailed=true type="+(failure==null?"null":failure.getClass().getSimpleName())+" originalErrorPreserved=true");}catch(Throwable ignored){}});
  }catch(Throwable t){note("ERROR","observerAttachFailed="+t.getClass().getSimpleName()+" originalSingleReturned=true");return original;}});
  group.commit();log.accept("LYRICS_ONLINE_HOOK_OK unique NPV context/call graph + proto model + constructor-field flow; passive normal Single only");
 }catch(Throwable t){group.rollback();log.accept("LYRICS_ONLINE_HOOK_SKIP atomic rollback "+t.getClass().getSimpleName());}
  prepareUi();installUi(installer,relay);
 }
 private void installUi(HookGroup036.Installer installer,SpotifyCollectionRelay relay){
  if(uiConsumer==null)return;HookGroup036 group=new HookGroup036(installer);try{
   group.add(uiConsumer,chain->{Object original=chain.proceed();
    // Exact mapper result only; original object and exception semantics are never replaced.
    return LoadedLyricsUiTap.after(original,uiModel,uiUri,uiRoot,(uri,body)->{
     long token=requests.begin(uri);
     try{capture(uri,token,body,relay);}catch(Throwable t){relay.lyricsLoaded(uri,token,requests,null);throw new IllegalStateException("fullscreen parse failure",t);}
     if(uiNotes.allow("RESULT"))log.accept("LYRICS_UI loadedResultObserved=true trackValid=true noRequest=true originalUiPreserved=true");
    },message->{if(uiNotes.allow(message.startsWith("captureFailed")?"ERROR":"SKIP"))log.accept("LYRICS_UI "+message);});
   });group.commit();log.accept("LYRICS_UI_HOOK_OK unique normal fullscreen/cache result mapper; exact result type only");
  }catch(Throwable t){group.rollback();log.accept("LYRICS_UI_HOOK_SKIP atomic rollback "+t.getClass().getSimpleName()+"; normal request observer retained");}
 }
 private void capture(String uri,long token,Object value,SpotifyCollectionRelay relay)throws Exception{
  if(value==null||value.getClass()!=root){relay.lyricsLoaded(uri,token,requests,null);note("SKIP","resultShape=false cleared=true noBindingGuess=true");return;}Object body=payloadField.get(value);
  if(body==null||body.getClass()!=payload){relay.lyricsLoaded(uri,token,requests,null);note("SKIP","payloadShape=false cleared=true noBindingGuess=true");return;}
  int mode=sync.getInt(body),availability=cap.getInt(body);String lang=(String)language.get(body);Object raw=lines.get(body);
  if(!(raw instanceof List)||((List<?>)raw).size()>600){relay.lyricsLoaded(uri,token,requests,null);note("SKIP","lineListValid=false cleared=true");return;}
  List<?> source=(List<?>)raw;List<LyricsPolicy.Line> out=new ArrayList<>();for(Object item:source){if(item==null||item.getClass()!=line){relay.lyricsLoaded(uri,token,requests,null);note("SKIP","lineShape=false cleared=true");return;}out.add(new LyricsPolicy.Line(time.getLong(item),(String)text.get(item)));}
  LyricsValue result=LyricsValue.loaded(uri,mode,availability,lang,out);relay.lyricsLoaded(uri,token,requests,result);
  note("RESULT","normalResult=true lines="+source.size()+" sync="+mode+" cap="+availability+" languagePresent="+(lang!=null&&!lang.isEmpty())+" timed="+(result!=null&&result.whole!=null)+" plain="+(result!=null&&result.line!=null)+" (no URI/text)");
 }
}
