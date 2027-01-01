package com.lowdragmc.lowdraglib2.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.client.LDLib2ClientRegistries;
import com.lowdragmc.lowdraglib2.client.window.BackgroundWindow;
import com.lowdragmc.lowdraglib2.client.window.OsWindow;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.utils.CursorOverlay;
import com.lowdragmc.lowdraglib2.uitest.capture.CaptureRequest;
import com.lowdragmc.lowdraglib2.uitest.capture.FrameCapture;
import com.lowdragmc.lowdraglib2.uitest.input.InputDriver;
import com.lowdragmc.lowdraglib2.uitest.mp.MPRunConfig;
import com.lowdragmc.lowdraglib2.uitest.record.Pacing;
import com.lowdragmc.lowdraglib2.uitest.record.RecordSettings;
import com.lowdragmc.lowdraglib2.uitest.record.SteppedTime;
import com.lowdragmc.lowdraglib2.uitest.record.Take;
import com.lowdragmc.lowdraglib2.uitest.record.TakeOptions;
import com.lowdragmc.lowdraglib2.uitest.record.VideoClock;
import com.lowdragmc.lowdraglib2.uitest.report.ReportWriter;
import com.lowdragmc.lowdraglib2.uitest.report.RunReport;
import com.lowdragmc.lowdraglib2.uitest.target.ElementPath;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.QueryProperties;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.client.gui.LoadingErrorScreen;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLVideo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The engine. Drives every scenario from a post-render frame hook, one step per frame.
 *
 * <p>The frame hook is {@code RenderFrameEvent.Post} rather than a screen render event, because a
 * screen event stops firing the moment no screen is open — which is exactly what happens right after
 * a world finishes loading, so the harness would stall there forever and only resume if a human
 * pressed escape.
 */
public final class UITestRunner {

    private enum Phase {
        WAIT_GAME_READY,
        PIN_OPTIONS,
        /** Live only: close the world an earlier run left loaded. */
        LEAVE_WORLD,
        CREATE_WORLD,
        AWAIT_WORLD,
        PIN_WORLD,
        /** Multi-process only: join the dedicated server instead of creating a world. */
        MP_CONNECT,
        MP_AWAIT_JOIN,
        MP_AWAIT_BEGIN,
        NEXT_SCENARIO,
        RUN_SCENARIO,
        FINISH,
        /** Report written, shutdown handed off. The frame loop must keep turning but do nothing. */
        EXITING
    }

    private static UITestRunner active;

    private final RunConfig config;
    private final RunReport report = new RunReport();
    private final Deque<ScenarioEntry> queue = new ArrayDeque<>();
    private final InputDriver inputDriver;
    private final String runId;
    private final String worldName;
    /** Present when this client is one process of a multi-process run. */
    @Nullable
    private final MPClientSession mpSession;
    /** Present when something else in this client asked for the run, see {@link #startLive}. */
    @Nullable
    private RunListener listener;
    /** What to run instead of a selection of registered scenarios. */
    @Nullable
    private UIScenario unregistered;
    private boolean freshWorld;

    private Phase phase = Phase.WAIT_GAME_READY;
    private long settleUntilNanos;
    private boolean inStep;
    private boolean awaitingHubConfigLogged;
    @Nullable
    private ScenarioRun currentRun;
    @Nullable
    private TestContext currentContext;
    @Nullable
    private RunReport.StepReport currentStepReport;
    private long stepStartedNanos;
    /**
     * A queue, not a slot: a step is free to ask for several captures, and each needs its own frame
     * so the image matches the state at the time it was requested. A single slot would silently drop
     * all but the last, which is the kind of loss you only notice when the screenshot you needed is
     * missing from a failure report.
     */
    private final Deque<CaptureRequest> pendingCaptures = new ArrayDeque<>();
    private long lastHeartbeatNanos = System.nanoTime();
    private long runStartedNanos;
    @Nullable
    private Take take;
    /** A take whose input is closed, while ffmpeg finalises the file. */
    @Nullable
    private Take closingTake;
    private String takeName;
    /** Why the open take stopped recording, raised as the failure of the step that was running. */
    @Nullable
    private Throwable takeFailure;
    @Nullable
    private SteppedTime steppedTime;
    private Runnable restoreFramePace = () -> {
    };
    /** Read by the watchdog thread, hence volatile. */
    private volatile boolean shuttingDown;
    /** When the finished run began to wind down, 0 before that (and for keepOpen); read by the watchdog. */
    private volatile long stopRequestedNanos;
    private volatile int exitCode;

    private record ScenarioEntry(String name, String group, UIScenario scenario, ScenarioOptions options,
                                 Class<?> scenarioClass) {
        boolean needsWorld() {
            return options.requiresWorld() && options.skipReason() == null;
        }
    }

    private UITestRunner(RunConfig config, String runId, @Nullable MPClientSession mpSession) {
        this.config = config;
        this.runId = runId;
        this.worldName = WorldBootstrap.worldNameFor(runId);
        this.inputDriver = InputDriver.of(config.inputMode());
        this.mpSession = mpSession;
    }

    @Nullable
    public static UITestRunner active() {
        return active;
    }

    /** Whether a run is in progress, until its report is written. */
    public static boolean isRunning() {
        return active != null && active.phase != Phase.EXITING;
    }

    /**
     * Starts a run if the launch asked for one. Called once, lazily, from the first rendered frame —
     * not from a mod-loading event, because registries and the window are not ready that early.
     */
    static void bootstrapIfRequested() {
        var mpConfig = MPRunConfig.fromSystemProperties();
        if (mpConfig != null && !mpConfig.isServer()) {
            var session = new MPClientSession(mpConfig);
            session.connectAsync();
            active = new UITestRunner(RunConfig.forMultiProcess(mpConfig.outDir()),
                    "mp_" + mpConfig.role(), session);
            active.begin();
            return;
        }
        var config = RunConfig.fromSystemProperties();
        if (config == null) return;
        // A pid-qualified id keeps two concurrent runs from sharing a world directory or an output dir.
        var runId = ProcessHandle.current().pid() + "_" + Integer.toHexString(System.identityHashCode(config));
        if (config.isSharded()) {
            // Only for reading logs and worlds back: the pid above is what actually makes it unique.
            runId = "shard%d_%s".formatted(config.shardIndex(), runId);
        }
        active = new UITestRunner(config, runId, null);
        active.begin();
    }

    /**
     * Starts a run inside an already-running game, reusing the loaded world and leaving it loaded.
     *
     * <p>Backs {@code /ldlib2_autotest run <name>}. A cold run spends most of its wall clock on Gradle,
     * mod loading and world creation, none of which changes between attempts — so while iterating on
     * a scenario, launch once with {@code -PldTestKeepOpen} and re-run from here.
     *
     * @return an error message, or {@code null} if the run started
     */
    @Nullable
    public static String runInteractive(String selection) {
        return runInteractive(RunConfig.interactive(selection), selection);
    }

    /** {@link #runInteractive(String)} for {@link UIRecording}s; backs {@code /ldlib2_autotest record <name>}. */
    @Nullable
    public static String recordInteractive(String selection) {
        return runInteractive(RunConfig.interactiveRecording(selection), selection);
    }

