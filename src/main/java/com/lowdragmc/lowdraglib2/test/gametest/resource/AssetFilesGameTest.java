package com.lowdragmc.lowdraglib2.test.gametest.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.editor.ui.browser.FileOps;
import com.lowdragmc.lowdraglib2.utils.AssetFiles;
import com.lowdragmc.lowdraglib2.utils.AssetMounts;
import com.lowdragmc.lowdraglib2.utils.FileUtility;
import com.lowdragmc.lowdraglib2.utils.PackAssets;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A namespace's files in layers ({@link AssetFiles}), on what LDLib2's own mod file ships: the UI examples in
 * {@code assets/ldlib2/resources/examples/}. They are read, listed and offered from there, read-only; a file of the
 * same path in the game folder lies over theirs, and deleting it brings theirs back.
 */
public final class AssetFilesGameTest {
    private static final String WHAT_A_MOD_SHIPS_IS_READ_ONLY_AND_LISTED = "asset_files_what_a_mod_ships_is_read_only_and_listed";
    private static final String A_FILE_IN_THE_GAME_FOLDER_LIES_OVER_THE_MODS = "asset_files_a_file_in_the_game_folder_lies_over_the_mods";
    private static final String WHAT_A_MOD_SHIPS_COPIES_OUT = "asset_files_what_a_mod_ships_copies_out";
    private static final String BAD_NAMES_ARE_NOWHERE = "asset_files_bad_names_are_nowhere";
    private static final String A_MOUNT_HIDES_THE_PACKS = "asset_files_a_mount_hides_the_packs";
    private static final String PACKED_STAMPS_HOLD_STILL = "asset_files_packed_stamps_hold_still";
    private static final String A_RELOAD_IS_PICKED_UP = "asset_files_a_reload_is_picked_up";
    private static final String EXAMPLES = "resources/examples";
    private static final String SUFFIX = ".ui.nbt";

    private AssetFilesGameTest() {
    }

    static void registerFunctions() {
        ResourceGameTests.registerFunction(WHAT_A_MOD_SHIPS_IS_READ_ONLY_AND_LISTED, AssetFilesGameTest::whatAModShipsIsReadOnlyAndListed);
        ResourceGameTests.registerFunction(A_FILE_IN_THE_GAME_FOLDER_LIES_OVER_THE_MODS, AssetFilesGameTest::aFileInTheGameFolderLiesOverTheMods);
        ResourceGameTests.registerFunction(WHAT_A_MOD_SHIPS_COPIES_OUT, AssetFilesGameTest::whatAModShipsCopiesOut);
        ResourceGameTests.registerFunction(BAD_NAMES_ARE_NOWHERE, AssetFilesGameTest::badNamesAreNowhere);
        ResourceGameTests.registerFunction(A_MOUNT_HIDES_THE_PACKS, AssetFilesGameTest::aMountHidesThePacks);
        ResourceGameTests.registerFunction(PACKED_STAMPS_HOLD_STILL, AssetFilesGameTest::packedStampsHoldStill);
        ResourceGameTests.registerFunction(A_RELOAD_IS_PICKED_UP, AssetFilesGameTest::aReloadIsPickedUp);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = ResourceGameTests.defaultTestData(environment, "empty");
        // a reload swaps the packs under every test running beside it, so it gets a batch of its own
        Holder<TestEnvironmentDefinition<?>> reloading = event.registerEnvironment(LDLib2.id("resource_pack_reload"),
                new TestEnvironmentDefinition.AllOf());
        var reloadData = new TestData<>(reloading, LDLib2.id("empty"), 1200, 0, true, Rotation.NONE, false, 1, 1, false, 0);
        ResourceGameTests.registerFunctionTest(event, WHAT_A_MOD_SHIPS_IS_READ_ONLY_AND_LISTED, ResourceGameTests.functionKey(WHAT_A_MOD_SHIPS_IS_READ_ONLY_AND_LISTED), testData);
        ResourceGameTests.registerFunctionTest(event, A_FILE_IN_THE_GAME_FOLDER_LIES_OVER_THE_MODS, ResourceGameTests.functionKey(A_FILE_IN_THE_GAME_FOLDER_LIES_OVER_THE_MODS), testData);
        ResourceGameTests.registerFunctionTest(event, WHAT_A_MOD_SHIPS_COPIES_OUT, ResourceGameTests.functionKey(WHAT_A_MOD_SHIPS_COPIES_OUT), testData);
        ResourceGameTests.registerFunctionTest(event, BAD_NAMES_ARE_NOWHERE, ResourceGameTests.functionKey(BAD_NAMES_ARE_NOWHERE), testData);
        ResourceGameTests.registerFunctionTest(event, A_MOUNT_HIDES_THE_PACKS, ResourceGameTests.functionKey(A_MOUNT_HIDES_THE_PACKS), testData);
        ResourceGameTests.registerFunctionTest(event, PACKED_STAMPS_HOLD_STILL, ResourceGameTests.functionKey(PACKED_STAMPS_HOLD_STILL), testData);
        ResourceGameTests.registerFunctionTest(event, A_RELOAD_IS_PICKED_UP, ResourceGameTests.functionKey(A_RELOAD_IS_PICKED_UP), reloadData);
    }

