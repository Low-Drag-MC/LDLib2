package com.lowdragmc.lowdraglib2.uitest.record;

import net.minecraft.util.Util;

/**
 * The clocks a recording runs on: while a take is open, every rendered frame advances the video by exactly
 * one frame, however long it really took to render, read back and encode.
 *
 * <p>There are two. <b>Video time</b>, {@link #videoNanos()}, is what a viewer sees pass. <b>Game time</b> is
 * what {@link Util#getNanos()} and {@link Util#getMillis()} report, and so what drives client ticks and partial
 * ticks, the integrated server's tick loop, and LDLib2's animations, transitions, caret blink and double-click
 * window. Game time advances {@link #gameSpeed()} times as fast as video time: 1 unless a take asks for slow
 * motion. Anything that reads {@code System.nanoTime()} directly is outside both and runs at wall-clock speed in
 * the video.
 *
 * <p>Once installed the clock stays installed for the life of the process. Between takes both report wall-clock
 * time plus a fixed offset, chosen when the last take closed, so neither jumps or runs backwards when a take
 * opens or closes. That is also why a take is free to render faster than real time. Nothing else may install a
 * source: {@link Util} cannot hand back the one this replaces, the graphics backend's timer.
 *
 * <p>A scenario that compares frames can {@link #freeze()} game time, take or not, until {@link #thaw()}.
 *
 * <p>Render thread only, except reading game time, which the server thread does through {@link Util#getNanos()}.
 */
public final class VideoClock {

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private static boolean installed;
    private static volatile boolean stepping;
    private static volatile boolean frozen;
    private static volatile long frozenNanos;
    /** Whether video time is stepped too: only for a take. Without a viewer it stays at the pace of the wall clock. */
    private static boolean steppingVideo;
    private static volatile long gameOffset;
    private static volatile long gameNanos;
    private static long videoOffset;
    private static long videoNanos;
    private static long videoStart;
    private static long gameStart;
    private static long frames;
    private static int fps;

    private static double speed = 1;
    /** Game time runs at {@link #speed} from here: the frame, and the game time it showed. */
    private static long segmentFrame;
    private static long segmentNanos;
    private static double rampFrom;
    private static double rampTo;
    private static long rampStartFrame;
    private static double rampFrames;

    private VideoClock() {
    }

    private static long gameTime() {
        if (frozen) return frozenNanos;
        return stepping ? gameNanos : System.nanoTime() + gameOffset;
    }

    /** Holds game time still until {@link #thaw()}; freezing a frozen clock keeps the instant it first stopped at. */
    public static void freeze() {
        install();
        frozenNanos = gameTime();
        frozen = true;
    }

    /** Lets game time run again, jumping forward by however long it stood still. */
    public static void thaw() {
        frozen = false;
    }

    /** Whether a take currently owns time. */
    public static boolean isStepping() {
        return stepping;
    }

    /** Frames advanced since the current take began; {@code 0} outside a take. */
    public static long frames() {
        return stepping ? frames : 0;
    }

    /**
     * Video time in nanoseconds, for anything a viewer times rather than the game: it keeps its pace in slow
     * motion and while the game is frozen. Only differences mean anything. Wall-clock pace outside a take.
     */
    public static long videoNanos() {
        return steppingVideo ? videoNanos : System.nanoTime() + videoOffset;
    }

    /** Game time since the current take began, in seconds; {@code 0} outside a take. */
    static double gameSeconds() {
        return stepping ? (gameNanos - gameStart) / NANOS_PER_SECOND : 0;
    }

    /** Seconds of game time per second of video. */
    public static double gameSpeed() {
        return speed;
    }

    /**
     * Sets how many seconds of game time pass per second of video, from the next frame on: {@code 0.25} is
     * slow motion at a quarter speed, {@code 2} is fast motion, {@code 0} freezes the game while the video goes
     * on. Call it every frame for a speed that follows a curve of your own. Every take starts and ends at 1;
     * outside a take this does nothing.
     *
     * <p>Ticks slow down with the clock and partial ticks advance by the exact fraction, so motion interpolated
     * between ticks stays smooth at any speed. While the game is frozen nothing ticks and {@link Util#getNanos()}
     * stands still, on the server too.
     *
     * @throws IllegalArgumentException if {@code speed} is negative or not finite
     * @see #rampGameSpeed(double, long)
     */
    public static void setGameSpeed(double speed) {
        requireSpeed(speed);
        if (!stepping) return;
        rampFrames = 0;
        changeSpeed(speed);
    }

    /** {@link #setGameSpeed}, reached evenly over {@code videoMillis} of video. */
    public static void rampGameSpeed(double speed, long videoMillis) {
        requireSpeed(speed);
        if (!stepping) return;
        if (videoMillis <= 0) {
            setGameSpeed(speed);
            return;
        }
        rampFrom = VideoClock.speed;
        rampTo = speed;
        rampStartFrame = frames;
        rampFrames = videoMillis * fps / 1000.0;
    }

    /** Whether a {@link #rampGameSpeed ramp} has not arrived yet. */
    public static boolean isGameSpeedChanging() {
        return stepping && rampFrames > 0;
    }

    private static void requireSpeed(double speed) {
        if (!(speed >= 0) || Double.isInfinite(speed)) throw new IllegalArgumentException("game speed must be 0 or more, got " + speed);
    }

    private static void changeSpeed(double to) {
        if (to == speed) return;
        speed = to;
        segmentFrame = frames;
        segmentNanos = gameNanos;
    }

    static void beginStepping(int framesPerSecond) {
        begin(framesPerSecond, true);
    }

    /** Steps game time alone, and holds it to begin with. */
    static void beginHolding(int framesPerSecond) {
        begin(framesPerSecond, false);
        setGameSpeed(0);
    }

    private static void begin(int framesPerSecond, boolean withVideo) {
        if (stepping) throw new IllegalStateException("something is stepping the clock already");
        install();
        fps = framesPerSecond;
        frames = 0;
        videoStart = videoNanos();
        videoNanos = videoStart;
        gameStart = gameTime();
        gameNanos = gameStart;
        speed = 1;
        rampFrames = 0;
        segmentFrame = 0;
        segmentNanos = gameStart;
        steppingVideo = withVideo;
        stepping = true;
    }

    private static void install() {
        if (installed) return;
        // the game's own source (the graphics backend's timer) is replaced by this one, so read it first
        gameOffset = Util.getNanos() - System.nanoTime();
        Util.setTimeSource(VideoClock::gameTime);
        installed = true;
    }

    static void advanceFrame() {
        if (!stepping) return;
        if (rampFrames > 0) {
            // the speed half-way through this frame, so the ramp covers the distance a continuous one would
            double t = (frames - rampStartFrame + 0.5) / rampFrames;
            if (t >= 1) rampFrames = 0;
            changeSpeed(t >= 1 ? rampTo : rampFrom + (rampTo - rampFrom) * t);
        }
        frames++;
        if (steppingVideo) videoNanos = videoStart + framesToNanos(frames);
        long elapsed = framesToNanos(frames - segmentFrame);
        gameNanos = segmentNanos + (speed == 1 ? elapsed : Math.round(elapsed * speed));
    }

    private static long framesToNanos(long count) {
        return count * 1_000_000_000L / fps;
    }

    static void endStepping() {
        if (!stepping) return;
        long now = System.nanoTime();
        gameOffset = gameNanos - now;
        if (steppingVideo) videoOffset = videoNanos - now;
        speed = 1;
        rampFrames = 0;
        steppingVideo = false;
        stepping = false;
    }
}
