package com.lowdragmc.lowdraglib2.uitest.record;

import net.minecraft.client.Minecraft;

/**
 * Game time that stands still until it is told to go on, and then moves by the same amount for every rendered frame.
 * Scenarios reach it through {@code holdTime}, {@code stepTime} and {@code resumeTime}. It is the clock of a
 * {@link Take} without the video, so the two exclude each other.
 *
 * <p>It first goes on to right after the client's next tick, so that a moment counted from there falls between the
 * same two ticks every time.
 */
public final class SteppedTime {

    private static final int FRAMES_PER_SECOND = 60;

    private final ServerPace serverPace = new ServerPace();
    private long stepEnd = -1;
    private boolean aligned;

    /** @throws IllegalStateException while a take records or another one of these is open */
    public SteppedTime() {
        VideoClock.beginStepping(FRAMES_PER_SECOND);
        VideoClock.setGameSpeed(0);
    }

    /** Lets {@code millis} pass, spread evenly over the next frames; {@link #isStepping()} until they are rendered. */
    public void step(double millis) {
        double frames = millis * FRAMES_PER_SECOND / 1000;
        long count = (long) Math.ceil(frames - 1e-6);
        if (count <= 0) return;
        VideoClock.setGameSpeed(frames / count);
        stepEnd = VideoClock.frames() + count;
    }

    public boolean isStepping() {
        return !aligned || stepEnd >= 0;
    }

    /** Call once per rendered frame. */
    public void frame() {
        VideoClock.advanceFrame();
        if (stepEnd >= 0 && VideoClock.frames() >= stepEnd) {
            stepEnd = -1;
            VideoClock.setGameSpeed(0);
        }
        var minecraft = Minecraft.getInstance();
        if (!aligned) {
            // one frame has caught up with the time everything was stopped at, so the partial tick is the real one
            aligned = true;
            float tickMillis = minecraft.level == null ? 50 : minecraft.level.tickRateManager().millisecondsPerTick();
            // a hundredth past the tick: a rounding error must not decide whether it has happened
            step((1.01 - minecraft.getTimer().getGameTimeDeltaPartialTick(true)) * tickMillis);
        }
        serverPace.await(minecraft.getSingleplayerServer(), minecraft.isPaused(), VideoClock.gameSeconds());
    }

    /** Hands time back to the wall clock, from where it stands. */
    public void end() {
        VideoClock.endStepping();
    }
}
