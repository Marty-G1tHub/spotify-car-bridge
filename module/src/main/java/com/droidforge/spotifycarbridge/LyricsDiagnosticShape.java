package com.droidforge.spotifycarbridge;
/** Fixed-schema summaries only: never calls application values' toString(). */
final class LyricsDiagnosticShape {
 interface Values {boolean has(String key);Object get(String key);}
 static String type(Object v){if(v==null)return "NULL";if(v instanceof String)return "STRING";if(v instanceof Long)return "LONG";if(v instanceof Integer)return "INTEGER";return "OTHER";}
 static String field(Values v,String key,boolean status){
  if(!v.has(key))return "ABSENT";Object x=v.get(key);String t=type(x);
  if(status&&(x instanceof Long||x instanceof Integer)){long n=((Number)x).longValue();return t+":"+(n>=-1000&&n<=1000?Long.toString(n):"OUT_OF_RANGE");}
  return x instanceof String?t+":len="+((String)x).length():t;
 }
 static String describe(Values v){if(v==null)return "metadata=NULL";try{return "status="+field(v,LyricsPolicy.STATUS,true)+" whole="+field(v,LyricsPolicy.WHOLE,false)+" line="+field(v,LyricsPolicy.LINE,false);}catch(Throwable ignored){return "metadata=UNREADABLE";}}
 static String tokens(Object a,Object b){if(a==null||b==null)return "UNAVAILABLE";try{return a.equals(b)?"SAME":"DIFFERENT";}catch(Throwable ignored){return "ERROR";}}
}
