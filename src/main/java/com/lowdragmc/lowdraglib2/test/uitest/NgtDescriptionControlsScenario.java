package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.util.TreeNode;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.ItemLibrary;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.ItemLibraryItem;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.ui.TestGraphToolkit;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/** The item library description panel's zoom buttons and its draggable outer edge. */
@LDLRegisterClient(name = "ngt_description_controls", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class NgtDescriptionControlsScenario implements UIScenario {

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(120).tags("ngt", "item-library").requiresWorld(true);
    }

    @Override
    public void define(ScenarioBuilder s) {
        var baseSize = new float[1];
        var edge = new float[3]; // x, y, drag direction
        var widthBefore = new float[1];
        s.openModularUI("NGT description controls",
                        ctx -> new TestGraphToolkit().createUI(ctx.requirePlayer()))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#root")
                .step("open the item library", ctx -> library(ctx).show(120, 70, ignored -> {}))
                .frames(3)
                .step("select Description Test", ctx -> select(ctx, "test_description"))
                .frames(3)
                .check("the zoom bar stands against the panel's outer edge", ctx -> {
                    var lib = library(ctx);
                    ctx.log("bar %s, panel %s".formatted(ElementBounds.of(lib.descriptionZoomBar),
                            ElementBounds.of(lib.descriptionPanel)));
                    return lib.descriptionZoomBar.isDisplayed() && barOnOuterEdge(lib);
                })
                .check("the zoom buttons are square", ctx -> squareButtons(library(ctx)))
                .check("zoom out is off at the built size", ctx -> {
                    baseSize[0] = fontSize(paragraph(ctx));
                    return !library(ctx).descriptionZoomOut.isActive() && library(ctx).descriptionZoomIn.isActive();
                })
                .step("press +", ctx -> press(ctx, library(ctx).descriptionZoomIn))
                .frames(3)
                .check("the description is drawn a step larger and wraps narrower", ctx -> {
                    var lib = library(ctx);
                    var paragraph = paragraph(ctx);
                    var drawn = ElementBounds.of(paragraph);
                    ctx.log("zoom %.2f, view %s, paragraph %s".formatted(lib.getDescriptionZoom(),
                            ElementBounds.of(lib.descriptionView.viewPort), drawn));
                    return lib.getDescriptionZoom() == 1.25f
                            && Math.abs(drawn.width() - paragraph.getSizeWidth() * 1.25f) < 0.5f
                            && fontSize(paragraph) == baseSize[0]
                            && lib.descriptionZoomOut.isActive();
                })
                .check("the scroll range covers the drawn height", ctx -> {
                    var frame = zoomFrame(ctx);
                    var content = frame.getChildren().getFirst();
                    ctx.log("frame %.1f, content %.1f".formatted(frame.getSizeHeight(), content.getSizeHeight()));
                    return Math.abs(frame.getSizeHeight() - content.getSizeHeight() * 1.25f) < 0.5f;
                })
                .screenshot("01_zoomed")
                .step("press + until the cap", ctx -> {
                    for (int i = 0; i < 6; i++) press(ctx, library(ctx).descriptionZoomIn);
                })
                .frames(3)
                .check("the zoom stops at its maximum", ctx ->
                        library(ctx).getDescriptionZoom() == 2 && !library(ctx).descriptionZoomIn.isActive())
                .check("the title stays inside the description view", ctx -> {
                    var view = ElementBounds.of(library(ctx).descriptionView.viewPort);
                    var title = ElementBounds.of(titleRow(ctx));
                    ctx.log("view %s, title %s".formatted(view, title));
                    return title.y() >= view.y() - 0.5f && title.x() >= view.x() - 0.5f
                            && title.right() <= view.right() + 0.5f;
                })
                .step("hover the lower part of the zoomed title", ctx -> {
                    var title = ElementBounds.of(titleRow(ctx));
                    ctx.input().moveTo(title.centerX(), title.y() + title.height() * 0.8f);
                })
                .frames(2)
                .check("the zoomed title takes the hover", ctx -> titleRow(ctx).isSelfOrChildHover())
                .screenshot("02_max_zoom")
                .step("pick another entry and come back", ctx -> {
                    library(ctx).nodeTree.setSelected(Set.of(), true);
                    select(ctx, "test_description");
                })
                .frames(3)
                .check("a new description opens at the chosen zoom", ctx -> {
                    var paragraph = paragraph(ctx);
                    return library(ctx).getDescriptionZoom() == 2
                            && Math.abs(ElementBounds.of(paragraph).width() - paragraph.getSizeWidth() * 2) < 0.5f;
                })
                .step("press - back down", ctx -> {
                    for (int i = 0; i < 4; i++) press(ctx, library(ctx).descriptionZoomOut);
                })
                .frames(3)
                .check("back to the built size", ctx -> {
                    var lib = library(ctx);
                    var paragraph = paragraph(ctx);
                    var frame = zoomFrame(ctx);
                    return lib.getDescriptionZoom() == 1
                            && Math.abs(ElementBounds.of(paragraph).width() - paragraph.getSizeWidth()) < 0.5f
                            && Math.abs(frame.getSizeHeight() - frame.getChildren().getFirst().getSizeHeight()) < 0.5f
                            && !lib.descriptionZoomOut.isActive();
                })
                .step("aim at the description's outer edge", ctx -> {
                    var lib = library(ctx);
                    var panel = ElementBounds.of(lib.descriptionPanel);
                    var onRight = panel.x() > ElementBounds.of(lib).x();
                    widthBefore[0] = panel.width();
                    edge[0] = onRight ? panel.x() + panel.width() - 1 : panel.x() + 1;
                    edge[1] = panel.y() + panel.height() / 2;
                    edge[2] = onRight ? 1 : -1;
                    ctx.input().moveTo(edge[0], edge[1]);
                })
                .step("press", ctx -> ctx.input().mouseDown(edge[0], edge[1], Keys.MOUSE_LEFT))
                .step("nudge", ctx -> ctx.input().dragTo(edge[0] + edge[2], edge[1], Keys.MOUSE_LEFT))
                .step("pull out", ctx -> ctx.input().dragTo(edge[0] + 30 * edge[2], edge[1], Keys.MOUSE_LEFT))
                .step("keep pulling", ctx -> ctx.input().dragTo(edge[0] + 60 * edge[2], edge[1], Keys.MOUSE_LEFT))
                .step("drop", ctx -> ctx.input().mouseUp(edge[0] + 60 * edge[2], edge[1], Keys.MOUSE_LEFT))
                .settleMs(150)
                .check("the description got wider and its zoom bar followed", ctx -> {
                    var lib = library(ctx);
                    var panel = ElementBounds.of(lib.descriptionPanel);
                    ctx.log("width %.1f -> %.1f, bar %s".formatted(widthBefore[0], panel.width(),
                            ElementBounds.of(lib.descriptionZoomBar)));
                    return panel.width() > widthBefore[0] + 40 && barOnOuterEdge(lib);
                })
                .screenshot("03_wider_description")
                .step("reopen the library against the right edge of the screen", ctx -> {
                    var lib = library(ctx);
                    lib.setDescriptionZoom(1.5f);
                    lib.hide();
                    lib.show(ctx.requireUI().getScreenWidth(), 70, ignored -> {});
                })
                .frames(3)
                .step("select Description Test", ctx -> select(ctx, "test_description"))
                .frames(3)
                .check("the description and its zoom bar flip to the left, on screen", ctx -> {
                    var lib = library(ctx);
                    var panel = ElementBounds.of(lib.descriptionPanel);
                    var bar = ElementBounds.of(lib.descriptionZoomBar);
                    ctx.log("library %s, panel %s, bar %s".formatted(ElementBounds.of(lib), panel, bar));
                    return panel.right() <= ElementBounds.of(lib).x() + 0.5f && barOnOuterEdge(lib) && bar.x() >= 0;
                })
                .check("the zoom survives the reopen", ctx -> {
                    var paragraph = paragraph(ctx);
                    return library(ctx).getDescriptionZoom() == 1.5f
                            && Math.abs(ElementBounds.of(paragraph).width() - paragraph.getSizeWidth() * 1.5f) < 0.5f;
                })
                .screenshot("04_flipped_left");
        for (var theme : THEMES) {
            s.step("switch to " + theme, ctx -> {
                        var engine = ctx.requireUI().getStyleEngine();
                        engine.clearAllStylesheets();
                        engine.addStylesheet(StylesheetManager.INSTANCE.getStylesheetSafe(
                                LDLib2.id(StylesheetManager.PATH + "/" + theme + ".lss")));
                    })
                    .frames(3)
                    .check(theme + " styles the zoom bar", ctx -> library(ctx).descriptionZoomBar.getStyle()
                            .getValueImmediate(PropertyRegistry.BACKGROUND) != Sprites.BORDER_RT1)
                    .check(theme + " keeps the zoom buttons square and the bar in place", ctx -> {
                        var lib = library(ctx);
                        ctx.log("%s: + %s, bar %s".formatted(theme, ElementBounds.of(lib.descriptionZoomIn),
                                ElementBounds.of(lib.descriptionZoomBar)));
                        return squareButtons(lib) && barOnOuterEdge(lib);
                    });
            if (SHOT_THEMES.contains(theme)) {
                s.screenshot("05_theme_" + theme);
            }
        }
        s.step("hide the library and open a dialog over the graph", ctx -> {
                    library(ctx).hide();
                    var dialog = new Dialog();
                    dialog.setTitle("a dialog");
                    dialog.setAutoClose(false);
                    dialog.show(ctx.requireUI());
                    ctx.put(DIALOG, dialog);
                })
                .frames(3)
                .step("open the library from the dialog", ctx -> {
                    var center = ElementBounds.of(ctx.<Dialog>get(DIALOG).overlay).center();
                    library(ctx).show(center.x - 40, center.y - 40, ignored -> {});
                })
                .frames(3)
                .check("the dialog is still open", ctx -> ctx.<Dialog>get(DIALOG).getParent() != null)
                .check("the library is above the dialog", ctx -> {
                    var lib = library(ctx);
                    var center = ElementBounds.of(lib).center();
                    var hit = ctx.requireUI().hitTestAtScreen(center.x, center.y);
                    ctx.log("hit %s".formatted(hit));
                    return hit != null && (hit == lib || lib.isAncestorOf(hit));
                })
                .screenshot("06_over_a_dialog")
                .step("close both", ctx -> {
                    library(ctx).hide();
                    ctx.<Dialog>get(DIALOG).close();
                })
                .frames(2);
        s.closeScreen();
    }

    private static final String DIALOG = "dialog";

    private static final List<String> THEMES =
            List.of("carbon", "dusk", "latte", "mc", "mint", "modern", "ore", "paper", "plum");
    private static final Set<String> SHOT_THEMES = Set.of("modern", "mc", "ore", "latte");

    private static ItemLibrary library(TestContext ctx) {
        return ctx.query().type(GraphView.class).one().as(GraphView.class).itemLibrary;
    }

    private static void select(TestContext ctx, String registryName) {
        var tree = library(ctx).nodeTree;
        var node = find(tree.getRoot(), registryName);
        if (node == null) {
            throw new IllegalStateException(registryName + " is missing from the item library");
        }
        tree.expandNodeAlongPath(node);
        tree.setSelected(Set.of(node), true);
    }

    private static void press(TestContext ctx, UIElement button) {
        var center = ElementBounds.of(button).center();
        ctx.input().mouseDown(center.x, center.y, Keys.MOUSE_LEFT);
        ctx.input().mouseUp(center.x, center.y, Keys.MOUSE_LEFT);
    }

    private static boolean squareButtons(ItemLibrary lib) {
        for (var button : List.of(lib.descriptionZoomIn, lib.descriptionZoomOut)) {
            if (button.getSizeHeight() <= 0 || Math.abs(button.getSizeWidth() - button.getSizeHeight()) > 0.5f) {
                return false;
            }
        }
        return true;
    }

    private static boolean barOnOuterEdge(ItemLibrary lib) {
        var bar = ElementBounds.of(lib.descriptionZoomBar);
        var panel = ElementBounds.of(lib.descriptionPanel);
        var onRight = panel.x() > ElementBounds.of(lib).x();
        var touches = onRight ? Math.abs(bar.x() - panel.right()) < 1 : Math.abs(bar.right() - panel.x()) < 1;
        return touches && Math.abs(bar.y() - panel.y()) < 1;
    }

    private static UIElement zoomFrame(TestContext ctx) {
        return library(ctx).descriptionView.viewContainer.getChildren().getFirst();
    }

    private static UIElement titleRow(TestContext ctx) {
        return paragraph(ctx).getParent().getChildren().getFirst();
    }

    private static TextElement paragraph(TestContext ctx) {
        var found = findParagraph(library(ctx).descriptionView);
        if (found == null) throw new IllegalStateException("no description paragraph on screen");
        return found;
    }

    @Nullable
    private static TextElement findParagraph(UIElement element) {
        if (element instanceof TextElement text && text.getText().getString().startsWith("This node exists")) {
            return text;
        }
        for (var child : element.getChildren()) {
            var found = findParagraph(child);
            if (found != null) return found;
        }
        return null;
    }

    private static float fontSize(TextElement text) {
        return text.getTextStyle().getValueImmediate(PropertyRegistry.FONT_SIZE);
    }

    @Nullable
    private static TreeNode<ItemLibraryItem, Void> find(TreeNode<ItemLibraryItem, Void> node, String registryName) {
        if (node == null) return null;
        if (registryName.equals(node.getKey().getSearchableName())) return node;
        for (var child : node.getChildren()) {
            var found = find(child, registryName);
            if (found != null) return found;
        }
        return null;
    }
}
