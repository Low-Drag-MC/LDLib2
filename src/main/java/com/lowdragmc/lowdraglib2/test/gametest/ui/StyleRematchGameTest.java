package com.lowdragmc.lowdraglib2.test.gametest.ui;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleRule;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A class or id change only re-matches the elements whose rules can depend on it. Whatever changed, the rules
 * and values every element ends up with must be those of matching the whole tree again.
 */
public final class StyleRematchGameTest {
    private static final String RULES_NAMING_AN_ANCESTOR_FOLLOW_IT = "style_rematch_rules_naming_an_ancestor_follow_it";
    private static final String DISABLED_ROWS_LOSE_THEIR_HOVER_RULE = "style_rematch_disabled_rows_lose_their_hover_rule";
    private static final String REMOVED_ELEMENTS_ARE_LET_GO_OF = "style_rematch_removed_elements_are_let_go_of";
    private static final String ELEMENTS_ADDED_AGAIN_TRANSITION_FROM_WHAT_THEY_HAD = "style_rematch_elements_added_again_transition_from_what_they_had";
    private static final String RULES_OF_SHEETS_COMING_AND_GOING_FOLLOW_ANCESTORS = "style_rematch_rules_of_sheets_coming_and_going_follow_ancestors";
    private static final String ADDING_A_SHEET_IN_USE_KEEPS_NO_OLD_VALUES = "style_rematch_adding_a_sheet_in_use_keeps_no_old_values";
    private static final String EDITS_OF_A_SHEET_REACH_EVERY_UI_USING_IT = "style_rematch_edits_of_a_sheet_reach_every_ui_using_it";
    private static final String ONLY_ELEMENTS_A_RULE_COULD_REACH_ARE_MATCHED_AGAIN = "style_rematch_only_elements_a_rule_could_reach_are_matched_again";
    private static final String CHANGES_BEFORE_THE_NEXT_CALCULATION_ADD_UP = "style_rematch_changes_before_the_next_calculation_add_up";
    private static final String UNANNOUNCED_SELECTOR_CHANGES_ARE_MATCHED = "style_rematch_unannounced_selector_changes_are_matched";
    private static final String RANDOM_CHANGES_MATCH_A_FULL_REMATCH = "style_rematch_random_changes_match_a_full_rematch";

    private StyleRematchGameTest() {
    }

