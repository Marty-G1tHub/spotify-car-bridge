package com.droidforge.spotifycarbridge;
import org.junit.Test;
import static org.junit.Assert.*;
public class CapsulePlacementTest {
    @Test public void normal() { assertEquals(28,CapsulePlacement.leftMargin(1280,0,0,0,1280,316,28)); }
    @Test public void parentAlreadyExcludesDock() { assertEquals(28,CapsulePlacement.leftMargin(1100,0,0,0,1100,316,28)); }
    @Test public void clippedLeftContent() { assertEquals(128,CapsulePlacement.leftMargin(1280,0,0,100,1280,316,28)); }
    @Test public void paddingNotDoubleCounted() { assertEquals(28,CapsulePlacement.leftMargin(1280,80,0,80,1280,316,28)); }
    @Test public void narrowKeepsStock() { assertEquals(-1,CapsulePlacement.leftMargin(350,0,0,0,350,316,28)); }
    @Test public void clippedRightKeepsStock() { assertEquals(-1,CapsulePlacement.leftMargin(1280,0,0,0,350,316,28)); }
    @Test public void collapsedAndExpanded() { assertEquals(28,CapsulePlacement.leftMargin(800,0,0,0,800,124,28)); assertEquals(28,CapsulePlacement.leftMargin(800,0,0,0,800,316,28)); }
    @Test public void invalidAndOverflow() { assertEquals(-1,CapsulePlacement.leftMargin(0,0,0,0,0,316,28)); assertEquals(-1,CapsulePlacement.leftMargin(Integer.MAX_VALUE,0,0,0,Integer.MAX_VALUE,Integer.MAX_VALUE,28)); }
}
