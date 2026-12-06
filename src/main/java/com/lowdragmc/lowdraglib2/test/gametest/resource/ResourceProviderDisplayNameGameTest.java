package com.lowdragmc.lowdraglib2.test.gametest.resource;

import com.lowdragmc.lowdraglib2.editor.resource.BuiltinResourceProvider;
import com.lowdragmc.lowdraglib2.editor.resource.ColorsResource;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.util.List;

/**
 * Provider names are shown through {@code getDisplayName}, which a server can call too: with no client
 * translations to look in, every name comes back as itself.
 */
public final class ResourceProviderDisplayNameGameTest {
    private static final String A_SERVER_SHOWS_EVERY_PROVIDER_NAME_AS_IT_IS = "resource_provider_display_name_a_server_shows_every_provider_name_as_it_is";

    private ResourceProviderDisplayNameGameTest() {
    }

    static void registerFunctions() {
        ResourceGameTests.registerFunction(A_SERVER_SHOWS_EVERY_PROVIDER_NAME_AS_IT_IS, ResourceProviderDisplayNameGameTest::aServerShowsEveryProviderNameAsItIs);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = ResourceGameTests.defaultTestData(environment, "empty");
        ResourceGameTests.registerFunctionTest(event, A_SERVER_SHOWS_EVERY_PROVIDER_NAME_AS_IT_IS, ResourceGameTests.functionKey(A_SERVER_SHOWS_EVERY_PROVIDER_NAME_AS_IT_IS), testData);
    }

    public static void aServerShowsEveryProviderNameAsItIs(GameTestHelper helper) {
        for (var name : List.of("built-in", "global", "gui.done", "50%_off")) {
            var provider = new BuiltinResourceProvider<>(name, ColorsResource.INSTANCE.getResourceInstance());
            var displayName = provider.getDisplayName();
            if (!(displayName.getContents() instanceof PlainTextContents) || !displayName.getString().equals(name)) {
                helper.fail("'" + name + "' is shown as " + displayName);
                return;
            }
        }
        helper.succeed();
    }
}
