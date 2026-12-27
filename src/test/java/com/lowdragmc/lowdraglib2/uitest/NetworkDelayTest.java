package com.lowdragmc.lowdraglib2.uitest;

import com.lowdragmc.lowdraglib2.uitest.report.RunReport;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.util.Util;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.util.TimeSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkDelayTest {

    private record TestPacket(int id) implements Packet<PacketListener> {
        @Override
        public PacketType<? extends Packet<PacketListener>> type() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void handle(PacketListener handler) {
        }
    }

    private record Arrival(Object what, long atMs) {
    }

    private final List<Arrival> received = new ArrayList<>();
    private final List<Arrival> sent = new ArrayList<>();
    private EmbeddedChannel channel;
    private TimeSource.NanoTimeSource timeSource;
    private long nowMs;

    @BeforeEach
    void setUp() {
        timeSource = Util.timeSource;
        Util.timeSource = () -> TimeUnit.MILLISECONDS.toNanos(nowMs);
        channel = new EmbeddedChannel();
        channel.freezeTime();
        channel.pipeline().addLast("packet_handler", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext context, Object message) {
                received.add(new Arrival(message, nowMs));
            }
        });
    }

    @AfterEach
    void tearDown() {
        channel.finishAndReleaseAll();
        Util.timeSource = timeSource;
    }

    private void delay(int oneWayMs, int jitterMs) {
        NetworkDelay.set(channel, oneWayMs, jitterMs);
        channel.runPendingTasks();
        collectSent();
    }

    private void send(int id) {
        channel.writeAndFlush(new TestPacket(id));
        collectSent();
    }

    private void receive(int id) {
        channel.pipeline().fireChannelRead(new TestPacket(id));
    }

    private void pass(int ms) {
        for (int i = 0; i < ms; i++) {
            nowMs++;
            channel.advanceTimeBy(1, TimeUnit.MILLISECONDS);
            channel.runPendingTasks();
            collectSent();
        }
    }

    private void collectSent() {
        for (Object message; (message = channel.readOutbound()) != null; ) {
            sent.add(new Arrival(message, nowMs));
        }
    }

    private static Arrival packet(int id, long atMs) {
        return new Arrival(new TestPacket(id), atMs);
    }

    private static List<Integer> ids(List<Arrival> arrivals) {
        return arrivals.stream().map(arrival -> ((TestPacket) arrival.what).id).toList();
    }

    @Test
    void delaysBothDirectionsOneWay() {
        delay(50, 0);
        send(1);
        receive(2);
        pass(10);
        send(3);
        receive(4);
        pass(100);
        assertEquals(List.of(packet(1, 50), packet(3, 60)), sent);
        assertEquals(List.of(packet(2, 50), packet(4, 60)), received);
    }

    @Test
    void turnedOffDeliversWhatIsWaitingFirst() {
        delay(50, 0);
        for (int id = 1; id <= 3; id++) {
            send(id);
            receive(id);
        }
        pass(10);
        assertTrue(sent.isEmpty() && received.isEmpty());

        delay(0, 0);
        send(4);
        receive(4);
        assertEquals(List.of(packet(1, 10), packet(2, 10), packet(3, 10), packet(4, 10)), sent);
        assertEquals(sent, received);
        assertNull(channel.pipeline().get(NetworkDelay.class));
        pass(100);
        assertEquals(4, sent.size());
        assertEquals(4, received.size());
    }

    @Test
    void madeFasterDeliversWhatIsWaitingFirst() {
        delay(50, 0);
        send(1);
        receive(1);
        pass(10);
        delay(5, 0);
        send(2);
        receive(2);
        pass(45);
        send(3);
        pass(20);
        assertEquals(List.of(packet(1, 50), packet(2, 50), packet(3, 60)), sent);
        assertEquals(List.of(packet(1, 50), packet(2, 50)), received);
    }

    @Test
    void jitterKeepsTheOrderAndRepeats() {
        List<List<Long>> runs = new ArrayList<>();
        for (int run = 0; run < 2; run++) {
            sent.clear();
            received.clear();
            delay(20, 30);
            long start = nowMs;
            for (int id = 0; id < 50; id++) {
                send(id);
                // what comes in must not change the jitter of what goes out
                if (run == 1) receive(id);
                pass(7);
            }
            pass(100);
            assertEquals(50, sent.size());
            for (int id = 0; id < 50; id++) {
                assertEquals(new TestPacket(id), sent.get(id).what);
                long took = sent.get(id).atMs - start - id * 7L;
                assertTrue(took >= 20 && took <= 51, "packet " + id + " took " + took);
            }
            runs.add(sent.stream().map(arrival -> arrival.atMs - start).toList());
        }
        assertEquals(runs.get(0), runs.get(1));
        assertEquals(ids(sent), ids(received));
        assertTrue(runs.get(0).stream().distinct().count() > 30, "every packet took as long: " + runs.get(0));
    }

    @Test
    void protocolChangeWaitsForNothingAndFollowsWhatWasSentBefore() {
        delay(50, 0);
        send(1);
        var change = channel.writeAndFlush("change protocol");
        assertTrue(change.isDone(), "its sender would block on it");
        send(2);
        pass(60);
        assertEquals(List.of(packet(1, 0), new Arrival("change protocol", 0), packet(2, 50)), sent);
    }

    @Test
    void closingLosesNothingSentBefore() {
        delay(50, 0);
        send(1);
        channel.close();
        collectSent();
        assertEquals(List.of(1), ids(sent));

        // the scenario ends after its connection did
        delay(0, 0);
        delay(50, 0);
        assertFalse(channel.isOpen());
    }

    @Test
    void endsWithTheScenario() {
        var run = new ScenarioRun("test", new ScenarioOptions(), List.of(), List.of(), new RunReport.ScenarioReport());
        run.restoreNetwork();
        run.delayNetwork(channel, 50, 0);
        channel.runPendingTasks();
        send(1);
        assertTrue(sent.isEmpty());
        run.restoreNetwork();
        channel.runPendingTasks();
        send(2);
        assertEquals(List.of(packet(1, 0), packet(2, 0)), sent);
        assertNull(channel.pipeline().get(NetworkDelay.class));
    }

    @Test
    void refusesNegativeDelays() {
        assertThrows(IllegalArgumentException.class, () -> NetworkDelay.set(channel, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> NetworkDelay.set(channel, 0, -1));
    }
}
