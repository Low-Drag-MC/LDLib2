package com.lowdragmc.lowdraglib2.test.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.editor.resource.ColorsResource;
import com.lowdragmc.lowdraglib2.editor.resource.FilePath;
import com.lowdragmc.lowdraglib2.editor.resource.FileResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.ResourceInstance;
import com.lowdragmc.lowdraglib2.editor.ui.browser.ResourceBehaviorCache;
import com.lowdragmc.lowdraglib2.utils.AssetMirror;
import com.lowdragmc.lowdraglib2.utils.AssetMounts;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A namespace's files in a folder of its own ({@link AssetMounts}): references resolve there and are spelled back
 * through the namespace, a read-only mount takes no writes, its folders are offered as providers, and a mod's copy
 * ({@link AssetMirror}) is made, kept, replaced and removed as its mod file changes.
 */
@GameTestHolder(LDLib2.MOD_ID)
public class AssetMountsTest {

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void referencesResolveThroughTheMount(GameTestHelper helper) {
        var namespace = "ldlib2_mount_resolve";
        var directory = makeDirectory("mount_resolve");
        try {
            AssetMounts.mount(namespace, directory, true, AssetMounts.Kind.CUSTOM, namespace);
            var reference = "./ldlib2/assets/" + namespace + "/sub/sample.color.nbt";
            var file = new File(directory, "sub/sample.color.nbt");
            writeResource(file, 0x123456);

            var path = new FilePath(reference);
            helper.assertTrue(sameFile(path.file, file), "Resolved to " + path.file + ", not " + file);
            helper.assertTrue(ResourceLocation.fromNamespaceAndPath(namespace, "sub/sample.color.nbt")
                    .equals(path.getLocation()), "Located at " + path.getLocation());
            // the browser lists files spelled from its root, a saved reference may be absolute: all one reference
            helper.assertTrue(reference.equals(new FilePath(file).getPath()), "Spelled " + new FilePath(file).getPath());
            helper.assertTrue(reference.equals(new FilePath(file.getAbsoluteFile()).getPath()),
                    "Spelled " + new FilePath(file.getAbsoluteFile()).getPath() + " from the absolute file");
            var gameRelative = "./" + Platform.getGamePath().toAbsolutePath().normalize()
                    .relativize(file.toPath().toAbsolutePath().normalize()).toString().replace('\\', '/');
            helper.assertTrue(reference.equals(FilePath.toGameRelative(gameRelative)),
                    "Spelled " + FilePath.toGameRelative(gameRelative) + " from " + gameRelative);

            var value = instance().getResource(path);
            helper.assertTrue(Objects.equals(value, 0x123456), "Read " + value + " through the reference");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            AssetMounts.unmount(namespace);
            deleteRecursively(directory);
        }
    }

