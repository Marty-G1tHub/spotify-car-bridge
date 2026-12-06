package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** 0.3.4: breadcrumb append + single-generation rotation. */
public class BreadcrumbFileTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void appendsBelowLimit() throws Exception {
        File dir = new File(tmp.getRoot(), "SpotifyCarBridge");
        BreadcrumbFile.append(dir, "a\n", 1024);
        BreadcrumbFile.append(dir, "b\n", 1024);
        assertEquals("a\nb\n", new String(Files.readAllBytes(
                new File(dir, BreadcrumbFile.NAME).toPath()), StandardCharsets.UTF_8));
        assertFalse(new File(dir, BreadcrumbFile.ROTATED).exists());
    }

    @Test
    public void rotatesOnceOverLimit_keepsOneGeneration() throws Exception {
        File dir = tmp.getRoot();
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 40; i++) big.append("0123456789");
        BreadcrumbFile.append(dir, big + "\n", 100);           // 401 bytes, no rotate yet
        BreadcrumbFile.append(dir, "next\n", 100);             // >100 → rotate first
        File cur = new File(dir, BreadcrumbFile.NAME);
        File old = new File(dir, BreadcrumbFile.ROTATED);
        assertTrue(old.exists());
        assertEquals(401, old.length());
        assertEquals("next\n", new String(Files.readAllBytes(cur.toPath()), StandardCharsets.UTF_8));
        BreadcrumbFile.append(dir, big + "\n", 100);
        BreadcrumbFile.append(dir, "third\n", 100);            // rotate again, old .1 replaced
        assertEquals("third\n", new String(Files.readAllBytes(cur.toPath()), StandardCharsets.UTF_8));
        assertEquals(5 + 401, old.length());
    }
}
