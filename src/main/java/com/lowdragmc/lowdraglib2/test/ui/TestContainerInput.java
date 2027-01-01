package com.lowdragmc.lowdraglib2.test.ui;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A container UI with elements outside the container's bounds, where the container screen would otherwise throw the
 * carried stack. Driven by {@code ContainerInputScenario}.
 */
@LDLRegister(name = "ui_container_input", registry = "ldlib2:menu_test")
@ParametersAreNonnullByDefault
public class TestContainerInput implements IMenuTest {
    @Nullable
    public static volatile TestContainerInput CLIENT = null;
    @Nullable
    public static volatile TestContainerInput SERVER = null;

    public final ItemStacksResourceHandler items = new ItemStacksResourceHandler(2);
    public final AtomicInteger outsideClicks = new AtomicInteger();

    @Override
    public void init(Player player) {
        items.set(0, ItemResource.of(Items.DIAMOND), 3);
        if (player.level().isClientSide()) {
            CLIENT = this;
        } else {
            SERVER = this;
        }
    }

    @Override
    public ModularUI createUI(Player player) {
        var root = new UIElement().setId("root").layout(layout -> {
            layout.width(160);
            layout.height(60);
            layout.paddingAll(5);
            layout.gapAll(4);
            layout.flexDirection(FlexDirection.ROW);
        }).addClass("panel_bg");

        var source = new ItemSlot();
        source.bind(items, 0).setId("source");
        var target = new ItemSlot();
        target.bind(items, 1).setId("target");

        var outside = new Button().setText("outside").setOnClick(event -> outsideClicks.incrementAndGet());
        outside.setId("outside").layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(-70)
                .top(0)
                .width(60)
                .height(20));
        var outsidePanel = new UIElement().setId("outside_panel").addClass("panel_bg").layout(layout -> layout
                .positionType(TaffyPosition.ABSOLUTE)
                .left(-70)
                .top(30)
                .width(60)
                .height(20)).style(style -> style.tooltips("outside panel"));

        root.addChildren(source, target, outside, outsidePanel);
        return new ModularUI(UI.of(root, List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC))), player);
    }
}
