package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.client.window.OsWindowManager;
import com.lowdragmc.lowdraglib2.editor.settings.AppearanceSettings;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.EditorWindow;
import com.lowdragmc.lowdraglib2.gui.LDLibFonts;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextArea;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The editor's font preference: it beats the theme's fonts whatever selectors set them, leaves code
 * editors monospaced, survives a theme switch, a Cancel that replaces the settings instance, and the
 * editor moving to another UI, and goes away cleanly when turned off.
 *
 * <p>Live settings only: nothing presses Confirm or Apply in the dialog, so the settings file is left alone.
 */
@LDLRegisterClient(name = "editor_custom_font", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class EditorCustomFontScenario implements UIScenario {

    private static final ResourceLocation WINDOW_ID = LDLib2.id("uitest_editor_custom_font");
    private static final ResourceLocation UNIFORM = ResourceLocation.withDefaultNamespace("uniform");
    private static final ResourceLocation DEFAULT = ResourceLocation.withDefaultNamespace("default");

    private static final String WINDOW = "editor_window";
    private static final String THEME_FONTS = "theme_fonts";
    private static final String SETTINGS = "settings_instance";
    private static final String MODULAR_UI = "modular_ui";
    private static final String THEMED_PROBE = "font-probe-themed";
    private static final String INLINE_PROBE = "font-probe-inline";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(80).tags("editor", "appearance", "font").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("open an editor window", ctx -> {
                    var window = new EditorWindow(WINDOW_ID, TestEditor::new);
                    ctx.put(WINDOW, window);
                    window.hostAsScreen();
                })
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the editor has laid out", ctx -> editor(ctx).centerWindow.getSizeWidth() > 0)

                .group("without the preference the theme decides", g -> g
                        .step("modern theme, no custom font, in the game window", ctx -> apply(ctx, settings -> {
                            settings.setStylesheet(StylesheetManager.MODERN_MERGED);
                            settings.setCustomFont(false);
                            settings.setPreferOsWindow(false);
                        }))
                        .frames(2)
                        .step("remember the theme's fonts", ctx -> {
                            var fonts = new IdentityHashMap<UIElement, ResourceLocation>();
                            for (var text : texts(editor(ctx))) {
                                fonts.put(text, fontOf(text));
                            }
                            ctx.put(THEME_FONTS, fonts);
                        })
                        .check("no text is in the probe font yet", ctx -> texts(editor(ctx)).stream()
                                .noneMatch(text -> UNIFORM.equals(fontOf(text))))
                        .check("there is no preference sheet", ctx -> userSheets(editor(ctx)).isEmpty()))

                .group("a custom font overrides the theme", g -> g
                        // a theme rule more specific than the preference's own selector (each :not weighs
                        // 1000), and a font set from code, which a preference must not override
                        .step("add a text the theme styles by id, and one with a font set from code", ctx -> {
                            var editor = editor(ctx);
                            var themed = new Label();
                            themed.setText("themed").setId(THEMED_PROBE);
                            var inline = new Label();
                            inline.textStyle(style -> style.font(LDLibFonts.JETBRAINS_MONO_BOLD)).setText("inline").setId(INLINE_PROBE);
                            editor.addChildren(themed, inline);
                            editor.getModularUI().getStyleEngine().addStylesheet(
                                    Stylesheet.parse("#" + THEMED_PROBE + ":not(code-editor):not(text-field) { font: "
                                            + LDLibFonts.JETBRAINS_MONO_BOLD + "; }"));
                        })
                        .frames(2)
                        .check("the theme rule holds without the preference", ctx ->
                                LDLibFonts.JETBRAINS_MONO_BOLD.equals(fontOf(probe(ctx, THEMED_PROBE))))
                        .step("turn the custom font on", ctx -> apply(ctx, settings -> {
                            settings.setCustomFont(true);
                            settings.setFont(UNIFORM);
                        }))
                        .frames(2)
                        .check("every text but the code editor's is in it", ctx -> allIn(ctx, UNIFORM))
                        .check("including the one the theme styles by id", ctx ->
                                UNIFORM.equals(fontOf(probe(ctx, THEMED_PROBE))))
                        .check("but not the one whose font is set from code", ctx ->
                                LDLibFonts.JETBRAINS_MONO_BOLD.equals(fontOf(probe(ctx, INLINE_PROBE))))
                        .check("text fields too", ctx ->
                                texts(editor(ctx)).stream().filter(TextField.class::isInstance).count() > 0
                                        && texts(editor(ctx)).stream().filter(TextField.class::isInstance)
                                        .allMatch(text -> UNIFORM.equals(fontOf(text))))
                        .check("the code editor stays monospaced", ctx -> codeEditors(editor(ctx)).stream()
                                .allMatch(code -> LDLibFonts.JETBRAINS_MONO_BOLD.equals(fontOf(code)))
                                && !codeEditors(editor(ctx)).isEmpty())
                        .check("tooltips take it from the root", ctx -> UNIFORM.equals(rootFont(editor(ctx))))
                        .check("one preference sheet, at the user layer", ctx -> userSheets(editor(ctx)).size() == 1)
                        .screenshot("01_custom_font")
                        .hover("an element with a tooltip", EditorCustomFontScenario::tooltipTarget)
                        .settleMs(400)
                        .screenshot("02_tooltip"))

                .group("a dialog the editor opens follows", g -> g
                        .step("open the settings", ctx -> editor(ctx).openSettingsPanel())
                        .frames(3)
                        .check("its texts are in the custom font", ctx -> {
                            var dialog = settingsDialog(ctx);
                            var texts = textsUnder(dialog);
                            return !texts.isEmpty() && texts.stream().allMatch(text -> UNIFORM.equals(fontOf(text)));
                        })
                        .screenshot("03_settings_dialog")
                        .step("close it", ctx -> settingsDialog(ctx).close())
                        .settleMs(150))

                .group("switching the theme keeps the font", g -> g
                        .step("switch to carbon", ctx -> apply(ctx,
                                settings -> settings.setStylesheet(StylesheetManager.CARBON_MERGED)))
                        .frames(2)
                        .check("only the new theme is on", ctx -> {
                            var sheets = sheets(editor(ctx));
                            return sheets.contains(theme(StylesheetManager.CARBON_MERGED))
                                    && !sheets.contains(theme(StylesheetManager.MODERN_MERGED));
                        })
                        .check("the font stands", ctx -> allIn(ctx, UNIFORM)))

                // Cancel reads the settings back, which replaces the instance; the sheets the old one
                // put on stay, and the next change has to take them off.
                .group("after a Cancel, a change still replaces what was applied", g -> g
                        .step("cancel", ctx -> {
                            ctx.put(SETTINGS, appearance(ctx));
                            editor(ctx).getEditorSettings().restoreSettings();
                            editor(ctx).getEditorSettings().applyCurrentSettings();
                        })
                        .check("the settings instance was replaced", ctx -> appearance(ctx) != ctx.get(SETTINGS))
                        .step("change the theme and the font", ctx -> apply(ctx, settings -> {
                            settings.setStylesheet(StylesheetManager.MODERN_MERGED);
                            settings.setFont(DEFAULT);
                        }))
                        .frames(2)
                        .check("the old theme came off", ctx -> {
                            var sheets = sheets(editor(ctx));
                            return sheets.contains(theme(StylesheetManager.MODERN_MERGED))
                                    && !sheets.contains(theme(StylesheetManager.CARBON_MERGED));
                        })
                        .check("the old font sheet came off", ctx -> userSheets(editor(ctx)).size() == 1)
                        .check("the new font is on", ctx -> allIn(ctx, DEFAULT)))

                .group("turning it off gives the theme its fonts back", g -> g
                        .step("turn the custom font off", ctx -> apply(ctx, settings -> settings.setCustomFont(false)))
                        .frames(2)
                        .check("there is no preference sheet", ctx -> userSheets(editor(ctx)).isEmpty())
                        .check("every text is back to the theme's font", ctx -> {
                            Map<UIElement, ResourceLocation> before = ctx.get(THEME_FONTS);
                            var changed = before.entrySet().stream()
                                    .filter(entry -> entry.getKey().getModularUI() != null)
                                    .filter(entry -> !entry.getValue().equals(fontOf(entry.getKey())))
                                    .count();
                            ctx.log("%d of %d texts differ".formatted(changed, before.size()));
                            return changed == 0;
                        })
                        .check("tooltips are back to the default font", ctx -> rootFont(editor(ctx)) == null))

                .group("a font no pack provides leaves the theme's", g -> g
                        .step("pick it", ctx -> apply(ctx, settings -> {
                            settings.setCustomFont(true);
                            settings.setFont(LDLib2.id("no_such_font"));
                        }))
                        .frames(2)
                        .check("there is no preference sheet", ctx -> userSheets(editor(ctx)).isEmpty())
                        .check("tooltips keep the default font", ctx -> rootFont(editor(ctx)) == null))

                .group("the font follows the editor to another UI", g -> g
                        .step("turn the custom font on", ctx -> apply(ctx, settings -> {
                            settings.setCustomFont(true);
                            settings.setFont(UNIFORM);
                        }))
                        .step("remember the UI", ctx -> ctx.put(MODULAR_UI, editor(ctx).getModularUI()))
                        .step("minimize it", ctx -> window(ctx).minimizeWindow())
                        .settleMs(150)
                        .step("show it again", ctx -> {
                            var window = EditorWindow.open(WINDOW_ID, TestEditor::new);
                            ctx.check("the minimized window came back", window == window(ctx));
                            window.hostAsScreen();
                        })
                        .awaitScreen(ModularUIScreen.class)
                        .awaitModularUI()
                        .frames(3)
                        .check("it is in a new UI", ctx -> editor(ctx).getModularUI() != ctx.get(MODULAR_UI))
                        .check("the font came along", ctx -> allIn(ctx, UNIFORM))
                        .check("with one preference sheet", ctx -> userSheets(editor(ctx)).size() == 1)
                        .step("pop it out", ctx -> ctx.check("popped out", window(ctx).popOutToOsWindow()))
                        .frames(20)
                        .check("it is in its own window", ctx -> window(ctx).isInOsWindow())
                        .check("the font came along to the window", ctx -> allIn(ctx, UNIFORM))
                        .step("dock it", ctx -> ctx.check("docked", window(ctx).dockIntoGameWindow()))
                        .frames(20)
                        .check("and back", ctx -> allIn(ctx, UNIFORM)))

                .teardown("close any window the run left behind", ctx -> {
                    for (var host : OsWindowManager.hosts()) {
                        OsWindowManager.close(host);
                    }
                })
                // showing the minimized editor again toasts, which a later scenario would see
                .teardown("clear the toasts", ctx -> ctx.mc().getToasts().clear())
                .teardown("close the editor", ctx -> {
                    EditorWindow window = ctx.get(WINDOW, null);
                    if (window != null) window.closeWindow();
                    ctx.mc().setScreen(null);
                });
    }

    private static void apply(TestContext ctx, Consumer<AppearanceSettings> change) {
        change.accept(appearance(ctx));
        editor(ctx).getEditorSettings().applyCurrentSettings();
    }

    private static boolean allIn(TestContext ctx, ResourceLocation font) {
        var texts = texts(editor(ctx)).stream()
                .filter(text -> !(text instanceof CodeEditor) && !INLINE_PROBE.equals(text.getId()))
                .toList();
        var off = texts.stream().filter(text -> !font.equals(fontOf(text))).toList();
        ctx.log("%d texts, %d not in %s%s".formatted(texts.size(), off.size(), font,
                off.isEmpty() ? "" : ", first: " + off.getFirst().getElementName() + " " + fontOf(off.getFirst())));
        return texts.size() > 10 && off.isEmpty();
    }

    private static List<UIElement> texts(Editor editor) {
        var mui = editor.getModularUI();
        return mui == null ? List.of() : texts(mui.getAllElements());
    }

    private static List<UIElement> textsUnder(UIElement root) {
        var mui = root.getModularUI();
        return mui == null ? List.of() : texts(mui.getAllElements().stream().filter(e -> isSelfOrDescendant(e, root)).toList());
    }

    private static List<UIElement> texts(List<UIElement> elements) {
        return elements.stream().filter(e -> fontOf(e) != null).toList();
    }

    private static boolean isSelfOrDescendant(UIElement element, UIElement root) {
        for (var e = element; e != null; e = e.getParent()) {
            if (e == root) return true;
        }
        return false;
    }

    private static boolean isShown(UIElement element) {
        for (var e = element; e != null; e = e.getParent()) {
            if (!e.isDisplayed() || !e.isVisible()) return false;
        }
        return true;
    }

    private static UIElement probe(TestContext ctx, String id) {
        return editor(ctx).getModularUI().getAllElements().stream()
                .filter(e -> id.equals(e.getId())).findFirst().orElseThrow();
    }

    private static List<UIElement> codeEditors(Editor editor) {
        return texts(editor).stream().filter(CodeEditor.class::isInstance).toList();
    }

    @Nullable
    private static ResourceLocation fontOf(UIElement element) {
        return switch (element) {
            case TextElement text -> text.getTextStyle().font();
            case TextField field -> field.getTextFieldStyle().font();
            case TextArea area -> area.getTextAreaStyle().font();
            default -> null;
        };
    }

    @Nullable
    private static ResourceLocation rootFont(Editor editor) {
        var mui = editor.getModularUI();
        return mui == null ? null : mui.ui.rootElement.getStyleBag().getComputed(PropertyRegistry.FONT);
    }

    private static List<Stylesheet> sheets(Editor editor) {
        var mui = editor.getModularUI();
        return mui == null ? List.of() : List.copyOf(mui.getStyleEngine().globalSheets);
    }

    private static List<Stylesheet> userSheets(Editor editor) {
        return sheets(editor).stream().filter(sheet -> sheet.getOrigin() == StyleOrigin.USER).toList();
    }

    private static Stylesheet theme(ResourceLocation location) {
        return StylesheetManager.INSTANCE.getStylesheet(location);
    }

    private static UIElement tooltipTarget(TestContext ctx) {
        return editor(ctx).getModularUI().getAllElements().stream()
                .filter(e -> !e.getStyle().tooltips().isEmpty() && e.getSizeWidth() > 0 && isShown(e))
                .findFirst().orElseThrow();
    }

    private static Dialog settingsDialog(TestContext ctx) {
        return editor(ctx).getModularUI().getAllElements().stream()
                .filter(Dialog.class::isInstance).map(Dialog.class::cast)
                .findFirst().orElseThrow();
    }

    private static AppearanceSettings appearance(TestContext ctx) {
        return AppearanceSettings.of(editor(ctx)).orElseThrow();
    }

    private static EditorWindow window(TestContext ctx) {
        return ctx.get(WINDOW);
    }

    private static Editor editor(TestContext ctx) {
        return window(ctx).getCurrentEditor();
    }
}
