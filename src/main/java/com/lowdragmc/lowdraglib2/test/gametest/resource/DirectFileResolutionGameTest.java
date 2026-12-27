package com.lowdragmc.lowdraglib2.test.gametest.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.editor.resource.ColorsResource;
import com.lowdragmc.lowdraglib2.editor.resource.FilePath;
import com.lowdragmc.lowdraglib2.editor.resource.FileResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.IResourcePath;
import com.lowdragmc.lowdraglib2.editor.resource.ResourceInstance;
import com.lowdragmc.lowdraglib2.editor.resource.UIResource;
import com.lowdragmc.lowdraglib2.utils.AssetMounts;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Objects;

/**
 * A resource file inside the game directory must resolve even when no provider is registered for its
 * folder — that is what lets the asset browser create resources anywhere. These tests cover the tier
 * itself, its caching, and above all that it never shadows a registered provider or leaks into the
 * resource enumeration.
 */
public final class DirectFileResolutionGameTest {
    private static final String RESOLVES_FILE_OUTSIDE_ANY_PROVIDER = "direct_file_resolution_resolves_file_outside_any_provider";
    private static final String REJECTS_WRONG_TYPE_ENVELOPE = "direct_file_resolution_rejects_wrong_type_envelope";
    private static final String REJECTS_OUTSIDE_GAME_DIR = "direct_file_resolution_rejects_outside_game_dir";
    private static final String PICKS_UP_EXTERNAL_EDITS = "direct_file_resolution_picks_up_external_edits";
    private static final String NEGATIVE_CACHE_DOES_NOT_BLOCK_CREATION = "direct_file_resolution_negative_cache_does_not_block_creation";
    private static final String REGISTERED_PROVIDER_STILL_WINS = "direct_file_resolution_registered_provider_still_wins";
    private static final String LIST_ALL_RESOURCES_UNAFFECTED = "direct_file_resolution_list_all_resources_unaffected";
    private static final String UNLISTED_PROVIDER_MAPS_VALUE_TO_PATH = "direct_file_resolution_unlisted_provider_maps_value_to_path";
    private static final String PROVIDERS_VERSION_MOVES_ON_ADD_AND_REMOVE = "direct_file_resolution_providers_version_moves_on_add_and_remove";
    private static final String RESOLVES_FILE_BY_ITS_LOCATION = "direct_file_resolution_resolves_file_by_its_location";
    private static final String FALLS_BACK_TO_THE_MODS_FILE = "direct_file_resolution_falls_back_to_the_mods_file";

    private DirectFileResolutionGameTest() {
    }

