package com.droidforge.spotifycarbridge;
import java.util.function.Consumer;
/** Diagnostics must never replace the original application's return value or exception. */
final class SafeLog {
 static Consumer<String> wrap(Consumer<String> sink){return message->{try{sink.accept(message);}catch(Throwable ignored){}};}
}
