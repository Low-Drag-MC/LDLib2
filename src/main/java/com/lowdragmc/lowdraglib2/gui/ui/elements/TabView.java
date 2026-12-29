package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.SelectorConfigurator;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventListener;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.util.UISoundUtils;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.registry.AutoRegistry;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.utils.TagBuilder;
import dev.vfyjxf.taffy.style.FlexDirection;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.apache.commons.lang3.function.Consumers;
import org.appliedenergistics.yoga.YogaEdge;
import org.jetbrains.annotations.NotNull;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import org.jetbrains.annotations.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@Accessors(chain = true)
@KJSBindings
@LDLRegister(name = "tab-view", group = "container", registry = "ldlib2:ui_element")
public class TabView extends UIElement {
    public final UIElement tabHeaderContainer;
    public final ScrollerView tabScroller;
    public final UIElement tabContentContainer;
    @Getter
    private final BiMap<Tab, UIElement> tabContents = HashBiMap.create();
    @Setter
    private Consumer<Tab> onTabSelected = Consumers.nop();
    private final UIEventListener tabPressListener = event -> {
        if (event.button == 0 && event.currentElement instanceof Tab tab) {
            UISoundUtils.playButtonClickSound();
            selectTab(tab);
        }
    };
    // runtime
    @Nullable
    @Getter
    private Tab selectedTab = null;
    // oldest first: closing the selected tab goes back to the one selected before it
    private final List<Tab> selectionHistory = new ArrayList<>();

    public TabView() {
        getLayout().flexDirection(FlexDirection.COLUMN_REVERSE);

        this.tabHeaderContainer = new UIElement().setId("tab_header");
        this.tabHeaderContainer.addClass("__tab-view_tab_header_container__");
        this.tabScroller = new ScrollerView();
        this.tabScroller.addClass("__tab-view_tab_scroller__");
        this.tabContentContainer = new UIElement();
        this.tabContentContainer.addClass("__tab-view_tab_content_container__");

        this.tabHeaderContainer.layout(layout -> {
            layout.flexDirection(FlexDirection.ROW);
            layout.paddingHorizontal(3);
            layout.widthPercent(100);
        }).addChild(tabScroller);

        this.tabScroller.viewPort(viewPort -> viewPort.style(style -> style.backgroundTexture(IGuiTexture.EMPTY)).layout(layout -> layout.paddingAll(0)))
                .viewContainer(viewContainer -> viewContainer.layout(layout -> layout.flexDirection(FlexDirection.ROW)))
                .scrollerStyle(style -> style.mode(ScrollerMode.HORIZONTAL).horizontalScrollDisplay(ScrollDisplay.NEVER).adaptiveHeight(true))
                .layout(layout -> {
                    layout.widthPercent(100);
                    layout.marginBottom(-2);
                });

        this.tabContentContainer.layout(layout -> {
            layout.paddingAll(5);
            layout.flexGrow(1);
        }).style(style -> style.backgroundTexture(Sprites.BORDER_THICK_RT1));

        addChildren(tabContentContainer, tabHeaderContainer);
        internalSetup();
    }

    public TabView addTab(Tab tab, UIElement content) {
        return addTab(tab, content, -1);
    }

    public TabView addTab(Tab tab, UIElement content, int index) {
        if (index < 0) {
            index = tabContents.size() + 1 + index;
        }
        tab.addEventListener(UIEvents.MOUSE_DOWN, tabPressListener);
        content.setDisplay(false);
        tabScroller.addScrollViewChildAt(tab, clampIndex(index, tabScroller.viewContainer));
        tabContentContainer.addChildAt(content, clampIndex(index, tabContentContainer));
        tabContents.put(tab, content);
        tab.setTabView(this);
        if (selectedTab == null) {
            selectTab(tab);
        }
        return this;
    }