    @Nullable
    private static String runInteractive(RunConfig config, String selection) {
        if (isRunning()) {
            return "A UI test run is already in progress";
        }
        var runner = new UITestRunner(config, "interactive", null);
        runner.begin();
        runner.collectEnvironment(Minecraft.getInstance());
        runner.collectScenarios();
        if (runner.queue.isEmpty()) {
            return "Selection '" + selection + "' matched no scenarios";
        }
        // An interactive run reuses whatever world is loaded rather than creating one, so say so up
        // front instead of letting the scenario fail somewhere in the middle on a null player.
        if (Minecraft.getInstance().level == null
                && runner.queue.stream().anyMatch(ScenarioEntry::needsWorld)) {
            return "Selection '" + selection + "' needs a loaded world; join one first";
        }
        runner.inputDriver.install();
        runner.installBackgroundMode();
        runner.phase = Phase.NEXT_SCENARIO;
        active = runner;
        return null;
    }

    /**
     * Starts a run in a client that is up, in a world of its own and with the options every run starts from.
     * Returns at once; {@code listener} hears the rest. The client stays up afterwards.
     *
     * @param freshWorld   create a new world even when one is loaded; {@code false} reuses it as it was left
     * @param unregistered run this instead of what {@code config} selects
     * @throws IllegalStateException while another run is in progress
     */
    public static void startLive(RunConfig config, String runId, boolean freshWorld, @Nullable UIScenario unregistered,
                                 RunListener listener) {
        if (isRunning()) throw new IllegalStateException("a UI test run is already in progress");
        var runner = new UITestRunner(config, runId, null);
        runner.freshWorld = freshWorld;
        runner.unregistered = unregistered;
        runner.listener = listener;
        active = runner;
        runner.begin();
    }

    /** Registered scenario names, for command completion and {@code /ldlib2_autotest list}. */
    public static List<String> registeredScenarioNames() {
        var registry = LDLib2ClientRegistries.UI_SCENARIOS;
        if (registry == null) return List.of();
        var names = new ArrayList<String>();
        for (var holder : registry) {
            names.add(holder.annotation().name());
        }
        names.sort(String::compareTo);
        return names;
    }

    /** Registered recording names, for command completion. */
    public static List<String> registeredRecordingNames() {
        var registry = LDLib2ClientRegistries.UI_RECORDINGS;
        if (registry == null) return List.of();
        var names = new ArrayList<String>();
        for (var holder : registry) {
            names.add(holder.annotation().name());
        }
        names.sort(String::compareTo);
        return names;
    }

    private void begin() {
        runStartedNanos = System.nanoTime();
        report.runId = runId;
        report.startedAt = System.currentTimeMillis();
        report.selection = config.selection();
        LDLib2.LOGGER.info("[uitest] run {} armed with selection '{}', output {}",
                runId, config.selection(), config.outDir());
    }

    // region frame loop

    /**
     * Called once per rendered frame.
     *
     * <p>The re-entrancy guard covers the whole body, not just step execution: several of the things
     * a phase does — world creation above all — pump the render loop internally, which fires this
     * event again from inside the call. Without the guard, world creation restarts on every nested
     * frame and the run never progresses past it.
     */
    public void onFrame() {
        captureVideoFrame();
        if (steppedTime != null) steppedTime.frame();
        if (inStep) return;
        inStep = true;
        try {
            onFrameInternal();
        } finally {
            inStep = false;
        }
    }

