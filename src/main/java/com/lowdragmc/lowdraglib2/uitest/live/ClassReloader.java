package com.lowdragmc.lowdraglib2.uitest.live;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.tools.attach.VirtualMachine;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.targets.CommonLaunchHandler;

import java.io.IOException;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Collectors;

/**
 * Brings the running client up to date with the class and resource files on disk.
 *
 * <p>A class is redefined with what the game's own class loader makes of the new file - mixins, access changes and
 * all - so it is the class a restart would have loaded. Changes are taken over together or not at all: a client
 * running half of an edit would answer for code nobody wrote. What cannot be taken over is named by every
 * {@link #update} until the client restarts or the file is as it was, also when the caller goes on without it.
 */
final class ClassReloader {

    /**
     * @param classes      loaded classes that now run their new version, by name
     * @param resources    resource files that changed, by path within the mod
     * @param restart      what only a restart takes over, with the reasons by class or file; when not empty and not
     *                     forced, nothing was taken over
     * @param newScenarios scenario and recording classes to register
     * @param oldScenarios those that are none any more
     */
    record Result(List<String> classes, List<String> resources, Map<String, List<String>> restart, List<String> notes,
                  List<String> newScenarios, List<String> oldScenarios) {
    }

    private final ModFiles files;
    private final ClassLoader gameLoader = LDLib2.class.getClassLoader();
    private final Instrumentation instrumentation;
    private final Method transformedBytes;
    /** Why classes cannot be redefined at all, or {@code null}. */
    private final String unavailable;
    private final boolean enhanced;
    /** Classes redefined although they need a restart. When such a file is put back, no change is left to find, but the code has to go back too. */
    private final Set<String> forced = new HashSet<>();
    /** Scenarios whose class file is gone. */
    private final Set<String> deletedScenarios = new HashSet<>();

    ClassReloader(Path workDirectory) throws IOException {
        files = new ModFiles(modFolders());
        Instrumentation agent = null;
        Method transform = null;
        String problem = null;
        try {
            agent = attachAgent(workDirectory);
            transform = findTransform(agent);
        } catch (Throwable t) {
            LDLib2.LOGGER.warn("[uitest] this client cannot take over changed classes", t);
            problem = t.toString();
        }
        instrumentation = agent;
        transformedBytes = transform;
        unavailable = problem;
        enhanced = hasEnhancedRedefinition();
    }

    List<Path> watched() {
        return files.roots();
    }

    /** What changes to a class this JVM takes over, for a person to read. */
    String capability() {
        if (unavailable != null) return "none (" + unavailable + ")";
        return enhanced ? "code, methods and fields" : "code inside methods only (a JetBrains Runtime takes over new methods and fields too)";
    }

