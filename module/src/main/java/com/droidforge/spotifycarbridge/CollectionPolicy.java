package com.droidforge.spotifycarbridge;
/** The posted native save/remove action is authoritative. Rating/thumbs are not library saving. */
final class CollectionPolicy {
 static final String PREFIX="com.spotify.app.music.scopes.utils.action.player.NOTIFICATION_";
 static final String ADD=PREFIX+"ADD_TO_COLLECTION", REMOVE=PREFIX+"REMOVE_FROM_COLLECTION";
 static final String RECEIVER="com.spotify.musicappplatform.state.pendingintentreceiver.PendingIntentBroadcastReceiver";
 static final String ACTION="com.droidforge.spotifycarbridge.action.COLLECT_V036";
 static final String MARK="com.droidforge.spotifycarbridge.COLLECT_V036";
 static final String STATE="ucar.media.metadata.COLLECT_STATE";
 static int current(String action){return ADD.equals(action)?0:REMOVE.equals(action)?1:-1;}
 static boolean track(String uri){if(uri==null||uri.length()!=36||!uri.startsWith("spotify:track:"))return false;for(int i=14;i<36;i++){char c=uri.charAt(i);if(!((c>='A'&&c<='Z')||(c>='a'&&c<='z')||(c>='0'&&c<='9')))return false;}return true;}
 static boolean command(String pkg,String expected,String current,int state,boolean wanted,boolean pending){
  return "com.spotify.music".equals(pkg)&&expected!=null&&!expected.isEmpty()&&expected.equals(current)&&state>=0&&state<=1&&pending&&((state==1)!=wanted);
 }
 static boolean caller(String pkg,int uid,int expectedUid,String[] packages){if(!"com.oplus.ocar".equals(pkg)||uid<0||uid!=expectedUid||packages==null)return false;for(String s:packages)if(pkg.equals(s))return true;return false;}
}
