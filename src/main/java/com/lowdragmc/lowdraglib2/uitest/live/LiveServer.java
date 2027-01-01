package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Takes requests over HTTP, from this machine only, and answers with one JSON object per line: {@code accepted}, then
 * what happens, then one line with the outcome. Never touches the game itself.
 */
final class LiveServer implements AutoCloseable {

    /** Where the requests go. Called from the threads that answer. */
    interface Desk {
        /** @throws IllegalStateException when no more requests are taken */
        LiveJob submit(LiveRequest request);

        @Nullable
        LiveJob job(String id);

        JsonObject status();
    }

    private static final String USAGE = "POST /run, /reload, /screenshot, /shots, /quit; GET / and /jobs/<id>";

    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final Desk desk;
    private final HttpServer server;
    private final ExecutorService threads = Executors.newCachedThreadPool(task -> {
        var thread = new Thread(task, "ldlib2-uitest-live");
        thread.setDaemon(true);
        return thread;
    });

    /** @param port {@code 0} for any free one */
    LiveServer(Desk desk, int port) throws IOException {
        this.desk = desk;
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.setExecutor(threads);
        server.createContext("/", this::handle);
        server.start();
    }

    /** Ends every answer in progress where it is. */
    @Override
    public void close() {
        server.stop(0);
        threads.shutdownNow();
    }

    int port() {
        return server.getAddress().getPort();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            // a web page open in a browser on this machine can reach the port as well, and must not drive the game
            if (exchange.getRequestHeaders().containsKey("Origin") || !isLocalHost(exchange.getRequestHeaders().getFirst("Host"))) {
                refuse(exchange, 403, "only programs on this machine may use this");
                return;
            }
            var path = exchange.getRequestURI().getPath().replaceAll("^/+|/+$", "");
            if (path.isEmpty()) {
                open(exchange, 200);
                line(exchange, desk.status());
            } else if (path.startsWith("jobs/")) {
                var job = desk.job(path.substring("jobs/".length()));
                if (job == null) {
                    refuse(exchange, 404, "no such job");
                } else {
                    answer(exchange, job, true);
                }
            } else if (!LiveRequest.isKnown(path)) {
                refuse(exchange, 404, "unknown request; there is " + USAGE);
            } else if (!exchange.getRequestMethod().equals("POST")) {
                refuse(exchange, 405, "/" + path + " takes a POST request, such as curl -d '' .../" + path);
            } else {
                LiveRequest request;
                LiveJob job;
                try {
                    request = LiveRequest.of(path, parameters(exchange));
                    job = desk.submit(request);
                } catch (IllegalArgumentException | IllegalStateException | JsonParseException | UnsupportedOperationException e) {
                    refuse(exchange, 400, String.valueOf(e.getMessage()));
                    return;
                }
                answer(exchange, job, request.flag("wait", true));
            }
        }
    }

    private void answer(HttpExchange exchange, LiveJob job, boolean wait) throws IOException {
        open(exchange, 200);
        try {
            job.follow(message -> {
                try {
                    line(exchange, message);
                    return wait;
                } catch (IOException callerLeft) {
                    return false;
                }
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The query string and the body together; the body is a JSON object or, as {@code curl -d} sends it, a form. */
    private static JsonObject parameters(HttpExchange exchange) throws IOException {
        var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).trim();
        var parameters = body.startsWith("{") ? JsonParser.parseString(body).getAsJsonObject() : form(body, new JsonObject());
        return form(exchange.getRequestURI().getRawQuery(), parameters);
    }

    private static JsonObject form(String text, JsonObject into) {
        if (text == null) return into;
        for (var pair : text.split("&")) {
            if (pair.isBlank()) continue;
            int equals = pair.indexOf('=');
            var name = equals < 0 ? pair : pair.substring(0, equals);
            var value = equals < 0 ? "true" : pair.substring(equals + 1);
            into.addProperty(URLDecoder.decode(name, StandardCharsets.UTF_8), URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return into;
    }

    private static boolean isLocalHost(String host) {
        if (host == null) return false;
        var name = host.replaceAll(":\\d+$", "");
        return name.equalsIgnoreCase("localhost") || name.equals("127.0.0.1") || name.equals("[::1]");
    }

    private void refuse(HttpExchange exchange, int status, String reason) throws IOException {
        exchange.getRequestBody().readAllBytes();
        open(exchange, status);
        var message = new JsonObject();
        message.addProperty("state", LiveJob.ERROR);
        message.addProperty("error", reason);
        line(exchange, message);
    }

    private static void open(HttpExchange exchange, int status) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/x-ndjson; charset=utf-8");
        exchange.sendResponseHeaders(status, 0);
    }

    private void line(HttpExchange exchange, JsonObject message) throws IOException {
        var out = exchange.getResponseBody();
        out.write((gson.toJson(message) + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    static JsonArray array(Iterable<String> values) {
        var array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}
