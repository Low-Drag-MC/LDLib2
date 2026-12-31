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
    void holdingTimeStopsTheGameButNotTheClockOfThoseWhoWatch() throws InterruptedException {
        long video = VideoClock.videoNanos();
        VideoClock.beginHolding(60);
        long game = Util.getNanos();
        for (int i = 0; i < 600; i++) VideoClock.advanceFrame();
        assertEquals(game, Util.getNanos());
        VideoClock.setGameSpeed(1);
        for (int i = 0; i < 6; i++) VideoClock.advanceFrame();
        assertEquals(100_000_000L, Util.getNanos() - game);
        Thread.sleep(20);
        long passed = VideoClock.videoNanos() - video;
        assertTrue(passed >= 20_000_000L && passed < 5_000_000_000L, "606 frames are not 10 s: " + passed);
        VideoClock.endStepping();
        assertTrue(VideoClock.videoNanos() - video < 5_000_000_000L);
    }

    @Test
    void takesDoNotNest() {
        VideoClock.beginStepping(60);
        assertThrows(IllegalStateException.class, () -> VideoClock.beginStepping(60));
        assertThrows(IllegalStateException.class, () -> VideoClock.beginHolding(60));
    }

    @Test
    void steppingOnlyHappensInsideATake() {
        assertFalse(VideoClock.isStepping());
        assertEquals(0, VideoClock.frames());
        VideoClock.advanceFrame();
        assertEquals(0, VideoClock.frames());
    }

    @Test
    void slowMotionSlowsTheGameAndNotTheVideo() {
        VideoClock.beginStepping(60);
        long game = Util.getNanos();
        long video = VideoClock.videoNanos();
        VideoClock.setGameSpeed(0.1);
        for (int i = 0; i < 60; i++) VideoClock.advanceFrame();
        assertEquals(100_000_000L, Util.getNanos() - game);
        assertEquals(1_000_000_000L, VideoClock.videoNanos() - video);
        assertEquals(0.1, VideoClock.gameSeconds(), 1e-9);
    }

    @Test
    void slowMotionStepsEvenly() {
        VideoClock.beginStepping(60);
        VideoClock.setGameSpeed(0.1);
        long last = Util.getNanos();
        for (int i = 0; i < 100; i++) {
            VideoClock.advanceFrame();
            long step = Util.getNanos() - last;
            last = Util.getNanos();
            assertEquals(1_666_667, step, 1.0, "frame " + i);
        }
    }

    @Test
    void aFreezeStopsTheGameUntilItIsLifted() {
        VideoClock.beginStepping(60);
        VideoClock.setGameSpeed(0);
        long frozen = Util.getNanos();
        long video = VideoClock.videoNanos();
        for (int i = 0; i < 30; i++) VideoClock.advanceFrame();
        assertEquals(frozen, Util.getNanos());
        assertEquals(500_000_000L, VideoClock.videoNanos() - video);
        VideoClock.setGameSpeed(1);
        for (int i = 0; i < 60; i++) VideoClock.advanceFrame();
        assertEquals(1_000_000_000L, Util.getNanos() - frozen);
    }

    @Test
    void aRampCoversTheAverageOfBothSpeeds() {
        VideoClock.beginStepping(60);
        long start = Util.getNanos();
        VideoClock.rampGameSpeed(0, 1000);
        for (int i = 0; i < 60; i++) {
            assertTrue(VideoClock.isGameSpeedChanging(), "frame " + i);
            VideoClock.advanceFrame();
        }
        assertEquals(500_000_000L, Util.getNanos() - start, 1_000);
        VideoClock.advanceFrame();
        assertFalse(VideoClock.isGameSpeedChanging());
        assertEquals(0, VideoClock.gameSpeed());
        assertEquals(500_000_000L, Util.getNanos() - start, 1_000);
    }

    @Test
    void everyTakeStartsAndEndsAtFullSpeed() {
        VideoClock.setGameSpeed(0.5);
        assertEquals(1, VideoClock.gameSpeed(), "nothing to slow down outside a take");
        VideoClock.beginStepping(60);
        VideoClock.setGameSpeed(0);
        VideoClock.endStepping();
        assertEquals(1, VideoClock.gameSpeed());
        VideoClock.beginStepping(60);
        long start = Util.getNanos();
        VideoClock.advanceFrame();
        assertEquals(1_000_000_000L / 60, Util.getNanos() - start);
    }

    @Test
    void neitherClockJumpsAfterAFreeze() {
        long video = VideoClock.videoNanos();
        VideoClock.beginStepping(1);
        VideoClock.setGameSpeed(0);
        long game = Util.getNanos();
        for (int i = 0; i < 10; i++) VideoClock.advanceFrame();
        VideoClock.endStepping();
        long gameJump = Util.getNanos() - game;
        long videoJump = VideoClock.videoNanos() - video - 10_000_000_000L;
        assertTrue(gameJump >= 0 && gameJump < 50_000_000L, "game jumped " + gameJump + "ns");
        assertTrue(videoJump >= 0 && videoJump < 50_000_000L, "video jumped " + videoJump + "ns");
    }

    @Test
    void aSpeedHasToBeAUsableNumber() {
        for (double speed : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> VideoClock.setGameSpeed(speed));
        }
    }
}
