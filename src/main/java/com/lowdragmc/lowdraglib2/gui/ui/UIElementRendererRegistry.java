package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.gui.ui.rendering.DelegatingUIElementRenderer;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;

import java.util.HashMap;
import java.util.Map;

public final class UIElementRendererRegistry {
    private static final UIElementRenderer<UIElement> DEFAULT_RENDERER = new UIElementRenderer<>() {
    };
    private static final Map<Class<?>, UIElementRenderer<?>> RENDERERS = new HashMap<>();
    private static final Map<Class<?>, UIElementRenderer<?>> RESOLVED_RENDERERS = new HashMap<>();
    private static final Map<Class<?>, Boolean> DRAWS_OWN_CONTENTS = new HashMap<>();
    private static int version;

    private UIElementRendererRegistry() {
    }

    public static <T extends UIElement> void register(Class<T> type, UIElementRenderer<? super T> renderer) {
        RENDERERS.put(type, renderer);
        RESOLVED_RENDERERS.clear();
        DRAWS_OWN_CONTENTS.clear();
        version++;
    }

    public static void clear() {
        RENDERERS.clear();
        RESOLVED_RENDERERS.clear();
        DRAWS_OWN_CONTENTS.clear();
        version++;
    }

    /** Moves whenever the renderers change. */
    static int version() {
        return version;
    }

    /**
     * Whether the renderer of {@code type} draws its contents its own way rather than as {@link UIElementRenderer}
     * does: then nothing is known about where its children are drawn, or whether it draws while culled.
     */
    static boolean drawsOwnContents(Class<? extends UIElement> type) {
        var known = DRAWS_OWN_CONTENTS.get(type);
        if (known == null) {
            known = declaresDrawContents(findRendererByType(type).getClass());
            DRAWS_OWN_CONTENTS.put(type, known);
        }
        return known;
    }

    private static boolean declaresDrawContents(Class<?> rendererType) {
        try {
            var declaring = rendererType.getMethod("drawContents", UIElement.class, IGUIContext.class).getDeclaringClass();
            return declaring != UIElementRenderer.class && declaring != DelegatingUIElementRenderer.class;
        } catch (NoSuchMethodException e) {
            return true;
        }
    }

    public static UIElementRenderer<UIElement> defaultRenderer() {
        return DEFAULT_RENDERER;
    }

    @SuppressWarnings("unchecked")
    public static <T extends UIElement> UIElementRenderer<? super T> findParentRendererByType(Class<? extends UIElement> type) {
        var current = type.getSuperclass();
        if (UIElement.class.isAssignableFrom(current)) {
            return findRendererByType((Class<? extends UIElement>) current);
        }
        return DEFAULT_RENDERER;
    }

    public static <T extends UIElement> UIElementRenderer<? super T> findRenderer(T element) {
        return findRendererByType(element.getClass());
    }

    @SuppressWarnings("unchecked")
    public static <T extends UIElement> UIElementRenderer<? super T> findRendererByType(Class<? extends T> type) {
        var resolved = RESOLVED_RENDERERS.get(type);
        if (resolved != null) {
            return (UIElementRenderer<? super T>) resolved;
        }
        Class<?> current = type;
        while (current != null && UIElement.class.isAssignableFrom(current)) {
            var renderer = RENDERERS.get(current);
            if (renderer != null) {
                RESOLVED_RENDERERS.put(type, renderer);
                return (UIElementRenderer<? super T>) renderer;
            }
            current = current.getSuperclass();
        }
        RESOLVED_RENDERERS.put(type, DEFAULT_RENDERER);
        return DEFAULT_RENDERER;
    }
}