    private void onFrameInternal() {
        lastHeartbeatNanos = System.nanoTime();
        var minecraft = Minecraft.getInstance();

        // A resource reload replaces the screen and blocks input; nothing we do would stick.
        if (minecraft.gui.overlay() != null) return;

        // A dead orchestrator must never leave game processes running. Going through fatal/FINISH
        // still writes whatever report exists, which is more than an orphaned process would leave.
        if (mpSession != null && mpSession.hub().isLost()
                && phase != Phase.FINISH && phase != Phase.EXITING) {
            fatal("the control hub connection was lost");
            return;
        }

        if (!pendingCaptures.isEmpty()) {
            servicePendingCapture(pendingCaptures.poll());
            return;
        }

        if (VideoClock.videoNanos() < settleUntilNanos) return;

        switch (phase) {
            case WAIT_GAME_READY -> {
                var screen = minecraft.gui.screen();
                if (listener != null || isGameReady(minecraft)) {
                    phase = Phase.PIN_OPTIONS;
                } else if (screen instanceof LoadingErrorScreen && ModLoader.hasErrors()) {
                    fatal("mod loading failed: " + loadingIssues());
                } else if (elapsedMsSince(runStartedNanos) > 180_000) {
                    fatal("never reached the title screen (stuck on "
                            + (screen == null ? "no screen" : screen.getClass().getName()) + ")");
                }
            }
            case PIN_OPTIONS -> {
                // Multi-process: the selection and game port arrive in the hub's config message, so
                // scenario collection cannot happen until it does.
                if (mpSession != null && mpSession.hub().config() == null) {
                    if (!awaitingHubConfigLogged) {
                        awaitingHubConfigLogged = true;
                        LDLib2.LOGGER.info("[mptest] waiting for the hub's run configuration");
                    }
                    if (elapsedMsSince(runStartedNanos) > 120_000) {
                        fatal("the hub never sent its configuration");
                    }
                    return;
                }
                // Returns false until the window has actually reached the requested size. Everything
                // below measures the window, so running it early would record — and lay the first
                // scenario out against — the size the window had at launch.
                if (!pinOptions(minecraft)) return;
                collectEnvironment(minecraft);
                collectScenarios();
                // Here rather than after world creation: a run whose scenarios all opt out of a world
                // skips that phase entirely, and would otherwise never get the key-state override.
                inputDriver.install();
                installBackgroundMode();
                if (mpSession != null) {
                    // Join even with an empty queue: the hub only releases `begin` once every
                    // launched client is in the world, so a non-participating client that bailed
                    // here would deadlock the ones with work to do.
                    if (queue.isEmpty()) {
                        LDLib2.LOGGER.warn("[uitest] no MP scenarios for role '{}' - joining anyway",
                                mpSession.role());
                    }
                    phase = Phase.MP_CONNECT;
                } else if (queue.isEmpty()) {
                    // A shard legitimately gets nothing when there are more shards than scenarios, so
                    // only a serial run can call this a failure. For a sharded one the question is
                    // whether the selection matched anything *anywhere*, which only the merger can
                    // answer - it has every shard's `known` list.
                    if (config.isSharded()) {
                        LDLib2.LOGGER.info("[uitest] shard {}/{} has no scenarios to run",
                                config.shardIndex(), config.shardCount());
                    } else {
                        // Not just a log line: leaving the status alone let a typo'd -PldTest write an
                        // empty report that verifyUiTest read as a pass, so the gate went green having
                        // tested nothing at all.
                        emptySelection();
                    }
                    phase = Phase.FINISH;
                } else {
                    phase = minecraft.level == null ? phaseWithNoWorldLoaded()
                            : freshWorld ? Phase.LEAVE_WORLD
                            : Phase.PIN_WORLD;
                }
                // One frame for the resize to take effect before anything measures the viewport.
                settle(50);
            }
            case LEAVE_WORLD -> {
                phase = phaseWithNoWorldLoaded();
                WorldBootstrap.leaveLevel(minecraft);
            }
            case CREATE_WORLD -> {
                WorldBootstrap.deleteStaleWorlds(minecraft);
                LDLib2.LOGGER.info("[uitest] creating world '{}'", worldName);
                // Advance before the call, not after: world creation runs its own render loop.
                phase = Phase.AWAIT_WORLD;
                WorldBootstrap.createFreshLevel(minecraft, worldName);
            }
            case AWAIT_WORLD -> {
                if (minecraft.player != null && minecraft.level != null
                        && minecraft.getSingleplayerServer() != null) {
                    phase = Phase.PIN_WORLD;
                } else if (elapsedMsSince(runStartedNanos) > 180_000) {
                    fatal("world never finished loading");
                }
            }
            case PIN_WORLD -> {
                var server = minecraft.getSingleplayerServer();
                if (server != null) {
                    server.execute(() -> WorldBootstrap.pinWorldRules(server));
                }
                // Close the "downloading terrain" screen so the first scenario starts from nothing open.
                minecraft.gui.setScreen(null);
                phase = Phase.NEXT_SCENARIO;
                // The gamerule commands were queued onto the server thread; give them a tick to land
                // so the first scenario does not race "kill @e" spawning particles into a capture.
                settle(100);
            }
            case MP_CONNECT -> {
                assert mpSession != null;
                var gamePort = mpSession.gamePort();
                LDLib2.LOGGER.info("[mptest] '{}' connecting to 127.0.0.1:{} (attempt {})",
                        mpSession.role(), gamePort, mpSession.connectAttempts() + 1);
                mpSession.beginConnectAttempt();
                // Advance before the call: startConnecting swaps screens and pumps events.
                phase = Phase.MP_AWAIT_JOIN;
                ConnectScreen.startConnecting(new TitleScreen(), minecraft,
                        new ServerAddress("127.0.0.1", gamePort, QueryProperties.EMPTY),
                        new ServerData("LDLib2 MP Test", "127.0.0.1:" + gamePort, ServerData.Type.OTHER),
                        false, null);
            }
            case MP_AWAIT_JOIN -> {
                assert mpSession != null;
                if (minecraft.player != null && minecraft.level != null) {
                    LDLib2.LOGGER.info("[mptest] '{}' joined the dedicated server", mpSession.role());
                    minecraft.gui.setScreen(null);
                    mpSession.sendJoined();
                    phase = Phase.MP_AWAIT_BEGIN;
                    settle(100);
                } else if (minecraft.gui.screen() instanceof DisconnectedScreen) {
                    if (mpSession.connectAttempts() >= 10) {
                        fatal("could not join the dedicated server after "
                                + mpSession.connectAttempts() + " attempts");
                    } else {
                        LDLib2.LOGGER.warn("[mptest] join attempt failed; retrying");
                        phase = Phase.MP_CONNECT;
                        settle(2_000);
                    }
                } else if (elapsedMsSince(runStartedNanos) > 300_000) {
                    fatal("never joined the dedicated server");
                }
            }
            case MP_AWAIT_BEGIN -> {
                assert mpSession != null;
                if (mpSession.hub().isBegun()) {
                    LDLib2.LOGGER.info("[mptest] '{}' starting scenarios", mpSession.role());
                    phase = Phase.NEXT_SCENARIO;
                } else if (elapsedMsSince(runStartedNanos) > 420_000) {
                    fatal("the hub never sent 'begin' - did another client fail to join?");
                }
            }
            case NEXT_SCENARIO -> startNextScenario(minecraft);
            case RUN_SCENARIO -> tickScenario();
            case FINISH -> finish(minecraft);
            case EXITING -> {
                // Nothing to do, but the frame loop must keep turning: Minecraft's shutdown wants a
                // live render thread, and keepOpen leaves the game usable.
            }
        }
    }

    private Phase phaseWithNoWorldLoaded() {
        return queue.stream().anyMatch(ScenarioEntry::needsWorld) ? Phase.CREATE_WORLD : Phase.NEXT_SCENARIO;
    }

    /**
     * Whether the client has finished starting and shows the title screen. A fresh game directory (an mp client's
     * first launch, a clean checkout) boots into accessibility onboarding instead; that is dismissed the way its
     * button would, or a run would wait forever without a single log line.
     */
    public static boolean isGameReady(Minecraft minecraft) {
        var screen = minecraft.gui.screen();
        if (screen instanceof AccessibilityOnboardingScreen) {
            LDLib2.LOGGER.info("[uitest] dismissing first-launch accessibility onboarding");
            minecraft.options.onboardAccessibility = false;
            minecraft.options.save();
            minecraft.gui.setScreen(new TitleScreen());
            return false;
        }
        if (screen instanceof LoadingErrorScreen && !ModLoader.hasErrors()) {
            // NeoForge waits here for somebody to press Continue, and logs the warnings nowhere else
            LDLib2.LOGGER.warn("[uitest] continuing past mod loading warnings: {}", loadingIssues());
            minecraft.gui.setScreen(new TitleScreen());
            return false;
        }
        return screen instanceof TitleScreen;
    }

    private void startNextScenario(Minecraft minecraft) {
        // Whatever the previous scenario left open must not leak into the next one.
        if (minecraft.player != null) minecraft.player.closeContainer();
        minecraft.gui.setScreen(null);

        var entry = queue.poll();
        if (entry == null) {
            phase = Phase.FINISH;
            return;
        }

        var scenarioReport = new RunReport.ScenarioReport();
        scenarioReport.name = entry.name();
        scenarioReport.group = entry.group();
        scenarioReport.className = entry.scenarioClass().getName();
        scenarioReport.tags.addAll(entry.options().tags());
        report.scenarios.add(scenarioReport);
        if (entry.options().skipReason() != null) {
            scenarioReport.status = RunReport.Status.SKIPPED;
            scenarioReport.skipReason = entry.options().skipReason();
            LDLib2.LOGGER.warn("[uitest] --- scenario '{}' skipped: {}", entry.name(), scenarioReport.skipReason);
            if (mpSession != null) {
                mpSession.onScenarioFinished(entry.name(), scenarioReport.status);
            }
            return;
        }

        // Applied per scenario: the right GUI scale depends on the UI being tested, and a run may
        // cover both a small panel and a full-screen editor.
        int scale = entry.options().guiScaleOverride() >= 0
                ? entry.options().guiScaleOverride() : config.guiScale();
        if (minecraft.options.guiScale().get() != scale) {
            minecraft.options.guiScale().set(scale);
            minecraft.resizeGui();
            // Let the relayout land before the first step measures anything.
            settle(50);
        }

        if (config.recordings()) {
            // A take that is renamed or removed must not leave its old video behind to be mistaken for current.
            deleteRecursively(config.outDir().resolve(sanitize(entry.name())));
        }

        var builder = new ScenarioBuilder();
        try {
            entry.scenario().define(builder);
        } catch (Throwable t) {
            scenarioReport.status = RunReport.Status.ERROR;
            scenarioReport.error = RunReport.ErrorInfo.of(t);
            LDLib2.LOGGER.error("[uitest] scenario '{}' failed while being defined", entry.name(), t);
            if (mpSession != null) {
                // Skipping a scenario without a word would leave the other processes waiting out
                // their barrier budgets on segments this client will never run.
                mpSession.onScenarioFinished(entry.name(), scenarioReport.status);
            }
            return;
        }

        currentRun = new ScenarioRun(entry.name(), entry.options(), builder.steps(),
                builder.teardownSteps(), scenarioReport);
        currentRun.begin(System.nanoTime());
        currentContext = new TestContext(currentRun, this);
        phase = Phase.RUN_SCENARIO;
        if (listener != null) listener.scenarioStarted(entry.name());
        LDLib2.LOGGER.info("[uitest] --- scenario '{}' ({} steps)", entry.name(), builder.steps().size());
    }

