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
import net.minecraft.client.server.IntegratedServer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.commons.io.FileUtils;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
public final class LiveSession implements LiveServer.Desk {

    /** A hidden client nobody waits for should not keep the graphics card busy. */
    private static final int IDLE_FPS = 10;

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
    /**
     * What was taken over and still has to be made known to the caches. Kept until that has worked: a listener that
     * throws or a pack that does not load must not leave the next run with what was made from the old files.
     */
    private final Set<String> owedClasses = new LinkedHashSet<>();
    private final Set<String> owedResources = new LinkedHashSet<>();
    private final Set<String> owedScenarios = new LinkedHashSet<>();
    private boolean owedEverything;
    /** The world that was loaded when a data pack changed. Those are read when a world opens, so it has the old one. */
    private WeakReference<IntegratedServer> outdatedWorld = new WeakReference<>(null);
    @Nullable
    private CompletableFuture<Void> packReload;
    private Runnable afterPackReload;

    private LiveSession(int port) throws IOException {
        Files.createDirectories(directory);
        clearOldResults();
        reloader = new ClassReloader(directory);
        server = new LiveServer(this, port);
        // whoever waits for the file must not find it empty
        var unfinished = directory.resolve("port.new");
        Files.writeString(unfinished, String.valueOf(server.port()));
        Files.move(unfinished, directory.resolve("port"), StandardCopyOption.REPLACE_EXISTING);
        Runtime.getRuntime().addShutdownHook(new Thread(this::deletePort, "ldlib2-uitest-live-port"));
        LDLib2.LOGGER.info("[uitest] live client on http://localhost:{} takes over {}; watching {}",
                server.port(), reloader.capability(), reloader.watched());
    }

    /** Jobs are counted from 1 in every client, so those of the last one would mix with this one's. */
    private void clearOldResults() throws IOException {
        FileUtils.deleteQuietly(directory.resolve("jobs").toFile());
        try (var files = Files.newDirectoryStream(directory, "agent-*.jar")) {
            files.forEach(jar -> FileUtils.deleteQuietly(jar.toFile()));
        }
    }