    /**
     * Compares the files with what runs and takes the difference over. Render thread, between runs.
     *
     * @param force take over what can be, even if {@link Result#restart} is not empty
     */
    Result update(boolean force) throws IOException {
        var changes = files.scan();
        var restart = new LinkedHashMap<String, List<String>>();
        var notes = new ArrayList<String>();
        var newScenarios = new ArrayList<String>();
        var oldScenarios = new ArrayList<String>();
        var redefine = new LinkedHashMap<String, Class<?>>();
        var impossible = new LinkedHashSet<String>();

        var changed = changes.classes().stream().map(change -> className(change.path())).collect(Collectors.toSet());
        var gone = changes.gone().stream().map(change -> className(change.path())).collect(Collectors.toSet());
        var putBack = forced.stream().filter(name -> !changed.contains(name) && !gone.contains(name)).toList();
        var asked = new HashSet<>(changed);
        asked.addAll(putBack);
        var loaded = loadedClasses(asked);

        for (var change : changes.classes()) {
            var name = className(change.path());
            if (name.endsWith("-info")) continue;
            var type = loaded.get(name);
            ClassChange difference;
            var reasons = new ArrayList<String>();
            if (type == null) {
                difference = ClassChange.ofUnloaded(change.before(), change.now());
                if (change.isNew() && !isKnownPackage(name)) {
                    reasons.add("it is in a new package, and the game learns the packages of a mod at launch");
                }
            } else {
                difference = ClassChange.ofLoaded(change.isNew() ? change.now() : change.before(), change.now());
                if (unavailable != null) {
                    reasons.add("this client cannot redefine classes: " + unavailable);
                    impossible.add(name);
                } else if (type.getClassLoader() != gameLoader) {
                    reasons.add("it was loaded before the game, by " + type.getClassLoader());
                    impossible.add(name);
                } else if (!enhanced && !difference.members().isEmpty()) {
                    reasons.add("this JVM cannot take over: " + String.join(", ", difference.members()));
                    impossible.add(name);
                }
            }
            reasons.addAll(difference.launchOnly());
            if (!reasons.isEmpty()) restart.put(name, reasons);
            difference.notes().forEach(note -> notes.add(name + ": " + note));
            if (type != null && !impossible.contains(name)) redefine.put(name, type);
            if (ClassChange.isScenario(change.now())) {
                if (reasons.isEmpty() || redefine.containsKey(name)) newScenarios.add(name);
            } else if (!change.isNew() && ClassChange.isScenario(change.before())) {
                oldScenarios.add(name);
            }
        }
        putBack.forEach(name -> redefine.put(name, loaded.get(name)));
        for (var change : changes.gone()) {
            var name = className(change.path());
            if (!ClassChange.isScenario(change.before())) {
                var reasons = ClassChange.ofDeleted(change.before()).launchOnly();
                if (!reasons.isEmpty()) restart.put(name, reasons);
            } else if (!deletedScenarios.contains(name)) {
                oldScenarios.add(name);
            }
        }
        for (var name : deletedScenarios) {
            if (!gone.contains(name) && !changed.contains(name)) newScenarios.add(name);
        }
        for (var path : changes.resources()) {
            if (path.startsWith("META-INF/") || path.endsWith(".mixins.json")) {
                restart.put(path, List.of("the game reads it only at launch"));
            }
        }
        var resources = changes.resources().stream().filter(path -> !restart.containsKey(path)).toList();
        var result = new Result(List.copyOf(redefine.keySet()), resources, restart, notes, newScenarios, oldScenarios);
        if (!restart.isEmpty() && !force) return result;

        if (!redefine.isEmpty()) {
            try {
                var definitions = new ArrayList<ClassDefinition>();
                for (var entry : redefine.entrySet()) {
                    definitions.add(new ClassDefinition(entry.getValue(), (byte[]) transformedBytes.invoke(gameLoader, entry.getKey(), "classloading")));
                }
                instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
                forced.removeAll(redefine.keySet());
                redefine.keySet().stream().filter(restart::containsKey).forEach(forced::add);
            } catch (Throwable t) {
                // the JVM redefines all of them or none, so the client is still entirely the old one
                LDLib2.LOGGER.error("[uitest] could not redefine {}", redefine.keySet(), t);
                var cause = t.getCause() == null ? t : t.getCause();
                for (var name : redefine.keySet()) {
                    restart.computeIfAbsent(name, key -> new ArrayList<>()).add("the JVM refused the changed classes: " + cause);
                }
                result = new Result(List.of(), resources, restart, notes, newScenarios, oldScenarios);
                if (!force) return result;
            }
        }
        for (var change : changes.classes()) {
            if (!restart.containsKey(className(change.path()))) files.accept(change.path());
        }
        resources.forEach(files::accept);
        deletedScenarios.clear();
        changes.gone().stream().filter(change -> ClassChange.isScenario(change.before())).forEach(change -> deletedScenarios.add(className(change.path())));
        return result;
    }

    /** What is different on disk by now, classes by name and other files by path. Takes nothing over. */
    List<String> changed() throws IOException {
        var changes = files.scan();
        var changed = new ArrayList<String>();
        changes.classes().forEach(change -> changed.add(className(change.path())));
        changed.addAll(changes.resources());
        return changed;
    }

