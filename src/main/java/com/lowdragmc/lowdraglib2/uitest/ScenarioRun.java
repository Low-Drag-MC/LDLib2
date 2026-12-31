package com.lowdragmc.lowdraglib2.uitest;

import com.lowdragmc.lowdraglib2.uitest.record.Pacing;
import com.lowdragmc.lowdraglib2.uitest.record.VideoClock;
import com.lowdragmc.lowdraglib2.uitest.report.RunReport;
import io.netty.channel.Channel;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The live state of one scenario: its step queue and the step machine's cursor.
 *
 * <p>Kept separate from the runner so that "where are we in this scenario" and "what phase is the
 * whole run in" stay independent — a scenario aborting is normal and must not disturb the run.
 */
public final class ScenarioRun {

    public final String name;
    public final ScenarioOptions options;
    public final List<Step> steps;
    public final List<Step> teardownSteps;
    public final RunReport.ScenarioReport report;

    /** Shared with {@link ServerContext}; concurrent because the server thread writes to it. */
    public final Map<String, Object> state = new ConcurrentHashMap<>();

    // step machine
    private final List<Step> executionQueue = new ArrayList<>();
    private int cursor;
    private Step current;
    private int attempt;
    private long firstAttemptGameNanos;
    private long firstAttemptVideoNanos;
    private long startedAtNanos;
    private boolean teardownStarted;

    private Pacing pacing;
    /** The connection {@link TestContext#networkDelay} slowed down. */
    @Nullable
    private Channel delayedChannel;

    /** Set by {@link TestContext#repeat(String)}; cleared before each attempt. */
    boolean repeatRequested;
    String waitingFor;

    public ScenarioRun(String name, ScenarioOptions options, List<Step> steps, List<Step> teardownSteps,
                       RunReport.ScenarioReport report) {
        this.name = name;
        this.options = options;
        this.steps = steps;
        this.teardownSteps = teardownSteps;
        this.report = report;
        this.executionQueue.addAll(steps);
    }

    public void begin(long nowNanos) {
        startedAtNanos = nowNanos;
    }

    public long elapsedNanos(long nowNanos) {
        return nowNanos - startedAtNanos;
    }

    /**
     * The step to run now, or {@code null} when the scenario is finished.
     *
     * <p>Reaching the end of the main queue switches to the teardown queue rather than finishing, so
     * cleanup runs exactly once whether the scenario completed, failed or aborted.
     */
    public Step peek() {
        if (cursor < executionQueue.size()) {
            return executionQueue.get(cursor);
        }
        if (!teardownStarted) {
            teardownStarted = true;
            cursor = 0;
            executionQueue.clear();
            executionQueue.addAll(teardownSteps);
            return executionQueue.isEmpty() ? null : executionQueue.getFirst();
        }
        return null;
    }

    public void advance() {
        cursor++;
        current = null;
        attempt = 0;
    }

    /**
     * Skips the rest of the scenario but keeps teardown. Called when a step throws under
     * {@link ErrorPolicy#ABORT_SCENARIO}, and when the scenario as a whole times out.
     */
    public void abortToTeardown() {
        if (!teardownStarted) {
            cursor = executionQueue.size();
        }
    }

    public boolean isInTeardown() {
        return teardownStarted;
    }

    public Step current() {
        return current;
    }

    public void startAttempt(Step step) {
        if (current != step) {
            current = step;
            attempt = 0;
            firstAttemptGameNanos = Util.getNanos();
            firstAttemptVideoNanos = VideoClock.videoNanos();
        }
        attempt++;
        repeatRequested = false;
    }

    public int attempt() {
        return attempt;
    }

    /** Game time since the current step's first attempt. */
    public long waitedNanos() {
        return Util.getNanos() - firstAttemptGameNanos;
    }

    /** Whether the current step has kept asking to run again for longer than it may. */
    boolean isOverdue(Step step) {
        // game time can stand still, and a wait for it would never give up
        long waited = step.videoTime || VideoClock.gameSpeed() == 0
                ? VideoClock.videoNanos() - firstAttemptVideoNanos : waitedNanos();
        return waited > effectiveTimeoutMs(step) * 1_000_000L;
    }

    public long effectiveSettleMs(Step step) {
        if (step.kind == StepKind.ASSERT && !options.settleAfterAssertions()) {
            return 0;
        }
        return step.settleMs >= 0 ? step.settleMs : options.defaultSettleMs();
    }

    public long effectiveTimeoutMs(Step step) {
        if (step.timeoutMs >= 0) return step.timeoutMs;
        return step.expectedMs + Math.max(options.defaultTimeoutMs(), step.minTimeoutMs);
    }

    /** Seeded by the scenario's name, so a scenario recorded twice moves the same way both times. */
    public Pacing pacing() {
        if (pacing == null) pacing = new Pacing(name.hashCode());
        return pacing;
    }

    void delayNetwork(Channel channel, int oneWayMs, int jitterMs) {
        NetworkDelay.set(channel, oneWayMs, jitterMs);
        delayedChannel = channel;
    }

    void restoreNetwork() {
        if (delayedChannel == null) return;
        NetworkDelay.set(delayedChannel, 0, 0);
        delayedChannel = null;
    }

    /** 1-based position for report indices and screenshot file-name prefixes. */
    public int stepIndex() {
        return cursor + 1;
    }
}
