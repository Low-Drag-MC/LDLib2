package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.scene.ISceneBlockRenderHook;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;

/**
 * A scene's block hook moves and tints the blocks it covers: solid, translucent and fluid alike. A tinted white block
 * turns the tint's colour, and a block moved well aside leaves the centre of the scene showing the background.
 */
@LDLRegisterClient(name = "scene_block_hook", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class SceneBlockHookScenario implements UIScenario {

    private static final String SCENE = "scene";
    private static final String WORLD = "world";
    private static final String HOOK = "hook";
    private static final int BACKGROUND = 0xFF303030;
    private static final BlockPos CENTER = BlockPos.ZERO;
    private static final Vector3f ASIDE = new Vector3f(4, 0, 0);

    @Override
    public void configure(ScenarioOptions options) {
        options.defaultSettleMs(60).tags("scene", "rendering").guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("a scene of one white block", this::buildUI)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .waitUntil("the scene has laid out", ctx -> scene(ctx).getSizeWidth() > 0)
                .frames(10)
                .step("the block covers the centre", ctx -> ctx.put("plain", covered(ctx, "the white block")))

                .step("tint it red", ctx -> update(ctx, hook -> hook.color = 0xFFFF0000))
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .screenshot("01_tinted")
                .step("the block turned red", ctx -> {
                    int[] tinted = ScenePixels.centre(scene(ctx));
                    float changed = ScenePixels.changed(ctx.get("plain"), tinted);
                    ctx.check("the tint changed the block", changed > 0.5f, "> 0.5 of the pixels changed", changed);
                    int[] mean = mean(tinted);
                    ctx.check("the tinted block is red", mean[0] > 2 * Math.max(mean[1], mean[2]),
                            "red well over green and blue", mean[0] + "/" + mean[1] + "/" + mean[2]);
                })

                .step("untint it and move it aside", ctx -> update(ctx, hook -> {
                    hook.color = -1;
                    hook.offset = ASIDE;
                }))
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .screenshot("02_moved")
                .step("the solid block left the centre", ctx -> uncovered(ctx, "the moved solid block"))

                .step("stained glass in its place, back in the centre", ctx -> {
                    world(ctx).setBlockAndUpdate(CENTER, Blocks.STAINED_GLASS.red().defaultBlockState());
                    update(ctx, hook -> hook.offset = null);
                })
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .step("the glass covers the centre", ctx -> covered(ctx, "the glass"))
                .step("move the glass aside", ctx -> update(ctx, hook -> hook.offset = ASIDE))
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .step("the translucent block left the centre", ctx -> uncovered(ctx, "the moved glass"))

                .step("water in its place, back in the centre", ctx -> {
                    world(ctx).setBlockAndUpdate(CENTER, Blocks.WATER.defaultBlockState());
                    update(ctx, hook -> hook.offset = null);
                })
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .step("the water covers the centre", ctx -> covered(ctx, "the water"))
                .step("move the water aside", ctx -> update(ctx, hook -> hook.offset = ASIDE))
                .frames(10)
                .waitUntil("the scene has compiled", ctx -> !renderer(ctx).isCompiling())
                .screenshot("03_water_moved")
                .step("the fluid left the centre", ctx -> uncovered(ctx, "the moved water"))
                .closeScreen();
    }

    /** Makes the scene's renderer: the immediate one with no cache here, the cached one in the variant. */
    protected Scene createScene(Scene scene, Level world) {
        return scene.createScene(world);
    }

    private ModularUI buildUI(TestContext ctx) {
        var world = new TrackedDummyWorld();
        world.setBlockAndUpdate(CENTER, Blocks.CONCRETE.white().defaultBlockState());
        var hook = new MutableHook();
        var scene = new Scene();
        scene.layout(layout -> layout.width(160).height(160));
        createScene(scene, world).setRenderedCore(List.of(CENTER), hook);
        ctx.put(SCENE, scene);
        ctx.put(WORLD, world);
        ctx.put(HOOK, hook);
        var root = new UIElement().layout(layout -> layout.paddingAll(10)).addChildren(scene)
                .style(style -> style.backgroundTexture(new ColorRectTexture(BACKGROUND)));
        return new ModularUI(UI.of(root), ctx.player());
    }

    private static int[] covered(TestContext ctx, String what) {
        int[] pixels = ScenePixels.centre(scene(ctx));
        float notBackground = ScenePixels.notColour(pixels, BACKGROUND);
        ctx.check(what + " covers the centre", notBackground > 0.75f, "> 0.75 of the pixels not the background",
                notBackground);
        return pixels;
    }

    private static void uncovered(TestContext ctx, String what) {
        float notBackground = ScenePixels.notColour(ScenePixels.centre(scene(ctx)), BACKGROUND);
        ctx.check(what + " is out of the centre", notBackground < 0.1f, "< 0.1 of the pixels not the background",
                notBackground);
    }

    private static int[] mean(int[] pixels) {
        long r = 0, g = 0, b = 0;
        for (int pixel : pixels) {
            r += ARGB.red(pixel);
            g += ARGB.green(pixel);
            b += ARGB.blue(pixel);
        }
        return new int[]{(int) (r / pixels.length), (int) (g / pixels.length), (int) (b / pixels.length)};
    }

    private static void update(TestContext ctx, java.util.function.Consumer<MutableHook> change) {
        change.accept(ctx.get(HOOK));
        // the cached variant bakes what the hook returns into its meshes
        scene(ctx).needCompileCache();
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

    private static final class MutableHook implements ISceneBlockRenderHook {
        int color = -1;
        @Nullable
        Vector3f offset;

        @Override
        public int getColorMultiplier(Level world, BlockPos pos, BlockState state) {
            return color;
        }

        @Override
        public @Nullable Vector3f getOffset(Level world, BlockPos pos, BlockState state) {
            return offset;
        }
    }
}
