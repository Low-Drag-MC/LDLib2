package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;

/** {@link ScenarioBuilder#networkDelay} on the integrated server's connection. */
@LDLRegisterClient(name = "network_delay", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class NetworkDelayScenario implements UIScenario {

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("network").defaultSettleMs(0);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.networkDelay(400);
        roundTrip(s, "delayed", 3, 400, Long.MAX_VALUE);

        s.step("turned off with a packet on the line", ctx -> {
            ctx.networkDelay(3000, 0);
            start(ctx);
            select(ctx, 4);
            ctx.networkDelay(0, 0);
            select(ctx, 5);
        });
        s.waitUntilServer("the last one sent is there", sc -> sc.player().getInventory().getSelectedSlot() == 5);
        s.step("it did not wait", ctx -> took(ctx, "off", 0, 3000));
        roundTrip(s, "not delayed", 6, 0, 400);

        s.server("take the levels away", sc -> sc.player().setExperienceLevels(0));
        s.step("select what the client has selected", ctx -> select(ctx, ctx.requirePlayer().getInventory().getSelectedSlot()));
    }

    /** {@code value} goes to the server as the selected slot, and comes back as the experience level. */
    private static void roundTrip(ScenarioBuilder s, String name, int value, long atLeastMs, long lessThanMs) {
        s.step(name + ": send", ctx -> {
            start(ctx);
            select(ctx, value);
        });
        s.waitUntilServer(name + ": sent", sc -> sc.player().getInventory().getSelectedSlot() == value);
        s.step(name + ": sent after", ctx -> took(ctx, name + " to the server", atLeastMs, lessThanMs));
        s.server(name + ": answer", sc -> {
            sc.put("start", System.nanoTime());
            sc.player().setExperienceLevels(value);
        });
        s.waitUntil(name + ": answered", ctx -> ctx.requirePlayer().experienceLevel == value);
        s.step(name + ": answered after", ctx -> took(ctx, name + " to the client", atLeastMs, lessThanMs));
    }

    private static void start(TestContext ctx) {
        ctx.put("start", System.nanoTime());
    }

    private static void select(TestContext ctx, int slot) {
        ctx.requirePlayer().connection.send(new ServerboundSetCarriedItemPacket(slot));
    }

    private static void took(TestContext ctx, String what, long atLeastMs, long lessThanMs) {
        long ms = (System.nanoTime() - ctx.<Long>get("start")) / 1_000_000;
        ctx.check(what + " took " + ms + " ms", ms >= atLeastMs && ms < lessThanMs, atLeastMs + ".." + lessThanMs, ms);
    }
}
