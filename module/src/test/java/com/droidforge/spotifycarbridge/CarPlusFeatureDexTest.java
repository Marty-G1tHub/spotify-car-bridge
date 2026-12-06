package com.droidforge.spotifycarbridge;
import org.junit.Test;
import org.junit.Assume;
import java.io.File;
import java.io.InputStream;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;
public class CarPlusFeatureDexTest {
    @Test(expected=IllegalArgumentException.class) public void invalidRejects() { CarPlusFeatureDex.scan(new byte[112]); }
    @Test public void analysedApkUniqueCycle() throws Exception {
        String path=System.getenv("CARPLUS_GOLDEN_APK"); Assume.assumeTrue(path!=null && new File(path).isFile());
        List<String> matches=new ArrayList<>();
        try(ZipFile zip=new ZipFile(path)) {
            Enumeration<? extends ZipEntry> en=zip.entries();
            while(en.hasMoreElements()) { ZipEntry e=en.nextElement(); if(!e.getName().matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex")) continue;
                try(InputStream in=zip.getInputStream(e)) { matches.addAll(CarPlusFeatureDex.scan(in.readAllBytes())); }
            }
        }
        assertEquals(Collections.singletonList("e"),matches);
    }
}
