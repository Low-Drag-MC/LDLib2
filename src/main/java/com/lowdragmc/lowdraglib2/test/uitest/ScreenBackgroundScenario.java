package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScreenBackground;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.ui.TestMenuScreen;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.capture.FrameCapture;
import dev.vfyjxf.taffy.style.AlignContent;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.util.FastColor;

/**
 * Each {@link ScreenBackground} on a plain screen, on the screen of a menu and on a menu's own screen class. The HUD
 * draws black and white stripes behind them, so what the screen drew over it can be told from the picture: nothing
 * leaves the stripes alone, the gradient darkens them and the blur blends them into one.
 */
@LDLRegisterClient(name = "screen_background", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class ScreenBackgroundScenario implements UIScenario {

    private static final int STRIPES = 80;
    private static final String BLURRINESS = "blurriness";
    private static final String PANEL = "panel";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(30).tags("screen", "rendering").requiresWorld(true).guiScale(3);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("put stripes on the HUD", ctx -> {
            var blurriness = ctx.mc().options.menuBackgroundBlurriness();
            ctx.put(BLURRINESS, blurriness.get());
            blurriness.set(5);
            TestHudLayer.show(stripes());
        });

        s.group("plain screen", g -> {
            g.openModularUI("a small panel", ctx -> new ModularUI(UI.of(new UIElement()
                            .layout(layout -> layout.width(100).height(40))
                            .style(style -> style.background(new ColorRectTexture(0xFF3060A0))))))
                    .awaitScreen(ModularUIScreen.class);
            backgrounds(g, ScreenBackground.NONE);
            g.closeScreen();
        });

        s.group("menu", g -> {
            openMenu(g, "ui_container_input");
            g.checkEquals("the screen class", ModularUIContainerScreen.class, ctx -> ctx.screen().getClass());
            backgrounds(g, ScreenBackground.DIMMED);
            g.closeScreen();
        });

        s.group("menu with its own screen class", g -> {
            openMenu(g, "ui_menu_screen");
            g.checkScreen(TestMenuScreen.FramedScreen.class)
                    .checkEquals("it opens blurred, as its UI asks", ScreenBackground.BLURRED, ScreenBackgroundScenario::seen);
            backgrounds(g, ScreenBackground.DIMMED);
            g.closeScreen();
        });

        s.teardown("take the stripes down", ctx -> {
            TestHudLayer.hide();
            if (ctx.state().get(BLURRINESS) instanceof Integer blurriness) {
                ctx.mc().options.menuBackgroundBlurriness().set(blurriness);
            }
        });
    }

    private static void openMenu(ScenarioBuilder s, String name) {
        s.server("open " + name, sc -> PlayerUIMenuType.openUI(sc.player(), LDLib2.id(name)))
                .awaitScreen(ModularUIContainerScreen.class)
                .awaitModularUI()
                .frames(2);
    }

    private static void backgrounds(ScenarioBuilder s, ScreenBackground byDefault) {
        s.frames(2).step("note the panel's color", ctx -> ctx.put(PANEL, panel(ctx)));
        for (var background : ScreenBackground.values()) {
            s.step("set " + background, ctx -> ctx.requireUI().screenBackground(background))
                    .frames(2)
                    .checkEquals(background + " is drawn", background == ScreenBackground.DEFAULT ? byDefault : background,
                            ScreenBackgroundScenario::seen)
                    .check("the UI is on top of it", ctx -> panel(ctx) == ctx.<Integer>get(PANEL))
                    .step("the screen's own drawing is still there", ScreenBackgroundScenario::checkFrame)
                    .screenshot(background.name().toLowerCase());
        }
    }

    private static ModularUI stripes() {
        var root = new UIElement().layout(layout -> layout.widthPercent(100).heightPercent(100)
                .flexDirection(FlexDirection.ROW).justifyContent(AlignContent.CENTER));
        for (int i = 0; i < STRIPES; i++) {
            var color = i % 2 == 0 ? 0xFFFFFFFF : 0xFF000000;
            root.addChild(new UIElement().layout(layout -> layout.width(1).heightPercent(100))
                    .style(style -> style.background(new ColorRectTexture(color))));
        }
        return new ModularUI(UI.of(root));
    }

    private static ScreenBackground seen(TestContext ctx) {
        int darkest = 255, brightest = 0;
        try (var frame = FrameCapture.grab()) {
            var reach = (int) (STRIPES / 4 * ctx.mc().getWindow().getGuiScale());
            for (int x = frame.getWidth() / 2 - reach; x < frame.getWidth() / 2 + reach; x++) {
                var level = FastColor.ABGR32.red(frame.getPixelRGBA(x, frame.getHeight() / 4));
                darkest = Math.min(darkest, level);
                brightest = Math.max(brightest, level);
            }
        }
        ctx.log("the stripes are " + darkest + " and " + brightest);
        if (darkest == 0 && brightest == 255) return ScreenBackground.NONE;
        if (brightest - darkest < 10 && brightest < 120) return ScreenBackground.BLURRED;
        if (brightest - darkest > 40 && brightest < 120) return ScreenBackground.DIMMED;
        throw new AssertionError("No background looks like stripes of " + darkest + " and " + brightest);
    }

    private static int panel(TestContext ctx) {
        try (var frame = FrameCapture.grab()) {
            return frame.getPixelRGBA(frame.getWidth() / 2, frame.getHeight() / 2);
        }
    }

    private static void checkFrame(TestContext ctx) {
        if (!(ctx.screen() instanceof TestMenuScreen.FramedScreen screen)) return;
        ctx.check("vanilla's method called it", screen.calledByVanilla);
        var scale = ctx.mc().getWindow().getGuiScale();
        try (var frame = FrameCapture.grab()) {
            var pixel = frame.getPixelRGBA(
                    (int) ((screen.getGuiLeft() - TestMenuScreen.FramedScreen.FRAME_GAP + 0.5) * scale),
                    (int) ((screen.getGuiTop() - TestMenuScreen.FramedScreen.FRAME_GAP + 0.5) * scale));
            ctx.check("the frame", FastColor.ABGR32.fromArgb32(TestMenuScreen.FramedScreen.FRAME_COLOR) == pixel);
        }
    }
}
