package com.droidforge.spotifycarbridge;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
/** Constructor prototypes only; no mixed-width bytecode string guessing and no fixed obfuscated names. */
final class LyricsShapeDex {
 static final class Result {final Set<String> entity=new HashSet<>(),lineA=new HashSet<>(),lineB=new HashSet<>();Set<String> lines(){Set<String>s=new HashSet<>(lineA);s.retainAll(lineB);return s;}}
 static Result scan(File apk)throws Exception {
  Result all=new Result();int count=0;long total=0;
  try(ZipFile z=new ZipFile(apk)){Enumeration<? extends ZipEntry> entries=z.entries();while(entries.hasMoreElements()){
   ZipEntry e=entries.nextElement();if(!e.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex"))continue;
   if(++count>80||e.getSize()<0||e.getSize()>64L*1024*1024||(total+=e.getSize())>512L*1024*1024)throw new IOException("dex limits");
   try(InputStream in=z.getInputStream(e);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[32768];int n;long read=0;while((n=in.read(b))>=0){if((read+=n)>64L*1024*1024)throw new IOException("dex limit");out.write(b,0,n);}scanDex(out.toByteArray(),all);}
  }}return all;
 }
 static void scanDex(byte[] d,Result out){
  if(d==null||d.length<112||d[0]!='d'||d[1]!='e'||d[2]!='x'||d[3]!='\n')throw new IllegalArgumentException("dex header");
  ByteBuffer b=ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
  int ns=count(b,56),os=off(b,60,ns,4),nt=count(b,64),ot=off(b,68,nt,4),np=count(b,72),op=off(b,76,np,12),nm=count(b,88),om=off(b,92,nm,8),nc=count(b,96),oc=off(b,100,nc,32);
  String[] strings=new String[ns];for(int i=0;i<ns;i++){int at=b.getInt(os+4*i);int used=0;while(true){if(at<0||at>=d.length||++used>5)throw new IllegalArgumentException("string uleb");if((d[at++]&128)==0)break;}int end=at;while(end<d.length&&d[end]!=0)end++;if(end==d.length)throw new IllegalArgumentException("string bounds");strings[i]=new String(d,at,end-at,StandardCharsets.UTF_8);}
  String[] types=new String[nt];for(int i=0;i<nt;i++)types[i]=strings[index(b.getInt(ot+4*i),ns)];
  Set<String> defined=new HashSet<>();for(int i=0;i<nc;i++)defined.add(types[index(b.getInt(oc+32*i),nt)]);
  String[][] protos=new String[np][];for(int i=0;i<np;i++){int at=b.getInt(op+12*i+8);if(at==0){protos[i]=new String[0];continue;}range(at,4,d.length);int n=b.getInt(at);if(n<0||n>255)throw new IllegalArgumentException("prototype limit");range(at+4,n*2,d.length);String[] args=new String[n];for(int j=0;j<n;j++)args[j]=types[index(b.getShort(at+4+2*j)&65535,nt)];protos[i]=args;}
  for(int i=0;i<nm;i++){int at=om+8*i;String owner=types[index(b.getShort(at)&65535,nt)];if(!defined.contains(owner)||!"<init>".equals(strings[index(b.getInt(at+4),ns)]))continue;String[] args=protos[index(b.getShort(at+2)&65535,np)];String name=owner.substring(1,owner.length()-1).replace('/','.');
   if(args.length==9&&prefix(args,"Ljava/lang/String;","Ljava/util/List;","I","Ljava/util/List;","Ljava/lang/String;","Z")&&custom(args[6])&&custom(args[7])&&custom(args[8]))out.entity.add(name);
   if(Arrays.equals(args,new String[]{"J","Ljava/lang/String;","Ljava/util/ArrayList;"}))out.lineA.add(name);
   if(Arrays.equals(args,new String[]{"I","J","Ljava/lang/String;","Ljava/util/List;"}))out.lineB.add(name);
  }
 }
 private static boolean custom(String s){return s.startsWith("L")&&!s.startsWith("Ljava/")&&!s.startsWith("Landroid/");}
 private static boolean prefix(String[] a,String...p){for(int i=0;i<p.length;i++)if(!p[i].equals(a[i]))return false;return true;}
 private static int index(int i,int count){if(i<0||i>=count)throw new IllegalArgumentException("dex index");return i;}
 private static int count(ByteBuffer b,int p){int n=b.getInt(p);if(n<0||n>1000000)throw new IllegalArgumentException("table count");return n;}
 private static int off(ByteBuffer b,int p,int n,int width){int o=b.getInt(p);range(o,(long)n*width,b.capacity());return o;}
 private static void range(int off,long len,int size){if(off<0||len<0||(long)off+len>size)throw new IllegalArgumentException("dex bounds");}
}
