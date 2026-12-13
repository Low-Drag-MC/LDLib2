package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.scene.WorldSceneRenderer;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A boat afloat keeps the water out of its hull: the water mask it draws hides the translucent terrain inside it,
 * with the classic blending and through the OIT phases. Looked at from above, the inside of the boat is its wood
 * whether or not there is water around it.
 */
@LDLRegisterClient(name = "scene_water_mask", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class SceneWaterMaskScenario implements UIScenario {

    private static final String SCENE = "scene";
    private static final String WORLD = "world";
    private static final String POOL = "pool";
    private static final String DRY = "dry";
    private static final String IMPROVED_TRANSPARENCY = "improved_transparency";

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("scene", "rendering").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("improved transparency off", ctx -> {
                    var option = ctx.mc().options.improvedTransparency();
                    ctx.put(IMPROVED_TRANSPARENCY, option.get());
                    option.set(false);
                })
                .frames(2)
                .openModularUI("a boat over a dry pool, seen from above", SceneWaterMaskScenario::buildUI)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the scene has laid out", ctx -> scene(ctx).getSizeWidth() > 0)
                .step("look straight down", ctx -> scene(ctx).setCameraYawAndPitch(0, 89.9f))
                .frames(10)
                .screenshot("01_dry")
                .step("the inside of the boat is wood", ctx -> {
                    int[] dry = ScenePixels.centre(scene(ctx));
                    ctx.put(DRY, dry);
                    wooden(ctx, "the dry boat", dry);
                })

                .step("fill the pool", ctx -> {
                    for (BlockPos pos : ctx.<List<BlockPos>>get(POOL)) {
                        world(ctx).setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
                    }
                    scene(ctx).needCompileCache();
                })
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .screenshot("02_afloat")
                .step("no water shows in the boat", ctx -> dry(ctx, "blended classically"))

                .step("improved transparency on", ctx -> ctx.mc().options.improvedTransparency().set(true))
                .frames(10)
                .screenshot("03_afloat_oit")
                .step("no water shows in the boat through the OIT phases", ctx -> {
                    ctx.require("drawn with the OIT phases", renderer(ctx).isDrawingWithOit());
                    dry(ctx, "through the OIT phases");
                })
                .closeScreen()
                .teardown("improved transparency back", ctx -> {
                    Boolean original = ctx.get(IMPROVED_TRANSPARENCY);
                    if (original != null) ctx.mc().options.improvedTransparency().set(original);
                });
    }

    private static ModularUI buildUI(TestContext ctx) {
        var world = new TrackedDummyWorld();
        var rendered = new ArrayList<BlockPos>();
        var pool = new ArrayList<BlockPos>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                var floor = new BlockPos(x, -1, z);
                world.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                rendered.add(floor);
                pool.add(floor.above());
            }
        }
        rendered.addAll(pool);
        var boat = EntityTypes.OAK_BOAT.create(world, EntitySpawnReason.COMMAND);
        ctx.require("a boat was made", boat != null);
        // where a boat dropped onto a source block settles: its bottom a little under the surface
        boat.setPos(0.5, 8 / 9.0 - boat.getBbHeight() + 0.101, 0.5);
        boat.setNoGravity(true);
        boat.setDeltaMovement(Vec3.ZERO);
        world.addEntity(boat);
        var scene = new Scene();
        scene.layout(layout -> layout.width(160).height(160));
        scene.createScene(world).setRenderedCore(rendered);
        ctx.put(SCENE, scene);
        ctx.put(WORLD, world);
        ctx.put(POOL, pool);
        var root = new UIElement().layout(layout -> layout.paddingAll(10)).addChildren(scene)
                .style(style -> style.backgroundTexture(new ColorRectTexture(0xFF303030)));
        return new ModularUI(UI.of(root), ctx.player());
    }

    private static void dry(TestContext ctx, String how) {
        int[] afloat = ScenePixels.centre(scene(ctx));
        wooden(ctx, "the boat afloat " + how, afloat);
        float changed = ScenePixels.changed(ctx.get(DRY), afloat);
        ctx.check("the boat afloat " + how + " looks as it does dry", changed < 0.2f, "< 0.2 of the pixels changed",
                changed);
    }

    private static void wooden(TestContext ctx, String what, int[] pixels) {
        long r = 0, b = 0;
        for (int pixel : pixels) {
            r += ARGB.red(pixel);
            b += ARGB.blue(pixel);
        }
        ctx.check("the inside of " + what + " is wood", r > b * 1.2, "red over blue", r / pixels.length + "/" + b / pixels.length);
    }

    private static Scene scene(TestContext ctx) {
        return ctx.get(SCENE);
    }

    private static TrackedDummyWorld world(TestContext ctx) {
        return ctx.get(WORLD);
    }

    private static WorldSceneRenderer renderer(TestContext ctx) {
        return scene(ctx).getRenderer();
    }
}
