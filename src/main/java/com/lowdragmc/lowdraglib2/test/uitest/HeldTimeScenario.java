package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/** Time a scenario holds and steps by itself, and a camera away from the player. */
@LDLRegisterClient(name = "held_time", group = "ldlib2", registry = UIScenario.REGISTRY)
public class HeldTimeScenario implements UIScenario {

    @Override
    public void define(ScenarioBuilder s) {
        var nanos = new long[1];
        var ticks = new long[1];
        var settledFrom = new long[1];
        s.holdTime()
                .step("Remember the moment", ctx -> {
                    nanos[0] = Util.getNanos();
                    ticks[0] = ctx.mc().level.getGameTime();
                    ctx.check("time stopped right after a client tick", Math.abs(partialTick(ctx.mc()) - 0.01) < 0.001);
                })
                .frames(10)
                .check("time stands still while frames are rendered", ctx -> Util.getNanos() == nanos[0])
                .settleMs(300)
                .step("Settle while it is held", ctx -> settledFrom[0] = System.nanoTime())
                .check("which takes real time, however fast frames are", ctx -> System.nanoTime() - settledFrom[0] >= 290_000_000L)
                .stepTime(100)
                .step("Compare", ctx -> {
                    ctx.check("exactly that much time passed", Util.getNanos() - nanos[0] == 100_000_000L, 100_000_000L, Util.getNanos() - nanos[0]);
                    ctx.check("partial ticks are where they were", Math.abs(partialTick(ctx.mc()) - 0.01) < 0.001);
                })
                .stepTime(37.5)
                .check("a step need not be whole frames", ctx -> Math.abs(Util.getNanos() - nanos[0] - 137_500_000L) < 10)
                .check("and ends between two ticks", ctx -> Math.abs(partialTick(ctx.mc()) - 0.76) < 0.001);

        var from = new Vec3(20, 70, -5);
        var to = new Vec3(8, 64, 8);
        s.cameraBetween(from, to)
                .step("Look at the camera", ctx -> {
                    var camera = ctx.mc().gameRenderer.getMainCamera();
                    ctx.check("the camera is where it was put", camera.position().distanceTo(from) < 1e-6);
                    ctx.check("the player is in the picture", camera.isDetached());
                    var ahead = new Vec3(camera.forwardVector());
                    ctx.check("and looks at the target", ahead.dot(to.subtract(from).normalize()) > 0.99999);
                    ctx.check("moving it took no time", Math.abs(Util.getNanos() - nanos[0] - 137_500_000L) < 10);
                })
                .cameraBack()
                .frames(1)
                .check("the view is the player's again", ctx -> ctx.mc().gameRenderer.getMainCamera().position()
                        .distanceTo(ctx.requirePlayer().getEyePosition()) < 0.1)
                .resumeTime()
                .ticks(3)
                .check("time goes on", ctx -> Util.getNanos() > nanos[0] + 137_500_000L && ctx.mc().level.getGameTime() > ticks[0])
                .holdTime()
                .step("Remember when it was held again", ctx -> ticks[0] = ctx.mc().level.getGameTime());
        s.teardown("cleanup runs in ordinary time", ctx -> {
            if (ctx.mc().level.getGameTime() < ticks[0] + 2) ctx.repeat("two ticks");
        });
    }

    private static float partialTick(Minecraft minecraft) {
        return minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }
}
