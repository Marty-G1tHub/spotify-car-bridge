package com.droidforge.spotifycarbridge;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static org.junit.Assert.*;

public class ActiveLyrics0315Test {
    private static final String URI = "spotify:track:0123456789abcdefghijkl";
    private static final Pattern CARPLUS_LRC = Pattern.compile("\\[(((\\d+):)*(([0-9][0-9])|[0-9]):(([0-5][0-9])|[0-9])(\\.(\\d{1,3}))*)](.*)");

    @Test
    public void centisecondsNormalizedToThreeDigitMillisecondsForCarPlus() {
        String lrc = "[ti:Blinding Lights]\n[ar:The Weeknd]\n[00:27.39]I been tryna call\n[00:30.5]I've been on my own\n[01:02.123]Sin City's cold\n";
        LyricsValue v = ActiveLyricsFetcher.parseLrcToValue(URI, lrc, null);
        assertNotNull(v);
        assertNotNull(v.whole);
        assertNull(v.line);
        assertEquals("[00:27.390]I been tryna call\n[00:30.500]I've been on my own\n[01:02.123]Sin City's cold\n", v.whole);
        // Verify Car+ LyricsParser (r.java) regex + raw ms parsing matches exact ms!
        String[] rows = v.whole.split("\n");
        long[] expected = {27390L, 30500L, 62123L};
        assertEquals(3, rows.length);
        for (int i = 0; i < rows.length; i++) {
            Matcher m = CARPLUS_LRC.matcher(rows[i]);
            assertTrue("row " + i + " failed Car+ regex: " + rows[i], m.matches());
            long ms = Long.parseLong(m.group(4)) * 60000L + Long.parseLong(m.group(6)) * 1000L + Long.parseLong(m.group(9));
            assertEquals(expected[i], ms);
        }
    }

    @Test
    public void multiTimestampLinesExpandedAndSorted() {
        String lrc = "[00:10.50][01:20.25]Chorus line\n[00:30.00]Verse line\n";
        LyricsValue v = ActiveLyricsFetcher.parseLrcToValue(URI, lrc, null);
        assertNotNull(v);
        assertEquals("[00:10.500]Chorus line\n[00:30.000]Verse line\n[01:20.250]Chorus line\n", v.whole);
    }

    @Test
    public void plainLyricsFallbackWhenSyncedMissing() {
        LyricsValue v = ActiveLyricsFetcher.parseLrcToValue(URI, null, "First line\n\nSecond line\n");
        assertNotNull(v);
        assertNull(v.whole);
        assertEquals("First line\nSecond line\n", v.line);
    }

    @Test
    public void jsonExtractionHandlesUnicodeAndEscapes() {
        String json = "{\"id\":390,\"duration\":200.5,\"syncedLyrics\":\"[00:01.20]\\u4f60\\u597d\\n[00:03.40]\\\"World\\\"\",\"plainLyrics\":null}";
        assertEquals(200.5, ActiveLyricsFetcher.extractJsonNumber(json, "duration"), 0.01);
        assertEquals("[00:01.20]你好\n[00:03.40]\"World\"", ActiveLyricsFetcher.extractJsonString(json, "syncedLyrics"));
        assertNull(ActiveLyricsFetcher.extractJsonString(json, "plainLyrics"));
    }

    @Test
    public void pickBestSearchResultPrefersClosestDurationSynced() {
        String arr = "["
                + "{\"id\":1,\"duration\":150,\"syncedLyrics\":\"[00:01.00]wrong\\n[00:02.00]len\",\"plainLyrics\":\"p\"},"
                + "{\"id\":2,\"duration\":201,\"syncedLyrics\":null,\"plainLyrics\":\"plain only\"},"
                + "{\"id\":3,\"duration\":199,\"syncedLyrics\":\"[00:01.00]right\\n[00:02.00]one\",\"plainLyrics\":\"p\"}"
                + "]";
        String picked = ActiveLyricsFetcher.pickBestSearchResult(arr, 200_000L);
        assertNotNull(picked);
        assertTrue(picked.contains("\"id\":3"));
    }

    @Test
    public void titleAndArtistCleaningWorks() {
        assertEquals("Blinding Lights", ActiveLyricsFetcher.cleanTitle("Blinding Lights (Remastered 2020)"));
        assertEquals("Bohemian Rhapsody", ActiveLyricsFetcher.cleanTitle("Bohemian Rhapsody - 2011 Remaster"));
        assertEquals("The Weeknd", ActiveLyricsFetcher.primaryArtist("The Weeknd, Ariana Grande"));
    }

    @Test
    public void activeCacheHolds32TracksAndRespectsNativePriority() {
        LyricsMemoryCache cache = new LyricsMemoryCache(32);
        LyricsValue active = LyricsValue.synced("[00:01.000]a\n[00:02.000]b\n");
        LyricsValue nativeVal = LyricsValue.synced("[00:01.000]native\n[00:02.000]b\n");
        for (int i = 0; i < 32; i++) {
            String u = String.format("spotify:track:%022d", i);
            assertTrue(cache.update(u, active, 1));
        }
        assertEquals(32, cache.size());
        String u0 = String.format("spotify:track:%022d", 0);
        assertTrue(cache.update(u0, nativeVal, 2));
        assertFalse(cache.update(u0, active, 1));
        assertEquals(nativeVal, cache.get(u0));
    }