    public static void whatAModShipsIsReadOnlyAndListed(GameTestHelper helper) {
        PackAssets.registerSuffix(SUFFIX);
        var folder = examples();
        var file = new File(folder, "example_layout.ui.nbt");
        try {
            helper.assertFalse(file.exists(), "The game folder holds " + file + ", the mod's cannot be tested");
            helper.assertTrue(PackAssets.namespaces().contains(LDLib2.MOD_ID), "Listed " + PackAssets.namespaces());
            helper.assertTrue(AssetFiles.exists(file) && AssetFiles.isFile(file) && !AssetFiles.isDirectory(file),
                    "Not a file in the layers");
            helper.assertTrue(AssetFiles.isPacked(file) && AssetFiles.isReadOnly(file), "Not read-only");
            helper.assertTrue(AssetFiles.isDirectory(folder), "Its folder is not one");
            // moved or deleted, these would leave the mod's files behind
            helper.assertTrue(AssetFiles.holdsPacked(folder) && AssetFiles.holdsPacked(folder.getParentFile()),
                    "Its folders do not hold it");
            var listed = entriesOf(folder, file);
            helper.assertTrue(listed.size() == 1 && listed.getFirst().packed() && listed.getFirst().regularFile(),
                    "Listed as " + listed);
            var tag = AssetFiles.readNbt(file);
            helper.assertTrue(tag != null && !tag.isEmpty(), "Not read");
            helper.assertTrue(AssetFiles.sourceOf(file) != null, "Read from nowhere");
            helper.assertTrue(PackAssets.foldersHolding(SUFFIX).contains(new PackAssets.Place(LDLib2.MOD_ID, EXAMPLES)),
                    "Its folder is not offered: " + PackAssets.foldersHolding(SUFFIX));
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        }
    }

    public static void aFileInTheGameFolderLiesOverTheMods(GameTestHelper helper) {
        PackAssets.registerSuffix(SUFFIX);
        var folder = examples();
        var file = new File(folder, "example_layout.ui.nbt");
        // checked before the try: its cleanup deletes the file, and one already there is someone's own
        helper.assertFalse(file.exists(), "The game folder holds " + file + ", the mod's cannot be tested");
        var made = missingFolders(folder);
        try {
            var shipped = AssetFiles.readNbt(file);
            helper.assertTrue(shipped != null, "The mod's file is not read");

            var own = new CompoundTag();
            own.putString("type", "mine");
            Files.createDirectories(folder.toPath());
            NbtIo.write(own, file.toPath());
            helper.assertFalse(AssetFiles.isPacked(file) || AssetFiles.isReadOnly(file), "The game folder's is read-only");
            helper.assertTrue(own.equals(AssetFiles.readNbt(file)), "The mod's is read over the game folder's");
            var listed = entriesOf(folder, file);
            helper.assertTrue(listed.size() == 1 && !listed.getFirst().packed(), "Listed as " + listed);
            helper.assertTrue(AssetFiles.holdsPacked(folder), "The folder no longer holds the mod's other files");

            Files.delete(file.toPath());
            helper.assertTrue(AssetFiles.isPacked(file) && shipped.equals(AssetFiles.readNbt(file)),
                    "Deleted, the mod's is not back");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            file.delete();
            made.forEach(File::delete);
        }
    }

    /** Copied out of the mod as any file is; into its own folder, beside it rather than over it. */
    public static void whatAModShipsCopiesOut(GameTestHelper helper) {
        PackAssets.registerSuffix(SUFFIX);
        var folder = examples();
        var file = new File(folder, "example_layout.ui.nbt");
        var elsewhere = new File(Platform.getGamePath().toFile(), LDLib2.MOD_ID + "/gametest/pack_copy");
        var made = missingFolders(folder);
        File copy = null, beside = null;
        try {
            elsewhere.mkdirs();
            var shipped = AssetFiles.readNbt(file);
            copy = FileOps.copyInto(file, elsewhere);
            helper.assertTrue(copy != null && copy.isFile() && Objects.equals(shipped, AssetFiles.readNbt(copy)),
                    "Copied to " + copy);

            beside = FileOps.copyInto(file, folder);
            helper.assertTrue(beside != null && beside.isFile() && !beside.equals(file),
                    "Copied into its folder as " + beside);
            helper.assertTrue(AssetFiles.isPacked(file), "The copy lies over the mod's");
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            if (copy != null) copy.delete();
            if (beside != null) beside.delete();
            elsewhere.delete();
            made.forEach(File::delete);
        }
    }