    /**
     * Where a tab's index lands in one particular container.
     *
     * <p>{@link #addTab} works out one index from how many tabs there are, then applies it to two
     * containers that need not hold the same number of children: a caller can move a header out of the
     * scroller to pin it above the ones that scroll. An index past the end is an exception rather than
     * an append, so it is brought back to the end here — and off the bottom, which nothing sensible
     * asks for but a negative {@code index} argument can still produce.
     */
    private static int clampIndex(int index, UIElement container) {
        return Math.max(0, Math.min(index, container.getChildren().size()));
    }

    public TabView removeTab(Tab tab) {
        if (!tabContents.containsKey(tab)) return this;
        if (tab.getTabView() == this) {
            tab.setTabView(null);
        }
        tab.removeEventListener(UIEvents.MOUSE_DOWN, tabPressListener);
        var content = tabContents.remove(tab);
        if (content != null) {
            // Not necessarily in the scroller: a header can have been moved elsewhere to pin it, so
            // fall back to detaching it from wherever it actually ended up.
            if (!tabScroller.removeScrollViewChild(tab)) {
                tab.removeSelf();
            }
            tabContentContainer.removeChild(content);
        }
        tab.setSelected(false);
        selectionHistory.remove(tab);
        if (selectedTab == tab) {
            selectedTab = null;
            var newTab = selectionHistory.reversed().stream().filter(tabContents::containsKey).findFirst()
                    .or(() -> tabContents.keySet().stream().findFirst()).orElse(null);
            if (newTab != null) {
                selectTab(newTab);
            }
        }
        return this;
    }

    public TabView clear() {
        tabContents.clear();
        selectionHistory.clear();
        tabScroller.clearAllScrollViewChildren();
        tabContentContainer.clearAllChildren();
        return this;
    }

    public TabView selectTab(Tab tab) {
        if (tab == selectedTab) {
            return this;
        }
        if (selectedTab != null) {
            selectedTab.setSelected(false);
            var content = tabContents.get(selectedTab);
            if (content != null) {
                content.setDisplay(false);
                content.removeClass("__tab_content_selected__");
            }
        }
        selectedTab = tab;
        selectionHistory.remove(tab);
        selectionHistory.add(tab);
        selectedTab.setSelected(true);
        var content = tabContents.get(selectedTab);
        if (content != null) {
            content.setDisplay(true);
            content.addClass("__tab_content_selected__");
        }
        if (tabScroller.hasScrollViewChild(tab)) tabScroller.scrollToChildDelayed(tab);
        onTabSelected.accept(selectedTab);
        return this;
    }

    public TabView tabHeaderContainer(Consumer<UIElement> style) {
        style.accept(tabHeaderContainer);
        return this;
    }

    public TabView tabScroller(Consumer<ScrollerView> style) {
        style.accept(tabScroller);
        return this;
    }

    public TabView tabContentContainer(Consumer<UIElement> style) {
        style.accept(tabContentContainer);
        return this;
    }

    /// Editor + Xml
    @Override
    public boolean canAddEditorChild(AutoRegistry.Holder<LDLRegister, UIElement, Supplier<UIElement>> holder) {
        return Tab.class.isAssignableFrom(holder.clazz());
    }

    @Override
    public void addEditorChild(UIElement child, int index) {
        if (child instanceof Tab tab) {
            addTab(tab, new UIElement(), index);
        }
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.@NotNull Provider provider) {
        var tagBuilder = TagBuilder.compound(super.serializeNBT(provider));
        tagBuilder.addList("tabs", listBuilder -> {
            for (var entry : tabContents.entrySet()) {
                var tab = entry.getKey();
                var content = entry.getValue();
                // check tab valid
                if (tab == null || !tabScroller.hasScrollViewChild(tab)) {
                    continue;
                }
                if (content == null || !tabContentContainer.hasChild(content)) {
                    continue;
                }
                // if valid, store their index for rebuild
                listBuilder.addCompound(compound -> compound
                        .add("tab", tab.getSiblingIndex())
                        .add("content", content.getSiblingIndex())
                );
            }
        });
        tagBuilder.add("selected", (selectedTab == null) ? -1 : selectedTab.getSiblingIndex());
        return tagBuilder.build();
    }

