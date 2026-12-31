package com.lowdragmc.lowdraglib2.uitest.live;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
class LiveServerTest {

    /** Accepts everything and leaves the jobs to the test. */
    private static final class Desk implements LiveServer.Desk {
        private final List<LiveJob> jobs = new ArrayList<>();
        private boolean closed;

        @Override
        public synchronized LiveJob submit(LiveRequest request) {
            if (closed) throw new IllegalStateException("the client is shutting down");
            var job = new LiveJob(jobs.size() + 1, request);
            jobs.add(job);
            notifyAll();
            return job;
        }

        @Override
        public synchronized LiveJob job(String id) {
            return jobs.stream().filter(job -> String.valueOf(job.id).equals(id)).findFirst().orElse(null);
        }

        @Override
        public JsonObject status() {
            var status = new JsonObject();
            status.addProperty("state", "idle");
            return status;
        }

        private synchronized LiveJob next() throws InterruptedException {
            while (jobs.isEmpty()) wait();
            return jobs.getLast();
        }
    }

    private final Desk desk = new Desk();
    private final HttpClient client = HttpClient.newHttpClient();
    private LiveServer server;

    @BeforeEach
    void start() throws IOException {
        server = new LiveServer(desk, 0);
    }

    @AfterEach
    void stop() {
        server.close();
        client.close();
    }

    private HttpRequest.Builder to(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path));
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(to(path).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return client.send(to(path).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static List<JsonObject> lines(HttpResponse<String> response) {
        return response.body().lines().map(line -> JsonParser.parseString(line).getAsJsonObject()).toList();
    }

    private static void assertRefused(int status, String reason, HttpResponse<String> response) {
        assertEquals(status, response.statusCode());
        var line = lines(response).getFirst();
        assertEquals("error", line.get("state").getAsString());
        assertTrue(line.get("error").getAsString().contains(reason), line.toString());
    }

    @Test
    void theAnswerArrivesLineByLineWhileTheJobRuns() throws Exception {
        var response = client.sendAsync(to("/run?scenarios=a").POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofInputStream()).get();
        try (var reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            assertTrue(reader.readLine().contains("\"accepted\""));
            var job = desk.next();
            job.say("running", message -> message.addProperty("scenario", "a"));
            assertTrue(reader.readLine().contains("\"running\""));
            job.finish(LiveJob.PASSED, message -> message.addProperty("checks", "3/3"));
            var last = JsonParser.parseString(reader.readLine()).getAsJsonObject();
            assertEquals("passed", last.get("state").getAsString());
            assertEquals("3/3", last.get("checks").getAsString());
            assertNull(reader.readLine());
        }
        assertEquals(3, lines(get("/jobs/1")).size());
    }

    @Test
    void parametersComeFromTheUrlAndFromAFormOrJsonBody() throws Exception {
        post("/run?world=keep&wait=false", "scenarios=a%20b%2Cc&force");
        var request = desk.next().request;
        assertEquals("keep", request.text("world"));
        assertEquals("a b,c", request.text("scenarios"));
        assertTrue(request.flag("force", false));

        post("/run?wait=0", "{\"scenarios\": \"x\", \"force\": true}");
        assertEquals("x", desk.next().request.text("scenarios"));
        assertTrue(desk.next().request.flag("force", false));
    }

    @Test
    void aCallerThatDoesNotWaitIsAnsweredAtOnce() throws Exception {
        var answer = lines(post("/quit", "wait=false"));
        assertEquals(1, answer.size());
        assertEquals("accepted", answer.getFirst().get("state").getAsString());
        assertEquals("quit", answer.getFirst().get("request").getAsString());
    }

    @Test
    void whatMakesNoSenseIsRefusedAndNotQueued() throws Exception {
        assertRefused(404, "unknown request", post("/runn", ""));
        assertRefused(405, "POST", get("/quit"));
        assertRefused(400, "say what to run", post("/run", ""));
        assertRefused(400, "'forse'", post("/run", "scenarios=a&forse=1"));
        assertRefused(400, "true or false", post("/reload", "force=yes"));
        assertRefused(400, "Unclosed", post("/run", "scenarios=a,regex:[bc"));
        assertRefused(400, "", post("/run", "{\"scenarios\": "));
        assertRefused(400, "", post("/run", "{\"scenarios\": {}}"));
        assertRefused(400, "", post("/run", "scenarios=%zz"));
        assertRefused(404, "no such job", get("/jobs/7"));
        assertRefused(404, "no such job", get("/jobs/../x"));
        assertTrue(desk.jobs.isEmpty());

        desk.closed = true;
        assertRefused(400, "shutting down", post("/quit", ""));
    }

    @Test
    void aWebPageCannotDriveTheGame() throws Exception {
        var fromPage = to("/quit").header("Origin", "https://example.com").POST(HttpRequest.BodyPublishers.noBody()).build();
        assertRefused(403, "this machine", client.send(fromPage, HttpResponse.BodyHandlers.ofString()));
        // a name of the page's own that resolves to this machine sends no Origin, but its own Host
        try (var socket = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
            socket.getOutputStream().write("GET / HTTP/1.1\r\nHost: example.com\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            var answer = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(answer.startsWith("HTTP/1.1 403"), answer);
        }
        assertTrue(desk.jobs.isEmpty());
        assertEquals("idle", lines(get("/")).getFirst().get("state").getAsString());
    }

    @Test
    void aFinishedJobHearsNothingMore() {
        var job = new LiveJob(1, LiveRequest.of("reload", new JsonObject()));
        job.finish(LiveJob.DONE, message -> {
        });
        job.say("late", message -> {
        });
        job.finish(LiveJob.ERROR, message -> {
        });
        assertEquals("done", job.last().get("state").getAsString());
    }
}
