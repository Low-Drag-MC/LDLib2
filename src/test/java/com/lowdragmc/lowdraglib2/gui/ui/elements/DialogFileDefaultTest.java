package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.gui.util.FileNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DialogFileDefaultTest {
    @TempDir
    Path tempDir;

    @Test
    void selectorDefaultResolvesVisibleFileAndPrefillsPath() throws IOException {
        var folder = Files.createDirectories(tempDir.resolve("folder"));
        var file = Files.writeString(folder.resolve("image.png"), "content").toFile();
        var root = new FileNode(tempDir.toFile());

        var selection = FileDialogDefaults.resolve(root, true, file);

        var selected = selection.selectedNode();
        assertNotNull(selected);
        assertEquals(file.getCanonicalFile(), selected.getKey().getCanonicalFile());
        assertEquals(file.toString(), selection.text());
    }

    @Test
    void selectorDefaultFilteredOutDoesNotSelectOrPrefill() throws IOException {
        var file = Files.writeString(tempDir.resolve("filtered.tmp"), "content").toFile();
        var root = new FileNode(tempDir.toFile()).setValid(node -> !node.getKey().getName().endsWith(".tmp"));

        var selection = FileDialogDefaults.resolve(root, true, file);

        assertNull(selection.selectedNode());
        assertEquals("", selection.text());
    }

    @Test
    void createDefaultFileSelectsParentDirectoryAndPrefillsFileName() throws IOException {
        var folder = Files.createDirectories(tempDir.resolve("folder")).toFile();
        var defaultFile = new File(folder, "new-file.json");
        var root = new FileNode(tempDir.toFile());

        var selection = FileDialogDefaults.resolve(root, false, defaultFile);

        var selected = selection.selectedNode();
        assertNotNull(selected);
        assertEquals(folder.getCanonicalFile(), selected.getKey().getCanonicalFile());
        assertEquals("new-file.json", selection.text());
    }

    @Test
    void createDefaultDirectorySelectsDirectoryAndLeavesFileNameEmpty() throws IOException {
        var folder = Files.createDirectories(tempDir.resolve("folder")).toFile();
        var root = new FileNode(tempDir.toFile());

        var selection = FileDialogDefaults.resolve(root, false, folder);

        var selected = selection.selectedNode();
        assertNotNull(selected);
        assertEquals(folder.getCanonicalFile(), selected.getKey().getCanonicalFile());
        assertEquals("", selection.text());
    }

    /** Several folders side by side: a default in any of them is found under its own, and none outside them. */
    @Test
    void aDefaultIsFoundInWhicheverFolderHoldsIt() throws IOException {
        var first = Files.createDirectories(tempDir.resolve("first")).toFile();
        var second = Files.createDirectories(tempDir.resolve("elsewhere/second")).toFile();
        var inner = Files.createDirectories(tempDir.resolve("elsewhere/second/inner")).toFile();
        var outside = Files.createDirectories(tempDir.resolve("elsewhere/outside")).toFile();
        var root = FileNode.ofFolders(first, List.of(first, second));

        var selection = FileDialogDefaults.resolve(root, false, new File(inner, "new-file.json"));

        var selected = selection.selectedNode();
        assertNotNull(selected);
        assertEquals(inner.getCanonicalFile(), selected.getKey().getCanonicalFile());
        assertEquals(2, selected.getDimension(), "under the second folder's row, not the hidden top");
        assertEquals("new-file.json", selection.text());
        assertNull(FileDialogDefaults.resolve(root, false, outside).selectedNode());
    }

    @Test
    void aPathIsInsideWhenAnyFolderHoldsIt() {
        var first = tempDir.resolve("first").toFile();
        var second = tempDir.resolve("elsewhere/second").toFile();

        assertTrue(FileDialogActions.isWithinAny(List.of(first, second), new File(second, "a/b.json")));
        assertTrue(FileDialogActions.isWithinAny(List.of(first, second), new File(first, "c.json")));
        assertFalse(FileDialogActions.isWithinAny(
                List.of(first, second), tempDir.resolve("elsewhere/secondary/d.json").toFile()));
    }
}
