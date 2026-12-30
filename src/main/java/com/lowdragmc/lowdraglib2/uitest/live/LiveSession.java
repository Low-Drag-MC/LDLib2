package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.LDLib2Registries;
import com.lowdragmc.lowdraglib2.registry.AutoRegistry;
import com.lowdragmc.lowdraglib2.registry.ILDLRegisterClient;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import com.lowdragmc.lowdraglib2.uitest.RunConfig;
import com.lowdragmc.lowdraglib2.uitest.RunListener;
import com.lowdragmc.lowdraglib2.uitest.UIRecording;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.UITestRunner;
import com.lowdragmc.lowdraglib2.uitest.capture.FrameCapture;
import com.lowdragmc.lowdraglib2.uitest.report.RunReport;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * One long-lived client that runs scenarios on request ({@code -PldTestLive}), so that a change is seen in seconds
 * instead of after a restart. Requests come in through a {@link LiveServer} and are carried out one after the other
 * on the render thread.
 *
 * <p>Before anything runs, the client takes over what changed on disk since the last time: classes by redefining them,
 * resources by reloading them. If a change needs a restart the request ends with {@code restart_needed} and the
 * reasons, and nothing runs. That is the promise of the whole thing: a result is never one of code that is not there
 * any more.
 */
@OnlyIn(Dist.CLIENT)
public final class LiveSession {

    /** A hidden client nobody waits for should not keep the graphics card busy. */
    private static final int IDLE_FPS = 10;

    private static final Map<String, Set<String>> PARAMETERS = Map.of(
            "run", Set.of("scenarios", "recordings", "exclude", "world", "force", "wait"),
            "shots", Set.of("commands", "at", "cameras", "player", "world", "force", "wait"),
            "reload", Set.of("all", "force", "wait"),
            "screenshot", Set.of("name", "wait"),
            "quit", Set.of("wait"));

    @Nullable
    private static LiveSession active;

    private final Path directory = RunConfig.launchOutDir();
    private final int watchdogSeconds = Integer.getInteger(RunConfig.PROP_WATCHDOG_SEC, 90);
    private final LiveServer server;
    private final ClassReloader reloader;
    private final LinkedBlockingQueue<LiveJob> waiting = new LinkedBlockingQueue<>();
    private final Map<Integer, LiveJob> jobs = new ConcurrentHashMap<>();
    private int lastId;

    private volatile boolean ready;
    private volatile boolean quitting;
    private volatile long lastFrameNanos = System.nanoTime();
    @Nullable
    private volatile LiveJob current;
    @Nullable
    private volatile LiveJob previous;
    /** What is different on disk and stays so until a restart, by class or file, as of the last request that looked. */
    private volatile Map<String, List<String>> stale = Map.of();
    @Nullable
    private CompletableFuture<Void> packReload;
    private Runnable afterPackReload;

