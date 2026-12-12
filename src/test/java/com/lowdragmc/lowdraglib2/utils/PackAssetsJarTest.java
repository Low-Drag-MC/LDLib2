package com.lowdragmc.lowdraglib2.utils;

import net.neoforged.fml.jarcontents.JarContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        try (var contents = JarContents.ofPath(jar)) {
            var listed = PackAssets.listJars(List.of(contents), "demo");
            assertEquals(List.of("Boss 技能", "cache", "textures"), listed.get("").folders());
            // a name no disk can hold is left out, not handed to the editor as a File that cannot be made
            assertEquals(List.of(), listed.get("").files());
            assertEquals(List.of("A_TPose.es_animation.nbt"), listed.get("cache/uuid/animation").files());
            assertEquals(List.of("材质.es_material.nbt"), listed.get("cache/uuid/material").files());
            assertEquals(List.of("hit.es_prefab.nbt"), listed.get("Boss 技能").files());

            for (var path : List.of(ANIMATION, MATERIAL, IN_SPACED_FOLDER)) {
                assertEquals(path, read(contents, path), path);
            }
            assertFalse(PackAssets.holds(contents, "demo", "cache/uuid/animation/a_tpose.es_animation.nbt"),
                    "a jar's names are exact: the case a reference spells has to be the file's");
            assertFalse(PackAssets.holds(contents, "demo", "cache"), "a folder is not a file");

            var suffixes = PackAssets.scan(contents).get("demo");
            assertTrue(suffixes.containsAll(List.of(".es_animation.nbt", ".es_material.nbt", ".es_prefab.nbt", ".png")),
                    suffixes::toString);
        }
    }

    @Test
    void aModsFolderInItsDevRunGivesTheSameAnswers() throws IOException {
        var resources = temp.resolve("resources");
        var root = resources.resolve("assets/demo");
        write(root, ANIMATION);
        write(root, MATERIAL);
        write(root, IN_SPACED_FOLDER);
        try (var contents = JarContents.ofPath(resources)) {
            var listed = PackAssets.listJars(List.of(contents), "demo");
            assertEquals(List.of("Boss 技能", "cache"), listed.get("").folders());
            assertEquals(List.of("A_TPose.es_animation.nbt"), listed.get("cache/uuid/animation").files());
            assertEquals(List.of("hit.es_prefab.nbt"), listed.get("Boss 技能").files());
            assertEquals(MATERIAL, read(contents, MATERIAL));
            assertFalse(PackAssets.holds(contents, "demo", "cache"), "a folder is not a file");
        }
    }

    @Test
    void aPathNeverLeavesItsNamespace() throws IOException {
        var resources = temp.resolve("resources");
        write(resources.resolve("assets/other"), "secret.nbt");
        Files.createDirectories(resources.resolve("assets/demo"));
        try (var contents = JarContents.ofPath(resources)) {
            assertNoFile(contents, resources.resolve("assets/other/secret.nbt").toString());
        }

        var jar = temp.resolve("escape.jar");
        try (var fs = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
            write(fs.getPath("/assets/other"), "secret.nbt");
            write(fs.getPath("/assets/demo"), "kept.nbt");
        }
        try (var contents = JarContents.ofPath(jar)) {
            assertNoFile(contents, "/assets/other/secret.nbt");
        }
    }

    /** Neither a way out, nor the root itself, nor a name no path can hold: none is a file, and none throws. */
    private static void assertNoFile(JarContents contents, String absolute) {
        for (var path : List.of("../other/secret.nbt", "../../assets/other/secret.nbt", absolute, "..\\other\\secret.nbt",
                "a?b", "", ".", "..")) {
            assertFalse(PackAssets.holds(contents, "demo", path), path);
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

    private static String read(JarContents contents, String path) throws IOException {
        assertTrue(PackAssets.holds(contents, "demo", path), path);
        try (var stream = PackAssets.openFile(contents, "assets/demo/" + path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** A file whose content is its own path, so a read shows which file was read. */
    private static void write(Path root, String path) throws IOException {
        var file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, path, StandardCharsets.UTF_8);
    }
}