    static void registerFunctions() {
        UIGameTests.registerFunction(RULES_NAMING_AN_ANCESTOR_FOLLOW_IT, StyleRematchGameTest::rulesNamingAnAncestorFollowIt);
        UIGameTests.registerFunction(DISABLED_ROWS_LOSE_THEIR_HOVER_RULE, StyleRematchGameTest::disabledRowsLoseTheirHoverRule);
        UIGameTests.registerFunction(REMOVED_ELEMENTS_ARE_LET_GO_OF, StyleRematchGameTest::removedElementsAreLetGoOf);
        UIGameTests.registerFunction(ELEMENTS_ADDED_AGAIN_TRANSITION_FROM_WHAT_THEY_HAD, StyleRematchGameTest::elementsAddedAgainTransitionFromWhatTheyHad);
        UIGameTests.registerFunction(RULES_OF_SHEETS_COMING_AND_GOING_FOLLOW_ANCESTORS, StyleRematchGameTest::rulesOfSheetsComingAndGoingFollowAncestors);
        UIGameTests.registerFunction(ADDING_A_SHEET_IN_USE_KEEPS_NO_OLD_VALUES, StyleRematchGameTest::addingASheetInUseKeepsNoOldValues);
        UIGameTests.registerFunction(EDITS_OF_A_SHEET_REACH_EVERY_UI_USING_IT, StyleRematchGameTest::editsOfASheetReachEveryUIUsingIt);
        UIGameTests.registerFunction(ONLY_ELEMENTS_A_RULE_COULD_REACH_ARE_MATCHED_AGAIN, StyleRematchGameTest::onlyElementsARuleCouldReachAreMatchedAgain);
        UIGameTests.registerFunction(CHANGES_BEFORE_THE_NEXT_CALCULATION_ADD_UP, StyleRematchGameTest::changesBeforeTheNextCalculationAddUp);
        UIGameTests.registerFunction(UNANNOUNCED_SELECTOR_CHANGES_ARE_MATCHED, StyleRematchGameTest::unannouncedSelectorChangesAreMatched);
        UIGameTests.registerFunction(RANDOM_CHANGES_MATCH_A_FULL_REMATCH, StyleRematchGameTest::randomChangesMatchAFullRematch);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = UIGameTests.defaultTestData(environment, "empty");
        UIGameTests.registerFunctionTest(event, RULES_NAMING_AN_ANCESTOR_FOLLOW_IT, UIGameTests.functionKey(RULES_NAMING_AN_ANCESTOR_FOLLOW_IT), testData);
        UIGameTests.registerFunctionTest(event, DISABLED_ROWS_LOSE_THEIR_HOVER_RULE, UIGameTests.functionKey(DISABLED_ROWS_LOSE_THEIR_HOVER_RULE), testData);
        UIGameTests.registerFunctionTest(event, REMOVED_ELEMENTS_ARE_LET_GO_OF, UIGameTests.functionKey(REMOVED_ELEMENTS_ARE_LET_GO_OF), testData);
        UIGameTests.registerFunctionTest(event, ELEMENTS_ADDED_AGAIN_TRANSITION_FROM_WHAT_THEY_HAD, UIGameTests.functionKey(ELEMENTS_ADDED_AGAIN_TRANSITION_FROM_WHAT_THEY_HAD), testData);
        UIGameTests.registerFunctionTest(event, RULES_OF_SHEETS_COMING_AND_GOING_FOLLOW_ANCESTORS, UIGameTests.functionKey(RULES_OF_SHEETS_COMING_AND_GOING_FOLLOW_ANCESTORS), testData);
        UIGameTests.registerFunctionTest(event, ADDING_A_SHEET_IN_USE_KEEPS_NO_OLD_VALUES, UIGameTests.functionKey(ADDING_A_SHEET_IN_USE_KEEPS_NO_OLD_VALUES), testData);
        UIGameTests.registerFunctionTest(event, EDITS_OF_A_SHEET_REACH_EVERY_UI_USING_IT, UIGameTests.functionKey(EDITS_OF_A_SHEET_REACH_EVERY_UI_USING_IT), testData);
        UIGameTests.registerFunctionTest(event, ONLY_ELEMENTS_A_RULE_COULD_REACH_ARE_MATCHED_AGAIN, UIGameTests.functionKey(ONLY_ELEMENTS_A_RULE_COULD_REACH_ARE_MATCHED_AGAIN), testData);
        UIGameTests.registerFunctionTest(event, CHANGES_BEFORE_THE_NEXT_CALCULATION_ADD_UP, UIGameTests.functionKey(CHANGES_BEFORE_THE_NEXT_CALCULATION_ADD_UP), testData);
        UIGameTests.registerFunctionTest(event, UNANNOUNCED_SELECTOR_CHANGES_ARE_MATCHED, UIGameTests.functionKey(UNANNOUNCED_SELECTOR_CHANGES_ARE_MATCHED), testData);
        UIGameTests.registerFunctionTest(event, RANDOM_CHANGES_MATCH_A_FULL_REMATCH, UIGameTests.functionKey(RANDOM_CHANGES_MATCH_A_FULL_REMATCH), testData);
    }

    private static final String HOVERED = "__hovered__";
    private static final List<Property<?>> PROPERTIES = List.of(PropertyRegistry.Z_INDEX, PropertyRegistry.FONT_SIZE);

    private static ModularUI attach(UIElement root) {
        var mui = new ModularUI(UI.of(root), null);
        mui.setMenu(null);
        return mui;
    }

    // the element only hands its local sheets to the engine on the client
    private static void attachSheet(UIElement owner, Stylesheet sheet) {
        if (owner.getLocalStylesheets().contains(sheet)) return;
        owner.addLocalStylesheet(sheet);
        owner.getModularUI().getStyleEngine().addLocalStylesheet(owner, sheet);
    }

