package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Tab;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TabView;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;

import java.util.List;

/** The tab that is selected is on the screen, however many there are. */
@LDLRegisterClient(name = "tab_view_scroll", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class TabViewScrollScenario implements UIScenario {
    private static final int TABS = 12;

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("tab").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("tabs", ctx -> {
                    var tabs = new TabView();
                    tabs.layout(layout -> layout.width(200).height(120));
                    for (int i = 0; i < TABS; i++) add(tabs, i);
                    ctx.put("tabs", tabs);
                    return new ModularUI(UI.of(tabs), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("there are more than fit", ctx -> tabs(ctx).tabScroller.getContainerWidth() > tabs(ctx).tabScroller.viewPort.getContentWidth())
                .check("the first is seen", ctx -> isSeen(ctx, 0))
                .check("the last is not", ctx -> !isSeen(ctx, TABS - 1))
                .step("select the last", ctx -> tabs(ctx).selectTab(tab(ctx, TABS - 1))).frames(3)
                .check("it is seen", ctx -> isSeen(ctx, TABS - 1))
                .step("where it is", ctx -> ctx.put("at", ElementBounds.of(tab(ctx, TABS - 1)).x()))
                .step("select the one before", ctx -> tabs(ctx).selectTab(tab(ctx, TABS - 2))).frames(3)
                .check("which was seen: nothing moves", ctx -> ElementBounds.of(tab(ctx, TABS - 1)).x() == ctx.<Float>get("at"))
                .step("add one and select it at once", ctx -> tabs(ctx).selectTab(add(tabs(ctx), TABS))).frames(3)
                .check("it is seen too", ctx -> isSeen(ctx, TABS))
                .step("remove it", ctx -> tabs(ctx).removeTab(tab(ctx, TABS))).frames(3)
                .step("select the first", ctx -> tabs(ctx).selectTab(tab(ctx, 0))).frames(3)
                .check("back at the start", ctx -> isSeen(ctx, 0))
                .check("only its content is marked", ctx -> tabs(ctx).tabContentContainer.getChildren().stream()
                        .filter(content -> content.hasClass("__tab_content_selected__")).toList().equals(List.of(tabs(ctx).getTabContents().get(tab(ctx, 0)))))
                .teardown("close the screen", ctx -> ctx.mc().gui.setScreen(null));
    }

    private static Tab add(TabView tabs, int number) {
        var tab = new Tab().setText("tab " + number, false);
        tabs.addTab(tab, new UIElement());
        return tab;
    }

    private static TabView tabs(TestContext ctx) {
        return ctx.get("tabs");
    }

    private static Tab tab(TestContext ctx, int index) {
        return (Tab) tabs(ctx).tabScroller.viewContainer.getChildren().get(index);
    }

    private static boolean isSeen(TestContext ctx, int index) {
        ElementBounds tab = ElementBounds.of(tab(ctx, index)), room = ElementBounds.of(tabs(ctx).tabScroller.viewPort);
        return tab.width() > 0 && tab.x() >= room.x() - 1 && tab.right() <= room.right() + 1;
    }
}
