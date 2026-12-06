package com.lowdragmc.lowdraglib2.test.gametest.ui;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** The {@link StyleOrigin#USER} layer: above every stylesheet rule whatever its specificity, below inline values. */
public final class StyleUserLayerGameTest {
    private static final String USER_BEATS_THEME = "style_user_sheet_beats_any_theme_rule_but_not_inline";
    private static final String USER_FOLLOWS_CLASSES = "style_user_rules_follow_class_changes";
    private static final String LOCAL_USER_SHEET = "style_local_user_sheet_stays_in_its_subtree";
    private static final String SHEET_ORIGINS = "style_sheets_only_apply_at_stylesheet_or_user";

    private StyleUserLayerGameTest() {
    }

    static void registerFunctions() {
        UIGameTests.registerFunction(USER_BEATS_THEME, StyleUserLayerGameTest::userSheetBeatsAnyThemeRuleButNotInline);
        UIGameTests.registerFunction(USER_FOLLOWS_CLASSES, StyleUserLayerGameTest::userRulesFollowClassChanges);
        UIGameTests.registerFunction(LOCAL_USER_SHEET, StyleUserLayerGameTest::localUserSheetStaysInItsSubtree);
        UIGameTests.registerFunction(SHEET_ORIGINS, StyleUserLayerGameTest::sheetsOnlyApplyAtStylesheetOrUser);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = UIGameTests.defaultTestData(environment, "empty");
        UIGameTests.registerFunctionTest(event, USER_BEATS_THEME, UIGameTests.functionKey(USER_BEATS_THEME), testData);
        UIGameTests.registerFunctionTest(event, USER_FOLLOWS_CLASSES, UIGameTests.functionKey(USER_FOLLOWS_CLASSES), testData);
        UIGameTests.registerFunctionTest(event, LOCAL_USER_SHEET, UIGameTests.functionKey(LOCAL_USER_SHEET), testData);
        UIGameTests.registerFunctionTest(event, SHEET_ORIGINS, UIGameTests.functionKey(SHEET_ORIGINS), testData);
    }

    private static final Identifier THEME = Identifier.withDefaultNamespace("alt");
    private static final Identifier USER = Identifier.withDefaultNamespace("uniform");
    private static final Identifier INLINE = Identifier.withDefaultNamespace("illageralt");

    private static ModularUI attach(UIElement root) {
        var mui = new ModularUI(UI.of(root), null);
        mui.setMenu(null);
        return mui;
    }

    private static Stylesheet sheet(String lss, StyleOrigin origin) {
        return new Stylesheet(Stylesheet.parse(lss).rules, origin);
    }

    @Nullable
    private static Identifier font(ModularUI mui, UIElement element) {
        mui.getStyleEngine().calculateStyle();
        return element.getStyleBag().getComputed(PropertyRegistry.FONT);
    }

    private static boolean expect(GameTestHelper helper, ModularUI mui, UIElement element,
                                  @Nullable Identifier expected, String when) {
        var actual = font(mui, element);
        if (Objects.equals(actual, expected)) return true;
        helper.fail(when + ": expected " + expected + ", got " + actual);
        return false;
    }

    public static void userSheetBeatsAnyThemeRuleButNotInline(GameTestHelper helper) {
        var themed = new UIElement().setId("themed").addClass("x");
        var inline = new UIElement();
        inline.lss(PropertyRegistry.FONT.name, INLINE, StyleOrigin.INLINE);
        var root = new UIElement().addChildren(themed, inline);
        var mui = attach(root);
        var engine = mui.getStyleEngine();
        engine.addStylesheet(Stylesheet.parse("#themed.x:not(a):not(b) { font: " + THEME + "; }"));
        var user = sheet("* { font: " + USER + "; }", StyleOrigin.USER);
        engine.addStylesheet(user);

        if (!expect(helper, mui, themed, USER, "a more specific theme rule")) return;
        if (!expect(helper, mui, inline, INLINE, "an inline value")) return;
        if (!expect(helper, mui, root, USER, "an element no theme rule matches")) return;

        engine.removeStylesheet(user);
        if (!expect(helper, mui, themed, THEME, "after the user sheet came off")) return;
        if (!expect(helper, mui, root, null, "after the user sheet came off, unstyled")) return;
        helper.succeed();
    }

    public static void userRulesFollowClassChanges(GameTestHelper helper) {
        var element = new UIElement().addClass("x");
        var mui = attach(new UIElement().addChild(element));
        var engine = mui.getStyleEngine();
        engine.addStylesheet(Stylesheet.parse(".x:not(a):not(b) { font: " + THEME + "; }"));
        engine.addStylesheet(sheet(".pref { font: " + USER + "; }", StyleOrigin.USER));

        if (!expect(helper, mui, element, THEME, "before it matches the user rule")) return;
        element.addClass("pref");
        if (!expect(helper, mui, element, USER, "once it matches the user rule")) return;
        element.removeClass("pref");
        if (!expect(helper, mui, element, THEME, "once it no longer does")) return;
        helper.succeed();
    }

    public static void localUserSheetStaysInItsSubtree(GameTestHelper helper) {
        var inside = new UIElement().addClass("x");
        var owner = new UIElement().addChild(inside);
        var outside = new UIElement().addClass("x");
        var mui = attach(new UIElement().addChildren(owner, outside));
        var engine = mui.getStyleEngine();
        engine.addStylesheet(Stylesheet.parse(".x:not(a):not(b) { font: " + THEME + "; }"));
        var user = sheet("* { font: " + USER + "; }", StyleOrigin.USER);
        // the element only hands its local sheets to the engine on the client
        owner.addLocalStylesheet(user);
        engine.addLocalStylesheet(owner, user);

        if (!expect(helper, mui, inside, USER, "inside the owner")) return;
        if (!expect(helper, mui, outside, THEME, "outside the owner")) return;
        var added = new UIElement().addClass("x");
        owner.addChild(added);
        if (!expect(helper, mui, added, USER, "a child added later")) return;

        owner.removeLocalStylesheet(user);
        engine.removeLocalStylesheet(owner, user);
        if (!expect(helper, mui, inside, THEME, "after the local sheet came off")) return;
        if (!expect(helper, mui, added, THEME, "after the local sheet came off, the later child")) return;
        helper.succeed();
    }

    public static void sheetsOnlyApplyAtStylesheetOrUser(GameTestHelper helper) {
        for (var origin : List.of(StyleOrigin.DEFAULT, StyleOrigin.INLINE, StyleOrigin.ANIMATION, StyleOrigin.IMPORTANT)) {
            try {
                new Stylesheet(List.of(), origin);
                helper.fail("accepted " + origin);
                return;
            } catch (IllegalArgumentException expected) {
            }
        }
        if (Stylesheet.parse("a { font: " + USER + "; }").getOrigin() != StyleOrigin.STYLESHEET) {
            helper.fail("a parsed sheet is not at the stylesheet layer");
            return;
        }
        helper.succeed();
    }
}