    private static void detachSheet(UIElement owner, Stylesheet sheet) {
        owner.removeLocalStylesheet(sheet);
        owner.getModularUI().getStyleEngine().removeLocalStylesheet(owner, sheet);
    }

    private static void calculate(ModularUI mui) {
        while (mui.getStyleEngine().requireCalculate()) {
            mui.getStyleEngine().calculateStyle();
        }
    }

    /** Describes the first element whose rules or values are not those of a full re-match, or null if none. */
    @Nullable
    private static String findStale(ModularUI mui) {
        calculate(mui);
        var engine = mui.getStyleEngine();
        for (var element : mui.getAllElements()) {
            var expected = new HashMap<Stylesheet, Set<StyleRule>>();
            engine.globalSheets.forEach(sheet -> expected.put(sheet, match(sheet, element)));
            for (var ancestor = element; ancestor != null; ancestor = ancestor.getParent()) {
                ancestor.getLocalStylesheets().forEach(sheet -> expected.put(sheet, match(sheet, element)));
            }
            expected.values().removeIf(Set::isEmpty);

            var actual = new HashMap<Stylesheet, Set<StyleRule>>();
            engine.getElementStyleRules().getOrDefault(element, Map.of()).forEach((sheet, rules) -> {
                if (!rules.isEmpty()) actual.put(sheet, new HashSet<>(rules));
            });
            if (!actual.equals(expected)) {
                return describe(element) + " has the rules " + selectors(actual) + " instead of " + selectors(expected);
            }
            for (var property : PROPERTIES) {
                var value = element.getStyleBag().getComputed(property);
                var expectedValue = cascade(expected, property);
                if (!Objects.equals(value, expectedValue)) {
                    return "%s has %s %s instead of %s".formatted(describe(element), property, value, expectedValue);
                }
            }
        }
        return null;
    }

    private static Set<StyleRule> match(Stylesheet sheet, UIElement element) {
        var rules = new HashSet<StyleRule>();
        for (var rule : sheet.rules) {
            if (rule.matches(element)) rules.add(rule);
        }
        return rules;
    }

