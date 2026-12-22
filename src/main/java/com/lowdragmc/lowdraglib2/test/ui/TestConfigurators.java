package com.lowdragmc.lowdraglib2.test.ui;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.configurator.IConfigurable;
import com.lowdragmc.lowdraglib2.configurator.IToggleConfigurable;
import com.lowdragmc.lowdraglib2.configurator.annotation.*;
import com.lowdragmc.lowdraglib2.configurator.ui.Configurator;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.SearchComponentConfigurator;
import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.TransformRef;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.utils.UIElementProvider;
import com.lowdragmc.lowdraglib2.math.Range;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.utils.search.IResultHandler;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

@LDLRegister(name="configurators", registry = "ldlib2:menu_test")
@NoArgsConstructor
public class TestConfigurators implements IMenuTest, IConfigurable, IPersistedSerializable {
    @Configurable
    @ConfigNumber(range = {-5, 5})
    private float numberFloat = 0.0f;
    @Configurable
    @ConfigColor
    private int numberColor = -1;
    @Configurable
    private boolean booleanValue = false;
    @ConfigHeader("Header")
    @Configurable(tips = "Test tip 0")
    private String stringValue = "default";
    @Configurable
    private Identifier resourceLocation = LDLib2.id("test");
    @Configurable
    private Direction enumValue = Direction.NORTH;
    @Configurable
    private Vector3f vector3fValue = new Vector3f(0, 0, 0);
    @Configurable
    private Vector3d vector3dValue = new Vector3d(29_999_999.5, 64, -16_777_217.5);
    @Configurable
    private Vector3i vector3iValue = new Vector3i(0, 0, 0);
    @Configurable
    private Quaternionf quaternionfValue = new Quaternionf(0, 0, 0, 1);
    @Configurable
    private BlockPos blockPosValue = BlockPos.ZERO;
    @Configurable
    private AABB aabbValue = new AABB(0, 0, 0, 1, 1, 1);
    @Configurable
    @ConfigNumber(range = {0, 1}, type = ConfigNumber.Type.FLOAT)
    private Range rangeValue = Range.of(0, 1);
    @Configurable
    private TransformRef transformRef = new TransformRef();
    @ConfigHeader("Array Like")
    @Configurable
    private int[] intArray = new int[]{1, 2, 3};
    @Configurable
    private List<Boolean> booleanList = new ArrayList<>(List.of(true, false, true));
    @Configurable
    private Component componentValue = Component.translatable("ldlib.author");
    @Configurable(subConfigurable = true)
    private final TestToggleGroup toggleGroup = new TestToggleGroup();
    @Configurable
    @ConfigList(configuratorMethod="buildTestGroupConfigurator", addDefaultMethod = "addDefaultTestGroup")
    private final List<TestGroup> groupList = new ArrayList<>();
    @Configurable
    @ConfigSelector(candidate = {"A", "B", "C"})
    private String stringSelector = "A";
    @Configurable
    @ConfigSelector(candidate = {"north", "west", "east"} , subConfiguratorBuilder = "subConfiguratorBuilder")
    private Direction subConfiguratorSelector = Direction.NORTH;
    @Configurable
    @ConfigSearch(searchConfiguratorMethod = "createBlockSearchConfigurator")
    private Block blockSearch = Blocks.STONE;
    @Configurable
    @DefaultValue(stringValue = "minecraft:oak_log[axis=x]")
    private BlockState blockState = Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
    @Configurable
    private ItemStack item = new ItemStack(Items.STONE);
    @Configurable
    private FluidStack fluid = new FluidStack(Fluids.WATER, 1000);
    @Configurable
    @ConfigRL(ConfigRL.Type.ITEM_TAG_KEY)
    private Identifier itemTagKey = ItemTags.AXES.location();
    @Configurable
    private EntityType<?> entityType = EntityTypes.PIG;

    @Override
    public ModularUI createUI(Player entityPlayer) {
        var root = new ScrollerView();
        root.layout(layout -> {
            layout.width(250);
            layout.height(350);
        }).setId("root");

        var group = new ConfiguratorGroup("root");
        group.setCollapse(false);
        group.setTips("Test tip 0", "Test tip 1", "Test tip 2");
        buildConfigurator(group);

        return new ModularUI(UI.of(root.addScrollViewChild(group)));
    }

    private Configurator buildTestGroupConfigurator(Supplier<TestGroup> getter, Consumer<TestGroup> setter) {
        var instance = getter.get();
        if (instance != null) {
            return instance.createDirectConfigurator();
        }
        return new Configurator();
    }

    private TestGroup addDefaultTestGroup() {
        return new TestGroup();
    }

    private void subConfiguratorBuilder(Direction direction, ConfiguratorGroup group) {
        switch (direction) {
            case NORTH -> group.addConfigurator(new Configurator("NORTH"));
            case WEST -> {}
            case EAST -> group.addConfigurator(new Configurator("EAST"));
            default -> group.addConfigurator(new Configurator("DEFAULT"));
        }
    }

    private SearchComponentConfigurator.ISearchConfigurator<Block> createBlockSearchConfigurator() {
        return new SearchComponentConfigurator.ISearchConfigurator<>() {
            @Override
            public Block defaultValue() {
                return Blocks.STONE;
            }

            @Override
            public void search(String word, IResultHandler<Block> searchHandler) {
                var lowerWord = word.toLowerCase();
                for (var key : BuiltInRegistries.BLOCK.keySet()) {
                    if (Thread.currentThread().isInterrupted()) return;
                    if (key.toString().toLowerCase().contains(lowerWord)) {
                        searchHandler.acceptResult(BuiltInRegistries.BLOCK.getValue(key));
                    }
                }
            }

            @Override
            public String resultText(@NotNull Block value) {
                return BuiltInRegistries.BLOCK.getKey(value).toString();
            }

            @Override
            public @Nullable UIElementProvider<Block> candidateUIProvider() {
                return UIElementProvider.iconText(
                        block -> new ItemStackTexture(block.asItem()),
                        block -> Component.translatable(block.getDescriptionId())
                );
            }
        };
    }

    public static class TestToggleGroup implements IToggleConfigurable {
        @Getter
        @Setter
        private boolean isEnable = false;
        @Configurable
        @ConfigSelector(candidate = {"north", "west", "south", "east"})
        private Direction enumValue = Direction.NORTH;
    }

    public static class TestGroup implements IConfigurable {
        @Configurable
        @ConfigNumber(range = {0, 1}, type = ConfigNumber.Type.FLOAT)
        private Range rangeValue = Range.of(0, 1);
        @Configurable
        private Direction enumValue = Direction.NORTH;
        @Configurable
        private Vector3i vector3iValue = new Vector3i(0, 0, 0);
    }
}
