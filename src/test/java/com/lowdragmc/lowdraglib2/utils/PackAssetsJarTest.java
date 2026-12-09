package com.lowdragmc.lowdraglib2.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A mod's jar read by its files' own names: a model's import names them after what is in the model, so a jar holds
 * capitals, spaces and Chinese, none of which a pack hands out. A mod is a jar once installed and a folder in its dev
 * run, and both have to give the same answers.
 */
class PackAssetsJarTest {
    private static final String ANIMATION = "cache/uuid/animation/A_TPose.es_animation.nbt";
    private static final String MATERIAL = "cache/uuid/material/材质.es_material.nbt";
    private static final String IN_SPACED_FOLDER = "Boss 技能/hit.es_prefab.nbt";

    @TempDir
    Path temp;

    @Test
    void aJarListsAndReadsNamesNoPackHandsOut() throws IOException {
        var jar = temp.resolve("demo.jar");
        try (var fs = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
            var root = fs.getPath("/assets/demo");
            write(root, ANIMATION);
            write(root, MATERIAL);
            write(root, IN_SPACED_FOLDER);
            write(root, "textures/block.png");
            write(root, "bad?name.nbt");
        }
        try (var fs = FileSystems.newFileSystem(jar)) {
            var root = fs.getPath("/assets/demo");
            var listed = PackAssets.list(List.of(root));
            assertEquals(List.of("Boss 技能", "cache", "textures"), listed.get("").folders());
            // a name no disk can hold is left out, not handed to the editor as a File that cannot be made
            assertEquals(List.of(), listed.get("").files());
            assertEquals(List.of("A_TPose.es_animation.nbt"), listed.get("cache/uuid/animation").files());
            assertEquals(List.of("材质.es_material.nbt"), listed.get("cache/uuid/material").files());
            assertEquals(List.of("hit.es_prefab.nbt"), listed.get("Boss 技能").files());

            for (var path : List.of(ANIMATION, MATERIAL, IN_SPACED_FOLDER)) {
                var file = PackAssets.find(root, path);
                assertEquals(path, Files.readString(file, StandardCharsets.UTF_8), path);
            }
            assertNull(PackAssets.find(root, "cache/uuid/animation/a_tpose.es_animation.nbt"),
                    "a jar's names are exact: the case a reference spells has to be the file's");
            assertNull(PackAssets.find(root, "cache"), "a folder is not a file");

            var suffixes = new HashSet<String>();
            PackAssets.addSuffixes(root, suffixes);
            assertTrue(suffixes.containsAll(List.of(".es_animation.nbt", ".es_material.nbt", ".es_prefab.nbt", ".png")),
                    suffixes::toString);
        }
    }

    @Test
    void aModsFolderInItsDevRunGivesTheSameAnswers() throws IOException {
        var root = temp.resolve("resources/assets/demo");
        write(root, ANIMATION);
        write(root, MATERIAL);
        write(root, IN_SPACED_FOLDER);
        var listed = PackAssets.list(List.of(root));
        assertEquals(List.of("Boss 技能", "cache"), listed.get("").folders());
        assertEquals(List.of("A_TPose.es_animation.nbt"), listed.get("cache/uuid/animation").files());
        assertEquals(List.of("hit.es_prefab.nbt"), listed.get("Boss 技能").files());
        assertEquals(MATERIAL, Files.readString(PackAssets.find(root, MATERIAL), StandardCharsets.UTF_8));
    }

    @Test
    void aPathNeverLeavesItsNamespace() throws IOException {
        var assets = temp.resolve("assets");
        write(assets.resolve("other"), "secret.nbt");
        var root = assets.resolve("demo");
        Files.createDirectories(root);
        assertNoFile(root, assets.resolve("other/secret.nbt").toString());

        var jar = temp.resolve("escape.jar");
        try (var fs = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
            write(fs.getPath("/assets/other"), "secret.nbt");
            Files.createDirectories(fs.getPath("/assets/demo"));
        }
        try (var fs = FileSystems.newFileSystem(jar)) {
            assertNoFile(fs.getPath("/assets/demo"), "/assets/other/secret.nbt");
        }
    }

    /** Neither a way out, nor the root itself, nor a name no path can hold: none is a file, and none throws. */
    private static void assertNoFile(Path root, String absolute) {
        for (var path : List.of("../other/secret.nbt", "../../assets/other/secret.nbt", absolute, "..\\other\\secret.nbt",
                "a?b", "", ".", "..")) {
            assertNull(PackAssets.find(root, path), path);
        }
    }

    @Test
    void whatADiskCannotHoldIsNoFilePath() {
        assertTrue(PackAssets.isFilePath("Boss 技能/A_TPose.es_animation.nbt"));
        assertTrue(PackAssets.isFilePath("材质.es_material.nbt"));
        assertFalse(PackAssets.isFilePath("bad?name.nbt"));
        assertFalse(PackAssets.isFilePath("a:b/c.nbt"));
        assertFalse(PackAssets.isFilePath("trailing./c.nbt"));
        assertFalse(PackAssets.isFilePath("a//c.nbt"));
    }

    /** A file whose content is its own path, so a read shows which file was read. */
    private static void write(Path root, String path) throws IOException {
        var file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, path, StandardCharsets.UTF_8);
    }
}
