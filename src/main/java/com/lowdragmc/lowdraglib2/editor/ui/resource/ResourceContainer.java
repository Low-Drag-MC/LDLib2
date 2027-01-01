package com.lowdragmc.lowdraglib2.editor.ui.resource;

import com.lowdragmc.lowdraglib2.LDLib2Registries;
import com.lowdragmc.lowdraglib2.editor.resource.IResourcePath;
import com.lowdragmc.lowdraglib2.editor.resource.IResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.ResourceInstance;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.SplitView;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import lombok.Getter;
import lombok.Setter;
import com.mojang.logging.annotations.MethodsReturnNonnullByDefault;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ResourceContainer<T> extends UIElement {
    /** Behind the name of a provider, how many of its resources a search finds. */
    public static final String CLASS_MATCHES = "__resource-provider_matches__";
    public final SplitView.Horizontal splitView = new SplitView.Horizontal();
    public final ScrollerView providerList = new ScrollerView();
    public final UIElement providerContainer = new UIElement();
    public final ResourceInstance<T> resourceInstance;
    public final Editor editor;

    // runtime
    // keeps the display order of the providers, so that the first one is selected by default.
    private final Map<IResourceProvider<T>, UIElement> providerToggles = new java.util.LinkedHashMap<>();
    /** While something is searched for: how many each of the providers has of it. */
    private final Map<IResourceProvider<T>, Integer> matches = new HashMap<>();
    /** One of each provider that is never shown, as only its container knows what a search finds. */
    private final Map<IResourceProvider<T>, ResourceProviderContainer<T>> searchers = new HashMap<>();
    @Getter
    @Nullable
    private IResourceProvider<T> selectedProvider = null;
    /**
     * The container of the {@link #selectedProvider}, it is recreated whenever the selected provider changes.
     */
    @Getter
    @Nullable
    private ResourceProviderContainer<T> selectedProviderContainer = null;
    @Nullable @Setter
    private Consumer<T> onResourceSelect;

    public ResourceContainer(ResourceInstance<T> resourceInstance, Editor editor) {
        getLayout().flex(1);
        getLayout().heightPercent(100);
        getLayout().flexDirection(FlexDirection.ROW);

        this.resourceInstance = resourceInstance;
        this.editor = editor;
        addChildren(splitView.left(new UIElement().layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        }).addChildren(providerList.layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        }))).right(providerContainer.layout(layout -> {
            layout.heightPercent(100);
            layout.widthPercent(100);
        })).setPercentage(13));

        this.providerList.addEventListener(UIEvents.MOUSE_DOWN, this::onProviderListMouseDown);

        loadResource();
    }

    protected void onProviderListMouseDown(UIEvent event) {
        if (event.button == 1) {
            editor.openMenu(this, event.x, event.y, createMenu());
        }
    }

    protected TreeBuilder.Menu createMenu() {
        var menu = TreeBuilder.Menu.start();
        menu.branch("ldlib.gui.editor.menu.new", m -> {
            for (var type : LDLib2Registries.RESOURCE_PROVIDER_TYPES) {
                if (type.supportCustom()) {
                    m.leaf(type.getIcon(), type.getTypeName(), () -> type.onCreateCustom(this));
                }
            }
        });
        if (selectedProvider != null && selectedProvider.getType().supportCustom() &&
                resourceInstance.getCustomProviders().getOrDefault(selectedProvider.getType(), Collections.emptyList()).contains(selectedProvider)) {
            menu.leaf(Icons.REMOVE, "ldlib.gui.editor.menu.remove", () -> {
                Dialog.showCheckBox("ldlib.gui.resource.remove_provider", "editor.remove.confirm", result -> {
                    if (result) {
                        resourceInstance.removeCustomProvider(selectedProvider);
                        selectProvider(null);
                    }
                }).setConfirmOnEnter(false).show(editor);
            });
        }
        return menu;
    }

    public void loadResource() {
        var lastSelectedProvider = selectedProvider;
        selectedProvider = null;
        providerToggles.clear();
        searchers.clear();
        providerList.clearAllScrollViewChildren();
        providerContainer.clearAllChildren();

        // builtin
        resourceInstance.getBuiltinProviders().forEach((name, providers) -> addProviderToggles(providers));

        // split
        providerList.addScrollViewChild(new UIElement().layout(layout -> {
            layout.alignSelf(AlignItems.CENTER);
            layout.widthPercent(95);
            layout.height(1);
            layout.marginVertical(1);
        }).style(style -> style.backgroundTexture(ColorPattern.T_WHITE.rectTexture())));

        // custom
        resourceInstance.getCustomProviders().forEach((name, providers) -> addProviderToggles(providers));

        if (providerToggles.containsKey(lastSelectedProvider)) {
            selectProvider(lastSelectedProvider);
        } else if (!providerToggles.isEmpty()) {
            selectProvider(providerToggles.keySet().iterator().next());
        } else {
            selectProvider(null);
        }
    }

    private void addProviderToggles(List<IResourceProvider<T>> providers) {
        for (var provider : providers) {
            var toggle = new UIElement().layout(layout -> {
                layout.height(12);
                layout.widthPercent(100);
                layout.flexDirection(FlexDirection.ROW);
                layout.alignItems(AlignItems.CENTER);
                layout.paddingRight(2);
            }).addChildren(provider.createProviderToggle().layout(layout -> layout.flex(1)), new Label().textStyle(style -> style.adaptiveWidth(true)).setText(Component.empty())
                    .setDisplay(false).addClass(CLASS_MATCHES)).addEventListener(UIEvents.MOUSE_DOWN, event -> {
                if (event.button == 0) {
                    selectProvider(provider);
                }
            });
            providerList.addScrollViewChild(toggle);
            providerToggles.put(provider, toggle);
        }
    }

    public void selectProvider(@Nullable IResourceProvider<T> provider) {
        if (selectedProvider == provider) return;
        if (selectedProvider != null) {
            var oldToggle = providerToggles.get(selectedProvider);
            if (oldToggle != null) {
                oldToggle.style(style -> style.overlayTexture(IGuiTexture.EMPTY));
                oldToggle.removeClass("__selected__");
            }
        }
        providerContainer.clearAllChildren();
        var searchText = selectedProviderContainer == null ? "" : selectedProviderContainer.getSearchText();
        selectedProvider = provider;
        selectedProviderContainer = null;
        if (selectedProvider != null) {
            var toggle = providerToggles.get(selectedProvider);
            if (toggle != null) {
                // the same look the resource grid uses, so "what is selected" reads the same everywhere
                toggle.style(style -> style.overlayTexture(ResourceProviderContainer.defaultSelectedTexture()));
                toggle.addClass("__selected__");
            }
            var providerView = resourceInstance.resource.createResourceProviderContainer(selectedProvider);
            providerView.setEditor(editor);
            providerView.reloadResourceContainer();
            providerView.setOnSearch(this::countMatches);
            providerView.searchField.addEventListener(UIEvents.KEY_DOWN, event -> {
                if (event.keyCode != GLFW.GLFW_KEY_ENTER && event.keyCode != GLFW.GLFW_KEY_KP_ENTER) return;
                event.stopPropagation();
                selectNextMatch();
            });
            if (!searchText.isEmpty()) {
                providerView.setSearchText(searchText);
            }
            providerView.setOnResourceSelect(res -> {
                if (onResourceSelect != null) {
                    onResourceSelect.accept(res);
                }
            });
            providerContainer.addChild(providerView);
            selectedProviderContainer = providerView;
        }
    }

    private void countMatches(String text) {
        matches.clear();
        providerToggles.forEach((provider, toggle) -> {
            if (!text.isEmpty()) {
                matches.put(provider, searchers.computeIfAbsent(provider, resourceInstance.resource::createResourceProviderContainer).countMatches(text));
            }
            int found = matches.getOrDefault(provider, 0);
            toggle.style(style -> style.opacity(text.isEmpty() || found > 0 ? 1 : 0.4f));
            for (var child : toggle.getChildren()) {
                if (child.hasClass(CLASS_MATCHES)) ((Label) child.setDisplay(found > 0)).setText(Component.literal(Integer.toString(found)));
            }
        });
    }

    /** Goes on to the next provider that has something of what is searched for. */
    public void selectNextMatch() {
        var providers = List.copyOf(providerToggles.keySet());
        int from = providers.indexOf(selectedProvider);
        for (int i = 1; i < providers.size(); i++) {
            var next = providers.get((from + i) % providers.size());
            if (matches.getOrDefault(next, 0) == 0) continue;
            selectProvider(next);
            providerList.scrollToChildDelayed(providerToggles.get(next));
            if (selectedProviderContainer != null) selectedProviderContainer.searchField.focus();
            return;
        }
    }

    /**
     * Locates the given resource. It selects the provider holding the resource, scrolls the resource into the view and
     * selects it.
     *
     * @param path the path of the resource to locate.
     * @param notify whether the {@link #onResourceSelect} callback should be notified.
     * @return true if the resource was found and located.
     */
    public boolean locateResource(@Nullable IResourcePath path, boolean notify) {
        if (path == null) return false;
        for (var provider : providerToggles.keySet()) {
            if (provider.hasResource(path)) {
                return locateResource(provider, path, notify);
            }
        }
        return false;
    }

    /**
     * Locates the given resource of the given provider.
     *
     * @see #locateResource(IResourcePath, boolean)
     */
    public boolean locateResource(IResourceProvider<T> provider, IResourcePath path, boolean notify) {
        if (!providerToggles.containsKey(provider) || !provider.hasResource(path)) return false;
        selectProvider(provider);
        providerList.scrollToChildDelayed(providerToggles.get(provider));
        if (selectedProviderContainer != null) {
            selectedProviderContainer.locateResource(path, notify);
        }
        return true;
    }

    @Override
    public void screenTick() {
        super.screenTick();
        // check if the providers have changed
        boolean changed = (resourceInstance.getBuiltinProviders().values().stream().mapToInt(List::size).sum() +
                        resourceInstance.getCustomProviders().values().stream().mapToInt(List::size).sum()
                ) != providerToggles.size();
        if (!changed) {
            for (var provider : resourceInstance.getBuiltinProviders().values().stream().flatMap(List::stream).toList()) {
                if (!providerToggles.containsKey(provider)) {
                    changed = true;
                    break;
                }
            }
            for (var provider : resourceInstance.getCustomProviders().values().stream().flatMap(List::stream).toList()) {
                if (!providerToggles.containsKey(provider)) {
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            loadResource();
        }
    }
}
