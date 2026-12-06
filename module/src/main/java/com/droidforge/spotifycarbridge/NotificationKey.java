package com.droidforge.spotifycarbridge;
import java.util.Objects;
/** null tag is not the literal string "null". */
final class NotificationKey {
 final String tag;final int id;NotificationKey(String tag,int id){this.tag=tag;this.id=id;}
 @Override public boolean equals(Object v){return v instanceof NotificationKey&&id==((NotificationKey)v).id&&Objects.equals(tag,((NotificationKey)v).tag);}
 @Override public int hashCode(){return Objects.hash(tag,id);}
}
