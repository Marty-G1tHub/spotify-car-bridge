package com.droidforge.spotifycarbridge;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Executable;
import java.util.ArrayList;
import java.util.List;
/** New groups are isolated from the frozen 0.3.5 hooks. */
final class HookGroup036 {
 interface Installer { XposedInterface.HookHandle add(Executable target,XposedInterface.Hooker hooker); }
 private final Installer installer;
 private final HookState state=new HookState();
 private final List<XposedInterface.HookHandle> added=new ArrayList<>();
 HookGroup036(Installer installer){this.installer=installer;}
 synchronized void add(Executable m,XposedInterface.Hooker h){state.checkOpen();added.add(installer.add(m,chain->state.active()?h.intercept(chain):chain.proceed()));}
 synchronized void commit(){state.commit();}
 void rollback(){List<XposedInterface.HookHandle> remove; synchronized(this){state.close();remove=new ArrayList<>(added);added.clear();}for(int i=remove.size()-1;i>=0;i--)try{remove.get(i).unhook();}catch(Throwable ignored){}}
}
