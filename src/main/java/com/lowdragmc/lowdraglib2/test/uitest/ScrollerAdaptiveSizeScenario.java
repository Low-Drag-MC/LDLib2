package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUIClientAccess;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Tab;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TabView;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;

import java.util.List;

/**
 * A {@link ScrollerView} that sizes itself to its content along one axis.
 *
 * <p>Three ways to get it wrong, one guarded against each way:
 * <ul>
 *   <li>Under a hidden ancestor it is 0x0, and deriving its chrome from that bakes a height with no
 *       padding into it for good — so it must not adapt then.</li>
 *   <li>Laid out empty and filled afterwards it is 0 along the adapted axis only, and refusing to
 *       adapt then left it 0 for good: the tab strip of a floated editor pane, built before its first
 *       tab, never appeared.</li>
 *   <li>A scroll bar that is hidden after the first layout still has its place in that layout, and
 *       counting it left a tab strip with more tabs than fit, like the debugger's, too high.</li>
 * </ul>
 */
@LDLRegisterClient(name = "scroller_adaptive_size", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class ScrollerAdaptiveSizeScenario implements UIScenario {

    private static final String EMPTY = "empty_scroller";
    private static final String HIDDEN_PARENT = "hidden_parent";
    private static final String HIDDEN = "hidden_scroller";
    private static final String AUTO = "auto_scroller";
    private static final String AUTO_ITEM = "auto_item";
    private static final String COLUMN = "column_scroller";
    private static final String COLUMN_ITEM = "column_item";
    private static final String BOTH = "both_scroller";
    private static final String NARROW_TABS = "narrow_tabs";
    private static final String WIDE_TABS = "wide_tabs";
    private static final String INSPECTED = "inspected_ui";
    private static final float ITEM_WIDTH = 40;
    private static final float ITEM_HEIGHT = 18;
    /** Padding gives a scroller height even when empty, which would hide the first failure. */
    private static final float PADDING = 2;

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("scroller", "layout").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("scrollers", ctx -> {
                    var empty = strip(0);
                    var hidden = strip(PADDING);
                    hidden.addScrollViewChild(item());
                    var hiddenParent = new UIElement().layout(layout -> layout.width(200)).addChild(hidden);
                    hiddenParent.setDisplay(false);
                    ctx.put(EMPTY, empty);
                    ctx.put(HIDDEN, hidden);
                    ctx.put(HIDDEN_PARENT, hiddenParent);
                    var root = new UIElement().layout(layout -> layout.width(220).height(120).gapAll(4))
                            .addChildren(empty, hiddenParent);
                    return new ModularUI(UI.of(root), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .frames(5)

                .group("one laid out empty grows when content arrives", g -> g
                        .check("it is laid out across, and empty", ctx -> scroller(ctx, EMPTY).getSizeWidth() > 0)
                        .step("add an item", ctx -> scroller(ctx, EMPTY).addScrollViewChild(item()))
                        .frames(5)
                        .check("it fits the item", ctx -> fits(scroller(ctx, EMPTY), 0)))

                .group("one under a hidden ancestor keeps its padding once shown", g -> g
                        .check("hidden, it is 0x0", ctx -> scroller(ctx, HIDDEN).getSizeWidth() == 0
                                && scroller(ctx, HIDDEN).getSizeHeight() == 0)
                        .step("show its parent", ctx -> ctx.<UIElement>get(HIDDEN_PARENT).setDisplay(true))
                        .frames(5)
                        .check("it fits the item and its padding", ctx -> fits(scroller(ctx, HIDDEN), PADDING)))
                .closeScreen();

        s.openModularUI("scroll bars", ctx -> {
                    var wide = item().layout(layout -> layout.width(300));
                    var auto = strip(0).scrollerStyle(style -> style.horizontalScrollDisplay(ScrollDisplay.AUTO));
                    auto.addScrollViewChild(wide);

                    var high = item().layout(layout -> layout.height(100));
                    var column = new ScrollerView();
                    column.viewPort(viewPort -> viewPort.layout(layout -> layout.paddingAll(0)))
                            .scrollerStyle(style -> style.mode(ScrollerMode.VERTICAL).adaptiveWidth(true))
                            .layout(layout -> layout.height(50));
                    column.addScrollViewChild(high);

                    var both = new ScrollerView();
                    both.scrollerStyle(style -> style.mode(ScrollerMode.BOTH).adaptiveWidth(true).adaptiveHeight(true));
                    both.addScrollViewChild(new UIElement().layout(layout -> layout.width(40.3f).height(18.7f).flexShrink(0)));

                    ctx.put(AUTO, auto);
                    ctx.put(AUTO_ITEM, wide);
                    ctx.put(COLUMN, column);
                    ctx.put(COLUMN_ITEM, high);
                    ctx.put(BOTH, both);
                    var root = new UIElement().layout(layout -> layout.width(220).height(180).gapAll(4).alignItems(AlignItems.FLEX_START))
                            .addChildren(auto, column, both);
                    return new ModularUI(UI.of(root), ctx.player());
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .frames(5)

                .group("a horizontal bar adds its height only while it is shown", g -> g
                        .check("it is shown, and fits below the item", ctx -> fitsWithBar(ctx, AUTO, true))
                        .step("make the item fit", ctx -> ctx.<UIElement>get(AUTO_ITEM).layout(layout -> layout.width(ITEM_WIDTH)))
                        .frames(5)
                        .check("it is hidden and leaves no gap", ctx -> fitsWithBar(ctx, AUTO, false))
                        .step("make the item too wide", ctx -> ctx.<UIElement>get(AUTO_ITEM).layout(layout -> layout.width(300)))
                        .frames(5)
                        .check("it is shown again, and the item is not cut off", ctx -> fitsWithBar(ctx, AUTO, true)))

                .group("a vertical bar adds its width only while it is shown", g -> g
                        .check("it is shown, and fits beside the item", ctx -> fitsWithBar(ctx, COLUMN, true))
                        .step("make the item fit", ctx -> ctx.<UIElement>get(COLUMN_ITEM).layout(layout -> layout.height(ITEM_HEIGHT)))
                        .frames(5)
                        .check("it is hidden and leaves no gap", ctx -> fitsWithBar(ctx, COLUMN, false))
                        .step("make the item too high", ctx -> ctx.<UIElement>get(COLUMN_ITEM).layout(layout -> layout.height(100)))
                        .frames(5)
                        .check("it is shown again, and the item is not cut off", ctx -> fitsWithBar(ctx, COLUMN, true)))

                .group("one that fits its content both ways needs no bars", g -> g
                        .check("both are hidden", ctx -> !scroller(ctx, BOTH).horizontalScroller.isDisplayed()
                                && !scroller(ctx, BOTH).verticalScroller.isDisplayed())
                        .check("it fits the item", ctx -> near(scroller(ctx, BOTH).viewPort.getContentWidth(), 40.3f)
                                && near(scroller(ctx, BOTH).viewPort.getContentHeight(), 18.7f)))
                .closeScreen();

        for (var theme : List.of(StylesheetManager.GDP, StylesheetManager.MC, StylesheetManager.MODERN)) {
            s.openModularUI("tabs in " + theme.getPath(), ctx -> {
                        var narrow = tabs(60);
                        var wide = tabs(200);
                        ctx.put(NARROW_TABS, narrow);
                        ctx.put(WIDE_TABS, wide);
                        var root = new UIElement()
                                .layout(layout -> layout.flexDirection(FlexDirection.ROW).width(270).height(90).gapAll(4))
                                .addChildren(narrow, wide);
                        return new ModularUI(UI.of(root, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(theme))), ctx.player());
                    })
                    .awaitScreen(ModularUIScreen.class)
                    .awaitModularUI()
                    .frames(5)
                    .group("a strip with more tabs than fit is as high as one they fit in", g -> g
                            .check("the narrow one overflows, the wide one does not", ctx ->
                                    overflows(ctx.<TabView>get(NARROW_TABS).tabScroller) && !overflows(ctx.<TabView>get(WIDE_TABS).tabScroller))
                            .check("the strips are as high as a tab", ctx ->
                                    isAsHighAsTabs(ctx.get(NARROW_TABS)) && isAsHighAsTabs(ctx.get(WIDE_TABS)))
                            .check("the headers are the same height", ctx ->
                                    near(ctx.<TabView>get(NARROW_TABS).tabHeaderContainer.getSizeHeight(),
                                            ctx.<TabView>get(WIDE_TABS).tabHeaderContainer.getSizeHeight())))
                    .step("open the debugger", ctx -> {
                        ctx.put(INSPECTED, ctx.requireUI());
                        ModularUIClientAccess.enableDebugger(ctx.requireUI(), true);
                    })
                    .frames(5)
                    .group("and so is the debugger's", g -> g
                            .check("its tabs overflow", ctx -> overflows(debuggerTabs(ctx).tabScroller))
                            .check("its strip is as high as a tab", ctx -> isAsHighAsTabs(debuggerTabs(ctx))))
                    .screenshot("debugger")
                    .step("close the debugger", ctx -> ModularUIClientAccess.enableDebugger(ctx.get(INSPECTED), false))
                    .closeScreen();
        }
    }

    /** Shaped like an editor pane's tab strip. */
    private static ScrollerView strip(float padding) {
        var scroller = new ScrollerView();
        scroller.viewPort(viewPort -> viewPort.layout(layout -> layout.paddingAll(0)))
                .scrollerStyle(style -> style.mode(ScrollerMode.HORIZONTAL)
                        .horizontalScrollDisplay(ScrollDisplay.NEVER).adaptiveHeight(true))
                .layout(layout -> layout.widthPercent(100).paddingAll(padding));
        return scroller;
    }

    private static UIElement item() {
        return new UIElement().layout(layout -> layout.width(ITEM_WIDTH).height(ITEM_HEIGHT).flexShrink(0));
    }

    private static TabView tabs(float width) {
        var tabs = new TabView();
        tabs.layout(layout -> layout.width(width).height(80));
        for (var name : List.of("inline", "computed", "local lss")) {
            tabs.addTab(new Tab().setText(name), new UIElement());
        }
        return tabs;
    }

    private static ScrollerView scroller(TestContext ctx, String key) {
        return ctx.get(key);
    }

    private static TabView debuggerTabs(TestContext ctx) {
        return ModularUIClientAccess.getUiDebugger(ctx.get(INSPECTED)).tabView;
    }

    private static boolean fits(ScrollerView scroller, float padding) {
        return near(scroller.getSizeHeight(), ITEM_HEIGHT + 2 * padding);
    }

    private static boolean fitsWithBar(TestContext ctx, String key, boolean shown) {
        var scroller = scroller(ctx, key);
        var vertical = key.equals(COLUMN);
        var bar = vertical ? scroller.verticalScroller : scroller.horizontalScroller;
        var barSize = vertical ? bar.getSizeWidth() : bar.getSizeHeight();
        var margin = vertical ? bar.getMarginLeft() + bar.getMarginRight() : bar.getMarginTop() + bar.getMarginBottom();
        var size = vertical ? scroller.getSizeWidth() : scroller.getSizeHeight();
        return bar.isDisplayed() == shown && shown == barSize > 0
                && near(size, (vertical ? ITEM_WIDTH : ITEM_HEIGHT) + barSize + margin);
    }

    private static boolean overflows(ScrollerView scroller) {
        return scroller.getContainerWidth() > scroller.viewPort.getContentWidth() + 1;
    }

    private static boolean isAsHighAsTabs(TabView tabs) {
        var tab = tabs.tabScroller.viewContainer.getChildren().getFirst();
        return tab.getSizeHeight() > 0 && near(tabs.tabScroller.getSizeHeight(), tab.getSizeHeight());
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) < 0.05f;
    }
}
