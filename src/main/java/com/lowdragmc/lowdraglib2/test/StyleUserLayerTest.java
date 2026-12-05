package com.lowdragmc.lowdraglib2.test;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** The {@link StyleOrigin#USER} layer: above every stylesheet rule whatever its specificity, below inline values. */
@GameTestHolder(LDLib2.MOD_ID)
public class StyleUserLayerTest {
    private static final ResourceLocation THEME = ResourceLocation.withDefaultNamespace("alt");
    private static final ResourceLocation USER = ResourceLocation.withDefaultNamespace("uniform");
    private static final ResourceLocation INLINE = ResourceLocation.withDefaultNamespace("illageralt");

    private static ModularUI attach(UIElement root) {
        var mui = new ModularUI(UI.of(root), null);
        mui.setMenu(null);
        return mui;
    }

    private static Stylesheet sheet(String lss, StyleOrigin origin) {
        return new Stylesheet(Stylesheet.parse(lss).rules, origin);
    }

    @Nullable
    private static ResourceLocation font(ModularUI mui, UIElement element) {
        mui.getStyleEngine().calculateStyle();
        return element.getStyleBag().getComputed(PropertyRegistry.FONT);
    }

    private static boolean expect(GameTestHelper helper, ModularUI mui, UIElement element,
                                  @Nullable ResourceLocation expected, String when) {
        var actual = font(mui, element);
        if (Objects.equals(actual, expected)) return true;
        helper.fail(when + ": expected " + expected + ", got " + actual);
        return false;
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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