    /** A name no path can hold, as one typed into a file dialog, or a path leaving its namespace: nowhere, no throw. */
    public static void badNamesAreNowhere(GameTestHelper helper) {
        var typed = new File(new File(LDLib2.getAssetsDir(), LDLib2.MOD_ID), "a?b");
        helper.assertFalse(AssetFiles.exists(typed) || AssetFiles.isFile(typed) || AssetFiles.isDirectory(typed),
                "A name no path holds is somewhere");
        helper.assertTrue(AssetFiles.sourceOf(typed) == null && AssetFiles.lastModified(typed) == 0,
                "A name no path holds is read from somewhere");
        var shipped = EXAMPLES + "/example_layout.ui.nbt";
        for (var path : List.of("", ".", "..", "resources//examples/example_layout.ui.nbt", "../" + LDLib2.MOD_ID + "/" + shipped,
                "resources/../" + shipped)) {
            helper.assertTrue(PackAssets.open(LDLib2.MOD_ID, path) == null
                    && PackAssets.sourceOf(LDLib2.MOD_ID, path) == null, "Read " + path);
        }
        helper.assertTrue(PackAssets.open(LDLib2.MOD_ID, shipped) != null, "The plain path is not read");
        helper.succeed();
    }

    /** A namespace mounted on a folder is that folder only: what the packs hold for it is not read, listed or offered. */
    public static void aMountHidesThePacks(GameTestHelper helper) {
        PackAssets.registerSuffix(SUFFIX);
        var file = new File(examples(), "example_layout.ui.nbt");
        var shipped = EXAMPLES + "/example_layout.ui.nbt";
        var directory = new File(Platform.getGamePath().toFile(), LDLib2.MOD_ID + "/gametest/pack_mounted");
        try {
            directory.mkdirs();
            AssetMounts.mount(LDLib2.MOD_ID, directory, LDLib2.MOD_ID);
            helper.assertTrue(PackAssets.open(LDLib2.MOD_ID, shipped) == null, "Read from the packs");
            helper.assertFalse(PackAssets.namespaces().contains(LDLib2.MOD_ID), "Listed");
            helper.assertTrue(PackAssets.folder(LDLib2.MOD_ID, EXAMPLES) == null, "Its folder is listed");
            helper.assertFalse(PackAssets.foldersHolding(SUFFIX).contains(new PackAssets.Place(LDLib2.MOD_ID, EXAMPLES)),
                    "Its folder is offered");
            helper.assertFalse(AssetFiles.exists(file) || AssetFiles.isPacked(file),
                    "The game folder's spelling still finds it");
        } finally {
            AssetMounts.unmount(LDLib2.MOD_ID);
            directory.delete();
        }
        helper.assertTrue(AssetFiles.isPacked(file), "Unmounted, the mod's is not back");
        helper.succeed();
    }

    /** What the packs hold is stamped once per set of packs: the same on every ask, and never a file's time or none. */
    public static void packedStampsHoldStill(GameTestHelper helper) {
        var file = new File(examples(), "example_layout.ui.nbt");
        var stamp = AssetFiles.lastModified(file);
        helper.assertTrue(stamp < -1, "Stamped " + stamp);
        helper.assertTrue(stamp == AssetFiles.lastModified(file), "The packs were worked out again");
        helper.assertTrue(AssetFiles.lastModified(new File(examples(), "missing.ui.nbt")) == 0, "A missing file is stamped");
        helper.succeed();
    }

    /**
     * A reload's packs are picked up by themselves, once: nothing has to tell the layers, so it does not matter whether
     * a side hands the packs over before or after the reload listeners run.
     */
    public static void aReloadIsPickedUp(GameTestHelper helper) {
        var shipped = EXAMPLES + "/example_layout.ui.nbt";
        var before = PackAssets.generation();
        var server = helper.getLevel().getServer();
        var reload = server.reloadResources(server.getPackRepository().getSelectedIds());
        helper.succeedWhen(() -> {
            helper.assertTrue(reload.isDone(), "Still reloading");
            helper.assertFalse(reload.isCompletedExceptionally(), "The reload failed");
            var after = PackAssets.generation();
            helper.assertTrue(after > before, "The new packs were not picked up");
            helper.assertTrue(after == PackAssets.generation(), "The packs were worked out again");
            helper.assertTrue(PackAssets.open(LDLib2.MOD_ID, shipped) != null, "Not read after the reload");
        });
    }

    private static File examples() {
        return new File(LDLib2.getAssetsDir(), LDLib2.MOD_ID + "/" + EXAMPLES);
    }

    private static List<FileUtility.DirEntry> entriesOf(File folder, File file) {
        return AssetFiles.list(folder).stream().filter(entry -> entry.file().equals(file)).toList();
    }

    /** {@code folder} and those above it that are not there yet, innermost first: what a test made, to delete. */
    private static List<File> missingFolders(File folder) {
        var missing = new ArrayList<File>();
        for (var directory = folder; directory != null && !directory.exists(); directory = directory.getParentFile()) {
            missing.add(directory);
        }
        return missing;
    }
}
