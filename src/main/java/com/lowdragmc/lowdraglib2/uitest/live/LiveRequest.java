package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.uitest.RunConfig;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What a caller asked for, checked in full before it is queued: a misspelt {@code force} must not go unnoticed.
 *
 * @param shots present for {@code shots} requests
 */
record LiveRequest(String kind, JsonObject parameters, @Nullable Shots shots) {

    private static final Map<String, Set<String>> PARAMETERS = Map.of(
            "run", Set.of("scenarios", "recordings", "exclude", "world", "force", "wait"),
            "shots", Set.of("commands", "at", "cameras", "player", "world", "force", "wait"),
            "reload", Set.of("all", "force", "wait"),
            "screenshot", Set.of("name", "wait"),
            "quit", Set.of("wait"));

    static boolean isKnown(String kind) {
        return PARAMETERS.containsKey(kind);
    }

    /** @throws IllegalArgumentException naming what is wrong */
    static LiveRequest of(String kind, JsonObject parameters) {
        var known = PARAMETERS.get(kind);
        for (var name : parameters.keySet()) {
            if (!known.contains(name)) throw new IllegalArgumentException("/" + kind + " does not know '" + name + "', only " + new TreeSet<>(known));
        }
        var request = new LiveRequest(kind, parameters, kind.equals("shots") ? Shots.of(parameters) : null);
        for (var name : new String[]{"force", "all", "wait"}) request.flag(name, false);
        var world = request.text("world");
        if (!world.isEmpty() && !world.equals("fresh") && !world.equals("keep")) {
            throw new IllegalArgumentException("world is fresh or keep, not " + world);
        }
        if (kind.equals("run") && request.text("scenarios").isEmpty() == request.text("recordings").isEmpty()) {
            throw new IllegalArgumentException("say what to run, one of the two: scenarios=<selection> or recordings=<selection>, as in -PldTest and -PldRecord");
        }
        for (var name : new String[]{"scenarios", "recordings", "exclude"}) RunConfig.checkSelection(request.text(name));
        return request;
    }

    boolean flag(String name, boolean otherwise) {
        if (!parameters.has(name)) return otherwise;
        return switch (parameters.get(name).getAsString()) {
            case "true", "1" -> true;
            case "false", "0" -> false;
            default -> throw new IllegalArgumentException(name + " is true or false, not " + parameters.get(name));
        };
    }

    /** The parameter without surrounding spaces, empty when it is missing. */
    String text(String name) {
        return parameters.has(name) ? parameters.get(name).getAsString().trim() : "";
    }
}