    static void registerFunctions() {
        ResourceGameTests.registerFunction(RESOLVES_FILE_OUTSIDE_ANY_PROVIDER, DirectFileResolutionGameTest::resolvesFileOutsideAnyProvider);
        ResourceGameTests.registerFunction(REJECTS_WRONG_TYPE_ENVELOPE, DirectFileResolutionGameTest::rejectsWrongTypeEnvelope);
        ResourceGameTests.registerFunction(REJECTS_OUTSIDE_GAME_DIR, DirectFileResolutionGameTest::rejectsOutsideGameDir);
        ResourceGameTests.registerFunction(PICKS_UP_EXTERNAL_EDITS, DirectFileResolutionGameTest::picksUpExternalEdits);
        ResourceGameTests.registerFunction(NEGATIVE_CACHE_DOES_NOT_BLOCK_CREATION, DirectFileResolutionGameTest::negativeCacheDoesNotBlockCreation);
        ResourceGameTests.registerFunction(REGISTERED_PROVIDER_STILL_WINS, DirectFileResolutionGameTest::registeredProviderStillWins);
        ResourceGameTests.registerFunction(LIST_ALL_RESOURCES_UNAFFECTED, DirectFileResolutionGameTest::listAllResourcesUnaffected);
        ResourceGameTests.registerFunction(UNLISTED_PROVIDER_MAPS_VALUE_TO_PATH, DirectFileResolutionGameTest::unlistedProviderMapsValueToPath);
        ResourceGameTests.registerFunction(PROVIDERS_VERSION_MOVES_ON_ADD_AND_REMOVE, DirectFileResolutionGameTest::providersVersionMovesOnAddAndRemove);
        ResourceGameTests.registerFunction(RESOLVES_FILE_BY_ITS_LOCATION, DirectFileResolutionGameTest::resolvesFileByItsLocation);
        ResourceGameTests.registerFunction(FALLS_BACK_TO_THE_MODS_FILE, DirectFileResolutionGameTest::fallsBackToTheModsFile);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = ResourceGameTests.defaultTestData(environment, "empty");
        ResourceGameTests.registerFunctionTest(event, RESOLVES_FILE_OUTSIDE_ANY_PROVIDER, ResourceGameTests.functionKey(RESOLVES_FILE_OUTSIDE_ANY_PROVIDER), testData);
        ResourceGameTests.registerFunctionTest(event, REJECTS_WRONG_TYPE_ENVELOPE, ResourceGameTests.functionKey(REJECTS_WRONG_TYPE_ENVELOPE), testData);
        ResourceGameTests.registerFunctionTest(event, REJECTS_OUTSIDE_GAME_DIR, ResourceGameTests.functionKey(REJECTS_OUTSIDE_GAME_DIR), testData);
        ResourceGameTests.registerFunctionTest(event, PICKS_UP_EXTERNAL_EDITS, ResourceGameTests.functionKey(PICKS_UP_EXTERNAL_EDITS), testData);
        ResourceGameTests.registerFunctionTest(event, NEGATIVE_CACHE_DOES_NOT_BLOCK_CREATION, ResourceGameTests.functionKey(NEGATIVE_CACHE_DOES_NOT_BLOCK_CREATION), testData);
        ResourceGameTests.registerFunctionTest(event, REGISTERED_PROVIDER_STILL_WINS, ResourceGameTests.functionKey(REGISTERED_PROVIDER_STILL_WINS), testData);
        ResourceGameTests.registerFunctionTest(event, LIST_ALL_RESOURCES_UNAFFECTED, ResourceGameTests.functionKey(LIST_ALL_RESOURCES_UNAFFECTED), testData);
        ResourceGameTests.registerFunctionTest(event, UNLISTED_PROVIDER_MAPS_VALUE_TO_PATH, ResourceGameTests.functionKey(UNLISTED_PROVIDER_MAPS_VALUE_TO_PATH), testData);
        ResourceGameTests.registerFunctionTest(event, PROVIDERS_VERSION_MOVES_ON_ADD_AND_REMOVE, ResourceGameTests.functionKey(PROVIDERS_VERSION_MOVES_ON_ADD_AND_REMOVE), testData);
        ResourceGameTests.registerFunctionTest(event, RESOLVES_FILE_BY_ITS_LOCATION, ResourceGameTests.functionKey(RESOLVES_FILE_BY_ITS_LOCATION), testData);
        ResourceGameTests.registerFunctionTest(event, FALLS_BACK_TO_THE_MODS_FILE, ResourceGameTests.functionKey(FALLS_BACK_TO_THE_MODS_FILE), testData);
    }

