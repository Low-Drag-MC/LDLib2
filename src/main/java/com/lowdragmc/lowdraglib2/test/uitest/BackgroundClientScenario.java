package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.window.OsWindow;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;

import java.util.List;

/** A run leaves the mouse and the focus of whoever is at the machine alone, and its waits outlast themselves. */
@LDLRegisterClient(name = "background_client", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class BackgroundClientScenario implements UIScenario {

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("selfcheck").requiresWorld(true).defaultTimeoutMs(300);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("a mod capturing the mouse for itself does not get it", ctx -> {
                    InputConstants.grabMouse(ctx.mc().getWindow(), 10, 10);
                    ctx.check("the cursor is still free", isMouseFree(ctx));
                    InputConstants.releaseMouse(ctx.mc().getWindow(), 10, 10);
                    ctx.check("asking to give it back changes nothing", isMouseFree(ctx));
                })
                .step("the game capturing it does not get it either", ctx -> {
                    ctx.mc().mouseHandler.grabMouse();
                    ctx.check("the game does not believe it has the mouse", !ctx.mc().mouseHandler.isMouseGrabbed());
                    ctx.check("and the cursor is free", isMouseFree(ctx));
                })
                .step("the window is where the launch asked for it to be", ctx -> {
                    if (!HarnessClient.isBackground()) return;
                    long window = window(ctx);
                    ctx.check("a headless window is hidden and any other is not", is(window, SDLVideo.SDL_WINDOW_HIDDEN) == HarnessClient.isHidden());
                    ctx.check("nobody gave it the focus", !is(window, SDLVideo.SDL_WINDOW_INPUT_FOCUS));
                })
                .step("a window of its own does not come forward", BackgroundClientScenario::checkOsWindow)
                // each longer than this scenario's default timeout
                .waitMs(700)
                .ticks(12)
                .serverTicks(12)
                .frames(60)
                .turnTo(90, 20, 2000)
                .step("outside a take the view turns at once", ctx -> checkView(ctx, 90, 20))
                .turnBy(360, -30, 2000)
                .step("a turn by an angle goes all the way round", ctx -> checkView(ctx, 450, -10))
                .lookAt("a point to the south", ctx -> ctx.requirePlayer().getEyePosition().add(new Vec3(0, 0, 5)), 2000)
                .step("looking at a point turns the short way", ctx -> checkView(ctx, 360, 0));
    }

    private static void checkOsWindow(TestContext ctx) {
        if (!HarnessClient.isBackground()) return;
        var window = OsWindow.create("background", 320, 200, false);
        if (window == null) {
            ctx.log("this platform gives us no second window");
            return;
        }
        try {
            window.show();
            window.setPosition(40, 50);
            for (var action : List.<Runnable>of(window::focus, window::maximize, window::restore)) {
                action.run();
                SDLEvents.SDL_PumpEvents();
                ctx.check("shown only if windows are", is(window.handle(), SDLVideo.SDL_WINDOW_HIDDEN) == HarnessClient.isHidden());
                ctx.check("not focused", !is(window.handle(), SDLVideo.SDL_WINDOW_INPUT_FOCUS));
            }
            window.maximize();
            ctx.check("maximized", window.isMaximized());
            window.restore();
            ctx.check("and restored", !window.isMaximized());
            try (var stack = MemoryStack.stackPush()) {
                var width = stack.mallocInt(1);
                var height = stack.mallocInt(1);
                SDLVideo.SDL_GetWindowSize(window.handle(), width, height);
                ctx.check("to its size", width.get(0) == 320 && height.get(0) == 200, "320x200", width.get(0) + "x" + height.get(0));
            }
        } finally {
            window.destroy();
        }
    }

    private static void checkView(TestContext ctx, float yaw, float pitch) {
        var player = ctx.requirePlayer();
        ctx.check("yaw", Math.abs(player.getYRot() - yaw) < 0.01f, yaw, player.getYRot());
        ctx.check("pitch", Math.abs(player.getXRot() - pitch) < 0.01f, pitch, player.getXRot());
    }

    private static long window(TestContext ctx) {
        return ctx.mc().getWindow().handle();
    }

    private static boolean is(long window, long flag) {
        return (SDLVideo.SDL_GetWindowFlags(window) & flag) != 0;
    }

    private static boolean isMouseFree(TestContext ctx) {
        return !SDLMouse.SDL_GetWindowRelativeMouseMode(window(ctx));
    }
}
