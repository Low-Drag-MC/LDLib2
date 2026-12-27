package com.lowdragmc.lowdraglib2.uitest;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.protocol.Packet;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Holds back every packet of a client's connection, in both directions, as a line to a server far away does.
 *
 * <p>No packet overtakes another, whatever the delay is changed to: a line that gets faster lets the packets already on
 * it arrive first, and one that is turned off delivers them all at once.
 *
 * @see TestContext#networkDelay(int, int)
 */
final class NetworkDelay extends ChannelDuplexHandler {

    private static final String NAME = "ldlib2_uitest_network_delay";
    /** A recording's clock does not run at the event loop's speed, so what is due is looked up rather than scheduled. */
    private static final long POLL_NANOS = TimeUnit.MILLISECONDS.toNanos(1);

    private final Direction incoming = new Direction();
    private final Direction outgoing = new Direction();
    private long delayNanos;
    private long jitterNanos;
    private ChannelHandlerContext context;

    private NetworkDelay() {
    }

    /**
     * Applies to every packet sent or received from now on; both 0 takes the handler out again. Safe from any thread.
     */
    static void set(Channel channel, int oneWayMs, int jitterMs) {
        if (oneWayMs < 0 || jitterMs < 0) {
            throw new IllegalArgumentException("a packet cannot be delayed by " + oneWayMs + " ms and up to " + jitterMs + " more");
        }
        channel.eventLoop().execute(() -> {
            var pipeline = channel.pipeline();
            var delay = pipeline.get(NetworkDelay.class);
            if (oneWayMs == 0 && jitterMs == 0) {
                if (delay == null) return;
                delay.releaseAll();
                pipeline.remove(delay);
                return;
            }
            // a closed channel has no handlers left
            if (!channel.isOpen()) return;
            if (delay == null) {
                delay = new NetworkDelay();
                pipeline.addBefore("packet_handler", NAME, delay);
            }
            delay.delayNanos = TimeUnit.MILLISECONDS.toNanos(oneWayMs);
            delay.jitterNanos = TimeUnit.MILLISECONDS.toNanos(jitterMs);
            delay.incoming.random.setSeed(1);
            delay.outgoing.random.setSeed(2);
        });
    }

    @Override
    public void handlerAdded(ChannelHandlerContext context) {
        this.context = context;
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        incoming.hold(() -> context.fireChannelRead(message));
    }

    @Override
    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
        if (message instanceof Packet<?>) {
            outgoing.hold(() -> context.writeAndFlush(message, promise));
        } else {
            // Vanilla changes protocol by writing a task into the pipeline and blocking on it. The packets sent
            // before it are of the old protocol, so they have to go first.
            outgoing.release(Long.MAX_VALUE);
            context.write(message, promise);
        }
    }

    @Override
    public void close(ChannelHandlerContext context, ChannelPromise promise) {
        outgoing.release(Long.MAX_VALUE);
        context.close(promise);
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) {
        releaseAll();
        context.fireChannelInactive();
    }

    private void releaseAll() {
        // handling one may send another
        while (!incoming.waiting.isEmpty() || !outgoing.waiting.isEmpty()) {
            incoming.release(Long.MAX_VALUE);
            outgoing.release(Long.MAX_VALUE);
        }
    }

    private record Held(long due, Runnable pass) {
    }

    private final class Direction {
        private final Queue<Held> waiting = new ArrayDeque<>();
        /** One per direction, so the traffic of one does not change the jitter of the other. */
        private final Random random = new Random();
        private long lastDue = Long.MIN_VALUE;
        private boolean polling;

        void hold(Runnable pass) {
            long due = Util.getNanos() + delayNanos + (jitterNanos == 0 ? 0 : random.nextLong(jitterNanos + 1));
            lastDue = Math.max(lastDue, due);
            waiting.add(new Held(lastDue, pass));
            if (!polling) poll();
        }

        void release(long now) {
            while (!waiting.isEmpty() && waiting.peek().due <= now) {
                waiting.remove().pass.run();
            }
        }

        private void poll() {
            polling = true;
            long now = Util.getNanos();
            release(now);
            polling = !waiting.isEmpty();
            if (polling) {
                context.executor().schedule(this::poll, Math.min(waiting.peek().due - now, POLL_NANOS), TimeUnit.NANOSECONDS);
            }
        }
    }
}
