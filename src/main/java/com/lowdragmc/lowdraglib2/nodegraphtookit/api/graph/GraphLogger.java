package com.lowdragmc.lowdraglib2.nodegraphtookit.api.graph;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Collects graph diagnostics produced by {@link Graph#onGraphChanged(GraphLogger)}.
 */
public class GraphLogger {
    private final List<Entry> entries = new ArrayList<>();

    public GraphLogger error(Component message) {
        return error(message, null);
    }

    public GraphLogger error(Component message, @Nullable Object context) {
        return log(Level.ERROR, message, context);
    }

    public GraphLogger warning(Component message) {
        return warning(message, null);
    }

    public GraphLogger warning(Component message, @Nullable Object context) {
        return log(Level.WARNING, message, context);
    }

    public GraphLogger info(Component message) {
        return info(message, null);
    }

    public GraphLogger info(Component message, @Nullable Object context) {
        return log(Level.INFO, message, context);
    }

    public GraphLogger log(Level level, Component message) {
        return log(level, message, null);
    }

    public GraphLogger log(Level level, Component message, @Nullable Object context) {
        entries.add(new Entry(
                Objects.requireNonNull(level, "level"),
                Objects.requireNonNull(message, "message"),
                context,
                List.of()));
        return this;
    }

    /**
     * Offers something to do about the message that was logged last. A view of the graph shows it as a button and makes
     * {@code change} one step of its history.
     */
    public GraphLogger fix(Component name, Runnable change) {
        if (entries.isEmpty()) throw new IllegalStateException("Nothing was logged that this could fix");
        var entry = entries.removeLast();
        var fixes = new ArrayList<>(entry.fixes);
        fixes.add(new Fix(Objects.requireNonNull(name, "name"), Objects.requireNonNull(change, "change")));
        entries.add(new Entry(entry.level, entry.message, entry.context, List.copyOf(fixes)));
        return this;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public List<Entry> getEntries() {
        return List.copyOf(entries);
    }

    public List<Entry> getSortedEntries() {
        var sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingInt(entry -> entry.level.priority));
        return List.copyOf(sorted);
    }

    public void clear() {
        entries.clear();
    }

    public enum Level {
        ERROR(0),
        WARNING(1),
        INFO(2);

        private final int priority;

        Level(int priority) {
            this.priority = priority;
        }
    }

    public record Fix(Component name, Runnable change) {
    }

    public record Entry(Level level, Component message, @Nullable Object context, List<Fix> fixes) {
        public Entry(Level level, Component message, @Nullable Object context) {
            this(level, message, context, List.of());
        }
    }
}
