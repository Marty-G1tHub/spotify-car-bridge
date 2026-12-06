package com.droidforge.spotifycarbridge;
import java.util.*;
/** Exact MBS protocol identities. The verified Spotify codec wraps caller + "---" + route.
 * Semantic inspection NEVER changes an original MediaItem/mediaId, title, order or options. */
final class SpotifyTreePolicy {
 static final String HOME="spotify:home", RECENT="spotify:recently-played", BROWSE="spotify:browse", LIBRARY="spotify:collection", TRACKS="spotify:collection:tracks";
 static final String CALLER_PREFIX="com.oplus.ocar---";
 // 9.2.0.2053: w94.c removes exactly ?ubi=<signed int> before MBS dispatch;
 // td60.b maps these four stable Hubs identities to the same canonical routes.
 // These are protocol strings, NOT app identities, titles, numeric positions or guessed URI decoding.
 static String route(String id){
  if(id==null||id.length()>4096)return null;
  String value=id;
  if(value.startsWith(CALLER_PREFIX))value=value.substring(CALLER_PREFIX.length());
  if(value.indexOf("---")>=0)return null;
  int q=value.indexOf("?ubi=");
  if(q>=0){String number=value.substring(q+5);if(!signedInt(number))return null;value=value.substring(0,q);}
  if(value.indexOf('?')>=0||value.indexOf('#')>=0)return null;
  if(value.equals("com.spotify.androidauto.home"))return HOME;
  if(value.equals("com.spotify.recently-played"))return RECENT;
  if(value.equals("com.spotify.browse"))return BROWSE;
  if(value.equals("com.spotify.your-library"))return LIBRARY;
  return value;
 }
 private static boolean signedInt(String value){
  if(value.isEmpty()||value.length()>11)return false;int at=value.charAt(0)=='-'?1:0;if(at==value.length())return false;
  for(int i=at;i<value.length();i++)if(value.charAt(i)<'0'||value.charAt(i)>'9')return false;
  try{Integer.parseInt(value);return true;}catch(NumberFormatException invalid){return false;}
 }
 static String form(String id){
  String semantic=route(id);if(semantic==null||"OTHER".equals(role(id)))return "UNKNOWN";
  boolean wrapped=id.startsWith(CALLER_PREFIX),ubi=id.indexOf("?ubi=")>=0,hub=id.indexOf("com.spotify.")>=0;
  return (wrapped?"CALLER_":"PLAIN_")+(hub?"HUB":"URI")+(ubi?"_UBI":"");
 }
 static String role(String id){String value=route(id);if(HOME.equals(value))return "HOME";if(RECENT.equals(value))return "RECENT";if(BROWSE.equals(value))return "BROWSE";if(LIBRARY.equals(value))return "LIBRARY";if(TRACKS.equals(value))return "SAVED_TRACKS";return "OTHER";}
 static final class Node {final String id;final boolean browsable,playable;Node(String id,boolean b,boolean p){this.id=id;this.browsable=b;this.playable=p;}}
 static boolean semantic(Node n,String expected){return n!=null&&expected.equals(route(n.id));}
 static String actualId(List<Node> nodes,String expected){
  if(nodes==null)return null;String found=null;
  for(Node n:nodes)if(semantic(n,expected)){if(!n.browsable||found!=null)return null;found=n.id;}
  return found;
 }
 static boolean has(List<Node> nodes,String expected){return actualId(nodes,expected)!=null;}
 static String namespace(List<Node> nodes){
  boolean caller=false,plain=false;
  if(nodes!=null)for(Node n:nodes)if(n!=null&&!"OTHER".equals(role(n.id))){if(n.id.startsWith(CALLER_PREFIX))caller=true;else plain=true;}
  return caller?(plain?"MIXED":"CALLER_WRAPPED"):(plain?"LEGACY":"UNKNOWN");
 }
 static boolean homeReady(String pkg,List<Node> nodes){
  if(!"com.spotify.music".equals(pkg)||nodes==null||nodes.isEmpty()||nodes.size()>512||"MIXED".equals(namespace(nodes)))return false;
  for(String id:new String[]{HOME,BROWSE,LIBRARY})if(actualId(nodes,id)==null)return false;
  int recent=0;for(Node n:nodes)if(semantic(n,RECENT)){if(!n.browsable||++recent>1)return false;}
  return true;
 }
 // A matcher for a REAL descendant, not a fabricated item or subscription request.
 static String relatedId(List<Node> nodes,String observedRoot,String target){
  String actual=actualId(nodes,observedRoot);if(actual==null)return null;
  return actual.startsWith(CALLER_PREFIX)?CALLER_PREFIX+target:target;
 }
 static List<String> configKey(List<Node> nodes){return Arrays.asList(actualId(nodes,HOME),actualId(nodes,LIBRARY),actualId(nodes,BROWSE),actualId(nodes,RECENT),relatedId(nodes,LIBRARY,TRACKS));}
}
