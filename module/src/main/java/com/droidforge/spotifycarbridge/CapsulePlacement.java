package com.droidforge.spotifycarbridge;
/** Pure geometry in the media content parent's coordinates; never screen pixel constants. */
final class CapsulePlacement {
    static int leftMargin(int parentWidth,int parentPaddingLeft,int parentPaddingRight,
            int visibleLeft,int visibleRight,int cardWidth,int originalEdge) {
        if(parentWidth<=0 || cardWidth<=0 || originalEdge<0 || visibleRight<=visibleLeft) return -1;
        int left=Math.max(originalEdge,visibleLeft-parentPaddingLeft+originalEdge);
        int right=Math.min(parentWidth-parentPaddingRight,visibleRight);
        return (long)parentPaddingLeft+left+cardWidth+originalEdge<=right ? left : -1;
    }
}
