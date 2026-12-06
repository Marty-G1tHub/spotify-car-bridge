package com.droidforge.spotifycarbridge;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * 0.3.4: Android-free append with simple size rotation:
 * {@code loaded.txt} &gt; maxBytes → renamed to {@code loaded.txt.1}
 * (previous .1 replaced), then a fresh {@code loaded.txt} is started.
 * Keeps at most ~2 × maxBytes on disk.
 */
final class BreadcrumbFile {

    static final String NAME = "loaded.txt";
    static final String ROTATED = "loaded.txt.1";

    private BreadcrumbFile() {
    }

    /** @return the file that was appended to. */
    static File append(File dir, String line, long maxBytes) throws IOException {
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File f = new File(dir, NAME);
        if (f.length() > maxBytes) {
            File old = new File(dir, ROTATED);
            //noinspection ResultOfMethodCallIgnored
            old.delete();
            if (!f.renameTo(old)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        try (FileWriter fw = new FileWriter(f, true)) {
            fw.write(line);
        }
        return f;
    }
}
