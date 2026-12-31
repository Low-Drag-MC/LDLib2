package com.lowdragmc.lowdraglib2.uitest.live;

import net.neoforged.bus.api.Event;

import java.util.HashSet;
import java.util.Set;

/**
 * A live test client ({@code -PldTestLive}) has taken over changed files, and what was made from the old ones has to
 * go: compiled shaders, parsed graphs, cached effects. Fired on the render thread on the game event bus, after changed
 * classes were redefined and before resource packs are reloaded, with no test running.
 *
 * <p>Caches that follow a resource pack reload anyway need no listener. A listener is for the ones that do not, and for
 * a mod that can refresh its own files faster than the whole game reloads: {@link #handle} them, and if nothing else
 * changed, the packs are not reloaded at all.
 *
 * <p>Never fired in a client that was not started as a live one.
 */
public class LiveReloadEvent extends Event {

    private final Set<String> classes;
    private final Set<String> resources;
    private final Set<String> unhandled;
    private final boolean everything;

    LiveReloadEvent(Set<String> classes, Set<String> resources, boolean everything) {
        this.classes = Set.copyOf(classes);
        this.resources = Set.copyOf(resources);
        this.unhandled = new HashSet<>(resources);
        this.everything = everything;
    }

    /** Whether to drop all there is, whatever changed: somebody asked for a full reload. */
    public boolean isEverything() {
        return everything;
    }

    /** Names of the classes that were redefined, as {@link Class#getName()} gives them. */
    public Set<String> changedClasses() {
        return classes;
    }

    /** Paths of changed, new and deleted files within their mod, such as {@code assets/mymod/shaders/core/glow.fsh}. */
    public Set<String> changedResources() {
        return resources;
    }

    /**
     * Says that the listener has taken care of a changed resource. Reading it anew is enough: files of a mod that runs
     * from folders are read from there every time. Does nothing for a path that did not change.
     */
    public void handle(String path) {
        unhandled.remove(path);
    }

    boolean needsPackReload() {
        return everything || !unhandled.isEmpty();
    }
}