    /**
     * One step per frame. Everything about this method's shape exists to guarantee that: a step
     * always observes a UI that has been rendered at least once since the previous step, which is
     * what makes hover, layout and the pose caches valid when it reads them.
     */
    private void tickScenario() {
        var run = currentRun;
        var ctx = currentContext;
        if (run == null || ctx == null) {
            phase = Phase.NEXT_SCENARIO;
            return;
        }

        long now = System.nanoTime();
        // a recording can run slower than real time, and its budget is wall-clock time
        long budgetMs = run.options.scenarioTimeoutMs() * (config.recordings() ? 4 : 1);
        if (run.elapsedNanos(now) > budgetMs * 1_000_000L && !run.isInTeardown()) {
            LDLib2.LOGGER.error("[uitest] scenario '{}' exceeded its {} ms budget", run.name, budgetMs);
            run.report.status = RunReport.Status.worst(run.report.status, RunReport.Status.ERROR);
            if (run.report.error == null) {
                run.report.error = RunReport.ErrorInfo.of(
                        new IllegalStateException("scenario timed out after " + budgetMs + " ms"));
            }
            run.abortToTeardown();
        }

        boolean cleaningUp = run.isInTeardown();
        var step = run.peek();
        if (step == null) {
            finishScenario(run);
            return;
        }
        if (!cleaningUp && run.isInTeardown()) {
            // a scenario that failed with time held or frozen must not hold up its own cleanup
            resumeTime();
            VideoClock.setGameSpeed(1);
        }

        if (run.current() != step) {
            currentStepReport = new RunReport.StepReport();
            currentStepReport.index = run.stepIndex();
            currentStepReport.name = step.name;
            currentStepReport.kind = step.kind.name();
            currentStepReport.group = step.group;
            currentStepReport.settleMs = run.effectiveSettleMs(step);
            run.report.steps.add(currentStepReport);
            stepStartedNanos = now;
            if (take != null) take.step(step.name);
        }
        run.startAttempt(step);
        ctx.bindStep(currentStepReport);

        inStep = true;
        Throwable failure = null;
        try {
            step.body.run(ctx);
        } catch (Throwable t) {
            failure = t;
        } finally {
            inStep = false;
        }
        if (failure == null && takeFailure != null) {
            failure = new IllegalStateException("take '" + takeName + "' stopped recording: " + takeFailure, takeFailure);
        }
        takeFailure = null;

        if (failure == null && run.repeatRequested) {
            if (run.isOverdue(step)) {
                failure = new IllegalStateException("timed out after " + run.effectiveTimeoutMs(step)
                        + " ms waiting for: " + run.waitingFor
                        + (step.videoTime || VideoClock.gameSpeed() != 0 ? ""
                        : steppedTime != null ? " (the scenario holds time; stepTime lets some pass)"
                        : " (the take has the game frozen, gameSpeed(0))"));
                currentStepReport.waitingFor = run.waitingFor;
            } else {
                // Same step again next frame. No settle: a wait should poll as fast as frames allow.
                return;
            }
        }

        completeStep(run, step, failure);
    }

    private void completeStep(ScenarioRun run, Step step, @Nullable Throwable failure) {
        var stepReport = currentStepReport;
        stepReport.attempts = run.attempt();
        stepReport.durationMs = (System.nanoTime() - stepStartedNanos) / 1_000_000L;

        boolean checksFailed = stepReport.checks.stream().anyMatch(check -> !check.passed);
        if (failure != null) {
            stepReport.status = RunReport.Status.ERROR;
            stepReport.error = RunReport.ErrorInfo.of(failure);
            LDLib2.LOGGER.error("[uitest] {} / step {} '{}' errored: {}", run.name, stepReport.index,
                    step.name, failure.toString());
        } else if (checksFailed) {
            stepReport.status = RunReport.Status.FAIL;
            stepReport.checks.stream().filter(check -> !check.passed).forEach(check ->
                    LDLib2.LOGGER.error("[uitest] {} / CHECK FAILED: {}{}", run.name, check.desc,
                            check.expected == null ? ""
                                    : " (expected " + check.expected + ", actual " + check.actual + ")"));
        } else {
            stepReport.status = RunReport.Status.PASS;
        }

        run.report.status = RunReport.Status.worst(run.report.status, stepReport.status);

        boolean bad = failure != null || checksFailed;
        if (bad && run.options.captureOnFailure()) {
            pendingCaptures.add(new CaptureRequest(CaptureRequest.Kind.ERROR, run.name,
                    "error", stepReport.index, stepReport, null));
        } else if (run.options.captureEveryStep()) {
            pendingCaptures.add(new CaptureRequest(CaptureRequest.Kind.FULL, run.name,
                    "step", stepReport.index, stepReport, null));
        }

        run.advance();

        if (failure != null && run.options.errorPolicy() == ErrorPolicy.ABORT_SCENARIO && !run.isInTeardown()) {
            LDLib2.LOGGER.error("[uitest] aborting scenario '{}'; running teardown", run.name);
            if (run.report.error == null) run.report.error = stepReport.error;
            run.abortToTeardown();
        }

        settle(step.paced && take != null ? 0 : run.effectiveSettleMs(step));
    }

    private void finishScenario(ScenarioRun run) {
        abortOpenTake(run);
        resumeTime();
        HarnessCamera.set(null);
        run.restoreNetwork();
        takeFailure = null;
        run.report.durationMs = run.elapsedNanos(System.nanoTime()) / 1_000_000L;
        LDLib2.LOGGER.info("[uitest] --- scenario '{}' {} in {} ms", run.name, run.report.status,
                run.report.durationMs);
        if (mpSession != null) {
            // Broadcast anything this client never announced (abort, timeout) so the other
            // processes' barriers fail fast instead of waiting out their own timeouts.
            mpSession.onScenarioFinished(run.name, run.report.status);
        }
        if (listener != null) listener.scenarioFinished(run.report);
        currentRun = null;
        currentContext = null;
        currentStepReport = null;
        phase = Phase.NEXT_SCENARIO;
    }