    @Nullable
    private static Object cascade(Map<Stylesheet, Set<StyleRule>> matched, Property<?> property) {
        record Candidate(StyleOrigin origin, StyleRule rule) {}
        return matched.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream().map(rule -> new Candidate(entry.getKey().getOrigin(), rule)))
                .filter(candidate -> candidate.rule.getProperty(property) != null)
                .max(Comparator.<Candidate>comparingInt(candidate -> candidate.origin.priority)
                        .thenComparingInt(candidate -> candidate.rule.getSpecificity())
                        .thenComparingInt(candidate -> candidate.rule.sourceOrder))
                .map(candidate -> (Object) candidate.rule.getProperty(property).compute())
                .orElse(null);
    }

    private static String describe(UIElement element) {
        var path = new StringBuilder();
        for (var part : element.getStructurePath()) {
            path.append(" > ").append(part.getClasses()).append('#').append(part.getId());
        }
        return path.toString();
    }

    private static List<String> selectors(Map<Stylesheet, Set<StyleRule>> rules) {
        return rules.values().stream().flatMap(Set::stream).map(rule -> rule.matcher.toString()).sorted().toList();
    }

    private static boolean expectFresh(GameTestHelper helper, ModularUI mui, String when) {
        var stale = findStale(mui);
        if (stale == null) return true;
        helper.fail(when + ": " + stale);
        return false;
    }

    private static boolean expectZ(GameTestHelper helper, ModularUI mui, UIElement element, @Nullable Integer expected,
                                   String when) {
        if (!expectFresh(helper, mui, when)) return false;
        var actual = element.getStyleBag().getComputed(PropertyRegistry.Z_INDEX);
        if (Objects.equals(actual, expected)) return true;
        helper.fail(when + ": expected z-index " + expected + ", got " + actual);
        return false;
    }

    public static void rulesNamingAnAncestorFollowIt(GameTestHelper helper) {
        // selector -> whether it matches the icon while the row is hovered; it must not otherwise
        var selectors = List.of(
                Map.entry(".row:hover .icon", true),
                Map.entry(".row.__hovered__ .icon", true),
                Map.entry("element:hover > .cell > .icon", true),
                Map.entry("element > .row:hover .icon", true),
                Map.entry("*:hover .icon", true),
                Map.entry("#row:hover .cell .icon", true),
                Map.entry(".row:hover element", true),
                Map.entry(":hover .icon", true),
                Map.entry(".row:not(:hover) .icon", false),
                Map.entry(":not(:hover) > .cell .icon", false),
                Map.entry(".icon:not(:hover .icon)", false),
                Map.entry(".row:not(.__hovered__) .icon", false),
                Map.entry(".row:not(element.__hovered__) > .cell .icon", false),
                Map.entry(".icon:not(.row:hover .icon)", false),
                Map.entry(".cell:not(.__hovered__ .cell) .icon", false));
        for (var entry : selectors) {
            var icon = new UIElement().addClass("icon");
            var row = new UIElement().setId("row").addClass("row").addChild(new UIElement().addClass("cell").addChild(icon));
            var mui = attach(new UIElement().addChildren(row, new UIElement().addClass("row")));
            mui.getStyleEngine().addStylesheet(Stylesheet.parse(entry.getKey() + " { z-index: 5; }"));
            for (int i = 0; i < 2; i++) {
                if (!expectZ(helper, mui, icon, entry.getValue() ? null : 5, entry.getKey() + ", not hovered")) return;
                row.addClass(HOVERED);
                if (!expectZ(helper, mui, icon, entry.getValue() ? 5 : null, entry.getKey() + ", hovered")) return;
                row.removeClass(HOVERED);
            }
        }
        helper.succeed();
    }

    public static void disabledRowsLoseTheirHoverRule(GameTestHelper helper) {
        var icon = new UIElement().addClass("icon");
        var row = new UIElement().addClass("row").addChild(icon);
        var mui = attach(new UIElement().addClass("group").addChild(row));
        mui.getStyleEngine().addStylesheet(Stylesheet.parse("""
                .group > .row:hovered:not(:disabled) { z-index: 1; }
                .row:not(:disabled) .icon { z-index: 2; }
                """));
        row.addClass(HOVERED);
        for (int i = 0; i < 2; i++) {
            row.setActive(true);
            if (!expectZ(helper, mui, row, 1, "the row, active")) return;
            if (!expectZ(helper, mui, icon, 2, "in the row, active")) return;
            row.setActive(false);
            if (!expectZ(helper, mui, row, null, "the row, disabled")) return;
            if (!expectZ(helper, mui, icon, null, "in the row, disabled")) return;
        }
        helper.succeed();
    }

    public static void removedElementsAreLetGoOf(GameTestHelper helper) {
        // nothing calculates styles on a server, so whatever waits for it there is kept until the menu closes
        Map<String, Consumer<UIElement>> changes = Map.of(
                "unchanged", row -> {},
                "with a class added", row -> row.addClass("b"),
                "with a class of its descendants' rules added", row -> row.addClass(HOVERED),
                "with a value set", row -> row.getStyle().zIndex(5),
                "with a listener adding a class while it is removed",
                row -> row.addEventListener(UIEvents.STYLE_CHANGED, event -> row.addClass("b")));
        for (var styled : List.of(true, false)) {
            for (var change : changes.entrySet()) {
                var row = new UIElement().addClass(styled ? "row" : "plain").addChild(new UIElement().addClass("icon"));
                var mui = attach(new UIElement().addChild(row));
                var engine = mui.getStyleEngine();
                engine.addStylesheet(Stylesheet.parse("""
                        .row { z-index: 1; }
                        .row .icon { z-index: 2; }
                        :hover .icon { z-index: 3; }
                        """));
                calculate(mui);
                change.getValue().accept(row);
                row.getParent().removeChild(row);
                if (engine.requireCalculate() || engine.getElementStyleRules().containsKey(row)) {
                    helper.fail("a " + (styled ? "styled" : "plain") + " row removed " + change.getKey() + " is still held");
                    return;
                }
            }
        }
        helper.succeed();
    }

    public static void elementsAddedAgainTransitionFromWhatTheyHad(GameTestHelper helper) {
        var row = new UIElement().addClass("row");
        var other = new UIElement().addClass("other");
        var mui = attach(new UIElement().addChildren(row, other));
        var root = mui.ui.rootElement;
        mui.getStyleEngine().addStylesheet(Stylesheet.parse("""
                .row { opacity: 0.25; transition: opacity 1; }
                .other .row { opacity: 0.75; }
                """));
        calculate(mui);
        if (!expectOpacity(helper, row, 0.25f, 0.25f, "at first")) return;

        root.removeChild(row);
        root.addChild(row);
        calculate(mui);
        if (!expectOpacity(helper, row, 0.25f, 0.25f, "added again in the same frame")) return;

        root.removeChild(row);
        calculate(mui);
        root.addChild(row);
        calculate(mui);
        if (!expectOpacity(helper, row, 0.25f, 0.25f, "added again in a later frame")) return;

        root.removeChild(row);
        other.addChild(row);
        calculate(mui);
        if (!expectOpacity(helper, row, 0.25f, 0.75f, "added elsewhere in the same frame")) return;
        helper.succeed();
    }

    private static boolean expectOpacity(GameTestHelper helper, UIElement element, float shown, float target, String when) {
        var bag = element.getStyleBag();
        var actual = List.of(bag.getComputed(PropertyRegistry.OPACITY), bag.computeCandidate(PropertyRegistry.OPACITY));
        if (actual.equals(List.of(shown, target))) return true;
        helper.fail(when + ": expected opacity " + shown + " on its way to " + target + ", got " + actual);
        return false;
    }

    public static void rulesOfSheetsComingAndGoingFollowAncestors(GameTestHelper helper) {
        var icon = new UIElement().addClass("icon");
        var cell = new UIElement().addClass("cell").addChild(icon);
        var row = new UIElement().addClass("row").addChild(cell);
        var mui = attach(new UIElement().addChild(row));
        var engine = mui.getStyleEngine();
        engine.addStylesheet(Stylesheet.parse(".icon { z-index: 1; }"));
        row.addClass(HOVERED);
        if (!expectZ(helper, mui, icon, 1, "no rule names the row yet")) return;

        // the row is outside the element the sheet is attached to, but its rules still look at it
        var local = Stylesheet.parse(".row:hover .icon { z-index: 2; }");
        attachSheet(cell, local);
        if (!expectZ(helper, mui, icon, 2, "with a local sheet")) return;
        row.removeClass(HOVERED);
        if (!expectZ(helper, mui, icon, 1, "local sheet, not hovered")) return;
        var added = new UIElement().addClass("icon");
        cell.addChild(added);
        row.addClass(HOVERED);
        if (!expectZ(helper, mui, added, 2, "local sheet, an icon added later")) return;
        engine.clearAllStylesheets();
        if (!expectZ(helper, mui, icon, 2, "a local sheet stays attached when the global ones are cleared")) return;
        engine.addStylesheet(local);
        engine.removeStylesheet(local);
        if (!expectZ(helper, mui, icon, 2, "still attached after it was a global sheet as well")) return;
        detachSheet(cell, local);
        if (!expectZ(helper, mui, icon, null, "without it")) return;

        var global = Stylesheet.parse(".row:hover .icon { z-index: 3; }");
        engine.addStylesheet(global);
        if (!expectZ(helper, mui, icon, 3, "a sheet added later")) return;
        row.removeClass(HOVERED);
        if (!expectZ(helper, mui, icon, null, "a sheet added later, not hovered")) return;

        // edits do not tell the engine: the next class change picks them up
        var rule = Stylesheet.parse(".row.open .icon { z-index: 4; }").rules.getFirst();
        global.addRule(rule);
        row.addClass("open");
        if (!expectZ(helper, mui, icon, 4, "a rule added in place")) return;
        global.removeRule(rule);
        engine.modularUI.ui.rootElement.addClass("other");
        if (!expectZ(helper, mui, icon, null, "a rule removed in place")) return;
        helper.succeed();
    }

    public static void addingASheetInUseKeepsNoOldValues(GameTestHelper helper) {
        var element = new UIElement();
        var mui = attach(new UIElement().addChild(element));
        var sheet = Stylesheet.parse("""
                .new { z-index: 1; }
                .old { z-index: 2; }
                """);
        mui.getStyleEngine().addStylesheet(sheet);

        element.setClasses("old");
        if (!expectZ(helper, mui, element, 2, "at first")) return;
        element.setClasses("new");
        mui.getStyleEngine().addStylesheet(sheet);
        if (!expectZ(helper, mui, element, 1, "added again")) return;

        element.setClasses("old");
        if (!expectZ(helper, mui, element, 2, "changed back")) return;
        element.setClasses("new");
        attachSheet(element, sheet);
        if (!expectZ(helper, mui, element, 1, "attached to the element as well")) return;

        // no class changes any more, so nothing else would match the element again
        sheet.clear();
        mui.getStyleEngine().addStylesheet(sheet);
        if (!expectZ(helper, mui, element, null, "added again with no rules left")) return;
        helper.succeed();
    }

    public static void editsOfASheetReachEveryUIUsingIt(GameTestHelper helper) {
        var sheet = Stylesheet.parse(".a { z-index: 1; }");
        var uis = new ArrayList<ModularUI>();
        for (int i = 0; i < 2; i++) {
            var mui = attach(new UIElement().addChild(new UIElement().addClass("a")));
            mui.getStyleEngine().addStylesheet(sheet);
            calculate(mui);
            uis.add(mui);
        }
        sheet.merge(Stylesheet.parse(".a { z-index: 2; }"));
        uis.getFirst().ui.rootElement.addClass("other");
        uis.getLast().getStyleEngine().scheduleFullReload();
        for (var mui : uis) {
            if (!expectZ(helper, mui, mui.ui.rootElement.getChildren().getFirst(), 2, "edited")) return;
        }
        helper.succeed();
    }

    public static void onlyElementsARuleCouldReachAreMatchedAgain(GameTestHelper helper) {
        // an id is read each time an element is matched against a sheet
        var matched = new int[1];
        var icon = new UIElement() {
            @Override
            public String getId() {
                matched[0]++;
                return super.getId();
            }
        };
        icon.addClass("icon");
        var row = new UIElement().addClass("row").addChild(icon);
        var mui = attach(new UIElement().addChild(row));
        mui.getStyleEngine().addStylesheet(Stylesheet.parse("""
                .row:hover { z-index: 1; }
                .icon:hover { z-index: 2; }
                .other:hover .icon { z-index: 3; }
                """));
        calculate(mui);

        matched[0] = 0;
        row.addClass(HOVERED);
        calculate(mui);
        if (matched[0] > 0) {
            helper.fail("matched again though no rule of it names the row");
            return;
        }
        mui.getStyleEngine().addStylesheet(Stylesheet.parse(".row:hover .icon { z-index: 4; }"));
        calculate(mui);
        matched[0] = 0;
        row.removeClass(HOVERED);
        calculate(mui);
        if (matched[0] == 0) {
            helper.fail("not matched again though a rule of it names the row");
            return;
        }
        helper.succeed();
    }

    public static void changesBeforeTheNextCalculationAddUp(GameTestHelper helper) {
        var row = new UIElement().addClass("row");
        var other = new UIElement();
        var mui = attach(new UIElement().addChildren(row, other));
        mui.getStyleEngine().addStylesheet(Stylesheet.parse("""
                .row:hover .icon { z-index: 1; }
                .late { z-index: 2; }
                """));
        calculate(mui);

        // matched while the row is hovered, which it no longer is by the time styles are calculated
        var icon = new UIElement().addClass("icon");
        row.addClass(HOVERED);
        row.addChild(icon);
        row.removeClass(HOVERED);
        if (!expectZ(helper, mui, icon, null, "added while hovered")) return;

        row.addClass(HOVERED);
        other.addChild(icon);
        if (!expectZ(helper, mui, icon, null, "moved out of the row")) return;
        row.addChild(icon);
        if (!expectZ(helper, mui, icon, 1, "moved back in")) return;

        // many, since whether one is reached anyway depends on the order elements are matched in
        for (int i = 0; i < 40; i++) {
            other.addChild(new UIElement());
        }
        calculate(mui);
        row.addEventListener(UIEvents.STYLE_CHANGED, event -> other.getChildren().forEach(child -> child.addClass("late")));
        row.addClass("late");
        for (var child : other.getChildren()) {
            if (!expectZ(helper, mui, child, 2, "a class added by a style listener")) return;
        }
        helper.succeed();
    }

    public static void unannouncedSelectorChangesAreMatched(GameTestHelper helper) {
        var icon = new UIElement().addClass("icon");
        var row = new UIElement().addClass("row").addChild(icon);
        var mui = attach(new UIElement().addChild(row));
        mui.getStyleEngine().addStylesheet(Stylesheet.parse("""
                .row .icon { z-index: 1; }
                #named .icon { z-index: 2; }
                *:internal .icon { z-index: 3; }
                """));
        var saved = row.snapshotOwnState();
        if (!expectZ(helper, mui, icon, 1, "at first")) return;
        row.setId("named");
        if (!expectZ(helper, mui, icon, 2, "named")) return;
        row.setId("").setClasses();
        if (!expectZ(helper, mui, icon, null, "without id and class")) return;
        // restores the class without addClass
        row.restoreOwnState(saved);
        if (!expectZ(helper, mui, icon, 1, "restored")) return;
        row.setClasses();
        if (!expectZ(helper, mui, icon, null, "without the class")) return;
        row.markAsInternal();
        if (!expectZ(helper, mui, icon, 3, "internal")) return;
        helper.succeed();
    }

    public static void randomChangesMatchAFullRematch(GameTestHelper helper) {
        for (int seed = 0; seed < 300; seed++) {
            var failure = new RandomChanges(seed).run(40);
            if (failure != null) {
                helper.fail("seed " + seed + ", " + failure);
                return;
            }
        }
        helper.succeed();
    }

    /** Random trees and sheets, with a few random changes of both between one calculation and the next. */
    private static final class RandomChanges {
        private static final String[] CLASSES = {"a", "b", "c", HOVERED, "__on__"};
        private static final String[] IDS = {"", "x", "y"};

        private final Random random;
        private final ModularUI mui;
        private final List<Stylesheet> sheets = new ArrayList<>();
        private final List<String> changes = new ArrayList<>();
        private int nextValue = 1;

        RandomChanges(int seed) {
            random = new Random(seed);
            for (int i = 0; i < 4; i++) {
                sheets.add(new Stylesheet(randomRules(), chance(4) ? StyleOrigin.USER : StyleOrigin.STYLESHEET));
            }
            mui = attach(randomTree(4));
            mui.getStyleEngine().addStylesheet(sheets.getFirst());
        }

        @Nullable
        String run(int calculations) {
            for (int i = 0; i < calculations; i++) {
                changes.clear();
                for (int j = random.nextInt(4); j >= 0; j--) {
                    change();
                }
                var stale = findStale(mui);
                if (stale != null) return "calculation %d, after %s: %s".formatted(i, changes, stale);
            }
            return null;
        }

        private boolean chance(int oneIn) {
            return random.nextInt(oneIn) == 0;
        }

        @SafeVarargs
        private <T> T pick(T... values) {
            return values[random.nextInt(values.length)];
        }

        private <T> T pick(List<T> values) {
            return values.get(random.nextInt(values.size()));
        }

        private UIElement randomTree(int depth) {
            var element = new UIElement().setId(chance(3) ? pick(IDS) : "").addClasses(randomClasses());
            for (int i = depth == 0 ? 0 : random.nextInt(4); i > 0; i--) {
                element.addChild(randomTree(depth - 1));
            }
            if (chance(12)) element.addLocalStylesheet(pick(sheets));
            return element;
        }

        private String[] randomClasses() {
            var classes = new ArrayList<String>();
            for (var name : CLASSES) {
                if (chance(3)) classes.add(name);
            }
            return classes.toArray(String[]::new);
        }

        private List<StyleRule> randomRules() {
            var lss = new StringBuilder();
            for (int i = 1 + random.nextInt(4); i > 0; i--) {
                lss.append(randomSelector(1 + random.nextInt(3), true))
                        .append(" { ").append(pick("z-index", "font-size")).append(": ").append(nextValue++).append("; }\n");
            }
            return Stylesheet.parse(lss.toString()).rules;
        }

        private String randomSelector(int compounds, boolean allowNot) {
            var selector = new StringBuilder(randomCompound(allowNot));
            for (int i = 1; i < compounds; i++) {
                selector.append(pick(" ", " > ")).append(randomCompound(allowNot));
            }
            return selector.toString();
        }

        private String randomCompound(boolean allowNot) {
            var compound = new StringBuilder(pick("", "", "element", "*"));
            for (int i = random.nextInt(3); i > 0; i--) {
                compound.append(pick(".a", ".b", ".c", ".a:hover", ".b:on", "#x", "#y"));
            }
            if (chance(3)) compound.append(pick(":hover", ":on", ":host", ":internal"));
            if (allowNot && chance(3)) {
                compound.append(":not(").append(randomSelector(1 + random.nextInt(2), false)).append(')');
            }
            return compound.isEmpty() ? pick(".a", ".b") : compound.toString();
        }

        private void change() {
            var engine = mui.getStyleEngine();
            var element = pick(mui.getAllElements());
            var isRoot = element.getParent() == null;
            var sheet = pick(sheets);
            var kind = random.nextInt(28);
            changes.add(kind + " on" + describe(element));
            switch (kind) {
                case 0, 1, 2, 3, 4, 5, 6 -> toggle(element);
                case 7, 8, 9, 10, 11, 12 -> {
                    var path = element.getStructurePath();
                    for (var other : mui.getAllElements()) {
                        if (path.contains(other)) other.addClass(HOVERED);
                        else other.removeClass(HOVERED);
                    }
                }
                case 13 -> element.setClasses(randomClasses());
                case 14, 15 -> element.setId(pick(IDS));
                case 16, 17 -> element.addChild(randomTree(2));
                case 18 -> {
                    if (!isRoot) element.getParent().removeChild(element);
                }
                case 19, 20 -> {
                    var parent = pick(mui.getAllElements());
                    if (!isRoot && !element.isAncestorOf(parent) && element.getParent() != parent) {
                        parent.addChildAt(element, random.nextInt(parent.getChildren().size() + 1));
                    }
                }
                case 21 -> engine.addStylesheet(sheet);
                case 22 -> engine.removeStylesheet(sheet);
                case 23 -> attachSheet(element, sheet);
                case 24 -> {
                    var owner = mui.getAllElements().stream()
                            .filter(other -> !other.getLocalStylesheets().isEmpty()).findFirst().orElse(null);
                    if (owner != null) detachSheet(owner, owner.getLocalStylesheets().getFirst());
                }
                case 25 -> {
                    if (chance(4)) engine.clearAllStylesheets();
                }
                case 26 -> {
                    switch (random.nextInt(3)) {
                        case 0 -> sheet.addRule(randomRules().getFirst());
                        case 1 -> {
                            if (!sheet.rules.isEmpty()) sheet.removeRule(pick(sheet.rules));
                        }
                        default -> {
                            sheet.clear();
                            sheet.merge(new Stylesheet(randomRules()));
                        }
                    }
                    toggle(element);
                }
                default -> element.markAsInternal();
            }
        }

        private void toggle(UIElement element) {
            var name = pick(CLASSES);
            if (element.hasClass(name)) element.removeClass(name);
            else element.addClass(name);
        }
    }
}