    @Override
    public void beforeDeserialize() {
        super.beforeDeserialize();
        if (!isRestoringOwnState()) {
            tabContents.clear();
            selectionHistory.clear();
        }
    }

    @Override
    public void deserializeNBT(HolderLookup.@NotNull Provider provider, CompoundTag tag) {
        super.deserializeNBT(provider, tag);
        var tabs = tag.getList("tabs", Tag.TAG_COMPOUND);
        var selectedIndex = tag.getInt("selected");
        if (isRestoringOwnState()) {
            var tabElements = tabScroller.viewContainer.getChildren();
            if (selectedIndex >= 0 && selectedIndex < tabElements.size() && tabElements.get(selectedIndex) instanceof Tab tab) {
                selectTab(tab);
            }
            return;
        }
        for (var i = 0; i < tabs.size(); i++) {
            var tabCompound = tabs.getCompound(i);
            var tabIndex = tabCompound.getInt("tab");
            var contentIndex = tabCompound.getInt("content");
            if (tabIndex < tabScroller.viewContainer.getChildren().size()) {
                var tab = tabScroller.viewContainer.getChildren().get(tabIndex);
                if (tab instanceof Tab tabElement) {
                    if (contentIndex < tabContentContainer.getChildren().size()) {
                        var content = tabContentContainer.getChildren().get(contentIndex);
                        tabContents.put(tabElement, content);
                        tabElement.setTabView(this);
                        tabElement.addEventListener(UIEvents.MOUSE_DOWN, tabPressListener);
                        content.setDisplay(false);
                        if (selectedIndex == i) {
                            selectTab(tabElement);
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void additionalConfigurators(ConfiguratorGroup father) {
        var selectedSelector = new SelectorConfigurator<>(
                "TabView.selected",
                () -> selectedTab == null ? -1 : selectedTab.getSiblingIndex(),
                index -> {
                    if (index == -1) {
                        index = tabContents.keySet().stream().filter(Objects::nonNull)
                                .map(UIElement::getSiblingIndex)
                                .mapToInt(Integer::intValue)
                                .min().orElse(-1);
                    }
                    if (index < 0) return;
                    var finalIndex = index;
                    tabContents.keySet().stream().filter(Objects::nonNull)
                            .filter(tab -> tab.getSiblingIndex() == finalIndex)
                            .findFirst().ifPresent(this::selectTab);
                }, -1, true,
                tabContents.keySet().stream().filter(Objects::nonNull)
                        .map(UIElement::getSiblingIndex)
                        .sorted(Integer::compareTo).toList(),
                index -> index < 0 ? "auto" : Integer.toString(index));
        selectedSelector.addEventListener(UIEvents.TICK, event -> {
           var tabs = tabContents.keySet().stream().filter(Objects::nonNull)
                   .map(UIElement::getSiblingIndex)
                   .sorted(Integer::compareTo).toList();
           if (!tabs.equals(selectedSelector.selector.getCandidates())) {
               selectedSelector.selector.setCandidates(tabs);
           }
        });
        father.addConfigurator(selectedSelector);
    }

    @Override
    protected void parseXmlChildElement(Element childElement) {
        if (childElement.getTagName().equals("tab")) {
            var tab = new Tab();
            tab.loadXml(childElement);
            addEditorChild(tab, -1);
            // also parse tab's container
            var nodes = childElement.getChildNodes();
            for (int i = 0; i < nodes.getLength(); i++) {
                var node = nodes.item(i);
                if (node.getNodeType() == Node.ELEMENT_NODE && node instanceof Element element) {
                    if (element.getTagName().equals("tab-content")) {
                        var content = getTabContents().get(tab);
                        if (content != null) {
                            content.loadXml(element);
                            break;
                        }
                    }
                }
            }
        }
    }
}
