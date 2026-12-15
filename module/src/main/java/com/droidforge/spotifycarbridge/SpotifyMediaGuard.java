package com.droidforge.spotifycarbridge;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Spotify-process stability guard for a ColorOS SystemUI media connect that
 * can stall Spotify's main thread, and for play commands that arrive before
 * the session handler exists (seen on Spotify 9.2.10):
 *
 * <ol>
 *   <li><b>ANR</b>: a ColorOS SystemUI fluid-cloud MediaBrowser connect can leave
 *   Spotify's main thread waiting inside the media3 legacy browser stub, so SystemUI
 *   never receives onConnected. We deny only that caller on the framework API23 path,
 *   so it gets onConnectionFailed immediately instead of blocking Spotify's main thread.
 *   Car+ and every other caller are untouched.</li>
 *   <li><b>Crash</b>: Car+ sends {@code play} to Spotify's session right after unfreeze,
 *   before {@code SpotifyMediaLibraryService.onCreate} set {@code serviceHandler};
 *   Spotify dies with {@code kotlin.UninitializedPropertyAccessException}. We swallow only
 *   that exception type on media3 legacy session transport callbacks and retry the same
 *   command later (max {@link #MAX_RETRIES}) on the same looper. A newer transport
 *   command cancels a retry that has not run yet.</li>
 * </ol>
 * Both hooks bind unobfuscated media3 class names. Missing classes fail closed
 * (no hook, logged once). Obfuscated Spotify symbols are not hardcoded.
 */
final class SpotifyMediaGuard {
    static final String SYSTEMUI = "com.android.systemui";
    static final String API23_SERVICE =
            "androidx.media3.session.legacy.MediaBrowserServiceCompat$MediaBrowserServiceImplApi23$MediaBrowserServiceApi23";
    static final String SESSION_CALLBACK =
            "androidx.media3.session.legacy.MediaSessionCompat$Callback$MediaSessionCallback";
    static final String UNINIT = "kotlin.UninitializedPropertyAccessException";
    static final int MAX_RETRIES = 3;
    static final long RETRY_DELAY_MS = 1200L;

    private final HookGroup036.Installer installer;
    private final Consumer<String> log;
    private final AtomicInteger denied = new AtomicInteger();
    private final AtomicInteger swallowed = new AtomicInteger();
    private final AtomicLong callbackGeneration = new AtomicLong();
    private final ThreadLocal<Integer> retryAttempt = new ThreadLocal<>();

    SpotifyMediaGuard(HookGroup036.Installer installer, Consumer<String> log) {
        this.installer = installer;
        this.log = SafeLog.wrap(log);
    }

    void install(ClassLoader cl) {
        installRootGuard(cl);
        installCallbackGuard(cl);
    }

    /** Pure policy, unit-tested: only SystemUI on the framework path is denied. */
    static boolean shouldDenyRoot(String clientPackage) {
        return SYSTEMUI.equals(clientPackage);
    }

    /** Pure policy, unit-tested: locate onGetRoot on svc or its MediaBrowserServiceCompat superclass chain. */
    static Method findOnGetRootMethod(Class<?> svc) throws NoSuchMethodException {
        for (Class<?> cur = svc; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            if ("android.service.media.MediaBrowserService".equals(cur.getName())) {
                break;
            }
            try {
                return cur.getDeclaredMethod("onGetRoot", String.class, int.class, Bundle.class);
            } catch (NoSuchMethodException ignored) {
                // Walk up (e.g. MediaBrowserServiceApi23 -> MediaBrowserServiceApi21).
            }
        }
        throw new NoSuchMethodException("onGetRoot(String,int,Bundle) not declared below framework base");
    }

    /** Unwrap InvocationTargetException to expose the real underlying cause for logging/matching. */
    static Throwable unwrapCause(Throwable t) {
        Throwable cur = t;
        for (int depth = 0; cur instanceof InvocationTargetException && depth < 8; depth++) {
            Throwable target = ((InvocationTargetException) cur).getTargetException();
            if (target == null) break;
            cur = target;
        }
        return cur;
    }

    long currentGeneration() {
        return callbackGeneration.get();
    }

    long advanceGeneration() {
        return callbackGeneration.incrementAndGet();
    }

    /** Pure policy, unit-tested: true only for Spotify's lateinit-before-onCreate failure. */
    static boolean isUninitialized(Throwable t) {
        for (int depth = 0; t != null && depth < 8; depth++) {
            if (UNINIT.equals(t.getClass().getName())) return true;
            if (t instanceof InvocationTargetException) {
                t = ((InvocationTargetException) t).getTargetException();
            } else {
                t = t.getCause();
            }
        }
        return false;
    }

    private void installRootGuard(ClassLoader cl) {
        try {
            Class<?> svc = cl.loadClass(API23_SERVICE);
            if (!android.service.media.MediaBrowserService.class.isAssignableFrom(svc)) {
                throw new IllegalStateException("api23 shape");
            }
            Method m = findOnGetRootMethod(svc);
            m.setAccessible(true);
            installer.add(m, chain -> {
                String pkg = null;
                try { pkg = (String) chain.getArg(0); } catch (Throwable ignored) { }
                if (!shouldDenyRoot(pkg)) return chain.proceed();
                int n = denied.incrementAndGet();
                if (n <= 5) log.accept("GUARD_ROOT_DENY caller=" + pkg + " n=" + n + " (anti-ANR, framework path)");
                return null;
            });
            log.accept("GUARD_ROOT_OK framework onGetRoot owner=" + m.getDeclaringClass().getSimpleName());
        } catch (Throwable t) {
            log.accept("GUARD_ROOT_SKIP " + t.getClass().getSimpleName());
        }
    }

    private void installCallbackGuard(ClassLoader cl) {
        HookGroup036 group = new HookGroup036(installer);
        try {
            Class<?> cb = cl.loadClass(SESSION_CALLBACK);
            int hooked = 0;
            for (Method m : cb.getDeclaredMethods()) {
                if (!m.getName().startsWith("on") || m.getReturnType() != void.class) continue;
                if (Modifier.isStatic(m.getModifiers()) || m.isSynthetic()) continue;
                m.setAccessible(true);
                group.add(m, chain -> {
                    Integer prev = retryAttempt.get();
                    final long gen = (prev == null) ? advanceGeneration() : currentGeneration();
                    try {
                        return chain.proceed();
                    } catch (Throwable t) {
                        if (!isUninitialized(t)) throw t;
                        int attempt = prev == null ? 1 : prev + 1;
                        int n = swallowed.incrementAndGet();
                        if (n <= 10) {
                            log.accept("GUARD_CALLBACK_DEFER " + m.getName() + " attempt=" + attempt
                                    + " gen=" + gen + " (Spotify service not created yet)");
                        }
                        if (attempt <= MAX_RETRIES) {
                            scheduleRetry(m, chain.getThisObject(), chain.getArgs(), attempt, gen);
                        } else if (n <= 10) {
                            log.accept("GUARD_CALLBACK_RETRY_EXHAUSTED " + m.getName() + " gen=" + gen);
                        }
                        return null;
                    }
                });
                hooked++;
            }
            if (hooked == 0) throw new IllegalStateException("no transport callbacks");
            group.commit();
            log.accept("GUARD_CALLBACK_OK methods=" + hooked);
        } catch (Throwable t) {
            group.rollback();
            log.accept("GUARD_CALLBACK_SKIP " + t.getClass().getSimpleName());
        }
    }

    private void scheduleRetry(Method m, Object target, List<Object> args, int attempt, long expectedGen) {
        if (target == null) return;
        Looper looper = Looper.myLooper();
        if (looper == null) {
            looper = Looper.getMainLooper();
        }
        if (looper == null) {
            log.accept("GUARD_CALLBACK_RETRY_NO_LOOPER " + m.getName() + " attempt=" + attempt);
            return;
        }
        final Object[] copy = args == null ? new Object[0] : args.toArray(new Object[0]);
        new Handler(looper).postDelayed(() -> {
            if (callbackGeneration.get() != expectedGen) {
                return;
            }
            retryAttempt.set(attempt);
            try {
                m.invoke(target, copy);
            } catch (Throwable t) {
                if (!isUninitialized(t)) {
                    Throwable cause = unwrapCause(t);
                    log.accept("GUARD_CALLBACK_RETRY_FAIL " + m.getName() + " " + cause.getClass().getSimpleName());
                }
            } finally {
                retryAttempt.remove();
            }
        }, RETRY_DELAY_MS);
    }
}
