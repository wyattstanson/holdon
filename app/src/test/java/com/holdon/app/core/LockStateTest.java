package com.holdon.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

public class LockStateTest {

    static final class MapStore implements LockState.Store {
        final Map<String, Object> map = new HashMap<>();
        @Override public long getLong(String k, long d) { Object v = map.get(k); return v == null ? d : (Long) v; }
        @Override public void putLong(String k, long v) { map.put(k, v); }
        @Override public boolean getBoolean(String k, boolean d) { Object v = map.get(k); return v == null ? d : (Boolean) v; }
        @Override public void putBoolean(String k, boolean v) { map.put(k, v); }
    }

    private static final long H = LockState.HOUR;
    private static final long M = LockState.MINUTE;
    private static final long T0 = 1_000_000_000_000L;

    private LockState s;

    @Before
    public void setUp() {
        s = new LockState(new MapStore());
    }

    @Test
    public void offByDefaultAndNotLocked() {
        assertFalse(s.isProtectionOn(T0));
        assertFalse(s.isLocked(T0));
    }

    @Test
    public void turningOnLocksImmediately() {
        s.turnOn(T0);
        assertTrue(s.isLocked(T0));
    }

    @Test
    public void messageFromThemUnlocksForWindowThenRelocks() {
        s.setUnlockWindowMs(T0, 12 * H);
        s.turnOn(T0);
        s.onMessageFromThem(T0);
        assertFalse(s.isLocked(T0 + 12 * H - 1));
        assertTrue(s.isLocked(T0 + 12 * H));
    }

    @Test
    public void newMessageExtendsButNeverShortensWindow() {
        s.turnOn(T0);
        s.onMessageFromThem(T0);
        s.onMessageFromThem(T0 + 5 * H);
        assertEquals(T0 + 5 * H + LockState.DEFAULT_UNLOCK_WINDOW_MS, s.getUnlockedUntil());
    }

    @Test
    public void turnOffWaitsForCooldown() {
        s.setCooldownMs(T0, 6 * H);
        s.turnOn(T0);
        s.requestTurnOff(T0);
        assertTrue(s.isProtectionOn(T0 + 6 * H - 1));
        assertFalse(s.isProtectionOn(T0 + 6 * H));
    }

    @Test
    public void repeatedTurnOffDoesNotRestartCooldown() {
        s.turnOn(T0);
        s.requestTurnOff(T0);
        s.requestTurnOff(T0 + H);
        assertEquals(T0 + LockState.DEFAULT_COOLDOWN_MS, s.getDisableAt());
    }

    @Test
    public void cancelledTurnOffKeepsProtection() {
        s.turnOn(T0);
        s.requestTurnOff(T0);
        s.cancelTurnOff();
        assertTrue(s.isProtectionOn(T0 + 100 * H));
    }

    @Test
    public void settingsFrozenWhileOn() {
        s.turnOn(T0);
        assertFalse(s.setCooldownMs(T0, M));
        assertFalse(s.setUnlockWindowMs(T0, 999 * H));
        assertEquals(LockState.DEFAULT_COOLDOWN_MS, s.getCooldownMs());
    }

    @Test
    public void manualUnlockWaitsFifteenMinutesThenGivesTwoHours() {
        s.turnOn(T0);
        s.requestManualUnlock(T0);
        assertTrue(s.isLocked(T0 + 15 * M - 1));
        assertFalse(s.isLocked(T0 + 15 * M));
        assertTrue(s.isLocked(T0 + 15 * M + 2 * H));
    }

    @Test
    public void manualUnlockClaimedLongAgoDoesNotUnlockNow() {
        s.turnOn(T0);
        s.requestManualUnlock(T0);
        // App not opened for a day: the 2 hour window has already passed.
        assertTrue(s.isLocked(T0 + 24 * H));
    }

    @Test
    public void manualUnlockIgnoredWhenAlreadyUnlocked() {
        s.turnOn(T0);
        s.onMessageFromThem(T0);
        s.requestManualUnlock(T0);
        assertEquals(0, s.getManualUnlockAt());
    }

    // ---- Lock now ----

    @Test
    public void relockEndsUnlockImmediately() {
        s.turnOn(T0);
        s.onMessageFromThem(T0 + H);
        assertFalse(s.isLocked(T0 + H + M));
        assertTrue(s.relockNow(T0 + H + 2 * M));
        assertTrue("locked right after Lock now", s.isLocked(T0 + H + 2 * M));
        assertEquals(0, s.getUnlockedUntil());
    }

    @Test
    public void relockDropsPendingManualUnlock() {
        s.turnOn(T0);
        s.requestManualUnlock(T0 + M);
        assertTrue(s.getManualUnlockAt() > 0);
        s.relockNow(T0 + 2 * M);
        assertEquals(0, s.getManualUnlockAt());
        assertTrue("manual unlock must not fire later", s.isLocked(T0 + H));
    }

    @Test
    public void relockDoesNothingWhenProtectionOff() {
        assertFalse(s.relockNow(T0));
        assertFalse(s.isLocked(T0));
    }

    @Test
    public void oldMessageRepostedAfterRelockStaysLocked() {
        s.turnOn(T0);
        long herMessage = T0 + H;
        assertTrue(s.onMessageFromThem(herMessage, herMessage));
        s.relockNow(T0 + H + 10 * M);
        // WhatsApp re-posts her old notification when something else arrives.
        assertFalse(s.onMessageFromThem(T0 + H + 20 * M, herMessage));
        assertTrue(s.isLocked(T0 + H + 20 * M));
    }

    @Test
    public void newMessageAfterRelockUnlocksAgain() {
        s.turnOn(T0);
        s.onMessageFromThem(T0 + H, T0 + H);
        s.relockNow(T0 + 2 * H);
        long reply = T0 + 3 * H;
        assertTrue(s.onMessageFromThem(reply, reply));
        assertFalse(s.isLocked(reply + M));
        assertEquals(reply + s.getUnlockWindowMs(), s.getUnlockedUntil());
    }

    @Test
    public void unknownSendTimeStillUnlocksAfterRelock() {
        s.turnOn(T0);
        s.relockNow(T0 + H);
        assertTrue(s.onMessageFromThem(T0 + 2 * H, 0));
        assertFalse(s.isLocked(T0 + 2 * H));
    }
}
