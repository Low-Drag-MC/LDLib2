package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.texture.SDFRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.rendering.GuiTextureRenderer;
import com.lowdragmc.lowdraglib2.gui.texture.rendering.GuiTextureRendererRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UIElementRenderer;
import com.lowdragmc.lowdraglib2.gui.ui.UIElementRendererRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIRenderProfiler;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.MCSprites;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.ScenarioOptions;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntFunction;

/**
 * What a UI is made of has to reach Minecraft's GUI renderer in a shape it can batch: a grid of the same cell must take
 * about as many GPU draws however many cells there are. A cell whose fills, text or sprites cannot share a draw with
 * its neighbours' shows up as a count that grows with the grid.
 */
@LDLRegisterClient(name = "ui_draw_batching", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class UIDrawBatchingScenario implements UIScenario {
    private static final int FEW = 12, MANY = 96;
    /** Draws the larger grid may add: cells that overlap a neighbour can sit a layer higher. */
    private static final int SLACK = 4;

    @Override
    public void configure(ScenarioOptions options) {
        options.tags("rendering").defaultSettleMs(0).guiScale(2);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.step("register the text cell", ctx -> UIElementRendererRegistry.register(TextCell.class, TextCell.RENDERER));
        grid(s, "ldlib_widgets", UIDrawBatchingScenario::widgetCell);
        grid(s, "minecraft_text", index -> new TextCell(index, false));
        grid(s, "minecraft_text_mixed_pages", index -> new TextCell(index, true));
        grid(s, "tiled_sprites", UIDrawBatchingScenario::spriteCell);

        s.group("sprites drawn as one element", g -> g
                .openModularUI("sprites", UIDrawBatchingScenario::spriteScene)
                .awaitScreen(ModularUIScreen.class)
                .awaitModularUI()
                .step("opaque backdrop, frozen clock", ctx -> {
                    UIFrameEquivalence.opaqueBackdrop(ctx);
                    UIFrameEquivalence.freezeClock();
                })
                .step("piece by piece", ctx -> useSprites(new PiecewiseSpriteRenderer()))
                .frames(3)
                .step("grab", ctx -> ctx.put("pieces", UIFrameEquivalence.grab()))
                .step("as one element", ctx -> useSprites(null))
                .frames(3)
                .step("the same pixels", ctx -> UIFrameEquivalence.expectSame(ctx, ctx.scenarioName(),
                        "sprites_pieces_vs_one", ctx.get("pieces"), UIFrameEquivalence.grab()))
                .step("release", ctx -> {
                    ctx.state().remove("pieces");
                    UIFrameEquivalence.thawClock();
                })
                .closeScreen());
        s.teardown("live clock, default sprites", ctx -> {
            UIFrameEquivalence.thawClock();
            useSprites(null);
        });
    }

    private static void useSprites(@Nullable GuiTextureRenderer<SpriteTexture> renderer) {
        GuiTextureRendererRegistry.register(SpriteTexture.class,
                renderer == null ? new SpriteTexture.RegisteredSpriteTextureRenderer() : renderer);
    }

    /** The bench's sprites, then some drawn smaller than their borders. */
    private static ModularUI spriteScene(TestContext ctx) {
        var ui = UIRenderBenchScenario.spriteScene(ctx);
        for (int i = 0; i < 12; i++) {
            var small = new UIElement();
            int size = i;
            small.layout(layout -> layout.width(3 + size).height(14 - size));
            small.style(style -> style.backgroundTexture(SpriteTexture.of(MCSprites.MC).setSprite(0, 0, 16, 16)
                    .setBorder(5).setColor(0xC0FFFFFF).setWrapMode(SpriteTexture.WrapMode.REPEAT)));
            ui.ui.rootElement.addChild(small);
        }
        return ui;
    }

    private static UIElement spriteCell(int index) {
        var cell = new UIElement();
        cell.layout(layout -> layout.width(70).height(34));
        cell.style(style -> style.backgroundTexture(SpriteTexture.of(MCSprites.MC).setSprite(0, 48, 16, 16).setBorder(2)
                .setWrapMode(index % 2 == 0 ? SpriteTexture.WrapMode.REPEAT : SpriteTexture.WrapMode.MIRRORED_REPEAT)));
        cell.addChild(new Label().setText("sprite " + index));
        return cell;
    }

    private static void grid(ScenarioBuilder s, String name, IntFunction<UIElement> cell) {
        s.group(name, g -> {
            for (int cells : new int[]{FEW, MANY}) {
                g.openModularUI(name + "_" + cells, ctx -> gridOf(ctx, cells, cell))
                        .awaitScreen(ModularUIScreen.class)
                        .awaitModularUI()
                        .frames(10)
                        .screenshot(name + "_" + cells)
                        .step("count draws", ctx -> UIRenderProfiler.start())
                        .frames(5)
                        .step("collect " + cells + " cells", ctx -> {
                            var draws = UIRenderProfiler.Result.stats(UIRenderProfiler.stop().guiDraws());
                            ctx.require("frames were counted", draws.p50() > 0);
                            ctx.log("%s: %d cells, %.0f draws".formatted(name, cells, draws.p50()));
                            ctx.put(name + cells, draws.p50());
                        })
                        .closeScreen();
            }
            g.step("draws do not grow with the grid", ctx -> {
                double few = ctx.<Double>get(name + FEW), many = ctx.<Double>get(name + MANY);
                ctx.check(name + ": draws for " + MANY + " cells", many <= few + SLACK, "<= " + (few + SLACK), many);
            });
        });
    }

    private static ModularUI gridOf(TestContext ctx, int cells, IntFunction<UIElement> cell) {
        var root = new UIElement();
        root.layout(layout -> layout.flexDirection(FlexDirection.ROW).flexWrap(FlexWrap.WRAP).paddingAll(6).gapAll(4));
        for (int i = 0; i < cells; i++) {
            root.addChild(cell.apply(i));
        }
        return UIRenderBenchScenario.themed(ctx, root);
    }

    private static UIElement widgetCell(int index) {
        var cell = new UIElement();
        cell.layout(layout -> layout.width(70).height(34).paddingAll(3).gapAll(2));
        cell.style(style -> style.backgroundTexture(index % 2 == 0
                ? SDFRectTexture.of(0xE0404650).setRadius(5).setStroke(1).setBorderColor(0xFF8090A0)
                : Sprites.BORDER));
        cell.addChildren(new Label().setText("Cell " + index), new Button().setText("生命 " + index));
        return cell;
    }

    /** Text in Minecraft's own font between fills that lie under it and over it. */
    private static final class TextCell extends UIElement {
        private static final UIElementRenderer<TextCell> RENDERER = new UIElementRenderer<TextCell>() {
            @Override
            public void drawContents(TextCell element, IGUIContext context) {
                UIElementRenderer.super.drawContents(element, context);
                if (context instanceof GUIContext guiContext) element.draw(guiContext);
            }
        };
        private final int index;
        private final boolean mixedPages;

        private TextCell(int index, boolean mixedPages) {
            this.index = index;
            this.mixedPages = mixedPages;
            layout(layout -> layout.width(70).height(34));
            if (index % 5 == 4) layout(layout -> layout.marginLeft(-18));
        }

        private void draw(GUIContext context) {
            var graphics = context.graphics;
            var font = Minecraft.getInstance().font;
            int left = (int) getPositionX(), top = (int) getPositionY();
            int right = left + (int) getSizeWidth(), bottom = top + (int) getSizeHeight();
            int color = 0xFF000000 | (index * 0x3C6EF3 & 0xFFFFFF);
            graphics.fill(left, top, right, bottom, 0xFF101010);
            graphics.fill(left + 1, bottom - 6, left + 1 + index * 7 % 60, bottom - 1, color);
            if (mixedPages && index % 2 == 1) {
                graphics.text(font, Component.literal("生命 " + index).withStyle(ChatFormatting.BOLD),
                        left + 2, top + 2, 0xFFFFFFFF, false);
            } else {
                graphics.text(font, "HP " + index, left + 2, top + 2, 0xFFFFFFFF, true);
            }
            graphics.fill(left + 12, top + 4, left + 22, top + 14, 0x80FF4040);
            graphics.text(font, String.valueOf(index % 10), right - 8, bottom - 16, 0xFFFFFFFF, true);
        }
    }
}
