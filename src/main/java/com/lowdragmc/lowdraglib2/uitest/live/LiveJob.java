package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * One request to a live client and everything said about it so far. Written by the render thread, followed by the
 * thread that answers the caller.
 */
final class LiveJob {

    /** Every job ends in one of these; the first two only after scenarios ran. */
    static final String PASSED = "passed";
    static final String FAILED = "failed";
    /** Done, for a request that runs no scenario. */
    static final String DONE = "done";
    /** Nothing ran: a change on disk can only be taken over by a restart. */
    static final String RESTART_NEEDED = "restart_needed";
    /** The request itself could not be carried out. */
    static final String ERROR = "error";

    @FunctionalInterface
    interface Line {
        /** @return whether to go on */
        boolean write(JsonObject message);
    }

    final int id;
    final String kind;
    final JsonObject request;
    final long createdNanos = System.nanoTime();

    private final List<JsonObject> messages = new ArrayList<>();
    private boolean finished;

    LiveJob(int id, String kind, JsonObject request) {
        this.id = id;
        this.kind = kind;
        this.request = request;
        say("accepted", (message, job) -> message.addProperty("request", job.kind));
    }

    synchronized void say(String state, BiConsumer<JsonObject, LiveJob> details) {
        if (finished) return;
        var message = new JsonObject();
        message.addProperty("job", id);
        message.addProperty("state", state);
        details.accept(message, this);
        messages.add(message);
        notifyAll();
    }

    synchronized void finish(String state, BiConsumer<JsonObject, LiveJob> details) {
        if (finished) return;
        say(state, (message, job) -> {
            message.addProperty("seconds", Math.round((System.nanoTime() - createdNanos) / 1e8) / 10.0);
            details.accept(message, job);
        });
        finished = true;
        notifyAll();
    }

    synchronized boolean isFinished() {
        return finished;
    }

    synchronized JsonObject last() {
        return messages.getLast();
    }

    /** Hands over every message from the first one on, waiting for more until the job is finished. */
    void follow(Line line) throws InterruptedException {
        for (int next = 0; ; next++) {
            JsonObject message;
            synchronized (this) {
                while (next >= messages.size()) {
                    if (finished) return;
                    wait();
                }
                message = messages.get(next);
            }
            if (!line.write(message)) return;
        }
    }
}