    /**
     * A reference into the namespace is a file in its mount only, never also one in the namespace's game folder. (The
     * resource pack tier behind the files still finds that folder: LDLib2 adds {@code ldlib2/} as a pack.)
     */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aMountedNamespaceHasOneHome(GameTestHelper helper) {
        var namespace = "ldlib2_mount_home";
        var directory = makeDirectory("mount_home");
        var shadowed = new File(LDLib2.getAssetsDir(), namespace);
        try {
            writeResource(new File(shadowed, "sample.color.nbt"), 1);
            AssetMounts.mount(namespace, directory, true, AssetMounts.Kind.CUSTOM, namespace);
            var path = new FilePath("./ldlib2/assets/" + namespace + "/sample.color.nbt");
            helper.assertTrue(sameFile(path.file, new File(directory, "sample.color.nbt")),
                    "Resolved to " + path.file + " beside the mount");
            AssetMounts.unmount(namespace);
            var unmounted = new FilePath("./ldlib2/assets/" + namespace + "/sample.color.nbt");
            helper.assertTrue(sameFile(unmounted.file, new File(shadowed, "sample.color.nbt")),
                    "Unmounted, the namespace is not back in the game folder: " + unmounted.file);
            helper.assertTrue(Objects.equals(instance().getResource(unmounted), 1), "Not read from the game folder");

            var refused = false;
            try {
                AssetMounts.mount(namespace, new File(LDLib2.getAssetsDir(), "elsewhere"), true,
                        AssetMounts.Kind.CUSTOM, namespace);
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            helper.assertTrue(refused, "A mount under ldlib2/assets was made");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            AssetMounts.unmount(namespace);
            deleteRecursively(directory);
            deleteRecursively(shadowed);
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aReadOnlyMountTakesNoWrites(GameTestHelper helper) {
        var namespace = "ldlib2_mount_read_only";
        var directory = makeDirectory("mount_read_only");
        try {
            var file = new File(directory, "sub/sample.color.nbt");
            writeResource(file, 1);
            AssetMounts.mount(namespace, directory, false, AssetMounts.Kind.CUSTOM, namespace);
            var path = new FilePath("./ldlib2/assets/" + namespace + "/sub/sample.color.nbt");
            var instance = instance();
            helper.assertTrue(Objects.equals(instance.getResource(path), 1), "Not read from the read-only mount");
            helper.assertFalse(instance.writeUnowned(path, 2), "Written straight to the read-only mount");

            var provider = new FileResourceProvider<Integer>(instance, file.getParentFile());
            helper.assertTrue(provider.isReadOnly(), "A provider in the mount is not read-only");
            helper.assertFalse(provider.supportAdd(), "Resources can be added");
            helper.assertFalse(provider.canEdit(path), "Resources can be edited");
            helper.assertFalse(provider.canRename(path), "Resources can be renamed");
            helper.assertFalse(provider.canRemove(path), "Resources can be removed");
            // copied out is how one is made one's own
            helper.assertTrue(provider.canCopy(path), "Resources cannot be copied");
            helper.assertFalse(provider.addResource(provider.createSubPath("other"), 3), "A resource was added");
            helper.assertTrue(provider.removeResource(path) == null && file.isFile(), "The resource was removed");

            instance.clearCache();
            helper.assertTrue(Objects.equals(instance.getResource(path), 1), "The file changed");
            helper.assertFalse(new File(directory, "sub/other.color.nbt").exists(), "A file was made");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            AssetMounts.unmount(namespace);
            deleteRecursively(directory);
        }
    }

    /**
     * Each folder of a mount holding a type's files is a provider of that type, named after the mount, and the one
     * the asset browser takes for the folder rather than a second over the same files.
     */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aMountsFoldersAreProviders(GameTestHelper helper) {
        var namespace = "ldlib2_mount_folders";
        var directory = makeDirectory("mount_folders");
        try {
            writeResource(new File(directory, "sub/a.color.nbt"), 1);
            writeResource(new File(directory, "deeper/inner/b.color.nbt"), 2);
            Files.createDirectories(new File(directory, "other").toPath());
            Files.writeString(new File(directory, "other/notes.txt").toPath(), "");
            AssetMounts.mount(namespace, directory, false, AssetMounts.Kind.CUSTOM, "Folders");

            var instance = new ResourceInstance<>(ColorsResource.INSTANCE);
            var names = new HashSet<String>();
            FileResourceProvider<?> sub = null;
            for (var provider : instance.getBuiltinProviders().getOrDefault(FileResourceProvider.TYPE, List.of())) {
                if (!(provider instanceof FileResourceProvider<?> files)) continue;
                var mount = AssetMounts.containing(files.resourceLocation);
                if (mount == null || !namespace.equals(mount.getNamespace())) continue;
                names.add(files.getName());
                if (files.getName().equals("Folders/sub")) {
                    sub = files;
                }
            }
            helper.assertTrue(names.equals(Set.of("Folders/sub", "Folders/deeper/inner")), "Providers named " + names);
            helper.assertTrue(sub != null && sub.isReadOnly(), "The provider is not read-only");
            helper.assertTrue(ResourceBehaviorCache.findFileProvider(instance, new File(directory, "sub")) == sub,
                    "The browser would not share the folder's provider");
            var path = new FilePath("./ldlib2/assets/" + namespace + "/sub/a.color.nbt");
            helper.assertTrue(instance.listAllResources().stream().anyMatch(entry -> entry.getKey().equals(path)),
                    "The mount's resource is not listed");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            AssetMounts.unmount(namespace);
            deleteRecursively(directory);
        }
    }

    /**
     * A provider added by hand over a mount's folder is saved as the namespace spells it and comes back to the mount's
     * folder, not the game folder the spelling names; and once the folder has a provider of its own, not twice.
     */
    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aProviderOverAMountComesBackToIt(GameTestHelper helper) {
        var namespace = "ldlib2_mount_saved";
        var directory = makeDirectory("mount_saved");
        var empty = new File(directory, "empty");
        var full = new File(directory, "full");
        try {
            Files.createDirectories(empty.toPath());
            writeResource(new File(full, "a.color.nbt"), 1);
            AssetMounts.mount(namespace, directory, true, AssetMounts.Kind.CUSTOM, namespace);

            var instance = new ResourceInstance<>(ColorsResource.INSTANCE);
            var byHand = new FileResourceProvider<>(instance, empty);
            var saved = byHand.serializeNBT();
            helper.assertTrue(("./ldlib2/assets/" + namespace + "/empty").equals(saved.getString("location")),
                    "Saved as " + saved.getString("location"));
            var restored = FileResourceProvider.fromNBT(instance, saved);
            helper.assertTrue(sameFile(restored.resourceLocation, empty),
                    "Restored over " + restored.resourceLocation + ", not " + empty);

            instance.addCustomProvider(byHand);
            instance.addCustomProvider(new FileResourceProvider<>(instance, full));
            var data = instance.serializeNBT(Platform.getFrozenRegistry());
            var again = new ResourceInstance<>(ColorsResource.INSTANCE);
            again.deserializeNBT(Platform.getFrozenRegistry(), data);
            var folders = new HashSet<String>();
            for (var provider : again.getCustomProviders().getOrDefault(FileResourceProvider.TYPE, List.of())) {
                if (provider instanceof FileResourceProvider<?> files
                        && AssetMounts.containing(files.resourceLocation) != null) {
                    folders.add(files.resourceLocation.getName());
                }
            }
            helper.assertTrue(folders.equals(Set.of("empty")),
                    "Restored by hand over the mount's " + folders + ", the builtin one covering full/");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            AssetMounts.unmount(namespace);
            deleteRecursively(directory);
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aCopyFollowsItsModFile(GameTestHelper helper) {
        var directory = makeDirectory("mirror");
        var jar = new File(directory, "mod.jar").toPath();
        var mods = new File(directory, "mods");
        var target = new File(mods, "ldlib2_mirror_test");
        var stamp = new File(mods, "ldlib2_mirror_test.stamp");
        try {
            try (var zip = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
                var assets = zip.getPath("assets", "ldlib2_mirror_test");
                Files.createDirectories(assets.resolve("sub"));
                Files.writeString(assets.resolve("sub/a.txt"), "first");
                Files.writeString(assets.resolve("gone.txt"), "");
            }
            try (var zip = FileSystems.newFileSystem(jar)) {
                var assets = zip.getPath("assets", "ldlib2_mirror_test");
                helper.assertTrue(AssetMirror.mirror(assets, target, "v1"), "Not copied");
                helper.assertTrue("first".equals(read(new File(target, "sub/a.txt"))), "Copied wrong");
                helper.assertFalse(AssetMirror.mirror(assets, target, "v1"), "Copied again for the same stamp");
            }
            try (var zip = FileSystems.newFileSystem(jar)) {
                var assets = zip.getPath("assets", "ldlib2_mirror_test");
                Files.writeString(assets.resolve("sub/a.txt"), "second");
                Files.delete(assets.resolve("gone.txt"));
            }
            try (var zip = FileSystems.newFileSystem(jar)) {
                var assets = zip.getPath("assets", "ldlib2_mirror_test");
                helper.assertTrue(AssetMirror.mirror(assets, target, "v2"), "Not copied for a new stamp");
            }
            helper.assertTrue("second".equals(read(new File(target, "sub/a.txt"))), "The copy kept the old file");
            helper.assertFalse(new File(target, "gone.txt").exists(), "The copy kept a file the mod no longer has");
            helper.assertFalse(new File(mods, "ldlib2_mirror_test.copying").exists(), "The copy left its scratch");

            var foreign = new File(mods, "not_a_copy");
            Files.createDirectories(foreign.toPath());
            AssetMirror.removeStale(mods, Set.of("ldlib2_mirror_test"));
            helper.assertTrue(target.isDirectory() && stamp.isFile(), "A kept copy was removed");
            AssetMirror.removeStale(mods, Set.of());
            helper.assertFalse(target.exists() || stamp.exists(), "A stale copy was kept");
            helper.assertTrue(foreign.isDirectory(), "A folder with no stamp was removed");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    private static ResourceInstance<Integer> instance() {
        var instance = ColorsResource.INSTANCE.getResourceInstance();
        instance.clearCache();
        return instance;
    }

    private static File makeDirectory(String name) {
        var directory = new File(Platform.getGamePath().toFile(), LDLib2.MOD_ID + "/gametest/" + name);
        deleteRecursively(directory);
        directory.mkdirs();
        return directory;
    }

    private static void writeResource(File file, int value) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        var tag = new CompoundTag();
        tag.putString("type", "color");
        tag.put("data", IntTag.valueOf(value));
        NbtIo.write(tag, file.toPath());
    }

    private static String read(File file) throws IOException {
        return Files.readString(file.toPath(), StandardCharsets.UTF_8);
    }

    private static boolean sameFile(File a, File b) {
        return a.toPath().toAbsolutePath().normalize().equals(b.toPath().toAbsolutePath().normalize());
    }

    private static void deleteRecursively(File file) {
        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath())) {
            var children = file.listFiles();
            if (children != null) {
                for (var child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }
}