    public static void resolvesFileOutsideAnyProvider(GameTestHelper helper) {
        var directory = makeDirectory("direct_basic");
        try {
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "color", 0x123456);
            var path = new FilePath(file);
            if (!path.getPath().startsWith("./")) {
                helper.fail("Expected a game relative path, got " + path.getPath());
                return;
            }
            var instance = instance();
            var value = instance.getResource(path);
            if (!Objects.equals(value, 0x123456)) {
                helper.fail("Expected 0x123456, got " + value);
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    /** A resource named by its location is its namespace's own file, wherever that folder is and whatever is done to it. */
    public static void resolvesFileByItsLocation(GameTestHelper helper) {
        var namespace = "gametest_by_location";
        var own = new File(LDLib2.getAssetsDir(), namespace);
        var mounted = makeDirectory("direct_by_location");
        var outside = new File(LDLib2.getAssetsDir(), "gametest_outside.color.nbt");
        var path = new FilePath(Identifier.fromNamespaceAndPath(namespace, "ui/a.color.nbt"));
        var parsed = IResourcePath.parse(path.getPathWithType());
        try {
            helper.assertTrue("file(assets/gametest_by_location/ui/a.color.nbt)".equals(path.getPathWithType()),
                    "Saved as " + path.getPathWithType());
            for (var folder : List.of(own, mounted)) {
                if (folder == mounted) AssetMounts.mount(namespace, mounted, namespace);
                var file = new File(folder, "ui/a.color.nbt");
                file.getParentFile().mkdirs();
                for (var spelling : List.of(path, parsed)) {
                    for (int color = 1; color <= 2; color++) {
                        writeResource(file, "color", color);
                        instance().clearCache();
                        var read = instance().getResource(spelling);
                        helper.assertTrue(Objects.equals(read, color), spelling + " read " + read + ", not " + color);
                    }
                    helper.assertTrue(instance().writeUnowned(spelling, 3), spelling + " was not written");
                    instance().clearCache();
                    helper.assertTrue(Objects.equals(instance().getResource(new FilePath(file)), 3),
                            spelling + " was written to another file");
                    file.delete();
                    instance().clearCache();
                    helper.assertTrue(instance().getResource(spelling) == null, spelling + " is still read once deleted");
                }
            }
            AssetMounts.unmount(namespace);

            writeResource(outside, "color", 1);
            for (var location : List.of(Identifier.fromNamespaceAndPath(namespace, "../" + outside.getName()),
                    Identifier.fromNamespaceAndPath(".", outside.getName()))) {
                helper.assertTrue(instance().getResource(new FilePath(location)) == null, location + " left its namespace");
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            AssetMounts.unmount(namespace);
            outside.delete();
            deleteRecursively(own);
            deleteRecursively(mounted);
            instance().clearCache();
        }
    }

    /** A file in the game folder that does not hold the resource falls back to the one the mod ships. */
    public static void fallsBackToTheModsFile(GameTestHelper helper) {
        var file = new File(LDLib2.getAssetsDir(), LDLib2.MOD_ID + "/resources/examples/example_layout.ui.nbt");
        helper.assertFalse(file.exists(), "The game folder holds " + file + ", the mod's cannot be tested");
        var folder = file.getParentFile();
        var made = !folder.exists();
        var instance = UIResource.INSTANCE.getResourceInstance();
        try {
            folder.mkdirs();
            writeResource(file, "color", 1);
            instance.clearCache();
            for (var path : List.of(new FilePath(file), new FilePath(LDLib2.id("resources/examples/example_layout.ui.nbt")))) {
                helper.assertTrue(instance.getResource(path) != null, "The mod's is not read by " + path.getPath());
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            file.delete();
            if (made) folder.delete();
            instance.clearCache();
        }
    }

    /** A file whose envelope declares another resource type must not be loaded. */
    public static void rejectsWrongTypeEnvelope(GameTestHelper helper) {
        var directory = makeDirectory("direct_wrong_type");
        try {
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "texture", 0x123456);
            if (instance().getResource(new FilePath(file)) != null) {
                helper.fail("A foreign envelope was loaded as a color");
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    /**
     * Resource paths are decoded from project data that can come from anywhere, so the tier must stay
     * inside the game directory.
     */
    public static void rejectsOutsideGameDir(GameTestHelper helper) {
        var directory = new File(System.getProperty("java.io.tmpdir"), "ldlib-direct-test");
        try {
            directory.mkdirs();
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "color", 0x123456);
            if (instance().getResource(new FilePath(file)) != null) {
                helper.fail("A file outside the game directory was loaded");
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    /** Editing a file outside the editor is picked up once the shared cache is dropped. */
    public static void picksUpExternalEdits(GameTestHelper helper) {
        var directory = makeDirectory("direct_external_edit");
        try {
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "color", 1);
            var instance = instance();
            var path = new FilePath(file);
            if (!Objects.equals(instance.getResource(path), 1)) {
                helper.fail("Initial value was not read");
                return;
            }
            writeResource(file, "color", 2);
            instance.clearCache();
            if (!Objects.equals(instance.getResource(path), 2)) {
                helper.fail("The external edit was not picked up");
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    /** A missing path is cached as such, but creating the file must still make it resolvable. */
    public static void negativeCacheDoesNotBlockCreation(GameTestHelper helper) {
        var directory = makeDirectory("direct_negative_cache");
        try {
            var file = new File(directory, "sample.color.nbt");
            var instance = instance();
            var path = new FilePath(file);
            if (instance.getResource(path) != null) {
                helper.fail("A missing file resolved to a value");
                return;
            }
            writeResource(file, "color", 7);
            instance.clearCache();
            if (!Objects.equals(instance.getResource(path), 7)) {
                helper.fail("The newly created file did not resolve");
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    /**
     * The fallback runs after the registered providers, so a provider's in-memory value keeps winning
     * over whatever happens to be on disk.
     */
    public static void registeredProviderStillWins(GameTestHelper helper) {
        var directory = makeDirectory("direct_provider_wins");
        var instance = instance();
        FileResourceProvider<Integer> provider = null;
        try {
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "color", 111);
            provider = new FileResourceProvider<>(instance, directory);
            instance.addBuiltinProvider(provider);
            instance.clearCache();
            // the provider reads on demand, so take the value once to put 111 in its own contents
            if (!Objects.equals(instance.getResource(new FilePath(file)), 111)) {
                helper.fail("The provider did not load the initial value");
                return;
            }
            // change the file behind the provider's back, without letting it rescan
            writeResource(file, "color", 222);
            // only the instance level cache goes: the provider keeps what it read, so 222 can surface
            // only if the direct file tier runs ahead of it
            instance.clearCache();
            var value = instance.getResource(new FilePath(file));
            if (!Objects.equals(value, 111)) {
                helper.fail("Expected the provider's value 111, got " + value);
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            if (provider != null) {
                instance.removeBuiltinProvider(provider);
            }
            instance.clearCache();
            deleteRecursively(directory);
        }
    }

    /** The tier resolves paths but owns none, so it must never appear in the resource listing. */
    public static void listAllResourcesUnaffected(GameTestHelper helper) {
        var directory = makeDirectory("direct_listing");
        try {
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "color", 5);
            var instance = instance();
            var before = instance.listAllResourceEntries().size();
            if (instance.getResource(new FilePath(file)) == null) {
                helper.fail("The file did not resolve");
                return;
            }
            var after = instance.listAllResourceEntries().size();
            if (before != after) {
                helper.fail("The resource listing changed from " + before + " to " + after);
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(directory);
        }
    }

    /**
     * What the asset browser reads from a folder no provider covers is dragged by value, and a drop target
     * looks its path up by that value: an unlisted provider maps it back without being listed.
     */
    public static void unlistedProviderMapsValueToPath(GameTestHelper helper) {
        var directory = makeDirectory("direct_unlisted");
        var instance = instance();
        var provider = new FileResourceProvider<Integer>(instance, directory);
        try {
            var file = new File(directory, "sample.color.nbt");
            writeResource(file, "color", 4242);
            provider.checkAndUpdateResourceProvider();
            var path = new FilePath(file);
            var value = provider.getResource(path);
            if (value == null) {
                helper.fail("The provider did not read the file");
                return;
            }
            // a registered color that happens to equal it is an equals match, never this path
            if (path.equals(instance.findResourcePath(value))) {
                helper.fail("A value no provider of the instance read was found");
                return;
            }
            var before = instance.listAllResourceEntries().size();
            var version = instance.getProvidersVersion();
            instance.addUnlistedProvider(provider);
            if (!path.equals(instance.findResourcePath(value))) {
                helper.fail("Expected " + path + " for the unlisted provider's value, got " + instance.findResourcePath(value));
                return;
            }
            if (instance.listAllResourceEntries().size() != before) {
                helper.fail("The unlisted provider was listed");
                return;
            }
            // a view that registers its own provider would otherwise find itself stale on every tick
            if (instance.getProvidersVersion() != version) {
                helper.fail("Adding an unlisted provider moved the providers version");
                return;
            }
            instance.removeUnlistedProvider(provider);
            if (path.equals(instance.findResourcePath(value))) {
                helper.fail("The value was still found after the provider was removed");
                return;
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            instance.removeUnlistedProvider(provider);
            deleteRecursively(directory);
        }
    }

    /** A view built over the providers, the asset browser's, tells it is stale by this version. */
    public static void providersVersionMovesOnAddAndRemove(GameTestHelper helper) {
        var directory = makeDirectory("direct_version");
        var instance = instance();
        var provider = new FileResourceProvider<Integer>(instance, directory);
        try {
            var start = instance.getProvidersVersion();
            instance.addBuiltinProvider(provider);
            var added = instance.getProvidersVersion();
            instance.addBuiltinProvider(provider);
            if (added == start || instance.getProvidersVersion() != added) {
                helper.fail("Expected a change on add and none on adding it again: " + start + " -> " + added
                        + " -> " + instance.getProvidersVersion());
                return;
            }
            instance.removeBuiltinProvider(provider);
            if (instance.getProvidersVersion() == added) {
                helper.fail("The version did not move on remove");
                return;
            }
            helper.succeed();
        } finally {
            instance.removeBuiltinProvider(provider);
            deleteRecursively(directory);
        }
    }

    // ----------------------------------------------------------------------------------- helpers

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

    private static void writeResource(File file, String type, int value) throws IOException {
        var tag = new CompoundTag();
        tag.putString("type", type);
        tag.put("data", IntTag.valueOf(value));
        NbtIo.write(tag, file.toPath());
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
