package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.HarnessClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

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
                    long window = window(ctx);
                    InputConstants.grabOrReleaseMouse(window, GLFW.GLFW_CURSOR_DISABLED, 10, 10);
                    ctx.check("the cursor is still free", cursorMode(window) == GLFW.GLFW_CURSOR_NORMAL,
                            GLFW.GLFW_CURSOR_NORMAL, cursorMode(window));
                    InputConstants.grabOrReleaseMouse(window, GLFW.GLFW_CURSOR_NORMAL, 10, 10);
                    ctx.check("asking to give it back changes nothing", cursorMode(window) == GLFW.GLFW_CURSOR_NORMAL);
                })
                .step("the game capturing it does not get it either", ctx -> {
                    ctx.mc().mouseHandler.grabMouse();
                    ctx.check("the game does not believe it has the mouse", !ctx.mc().mouseHandler.isMouseGrabbed());
                    ctx.check("and the cursor is free", cursorMode(window(ctx)) == GLFW.GLFW_CURSOR_NORMAL);
                })
                .step("the window is where the launch asked for it to be", ctx -> {
                    if (!HarnessClient.isBackground()) return;
                    long window = window(ctx);
                    boolean visible = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_VISIBLE) == GLFW.GLFW_TRUE;
                    ctx.check("a headless window is hidden and any other is not", visible != HarnessClient.isHidden());
                    ctx.check("nobody gave it the focus", GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_FALSE);
                    int major = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_CONTEXT_VERSION_MAJOR);
                    int minor = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_CONTEXT_VERSION_MINOR);
                    ctx.log("OpenGL " + major + "." + minor);
                    ctx.check("the context is a newer one than Minecraft asks for", major * 10 + minor > 32, "> 3.2", major + "." + minor);
                })
                // each longer than this scenario's default timeout
                .waitMs(700)
                .ticks(12)
                .serverTicks(12)
                .turnTo(90, 20, 2000)
                .step("outside a take the view turns at once", ctx -> checkView(ctx, 90, 20))
                .turnBy(360, -30, 2000)
                .step("a turn by an angle goes all the way round", ctx -> checkView(ctx, 450, -10))
                .lookAt("a point to the south", ctx -> ctx.requirePlayer().getEyePosition().add(new Vec3(0, 0, 5)), 2000)
                .step("looking at a point turns the short way", ctx -> checkView(ctx, 360, 0));
    }

    private static void checkView(TestContext ctx, float yaw, float pitch) {
        var player = ctx.requirePlayer();
        ctx.check("yaw", Math.abs(player.getYRot() - yaw) < 0.01f, yaw, player.getYRot());
        ctx.check("pitch", Math.abs(player.getXRot() - pitch) < 0.01f, pitch, player.getXRot());
    }

    private static long window(TestContext ctx) {
        return ctx.mc().getWindow().getWindow();
    }

    private static int cursorMode(long window) {
        return GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR);
    }
}
