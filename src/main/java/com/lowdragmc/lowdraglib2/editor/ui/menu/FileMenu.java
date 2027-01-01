package com.lowdragmc.lowdraglib2.editor.ui.menu;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.editor.keymap.EditorActions;
import com.lowdragmc.lowdraglib2.editor.project.ProjectType;
import com.lowdragmc.lowdraglib2.editor.resource.Resource;
import com.lowdragmc.lowdraglib2.editor.settings.BehaviorSettings;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.EditorProjectStore;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.syncdata.ISubscription;
import com.lowdragmc.lowdraglib2.utils.AssetFiles;
import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

public class FileMenu extends MenuTab {
    private final List<ProjectType> projectTypes = new ArrayList<>();
    private final List<BiConsumer<MenuTab, TreeBuilder.Menu>> newMenuCreators = new ArrayList<>();
    private final Map<ProjectType, List<String>> resourceExtensions = new HashMap<>();

    public FileMenu(Editor editor) {
        super(editor);
    }

    @Override
    protected TreeBuilder.Menu createDefaultMenu() {
        var menu = TreeBuilder.Menu.start();
        menu.branch("ldlib.gui.editor.menu.new", newMenu -> {
            for (var type : projectTypes) {
                newMenu.leaf(type.getIcon(), type.name, () -> {
                    // open a new project
                    editor.loadProject(type.newEmptyProject(), null);
                });
            }
            newMenu.crossLine();
            newMenuCreators.forEach(creator -> creator.accept(this, newMenu));
        });
        var keymap = editor.getKeymap();
        menu.leaf(Icons.OPEN_FILE,
                keymap.menuLabel(EditorActions.OPEN_PROJECT, "ldlib.gui.editor.menu.open"),
                this::onOpenProject);
        appendRecentProjects(menu);
        menu.crossLine();
        if (editor.getCurrentProject() != null) {
            if (editor.getCurrentProjectFile() != null) {
                // the chord comes from the keymap rather than the translation: it is the user's to change
                menu.leaf(Icons.SAVE, keymap.menuLabel(EditorActions.SAVE, "ldlib.gui.editor.tips.save"),
                        () -> editor.saveProject(null));
            }
            menu.leaf(Icons.SAVE, keymap.menuLabel(EditorActions.SAVE_AS, "ldlib.gui.editor.tips.save_as"),
                    () -> editor.saveAsProject(null));
        }
        menu.crossLine();
        return menu;
    }

    @Override
    protected TreeBuilder.Menu createMenu() {
        var menu = super.createMenu();
        menu.crossLine();
        menu.leaf(editor.getKeymap().menuLabel(EditorActions.SETTINGS, "editor.settings"),
                editor::openSettingsPanel);
        menu.crossLine();
        menu.leaf(editor.getKeymap().menuLabel(EditorActions.CLOSE_EDITOR, "editor.exit"), editor::exit);
        return menu;
    }

    @Override
    protected Component getComponent() {
        return Component.translatable("editor.file");
    }

    /**
     * Add a project type to the file menu. It will be displayed in the {@code new} branch
     * @param projectType the project type to add
     */
    public void addProjectProvider(ProjectType projectType) {
        this.projectTypes.add(projectType);
    }

    /**
     * Append new menu creator to attach additional leafs to the menu or remove existing ones.
     */
    public ISubscription registerNewMenuCreator(BiConsumer<MenuTab, TreeBuilder.Menu> newCreator) {
        this.newMenuCreators.add(newCreator);
        return () -> this.newMenuCreators.remove(newCreator);
    }

    /**
     * The recently opened projects, as a branch that opens one straight away. Only the projects this
     * menu's own types can open are listed — another editor's projects are none of its business.
     * Projects whose file is gone are already left out by the store, and the branch is skipped entirely
     * when none remain.
     */
    protected void appendRecentProjects(TreeBuilder.Menu menu) {
        var limit = BehaviorSettings.of(editor).getRecentProjectCount();
        if (limit <= 0) return;
        var recent = EditorProjectStore.getRecentProjects(projectTypes).stream().limit(limit).toList();
        if (recent.isEmpty()) return;
        menu.branch(Icons.HISTORY, "ldlib.gui.editor.menu.recent_projects", branch -> {
            for (var file : recent) {
                var type = getProjectType(file);
                // the folder is appended because several projects may well share a file name
                var parent = file.getParentFile();
                var label = Component.literal(file.getName());
                if (parent != null) {
                    label.append(Component.literal(" (" + parent.getName() + ")")
                            .withColor(ColorPattern.GRAY.color));
                }
                branch.leaf(type == null ? Icons.FILE : type.getIcon(file), label, () -> openProject(file));
            }
            branch.crossLine();
            branch.leaf(Icons.REMOVE, "ldlib.gui.editor.menu.recent_projects.clear",
                    () -> EditorProjectStore.clearRecentProjects(projectTypes));
        });
    }

    /**
     * The project type that can open the given file, out of the ones registered on this menu.
     *
     * @return the matching type, or null if no registered type recognises the file.
     */
    @Nullable
    public ProjectType getProjectType(@Nullable File file) {
        if (file == null) return null;
        // the name is matched before the file system is touched, this runs per entry of a file listing
        var name = file.getName();
        var type = projectTypes.stream()
                .filter(candidate -> name.endsWith(candidate.getSuffix()))
                .findFirst()
                .orElse(null);
        return type != null && AssetFiles.isFile(file) ? type : null;
    }

    /**
     * Loads a project file into the editor, exactly as the {@code open} entry of this menu does, prompt
     * about the currently open project included.
     *
     * @return false if the file is not a project of any registered type, so the caller can fall back.
     */
    public boolean openProject(File file) {
        var type = getProjectType(file);
        if (type == null) return false;
        try {
            type.openProject(editor, file);
        } catch (Exception e) {
            LDLib2.LOGGER.error("Failed to load the project {}: ", file, e);
            Dialog.showNotification("editor.error", "editor.loading_failed", null).show(editor);
        }
        return true;
    }

    /** The first type of project that has {@code file} as one of its resources. */
    @Nullable
    public ProjectType getTypeWithResource(File file) {
        for (var type : projectTypes) {
            var extensions = resourceExtensions.computeIfAbsent(type, FileMenu::resourceExtensions);
            if (extensions.stream().anyMatch(file.getName()::endsWith)) return type;
        }
        return null;
    }

    private static List<String> resourceExtensions(ProjectType type) {
        try {
            return type.newEmptyProject().getResources().resources.stream().map(Resource::getFileExtension).toList();
        } catch (RuntimeException e) {
            LDLib2.LOGGER.error("The resources of a {} are unknown", type.getSuffix(), e);
            return List.of();
        }
    }

    /** With no project open, a new one that has {@code file} as one of its resources. Not for a file that is a project itself. */
    public boolean newProjectFor(File file) {
        var type = editor.getCurrentProject() == null && getProjectType(file) == null ? getTypeWithResource(file) : null;
        if (type != null) editor.loadProject(type.newEmptyProject(), null);
        return type != null;
    }

    /** Opens the load-project dialog, as the {@code open} entry of this menu does. */
    public void onOpenProject() {
        var suffixes = projectTypes.stream().map(ProjectType::getSuffix).toArray(String[]::new);
        Dialog.showFileDialog("ldlib.gui.editor.tips.load_project", LDLib2.getAssetsDir(), true,
                Dialog.suffixFilter(suffixes), r -> {
                    if (r != null) {
                        openProject(r);
                    }
                }).show(editor);
    }

}