    // endregion

    // region captures

    /** Queues a full-frame capture. Serviced next frame, so it shows the state the step produced. */
    public void requestFullCapture(ScenarioRun run, RunReport.StepReport stepReport, String label) {
        enqueueCapture(new CaptureRequest(CaptureRequest.Kind.FULL, run.name, label,
                stepReport.index, stepReport, null));
    }

    public void requestElementCapture(ScenarioRun run, RunReport.StepReport stepReport, String label,
                                      ElementRef element) {
        enqueueCapture(new CaptureRequest(CaptureRequest.Kind.ELEMENT, run.name, label,
                stepReport.index, stepReport, element));
    }

    /** Queues a capture of a render target that is not the game's frame. See {@link CaptureRequest.Kind#SURFACE}. */
    public void requestSurfaceCapture(ScenarioRun run, RunReport.StepReport stepReport, String label,
                                      UISurface surface) {
        enqueueCapture(new CaptureRequest(CaptureRequest.Kind.SURFACE, run.name, label,
                stepReport.index, stepReport, null, surface));
    }

    private void enqueueCapture(CaptureRequest request) {
        pendingCaptures.add(request);
        // The frame about to be rendered is the one this reads back, so the stand-in pointer has to go
        // now: a real cursor is composited by the window manager and never lands in a framebuffer.
        CursorOverlay.setHidden(true);
    }

    private void servicePendingCapture(@Nullable CaptureRequest request) {
        if (request == null) return;

        NativeImage frame = null;
        NativeImage cropped = null;
        try {
            // A window's own target, when asked for. It was last drawn into after this frame's step
            // ran - windows are driven at the end of the frame, after the runner - so it holds the
            // state the requesting step produced, which is the same promise a full capture makes.
            frame = request.surface == null ? FrameCapture.grab() : FrameCapture.grab(request.surface.target());
            var fileName = "%02d_%s".formatted(request.stepIndex, sanitize(request.label));
            var directory = config.outDir().resolve("screenshots").resolve(sanitize(request.scenarioName));

            var reference = new RunReport.CaptureRef();
            reference.kind = request.kind.name();

            if (request.kind == CaptureRequest.Kind.ELEMENT && request.element != null) {
                cropped = FrameCapture.crop(frame, request.element.bounds(), 2f);
                if (cropped == null) {
                    request.stepReport.log.add("element capture '" + request.label
                            + "' skipped: the element is entirely off screen");
                    return;
                }
                fileName += "__" + ElementPath.slug(request.element.path());
                reference.elementPath = request.element.path();
                reference.suspect = FrameCapture.write(cropped, directory.resolve(fileName + ".png"));
            } else {
                reference.suspect = FrameCapture.write(frame, directory.resolve(fileName + ".png"));
            }

            reference.path = config.outDir().relativize(directory.resolve(fileName + ".png"))
                    .toString().replace('\\', '/');
            request.stepReport.captures.add(reference);
            report.totals.captures++;
            if (reference.suspect) {
                LDLib2.LOGGER.warn("[uitest] capture '{}' is a single flat colour - wrong framebuffer?",
                        reference.path);
            }
        } catch (Throwable t) {
            LDLib2.LOGGER.error("[uitest] capture '{}' failed", request.label, t);
            request.stepReport.log.add("capture '" + request.label + "' failed: " + t);
        } finally {
            FrameCapture.closeQuietly(cropped);
            FrameCapture.closeQuietly(frame);
            // Queued captures are serviced one per frame, so the pointer stays away until the last one
            // has been read back. A take draws its own pointer into the video, so it stays away then too.
            if (pendingCaptures.isEmpty() && take == null) {
                CursorOverlay.setHidden(false);
            }
        }
    }

    // endregion

    // region recording

    /** Whether this run encodes {@code take(..)} blocks to video. */
    public boolean isRecording() {
        return config.record() != null;
    }

    /** How takes are encoded, or {@code null} when this run does not record. */
    @Nullable
    public RecordSettings recordSettings() {
        return config.record();
    }

    /**
     * The rhythm gestures keep while a take is recording, or {@code null} when none is, in which case
     * gestures run at test speed.
     */
    @Nullable
    public Pacing pacing() {
        return take != null && currentRun != null ? currentRun.pacing() : null;
    }

    /** The take recording right now, or {@code null}. Captions, spotlights and zooms go through it. */
    @Nullable
    public Take currentTake() {
        return take;
    }

    void startTake(TestContext ctx, String name, TakeOptions options) throws IOException {
        var settings = config.record();
        if (settings == null) return;
        if (take != null || closingTake != null) {
            throw new IllegalStateException("take '" + name + "' started while take '" + takeName + "' is still open");
        }
        if (steppedTime != null) {
            throw new IllegalStateException("take '" + name + "' started while the scenario holds time; resumeTime() first");
        }
        float[] target = null;
        if (options.regionSelector() != null) {
            var bounds = ctx.el(options.regionSelector()).bounds();
            target = new float[]{bounds.x(), bounds.y(), bounds.width(), bounds.height()};
        }
        var directory = config.outDir().resolve(sanitize(ctx.run().name));
        var window = ctx.mc().getWindow();
        take = Take.open(settings, options, sanitize(name), directory, inputDriver,
                Minecraft.getInstance().gameRenderer.mainRenderTarget(), window.getGuiScale(), target);
        takeName = name;
        CursorOverlay.setHidden(true);
        var home = take.home();
        float cursorX = inputDriver.cursorX();
        float cursorY = inputDriver.cursorY();
        float insetX = home[2] * 0.08f;
        float insetY = home[3] * 0.08f;
        if (cursorX < home[0] + insetX || cursorX > home[0] + home[2] - insetX
                || cursorY < home[1] + insetY || cursorY > home[1] + home[3] - insetY) {
            inputDriver.moveTo(home[0] + home[2] / 2f, home[1] + home[3] / 2f);
        }
        ctx.log("recording " + relativeToOut(take.video()));
    }

    /** @return {@code false} while ffmpeg is still finalising the file */
    boolean finishTake(TestContext ctx) {
        if (take != null) {
            var closing = take;
            take = null;
            restoreCursorOverlay();
            try {
                closing.finish();
            } catch (IOException | RuntimeException e) {
                closing.abort();
                throw e instanceof IOException io ? new UncheckedIOException(io) : (RuntimeException) e;
            }
            closingTake = closing;
        }
        var closing = closingTake;
        if (closing == null) return true;
        if (!closing.isDone()) return false;
        closingTake = null;
        ctx.log("take '" + takeName + "': " + closing.summary());
        LDLib2.LOGGER.info("[uitest] take '{}': {}", takeName, closing.summary());
        if (closing.failure() != null) throw new UncheckedIOException(closing.failure());
        if (closing.posterMissing()) {
            ctx.log("take '" + takeName + "' wrote no poster: its time is past the end of the video");
        }
        addCapture(ctx.stepReport(), "VIDEO", closing.video());
        for (var file : closing.extras()) {
            var fileName = file.getFileName().toString();
            addCapture(ctx.stepReport(), fileName.endsWith(".png") ? "POSTER" : fileName.endsWith(".vtt") ? "CAPTIONS" : "TIMELINE", file);
        }
        return true;
    }

