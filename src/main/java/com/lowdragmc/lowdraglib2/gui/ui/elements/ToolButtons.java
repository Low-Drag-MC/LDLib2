package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The small buttons and number fields above the {@link CurveCanvas curve} and {@link GradientEditor gradient} editors. */
final class ToolButtons {
    private static final int LIT = 0xffff9f1a;

    /** A picture drawn in the colour the theme gives to white icons on buttons. */
    @FunctionalInterface
    interface Glyph {
        void draw(GUIContext context, float x, float y, float width, float height, int color);
    }

    private ToolButtons() {
    }

    static UIElement row() {
        return new UIElement().layout(layout -> {
            layout.widthPercent(100);
            layout.flexDirection(FlexDirection.ROW);
            layout.wrap(FlexWrap.WRAP);
            layout.alignItems(AlignItems.CENTER);
            layout.gapAll(2);
            layout.setFlexShrink(0);
        }).moveInlineAsDefault().addClass("__tool-row__");
    }

    static Button button(Glyph glyph, String tooltip, BooleanSupplier lit, Consumer<Button> action) {
        var button = new Button();
        button.noText().setOnClick(event -> {
            if (event.button == 0) action.accept(button);
        });
        button.layout(layout -> layout.width(14).height(14)).style(style -> style.tooltips(tooltip));
        button.addClass("__tool-button__").moveInlineAsDefault();
        button.addChild(new UIElement() {
            @Override
            protected void drawBackgroundAdditional(@NotNull IGUIContext guiContext) {
                super.drawBackgroundAdditional(guiContext);
                if (!(guiContext instanceof GUIContext context)) return;
                float x = getPositionX(), y = getPositionY(), width = getSizeWidth(), height = getSizeHeight();
                glyph.draw(context, x, y, width, height, button.isActive() ? context.elementColor : context.elementColor & 0x60ffffff);
                if (lit.getAsBoolean()) DrawerHelperClient.drawSolidRect(context, x - 1, y + height + 0.5f, width + 2, 1.5f, LIT);
            }
        }.layout(layout -> layout.widthPercent(100).heightPercent(100)).addClasses("__icon__", "__white_icon__"));
        return button;
    }

    static void open(TreeBuilder.Menu menu, UIElement from, float x, float y) {
        var mui = from.getModularUI();
        if (mui == null || menu.isEmpty()) return;
        var root = mui.ui.rootElement;
        var at = root.worldToLocalLayoutOffset(new Vector2f(x, y));
        root.addChild(new Menu<>(menu.build(), TreeBuilder.Menu::uiProvider)
                .setHoverTextureProvider(TreeBuilder.Menu::hoverTextureProvider)
                .setOnNodeClicked(TreeBuilder.Menu::handle)
                .layout(layout -> layout.left(at.x).top(at.y)));
    }

    static void openBelow(TreeBuilder.Menu menu, UIElement from) {
        var at = from.localToWorld(new Vector2f(from.getPositionX(), from.getPositionY() + from.getSizeHeight()));
        open(menu, from, at.x, at.y);
    }

    /** A number with its name in front, always the one of what it stands for unless it is being typed. */
    static final class Number extends UIElement {
        final TextField field = new TextField();
        private final Supplier<Float> getter;

        Number(String label, String tooltip, float min, float max, float wheel, Supplier<@Nullable Float> getter, Consumer<Float> setter) {
            this.getter = getter;
            layout(layout -> layout.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(2).setFlexShrink(0));
            style(style -> style.tooltips(tooltip));
            moveInlineAsDefault();
            addClass("__tool-number__");
            var name = new Label();
            name.textStyle(style -> style.adaptiveWidth(true).textAlignVertical(Vertical.CENTER)).setText(label);
            name.layout(layout -> layout.height(12).marginLeft(2)).moveInlineAsDefault();
            field.setNumbersOnlyFloat(min, max).setWheelDur(wheel).textFieldStyle(style -> style.placeholder(Component.empty()));
            field.layout(layout -> layout.width(42)).moveInlineAsDefault();
            field.setTextResponder(text -> {
                try {
                    setter.accept(Float.parseFloat(text));
                } catch (NumberFormatException ignored) {
                }
            });
            addChildren(name, field);
            addEventListener(UIEvents.TICK, event -> sync());
            sync();
        }

        void sync() {
            var mui = getModularUI();
            var value = getter.get();
            field.setActive(value != null);
            if (field.isEdited() || mui != null && mui.getDragHandler().isDragging() && mui.getDragHandler().dragSource == field) return;
            var text = value == null ? "" : CurveCanvas.trim(String.format(Locale.ROOT, "%.4f", value));
            if (!text.equals(field.getValue())) field.setText(text, false);
        }
    }
}
