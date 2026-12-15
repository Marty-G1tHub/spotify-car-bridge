package com.droidforge.spotifycarbridge;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;

import org.junit.Test;

public class SpotifyMediaGuard0318Test {
    @Test public void onlySystemUiRootDenied() {
        assertTrue(SpotifyMediaGuard.shouldDenyRoot("com.android.systemui"));
        assertFalse(SpotifyMediaGuard.shouldDenyRoot("com.oplus.ocar"));
        assertFalse(SpotifyMediaGuard.shouldDenyRoot("com.google.android.projection.gearhead"));
        assertFalse(SpotifyMediaGuard.shouldDenyRoot("com.android.bluetooth"));
        assertFalse(SpotifyMediaGuard.shouldDenyRoot(null));
    }

    @Test public void onlyLateinitFailureSwallowed() {
        assertTrue(SpotifyMediaGuard.isUninitialized(new kotlin.UninitializedPropertyAccessException("serviceHandler")));
        assertTrue(SpotifyMediaGuard.isUninitialized(
                new InvocationTargetException(new kotlin.UninitializedPropertyAccessException("x"))));
        assertTrue(SpotifyMediaGuard.isUninitialized(
                new RuntimeException(new kotlin.UninitializedPropertyAccessException("x"))));
        assertFalse(SpotifyMediaGuard.isUninitialized(new IllegalStateException("x")));
        assertFalse(SpotifyMediaGuard.isUninitialized(new InvocationTargetException(new NullPointerException())));
        assertFalse(SpotifyMediaGuard.isUninitialized(null));
    }
}