    private void addCapture(RunReport.StepReport stepReport, String kind, Path file) {
        var reference = new RunReport.CaptureRef();
        reference.kind = kind;
        reference.path = relativeToOut(file);
        stepReport.captures.add(reference);
    }

    private void restoreCursorOverlay() {
        if (pendingCaptures.isEmpty()) {
            CursorOverlay.setHidden(false);
        }
    }

    private void captureVideoFrame() {
        var recording = take;
        if (recording == null) return;
        try {
            recording.captureFrame(Minecraft.getInstance().gameRenderer.mainRenderTarget());
        } catch (Throwable t) {
            LDLib2.LOGGER.error("[uitest] take '{}' failed", takeName, t);
            take = null;
            takeFailure = t;
            restoreCursorOverlay();
            // keep what was recorded playable: close normally whatever failed, and only then give up on it
            try {
                recording.finish();
                closingTake = recording;
            } catch (Throwable unfinished) {
                recording.abort();
            }
        }
    }

    /** A take its scenario never closed, such as one an abort skipped the end of. Keeps what was recorded. */
    private void abortOpenTake(ScenarioRun run) {
        var open = take != null ? take : closingTake;
        if (open == null) return;
        take = null;
        closingTake = null;
        restoreCursorOverlay();
        try {
            open.finish();
            // Nothing renders while this waits, and on Vulkan only rendered frames complete the reads still in
            // flight: close with what has come back - all but the last frame or two - rather than wait for them.
            open.closeNow();
            long deadline = System.nanoTime() + 30_000_000_000L;
            while (!open.isDone() && System.nanoTime() < deadline) {
                Thread.sleep(20);
            }
        } catch (Throwable t) {
            LDLib2.LOGGER.warn("[uitest] could not finalise take '{}'", takeName, t);
        }
        if (!open.isDone()) open.abort();
        var message = "take '" + takeName + "' was cut short: " + open.summary() + " -> " + open.video();
        LDLib2.LOGGER.warn("[uitest] {}", message);
        if (!run.report.steps.isEmpty()) {
            run.report.steps.getLast().log.add(message);
        }
    }

    private String relativeToOut(Path path) {
        return config.outDir().relativize(path).toString().replace('\\', '/');
    }

    // endregion

    // region held time

    void holdTime() {
        if (take != null) {
            throw new IllegalStateException("take '" + takeName + "' owns time while it records; use gameSpeed(0) in it");
        }
        if (steppedTime == null) steppedTime = new SteppedTime();
    }

    @Nullable
    SteppedTime steppedTime() {
        return steppedTime;
    }

    void resumeTime() {
        if (steppedTime == null) return;
        steppedTime.end();
        steppedTime = null;
    }

    // endregion

    private void finish(Minecraft minecraft) {
        shuttingDown = true;
        if (currentRun != null) {
            abortOpenTake(currentRun);
            currentRun.restoreNetwork();
        }
        resumeTime();
        HarnessCamera.set(null);
        restoreFramePace.run();
        inputDriver.uninstall();
        uninstallBackgroundMode();
        report.finishedAt = System.currentTimeMillis();
        report.durationMs = elapsedMsSince(runStartedNanos);
        ReportWriter.finalise(report);
        exitCode = RunReport.Status.PASS.equals(report.status) ? 0 : 1;
        if (!config.keepOpen()) {
            // timed from here, not from the stop below: writing the report and telling the orchestrator can hang too
            stopRequestedNanos = System.nanoTime();
        }
        ReportWriter.write(report, config.outDir());
        ReportWriter.logSummary(report);

        if (mpSession != null) {
            // After the report hit disk: the orchestrator merges from files once processes exit.
            mpSession.onRunDone(report.status);
        }

        if (config.keepOpen()) {
            LDLib2.LOGGER.info("[uitest] keepOpen is set - leaving the game running");
            phase = Phase.EXITING;
            if (listener != null) listener.runFinished(report);
            return;
        }

        LDLib2.LOGGER.info("[uitest] shutting down with exit code {}", exitCode);
        phase = Phase.EXITING;
        armExitCode(exitCode);
        minecraft.gui.setScreen(null);

        // Minecraft#stop only flips the main loop's running flag. Everything else - unloading the
        // level, halting the integrated server, releasing the session lock - happens on the way out
        // of the loop, on the render thread, where it belongs.
        //
        // Do NOT disconnect() or System.exit() from here. Both are called from inside a frame event,
        // which is inside runTick(); disconnect() runs its own nested render loop and System.exit()
        // parks the render thread inside a shutdown that is waiting on that same thread. Either one
        // hangs the process at 100% of the way through a passing run.
        minecraft.stop();
    }

    /**
     * Makes a failing run exit non-zero.
     *
     * <p>The clean shutdown path always exits 0, so the code is forced from a shutdown hook. This is
     * a secondary signal only — the Gradle {@code verifyUiTest} task reads {@code report.json} and is
     * authoritative, precisely because it also catches the case where the client dies before writing
     * a report at all.
     */
    private void armExitCode(int exitCode) {
        if (exitCode == 0) return;
        Runtime.getRuntime().addShutdownHook(new Thread(
                () -> Runtime.getRuntime().halt(exitCode), "ldlib2-uitest-exit-code"));
    }

    /**
     * Records that the selection matched nothing, as an error rather than an empty pass.
     *
     * <p>Same verdict the multi-process merger already reaches for its own empty case: a mistyped
     * selection must not be indistinguishable from a suite that passed.
     */
    private void emptySelection() {
        var reason = "selection '" + config.selection() + "' matched no scenarios";
        LDLib2.LOGGER.error("[uitest] {}", reason);
        report.status = RunReport.Status.worst(report.status, RunReport.Status.ERROR);
        var scenarioReport = new RunReport.ScenarioReport();
        scenarioReport.name = "<selection>";
        scenarioReport.status = RunReport.Status.ERROR;
        scenarioReport.error = RunReport.ErrorInfo.of(new IllegalStateException(reason));
        report.scenarios.add(scenarioReport);
    }

    /**
     * Everything mod loading complained about, as one line — key and arguments rather than the
     * translated text, because a run has no reason to hold the language the reader speaks.
     */
    private static String loadingIssues() {
        var issues = ModLoader.getLoadingIssues();
        if (issues.isEmpty()) {
            return "none reported, which means something other than mod loading opened that screen";
        }
        var joined = new StringBuilder();
        for (var issue : issues) {
            if (!joined.isEmpty()) joined.append(" | ");
            joined.append(issue.severity()).append(' ').append(issue.translationKey())
                    .append(' ').append(issue.translationArgs());
        }
        return joined.toString();
    }

    private void fatal(String reason) {
        LDLib2.LOGGER.error("[uitest] fatal: {}", reason);
        report.status = RunReport.Status.ERROR;
        var scenarioReport = new RunReport.ScenarioReport();
        scenarioReport.name = "<bootstrap>";
        scenarioReport.status = RunReport.Status.ERROR;
        scenarioReport.error = RunReport.ErrorInfo.of(new IllegalStateException(reason));
        report.scenarios.add(scenarioReport);
        phase = Phase.FINISH;
    }