    @Test
    public void constructorDoesNotThrowAndIgnoresInvalidInputs() {
        List<String> logs = new ArrayList<>();
        ActiveLyricsFetcher fetcher = new ActiveLyricsFetcher((u, v) -> {}, logs::add);
        fetcher.requestIfNeeded(null, "Title", "Artist", "Album", 200_000L);
        fetcher.requestIfNeeded("not-a-track-uri", "Title", "Artist", "Album", 200_000L);
        fetcher.requestIfNeeded(URI, "", "Artist", "Album", 200_000L);
        fetcher.requestIfNeeded(URI, "Title", "   ", "Album", 200_000L);
    }

    @Test
    public void primaryArtistHandlesChineseEnumerationAndCollab() {
        assertEquals("周杰伦", ActiveLyricsFetcher.primaryArtist("周杰伦、方文山"));
        assertEquals("Artist A", ActiveLyricsFetcher.primaryArtist("Artist A x Artist B"));
    }

    @Test
    public void inlineThreePartTimestampStrippedWithoutRejectingTrack() {
        String lrc = "[00:05.10]Hello [1:02:03] world\n[00:10.20]Second line\n";
        LyricsValue v = ActiveLyricsFetcher.parseLrcToValue(URI, lrc, null);
        assertNotNull(v);
        assertEquals("[00:05.100]Hello  world\n[00:10.200]Second line\n", v.whole);
    }

    @Test
    public void strictSearchRejectsWrongSongAndWrongArtistEvenWithExactDuration() {
        String arr = "["
                + "{\"id\":10,\"trackName\":\"Completely Different\",\"artistName\":\"周杰伦\",\"duration\":269,\"syncedLyrics\":\"[00:01.00]a\\n[00:02.00]b\"},"
                + "{\"id\":11,\"trackName\":\"晴天\",\"artistName\":\"某翻唱歌手\",\"duration\":269,\"syncedLyrics\":\"[00:01.00]a\\n[00:02.00]b\"},"
                + "{\"id\":12,\"trackName\":\"晴天 (Cover)\",\"artistName\":\"周杰伦\",\"duration\":269,\"syncedLyrics\":\"[00:01.00]a\\n[00:02.00]b\"},"
                + "{\"id\":13,\"trackName\":\"晴天\",\"artistName\":\"周杰伦\",\"duration\":269,\"instrumental\":true,\"syncedLyrics\":\"[00:01.00]a\\n[00:02.00]b\"},"
                + "{\"id\":14,\"trackName\":\"晴天 (Live)\",\"artistName\":\"周杰伦\",\"duration\":269,\"syncedLyrics\":\"[00:01.00]a\\n[00:02.00]b\"}"
                + "]";
        assertNull(ActiveLyricsFetcher.pickBestSearchResult(arr, "晴天", "周杰伦", 269_000L));
    }

    @Test
    public void strictSearchMatchesDualNameCollabEditionAndRejectsLargeDurationDrift() {
        String arr = "["
                + "{\"id\":20,\"trackName\":\"晴天\",\"artistName\":\"周杰伦 (Jay Chou)\",\"duration\":285,\"syncedLyrics\":\"[00:01.00]too\\n[00:02.00]far\"},"
                + "{\"id\":21,\"trackName\":\"晴天\",\"artistName\":\"周杰伦 (Jay Chou)\",\"duration\":271,\"syncedLyrics\":\"[00:01.00]right\\n[00:02.00]one\"}"
                + "]";
        String picked = ActiveLyricsFetcher.pickBestSearchResult(arr, "晴天", "周杰伦", 269_000L);
        assertNotNull(picked);
        assertTrue(picked.contains("\"id\":21"));

        String onlyFar = "[{\"id\":20,\"trackName\":\"晴天\",\"artistName\":\"周杰伦\",\"duration\":285,\"syncedLyrics\":\"[00:01.00]too\\n[00:02.00]far\"}]";
        assertNull(ActiveLyricsFetcher.pickBestSearchResult(onlyFar, "晴天", "周杰伦", 269_000L));

        assertTrue(ActiveLyricsFetcher.titleMatches("Love Story", "Love Story (Taylor's Version)"));
        assertTrue(ActiveLyricsFetcher.artistMatches("The Weeknd, Ariana Grande", "The Weeknd"));
        assertFalse(ActiveLyricsFetcher.hasVersionTagMismatch("晴天 (Live)", "晴天 (Live)", "周杰伦"));
        assertTrue(ActiveLyricsFetcher.hasVersionTagMismatch("晴天", "晴天 (Live)", "周杰伦"));
    }
}
