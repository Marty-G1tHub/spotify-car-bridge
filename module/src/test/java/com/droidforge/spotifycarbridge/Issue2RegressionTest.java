package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

/** Regression suite for Issue #2: A -> B -> A cooldown release, DEX width, cache lock. */
public class Issue2RegressionTest {

    private static final String A = "spotify:track:AAAAAAAAAAAAAAAAAAAAAA";
    private static final String B = "spotify:track:BBBBBBBBBBBBBBBBBBBBBB";

    private static final class QueueExecutor extends AbstractExecutorService {
        final Queue<Runnable> queue = new ArrayDeque<>();
        private boolean shutdown;

        @Override public void execute(Runnable command) { queue.add(command); }
        @Override public void shutdown() { shutdown = true; }
        @Override public java.util.List<Runnable> shutdownNow() { shutdown = true; return java.util.Collections.emptyList(); }
        @Override public boolean isShutdown() { return shutdown; }
        @Override public boolean isTerminated() { return shutdown; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
    }

    @Test
    public void supersededFetchReleasesCooldownSoReturnToTrackRefetches() {
        QueueExecutor executor = new QueueExecutor();
        ActiveLyricsFetcher fetcher = new ActiveLyricsFetcher((uri, value) -> {}, s -> {}, executor);

        fetcher.requestIfNeeded(A, "Song A", "Artist", "", 180_000L);
        fetcher.requestIfNeeded(B, "Song B", "Artist", "", 180_000L);
        assertEquals(2, executor.queue.size());
        assertTrue(fetcher.isSuperseded(A));

        // A's queued task runs late, sees it was superseded by B, and must
        // release A's 5-minute cooldown instead of locking A out.
        executor.queue.poll().run();

        fetcher.requestIfNeeded(A, "Song A", "Artist", "", 180_000L);
        assertEquals("returning to A must queue a fresh fetch", 2, executor.queue.size());
        assertTrue("returning to A must immediately supersede B", fetcher.isSuperseded(B));
        assertFalse(fetcher.isSuperseded(A));
    }

    @Test
    public void dexScannerReusesSharedInsnWidthTable() throws Exception {
        assertEquals(2, CarPlusFeatureDex.insnWidthUnits(0x16));
        try {
            DexStructureScanner.class.getDeclaredMethod("insnWidthUnits", int.class);
            fail("DexStructureScanner must not keep a private insnWidthUnits copy");
        } catch (NoSuchMethodException expected) {
            // Shared table only.
        }
    }

    @Test
    public void hookCacheKeepsSingleIoLock() throws Exception {
        for (String name : new String[] {"loadOrFresh", "saveAtomic"}) {
            Method found = null;
            for (Method m : ResolvedHookCache.class.getDeclaredMethods()) {
                if (m.getName().equals(name)) found = m;
            }
            assertTrue(name + " must exist", found != null);
            assertFalse(name + " must not add a redundant class lock",
                    Modifier.isSynchronized(found.getModifiers()));
        }
    }
}