    /** Whether the watchdog should stand down — shutdown legitimately stops producing frames. */
    boolean isShuttingDown() {
        return shuttingDown;
    }

    long stopRequestedNanos() {
        return stopRequestedNanos;
    }

    int exitCode() {
        return exitCode;
    }

    /** Called by the watchdog when no frame has arrived for too long. */
    void reportHang(String threadDump) {
        report.status = RunReport.Status.HUNG;
        var scenarioReport = currentRun == null ? new RunReport.ScenarioReport() : currentRun.report;
        if (currentRun == null) {
            scenarioReport.name = "<no scenario>";
            report.scenarios.add(scenarioReport);
        }
        scenarioReport.status = RunReport.Status.HUNG;
        scenarioReport.error = new RunReport.ErrorInfo();
        scenarioReport.error.type = "Hang";
        scenarioReport.error.message = "no rendered frame for " + config.watchdogSeconds() + "s";
        scenarioReport.error.stackTrace = threadDump;
        report.finishedAt = System.currentTimeMillis();
        ReportWriter.finalise(report);
        ReportWriter.write(report, config.outDir());
        if (listener != null) listener.runFinished(report);
    }

    long lastHeartbeatNanos() {
        return lastHeartbeatNanos;
    }

    RunConfig config() {
        return config;
    }

    public InputDriver input() {
        return inputDriver;
    }

    /** Whether this run is one client of a multi-process test. */
    public boolean isMultiProcess() {
        return mpSession != null;
    }

    /** This client's role in a multi-process run, or {@code null} in solo/interactive runs. */
    @Nullable
    public String mpRole() {
        return mpSession == null ? null : mpSession.role();
    }

    private void settle(long millis) {
        settleUntilNanos = VideoClock.videoNanos() + Math.max(0, millis) * 1_000_000L;
    }

    private static long elapsedMsSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    /**
     * A default-sized window makes a multi-pane UI unreadable in a screenshot, which is the main
     * thing this harness produces — so maximise unless an explicit size was requested. Pinning a
     * size is the right call once captures are compared between machines, since the maximised size
     * depends on the display.
     */
    private boolean pinOptions(Minecraft minecraft) {
        var window = minecraft.getWindow();
        if (!windowResizeRequested) {
            windowResizeRequested = true;
            windowResizeDeadlineNanos = System.nanoTime() + WINDOW_RESIZE_TIMEOUT_NANOS;
            var mayTakeFocus = mayTakeFocus();
            if (config.headless()) {
                // Hidden since it was created, see BackgroundWindow. The frame is unaffected: the game renders
                // into the main render target and FrameCapture downloads that texture, never the swap chain.
                SDLVideo.SDL_SetWindowSize(window.handle(), config.windowWidth(), config.windowHeight());
            } else if (!config.maximizeWindow()) {
                SDLVideo.SDL_SetWindowSize(window.handle(), config.windowWidth(), config.windowHeight());
            } else if (mayTakeFocus) {
                SDLVideo.SDL_MaximizeWindow(window.handle());
            } else {
                // Maximizing is ShowWindow(SW_MAXIMIZE) on Win32, which *activates* the window - as
                // much a focus theft as raising it, and one that fires on the default path. Filling the
                // display's usable area gives the same big, readable frame; moving and sizing a window
                // both pass SWP_NOACTIVATE.
                BackgroundWindow.fillWorkArea(window.handle());
            }
            if (mayTakeFocus) {
                // Without focus the window receives no pointer events, so real-mode input goes nowhere.
                // Never reached headless - RunConfig refuses REAL input there, because a hidden window
                // has no focus to give.
                SDLVideo.SDL_RaiseWindow(window.handle());
            }
            return false;
        }
        // The resize is asynchronous: SDL delivers the pixel-size event from the event pump, so
        // nothing below may measure the window on the frame that asked for it.
        if (!windowSizeSettled(window) && System.nanoTime() < windowResizeDeadlineNanos) {
            return false;
        }

        var options = minecraft.options;
        options.guiScale().set(config.guiScale());
        // A run launched from a terminal does not hold focus; if the game pauses the harness stalls
        // forever waiting for a frame that never comes.
        options.pauseOnLostFocus = false;
        options.renderDistance().set(4);
        options.entityShadows().set(false);
        // 26.1 throttles to 30 fps a minute after the last real input and to 10 fps after ten; synthetic input is not
        // real input, so a long run slows to a crawl and every frame wait times out. A recording would be hit even
        // harder: the AFK clock reads Util.getMillis(), which a take advances by one video frame per frame.
        options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
        // Hides the hotbar, crosshair and chat backlog. Screens still render, so this only removes
        // things that would sit in frame behind whatever the scenario is actually looking at.
        // 26.2 moved the flag onto the hud itself, and only exposes a toggle.
        if (!minecraft.gui.hud.isHidden()) {
            minecraft.gui.hud.toggle();
        }
        if (config.headless()) {
            // The runner advances one step per rendered frame, so the frame rate is the clock the
            // whole run keeps. What a hidden window's swap interval does is a driver decision; take
            // it out of the loop rather than let it set the pace.
            options.enableVsync().set(false);
        }
        if (config.record() != null) {
            // A take steps video time per frame, so a frame cap only slows the recording down.
            boolean vsync = options.enableVsync().get();
            int frameLimit = options.framerateLimit().get();
            restoreFramePace = () -> {
                options.enableVsync().set(vsync);
                options.framerateLimit().set(frameLimit);
            };
            options.enableVsync().set(false);
            options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
        }
        minecraft.resizeGui();
        // resizeGui only recalculates the gui scale and relays out the screen. What actually follows
        // the window is GameRenderer#resize, and the game only calls it on a frame where
        // Window#isResized is still set — which a window resized programmatically from a post-render
        // hook can miss entirely, leaving every later frame rendered into a target still at the
        // launch size and letterboxed into a corner of the window. Minecraft#resizeDisplay used to
        // do this itself; now it has to be asked for.
        minecraft.gameRenderer.resize(window.getWidth(), window.getHeight());

        var mainTarget = minecraft.gameRenderer.mainRenderTarget();
        LDLib2.LOGGER.info("[uitest] window {}x{} (gui {}x{} @{}), render target {}x{}, focus {}, headless {}",
                window.getWidth(), window.getHeight(),
                window.getGuiScaledWidth(), window.getGuiScaledHeight(), window.getGuiScale(),
                mainTarget.width, mainTarget.height,
                mayTakeFocus(), config.headless());
        return true;
    }

    /** Whether the window has reached the size {@link #pinOptions} asked for. */
    private boolean windowSizeSettled(com.mojang.blaze3d.platform.Window window) {
        // Maximising and filling the work area both end at a size chosen by the window manager, so
        // there is nothing to compare against: settle on the first frame reporting a usable size.
        if (config.maximizeWindow()) {
            return window.getWidth() > 0 && window.getHeight() > 0;
        }
        return window.getScreenWidth() == config.windowWidth()
                && window.getScreenHeight() == config.windowHeight();
    }

