package com.lowdragmc.lowdraglib2.gui.ui.style;

import com.google.common.collect.Sets;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class StyleEngine {
    public final ModularUI modularUI;
    public final List<Stylesheet> globalSheets = new CopyOnWriteArrayList<>();

    // runtime
    private final Set<UIElement> dirtyElements = ConcurrentHashMap.newKeySet();
    // dirty along with their descendants, which are only collected in calculateStyle: until then the tree may change
    private final Set<UIElement> dirtySubtrees = ConcurrentHashMap.newKeySet();
    // what each registered element was selected by when it last changed
    private final Map<UIElement, ClassId> elementClassIds = new ConcurrentHashMap<>();
    private final Set<UIElement> localStylesheetOwners = ConcurrentHashMap.newKeySet();
    // edits of a sheet up to this revision are matched, or will be by the next calculateStyle
    private int stylesheetRevision = Stylesheet.REVISIONS.get();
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
        stylesheetRevision = Stylesheet.REVISIONS.get();
        dirtyElements.addAll(modularUI.getAllElements());
    }

    private boolean anyStylesheet(Predicate<Stylesheet> predicate) {
        for (var sheet : globalSheets) {
            if (predicate.test(sheet)) return true;
        }
        for (var owner : localStylesheetOwners) {
            for (var sheet : owner.getLocalStylesheets()) {
                if (predicate.test(sheet)) return true;
            }
        }
        return false;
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
        // added twice, or attached to an element as well
        if (anyStylesheet(other -> other == sheet)) {
            scheduleFullReload();
        }
    }

    public void clearAllStylesheets() {
        globalSheets.clear();
        for (var element : elementStyleRules.keySet()) {
            element.removeAllRules();
        }
        elementStyleRules.clear();
        // local stylesheets are still attached, but their rules went with the others
        localStylesheetOwners.forEach(this::scheduleReloadElementStyles);
    }

    public void enqueue(StyleBag bag) {
        queue.add(bag);
    }

    public boolean inQueue(StyleBag bag) {
        return queue.contains(bag);
    }

    public boolean requireCalculate() {
        return !queue.isEmpty() || !dirtyElements.isEmpty() || !dirtySubtrees.isEmpty();
    }

    public void remove(StyleBag bag) {
        queue.remove(bag);
    }

    public void calculateStyle() {
        dirtySubtrees.forEach(this::addDirtySubtree);
        dirtySubtrees.clear();
        // a style listener may change the classes of any element while these are matched
        var elements = new ArrayList<>(dirtyElements);
        dirtyElements.clear();
        elements.forEach(this::updateElementStyle);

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
        elementClassIds.put(element, ClassId.of(element));
        if (!element.getLocalStylesheets().isEmpty()) {
            localStylesheetOwners.add(element);
        }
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
        localStylesheetOwners.add(owner);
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
        if (owner.getLocalStylesheets().isEmpty()) {
            localStylesheetOwners.remove(owner);
        }
        // a global sheet too, or attached to another element of the same branch
        if (anyStylesheet(other -> other == stylesheet)) {
            scheduleReloadElementStyles(owner);
        }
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
        elementClassIds.remove(element);
        localStylesheetOwners.remove(element);
    }

    /** Schedule an element and all its descendants for style re-matching. */
    public void scheduleReloadElementStyles(UIElement element) {
        dirtySubtrees.add(element);
    }

    private void addDirtySubtree(UIElement element) {
        dirtyElements.add(element);
        for (var child : element.getChildren()) {
            // the others are walked on their own
            if (!dirtySubtrees.contains(child)) {
                addDirtySubtree(child);
            }
        }
    }

    /**
     * Schedule an element whose classes or id changed for style re-matching. Its descendants are only
     * re-matched when a rule selects them by that change, as {@code .row:hover .icon} does.
     */
    public void onElementClassIdChanged(UIElement element) {
        // editing a sheet in place does not tell the engine, so its rules are picked up by the next change
        if (anyStylesheet(sheet -> sheet.revision > stylesheetRevision)) {
            scheduleFullReload();
        }
        var classId = ClassId.of(element);
        var previous = elementClassIds.replace(element, classId);
        if (previous == null) {
            scheduleReloadElementStyles(element);
            return;
        }
        var changed = classId.changedFrom(previous);
        if (anyStylesheet(sheet -> sheet.mayAffectDescendants(element, changed))) {
            scheduleReloadElementStyles(element);
        } else {
            dirtyElements.add(element);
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

    private record ClassId(Set<String> classes, @Nullable String id) {
        static ClassId of(UIElement element) {
            return new ClassId(new ObjectArraySet<>(element.getClasses()), element.getId());
        }

        Set<String> changedFrom(ClassId previous) {
            var names = new HashSet<>(Sets.symmetricDifference(classes, previous.classes));
            if (!Objects.equals(id, previous.id)) {
                names.add(id);
                names.add(previous.id);
            }
            return names;
        }
    }
}