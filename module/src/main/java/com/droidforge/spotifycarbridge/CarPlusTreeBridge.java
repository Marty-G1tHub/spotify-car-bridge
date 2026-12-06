package com.droidforge.spotifycarbridge;
import android.app.Application;
import android.content.ComponentName;
import android.os.Bundle;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Consumer;

/** Four real Spotify roots stay in their original order, with every item/mediaId/options untouched. */
final class CarPlusTreeBridge {
 static final String VM="com.oplus.ocar.media.ui.common.state.MediaRecommendViewModel";
 static final String CONNECTION="com.oplus.ocar.media.core.UCarMediaBrowserConnection";
 private final Class<?> browserClass;
 private final Constructor<?> vmConstructor,configConstructor,matcherConstructor,limitsConstructor,titlesConstructor;
 private final HomeConfigShape homeConfig;
 private final Field configField,browserField,connectionField;
 private final Method children,childrenPlain,matchMethod,handleGet,getService,getRoot,getMediaId,isBrowsable,isPlayable,getDescription,getExtras;
 private final WeakIdentityRegistry<Set<String>> matchers=new WeakIdentityRegistry<>();
 private final WeakIdentityRegistry<Boolean> vms=new WeakIdentityRegistry<>();
 private final WeakIdentityRegistry<Boolean> ownConfigs=new WeakIdentityRegistry<>();
 private final Consumer<String> log;
 private final byte[] salt=new byte[16];
 private List<SpotifyTreePolicy.Node> roots=Collections.emptyList();
 private Object config; private List<String> configRoutes=Collections.emptyList(); private int notes, callbacks;
 private String lastRouteStatus; private int routeNotes;
 private final Map<String,Integer> diagnosticCounts=new HashMap<>();
 CarPlusTreeBridge(ClassLoader cl,Consumer<String> log)throws Exception {
  this.log=SafeLog.wrap(log);new SecureRandom().nextBytes(salt);
  Class<?> vm=cl.loadClass(VM),connection=cl.loadClass(CONNECTION);
  Class<?> handle=cl.loadClass("androidx.lifecycle.SavedStateHandle");
  handleGet=handle.getMethod("get",String.class);
  vmConstructor=vm.getDeclaredConstructor(Application.class,handle);vmConstructor.setAccessible(true);
  HomeConfigBinding bound=HomeConfigBinding.on(vm);
  homeConfig=bound.shape;configField=bound.field;configConstructor=homeConfig.config;matcherConstructor=homeConfig.matcher;limitsConstructor=homeConfig.limits;titlesConstructor=homeConfig.titles;
  matchMethod=CarPlusModeBridge.uniqueMethod(homeConfig.matcher.getDeclaringClass(),false,boolean.class,String.class,String.class);
  browserClass=cl.loadClass("android.support.v4.media.MediaBrowserCompat");
  browserField=CarPlusModeBridge.uniqueField(connection,browserClass);
  getService=browserClass.getMethod("getServiceComponent");getRoot=browserClass.getMethod("getRoot");
  Class<?> item=cl.loadClass("android.support.v4.media.MediaBrowserCompat$MediaItem");
  getMediaId=item.getMethod("getMediaId");isBrowsable=item.getMethod("isBrowsable");isPlayable=item.getMethod("isPlayable");getDescription=item.getMethod("getDescription");
  getExtras=cl.loadClass("android.support.v4.media.MediaDescriptionCompat").getMethod("getExtras");
  Class<?> base=cl.loadClass("android.support.v4.media.MediaBrowserCompat$SubscriptionCallback"),sub=null;
  for(Class<?> c:connection.getDeclaredClasses())if(base.isAssignableFrom(c)){if(sub!=null)throw new IllegalStateException("subscription callback ambiguous");sub=c;}
  if(sub==null)throw new ClassNotFoundException("subscription callback");
  connectionField=CarPlusModeBridge.uniqueField(sub,connection);
  // Public AndroidX callback identity is stable. Signature alone also matches Car+'s private helper.
  children=CarPlusMethodShapes.override(sub,base,"onChildrenLoaded",void.class,String.class,List.class,Bundle.class);
  childrenPlain=CarPlusMethodShapes.override(sub,base,"onChildrenLoaded",void.class,String.class,List.class);
 }
 /** Exact 14-arg (Car+ 17.32.x, with limits) or 13-arg (Car+ 17.33.1, limits removed) home-config layouts. Anything else is a miss. */
 static final class HomeConfigShape {
  final Constructor<?> config,matcher,limits,titles;final int arity;
  HomeConfigShape(Constructor<?> config,Constructor<?> matcher,Constructor<?> limits,Constructor<?> titles){
   this.config=config;this.matcher=matcher;this.limits=limits;this.titles=titles;this.arity=config.getParameterCount();
  }
  boolean hasLimits(){return limits!=null;}
  static boolean types14(Class<?>[] t){return t.length==14&&t[0]==String.class&&t[1]==t[2]&&t[1]==t[3]&&t[1]==t[4]&&t[1]==t[10]&&t[1]==t[11]&&t[5]==Map.class&&t[6]==int.class&&t[7]==int.class&&t[9]==List.class&&t[13]==int.class;}
  static boolean types13(Class<?>[] t){return t.length==13&&t[0]==String.class&&t[1]==t[2]&&t[1]==t[3]&&t[1]==t[4]&&t[1]==t[9]&&t[1]==t[10]&&t[5]==Map.class&&t[6]==int.class&&t[7]==int.class&&t[8]==List.class&&t[12]==int.class;}
  static HomeConfigShape resolve(Constructor<?> c){
   if(c==null)return null;Class<?>[] t=c.getParameterTypes();
   try{
    if(types14(t)){Constructor<?> matcher=t[1].getDeclaredConstructor(List.class,List.class,int.class),limits=t[8].getDeclaredConstructor(int.class),titles=t[12].getDeclaredConstructor(String.class);c.setAccessible(true);matcher.setAccessible(true);limits.setAccessible(true);titles.setAccessible(true);return new HomeConfigShape(c,matcher,limits,titles);}
    if(types13(t)){Constructor<?> matcher=t[1].getDeclaredConstructor(List.class,List.class,int.class),titles=t[11].getDeclaredConstructor(String.class);c.setAccessible(true);matcher.setAccessible(true);titles.setAccessible(true);return new HomeConfigShape(c,matcher,null,titles);}
   }catch(Exception e){return null;}
   return null;
  }
 }
 static final class HomeConfigBinding {
  final Field field;final HomeConfigShape shape;
  HomeConfigBinding(Field field,HomeConfigShape shape){this.field=field;this.shape=shape;}
  /** Unique instance-field constructor on the ViewModel. Zero matches or more than one fail closed. */
  static HomeConfigBinding on(Class<?> vm)throws Exception{
   Field chosen=null;HomeConfigShape shape=null;
   for(Field f:vm.getDeclaredFields())if(!Modifier.isStatic(f.getModifiers()))for(Constructor<?> c:f.getType().getDeclaredConstructors()){
    HomeConfigShape found=HomeConfigShape.resolve(c);if(found==null)continue;
    if(chosen!=null)throw new IllegalStateException("home config ambiguous");chosen=f;shape=found;
   }
   if(chosen==null)throw new NoSuchFieldException("home config shape");
   chosen.setAccessible(true);return new HomeConfigBinding(chosen,shape);
  }
 }
 static boolean configShape(Constructor<?> c){return HomeConfigShape.resolve(c)!=null;}
 static Object newMatcher(HomeConfigShape shape,String...ids)throws Exception{Set<String> set=new HashSet<>();for(String id:ids)if(id!=null)set.add(id);return shape.matcher.newInstance(Collections.emptyList(),new ArrayList<>(set),0);}
 static Object assembleConfig(HomeConfigShape shape,Object home,Object library,Object browse,Object tracks,Object recent)throws Exception{
  if(shape==null)throw new NoSuchFieldException("home config shape");
  Object titles=shape.titles.newInstance("Spotify 浏览");
  if(shape.hasLimits())return shape.config.newInstance("com.spotify.music",home,library,browse,null,Collections.emptyMap(),8,50,shape.limits.newInstance(0),Collections.emptyList(),tracks,recent,titles,256|512);
  return shape.config.newInstance("com.spotify.music",home,library,browse,null,Collections.emptyMap(),8,50,Collections.emptyList(),tracks,recent,titles,256|512);
 }
 static Object makeConfig(HomeConfigShape shape,List<SpotifyTreePolicy.Node> nodes)throws Exception{
  return assembleConfig(shape,newMatcher(shape,SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.HOME)),newMatcher(shape,SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.LIBRARY)),newMatcher(shape,SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.BROWSE)),newMatcher(shape,SpotifyTreePolicy.relatedId(nodes,SpotifyTreePolicy.LIBRARY,SpotifyTreePolicy.TRACKS)),newMatcher(shape,SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.RECENT)));
 }
 private synchronized void note(String s){if(notes<180){notes++;log.accept(s);}}
 void install(HookGroup036.Installer installer){HookGroup036 group=new HookGroup036(installer);
  try{
   group.add(matchMethod,chain->{Set<String> ids=matchers.get(chain.getThisObject());return ids==null?chain.proceed():Boolean.valueOf(ids.contains((String)chain.getArg(1)));});
   group.add(vmConstructor,chain->{Object out=chain.proceed();try{Object handle=chain.getArg(1);Object pkg=handleGet.invoke(handle,"media-ui:packageName");if("com.spotify.music".equals(pkg))register(chain.getThisObject());}catch(Throwable t){note("TREE_VM_SKIP "+t.getClass().getSimpleName());}return out;});
   group.add(childrenPlain,chain->{try{observe(chain.getThisObject(),(String)chain.getArg(0),(List<?>)chain.getArg(1),null);}catch(Throwable t){note("TREE_OBSERVE_SKIP "+t.getClass().getSimpleName());}return chain.proceed();});
   group.add(children,chain->{try{observe(chain.getThisObject(),(String)chain.getArg(0),(List<?>)chain.getArg(1),(Bundle)chain.getArg(2));}catch(Throwable t){note("TREE_OBSERVE_SKIP "+t.getClass().getSimpleName());}return chain.proceed();});
   group.commit();
   note("TREE_HOOKS_OK four roots exact-ID; no list/id/title/flags/paging rewrite");
  }catch(Throwable t){group.rollback();note("TREE_HOOK_SKIP atomic rollback "+t.getClass().getSimpleName());}
 }
 private synchronized void register(Object vm)throws Exception{vms.put(vm,true);Object original=configField.get(vm);if(original==null&&config!=null)configField.set(vm,config);note("TREE_VM Spotify config="+(configField.get(vm)!=null));}
 private Object matcher(String...ids)throws Exception{Set<String> set=new HashSet<>();for(String id:ids)if(id!=null)set.add(id);Object out=matcherConstructor.newInstance(Collections.emptyList(),new ArrayList<>(set),0);matchers.put(out,Collections.unmodifiableSet(set));return out;}
 private synchronized Object makeConfig(List<SpotifyTreePolicy.Node> nodes)throws Exception{
  Object out=assembleConfig(homeConfig,matcher(SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.HOME)),matcher(SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.LIBRARY)),matcher(SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.BROWSE)),matcher(SpotifyTreePolicy.relatedId(nodes,SpotifyTreePolicy.LIBRARY,SpotifyTreePolicy.TRACKS)),matcher(SpotifyTreePolicy.actualId(nodes,SpotifyTreePolicy.RECENT)));
  ownConfigs.put(out,true);return out;
 }
 private synchronized void setRoots(List<SpotifyTreePolicy.Node> nodes)throws Exception{
  roots=Collections.unmodifiableList(new ArrayList<>(nodes));
  boolean ready=SpotifyTreePolicy.homeReady("com.spotify.music",nodes);
  List<String> nextRoutes=ready?SpotifyTreePolicy.configKey(nodes):Collections.emptyList();
  Object next=ready?(config!=null&&nextRoutes.equals(configRoutes)?config:makeConfig(nodes)):null;
  for(Object vm:vms.keys()){Object old=configField.get(vm);if(old!=next&&(old==null||ownConfigs.get(old)!=null))configField.set(vm,next);}
  config=next;configRoutes=nextRoutes;
  String status="namespace="+SpotifyTreePolicy.namespace(nodes)+" count="+nodes.size()+" home="+SpotifyTreePolicy.has(nodes,SpotifyTreePolicy.HOME)+" browse="+SpotifyTreePolicy.has(nodes,SpotifyTreePolicy.BROWSE)+" library="+SpotifyTreePolicy.has(nodes,SpotifyTreePolicy.LIBRARY)+" recent="+SpotifyTreePolicy.has(nodes,SpotifyTreePolicy.RECENT)+" ready="+ready;
  // Status transitions have their own bounded lane; routine TREE_NODE traffic cannot eat it.
  if(!status.equals(lastRouteStatus)&&routeNotes<16){lastRouteStatus=status;routeNotes++;log.accept("TREE_ROUTES "+status);log.accept(next!=null?"TREE_HOME_CONFIG enabled observed actual IDs; RECENT="+SpotifyTreePolicy.has(nodes,SpotifyTreePolicy.RECENT):"TREE_HOME_CONFIG safe fallback: unique supported route identities missing");}
 }
 private synchronized boolean diagnostic(String role){if(callbacks>=60)return false;callbacks++;int seen=diagnosticCounts.getOrDefault(role,0);if(seen>=4)return false;diagnosticCounts.put(role,seen+1);return true;}
 private SpotifyTreePolicy.Node node(Object item)throws Exception{return item==null?null:new SpotifyTreePolicy.Node((String)getMediaId.invoke(item),(Boolean)isBrowsable.invoke(item),(Boolean)isPlayable.invoke(item));}
 private void observe(Object cb,String parent,List<?> list,Bundle options)throws Exception{
  Object connection=connectionField.get(cb),browser=browserField.get(connection);
  ComponentName component=(ComponentName)getService.invoke(browser);if(component==null||!"com.spotify.music".equals(component.getPackageName()))return;
  if(list==null)return;
  String root=(String)getRoot.invoke(browser);boolean isRoot=parent!=null&&parent.equals(root);
  if(list.size()>512){if(isRoot)setRoots(Collections.emptyList());note("TREE_INSPECT_LIMIT native list remains untouched count="+list.size());return;}
  List<SpotifyTreePolicy.Node> nodes=new ArrayList<>();
  // Root capability validation still checks EVERY real node. Non-root nodes are diagnostic only.
  if(isRoot){for(Object item:list)nodes.add(node(item));setRoots(nodes);}
  String diagnosticRole=isRoot?"ROOT":SpotifyTreePolicy.role(parent);
  if(!diagnostic(diagnosticRole))return;
  if(!isRoot)for(int i=0;i<list.size()&&i<6;i++)nodes.add(node(list.get(i)));
  note("TREE_CHILDREN parent="+digest(parent)+" role="+(isRoot?"ROOT":SpotifyTreePolicy.role(parent))+" count="+list.size()+" uPage="+(options==null?-1:options.getInt("ucar.media.bundle.PAGE_INDEX",-1))+" aPage="+(options==null?-1:options.getInt("android.media.browse.extra.PAGE",-1))+" aSize="+(options==null?-1:options.getInt("android.media.browse.extra.PAGE_SIZE",-1)));
  for(int i=0;i<nodes.size()&&i<6;i++){SpotifyTreePolicy.Node n=nodes.get(i);if(n==null)continue;Object item=list.get(i);Object description=getDescription.invoke(item);Bundle extras=(Bundle)getExtras.invoke(description);note("TREE_NODE parent="+digest(parent)+" id="+digest(n.id)+" role="+SpotifyTreePolicy.role(n.id)+" form="+SpotifyTreePolicy.form(n.id)+" b="+n.browsable+" p="+n.playable+" moreKey="+(extras!=null&&extras.containsKey("ucar.media.bundle.HAS_MORE"))+" nextKey="+(extras!=null&&extras.containsKey("ucar.media.bundle.NEXT_PAGE_INDEX")));}
 }
 private String digest(String value)throws Exception{if(value==null)return "null";MessageDigest md=MessageDigest.getInstance("SHA-256");md.update(salt);byte[] b=md.digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(int i=0;i<6;i++)s.append(String.format(java.util.Locale.ROOT,"%02x",b[i]&255));return s.toString();}
}
