package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.browser.AssetBrowser;
import com.lowdragmc.lowdraglib2.editor.ui.browser.FileOps;
import com.lowdragmc.lowdraglib2.editor.ui.resource.ResourceProviderContainer;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.test.TestProject;
import com.lowdragmc.lowdraglib2.uitest.ElementBounds;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.uitest.input.Keys;
import com.lowdragmc.lowdraglib2.utils.AssetFiles;
import com.lowdragmc.lowdraglib2.utils.PackAssets;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What a mod ships, in the asset browser: LDLib2's own files, listed in the game folder's spelling of their folders.
 * They are marked read-only, and can be copied and overridden, not renamed, cut or removed. An override is the game
 * folder's own file: moved or renamed away it lets the mod's show again, and that undone puts it back over the mod's at
 * the very path, not beside it under a new name — a plain file moved by a drag, a resource renamed through its panel.
 */
@LDLRegisterClient(name = "asset_browser_packed", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class AssetBrowserPackedScenario implements UIScenario {
    private static final String SHADERS = "shaders/core";
    private static final String SHADER = "graph_wire.fsh";
    private static final String LAYOUT = "example_layout";
    private static final String UI_SUFFIX = ".ui.nbt";
    private static final String FOLDER = "moved";
    private static final String RENAMED = "renamed";
    /** The folders the overrides made, deepest first, to delete once done. */
    private static final String MADE = "made";

    private static File namespace() {
        return new File(LDLib2.getAssetsDir(), LDLib2.MOD_ID);
    }

    private static File shaders() {
        return new File(namespace(), SHADERS);
    }

    private static File examples() {
        return new File(namespace(), "resources/examples");
    }

    private static File shader() {
        return new File(shaders(), SHADER);
    }

    private static File movedShader() {
        return new File(new File(shaders(), FOLDER), SHADER);
    }

    private static File layout() {
        return new File(examples(), LAYOUT + UI_SUFFIX);
    }

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("editor", "assets");
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("the game folder holds nothing of the mod's files", ctx -> {
                    ctx.require("the game folder holds no shaders or examples, the mod's cannot be tested",
                            !shaders().exists() && !examples().exists());
                    var made = new ArrayList<File>();
                    for (var top : List.of(shaders(), examples())) {
                        for (var folder = top; folder != null && !folder.exists(); folder = folder.getParentFile()) {
                            if (!made.contains(folder)) made.add(folder);
                        }
                    }
                    made.sort(Comparator.comparingInt((File folder) -> folder.getAbsolutePath().length()).reversed());
                    ctx.put(MADE, made);
                })
                .openModularUI("editor", ctx -> new ModularUI(UI.of(new TestEditor()), ctx.player()))
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the editor has laid out", ctx -> editor(ctx).centerWindow.getSizeWidth() > 0)
                // its resource types, and the history starts there: before a project, there is nothing to undo back to
                .step("load a project", ctx -> editor(ctx).loadProject(new TestProject(), null))
                .step("open the mod's shaders", ctx -> {
                    var view = editor(ctx).resourceView;
                    var container = view.getViewContainer();
                    ctx.require("the resource view is docked", container != null);
                    container.selectView(view);
                    browser(ctx).setShowAllFiles(true).openDirectory(shaders());
                })
                .waitUntil("they are listed, marked read-only",
                        ctx -> cell(ctx, SHADER) != null && isMarkedReadOnly(cell(ctx, SHADER)))

                .click("right-click a shader", ctx -> cell(ctx, SHADER), Keys.MOUSE_RIGHT)
                .waitUntil("its menu is up", ctx -> leaves(ctx, "editor.assets.override").size() == 1)
                .check("it can be copied, not renamed, cut or removed", ctx ->
                        leaves(ctx, "ldlib.gui.editor.menu.copy").size() == 1
                                && leaves(ctx, "ldlib.gui.editor.menu.rename").isEmpty()
                                && leaves(ctx, "editor.assets.cut").isEmpty()
                                && leaves(ctx, "ldlib.gui.editor.menu.remove").isEmpty())
                .step("override it", ctx -> ContextMenus.click(ctx, leaves(ctx, "editor.assets.override").getFirst()))
                .waitUntil("the override is in the game folder", ctx -> shader().isFile())
                .check("holding the mod's file", ctx -> holdsTheModsFile(shader(), SHADERS + "/" + SHADER))

                .step("make a folder beside it", ctx -> {
                    ctx.require("could make the folder", movedShader().getParentFile().mkdirs());
                    browser(ctx).requestGridRebuild();
                })
                .waitUntil("the folder is listed, and the override is not read-only",
                        ctx -> cell(ctx, FOLDER) != null && cell(ctx, SHADER) != null && !isMarkedReadOnly(cell(ctx, SHADER)))
                .drag("the override onto the folder", ctx -> cell(ctx, SHADER), ctx -> {
                    var folder = ElementBounds.of(cell(ctx, FOLDER));
                    return new float[]{folder.centerX(), folder.centerY()};
                })
                .waitUntil("it moved into the folder", ctx -> movedShader().isFile() && !shader().exists())
                .check("the mod's shows where it was", ctx -> AssetFiles.isPacked(shader()))
                .step("undo the move", ctx -> editor(ctx).historyView.undo())
                .waitUntil("the override is back", ctx -> shader().isFile() && !movedShader().exists())
                .check("over the mod's, not beside it under a new name",
                        ctx -> namesOnDisk(shaders()).equals(Set.of(SHADER, FOLDER)))

                .step("open the mod's UI examples", ctx -> browser(ctx).openDirectory(examples()))
                .waitUntil("they are listed as resources, marked read-only",
                        ctx -> cell(ctx, LAYOUT) != null && isMarkedReadOnly(cell(ctx, LAYOUT)))
                .click("right-click one", ctx -> cell(ctx, LAYOUT), Keys.MOUSE_RIGHT)
                .waitUntil("its menu is up", ctx -> leaves(ctx, "editor.assets.override").size() == 1)
                .step("override it", ctx -> ContextMenus.click(ctx, leaves(ctx, "editor.assets.override").getFirst()))
                .waitUntil("the override is in the game folder, not read-only",
                        ctx -> layout().isFile() && cell(ctx, LAYOUT) != null && !isMarkedReadOnly(cell(ctx, LAYOUT)))
                .click("right-click the override", ctx -> cell(ctx, LAYOUT), Keys.MOUSE_RIGHT)
                .waitUntil("its menu is up", ctx -> leaves(ctx, "ldlib.gui.editor.menu.rename").size() == 1)
                .step("rename it", ctx -> ContextMenus.click(ctx, leaves(ctx, "ldlib.gui.editor.menu.rename").getFirst()))
                .waitUntil("the name field is open",
                        ctx -> ctx.query().withClass(ResourceProviderContainer.CLASS_RENAME_FIELD).count() == 1)
                .step("to another name", ctx -> {
                    var field = (TextField) ctx.query().withClass(ResourceProviderContainer.CLASS_RENAME_FIELD).one().element();
                    field.setText(RENAMED, false);
                    ctx.input().keyDown(Keys.ENTER, 0);
                    ctx.input().keyUp(Keys.ENTER, 0);
                })
                .waitUntil("it is renamed, and the mod's shows where it was",
                        ctx -> new File(examples(), RENAMED + UI_SUFFIX).isFile() && AssetFiles.isPacked(layout()))
                .step("undo the rename", ctx -> editor(ctx).historyView.undo())
                .waitUntil("the override is back", ctx -> layout().isFile())
                .check("over the mod's, not beside it under a new name",
                        ctx -> namesOnDisk(examples()).equals(Set.of(LAYOUT + UI_SUFFIX)))

                .teardown("close the editor", ctx -> ctx.mc().gui.setScreen(null))
                .teardown("delete what the test made", ctx -> {
                    List<File> made = ctx.get(MADE);
                    if (made == null) return;
                    FileOps.deleteRecursively(shaders());
                    FileOps.deleteRecursively(examples());
                    made.forEach(File::delete);
                });
    }

    private static Editor editor(TestContext ctx) {
        return ctx.query().type(Editor.class).one().as(Editor.class);
    }

    private static AssetBrowser browser(TestContext ctx) {
        return editor(ctx).resourceView.getAssetBrowser();
    }

    /** The grid's cell of the entry labelled {@code name}. */
    @Nullable
    private static UIElement cell(TestContext ctx, String name) {
        for (var label : ctx.all(".__resource-cell_label__")) {
            if (!name.equals(label.text())) continue;
            for (var element = label.element(); element != null; element = element.getParent()) {
                if (element.hasClass("__asset-browser_entry__")) return element;
            }
        }
        return null;
    }

    private static boolean isMarkedReadOnly(@Nullable UIElement cell) {
        return cell != null && cell.selfAndAllChildren().anyMatch(child -> child.hasClass("__asset-browser_entry-read-only__"));
    }

    private static List<UIElement> leaves(TestContext ctx, String translationKey) {
        var found = new ArrayList<UIElement>();
        for (var menu : ctx.query().type(Menu.class).list()) {
            found.addAll(ContextMenus.leaves(menu.element(), translationKey));
        }
        return found;
    }

    private static Set<String> namesOnDisk(File folder) {
        var names = folder.list();
        return names == null ? Set.of() : Arrays.stream(names).collect(Collectors.toSet());
    }

    private static boolean holdsTheModsFile(File file, String path) {
        var shipped = PackAssets.open(LDLib2.MOD_ID, path);
        if (shipped == null) return false;
        try (var in = shipped.get()) {
            return Arrays.equals(in.readAllBytes(), Files.readAllBytes(file.toPath()));
        } catch (IOException e) {
            return false;
        }
    }
}