    private Map<String, Class<?>> loadedClasses(Set<String> names) {
        var loaded = new HashMap<String, Class<?>>();
        if (names.isEmpty()) return loaded;
        if (instrumentation == null) {
            // cannot tell: treat them all as loaded, which ends in "restart" rather than in an old class
            names.forEach(name -> loaded.put(name, Object.class));
            return loaded;
        }
        for (var type : instrumentation.getAllLoadedClasses()) {
            if (!names.contains(type.getName())) continue;
            if (type.getClassLoader() == gameLoader) {
                loaded.put(type.getName(), type);
            } else {
                loaded.putIfAbsent(type.getName(), type);
            }
        }
        return loaded;
    }

    private static boolean isKnownPackage(String className) {
        var layer = LDLib2.class.getModule().getLayer();
        int dot = className.lastIndexOf('.');
        return layer == null || dot < 0 || layer.modules().stream().anyMatch(module -> module.getPackages().contains(className.substring(0, dot)));
    }

    private static String className(String path) {
        return path.substring(0, path.length() - ".class".length()).replace('/', '.');
    }

    /** The folders mods are loaded from; a mod in a jar cannot change while it runs. */
    private static Set<Path> modFolders() {
        var folders = new LinkedHashSet<Path>();
        CommonLaunchHandler.getGroupedModFolders().values().forEach(folders::addAll);
        for (var info : ModList.get().getModFiles()) {
            var path = info.getFile().getFilePath();
            if (Files.isDirectory(path)) folders.add(path);
        }
        return folders;
    }

    private static boolean hasEnhancedRedefinition() {
        try {
            return Boolean.parseBoolean(ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class)
                    .getVMOption("AllowEnhancedClassRedefinition").getValue());
        } catch (IllegalArgumentException unknownOption) {
            return false;
        }
    }

    /** Needs {@code -Djdk.attach.allowAttachSelf=true} on the command line. */
    private static Instrumentation attachAgent(Path workDirectory) throws Exception {
        var name = LiveAgent.class.getName();
        var jar = Files.createDirectories(workDirectory).resolve("agent-" + ProcessHandle.current().pid() + ".jar").toAbsolutePath();
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Agent-Class", name);
        manifest.getMainAttributes().putValue("Can-Redefine-Classes", "true");
        try (var out = new JarOutputStream(Files.newOutputStream(jar), manifest);
             var code = LiveAgent.class.getResourceAsStream("LiveAgent.class")) {
            if (code == null) throw new IOException("the agent class is missing");
            out.putNextEntry(new JarEntry(name.replace('.', '/') + ".class"));
            code.transferTo(out);
        }
        var self = VirtualMachine.attach(String.valueOf(ProcessHandle.current().pid()));
        try {
            self.loadAgent(jar.toString());
        } finally {
            self.detach();
        }
        var agent = Class.forName(name, true, ClassLoader.getSystemClassLoader());
        var instrumentation = (Instrumentation) agent.getField("instrumentation").get(null);
        if (instrumentation == null || !instrumentation.isRedefineClassesSupported()) {
            throw new IllegalStateException("the JVM does not let an agent redefine classes");
        }
        return instrumentation;
    }

    /** The game class loader's own way from a class file to the class it defines; not public, so it is opened first. */
    private Method findTransform(Instrumentation instrumentation) throws NoSuchMethodException {
        for (Class<?> type = gameLoader.getClass(); type != null; type = type.getSuperclass()) {
            try {
                var method = type.getDeclaredMethod("getMaybeTransformedClassBytes", String.class, String.class);
                instrumentation.redefineModule(type.getModule(), Set.of(), Map.of(),
                        Map.of(type.getPackageName(), Set.of(ClassReloader.class.getModule())), Set.of(), Map.of());
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException inSuperclass) {
                // keep looking
            }
        }
        throw new NoSuchMethodException("no getMaybeTransformedClassBytes in " + gameLoader.getClass());
    }
}
