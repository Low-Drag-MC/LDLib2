package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.client.font.LDFonts;
import com.lowdragmc.lowdraglib2.client.shader.LDLibRenderPipelines;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.renderstate.FloatHSBRectRenderState;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.UIElementRenderer;
import com.lowdragmc.lowdraglib2.gui.ui.UIElementRendererRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UISurface;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.MCSprites;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.world.item.Items;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Hundreds of translucent shapes of every kind the UI draws, thrown over each other at random. Many sit exactly beside,
 * inside or on the edge of one drawn before, are clipped to their own box, or lie under a zoom or a rotation: the cases
 * where a wrong guess about what overlaps what, or about which clips can be left out, shows.
 */
final class RandomShapes extends UIElement {
    private static final IGuiTexture[] TEXTURES = {
            SpriteTexture.of(MCSprites.MC).setSprite(0, 48, 16, 16).setBorder(2).setColor(0xA0FFFFFF),
            SpriteTexture.of(MCSprites.MC).setSprite(0, 0, 16, 16).setBorder(5)
                    .setWrapMode(SpriteTexture.WrapMode.MIRRORED_REPEAT).setColor(0xC080FFC0),
            new ItemStackTexture(Items.DIAMOND_SWORD)};
    private static final UIElementRenderer<RandomShapes> RENDERER = new UIElementRenderer<RandomShapes>() {
        @Override
        public void drawContents(RandomShapes element, IGUIContext context) {
            UIElementRenderer.super.drawContents(element, context);
            if (context instanceof GUIContext guiContext) element.draw(guiContext);
        }
    };
    private final long seed;
    private final int count;
    private final float[] last = {10, 10, 60, 40};

    RandomShapes(long seed, int count) {
        this.seed = seed;
        this.count = count;
        UIElementRendererRegistry.register(RandomShapes.class, RENDERER);
        layout(layout -> layout.widthPercent(100).heightPercent(100));
    }

    private void draw(GUIContext context) {
        var random = new Random(seed);
        last[0] = last[1] = 10;
        last[2] = 60;
        last[3] = 40;
        for (int i = 0; i < count; i++) {
            boolean posed = random.nextInt(4) == 0;
            if (posed) {
                context.pose.pushPose();
                context.pose.translate(random.nextInt(60), random.nextInt(40));
                float zoom = 0.4f + random.nextFloat() * 1.4f;
                context.pose.scale(zoom, random.nextInt(3) == 0 ? zoom * (0.4f + random.nextFloat() * 2) : zoom);
                if (random.nextInt(3) == 0) context.pose.rotate((random.nextFloat() - 0.5f) * 0.8f);
            }
            shape(context, random);
            if (posed) context.pose.popPose();
        }
    }

    private void shape(GUIContext context, Random random) {
        float[] box = place(random);
        float x = box[0], y = box[1], width = box[2], height = box[3];
        int clips = 0;
        switch (random.nextInt(8)) {
            case 0 -> {
                context.enableScissor(x, y, width, height);
                clips = 1;
            }
            case 1 -> {
                context.enableScissor(x - random.nextFloat() * 2, y - random.nextInt(3), width + random.nextInt(4),
                        height + 2);
                context.enableScissor(x + random.nextFloat() * 8 - 4, y - 1, width, height + random.nextFloat() * 3);
                clips = 2;
            }
            case 2 -> {
                context.enableScissor(x + width / 3, y + 1.3f, width / 2, height * 2);
                clips = 1;
            }
            case 3 -> {
                context.enableScissor((int) x - 20, (int) y - 20, 200, 150);
                clips = 1;
            }
            default -> {
            }
        }
        paint(context, random, x, y, width, height);
        while (clips-- > 0) context.disableScissor();
    }

    private float[] place(Random random) {
        float width = snap(random, 6 + random.nextFloat() * 70), height = snap(random, 5 + random.nextFloat() * 40);
        float x, y;
        switch (random.nextInt(6)) {
            case 0 -> {
                x = last[0] + last[2];
                y = last[1];
                height = last[3];
            }
            case 1 -> {
                x = last[0];
                y = last[1] + last[3];
            }
            case 2 -> {
                x = last[0] + last[2] - 1;
                y = last[1] + 1;
            }
            default -> {
                x = snap(random, random.nextFloat() * Math.max(40, getSizeWidth() - 90));
                y = snap(random, random.nextFloat() * Math.max(40, getSizeHeight() - 60));
            }
        }
        if (x > getSizeWidth() - 30 || y > getSizeHeight() - 20) {
            x = random.nextInt(60);
            y = random.nextInt(60);
        }
        last[0] = x;
        last[1] = y;
        last[2] = width;
        last[3] = height;
        return new float[]{getPositionX() + x, getPositionY() + y, width, height};
    }

    private static float snap(Random random, float value) {
        return switch (random.nextInt(4)) {
            case 0 -> value;
            case 1 -> Math.round(value * 4) / 4f;
            default -> Math.round(value);
        };
    }