    private LiveSession(int port) throws IOException {
        reloader = new ClassReloader(directory);
        server = new LiveServer(this, port);
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("port"), String.valueOf(server.port()));
        Runtime.getRuntime().addShutdownHook(new Thread(this::deletePort, "ldlib2-uitest-live-port"));
        LDLib2.LOGGER.info("[uitest] live client on http://localhost:{} takes over {}; watching {}",
                server.port(), reloader.capability(), reloader.watched());
    }

    private void deletePort() {
        try {
            Files.deleteIfExists(directory.resolve("port"));
        } catch (IOException ignored) {
            // the next live client writes its own
        }
    }

    /** Called once, from the first rendered frame. */
    public static void startIfRequested() {
        var port = System.getProperty(RunConfig.PROP_LIVE, "").trim();
        if (port.isEmpty() || active != null) return;
        try {
            active = new LiveSession(Integer.parseInt(port));
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("could not start the live test client on port '" + port + "'", e);
        }
    }

    /** The session of this client, or {@code null} when it is not a live one. */
    @Nullable
    public static LiveSession active() {
        return active;
    }

    // region answering threads

    /** @throws IllegalArgumentException when the request makes no sense, before anything is queued */
    synchronized LiveJob submit(String kind, JsonObject request) {
        if (quitting) throw new IllegalStateException("the client is shutting down");
        for (var name : request.keySet()) {
            // a misspelt "force" must not go unnoticed
            if (!PARAMETERS.get(kind).contains(name)) {
                throw new IllegalArgumentException("/" + kind + " does not know '" + name + "', only " + new TreeSet<>(PARAMETERS.get(kind)));
            }
        }
        List.of("force", "all", "wait").forEach(name -> flag(request, name, false));
        if (kind.equals("run") && text(request, "scenarios").isEmpty() && text(request, "recordings").isEmpty()) {
            throw new IllegalArgumentException("say what to run: scenarios=<selection> or recordings=<selection>, as in -PldTest and -PldRecord");
        }
        if (kind.equals("run") && !text(request, "scenarios").isEmpty() && !text(request, "recordings").isEmpty()) {
            throw new IllegalArgumentException("a run is of scenarios or of recordings, not of both");
        }
        var world = text(request, "world");
        if (!world.isEmpty() && !world.equals("fresh") && !world.equals("keep")) {
            throw new IllegalArgumentException("world is fresh or keep, not " + world);
        }
        if (kind.equals("shots")) Shots.of(request);
        var job = new LiveJob(++lastId, kind, request);
        jobs.put(job.id, job);
        jobs.remove(job.id - 50);
        waiting.add(job);
        return job;
    }

    @Nullable
    LiveJob job(String id) {
        return id.matches("\\d{1,9}") ? jobs.get(Integer.parseInt(id)) : null;
    }

    JsonObject status() {
        var status = new JsonObject();
        var running = current;
        status.addProperty("state", quitting ? "quitting" : !ready ? "starting" : running != null ? "busy" : "idle");
        if (running != null) status.add("current", running.last());
        status.addProperty("waiting", waiting.size());
        var last = previous;
        if (last != null) status.add("last", last.last());
        status.addProperty("pid", ProcessHandle.current().pid());
        status.addProperty("millisSinceFrame", (System.nanoTime() - lastFrameNanos) / 1_000_000);
        status.addProperty("takesOver", reloader.capability());
        status.add("watching", LiveServer.array(reloader.watched().stream().map(Path::toString).toList()));
        addStale(status);
        return status;
    }

    static boolean flag(JsonObject request, String name, boolean otherwise) {
        if (!request.has(name)) return otherwise;
        return switch (request.get(name).getAsString()) {
            case "true", "1" -> true;
            case "false", "0" -> false;
            default -> throw new IllegalArgumentException(name + " is true or false, not " + request.get(name));
        };
    }

    private static String text(JsonObject request, String name) {
        return request.has(name) ? request.get(name).getAsString().trim() : "";
    }

    // endregion

    // region render thread

    /** Called once per rendered frame, before the runner. */
    public void onFrame() {
        lastFrameNanos = System.nanoTime();
        var minecraft = Minecraft.getInstance();
        if (minecraft.getOverlay() != null || quitting) return;
        if (!ready) {
            if (!UITestRunner.isGameReady(minecraft)) return;
            ready = true;
            LDLib2.LOGGER.info("[uitest] live client ready");
        }
        if (packReload != null) {
            continueAfterPackReload();
            return;
        }
        if (current != null) return;
        var next = waiting.poll();
        if (next == null) {
            if (HarnessClient.isHidden()) minecraft.getWindow().setFramerateLimit(IDLE_FPS);
            return;
        }
        minecraft.getWindow().setFramerateLimit(minecraft.options.framerateLimit().get());
        current = next;
        try {
            begin(next);
        } catch (Throwable t) {
            fail(next, t);
        }
    }

    private void begin(LiveJob job) throws IOException {
        switch (job.kind) {
            case "screenshot" -> screenshot(job);
            case "quit" -> quit(job);
            case "reload" -> update(job, flag(job.request, "all", false), () -> finish(job, LiveJob.DONE, message -> {
            }));
            case "run" -> update(job, false, () -> run(job, null));
            case "shots" -> update(job, false, () -> run(job, Shots.of(job.request)));
            default -> throw new IllegalArgumentException("unknown request " + job.kind);
        }
    }

    private void finish(LiveJob job, String state, Consumer<JsonObject> details) {
        current = null;
        previous = job;
        job.finish(state, (message, self) -> {
            details.accept(message);
            if (!state.equals(LiveJob.RESTART_NEEDED)) addStale(message);
        });
        LDLib2.LOGGER.info("[uitest] live job {} ({}): {}", job.id, job.kind, state);
    }

    private void fail(LiveJob job, Throwable t) {
        LDLib2.LOGGER.error("[uitest] live job {} ({}) could not be carried out", job.id, job.kind, t);
        finish(job, LiveJob.ERROR, message -> message.addProperty("error", String.valueOf(t)));
    }

    private void addStale(JsonObject message) {
        if (!stale.isEmpty()) message.add("stale", reasons(stale));
    }

    private static JsonObject reasons(Map<String, List<String>> reasons) {
        var object = new JsonObject();
        reasons.forEach((name, why) -> object.add(name, LiveServer.array(why)));
        return object;
    }

    /** Takes over what changed on disk, then goes on with {@code then} - or ends the job if only a restart would. */
    private void update(LiveJob job, boolean everything, Runnable then) throws IOException {
        long started = System.nanoTime();
        boolean force = flag(job.request, "force", false);
        var result = reloader.update(force);
        stale = result.restart();
        if (!result.restart().isEmpty() && !force) {
            finish(job, LiveJob.RESTART_NEEDED, message -> message.add("reasons", reasons(result.restart())));
            return;
        }
        registerScenarios(result.newScenarios());
        if (result.classes().isEmpty() && result.resources().isEmpty() && result.newScenarios().isEmpty() && !everything) {
            then.run();
            return;
        }
        var event = NeoForge.EVENT_BUS.post(new LiveReloadEvent(new LinkedHashSet<>(result.classes()), new LinkedHashSet<>(result.resources()), everything));
        boolean reloadPacks = event.needsPackReload();
        Runnable report = () -> job.say("reloaded", (message, self) -> {
            message.add("classes", LiveServer.array(result.classes()));
            message.add("resources", LiveServer.array(result.resources()));
            if (!result.newScenarios().isEmpty()) message.add("registered", LiveServer.array(result.newScenarios()));
            message.addProperty("packs", reloadPacks);
            if (!result.notes().isEmpty()) message.add("notes", LiveServer.array(result.notes()));
            message.addProperty("millis", (System.nanoTime() - started) / 1_000_000);
        });
        // data packs are read when a world opens
        if (result.resources().stream().anyMatch(path -> path.startsWith("data/"))) job.request.addProperty("world", "fresh");
        if (!reloadPacks) {
            report.run();
            then.run();
            return;
        }
        afterPackReload = () -> {
            report.run();
            then.run();
        };
        packReload = Minecraft.getInstance().reloadResourcePacks();
    }

    private void continueAfterPackReload() {
        // the overlay is gone by now, so a reload that is not done has failed
        boolean done = packReload.isDone() && !packReload.isCompletedExceptionally();
        packReload = null;
        var job = current;
        try {
            if (!done) throw new IllegalStateException("the resource packs failed to reload, see the log");
            afterPackReload.run();
        } catch (Throwable t) {
            if (job != null) fail(job, t);
        }
    }

    private void registerScenarios(List<String> classNames) {
        for (var name : classNames) {
            try {
                var type = Class.forName(name, false, LDLib2.class.getClassLoader());
                var annotation = type.getAnnotation(LDLRegisterClient.class);
                if (UIRecording.REGISTRY.equals(annotation.registry())) {
                    register(LDLib2Registries.UI_RECORDINGS, annotation, type.asSubclass(UIRecording.class));
                } else {
                    register(LDLib2Registries.UI_SCENARIOS, annotation, type.asSubclass(UIScenario.class));
                }
            } catch (ClassNotFoundException | ClassCastException e) {
                throw new IllegalStateException("could not register " + name, e);
            }
        }
    }

    private static <T extends ILDLRegisterClient> void register(
            AutoRegistry.LDLibRegisterClient<T, Supplier<T>> registry, LDLRegisterClient annotation, Class<? extends T> type) {
        boolean frozen = registry.isFrozen();
        if (frozen) registry.unfreeze();
        // under its old name too, if the annotation gave it another one
        registry.registry().values().removeIf(holder -> holder.clazz() == type);
        registry.registerOrOverride(annotation.name(), AutoRegistry.Holder.of(annotation, type, AutoRegistry.noArgsCreator(annotation, type)));
        if (frozen) registry.freeze();
    }

    private void run(LiveJob job, @Nullable Shots shots) {
        var recordings = text(job.request, "recordings");
        var selection = shots != null ? "shots" : recordings.isEmpty() ? text(job.request, "scenarios") : recordings;
        var out = directory.resolve("jobs").resolve(String.valueOf(job.id));
        var config = RunConfig.live(selection, text(job.request, "exclude"), !recordings.isEmpty(), out);
        UITestRunner.startLive(config, "live" + ProcessHandle.current().pid() + "_" + job.id,
                !text(job.request, "world").equals("keep"), shots, new RunListener() {
                    @Override
                    public void scenarioStarted(String name) {
                        job.say("running", (message, self) -> message.addProperty("scenario", name));
                    }

                    @Override
                    public void runFinished(RunReport report) {
                        finish(job, report.status.equals(RunReport.Status.PASS) ? LiveJob.PASSED : LiveJob.FAILED, message -> {
                            summarise(report, out, message);
                            addChangedDuringRun(message);
                        });
                    }
                });
    }

    /** A class loads when it is first used, so files that changed during a run may be in its result or may not. */
    private void addChangedDuringRun(JsonObject message) {
        List<String> changed;
        try {
            changed = reloader.changed();
        } catch (IOException e) {
            changed = List.of("unknown, the files could not be read: " + e);
        }
        changed = changed.stream().filter(name -> !stale.containsKey(name)).toList();
        if (!changed.isEmpty()) message.add("changedDuringRun", LiveServer.array(changed));
    }

    private static void summarise(RunReport report, Path out, JsonObject message) {
        message.addProperty("status", report.status);
        message.addProperty("scenarios", report.totals.passed + "/" + report.totals.scenarios);
        message.addProperty("checks", (report.totals.checks - report.totals.checksFailed) + "/" + report.totals.checks);
        var failures = new JsonArray();
        var captures = new JsonArray();
        for (var scenario : report.scenarios) {
            boolean named = false;
            for (var step : scenario.steps) {
                step.captures.forEach(capture -> captures.add(out.resolve(capture.path).toString()));
                if (step.error != null) {
                    failures.add(scenario.name + " / " + step.name + ": " + step.error.message);
                    named = true;
                }
                for (var check : step.checks) {
                    if (check.passed) continue;
                    failures.add(scenario.name + " / " + check.desc
                            + (check.expected == null ? "" : ": expected " + check.expected + ", was " + check.actual));
                    named = true;
                }
            }
            if (!named && scenario.error != null) failures.add(scenario.name + ": " + scenario.error.message);
        }
        if (!failures.isEmpty()) message.add("failures", failures);
        if (!captures.isEmpty()) message.add("captures", captures);
        message.addProperty("report", out.resolve("report.json").toString());
    }

    private void screenshot(LiveJob job) throws IOException {
        var name = text(job.request, "name").replaceAll("[^A-Za-z0-9._-]+", "_");
        var file = directory.resolve("screenshots").resolve((name.isEmpty() ? "job" + job.id : name) + ".png");
        try (var frame = FrameCapture.grab()) {
            FrameCapture.write(frame, file);
        }
        finish(job, LiveJob.DONE, message -> message.addProperty("file", file.toString()));
    }

    private void quit(LiveJob job) {
        finish(job, LiveJob.DONE, message -> {
        });
        quitting = true;
        Minecraft.getInstance().stop();
    }

    // endregion

    // region watchdog

    public int watchdogSeconds() {
        return watchdogSeconds;
    }

    public long lastFrameNanos() {
        return lastFrameNanos;
    }

    public boolean isQuitting() {
        return quitting;
    }

    /** Answers the caller before the watchdog ends the process. */
    public void reportHang(int seconds) {
        deletePort();
        var job = current;
        if (job != null) {
            job.finish(LiveJob.ERROR, (message, self) -> message.addProperty("error",
                    "the client rendered no frame for " + seconds + " s and is being ended; the log has a thread dump"));
        }
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // endregion
}
