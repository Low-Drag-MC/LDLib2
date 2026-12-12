package com.lowdragmc.lowdraglib2.test.gametest.resource;

import com.lowdragmc.lowdraglib2.LDLib2;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

public final class ResourceGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, LDLib2.MOD_ID);
    private static boolean initialized = false;

    private ResourceGameTests() {
    }

    public static void init(IEventBus eventBus) {
        if (initialized) {
            return;
        }
        initialized = true;
        DirectFileResolutionGameTest.registerFunctions();
        ResourcePathMigrationGameTest.registerFunctions();
        ConcurrentResourceReadGameTest.registerFunctions();
        ReleasedResourceGameTest.registerFunctions();
        ResourceProviderDisplayNameGameTest.registerFunctions();
        AssetFilesGameTest.registerFunctions();
        AssetMountsGameTest.registerFunctions();
        PackOrderGameTest.registerFunctions();
        TEST_FUNCTIONS.register(eventBus);
        eventBus.addListener(ResourceGameTests::registerGameTests);
    }

    static DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> registerFunction(String path, Consumer<GameTestHelper> function) {
        return TEST_FUNCTIONS.register(path, () -> function);
    }

    static ResourceKey<Consumer<GameTestHelper>> functionKey(String path) {
        return ResourceKey.create(Registries.TEST_FUNCTION, LDLib2.id(path));
    }

    static TestData<Holder<TestEnvironmentDefinition<?>>> defaultTestData(Holder<TestEnvironmentDefinition<?>> environment, String structurePath) {
        return new TestData<>(
                environment,
                LDLib2.id(structurePath),
                20,
                0,
                true,
                Rotation.NONE,
                false,
                1,
                1,
                false,
                0
        );
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                LDLib2.id("resource"),
                new TestEnvironmentDefinition.AllOf()
        );
        DirectFileResolutionGameTest.register(event, environment);
        ResourcePathMigrationGameTest.register(event, environment);
        ConcurrentResourceReadGameTest.register(event, environment);
        ReleasedResourceGameTest.register(event, environment);
        ResourceProviderDisplayNameGameTest.register(event, environment);
        AssetFilesGameTest.register(event, environment);
        AssetMountsGameTest.register(event, environment);
        PackOrderGameTest.register(event, environment);
    }

    static void registerFunctionTest(
            RegisterGameTestsEvent event,
            String path,
            ResourceKey<Consumer<GameTestHelper>> functionKey,
            TestData<Holder<TestEnvironmentDefinition<?>>> testData
    ) {
        event.registerTest(
                LDLib2.id(path),
                new FunctionGameTestInstance(functionKey, testData)
        );
    }
}
