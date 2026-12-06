package com.droidforge.spotifycarbridge;
import java.io.*;import java.nio.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.zip.*;
/** Bounded semantic call graph: normal NPV request -> Rx Single -> known proto-converted colour model.
 * Obfuscated identities and constructor-field bindings are discovered, never guessed or persisted. */
final class OnlineLyricsDex {
 static final String STR="Ljava/lang/String;",OBJ="Ljava/lang/Object;",LIST="Ljava/util/List;",ARRAY="Ljava/util/ArrayList;",SINGLE="Lio/reactivex/rxjava3/core/Single;";
 static final String ERROR="Error loading lyrics from NPV element",TRANSLATION="Error loading translated lyrics from NPV; retrying original lyrics";
 static final Set<String> PROTOS=new HashSet<>(Arrays.asList("Lcom/spotify/lyrics/serviceretrofit/proto/ColorLyricsResponse;","Lcom/spotify/lyrics/serviceretrofit/proto/v3/LyricsWrapperResponse;"));
 static final class Field {final String owner,name,type;Field(String o,String n,String t){owner=o;name=n;type=t;}String key(){return owner+"#"+name+":"+type;}}
 static final class Method {final String owner,name,ret;final List<String> args;Method(String o,String n,String r,List<String>a){owner=o;name=n;ret=r;args=a;}String key(){return owner+"#"+name+args+ret;}}
 static final class Ctor {final Method method;final Map<Integer,Field> fields=new HashMap<>();boolean straight=true;Ctor(Method m){method=m;}}
 static final class Evidence {final Set<String> strings=new HashSet<>(),casts=new HashSet<>(),created=new HashSet<>();final List<Method> calls=new ArrayList<>();final Map<String,Set<String>> enumLinks=new HashMap<>();final Set<String> capProven=new HashSet<>();}
 static final class Result {final Set<String> roots=new HashSet<>(),rxMethods=new HashSet<>();final Map<String,Field> rootFields=new HashMap<>();final Map<String,Ctor> payloads=new HashMap<>(),lines=new HashMap<>();final Map<String,Set<String>> parcelCasts=new HashMap<>();final List<Evidence> contexts=new ArrayList<>();final Set<String> syncEnums=new HashSet<>();final Map<String,Evidence> parcels=new HashMap<>();int dexCount;long bytes;}
 static final class Plan {final Method request;final String root;final Field payloadField;final Ctor payload,line;Plan(Method m,String r,Field f,Ctor p,Ctor l){request=m;root=r;payloadField=f;payload=p;line=l;}}
 static <T>T unique(List<T> a,String what){if(a.size()!=1)throw new IllegalStateException(what+" count="+a.size());return a.get(0);}
 static boolean payload(List<String>a){return a.size()==9&&a.get(0).equals(LIST)&&a.get(1).equals("I")&&a.get(2).equals(LIST)&&a.get(3).equals(STR)&&a.get(4).equals("Z")&&custom(a.get(5))&&custom(a.get(6))&&a.get(7).equals("I")&&a.get(8).equals(LIST);}
 static boolean line(List<String>a){return a.size()==3&&a.get(0).equals("J")&&a.get(1).equals(STR)&&(a.get(2).equals(ARRAY)||a.get(2).equals(LIST));}
 static boolean custom(String t){return t.startsWith("L")&&!t.startsWith("Ljava/")&&!t.startsWith("Landroid/");}
 static boolean request(Method m){return m.ret.equals(SINGLE)&&m.args.size()==4&&m.args.get(0).equals(STR)&&m.args.get(1).equals(STR)&&custom(m.args.get(2))&&m.args.get(3).equals(STR);}
 static boolean context(Method m){return m.ret.equals(OBJ)&&m.args.size()==5&&custom(m.args.get(0))&&m.args.get(1).equals(STR)&&m.args.get(2).equals(STR)&&m.args.get(3).equals(STR)&&custom(m.args.get(4));}
 static Plan resolve(Result r){
  if(!r.rxMethods.containsAll(Arrays.asList("doOnSuccess","doOnError")))throw new IllegalStateException("public Rx observer operators missing");
  String root=unique(new ArrayList<>(r.roots),"online colour-model");Map<String,Method> requests=new LinkedHashMap<>();
  for(Evidence e:r.contexts){boolean typed=false;for(Method m:e.calls)if(m.name.equals("<init>")&&e.created.contains(m.owner)&&m.args.equals(Arrays.asList(STR,STR,STR,root)))typed=true;
   if(typed)for(Method m:e.calls)if(request(m))requests.put(m.key(),m);
  }
  Method req=unique(new ArrayList<>(requests.values()),"context-bound lyrics request");List<Field> owned=new ArrayList<>();
  for(Field f:r.rootFields.values())if(f.owner.equals(root)&&r.payloads.containsKey(f.type))owned.add(f);
  Field payloadField=unique(owned,"colour payload field");Ctor p=r.payloads.get(payloadField.type);
  if(!p.straight||p.fields.size()!=p.method.args.size())throw new IllegalStateException("payload constructor data flow");
  Evidence parcel=r.parcels.get(p.method.owner);
  if(parcel==null||!parcel.capProven.contains(p.fields.get(7).key()))throw new IllegalStateException("cap enum numeric semantics unproven");
  Set<String> enums=new HashSet<>(parcel.enumLinks.getOrDefault(p.fields.get(1).key(),Collections.emptySet()));enums.retainAll(r.syncEnums);
  if(enums.size()!=1)throw new IllegalStateException("sync enum numeric semantics unproven");
  Set<String> casts=r.parcelCasts.getOrDefault(p.method.owner,Collections.emptySet());List<Ctor> lines=new ArrayList<>();
  for(Ctor c:r.lines.values())if(casts.contains(c.method.owner)&&c.straight&&c.fields.size()==c.method.args.size())lines.add(c);
  return new Plan(req,root,payloadField,p,unique(lines,"payload lyric-line type"));
 }
 static Result scan(File apk)throws IOException {Result r=new Result();try(ZipFile z=new ZipFile(apk)){Enumeration<? extends ZipEntry> it=z.entries();while(it.hasMoreElements()){
  ZipEntry e=it.nextElement();if(!e.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex"))continue;
  if(++r.dexCount>80||e.getSize()<0||e.getSize()>64L*1024*1024||(r.bytes+=e.getSize())>512L*1024*1024)throw new IOException("online dex limits");
  try(InputStream in=z.getInputStream(e);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[32768];int n;long total=0;while((n=in.read(b))!=-1){if((total+=n)>64L*1024*1024)throw new IOException("online dex read limit");out.write(b,0,n);}scanDex(out.toByteArray(),r);}
 }}return r;}
 static void scanDex(byte[] data,Result r){new Reader(data).scan(r);}
 static String binary(String d){return d.substring(1,d.length()-1).replace('/','.');}
 static final class Reader {
  final byte[] data;final ByteBuffer b;String[] strings,types;String[][] params;String[] returns;Field[] fields;Method[] methods;
  Reader(byte[]d){if(d==null||d.length<112||d[0]!='d'||d[1]!='e'||d[2]!='x'||d[3]!='\n')throw new IllegalArgumentException("online dex header");data=d;b=ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);}
  void range(int p,long n){if(p<0||n<0||(long)p+n>data.length)throw new IllegalArgumentException("online bounds");}
  int u32(int p){range(p,4);return b.getInt(p);}int u16(int p){range(p,2);return b.getShort(p)&65535;}
  int count(int p){int n=u32(p);if(n<0||n>1000000)throw new IllegalArgumentException("online table limit");return n;}
  int table(int p,int n,int w){int o=u32(p);range(o,(long)n*w);return o;}int idx(int n,int size){if(n<0||n>=size)throw new IllegalArgumentException("online index");return n;}
  int leb(int[]p){int v=0;for(int s=0;s<35;s+=7){range(p[0],1);int x=data[p[0]++]&255;if(s==28&&(x&0xf0)!=0)throw new IllegalArgumentException("online uleb overflow");v|=(x&127)<<s;if((x&128)==0)return v;}throw new IllegalArgumentException("online uleb");}
  void scan(Result r){
   Set<String> colourRefs=initTables();int nc=count(96),co=table(100,nc,32),nt=types.length,nm=methods.length;boolean hasAnchors=Arrays.asList(strings).contains(ERROR)&&Arrays.asList(strings).contains(TRANSLATION);
   for(Field f:fields)if(colourRefs.contains(f.owner)){r.rootFields.put(f.key(),f);if(r.rootFields.size()>128)throw new IllegalArgumentException("online root field limit");}
   for(int ci=0;ci<nc;ci++){int off=u32(co+32*ci+24);if(off==0)continue;int[]p={off};int sf=leb(p),inf=leb(p),dm=leb(p),vm=leb(p);if((long)sf+inf+dm+vm>20000)throw new IllegalArgumentException("online member limit");for(int j=0;j<sf+inf;j++){leb(p);leb(p);}
    String owner=types[idx(u32(co+32*ci),nt)];
    for(int group=0;group<2;group++){int id=0,n=group==0?dm:vm;for(int j=0;j<n;j++){id+=leb(p);int flags=leb(p),code=leb(p);Method m=methods[idx(id,nm)];if(!owner.equals(m.owner))throw new IllegalArgumentException("online owner");
     if((flags&8)==0&&m.owner.equals(SINGLE)&&m.ret.equals(SINGLE)&&m.args.equals(Arrays.asList("Lio/reactivex/rxjava3/functions/Consumer;"))&&(m.name.equals("doOnSuccess")||m.name.equals("doOnError")))r.rxMethods.add(m.name);
     if((flags&8)!=0&&m.args.size()==1&&PROTOS.contains(m.args.get(0))&&custom(m.ret)&&!m.owner.startsWith("Lcom/spotify/lyrics/serviceretrofit/proto/"))r.roots.add(m.ret);
     boolean payloadCtor=m.name.equals("<init>")&&payload(m.args),lineCtor=m.name.equals("<init>")&&line(m.args);Ctor ctor=(payloadCtor||lineCtor)?new Ctor(m):null;
     boolean caller=hasAnchors&&context(m),parcel=m.name.equals("writeToParcel")&&r.payloads.containsKey(owner);boolean enumHelper=m.args.equals(Arrays.asList("I"))&&m.ret.equals(STR)&&(flags&8)!=0;
     if(code!=0&&(ctor!=null||caller||parcel||enumHelper)){Evidence evidence=code(code,m,ctor);
      if(ctor!=null){Map<String,Ctor> map=payloadCtor?r.payloads:r.lines;if(map.put(owner,ctor)!=null)throw new IllegalArgumentException("online constructor ambiguous");if(map.size()>256)throw new IllegalArgumentException("online candidates limit");}
      if(parcel){r.parcelCasts.put(owner,evidence.casts);r.parcels.put(owner,evidence);}
      if(enumHelper&&evidence.strings.containsAll(Arrays.asList("UNSYNCED","LINE_SYNCED","SYLLABLE_SYNCED"))&&"UNSYNCED".equals(enumValue(code,code+16,1,null,u16(code)-u16(code+2)))&&"LINE_SYNCED".equals(enumValue(code,code+16,2,null,u16(code)-u16(code+2)))&&"SYLLABLE_SYNCED".equals(enumValue(code,code+16,3,null,u16(code)-u16(code+2))))r.syncEnums.add(m.key());
      if(caller&&evidence.strings.contains(ERROR)&&evidence.strings.contains(TRANSLATION)){r.contexts.add(evidence);if(r.contexts.size()>16)throw new IllegalArgumentException("online context limit");}
     }
    }}
   }
  }
  Set<String> initTables(){
   int ns=count(56),so=table(60,ns,4),nt=count(64),to=table(68,nt,4),np=count(72),po=table(76,np,12),nf=count(80),fo=table(84,nf,8),nm=count(88),mo=table(92,nm,8),nc=count(96),co=table(100,nc,32);
   strings=new String[ns];long stringBytes=0;for(int i=0;i<ns;i++){int[]p={u32(so+4*i)};leb(p);int end=p[0];while(end<data.length&&data[end]!=0)end++;if(end==data.length||end-p[0]>65535||(stringBytes+=end-p[0])>32L*1024*1024)throw new IllegalArgumentException("online string limit");strings[i]=new String(data,p[0],end-p[0],StandardCharsets.UTF_8);}
   types=new String[nt];for(int i=0;i<nt;i++)types[i]=strings[idx(u32(to+4*i),ns)];params=new String[np][];returns=new String[np];
   for(int i=0;i<np;i++){returns[i]=types[idx(u32(po+12*i+4),nt)];int off=u32(po+12*i+8);if(off==0){params[i]=new String[0];continue;}int n=u32(off);if(n<0||n>255)throw new IllegalArgumentException("online prototype");range(off+4,2L*n);params[i]=new String[n];for(int j=0;j<n;j++)params[i][j]=types[idx(u16(off+4+2*j),nt)];}
   fields=new Field[nf];for(int i=0;i<nf;i++)fields[i]=new Field(types[idx(u16(fo+8*i),nt)],strings[idx(u32(fo+8*i+4),ns)],types[idx(u16(fo+8*i+2),nt)]);
   methods=new Method[nm];Set<String> colourRefs=new HashSet<>();for(int i=0;i<nm;i++){int proto=idx(u16(mo+8*i+2),np);Method m=new Method(types[idx(u16(mo+8*i),nt)],strings[idx(u32(mo+8*i+4),ns)],returns[proto],Arrays.asList(params[proto]));methods[i]=m;if(m.args.size()==1&&PROTOS.contains(m.args.get(0))&&custom(m.ret)&&!m.owner.startsWith("Lcom/spotify/lyrics/serviceretrofit/proto/"))colourRefs.add(m.ret);}
   return colourRefs;
  }
  private String enumValue(int code,int pc,int input,String targetField,int inputRegister){
   try{Object[] regs=new Object[u16(code)];if(inputRegister>=0)regs[idx(inputRegister,regs.length)]=input;int end=code+16+2*u32(code+12);
    for(int steps=0;steps<64&&pc>=code+16&&pc<end;steps++){
     int word=u16(pc),op=word&255,w=CarPlusFeatureDex.insnWidthUnits(op),next=pc+2*w;if(next>end)return null;
     if(op==0x12){int val=word>>>12;if(val>=8)val-=16;regs[idx((word>>>8)&15,regs.length)]=val;}
     else if(op==0x13)regs[idx(word>>>8,regs.length)]=(int)(short)u16(pc+2);
     else if(op==0x14)regs[idx(word>>>8,regs.length)]=u32(pc+2);
     else if(op==0x1a||op==0x1b)regs[idx(word>>>8,regs.length)]=strings[idx(op==0x1a?u16(pc+2):u32(pc+2),strings.length)];
     else if(op==1||op==7)regs[idx((word>>>8)&15,regs.length)]=regs[idx((word>>>12)&15,regs.length)];
     else if(op==2||op==8)regs[idx(word>>>8,regs.length)]=regs[idx(u16(pc+2),regs.length)];
     else if(op==3||op==9)regs[idx(u16(pc+2),regs.length)]=regs[idx(u16(pc+4),regs.length)];
     else if(op==0x52){Field f=fields[idx(u16(pc+2),fields.length)];if(!f.key().equals(targetField))return null;regs[idx((word>>>8)&15,regs.length)]=input;}
     else if(op>=0x32&&op<=0x3d){Object av=regs[idx(op<=0x37?(word>>>8)&15:word>>>8,regs.length)];Object bv=op<=0x37?regs[idx((word>>>12)&15,regs.length)]:Integer.valueOf(0);if(!(av instanceof Integer)||!(bv instanceof Integer))return null;int a=(Integer)av,b=(Integer)bv,k=op<=0x37?op-0x32:op-0x38;boolean yes=k==0?a==b:k==1?a!=b:k==2?a<b:k==3?a>=b:k==4?a>b:a<=b;if(yes)next=pc+2*(short)u16(pc+2);}
     else if(op==0x28)next=pc+2*(byte)(word>>>8);else if(op==0x29)next=pc+2*(short)u16(pc+2);else if(op==0x2a)next=pc+2*u32(pc+2);
     else if(op==0x11){Object out=regs[idx(word>>>8,regs.length)];return out instanceof String?(String)out:null;}
     else if(op==0x6e||op==0x74){Method called=methods[idx(u16(pc+2),methods.length)];if(!called.owner.equals("Landroid/os/Parcel;")||!called.name.equals("writeString")||!called.args.equals(Arrays.asList(STR)))return null;int arg=op==0x74?u16(pc+4)+1:(u16(pc+4)>>>4)&15;Object out=regs[idx(arg,regs.length)];return out instanceof String?(String)out:null;}
     else return null;pc=next;
    }
   }catch(RuntimeException invalid){return null;}return null;
  }

  Evidence code(int code,Method m,Ctor ctor){range(code,16);int n=u32(code+12);if(n<0||n>1000000)throw new IllegalArgumentException("online code limit");range(code+16,2L*n);int start=code+16,end=start+2*n;Evidence e=new Evidence();int[] origins=null;
   if(ctor!=null){int regs=u16(code),ins=u16(code+2);if(regs<ins)throw new IllegalArgumentException("online registers");origins=new int[regs];Arrays.fill(origins,-1);int at=regs-ins;origins[at++]=-2;for(int j=0;j<m.args.size();j++){int slots=m.args.get(j).equals("J")||m.args.get(j).equals("D")?2:1;for(int k=0;k<slots;k++){if(at>=regs)throw new IllegalArgumentException("online incoming registers");origins[at++]=j;}}}
   String[] fromField=m.name.equals("writeToParcel")?new String[u16(code)]:null;int previous=start;
   for(int p=start;p<end;){int word=u16(p),op=word&255,w;
    if(op==0&&(word>>>8)!=0){int kind=word>>>8,size=u16(p+2);long units;if(kind==1)units=4L+2L*size;else if(kind==2)units=2L+4L*size;else if(kind==3){long len=Integer.toUnsignedLong(u32(p+4));units=4L+(len*size+1)/2;}else throw new IllegalArgumentException("online payload");if(units>(end-p)/2)throw new IllegalArgumentException("online payload bounds");p+=(int)units*2;continue;}
    if((op>=0x3e&&op<=0x43)||op==0x73||op==0x79||op==0x7a||(op>=0xe3&&op<=0xf9))throw new IllegalArgumentException("online opcode");w=CarPlusFeatureDex.insnWidthUnits(op);if(w<1||p+2L*w>end)throw new IllegalArgumentException("online instruction bounds");
    if(op==0x1a||op==0x1b)e.strings.add(strings[idx(op==0x1a?u16(p+2):u32(p+2),strings.length)]);
    if(op==0x1f)e.casts.add(types[idx(u16(p+2),types.length)]);if(op==0x22)e.created.add(types[idx(u16(p+2),types.length)]);
    if((op>=0x6e&&op<=0x72)||(op>=0x74&&op<=0x78)){
     Method called=methods[idx(u16(p+2),methods.length)];e.calls.add(called);
     if(fromField!=null&&called.args.equals(Arrays.asList("I"))&&called.ret.equals(STR)){
      boolean stat=op==0x71||op==0x77;int reg=op>=0x74?u16(p+4)+(stat?0:1):(stat?u16(p+4)&15:(u16(p+4)>>>4)&15);
      String field=fromField[idx(reg,fromField.length)];if(field!=null)e.enumLinks.computeIfAbsent(field,k->new HashSet<>()).add(called.key());
     }
    }
    if(fromField!=null){
     if(op>=0x52&&op<=0x58){int reg=(word>>>8)&15;Field f=fields[idx(u16(p+2),fields.length)];fromField[idx(reg,fromField.length)]=f.key();
      if(op==0x52&&f.type.equals("I")){int pre=u16(previous)&255;int begin=(pre==0x12||pre==0x13||pre==0x14)?previous:p;
       if("NONE".equals(enumValue(code,begin,1,f.key(),-1))&&"UNCAPPED".equals(enumValue(code,begin,2,f.key(),-1))&&"CAPPED".equals(enumValue(code,begin,3,f.key(),-1)))e.capProven.add(f.key());
      }
     }else if(op==1||op==4||op==7)fromField[idx((word>>>8)&15,fromField.length)]=fromField[idx((word>>>12)&15,fromField.length)];
     else if(op==2||op==5||op==8)fromField[idx(word>>>8,fromField.length)]=fromField[idx(u16(p+2),fromField.length)];
     else if(op==3||op==6||op==9)fromField[idx(u16(p+2),fromField.length)]=fromField[idx(u16(p+4),fromField.length)];
     else if(op>=0x0a&&op<=0x0d)fromField[idx(word>>>8,fromField.length)]=null;
     else if(op==0x12)fromField[idx((word>>>8)&15,fromField.length)]=null;
     else if(op>=0x13&&op<=0x1c)fromField[idx(word>>>8,fromField.length)]=null;
    }
    if(ctor!=null){
     if((op>=0x28&&op<=0x2c)||(op>=0x32&&op<=0x3d))ctor.straight=false;
     if(op==1||op==4||op==7){int a=(word>>>8)&15,b=(word>>>12)&15;origins[idx(a,origins.length)]=origins[idx(b,origins.length)];}
     else if(op==2||op==5||op==8)origins[idx(word>>>8,origins.length)]=origins[idx(u16(p+2),origins.length)];
     else if(op==3||op==6||op==9)origins[idx(u16(p+2),origins.length)]=origins[idx(u16(p+4),origins.length)];
     else if(op>=0x59&&op<=0x5f){int a=(word>>>8)&15,b=(word>>>12)&15;Field f=fields[idx(u16(p+2),fields.length)];int arg=origins[idx(a,origins.length)];if(origins[idx(b,origins.length)]==-2&&arg>=0&&f.owner.equals(m.owner)&&f.type.equals(m.args.get(arg))){Field old=ctor.fields.put(arg,f);if(old!=null&&!old.key().equals(f.key()))ctor.straight=false;}}
     else if(op>=0x0a&&op<=0x0d)origins[idx(word>>>8,origins.length)]=-1;
     else if(op==0x12)origins[idx((word>>>8)&15,origins.length)]=-1;
     else if(op>=0x13&&op<=0x1c)origins[idx(word>>>8,origins.length)]=-1;
    }
    previous=p;p+=2*w;
   }return e;
  }
 }
}
