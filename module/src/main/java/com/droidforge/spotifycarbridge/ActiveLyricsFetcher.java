package com.droidforge.spotifycarbridge;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Actively fetches public synced LRC lyrics (LRCLIB) when Spotify plays a track on Car+
 * and no cached lyrics exist yet. Runs asynchronously off main/binder threads with strict
 * per-track deduplication, short timeouts, and fail-safe error handling.
 *
 * All parsed timestamps are normalized to 3-digit milliseconds [mm:ss.SSS] via LyricsPolicy
 * so Car+'s LyricsParser (which parses fractional digits as raw ms) stays frame-accurate.
 */
final class ActiveLyricsFetcher {
    private static final String BASE_URL = "https://lrclib.net";
    private static final String USER_AGENT = "SpotifyCarBridge/" + BridgeConfig.MODULE_VERSION;
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 6000;
    private static final int MAX_BODY_BYTES = 512 * 1024;
    private static final long RETRY_COOLDOWN_MS = 5 * 60 * 1000L;
    private static final long ERROR_RETRY_COOLDOWN_MS = 30 * 1000L;
    private static final int MAX_ATTEMPTS_TRACKED = 64;

    private static final Pattern LRC_TAG = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?]");
    private static final Pattern ANY_TIMED_TAG = Pattern.compile("\\[\\d+(?::\\d+)+(?:\\.\\d+)?\\]");
    private static final Pattern CLEAN_PAREN = Pattern.compile("\\s*[(\\[](?:feat\\.|ft\\.|with |remaster|deluxe|bonus|live|explicit|clean|radio edit|single|album version|original|from |version)[^)\\]]*[)\\]]", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLEAN_DASH = Pattern.compile("\\s+-\\s+(?:\\d{4}\\s+)?(?:remaster|live|radio edit|single|bonus|deluxe|acoustic|mono|stereo|edit|version|from ).*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANY_BRACKETS = Pattern.compile("\\s*[(\\[（【][^)\\]）】]*[)\\]）】]");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern ARTIST_SPLIT = Pattern.compile("(?:\\s*(?:,|;|&|/|、|\\+|×|\\(|\\)|（|）)\\s*|\\s+(?:feat\\.?|ft\\.?|with|x|and)\\s+)", Pattern.CASE_INSENSITIVE);
    private static final String[] VERSION_TAGS = {
            "cover", "翻唱", "karaoke", "卡拉ok", "伴奏", "instrumental", "纯音乐",
            "tribute", "lullaby", "8-bit", "8bit", "sped up", "slowed", "nightcore",
            "remix", "dj版", "live", "现场", "acoustic", "unplugged"
    };
    private static final double MAX_SYNCED_DURATION_DIFF_SEC = 8.0;
    private static final double MAX_PLAIN_DURATION_DIFF_SEC = 10.0;

    private final BiConsumer<String, LyricsValue> sink;
    private final Consumer<String> log;
    private final ExecutorService executor;
    private final LinkedHashMap<String, Long> attempts = new LinkedHashMap<>();
    private final StageNotes notes = new StageNotes(16, "FETCH", "HIT", "MISS", "ERROR");
    private final AtomicReference<String> latestRequestedUri = new AtomicReference<>();

    ActiveLyricsFetcher(BiConsumer<String, LyricsValue> sink, Consumer<String> log) {
        this(sink, log, Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "scb-active-lyrics");
            t.setDaemon(true);
            return t;
        }));
    }

    ActiveLyricsFetcher(BiConsumer<String, LyricsValue> sink, Consumer<String> log,
                        ExecutorService executor) {
        this.sink = sink;
        this.log = SafeLog.wrap(log);
        this.executor = executor;
    }

    void requestIfNeeded(String uri, String title, String artist, String album, long durationMs) {
        if (!CollectionPolicy.track(uri)) return;
        String cleanTitle = title == null ? "" : title.trim();
        String cleanArtist = artist == null ? "" : artist.trim();
        if (cleanTitle.isEmpty() || cleanArtist.isEmpty()) return;
        long now = System.nanoTime() / 1_000_000L;
        latestRequestedUri.set(uri);
        synchronized (attempts) {
            Long prev = attempts.get(uri);
            if (prev != null && now >= prev && (now - prev) < RETRY_COOLDOWN_MS) {
                return;
            }
            attempts.remove(uri);
            attempts.put(uri, now);
            while (attempts.size() > MAX_ATTEMPTS_TRACKED) {
                attempts.remove(attempts.keySet().iterator().next());
            }
        }
        String cleanAlbum = album == null ? "" : album.trim();
        try {
            executor.execute(() -> fetch(uri, cleanTitle, cleanArtist, cleanAlbum, durationMs, now));
        } catch (Throwable ignored) {
            // Never disrupt playback.
        }
    }

    boolean isSuperseded(String uri) {
        String latest = latestRequestedUri.get();
        return latest != null && !latest.equals(uri);
    }

    private boolean releaseCooldownIfSuperseded(String uri, long attemptTime) {
        if (!isSuperseded(uri)) return false;
        synchronized (attempts) {
            if (Objects.equals(attempts.get(uri), attemptTime)) {
                attempts.remove(uri);
            }
        }
        return true;
    }

    private void fetch(String uri, String title, String artist, String album, long durationMs, long attemptTime) {
        if (releaseCooldownIfSuperseded(uri, attemptTime)) return;
        try {
            if (notes.allow("FETCH")) {
                log.accept("LYRICS_ACTIVE fetching=true source=lrclib (no URI/text)");
            }
            // 1) Exact match via /api/get
            LyricsValue value = queryGet(uri, title, artist, album, durationMs);
            String source = "get";
            if (releaseCooldownIfSuperseded(uri, attemptTime)) return;
            // 2) Fallback via /api/search with cleaned title + primary artist
            if (value == null || value.whole == null) {
                LyricsValue searched = querySearch(uri, title, artist, durationMs);
                if (searched != null && (value == null || searched.whole != null)) {
                    value = searched;
                    source = "search";
                }
            }
            if (releaseCooldownIfSuperseded(uri, attemptTime)) return;
            // 3) Third-level fallback via /api/search?q=<title> <artist>
            if (value == null || value.whole == null) {
                LyricsValue searchedQ = queryFullTextSearch(uri, title, artist, durationMs);
                if (searchedQ != null && (value == null || searchedQ.whole != null)) {
                    value = searchedQ;
                    source = "search_q";
                }
            }
            if (releaseCooldownIfSuperseded(uri, attemptTime)) return;
            if (value != null) {
                sink.accept(uri, value);
                if (notes.allow("HIT")) {
                    log.accept("LYRICS_ACTIVE fetched=true source=" + source + " timed=" + (value.whole != null) + " plain=" + (value.line != null) + " (no URI/text)");
                }
            } else if (notes.allow("MISS")) {
                log.accept("LYRICS_ACTIVE fetched=false reason=not_found (no URI/text)");
            }
        } catch (Throwable t) {
            long now = System.nanoTime() / 1_000_000L;
            synchronized (attempts) {
                attempts.put(uri, now - RETRY_COOLDOWN_MS + ERROR_RETRY_COOLDOWN_MS);
            }
            if (notes.allow("ERROR")) {
                log.accept("LYRICS_ACTIVE error=" + t.getClass().getSimpleName());
            }
        }
    }

    private LyricsValue queryGet(String uri, String title, String artist, String album, long durationMs) throws Exception {
        StringBuilder sb = new StringBuilder(BASE_URL).append("/api/get?track_name=").append(enc(title))
                .append("&artist_name=").append(enc(artist));
        if (!album.isEmpty()) {
            sb.append("&album_name=").append(enc(album));
        }
        if (durationMs >= 1000L && durationMs < 100L * 60_000L) {
            sb.append("&duration=").append(Math.round(durationMs / 1000.0));
        }
        String body = httpGet(sb.toString());
        return parseGetResponse(uri, body, durationMs);
    }

    /** Pure parser for /api/get responses, unit-tested: applies the same synced (8s) and plain (10s) duration bounds as /api/search. */
    static LyricsValue parseGetResponse(String uri, String body, long durationMs) {
        if (body == null || extractJsonBoolean(body, "instrumental")) return null;
        String synced = extractJsonString(body, "syncedLyrics");
        String plain = extractJsonString(body, "plainLyrics");
        if (durationMs > 0) {
            double dur = extractJsonNumber(body, "duration");
            if (dur > 0) {
                double diff = Math.abs(dur - durationMs / 1000.0);
                if (synced != null && !synced.trim().isEmpty() && diff > MAX_SYNCED_DURATION_DIFF_SEC) {
                    synced = null;
                }
                if (diff > MAX_PLAIN_DURATION_DIFF_SEC) {
                    return null;
                }
            }
        }
        return parseLrcToValue(uri, synced, plain);
    }

    private LyricsValue querySearch(String uri, String rawTitle, String rawArtist, long durationMs) throws Exception {
        String cleanedTitle = cleanTitle(rawTitle);
        String mainArtist = primaryArtist(rawArtist);
        if (cleanedTitle.isEmpty()) return null;
        StringBuilder sb = new StringBuilder(BASE_URL).append("/api/search?track_name=").append(enc(cleanedTitle));
        if (!mainArtist.isEmpty()) {
            sb.append("&artist_name=").append(enc(mainArtist));
        }
        String body = httpGet(sb.toString());
        if (body == null) return null;
        String chosen = pickBestSearchResult(body, rawTitle, rawArtist, durationMs);
        if (chosen == null) return null;
        return parseLrcToValue(uri, extractJsonString(chosen, "syncedLyrics"), extractJsonString(chosen, "plainLyrics"));
    }

    private LyricsValue queryFullTextSearch(String uri, String rawTitle, String rawArtist, long durationMs) throws Exception {
        String cleanedTitle = cleanTitle(rawTitle);
        String mainArtist = primaryArtist(rawArtist);
        String q = mainArtist.isEmpty() ? cleanedTitle : (cleanedTitle + " " + mainArtist);
        q = q.trim();
        if (q.isEmpty()) return null;
        String url = BASE_URL + "/api/search?q=" + enc(q);
        String body = httpGet(url);
        if (body == null) return null;
        String chosen = pickBestSearchResult(body, rawTitle, rawArtist, durationMs);
        if (chosen == null) return null;
        return parseLrcToValue(uri, extractJsonString(chosen, "syncedLyrics"), extractJsonString(chosen, "plainLyrics"));
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code != 200) return null;
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = in.read(buf)) != -1) {
                    if ((total += n) > MAX_BODY_BYTES) return null;
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            conn.disconnect();
        }
    }

    static String cleanTitle(String title) {
        if (title == null) return "";
        String s = CLEAN_PAREN.matcher(title).replaceAll("");
        s = CLEAN_DASH.matcher(s).replaceAll("");
        s = s.trim();
        return s.isEmpty() ? title.trim() : s;
    }

    static String primaryArtist(String artist) {
        if (artist == null) return "";
        String s = artist.trim();
        for (String sep : new String[]{", ", "; ", " & ", " feat. ", " ft. ", " / ", "、", " x "}) {
            int idx = s.toLowerCase().indexOf(sep);
            if (idx > 0) {
                s = s.substring(0, idx).trim();
            }
        }
        return s;
    }

    static LyricsValue parseLrcToValue(String uri, String syncedLyrics, String plainLyrics) {
        if (!CollectionPolicy.track(uri)) return null;
        if (syncedLyrics != null && !syncedLyrics.trim().isEmpty()) {
            List<LyricsPolicy.Line> lines = parseSyncedLrcLines(syncedLyrics);
            if (lines.size() >= 2) {
                if (lines.size() > 600) {
                    lines = new ArrayList<>(lines.subList(0, 600));
                }
                String normalized = LyricsPolicy.lrc(uri, 2, lines);
                if (normalized != null) {
                    return LyricsValue.synced(normalized);
                }
            }
        }
        if (plainLyrics != null && !plainLyrics.trim().isEmpty()) {
            String[] raw = plainLyrics.replace("\r\n", "\n").replace('\r', '\n').split("\n");
            List<LyricsPolicy.Line> lines = new ArrayList<>();
            for (String row : raw) {
                String t = row.trim();
                if (!t.isEmpty() && lines.size() < 600) {
                    lines.add(new LyricsPolicy.Line(-1L, t));
                }
            }
            if (!lines.isEmpty()) {
                return LyricsValue.loaded(uri, 1, 2, "und", lines);
            }
        }
        return null;
    }

    static List<LyricsPolicy.Line> parseSyncedLrcLines(String syncedLyrics) {
        List<LyricsPolicy.Line> out = new ArrayList<>();
        if (syncedLyrics == null) return out;
        String[] rows = syncedLyrics.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        for (String row : rows) {
            if (row == null || row.isEmpty()) continue;
            Matcher m = LRC_TAG.matcher(row);
            List<Long> times = new ArrayList<>();
            int lastEnd = 0;
            while (m.find()) {
                if (m.start() > lastEnd && !row.substring(lastEnd, m.start()).trim().isEmpty()) {
                    break;
                }
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String frac = m.group(3);
                long ms = 0;
                if (frac != null) {
                    if (frac.length() == 1) ms = Long.parseLong(frac) * 100L;
                    else if (frac.length() == 2) ms = Long.parseLong(frac) * 10L;
                    else ms = Long.parseLong(frac);
                }
                long totalMs = min * 60_000L + sec * 1000L + ms;
                if (totalMs >= 0 && totalMs < 100L * 60_000L) {
                    times.add(totalMs);
                }
                lastEnd = m.end();
            }
            if (times.isEmpty()) continue;
            String text = row.substring(lastEnd).trim();
            // Strip any stray inline timestamp tags (including 3-part hh:mm:ss) so LyricsPolicy never rejects the whole track.
            text = ANY_TIMED_TAG.matcher(text).replaceAll("").trim();
            if (text.isEmpty() || text.length() > 4096 || text.indexOf('\0') >= 0) continue;
            for (long t : times) {
                out.add(new LyricsPolicy.Line(t, text));
            }
        }
        Collections.sort(out, Comparator.comparingLong(l -> l.time));
        return out;
    }

    static String pickBestSearchResult(String jsonArray, long targetDurationMs) {
        return pickBestSearchResult(jsonArray, null, null, targetDurationMs);
    }

    static String pickBestSearchResult(String jsonArray, String expectedTitle, String expectedArtist, long targetDurationMs) {
        List<String> objs = splitJsonArrayObjects(jsonArray);
        if (objs.isEmpty()) return null;
        boolean verifyMeta = expectedTitle != null && !expectedTitle.trim().isEmpty();
        double targetSec = targetDurationMs > 0 ? targetDurationMs / 1000.0 : -1.0;
        String bestSynced = null;
        double bestSyncedDiff = Double.MAX_VALUE;
        String bestPlain = null;
        double bestPlainDiff = Double.MAX_VALUE;

        for (String obj : objs) {
            if (extractJsonBoolean(obj, "instrumental")) {
                continue;
            }
            if (verifyMeta) {
                String candTitle = extractJsonString(obj, "trackName");
                String candArtist = extractJsonString(obj, "artistName");
                if (hasVersionTagMismatch(expectedTitle, candTitle, candArtist)) {
                    continue;
                }
                if (!titleMatches(expectedTitle, candTitle)) {
                    continue;
                }
                if (expectedArtist != null && !expectedArtist.trim().isEmpty()
                        && !artistMatches(expectedArtist, candArtist)) {
                    continue;
                }
            }
            String synced = extractJsonString(obj, "syncedLyrics");
            String plain = extractJsonString(obj, "plainLyrics");
            double dur = extractJsonNumber(obj, "duration");
            double diff = (targetSec > 0 && dur > 0) ? Math.abs(dur - targetSec) : 0.0;

            if (synced != null && !synced.trim().isEmpty()) {
                if (targetSec > 0 && dur > 0 && diff > MAX_SYNCED_DURATION_DIFF_SEC) {
                    continue;
                }
                if (diff < bestSyncedDiff) {
                    bestSyncedDiff = diff;
                    bestSynced = obj;
                }
            } else if (plain != null && !plain.trim().isEmpty()) {
                if (targetSec > 0 && dur > 0 && diff > MAX_PLAIN_DURATION_DIFF_SEC) {
                    continue;
                }
                if (diff < bestPlainDiff) {
                    bestPlainDiff = diff;
                    bestPlain = obj;
                }
            }
        }
        return bestSynced != null ? bestSynced : bestPlain;
    }

    static boolean titleMatches(String expectedRaw, String candidateRaw) {
        if (expectedRaw == null || candidateRaw == null) return false;
        String expExact = compactNorm(expectedRaw);
        String candExact = compactNorm(candidateRaw);
        if (expExact.isEmpty() || candExact.isEmpty()) return false;
        if (expExact.equals(candExact)) return true;
        String expCore = compactNorm(stripAllBrackets(cleanTitle(expectedRaw)));
        String candCore = compactNorm(stripAllBrackets(cleanTitle(candidateRaw)));
        return !expCore.isEmpty() && expCore.equals(candCore);
    }

    static boolean artistMatches(String expectedRaw, String candidateRaw) {
        if (expectedRaw == null || candidateRaw == null) return false;
        List<String> expTokens = artistTokens(expectedRaw);
        List<String> candTokens = artistTokens(candidateRaw);
        if (expTokens.isEmpty() || candTokens.isEmpty()) return false;
        for (String e : expTokens) {
            for (String c : candTokens) {
                if (e.equals(c)) return true;
            }
        }
        return false;
    }

    static boolean hasVersionTagMismatch(String expectedTitle, String candTitle, String candArtist) {
        String expLow = nfkcLower(expectedTitle);
        // Compare version qualifiers symmetrically against titles only. Including the candidate
        // artist would reject artists whose name itself contains Live, Cover, or Acoustic.
        String candLow = nfkcLower(candTitle);
        for (String tag : VERSION_TAGS) {
            boolean inExp = containsTag(expLow, tag);
            boolean inCand = containsTag(candLow, tag);
            if (inCand != inExp) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsTag(String lowerText, String tag) {
        if (lowerText.isEmpty()) return false;
        boolean ascii = tag.charAt(0) < 128;
        int idx = lowerText.indexOf(tag);
        while (idx >= 0) {
            if (!ascii) return true;
            boolean leftOk = idx == 0 || !Character.isLetterOrDigit(lowerText.charAt(idx - 1));
            int end = idx + tag.length();
            boolean rightOk = end == lowerText.length() || !Character.isLetterOrDigit(lowerText.charAt(end));
            if (leftOk && rightOk) return true;
            idx = lowerText.indexOf(tag, idx + 1);
        }
        return false;
    }

    private static String stripAllBrackets(String s) {
        if (s == null) return "";
        String stripped = ANY_BRACKETS.matcher(s).replaceAll("").trim();
        return stripped.isEmpty() ? s.trim() : stripped;
    }

    private static String nfkcLower(String s) {
        if (s == null) return "";
        String norm = Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return ChineseScriptFold.fold(norm);
    }

    private static String compactNorm(String s) {
        String low = nfkcLower(s);
        if (low.isEmpty()) return "";
        return NON_ALNUM.matcher(low).replaceAll("");
    }

    private static List<String> artistTokens(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        String whole = compactNorm(raw);
        if (!whole.isEmpty()) out.add(whole);
        String[] parts = ARTIST_SPLIT.split(Normalizer.normalize(raw, Normalizer.Form.NFKC));
        for (String p : parts) {
            String tok = compactNorm(p);
            if (!tok.isEmpty() && !out.contains(tok)) {
                out.add(tok);
            }
        }
        return out;
    }

    static List<String> splitJsonArrayObjects(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        boolean inStr = false;
        boolean esc = false;
        int depth = 0;
        int objStart = -1;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '{') {
                if (depth == 0) objStart = i;
                depth++;
            } else if (c == '}') {
                if (depth > 0) {
                    depth--;
                    if (depth == 0 && objStart >= 0) {
                        out.add(json.substring(objStart, i + 1));
                        objStart = -1;
                        if (out.size() >= 20) break;
                    }
                }
            }
        }
        return out;
    }

    static String extractJsonString(String json, String key) {
        if (json == null || key == null) return null;
        int pos = findJsonValueStart(json, key);
        if (pos < 0 || pos >= json.length()) return null;
        if (json.charAt(pos) != '"') return null; // null or non-string
        StringBuilder sb = new StringBuilder();
        for (int i = pos + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (++i >= json.length()) return null;
                char e = json.charAt(i);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (i + 4 >= json.length()) return null;
                        String hex = json.substring(i + 1, i + 5);
                        sb.append((char) Integer.parseInt(hex, 16));
                        i += 4;
                        break;
                    default: sb.append(e); break;
                }
            } else {
                sb.append(c);
            }
        }
        return null;
    }

    static boolean extractJsonBoolean(String json, String key) {
        if (json == null || key == null) return false;
        int pos = findJsonValueStart(json, key);
        return pos >= 0 && json.startsWith("true", pos);
    }

    static double extractJsonNumber(String json, String key) {
        if (json == null || key == null) return -1.0;
        int pos = findJsonValueStart(json, key);
        if (pos < 0 || pos >= json.length()) return -1.0;
        int end = pos;
        while (end < json.length()) {
            char c = json.charAt(end);
            if ((c >= '0' && c <= '9') || c == '.' || c == '-' || c == '+' || c == 'e' || c == 'E') end++;
            else break;
        }
        if (end == pos) return -1.0;
        try {
            return Double.parseDouble(json.substring(pos, end));
        } catch (NumberFormatException e) {
            return -1.0;
        }
    }

    private static int findJsonValueStart(String json, String key) {
        String needle = "\"" + key + "\"";
        boolean inStr = false;
        boolean esc = false;
        int depth = 0;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
            } else if (c == '"' && depth == 1 && json.startsWith(needle, i)) {
                int j = i + needle.length();
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                if (j < json.length() && json.charAt(j) == ':') {
                    j++;
                    while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                    return j;
                }
                inStr = true;
            } else if (c == '"') {
                inStr = true;
            }
        }
        return -1;
    }
}
