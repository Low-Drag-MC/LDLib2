package com.lowdragmc.lowdraglib2.test.gametest.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.utils.ResourceHelper;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** The pack tier tries packs in vanilla's order: a pack placed over another (a resource pack over a mod) wins. */
public final class PackOrderGameTest {
    private static final String THE_TOPMOST_PACK_WINS = "pack_order_the_topmost_pack_wins";

    private PackOrderGameTest() {
    }

    static void registerFunctions() {
        ResourceGameTests.registerFunction(THE_TOPMOST_PACK_WINS, PackOrderGameTest::theTopmostPackWins);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = ResourceGameTests.defaultTestData(environment, "empty");
        ResourceGameTests.registerFunctionTest(event, THE_TOPMOST_PACK_WINS, ResourceGameTests.functionKey(THE_TOPMOST_PACK_WINS), testData);
    }

    public static void theTopmostPackWins(GameTestHelper helper) {
        var location = Identifier.fromNamespaceAndPath("ldlib2_pack_order", "sample.txt");
        Path low = null, high = null;
        try {
            low = packFolder("low", location);
            high = packFolder("high", location);
            try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                    List.of(pack("low", low), pack("high", high)))) {
                // vanilla's own lookup is the reference: the same packs, the same location
                var vanilla = read(manager.getResource(location).orElseThrow().open().readAllBytes());
                var first = firstHolding(manager, location);
                helper.assertTrue("high".equals(vanilla), "Vanilla read " + vanilla);
                helper.assertTrue(vanilla.equals(first), "The pack tier read " + first + ", vanilla " + vanilla);
            }
            helper.succeed();
        } catch (IOException e) {
            helper.fail("IO failure: " + e);
        } finally {
            deleteRecursively(low);
            deleteRecursively(high);
        }
    }

    private static String firstHolding(ResourceManager manager, Identifier location) throws IOException {
        for (PackResources pack : ResourceHelper.packsTopFirst(manager)) {
            var resource = pack.getResource(PackType.CLIENT_RESOURCES, location);
            if (resource != null) {
                try (var stream = resource.get()) {
                    return read(stream.readAllBytes());
                }
            }
        }
        return null;
    }

    private static Path packFolder(String content, Identifier location) throws IOException {
        var root = Files.createTempDirectory("ldlib2_pack_order_" + content);
        var file = root.resolve("assets").resolve(location.getNamespace()).resolve(location.getPath());
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return root;
    }

    private static PackResources pack(String id, Path root) {
        return new PathPackResources(new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty()), root);
    }

    private static String read(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void deleteRecursively(Path root) {
        if (root == null) return;
        try (var paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
        }
    }
}
