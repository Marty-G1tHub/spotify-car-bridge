package com.droidforge.spotifycarbridge;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Bounded, read-only structural plan. No persistent class-name cache or application code execution. */
final class CarPlusCompatDex {
 static final String APPS="Lcom/oplus/ocar/appmanager/impl/OCarApps;", MODEL="Lcom/oplus/ocar/carcontrol/CertifiedAppInfo;";
 static final String LIST="Ljava/util/List;", CONT="Lkotlin/coroutines/Continuation;", OBJ="Ljava/lang/Object;";
 static final class FieldRef {final String owner,name,type;FieldRef(String o,String n,String t){owner=o;name=n;type=t;}String key(){return owner+"#"+name+":"+type;}}
 static final class MethodRef {
  final String owner,name,ret;final List<String> args;final int flags;String getterField;
  final Set<String> calls=new HashSet<>(),created=new HashSet<>();
  MethodRef(String o,String n,String r,List<String>a,int f){owner=o;name=n;ret=r;args=a;flags=f;}
  String key(){return owner+"#"+name+args+ret;}boolean stat(){return (flags&8)!=0;}
 }
 static final class ClassInfo {final String owner;final List<FieldRef> fields=new ArrayList<>();final List<MethodRef> methods=new ArrayList<>();final Set<String> interfaces=new HashSet<>();ClassInfo(String o){owner=o;}}
 static final class Result {
  final Map<String,ClassInfo> classes=new LinkedHashMap<>();int dexCount;long dexBytes;
  MethodRef funnel(){ClassInfo c=classes.get(APPS);if(c==null)return null;List<MethodRef> m=new ArrayList<>();for(MethodRef x:c.methods)if(x.stat()&&OBJ.equals(x.ret)&&x.args.equals(Arrays.asList(APPS,LIST,CONT)))m.add(x);return unique(m,"certified funnel");}
  MethodRef collector(){MethodRef f=funnel();if(f==null)return null;List<MethodRef> found=new ArrayList<>();for(ClassInfo c:classes.values()){
   if(!c.interfaces.contains("Lkotlinx/coroutines/flow/FlowCollector;"))continue;
   int captured=0;for(FieldRef field:c.fields)if(APPS.equals(field.type))captured++;if(captured!=1)continue;
   for(MethodRef m:c.methods)if(!m.stat()&&OBJ.equals(m.ret)&&m.args.equals(Arrays.asList(LIST,CONT))){
    boolean linked=m.calls.contains(f.key());for(String made:m.created){ClassInfo nested=classes.get(made);if(nested!=null)for(MethodRef n:nested.methods)if(n.calls.contains(f.key()))linked=true;}
    if(linked)found.add(m);
   }
  }return unique(found,"certified collector");}
  ClassInfo model(){return classes.get(MODEL);}
 }
 static <T>T unique(List<T> values,String role){if(values.size()>1)throw new IllegalStateException(role+" ambiguous count="+values.size());return values.isEmpty()?null:values.get(0);}
 static Result scan(File apk)throws IOException {
  Result r=new Result();try(ZipFile z=new ZipFile(apk)){Enumeration<? extends ZipEntry> e=z.entries();while(e.hasMoreElements()){
   ZipEntry x=e.nextElement();if(!x.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex"))continue;
   if(++r.dexCount>80||x.getSize()<0||x.getSize()>64L*1024*1024||(r.dexBytes+=x.getSize())>512L*1024*1024)throw new IOException("compat dex limits");
   try(InputStream in=z.getInputStream(x);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[32768];int n;long total=0;while((n=in.read(b))!=-1){if((total+=n)>64L*1024*1024)throw new IOException("compat dex read limit");out.write(b,0,n);}scanDex(out.toByteArray(),r);}
  }}return r;
 }
 static void scanDex(byte[] d,Result out){new Reader(d).scan(out);}
 static String binary(String desc){return desc.substring(1,desc.length()-1).replace('/','.');}
 private static final class Reader {
  final byte[] d;final ByteBuffer b;String[] strings,types;String[][] params;String[] returns;FieldRef[] fields;MethodRef[] methods;
  Reader(byte[] data){if(data==null||data.length<112||data[0]!='d'||data[1]!='e'||data[2]!='x'||data[3]!='\n')throw new IllegalArgumentException("compat dex header");d=data;b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);}
  void range(int p,long n){if(p<0||n<0||(long)p+n>d.length)throw new IllegalArgumentException("compat dex bounds");}
  int u32(int p){range(p,4);return b.getInt(p);}int u16(int p){range(p,2);return b.getShort(p)&65535;}
  int count(int p){int n=u32(p);if(n<0||n>1000000)throw new IllegalArgumentException("compat table limit");return n;}
  int table(int p,int n,int w){int o=u32(p);range(o,(long)n*w);return o;}
  int idx(int n,int max){if(n<0||n>=max)throw new IllegalArgumentException("compat index");return n;}
  int leb(int[] p){int v=0;for(int s=0;s<35;s+=7){range(p[0],1);int x=d[p[0]++]&255;if(s==28&&(x&0xf0)!=0)throw new IllegalArgumentException("compat uleb overflow");v|=(x&127)<<s;if((x&128)==0)return v;}throw new IllegalArgumentException("compat uleb");}
  void scan(Result out){
   int ns=count(56),so=table(60,ns,4),nt=count(64),to=table(68,nt,4),np=count(72),po=table(76,np,12),nf=count(80),fo=table(84,nf,8),nm=count(88),mo=table(92,nm,8),nc=count(96),co=table(100,nc,32);
   long stringBytes=0;strings=new String[ns];for(int i=0;i<ns;i++){int[] p={u32(so+4*i)};leb(p);int end=p[0];while(end<d.length&&d[end]!=0)end++;if(end==d.length||end-p[0]>65535||(stringBytes+=end-p[0])>32L*1024*1024)throw new IllegalArgumentException("compat string limit");strings[i]=new String(d,p[0],end-p[0],StandardCharsets.UTF_8);}
   types=new String[nt];for(int i=0;i<nt;i++)types[i]=strings[idx(u32(to+4*i),ns)];
   params=new String[np][];returns=new String[np];for(int i=0;i<np;i++){returns[i]=types[idx(u32(po+12*i+4),nt)];int at=u32(po+12*i+8);if(at==0){params[i]=new String[0];continue;}int n=u32(at);if(n<0||n>255)throw new IllegalArgumentException("compat proto");range(at+4,2L*n);params[i]=new String[n];for(int k=0;k<n;k++)params[i][k]=types[idx(u16(at+4+2*k),nt)];}
   fields=new FieldRef[nf];for(int i=0;i<nf;i++)fields[i]=new FieldRef(types[idx(u16(fo+8*i),nt)],strings[idx(u32(fo+8*i+4),ns)],types[idx(u16(fo+8*i+2),nt)]);
   methods=new MethodRef[nm];for(int i=0;i<nm;i++){int p=idx(u16(mo+8*i+2),np);methods[i]=new MethodRef(types[idx(u16(mo+8*i),nt)],strings[idx(u32(mo+8*i+4),ns)],returns[p],Arrays.asList(params[p]),0);}
   for(int i=0;i<nc;i++){int at=co+32*i;String owner=types[idx(u32(at),nt)];if(!owner.equals(MODEL)&&!owner.equals(APPS)&&!owner.startsWith(APPS.substring(0,APPS.length()-1)+"$"))continue;
    if(out.classes.size()>=512)throw new IllegalArgumentException("compat class limit");ClassInfo c=new ClassInfo(owner);if(out.classes.put(owner,c)!=null)throw new IllegalArgumentException("duplicate compat class");
    int it=u32(at+12);if(it!=0){int n=u32(it);if(n<0||n>256)throw new IllegalArgumentException("compat interfaces");range(it+4,2L*n);for(int k=0;k<n;k++)c.interfaces.add(types[idx(u16(it+4+2*k),nt)]);}
    int cd=u32(at+24);if(cd==0)continue;int[] p={cd};int sf=leb(p),inf=leb(p),dm=leb(p),vm=leb(p);if((long)sf+inf+dm+vm>20000)throw new IllegalArgumentException("compat member limit");
    for(int group=0;group<2;group++){int id=0,n=group==0?sf:inf;for(int k=0;k<n;k++){id+=leb(p);int flags=leb(p);FieldRef f=fields[idx(id,nf)];if(!f.owner.equals(owner))throw new IllegalArgumentException("compat field owner");if((flags&8)==0)c.fields.add(f);}}
    for(int group=0;group<2;group++){int id=0,n=group==0?dm:vm;for(int k=0;k<n;k++){id+=leb(p);int flags=leb(p),code=leb(p);MethodRef ref=methods[idx(id,nm)];if(!ref.owner.equals(owner))throw new IllegalArgumentException("compat method owner");MethodRef m=new MethodRef(owner,ref.name,ref.ret,ref.args,flags);c.methods.add(m);if(code!=0)code(code,m,owner.equals(MODEL));}}
   }
  }
  void code(int code,MethodRef m,boolean model){range(code,16);int n=u32(code+12);range(code+16,2L*n);int start=code+16,end=start+2*n;
   if(model){if(n==3&&m.args.isEmpty()&&!m.stat()){int first=u16(start),op=first&255,last=u16(start+4);if(op>=0x52&&op<=0x58&&(last&255)>=0x0f&&(last&255)<=0x11&&(last>>>8)==((first>>>8)&15)){FieldRef f=fields[idx(u16(start+2),fields.length)];if(f.owner.equals(MODEL)&&f.type.equals(m.ret))m.getterField=f.name;}}}
   for(int p=start;p<end;){int word=u16(p),op=word&255,w;
    if(op==0&&(word>>>8)!=0){int kind=word>>>8,size=u16(p+2);long units;if(kind==1)units=4L+2L*size;else if(kind==2)units=2L+4L*size;else if(kind==3){long len=Integer.toUnsignedLong(u32(p+4));units=4L+(len*size+1)/2;}else throw new IllegalArgumentException("compat payload");if(units>(end-p)/2)throw new IllegalArgumentException("compat payload bounds");p+=(int)units*2;continue;}
    if((op>=0x3e&&op<=0x43)||op==0x73||op==0x79||op==0x7a||(op>=0xe3&&op<=0xf9))throw new IllegalArgumentException("compat unknown opcode");
    w=CarPlusFeatureDex.insnWidthUnits(op);if(w<1||p+2L*w>end)throw new IllegalArgumentException("compat insn bounds");
    if(op==0x22)m.created.add(types[idx(u16(p+2),types.length)]);
    if((op>=0x6e&&op<=0x72)||(op>=0x74&&op<=0x78))m.calls.add(methods[idx(u16(p+2),methods.length)].key());p+=2*w;
   }
  }
 }
}
