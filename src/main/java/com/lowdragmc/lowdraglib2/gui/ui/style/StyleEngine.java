package com.lowdragmc.lowdraglib2.gui.ui.style;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import lombok.Getter;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class StyleEngine {
    public final ModularUI modularUI;
    public final List<Stylesheet> globalSheets = new CopyOnWriteArrayList<>();

    // runtime
    private final Set<UIElement> dirtyElements = ConcurrentHashMap.newKeySet();
    private final Set<StyleBag> queue = ConcurrentHashMap.newKeySet();
    private int styleEpoch = 0;
    @Getter
    private final Map<UIElement, Map<Stylesheet, List<StyleRule>>> elementStyleRules = new ConcurrentHashMap<>();

    public StyleEngine(ModularUI modularUI) {
        this.modularUI = modularUI;
        StylesheetManager.INSTANCE.registerEngine(this);
    }

    /** Called when the owning ModularUI is closed/disposed. */
    public void dispose() {
        StylesheetManager.INSTANCE.unregisterEngine(this);
    }

    /**
     * Schedule all registered elements for style re-matching.
     * Called after a resource pack reload so elements pick up updated stylesheet rules.
     */
    public void scheduleFullReload() {
        dirtyElements.addAll(modularUI.getAllElements());
    }

    public void addStylesheets(Stylesheet... stylesheets) {
        for (Stylesheet sheet : stylesheets) {
            addStylesheet(sheet);
        }
    }

    public void addStylesheets(List<Stylesheet> stylesheets) {
        stylesheets.forEach(this::addStylesheet);
    }

    public void addStylesheet(Stylesheet stylesheet) {
        globalSheets.add(stylesheet);
        for (UIElement element : modularUI.getAllElements()) {
            var rules = stylesheet.calculateValues(element);
            if (!rules.isEmpty()) {
                elementStyleRules.computeIfAbsent(element, e -> new ConcurrentHashMap<>()).put(stylesheet, rules);
                element.addStyleRules(rules, stylesheet.getOrigin());
            }
        }
    }

    public void removeStylesheet(Stylesheet sheet) {
        globalSheets.remove(sheet);
        for (var entry : elementStyleRules.entrySet()) {
            var rules = entry.getValue().remove(sheet);
            if (rules != null) {
                entry.getKey().removeStyleRules(rules, sheet.getOrigin());
            }
        }
    }

    public void clearAllStylesheets() {
        globalSheets.clear();
        for (var element : elementStyleRules.keySet()) {
            element.removeAllRules();
        }
        elementStyleRules.clear();
    }

    public void enqueue(StyleBag bag) {
        queue.add(bag);
    }

    public boolean inQueue(StyleBag bag) {
        return queue.contains(bag);
    }

    public boolean requireCalculate() {
        return !queue.isEmpty() || !dirtyElements.isEmpty();
    }

    public void remove(StyleBag bag) {
        queue.remove(bag);
    }

    public void calculateStyle() {
        dirtyElements.forEach(this::updateElementStyle);
        dirtyElements.clear();

        if (queue.isEmpty()) return;
        styleEpoch++;
        var bags = new ArrayList<>(queue);
        queue.clear();
        for (StyleBag bag : bags) {
            bag.compute(styleEpoch);
        }
    }

    public void onElementRegister(UIElement element) {
        enqueue(element.getStyleBag());
        // Apply global stylesheets
        for (var stylesheet : globalSheets) {
            var rules = stylesheet.calculateValues(element);
            if (!rules.isEmpty()) {
                elementStyleRules.computeIfAbsent(element, e -> new ConcurrentHashMap<>()).put(stylesheet, rules);
                element.addStyleRules(rules, stylesheet.getOrigin());
            }
        }
        // Apply local stylesheets from ancestors (including self)
        applyAncestorLocalStylesheets(element);
    }

    /**
     * Apply local stylesheets from this element and all its ancestors to the given element.
     */
    private void applyAncestorLocalStylesheets(UIElement element) {
        var ancestor = element;
        while (ancestor != null) {
            for (var sheet : ancestor.getLocalStylesheets()) {
                var rules = sheet.calculateValues(element);
                if (!rules.isEmpty()) {
                    elementStyleRules.computeIfAbsent(element, e -> new ConcurrentHashMap<>()).put(sheet, rules);
                    element.addStyleRules(rules, sheet.getOrigin());
                }
            }
            ancestor = ancestor.getParent();
        }
    }

    /**
     * Add a local stylesheet scoped to the given owner element's subtree.
     * The stylesheet will only be applied to the owner and its descendants.
     */
    public void addLocalStylesheet(UIElement owner, Stylesheet stylesheet) {
        forEachRegisteredDescendantAndSelf(owner, element -> {
            var rules = stylesheet.calculateValues(element);
            if (!rules.isEmpty()) {
                elementStyleRules.computeIfAbsent(element, e -> new ConcurrentHashMap<>()).put(stylesheet, rules);
                element.addStyleRules(rules, stylesheet.getOrigin());
            }
        });
    }

    /**
     * Remove a local stylesheet that was scoped to the given owner element's subtree.
     */
    public void removeLocalStylesheet(UIElement owner, Stylesheet stylesheet) {
        forEachRegisteredDescendantAndSelf(owner, element -> {
            var rulesMap = elementStyleRules.get(element);
            if (rulesMap != null) {
                var rules = rulesMap.remove(stylesheet);
                if (rules != null) {
                    element.removeStyleRules(rules, stylesheet.getOrigin());
                    if (rulesMap.isEmpty()) {
                        elementStyleRules.remove(element);
                    }
                }
            }
        });
    }

    private void forEachRegisteredDescendantAndSelf(UIElement root, Consumer<UIElement> action) {
        if (root.getModularUI() == modularUI) {
            action.accept(root);
            for (var child : root.getSafeChildren()) {
                forEachRegisteredDescendantAndSelf(child, action);
            }
        }
    }

    public void onElementUnregister(UIElement element) {
        if (elementStyleRules.containsKey(element)) {
            remove(element.getStyleBag());
            element.removeAllRules();
            elementStyleRules.remove(element);
        }
    }

    public void scheduleReloadElementStyles(UIElement element) {
        if (dirtyElements.contains(element)) return;
        dirtyElements.add(element);

        // 4. update children
        for (var child : element.getSafeChildren()) {
            scheduleReloadElementStyles(child);
        }
    }

    private void updateElementStyle(UIElement element) {
        if (element.getModularUI() != modularUI) return;
        var oldRulesMap = elementStyleRules.getOrDefault(element, Map.of());

        Map<Stylesheet, List<StyleRule>> newRulesMap = new HashMap<>();
        for (var stylesheet : globalSheets) {
            var rules = stylesheet.calculateValues(element);
            if (!rules.isEmpty()) {
                newRulesMap.put(stylesheet, rules);
            }
        }
        // Local stylesheets from ancestors (including self)
        var ancestor = element;
        while (ancestor != null) {
            for (var sheet : ancestor.getLocalStylesheets()) {
                var rules = sheet.calculateValues(element);
                if (!rules.isEmpty()) {
                    newRulesMap.put(sheet, rules);
                }
            }
            ancestor = ancestor.getParent();
        }

        // compared per sheet, since a sheet's origin decides the layer its rules are applied at
        if (oldRulesMap.equals(newRulesMap)) return;

        oldRulesMap.forEach((sheet, rules) -> element.removeStyleRules(rules, sheet.getOrigin()));
        if (newRulesMap.isEmpty()) {
            elementStyleRules.remove(element);
            return;
        }
        elementStyleRules.put(element, new ConcurrentHashMap<>(newRulesMap));
        newRulesMap.forEach((sheet, rules) -> element.addStyleRules(rules, sheet.getOrigin()));
        enqueue(element.getStyleBag());
    }
}