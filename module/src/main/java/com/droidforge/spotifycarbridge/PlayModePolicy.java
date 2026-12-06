package com.droidforge.spotifycarbridge;
/** Pure policy: no fabricated support, unknown/group/off states remain stock. */
final class PlayModePolicy {
    static final long REPEAT=1L<<18, SHUFFLE=1L<<21;
    static int mode(String pkg,long actions,int repeat,int shuffle) {
        if(!"com.spotify.music".equals(pkg) || (actions&(REPEAT|SHUFFLE))!=(REPEAT|SHUFFLE)
                || repeat<0 || repeat>2 || shuffle<0 || shuffle>1) return -1;
        if(repeat==1 && shuffle==1) return -1; // Combined state has no single truthful UCar icon.
        if(shuffle==1) return 0;
        if(repeat==1) return 1;
        if(repeat==2) return 2;
        return -1; // repeat NONE + shuffle NONE has no honest UCar loop icon.
    }
    static int next(int mode) { return mode>=0 && mode<=2 ? (mode+1)%3 : -1; }
    static int repeatFor(int mode) { return mode==1?1:2; }
    static int shuffleFor(int mode) { return mode==0?1:0; }
}
