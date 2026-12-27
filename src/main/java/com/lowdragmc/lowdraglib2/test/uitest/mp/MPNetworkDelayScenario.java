package com.lowdragmc.lowdraglib2.test.uitest.mp;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.uitest.ServerContext;
import com.lowdragmc.lowdraglib2.uitest.mp.MPScenario;
import com.lowdragmc.lowdraglib2.uitest.mp.MPScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.mp.MPScenarioOptions;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

/**
 * One client far away from the server and one next to it: what the server does reaches the first one later. The delay
 * also outlives a change of protocol, which vanilla makes by writing tasks through the same pipeline as the packets.
 */
@LDLRegister(name = "mp_network_delay", group = "ldlib2", registry = MPScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class MPNetworkDelayScenario implements MPScenario {

    private static final int DELAY_MS = 1500;
    private static final int FASTER_MS = 200;

    @Override
    public void configure(MPScenarioOptions options) {
        options.clients("A", "B").tags("mp", "network");
    }

    @Override
    public void define(MPScenarioBuilder s) {
        s.client("A", "move far away", b -> b.networkDelay(DELAY_MS, 100))
                .server("give everyone levels", sc -> {
                    // the processes share the machine's clock
                    sc.put("given", System.currentTimeMillis());
                    sc.players().forEach(player -> player.setExperienceLevels(7));
                })
                .allClients("the levels arrive", b -> b
                        .settleMs(0).waitUntil("the levels", ctx -> ctx.requirePlayer().experienceLevel == 7)
                        .step("note when", ctx -> ctx.put("arrived", System.currentTimeMillis())))
                .fetch("given", "when they were given", Long.class, sc -> sc.<Long>get("given"))
                .client("A", "they were late", b -> b.check("later than the delay",
                        ctx -> ctx.<Long>get("arrived") - ctx.<Long>get("given") >= DELAY_MS))
                .client("B", "they were not", b -> b.check("sooner than the delay",
                        ctx -> ctx.<Long>get("arrived") - ctx.<Long>get("given") < DELAY_MS))
                .client("A", "come closer", b -> b.networkDelay(FASTER_MS, 100))
                .server("send it back to the configuration phase", sc -> sc.player("A").connection.switchToConfig())
                .serverWaitUntil("it is there", sc -> configuring(sc) != null)
                .server("configure it again", sc -> configuring(sc).startConfiguration())
                .client("A", "it is back in the world", b -> b
                        .timeoutMs(30_000).waitUntil("the world", ctx -> ctx.player() != null && ctx.screen() == null))
                .server("give it more levels", sc -> {
                    sc.put("given", System.currentTimeMillis());
                    sc.player("A").setExperienceLevels(9);
                })
                .client("A", "the levels arrive", b -> b
                        .settleMs(0).waitUntil("the levels", ctx -> ctx.requirePlayer().experienceLevel == 9)
                        .step("note when", ctx -> ctx.put("arrived", System.currentTimeMillis())))
                .fetch("given", "when they were given", Long.class, sc -> sc.<Long>get("given"))
                .client("A", "the line is still slow", b -> b.check("later than the delay",
                        ctx -> ctx.<Long>get("arrived") - ctx.<Long>get("given") >= FASTER_MS))
                .teardownServer("take the levels away",
                        sc -> sc.players().forEach(player -> player.setExperienceLevels(0)));
    }

    private static ServerConfigurationPacketListenerImpl configuring(ServerContext sc) {
        for (var connection : sc.server().getConnection().getConnections()) {
            if (connection.getPacketListener() instanceof ServerConfigurationPacketListenerImpl listener) return listener;
        }
        return null;
    }
}
