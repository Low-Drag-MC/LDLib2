package com.lowdragmc.lowdraglib2.uitest.record;

import net.minecraft.util.Util;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoClockTest {

    @AfterEach
    void letTimeRun() {
        VideoClock.thaw();
        VideoClock.endStepping();
    }

    @Test
    void aFrozenClockStandsStillUntilThawed() throws InterruptedException {
        VideoClock.freeze();
        long frozen = Util.getNanos();
        Thread.sleep(20);
        assertEquals(frozen, Util.getNanos());
        VideoClock.freeze();
        assertEquals(frozen, Util.getNanos(), "a second freeze keeps the first instant");
        VideoClock.thaw();
        Thread.sleep(5);
        assertTrue(Util.getNanos() > frozen);
    }

    @Test
    void aFrozenClockHoldsThroughATakesFrames() {
        VideoClock.beginStepping(60);
        long start = Util.getNanos();
        VideoClock.freeze();
        for (int i = 0; i < 3; i++) VideoClock.advanceFrame();
        assertEquals(start, Util.getNanos());
        VideoClock.thaw();
        assertEquals(3 * 1_000_000_000L / 60, Util.getNanos() - start, "thawed, the take's frames count again");
    }

    @Test
    void timeNeverRunsBackwardsHoweverTheClockIsDriven() {
        var random = new Random(262);
        long last = Util.getNanos();
        for (int i = 0; i < 10_000; i++) {
            switch (random.nextInt(5)) {
                case 0 -> VideoClock.freeze();
                case 1 -> VideoClock.thaw();
                case 2 -> {
                    if (!VideoClock.isStepping()) VideoClock.beginStepping(1 + random.nextInt(120));
                }
                case 3 -> VideoClock.advanceFrame();
                default -> VideoClock.endStepping();
            }
            long now = Util.getNanos();
            assertTrue(now >= last, "ran back " + (last - now) + "ns at step " + i);
            last = now;
        }
    }

    @Test
    void aTakeStepsExactlyOneFramePerAdvance() {
        VideoClock.beginStepping(60);
        long start = Util.getNanos();
        for (int i = 1; i <= 600; i++) {
            VideoClock.advanceFrame();
            assertEquals(i * 1_000_000_000L / 60, Util.getNanos() - start);
        }
        assertEquals(600, VideoClock.frames());
    }

    @Test
    void timeStandsStillBetweenFrames() throws InterruptedException {
        VideoClock.beginStepping(30);
        long before = Util.getNanos();
        Thread.sleep(20);
        assertEquals(before, Util.getNanos());
    }

    @Test
    void timeNeverJumpsWhenATakeOpensOrCloses() throws InterruptedException {
        long beforeTake = Util.getNanos();
        VideoClock.beginStepping(60);
        long opened = Util.getNanos();
        assertTrue(opened >= beforeTake);
        for (int i = 0; i < 3; i++) VideoClock.advanceFrame();
        long last = Util.getNanos();
        VideoClock.endStepping();
        long closed = Util.getNanos();
        assertTrue(closed >= last && closed - last < 50_000_000L, "jumped " + (closed - last) + "ns");
        Thread.sleep(5);
        assertTrue(Util.getNanos() > closed, "wall clock resumes after the take");
    }

    @Test
    void aTakeThatRanAheadOfRealTimeDoesNotRewindTheClock() {
        VideoClock.beginStepping(1);
        for (int i = 0; i < 100; i++) VideoClock.advanceFrame();
        long ahead = Util.getNanos();
        VideoClock.endStepping();
        assertTrue(Util.getNanos() >= ahead);
    }

    @Test
    void takesDoNotNest() {
        VideoClock.beginStepping(60);
        assertThrows(IllegalStateException.class, () -> VideoClock.beginStepping(60));
    }

    @Test
    void steppingOnlyHappensInsideATake() {
        assertFalse(VideoClock.isStepping());
        assertEquals(0, VideoClock.frames());
        VideoClock.advanceFrame();
        assertEquals(0, VideoClock.frames());
    }
}
