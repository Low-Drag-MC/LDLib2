package com.lowdragmc.lowdraglib2.test.uitest;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.configurator.ui.RegistrySearchComponent;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemLibraryPanel;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.nodegraphtookit.gui.itemlibrary.ItemLibraryItem;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

/** Search fields by the keyboard alone: the best comes first, the first letter is enough, Enter takes what is marked. */
@LDLRegisterClient(name = "search_keys", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class SearchKeysScenario implements UIScenario {
    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("a search field", SearchKeysScenario::ui)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .awaitElement("#creature");
        takes(s, "zombie", EntityTypes.ZOMBIE);
        takes(s, "minecraft:cow", EntityTypes.COW);
        takes(s, "zombie villager", EntityTypes.ZOMBIE_VILLAGER);
        search(s, "skeleton");
        s.key(InputConstants.KEY_DOWN).key(InputConstants.KEY_DOWN).key(InputConstants.KEY_UP).key(InputConstants.KEY_RETURN)
                .step("the arrows choose another", ctx -> ctx.check("not the first", ctx.get("creature") != EntityTypes.SKELETON
                        && EntityType.getKey(ctx.get("creature")).getPath().contains("skeleton"), "another skeleton", ctx.get("creature")));
        search(s, "nobody has this name");
        s.key(InputConstants.KEY_RETURN)
                .step("nothing is taken for nothing", ctx -> ctx.check("the one before", EntityType.getKey(ctx.get("creature")).getPath().contains("skeleton"), "a skeleton", ctx.get("creature")))
                .step("a library", SearchKeysScenario::library)
                .awaitElement(".__item-library__")
                .type("风")
                .key(InputConstants.KEY_RETURN)
                .step("one letter is enough", ctx -> ctx.check("chosen", "风场".equals(ctx.get("chosen")), "风场", ctx.get("chosen")))
                .closeScreen();
    }

    private static void takes(ScenarioBuilder s, String word, EntityType<?> wanted) {
        search(s, word);
        s.key(InputConstants.KEY_RETURN).step("Enter takes " + word, ctx -> ctx.check(word, ctx.get("creature") == wanted, wanted, ctx.get("creature")));
    }

    private static void search(ScenarioBuilder s, String word) {
        s.step("open it", ctx -> ctx.<RegistrySearchComponent.EntityType>get("field").searchComponent.textField.focus()).type(word);
    }

    private static void library(TestContext ctx) {
        var panel = new ItemLibraryPanel<ItemLibraryItem>(ctx.requireUI().ui.rootElement, ItemLibraryItem::new);
        var root = TreeBuilder.<ItemLibraryItem, Void>start(new ItemLibraryItem());
        for (var name : List.of("重力", "暴风雪", "风场")) root.leaf(new ItemLibraryItem().setDisplayName(Component.literal(name)).setSearchableName(name), null);
        panel.addContentTree().setRoot(root.build());
        panel.show(20, 60, item -> ctx.put("chosen", item == null ? "" : item.getSearchableName()));
    }

    private static ModularUI ui(TestContext ctx) {
        ctx.put("creature", EntityTypes.PIG);
        var field = new RegistrySearchComponent.EntityType("creature", () -> ctx.get("creature"), type -> ctx.put("creature", type), EntityTypes.PIG, false);
        field.setId("creature");
        field.layout(layout -> layout.width(200));
        ctx.put("field", field);
        var root = new UIElement();
        root.layout(layout -> layout.widthPercent(100).heightPercent(100));
        return new ModularUI(UI.of(root.addChild(field)), ctx.player());
    }
}
