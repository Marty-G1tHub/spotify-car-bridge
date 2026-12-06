package com.droidforge.spotifycarbridge;
import java.io.*;import java.util.*;import java.util.zip.*;
/** Current/old APK's normal fullscreen result handoff, not a new request.
 * URI proof: request arg0 reads Input.uri; loaded Result arg0 reads the SAME field.
 * Root proof: Result arg1 reads a pure Single-result wrapper's root field.
 * Obfuscated names are only resolved from those linked roles. */
final class FullScreenLyricsDex {
 static final String ANCHOR="Error loading translated lyrics from fullscreen; retrying original lyrics";
 static final class Handoff {final OnlineLyricsDex.Method ctor,caller;final OnlineLyricsDex.Field uri,root;Handoff(OnlineLyricsDex.Method c,OnlineLyricsDex.Method m,OnlineLyricsDex.Field u,OnlineLyricsDex.Field r){ctor=c;caller=m;uri=u;root=r;}}
 static final class Evidence {
  final Map<String,OnlineLyricsDex.Ctor> inputs=new HashMap<>(),results=new HashMap<>(),wrappers=new HashMap<>();
  final Set<String> requestFields=new HashSet<>();final List<Handoff> handoffs=new ArrayList<>();final Set<String> fullscreenCallers=new HashSet<>();
 }
 static final class Plan {final OnlineLyricsDex.Ctor model;final OnlineLyricsDex.Method consumer;Plan(OnlineLyricsDex.Ctor m,OnlineLyricsDex.Method c){model=m;consumer=c;}}
 static boolean input(OnlineLyricsDex.Method m,String root){return m.name.equals("<init>")&&m.args.equals(Arrays.asList(OnlineLyricsDex.STR,OnlineLyricsDex.STR,OnlineLyricsDex.STR,root));}
 static boolean output(OnlineLyricsDex.Method m,String root){return m.name.equals("<init>")&&m.args.equals(Arrays.asList(OnlineLyricsDex.STR,root,OnlineLyricsDex.STR));}
 static Plan resolve(Evidence e){
  if(e.fullscreenCallers.size()!=1)throw new IllegalStateException("fullscreen request anchor count="+e.fullscreenCallers.size());
  Map<String,Plan> out=new LinkedHashMap<>();
  for(Handoff h:e.handoffs){OnlineLyricsDex.Ctor c=e.results.get(h.ctor.owner),in=e.inputs.get(h.uri.owner),w=e.wrappers.get(h.root.owner);
   if(c==null||in==null||w==null||!complete(c)||!complete(in)||!complete(w))continue;
   if(!h.uri.key().equals(in.fields.get(0).key())||!e.requestFields.contains(h.uri.key())||!h.root.key().equals(w.fields.get(0).key()))continue;
   out.put(c.method.key()+"@"+h.caller.key(),new Plan(c,h.caller));
  }
  if(out.size()!=1)throw new IllegalStateException("URI-proven fullscreen loaded-result count="+out.size());return out.values().iterator().next();
 }
 private static boolean complete(OnlineLyricsDex.Ctor c){return c.straight&&c.fields.size()==c.method.args.size();}
 static Plan scan(File apk,OnlineLyricsDex.Plan base)throws IOException {return resolve(evidence(apk,base));}
 static Evidence evidence(File apk,OnlineLyricsDex.Plan base)throws IOException {
  Evidence e=new Evidence();int dex=0;long total=0;
  try(ZipFile z=new ZipFile(apk)){Enumeration<? extends ZipEntry> es=z.entries();while(es.hasMoreElements()){
   ZipEntry entry=es.nextElement();if(!entry.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex"))continue;
   if(++dex>80||entry.getSize()<0||entry.getSize()>64L*1024*1024||(total+=entry.getSize())>512L*1024*1024)throw new IOException("fullscreen dex limits");
   byte[] bytes;try(InputStream in=z.getInputStream(entry);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[32768];int n;long size=0;while((n=in.read(b))!=-1){if((size+=n)>64L*1024*1024)throw new IOException("fullscreen read limit");out.write(b,0,n);}bytes=out.toByteArray();}
   scanDex(bytes,base,e);
  }}return e;
 }
 static void scanDex(byte[] bytes,OnlineLyricsDex.Plan base,Evidence evidence){
  OnlineLyricsDex.Reader d=new OnlineLyricsDex.Reader(bytes);d.initTables();
  boolean relevant=Arrays.asList(d.types).contains(base.root);if(!relevant)return;
  int nc=d.count(96),co=d.table(100,nc,32);
  for(int ci=0;ci<nc;ci++){int off=d.u32(co+32*ci+24);if(off==0)continue;int[] p={off};String owner=d.types[d.idx(d.u32(co+32*ci),d.types.length)];int sf=d.leb(p),inf=d.leb(p),dm=d.leb(p),vm=d.leb(p);if((long)sf+inf+dm+vm>20000)throw new IllegalArgumentException("fullscreen members");for(int j=0;j<sf+inf;j++){d.leb(p);d.leb(p);}
   for(int group=0;group<2;group++){int index=0;for(int j=0;j<(group==0?dm:vm);j++){index+=d.leb(p);int flags=d.leb(p),code=d.leb(p);OnlineLyricsDex.Method m=d.methods[d.idx(index,d.methods.length)];if(!m.owner.equals(owner))throw new IllegalArgumentException("fullscreen definition owner");if(code==0)continue;
    boolean i=input(m,base.root),o=output(m,base.root),w=m.name.equals("<init>")&&m.args.equals(Collections.singletonList(base.root));
    if(i||o||w){OnlineLyricsDex.Ctor c=new OnlineLyricsDex.Ctor(m);d.code(code,m,c);Map<String,OnlineLyricsDex.Ctor> map=i?evidence.inputs:o?evidence.results:evidence.wrappers;if(map.put(m.owner,c)!=null)throw new IllegalArgumentException("fullscreen duplicate ctor");if(map.size()>64)throw new IllegalArgumentException("fullscreen model bound");}
    // Exact Function bridge signature only. No hooks are installed here or on these methods.
    if((flags&8)==0&&m.args.equals(Collections.singletonList(OnlineLyricsDex.OBJ))&&m.ret.equals(OnlineLyricsDex.OBJ))trace(d,code,m,base,evidence);
   }}
  }
 }
 private static void trace(OnlineLyricsDex.Reader d,int code,OnlineLyricsDex.Method method,OnlineLyricsDex.Plan base,Evidence out){
  int n=d.u32(code+12);if(n<0||n>1000000)throw new IllegalArgumentException("fullscreen code bound");int start=code+16,end=start+2*n;d.range(start,2L*n);
  // Only trace methods which actually invoke the identified request or typed loaded result.
  boolean useful=false,anchor=false,callsRequest=false;
  for(int p=start;p<end;p+=width(d,p,end)*2){int word=d.u16(p),op=word&255;
   if(op==0x1a||op==0x1b){String s=d.strings[d.idx(op==0x1a?d.u16(p+2):d.u32(p+2),d.strings.length)];if(ANCHOR.equals(s))anchor=true;}
   if(invoke(op)){OnlineLyricsDex.Method c=d.methods[d.idx(d.u16(p+2),d.methods.length)];if(c.key().equals(base.request.key())){useful=true;callsRequest=true;}if(output(c,base.root))useful=true;}
  }
  if(!useful)return;
  Map<Integer,OnlineLyricsDex.Field> fields=new HashMap<>();Set<Integer> targets=new HashSet<>();
  // Reset at every basic-block entry; a linear scan must never merge two branch origins.
  for(int p=start;p<end;p+=width(d,p,end)*2){int word=d.u16(p),op=word&255;
   if(op==0x28)targets.add(p+2*(byte)(word>>>8));else if(op==0x29||op>=0x32&&op<=0x3d)targets.add(p+2*(short)d.u16(p+2));else if(op==0x2a)targets.add(p+2*d.u32(p+2));
   else if(op==0x2b||op==0x2c){int q=p+2*d.u32(p+2);d.range(q,4);int count=d.u16(q+2);if(count>4096)throw new IllegalArgumentException("fullscreen switch bound");int begin=q+(op==0x2b?8:4+4*count);d.range(begin,4L*count);for(int k=0;k<count;k++)targets.add(p+2*d.u32(begin+4*k));}
  }
  boolean contextUriPending=false;
  OnlineLyricsDex.Field trackUri=new OnlineLyricsDex.Field("$ContextTrack","uri",OnlineLyricsDex.STR);
  for(int p=start;p<end;p+=width(d,p,end)*2){if(targets.contains(p))fields.clear();int word=d.u16(p),op=word&255;boolean previousContextUri=contextUriPending;contextUriPending=false;
   if(op>=0x52&&op<=0x58)fields.put((word>>>8)&15,d.fields[d.idx(d.u16(p+2),d.fields.length)]);
   else if(op==7)copy(fields,(word>>>8)&15,(word>>>12)&15);
   else if(op==8)copy(fields,word>>>8,d.u16(p+2));else if(op==9)copy(fields,d.u16(p+2),d.u16(p+4));
   else if(invoke(op)){OnlineLyricsDex.Method c=d.methods[d.idx(d.u16(p+2),d.methods.length)];int[] regs=registers(d,p,op,word);boolean stat=op==0x71||op==0x77;int at=stat?0:1;
    if(c.key().equals(base.request.key())&&regs.length>at){OnlineLyricsDex.Field f=fields.get(regs[at]);if(f!=null&&f.type.equals(OnlineLyricsDex.STR)){out.requestFields.add(f.key());if(anchor&&callsRequest&&f.key().equals(trackUri.key()))out.fullscreenCallers.add(method.key());}}
    if(output(c,base.root)&&regs.length==4){OnlineLyricsDex.Field uri=fields.get(regs[1]),root=fields.get(regs[2]);if(uri!=null&&root!=null&&uri.type.equals(OnlineLyricsDex.STR)&&root.type.equals(base.root)){out.handoffs.add(new Handoff(c,method,uri,root));if(out.handoffs.size()>64)throw new IllegalArgumentException("fullscreen handoff bound");}}
   contextUriPending=c.owner.equals("Lcom/spotify/player/model/ContextTrack;")&&c.name.equals("uri")&&c.args.isEmpty()&&c.ret.equals(OnlineLyricsDex.STR);
   }else if(op>=0x0a&&op<=0x0d){if(op==0x0c&&previousContextUri)fields.put(word>>>8,trackUri);else fields.remove(word>>>8);}
   else if(op==0x12)fields.remove((word>>>8)&15);else if(op>=0x13&&op<=0x1c||op==0x22||op>=0x44&&op<=0x4a||op>=0x60&&op<=0x66||op>=0x2d&&op<=0x31||op>=0x90&&op<=0xaf||op>=0xd8&&op<=0xe2)fields.remove(word>>>8);
   else if(op==0x20||op==0x21||op==0x23||op>=0x7b&&op<=0x8f||op>=0xb0&&op<=0xd7)fields.remove((word>>>8)&15);
   else if(op>=1&&op<=6){if(op==1||op==4)fields.remove((word>>>8)&15);else if(op==2||op==5)fields.remove(word>>>8);else fields.remove(d.u16(p+2));}
   else if(op>=0x28&&op<=0x2c||op>=0x32&&op<=0x3d||op>=0x0e&&op<=0x11)fields.clear();
  }
 }
 private static void copy(Map<Integer,OnlineLyricsDex.Field> m,int a,int b){OnlineLyricsDex.Field f=m.get(b);if(f==null)m.remove(a);else m.put(a,f);}
 private static boolean invoke(int op){return op>=0x6e&&op<=0x72||op>=0x74&&op<=0x78;}
 private static int[] registers(OnlineLyricsDex.Reader d,int p,int op,int word){int n=op>=0x74?word>>>8:word>>>12;if(n>16)throw new IllegalArgumentException("fullscreen invoke bound");int[] a=new int[n];int packed=d.u16(p+4);for(int i=0;i<n;i++)a[i]=op>=0x74?packed+i:i==4?(word>>>8)&15:(packed>>>(4*i))&15;return a;}
 private static int width(OnlineLyricsDex.Reader d,int p,int end){int word=d.u16(p),op=word&255;long w;
  if(op==0&&(word>>>8)!=0){int kind=word>>>8,size=d.u16(p+2);if(kind==1)w=4L+2L*size;else if(kind==2)w=2L+4L*size;else if(kind==3)w=4L+(Integer.toUnsignedLong(d.u32(p+4))*size+1)/2;else throw new IllegalArgumentException("fullscreen payload");}
  else{if(op>=0xe3||op>=0x3e&&op<=0x43||op==0x73||op==0x79||op==0x7a)throw new IllegalArgumentException("fullscreen unsupported opcode");w=CarPlusFeatureDex.insnWidthUnits(op);}if(w<1||w>(end-p)/2)throw new IllegalArgumentException("fullscreen instruction bounds");return (int)w;
 }
}