    private void deletePort() {
        var file = directory.resolve("port");
        try {
            // a client started since may have written its own
            if (Files.readString(file).equals(String.valueOf(server.port()))) Files.delete(file);
        } catch (IOException ignored) {
            // gone already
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

    @Override
    public synchronized LiveJob submit(LiveRequest request) {
        if (quitting) throw new IllegalStateException("the client is shutting down");
        var job = new LiveJob(++lastId, request);
        jobs.put(job.id, job);
        jobs.remove(job.id - 50);
        waiting.add(job);
        return job;
    }

    @Override
    @Nullable
    public LiveJob job(String id) {
        return id.matches("\\d{1,9}") ? jobs.get(Integer.parseInt(id)) : null;
    }

    @Override
    public JsonObject status() {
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
        // one started by hand with /ldlib2_autotest is not to have its code changed under it
        if (current != null || UITestRunner.isRunning()) return;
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
        switch (job.request.kind()) {
            case "screenshot" -> screenshot(job);
            case "quit" -> quit(job);
            case "reload" -> update(job, () -> finish(job, LiveJob.DONE, message -> {
            }));
            default -> update(job, () -> run(job));
        }
    }

    private void finish(LiveJob job, String state, Consumer<JsonObject> details) {
        current = null;
        previous = job;
        job.finish(state, message -> {
            details.accept(message);
            if (!state.equals(LiveJob.RESTART_NEEDED)) addStale(message);
        });
        LDLib2.LOGGER.info("[uitest] live job {} ({}): {}", job.id, job.request.kind(), state);
    }

    private void fail(LiveJob job, Throwable t) {
        LDLib2.LOGGER.error("[uitest] live job {} ({}) could not be carried out", job.id, job.request.kind(), t);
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
    private void update(LiveJob job, Runnable then) throws IOException {
        long started = System.nanoTime();
        boolean force = job.request.flag("force", false);
        var result = reloader.update(force);
        stale = result.restart();
        if (!result.restart().isEmpty() && !force) {
            finish(job, LiveJob.RESTART_NEEDED, message -> message.add("reasons", reasons(result.restart())));
            return;
        }
        owedClasses.addAll(result.classes());
        owedResources.addAll(result.resources());
        owedScenarios.addAll(result.newScenarios());
        result.oldScenarios().forEach(LiveSession::unregisterScenario);
        owedEverything |= job.request.flag("all", false);
        if (owedEverything || owedResources.stream().anyMatch(path -> path.startsWith("data/"))) {
            outdatedWorld = new WeakReference<>(Minecraft.getInstance().getSingleplayerServer());
        }
        if (owedClasses.isEmpty() && owedResources.isEmpty() && owedScenarios.isEmpty() && result.oldScenarios().isEmpty() && !owedEverything) {
            then.run();
            return;
        }
        owedScenarios.forEach(LiveSession::registerScenario);
        var event = NeoForge.EVENT_BUS.post(new LiveReloadEvent(owedClasses, owedResources, owedEverything));
        Runnable done = () -> {
            job.say("reloaded", message -> {
                message.add("classes", LiveServer.array(owedClasses));
                message.add("resources", LiveServer.array(owedResources));
                if (!owedScenarios.isEmpty()) message.add("registered", LiveServer.array(owedScenarios));
                if (!result.oldScenarios().isEmpty()) message.add("unregistered", LiveServer.array(result.oldScenarios()));
                message.addProperty("packs", event.needsPackReload());
                if (!result.notes().isEmpty()) message.add("notes", LiveServer.array(result.notes()));
                message.addProperty("millis", (System.nanoTime() - started) / 1_000_000);
            });
            owedClasses.clear();
            owedResources.clear();
            owedScenarios.clear();
            owedEverything = false;
            then.run();
        };
        if (event.needsPackReload()) {
            afterPackReload = done;
            packReload = Minecraft.getInstance().reloadResourcePacks();
        } else {
            done.run();
        }
    }

    private void continueAfterPackReload() {
        // the overlay is gone by now, so a reload that is not done has failed
        boolean done = packReload.isDone() && !packReload.isCompletedExceptionally();
        var next = afterPackReload;
        packReload = null;
        afterPackReload = null;
        var job = current;
        try {
            if (!done) throw new IllegalStateException("the resource packs failed to reload, see the log");
            next.run();
        } catch (Throwable t) {
            if (job != null) fail(job, t);
        }
    }

    private static void registerScenario(String className) {
        try {
            var type = Class.forName(className, false, LDLib2.class.getClassLoader());
            var annotation = type.getAnnotation(LDLRegisterClient.class);
            if (UIRecording.REGISTRY.equals(annotation.registry())) {
                register(LDLib2Registries.UI_RECORDINGS, annotation, type.asSubclass(UIRecording.class));
            } else {
                register(LDLib2Registries.UI_SCENARIOS, annotation, type.asSubclass(UIScenario.class));
            }
        } catch (ClassNotFoundException | ClassCastException e) {
            throw new IllegalStateException("could not register " + className, e);
        }
    }

    private static void unregisterScenario(String className) {
        for (var registry : List.of(LDLib2Registries.UI_SCENARIOS, LDLib2Registries.UI_RECORDINGS)) {
            registry.registry().values().removeIf(holder -> holder.clazz().getName().equals(className));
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

    private void run(LiveJob job) {
        var request = job.request;
        var recordings = request.text("recordings");
        var selection = request.shots() != null ? "shots" : recordings.isEmpty() ? request.text("scenarios") : recordings;
        var world = Minecraft.getInstance().getSingleplayerServer();
        boolean freshWorld = !request.text("world").equals("keep") || world != null && outdatedWorld.refersTo(world);
        var out = directory.resolve("jobs").resolve(String.valueOf(job.id));
        var config = RunConfig.live(selection, request.text("exclude"), !recordings.isEmpty(), out);
        UITestRunner.startLive(config, "live" + ProcessHandle.current().pid() + "_" + job.id,
                freshWorld, request.shots(), new RunListener() {
                    @Override
                    public void scenarioStarted(String name) {
                        job.say("running", message -> message.addProperty("scenario", name));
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
        var name = job.request.text("name").replaceAll("[^A-Za-z0-9._-]+", "_");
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
            job.finish(LiveJob.ERROR, message -> message.addProperty("error",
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