    private void paint(GUIContext context, Random random, float x, float y, float width, float height) {
        int color = 0x90000000 | random.nextInt(0x1000000), other = 0xB0000000 | random.nextInt(0x1000000);
        switch (random.nextInt(12)) {
            case 0, 1 -> DrawerHelperClient.drawSolidRect(context, x, y, width, height, color);
            case 2 -> DrawerHelperClient.drawGradientRect(context, x, y, width, height, color, other, random.nextBoolean());
            case 3 -> context.fillRoundedRect(x, y, width, height, radius(random), color);
            case 4 -> context.borderRoundedRect(x, y, width, height, radius(random), 1 + random.nextInt(2), color);
            case 5 -> context.drawTexture(TEXTURES[random.nextInt(TEXTURES.length)], x, y, width, height);
            case 6 -> context.fillTriangle(LDLibRenderPipelines.GUI_TRIANGLE,
                    new Vector2f(x, y), new Vector2f(x, y + height), new Vector2f(x + width, y + height), color);
            case 7 -> {
                if (random.nextBoolean()) {
                    DrawerHelperClient.drawLines(context, line(random, x, y, width, height), color, other,
                            0.5f + random.nextFloat() * 2);
                } else {
                    DrawerHelperClient.drawTexLines(context, LDLibRenderPipelines.GRAPH_WIRE, TextureSetup.noTexture(),
                            line(random, x, y, width, height), color, other, 1 + random.nextFloat() * 6);
                }
            }
            case 8 -> {
                var text = "gjQ" + random.nextInt(100) + "生命";
                LDFonts.drawText(context, LDFonts.font(), text, x, y, 0xFF000000 | color, random.nextBoolean());
                // over the last sliver of its last glyph, where the two are only just touching
                DrawerHelperClient.drawSolidRect(context, x + LDFonts.font().width(text) - 1.5f + random.nextFloat(), y,
                        12, 9, 0xFF000000 | other);
            }
            case 9 -> {
                var font = Minecraft.getInstance().font;
                context.graphics.text(font, "Mj" + random.nextInt(100), (int) x, (int) y, other, random.nextBoolean());
                // Minecraft's own fill and a rect that covers a sliver of it, or that it covers a sliver of
                boolean under = random.nextBoolean();
                if (under) sliver(context, random, (int) x + 14, (int) y + 9, other);
                context.graphics.fill((int) x + 4, (int) y + 3, (int) x + 14, (int) y + 9, 0xFF000000 | color);
                if (!under) sliver(context, random, (int) x + 14, (int) y + 9, other);
            }
            case 10 -> corners(context, random, x, y, color, other);
            default -> context.addGuiElement(new FloatHSBRectRenderState(LDLibRenderPipelines.HSB,
                    TextureSetup.noTexture(), context.pose.copyPose(), x, y, x + width, y + height,
                    new float[]{random.nextInt(360), 1, 1, 0.6f}, new float[]{random.nextInt(360), 1, 1, 0.6f},
                    new float[]{random.nextInt(360), 1, 1, 0.6f}, new float[]{random.nextInt(360), 1, 1, 0.6f},
                    context.peekScissor()));
        }
    }

    private static void sliver(GUIContext context, Random random, float right, float bottom, int color) {
        float sliver = random.nextFloat() * 0.6f;
        boolean beside = random.nextBoolean();
        context.fillRoundedRect(beside ? right - sliver : right - 10, beside ? bottom - 6 : bottom - sliver, 10, 6,
                new Vector4f(), 0xFF000000 | color);
    }

    /** Two shapes whose corners all but meet under a pose that stretches them, which carries a soft edge further. */
    private static void corners(GUIContext context, Random random, float x, float y, int color, int other) {
        float scaleX = 1, scaleY = 1;
        if (random.nextBoolean()) {
            scaleX += random.nextFloat() * 5;
        } else {
            scaleY += random.nextFloat() * 5;
        }
        var surface = UISurface.current();
        float gapX = (float) (random.nextFloat() * 2 / surface.pixelsPerUnitX()) / scaleX;
        float gapY = (float) (random.nextFloat() * 2 / surface.pixelsPerUnitY()) / scaleY;
        boolean softFirst = random.nextBoolean();
        context.pose.pushPose();
        context.pose.translate(x, y);
        context.pose.scale(scaleX, scaleY);
        if (softFirst) context.fillRoundedRect(0, 0, 6, 6, new Vector4f(), 0xFF000000 | color);
        DrawerHelperClient.drawSolidRect(context, 6 + gapX, 6 + gapY, 5, 5, 0xFF000000 | other);
        if (!softFirst) context.fillRoundedRect(0, 0, 6, 6, new Vector4f(), 0xFF000000 | color);
        context.pose.popPose();
    }

    private static Vector4f radius(Random random) {
        return random.nextBoolean() ? new Vector4f(random.nextInt(6)) : new Vector4f(0, 3, 1.5f, 5);
    }

    private static List<Vector2f> line(Random random, float x, float y, float width, float height) {
        var points = new ArrayList<Vector2f>();
        for (int i = 0; i < 2 + random.nextInt(7); i++) {
            points.add(new Vector2f(x + random.nextFloat() * width, y + random.nextFloat() * height));
        }
        return points;
    }
}