    private boolean windowResizeRequested;
    private long windowResizeDeadlineNanos;

    /**
     * How long to wait for the window manager to honour the requested size. A tiling or fullscreen
     * window manager may simply refuse it, in which case the run continues at whatever size it got
     * rather than stalling.
     */
    private static final long WINDOW_RESIZE_TIMEOUT_NANOS = 3_000_000_000L;

    /**
     * The loaded version of a mod, for the report header.
     *
     * <p>Through {@link ModList} rather than the loader's own version record, which moved: this is
     * the same information and is stable API.
     */
    private static String modVersion(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }

    /**
     * Whether this run may take the operating system's focus and raise its window.
     *
     * <p>Real input is the one mode that has to own the window: it moves the real pointer, which has
     * to be over the game's window, in front, for the game to see it. Every other mode stays
     * out of the way of whoever is using the machine.
     */
    private boolean mayTakeFocus() {
        return config.inputMode() == InputMode.REAL;
    }

    /**
     * The part of staying out of the user's way that is not the input driver's to own. The driver
     * installs the virtual cursor and the raw-input gate; this is only the window system.
     */
    private void installBackgroundMode() {
        OsWindow.setActivateOnShow(mayTakeFocus());
    }

    private void uninstallBackgroundMode() {
        OsWindow.setActivateOnShow(true);
    }

    private void collectEnvironment(Minecraft minecraft) {
        var window = minecraft.getWindow();
        var environment = report.environment;
        environment.minecraft = modVersion("minecraft");
        environment.neoforge = modVersion("neoforge");
        environment.java = System.getProperty("java.version", "");
        environment.os = System.getProperty("os.name", "") + " " + System.getProperty("os.version", "");
        environment.guiScale = (int) window.getGuiScale();
        environment.windowWidth = window.getGuiScaledWidth();
        environment.windowHeight = window.getGuiScaledHeight();
        environment.framebufferWidth = window.getScreenWidth();
        environment.framebufferHeight = window.getScreenHeight();
        environment.inputMode = config.inputMode().name();
        environment.headless = config.headless();
        // Worth recording: a dev runtime loads the whole localImplementation set, and any of those
        // can change layout or the render pipeline under a capture.
        ModList.get().forEachModContainer((id, container) ->
                environment.mods.add(id + "@" + container.getModInfo().getVersion()));
        environment.mods.sort(String::compareTo);
    }

    private void collectScenarios() {
        if (mpSession != null) {
            for (var entry : mpSession.compileSelection()) {
                queue.add(new ScenarioEntry(entry.name(), entry.group(), entry.adapter(),
                        entry.options(), entry.scenarioClass()));
            }
            LDLib2.LOGGER.info("[mptest] role '{}' participates in {} scenario(s): {}",
                    mpSession.role(), queue.size(),
                    queue.stream().map(ScenarioEntry::name).toList());
            return;
        }
        if (unregistered != null) {
            var options = new ScenarioOptions();
            unregistered.configure(options);
            queue.add(new ScenarioEntry(config.selection(), "", unregistered, options, unregistered.getClass()));
            return;
        }
        var selected = new ArrayList<ScenarioEntry>();
        if (config.recordings()) {
            var registry = LDLib2ClientRegistries.UI_RECORDINGS;
            if (registry == null) {
                LDLib2.LOGGER.error("[uitest] the ldlib2:ui_recording registry is unavailable");
                return;
            }
            for (var holder : registry) {
                UIRecording recording;
                try {
                    recording = holder.value().get();
                } catch (Throwable t) {
                    LDLib2.LOGGER.error("[uitest] could not instantiate recording '{}'", holder.annotation().name(), t);
                    continue;
                }
                select(selected, holder.annotation(), recording::define, recording::configure, recording.getClass());
            }
        } else {
            var registry = LDLib2ClientRegistries.UI_SCENARIOS;
            if (registry == null) {
                LDLib2.LOGGER.error("[uitest] the ldlib2:ui_scenario registry is unavailable");
                return;
            }
            for (var holder : registry) {
                UIScenario scenario;
                try {
                    scenario = holder.value().get();
                } catch (Throwable t) {
                    LDLib2.LOGGER.error("[uitest] could not instantiate scenario '{}'", holder.annotation().name(), t);
                    continue;
                }
                select(selected, holder.annotation(), scenario, scenario::configure, scenario.getClass());
            }
        }
        // Registry iteration order is priority-based and stable, but sorting by name makes a run's
        // output diffable against another run regardless of what got registered in between. It is
        // also what lets parallel shards agree on the split below without talking to each other.
        selected.sort(java.util.Comparator.comparing(ScenarioEntry::name));
        queue.addAll(applyShard(selected));
        LDLib2.LOGGER.info("[uitest] selected {} scenario(s): {}", queue.size(),
                queue.stream().map(ScenarioEntry::name).toList());
    }

    private void select(List<ScenarioEntry> selected, com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient annotation,
                        UIScenario scenario, java.util.function.Consumer<ScenarioOptions> configure, Class<?> type) {
        var options = new ScenarioOptions();
        try {
            configure.accept(options);
        } catch (Throwable t) {
            LDLib2.LOGGER.error("[uitest] '{}' threw while configuring", annotation.name(), t);
            return;
        }
        if (!config.matches(annotation, type, options)) return;
        selected.add(new ScenarioEntry(annotation.name(), annotation.group(), scenario, options, type));
    }

    /**
     * Narrows a name-sorted selection to this process's slice of a parallel run, and records the
     * whole selection in the report so the merger can prove nothing was lost.
     *
     * <p>No coordination: every shard runs {@link ShardPlan} over the identical list and keeps its
     * own bucket. That is only sound while the lists really are identical, which is what
     * {@link RunReport.ShardInfo#known} exists to check after the fact.
     */
    private List<ScenarioEntry> applyShard(List<ScenarioEntry> selected) {
        if (!config.isSharded()) return selected;
        var names = selected.stream().map(ScenarioEntry::name).toList();

        var info = new RunReport.ShardInfo();
        info.index = config.shardIndex();
        info.count = config.shardCount();
        info.known = names;
        report.shard = info;

        var mine = new java.util.HashSet<>(ShardPlan.shardOf(names, ShardWeights.read(config.weightsFile()),
                config.shardCount(), config.shardIndex()));
        var slice = selected.stream().filter(entry -> mine.contains(entry.name())).toList();
        LDLib2.LOGGER.info("[uitest] shard {}/{} takes {} of {} scenario(s)",
                config.shardIndex(), config.shardCount(), slice.size(), selected.size());
        return slice;
    }


    private static void deleteRecursively(Path directory) {
        if (!java.nio.file.Files.isDirectory(directory)) return;
        try (var paths = java.nio.file.Files.walk(directory)) {
            for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            LDLib2.LOGGER.warn("[uitest] could not clear {}", directory, e);
        }
    }

    private static String sanitize(String name) {
        return name.replaceAll("[^A-Za-z0-9._-]+", "_");
    }
}
