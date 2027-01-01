package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.math.curve.CurveKeys.Tangent;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;

/** Presets, tangents, fit to view and the numbers of the selected key, for a {@link CurveCanvas}. */
public class CurveTools extends UIElement {
    public final CurveCanvas canvas;
    public final Button presets, fit;
    public final Map<Tangent, Button> tangents = new EnumMap<>(Tangent.class);
    public final TextField time, value;

    public CurveTools(CurveCanvas canvas) {
        this.canvas = canvas;
        addClass("__curve-tools__");
        layout(layout -> layout.widthPercent(100).setFlexShrink(0)).moveInlineAsDefault();
        var row = ToolButtons.row();
        presets = ToolButtons.button((context, x, y, width, height, color) -> {
            line(context, color, x, y + height - 1, x + 2, y + height - 2, x + 4, y + 2, x + 7, y + 1);
            DrawerHelperClient.drawSolidRect(context, x + width - 4, y + height - 3, 4, 1, color);
            DrawerHelperClient.drawSolidRect(context, x + width - 3, y + height - 2, 2, 1, color);
        }, "ldlib.gui.curve.presets.tips", () -> false, button -> {
            var menu = TreeBuilder.Menu.start();
            canvas.addPresets(menu);
            ToolButtons.openBelow(menu, button);
        });
        row.addChild(presets);
        for (var tangent : Tangent.values()) {
            var button = ToolButtons.button((context, x, y, width, height, color) -> draw(tangent, context, x + width / 2, y + height / 2, color),
                    CurveCanvas.langKey(tangent) + ".tips", () -> canvas.getTangent() == tangent, pressed -> {
                        canvas.setTangent(tangent);
                        canvas.focus();
                    });
            tangents.put(tangent, button);
            row.addChild(button);
        }
        fit = ToolButtons.button((context, x, y, width, height, color) -> {
            for (int side = 0; side < 4; side++) {
                float cx = side % 2 == 0 ? x : x + width - 1, cy = side < 2 ? y : y + height - 1;
                DrawerHelperClient.drawSolidRect(context, side % 2 == 0 ? cx : cx - 2, cy, 3, 1, color);
                DrawerHelperClient.drawSolidRect(context, cx, side < 2 ? cy : cy - 2, 1, 3, color);
            }
            DrawerHelperClient.drawSolidRect(context, x + width / 2 - 1, y + height / 2 - 1, 2, 2, color);
        }, "ldlib.gui.curve.fit.tips", () -> false, button -> {
            canvas.fit();
            canvas.focus();
        });
        var time = new ToolButtons.Number("ldlib.gui.curve.time", "ldlib.gui.curve.time.tips", 0, 1, 0.01f, canvas::getTime, canvas::setTime);
        var value = new ToolButtons.Number("ldlib.gui.curve.value", "ldlib.gui.curve.value.tips", -Float.MAX_VALUE, Float.MAX_VALUE, 0.01f, canvas::getHeight, canvas::setHeight);
        row.addChildren(fit, time, value);
        this.time = time.field;
        this.value = value.field;
        addChild(row);
    }

    private static void line(GUIContext context, int color, float... points) {
        var line = new ArrayList<Vector2f>();
        for (int i = 0; i < points.length; i += 2) line.add(new Vector2f(points[i], points[i + 1]));
        CurveCanvas.stroke(context, line, color, 0.5f);
    }

    private static void curve(GUIContext context, int color, float x, float y, float... offsets) {
        var line = new ArrayList<Vector2f>();
        Vector2f a = new Vector2f(offsets[0], offsets[1]), b = new Vector2f(offsets[2], offsets[3]), c = new Vector2f(offsets[4], offsets[5]);
        for (int i = 0; i <= 8; i++) {
            float t = i / 8f;
            line.add(new Vector2f(a).lerp(b, t).lerp(new Vector2f(b).lerp(c, t), t).add(x, y));
        }
        CurveCanvas.stroke(context, line, color, 0.5f);
    }

    /** A key in the middle and what the curve does on either side of it. */
    private static void draw(Tangent tangent, GUIContext context, float x, float y, int color) {
        switch (tangent) {
            case AUTO -> {
                curve(context, color, x, y, -5, 4, -3, 0, 0, -1);
                curve(context, color, x, y, 0, -1, 3, -2, 5, -4);
                DrawerHelperClient.drawText(context, "A", x + 1.5f, y + 0.5f, 0.5f, color);
            }
            case SMOOTH -> {
                curve(context, color, x, y, -5, 4, -3, -2, 0, 0);
                curve(context, color, x, y, 0, 0, 3, 2, 5, -4);
            }
            case FLAT -> {
                curve(context, color, x, y, -5, 4, -3, 0, 0, 0);
                curve(context, color, x, y, 0, 0, 3, 0, 5, 4);
            }
            case LINEAR -> line(context, color, x - 5, y + 4, x, y - 2, x + 5, y + 4);
            case BROKEN -> {
                curve(context, color, x, y, -5, -3, -1, -3, 0, 2);
                curve(context, color, x, y, 0, 2, 1, -3, 5, -3);
            }
            case STEP -> line(context, color, x - 5, y + 3, x, y + 3, x + 0.01f, y - 3, x + 5, y - 3);
        }
        float at = switch (tangent) {
            case AUTO -> -1;
            case LINEAR -> -2;
            case BROKEN -> 2;
            case STEP -> -3;
            default -> 0;
        };
        DrawerHelperClient.drawSolidRect(context, x - 1, y + at - 1, 2, 2, color);
    }
}
