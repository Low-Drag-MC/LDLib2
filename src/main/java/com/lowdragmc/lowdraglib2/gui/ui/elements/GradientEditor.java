package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.mojang.blaze3d.platform.InputConstants;
import com.lowdragmc.lowdraglib2.client.font.LDFonts;
import com.lowdragmc.lowdraglib2.gui.texture.GuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.math.GradientColor;
import com.lowdragmc.lowdraglib2.math.GradientKeys;
import com.lowdragmc.lowdraglib2.math.GradientPreset;
import com.lowdragmc.lowdraglib2.utils.ColorUtils;
import com.lowdragmc.lowdraglib2.utils.LocalizationUtils;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

import java.util.function.Consumer;

/**
 * Edits a {@link GradientColor} in place: the keys of the alpha stand above the bar, those of the colour below it. A
 * colour can be brighter than 1 if the editor is told that whatever uses the gradient can do something with that.
 */
public class GradientEditor extends BindableUIElement<GradientColor> {
    /** The two rails with the bar between them. */
    public final UIElement gradientPreview = new UIElement();
    public final UIElement alphaIndicatorContainer = new UIElement(), rgbIndicatorContainer = new UIElement();
    public final UIElement bar = new UIElement();
    public final UIElement tools = ToolButtons.row();
    public final Button presets, spread, reverse, remove;
    public final TextField position, alpha, brightness;
    public final UIElement alphaSlider = new UIElement();
    public final ColorSelector colorSelector = new ColorSelector();
    /** What the selected key holds. */
    public final UIElement details = new UIElement();
    @Getter
    protected final boolean hdr;
    /** How many keys of each kind there may be. */
    @Getter
    @Setter
    private int maxKeys = Integer.MAX_VALUE;
    @Getter
    protected GradientColor value = new GradientColor();

    private static final float MARK = 7, RAIL = 9;
    private static final int SELECTED = 0xffff9f1a, BODY = 0xffe2e4e8, EDGE = 0xff17181a;

    private final ToolButtons.Number alphaNumber, brightnessNumber;
    private boolean selectedAlpha;
    private int selected = 0;
    /** The colour picker knows no brightness; kept apart, or the colour picked would become another one. */
    private float selectedBrightness = 1;
    private boolean dragging, moved;
    private float pressX, grabX, detailsHeight;
    private long lastNudge;

    private record Place(boolean alpha, float at) {
    }

    public GradientEditor(boolean hdr) {
        this.hdr = hdr;
        addClass("__gradient-editor__");
        layout(layout -> layout.gapAll(3)).moveInlineAsDefault();

        presets = ToolButtons.button((context, x, y, width, height, color) -> {
            for (int i = 0; i < 8; i++) {
                DrawerHelperClient.drawSolidRect(context, x + i * width / 8, y + 1, width / 8 + 0.1f, 4, color & 0xffffff | (40 + i * 30) << 24);
            }
            DrawerHelperClient.drawSolidRect(context, x + width - 4, y + height - 3, 4, 1, color);
            DrawerHelperClient.drawSolidRect(context, x + width - 3, y + height - 2, 2, 1, color);
        }, "ldlib.gui.gradient.presets.tips", () -> false, button -> {
            var menu = TreeBuilder.Menu.start();
            addPresets(menu);
            ToolButtons.openBelow(menu, button);
        });
        spread = ToolButtons.button((context, x, y, width, height, color) -> {
            for (int i = 0; i < 4; i++) DrawerHelperClient.drawSolidRect(context, x + i * (width - 1) / 3, y + 2, 1, height - 4, color);
            DrawerHelperClient.drawSolidRect(context, x, y + height / 2 - 0.5f, width, 1, color);
        }, "ldlib.gui.gradient.spread.tips", () -> false, button -> spread());
        reverse = ToolButtons.button((context, x, y, width, height, color) -> {
            arrow(context, x, y + height / 2 - 2, width, false, color);
            arrow(context, x, y + height / 2 + 2, width, true, color);
        }, "ldlib.gui.gradient.reverse.tips", () -> false, button -> reverse());
        remove = ToolButtons.button((context, x, y, width, height, color) -> context.drawTexture(Icons.DELETE.copy().setColor(color),
                x, y, width, height), "ldlib.gui.gradient.remove.tips", () -> false, button -> removeSelected());
        var positionNumber = new ToolButtons.Number("ldlib.gui.gradient.position", "ldlib.gui.gradient.position.tips", 0, 1, 0.01f,
                () -> isSelected() ? (Float) GradientKeys.position(value, selectedAlpha, selected) : null, this::setPosition);
        alphaNumber = new ToolButtons.Number("ldlib.gui.gradient.alpha", "ldlib.gui.gradient.alpha.tips", 0, 1, 0.01f,
                () -> isSelected() && selectedAlpha ? (Float) value.getAP().get(selected).y() : null, this::setAlpha);
        brightnessNumber = new ToolButtons.Number("ldlib.gui.gradient.brightness", "ldlib.gui.gradient.brightness.tips", 0, 1000, 0.1f,
                () -> isSelected() && !selectedAlpha ? (Float) selectedBrightness : null, this::setBrightness);
        position = positionNumber.field;
        alpha = alphaNumber.field;
        brightness = brightnessNumber.field;
        tools.addChildren(presets, spread, reverse, remove, positionNumber, alphaNumber, brightnessNumber);

        for (var rail : new UIElement[]{alphaIndicatorContainer, rgbIndicatorContainer}) {
            rail.layout(layout -> layout.height(RAIL).widthPercent(100)).moveInlineAsDefault();
        }
        alphaIndicatorContainer.addClass("__gradient-editor_alpha-rail__");
        rgbIndicatorContainer.addClass("__gradient-editor_color-rail__");
        bar.layout(layout -> layout.height(24).widthPercent(100))
                .style(style -> style.backgroundTexture(GuiTexture.of((context, x, y, width, height) -> {
                    DrawerHelperClient.drawSolidRect(context, x - 0.5f, y - 0.5f, width + 1, height + 1, EDGE);
                    drawBar(context, x, y, width, height);
                })))
                .addClass("__gradient-editor_bar__").moveInlineAsDefault();
        gradientPreview.layout(layout -> layout.paddingHorizontal(MARK / 2 + 0.5f).setFlexShrink(0)).moveInlineAsDefault();
        gradientPreview.setFocusable(true);
        gradientPreview.style(style -> style.overlayTexture(GuiTexture.of((context, x, y, width, height) -> drawGhost(context, x, width))));
        gradientPreview.addChildren(alphaIndicatorContainer, bar, rgbIndicatorContainer);
        gradientPreview.addEventListener(UIEvents.MOUSE_DOWN, this::onMouseDown);
        gradientPreview.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onDrag);
        gradientPreview.addEventListener(UIEvents.DRAG_END, event -> dragging = false);
        gradientPreview.addEventListener(UIEvents.KEY_DOWN, this::onKeyDown);

        alphaSlider.layout(layout -> layout.height(12).widthPercent(100)).style(style -> style.backgroundTexture(GuiTexture.of(this::drawAlphaSlider)));
        alphaSlider.addClass("__gradient-editor_alpha-slider__").moveInlineAsDefault();
        alphaSlider.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button != 0) return;
            alphaSlider.startDrag(null, null);
            slideAlpha(event);
        });
        alphaSlider.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::slideAlpha);
        colorSelector.setOnColorChangeListener(this::setColor);
        colorSelector.alphaSlider.setDisplay(false);
        details.addClass("__gradient-editor_details__");
        details.addChildren(alphaSlider, colorSelector);
        details.addEventListener(UIEvents.LAYOUT_CHANGED, event -> arrange());

        addChildren(tools, gradientPreview, details);
        refresh();
    }

    @Override
    public String name() {
        return "gradient-editor";
    }

    private static void arrow(GUIContext context, float x, float y, float width, boolean left, int color) {
        DrawerHelperClient.drawSolidRect(context, x, y - 0.5f, width, 1, color);
        float tip = left ? x : x + width;
        DrawerHelperClient.drawSolidRect(context, left ? tip + 1 : tip - 2, y - 1.5f, 1, 3, color);
    }

    /** The picker beside its numbers if there is room, or above them. */
    private void arrange() {
        float width = details.getContentWidth(), picker = Math.clamp(width * 0.45f, 60, 92);
        boolean wide = width >= 145;
        colorSelector.layout(layout -> layout.flexDirection(wide ? FlexDirection.ROW : FlexDirection.COLUMN).gapAll(wide ? 4 : 0));
        colorSelector.pickerContainer.layout(layout -> {
            if (wide) layout.width(picker);
            else layout.widthPercent(100);
        });
        colorSelector.textContainer.layout(layout -> layout.setFlexGrow(wide ? 1 : 0).marginTop(wide ? 0 : 2));
        // the same height for both kinds, or the window would jump
        if (colorSelector.isDisplayed()) detailsHeight = colorSelector.getSizeHeight();
        details.layout(layout -> layout.minHeight(colorSelector.isDisplayed() ? 0 : detailsHeight));
    }

    // ---- the value ---------------------------------------------------------------------------

    public GradientEditor setOnColorGradientChangeListener(Consumer<GradientColor> listener) {
        registerValueListener(listener);
        return this;
    }

    @Override
    public GradientEditor setValue(@Nullable GradientColor value, boolean notify) {
        if (value == null) return this;
        this.value = value;
        if (notify) notifyListeners();
        refresh();
        return this;
    }

    /** Whether there is a key selected at all. */
    public boolean isSelected() {
        return selected >= 0 && selected < GradientKeys.count(value, selectedAlpha);
    }

    public boolean isAlphaSelected() {
        return selectedAlpha;
    }

    public int getSelected() {
        return selected;
    }

    public void select(boolean alpha, int index) {
        if (alpha != selectedAlpha || index != selected) selectedBrightness = -1;
        selectedAlpha = alpha;
        selected = index;
        refresh();
    }

    /** To be called when the gradient was changed from outside. */
    public void refresh() {
        if (!isSelected()) selected = Math.min(Math.max(0, selected), GradientKeys.count(value, selectedAlpha) - 1);
        for (boolean alpha : new boolean[]{true, false}) {
            var rail = alpha ? alphaIndicatorContainer : rgbIndicatorContainer;
            int count = GradientKeys.count(value, alpha);
            if (rail.getChildren().size() != count) {
                rail.clearAllChildren();
                for (int i = 0; i < count; i++) rail.addChild(mark(alpha, i));
            }
            for (int i = 0; i < count; i++) {
                float at = GradientKeys.position(value, alpha, i);
                rail.getChildren().get(i).layout(layout -> layout.leftPercent(at * 100));
            }
        }
        boolean color = isSelected() && !selectedAlpha;
        if (color) {
            var key = value.getRgbP().get(selected);
            int shown = colorSelector.getColor();
            float light = Math.max(0, selectedBrightness);
            boolean same = selectedBrightness >= 0 && Math.abs(ColorUtils.red(shown) * light - key.y()) < 0.004f * Math.max(1, light)
                    && Math.abs(ColorUtils.green(shown) * light - key.z()) < 0.004f * Math.max(1, light)
                    && Math.abs(ColorUtils.blue(shown) * light - key.w()) < 0.004f * Math.max(1, light);
            if (!same) {
                var split = GradientKeys.color(value, selected);
                selectedBrightness = split.getIntensity();
                colorSelector.setColor(split.baseARGB() | 0xff000000, false);
            }
        }
        colorSelector.setDisplay(color);
        alphaSlider.setDisplay(isSelected() && selectedAlpha);
        alphaNumber.setDisplay(selectedAlpha);
        brightnessNumber.setDisplay(hdr && !selectedAlpha);
        remove.setActive(isSelected() && GradientKeys.count(value, selectedAlpha) > 1);
    }

    private void changed() {
        refresh();
        notifyListeners();
    }

    /** Something that is one step for undo, not one with what came before. */
    private void act(Runnable action) {
        var mui = getModularUI();
        if (mui != null) mui.nextGesture();
        action.run();
        changed();
    }

    public void setPosition(float position) {
        if (!isSelected()) return;
        selected = GradientKeys.move(value, selectedAlpha, selected, position);
        changed();
    }

    public void setAlpha(float alpha) {
        if (!isSelected() || !selectedAlpha) return;
        GradientKeys.setAlpha(value, selected, Math.clamp(alpha, 0, 1));
        changed();
    }

    public void setBrightness(float brightness) {
        if (!isSelected() || selectedAlpha) return;
        selectedBrightness = Math.max(0, brightness);
        setColor(colorSelector.getColor());
    }

    private void setColor(int color) {
        if (!isSelected() || selectedAlpha) return;
        if (selectedBrightness < 0) selectedBrightness = 1;
        GradientKeys.setColor(value, selected, ColorUtils.red(color), ColorUtils.green(color), ColorUtils.blue(color), selectedBrightness);
        changed();
    }

    public void removeSelected() {
        if (!isSelected() || GradientKeys.count(value, selectedAlpha) < 2) return;
        act(() -> {
            GradientKeys.remove(value, selectedAlpha, selected);
            selected = Math.min(selected, GradientKeys.count(value, selectedAlpha) - 1);
            selectedBrightness = -1;
        });
    }

    /** Puts the keys of the kind that is selected at even distances. */
    public void spread() {
        act(() -> GradientKeys.spread(value, selectedAlpha));
    }

    public void reverse() {
        act(() -> {
            GradientKeys.reverse(value);
            if (isSelected()) selected = GradientKeys.count(value, selectedAlpha) - 1 - selected;
        });
    }

    public void apply(GradientPreset preset) {
        act(() -> {
            preset.apply(value, hdr);
            selected = 0;
            selectedBrightness = -1;
        });
    }

    protected void addPresets(TreeBuilder.Menu menu) {
        for (var preset : GradientPreset.values()) {
            var gradient = preset.create();
            menu.leaf(GuiTexture.of((context, x, y, width, height) -> drawGradient(context, x, y, width, height, gradient)),
                    preset.langKey(), () -> apply(preset));
        }
    }

    /** The colour (from 0 to 1 and, if bright, beyond) and alpha at a place, as they are shown. */
    protected Vector4f sample(float at) {
        var rgb = value.getRGB(at);
        return new Vector4f(rgb.x, rgb.y, rgb.z, value.getAlpha(at));
    }

    // ---- the mouse and the keyboard ----------------------------------------------------------

    private float at(float mouseX) {
        return Math.clamp((mouseX - bar.getPositionX()) / Math.max(1, bar.getSizeWidth()), 0, 1);
    }

    /** Which kind of key a press there adds: those of the alpha in the upper third and above it. */
    private Place place(float mouseX, float mouseY) {
        return new Place(mouseY < bar.getPositionY() + bar.getSizeHeight() / 3, at(mouseX));
    }

    /** The key under the mouse, which is above or below the bar. */
    private int hit(Place place, float mouseX, float mouseY) {
        var rail = place.alpha ? alphaIndicatorContainer : rgbIndicatorContainer;
        if (mouseY < rail.getPositionY() - 1 || mouseY > rail.getPositionY() + rail.getSizeHeight() + 1) return -1;
        int hit = -1;
        float nearest = MARK / 2 + 1;
        for (int i = 0; i < GradientKeys.count(value, place.alpha); i++) {
            float distance = Math.abs(bar.getPositionX() + GradientKeys.position(value, place.alpha, i) * bar.getSizeWidth() - mouseX)
                    - (selectedAlpha == place.alpha && selected == i ? 1 : 0);
            if (distance > nearest) continue;
            nearest = distance;
            hit = i;
        }
        return hit;
    }

    private void onMouseDown(UIEvent event) {
        var mouse = getLocalMouse(event.x, event.y);
        var place = place(mouse.x, mouse.y);
        int hit = hit(place, mouse.x, mouse.y);
        event.stopPropagation();
        if (event.button == 1) {
            if (hit >= 0) {
                select(place.alpha, hit);
                removeSelected();
            } else {
                var menu = TreeBuilder.Menu.start();
                menu.branch("ldlib.gui.gradient.presets", this::addPresets);
                menu.leaf("ldlib.gui.gradient.spread", this::spread);
                menu.leaf("ldlib.gui.gradient.reverse", this::reverse);
                ToolButtons.open(menu, this, event.x, event.y);
            }
            return;
        }
        if (event.button != 0) return;
        if (hit >= 0) {
            select(place.alpha, hit);
        } else {
            if (GradientKeys.count(value, place.alpha) >= maxKeys) return;
            var color = sample(place.at);
            int index = GradientKeys.insert(value, place.alpha, place.at);
            if (place.alpha) {
                GradientKeys.setAlpha(value, index, color.w);
            } else {
                GradientKeys.setColor(value, index, color.x, color.y, color.z, 1);
            }
            selectedBrightness = -1;
            selectedAlpha = place.alpha;
            selected = index;
            changed();
        }
        dragging = true;
        moved = false;
        pressX = mouse.x;
        grabX = hit >= 0 ? bar.getPositionX() + GradientKeys.position(value, selectedAlpha, selected) * bar.getSizeWidth() - mouse.x : 0;
        gradientPreview.startDrag(null, null);
    }

    private void onDrag(UIEvent event) {
        if (!dragging || !isSelected()) return;
        float x = getLocalMouse(event.x, event.y).x;
        if (!moved && Math.abs(x - pressX) < 2) return;
        moved = true;
        event.stopPropagation();
        float at = at(x + grabX);
        if (event.isCtrlDown()) at = Math.round(at * 20) / 20f;
        setPosition(at);
    }

    private void slideAlpha(UIEvent event) {
        float at = (alphaSlider.getLocalMouse(event.x, event.y).x - alphaSlider.getPositionX()) / Math.max(1, alphaSlider.getSizeWidth());
        setAlpha(Math.clamp(at, 0, 1));
        event.stopPropagation();
    }

    private void onKeyDown(UIEvent event) {
        switch (event.keyCode) {
            case InputConstants.KEY_DELETE, InputConstants.KEY_BACKSPACE -> removeSelected();
            case InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT -> {
                if (!isSelected()) return;
                var mui = getModularUI();
                long now = Util.getMillis();
                if (mui != null && now - lastNudge > 600) mui.nextGesture();
                lastNudge = now;
                float step = event.isShiftDown() ? 0.1f : event.isCtrlDown() ? 0.001f : 0.01f;
                setPosition(GradientKeys.position(value, selectedAlpha, selected) + (event.keyCode == InputConstants.KEY_LEFT ? -step : step));
            }
            default -> {
                return;
            }
        }
        event.stopPropagation();
    }

    // ---- drawing -----------------------------------------------------------------------------

    private UIElement mark(boolean alpha, int index) {
        var mark = new UIElement();
        mark.layout(layout -> layout.positionType(TaffyPosition.ABSOLUTE).marginLeft(-MARK / 2).width(MARK).height(RAIL).top(0));
        mark.style(style -> style.backgroundTexture(GuiTexture.of((context, x, y, width, height) -> {
            if (index >= GradientKeys.count(value, alpha)) return;
            boolean chosen = selectedAlpha == alpha && selected == index;
            int inner;
            if (alpha) {
                int grey = Math.clamp(Math.round(value.getAP().get(index).y() * 255), 0, 255);
                inner = ColorUtils.color(255, grey, grey, grey);
            } else {
                inner = GradientKeys.color(value, index).baseARGB() | 0xff000000;
            }
            drawMark(context, x, y, alpha, chosen ? SELECTED : BODY, inner, mark.isHover());
        })));
        return mark;
    }

    private static void drawMark(GUIContext context, float x, float y, boolean down, int body, int inner, boolean lit) {
        float square = down ? y : y + 2;
        DrawerHelperClient.drawSolidRect(context, x - 0.5f, square - 0.5f, MARK + 1, MARK + 1, lit ? 0xffffffff : EDGE);
        for (int i = 0; i < 2; i++) {
            float row = down ? y + MARK + i : y + 1 - i, narrow = 1.5f + i;
            DrawerHelperClient.drawSolidRect(context, x + narrow - 0.5f, row, MARK - 2 * narrow + 1, 1, lit ? 0xffffffff : EDGE);
            DrawerHelperClient.drawSolidRect(context, x + narrow, row, MARK - 2 * narrow, 1, body);
        }
        DrawerHelperClient.drawSolidRect(context, x, square, MARK, MARK, body);
        DrawerHelperClient.drawSolidRect(context, x + 1, square + 1, MARK - 2, MARK - 2, EDGE);
        DrawerHelperClient.drawSolidRect(context, x + 1.5f, square + 1.5f, MARK - 3, MARK - 3, inner);
    }

    /** What a press would add. */
    private void drawGhost(GUIContext context, float x, float width) {
        float mouseX = context.localMouseX, mouseY = context.localMouseY;
        if (dragging || !gradientPreview.isSelfOrChildHover()) return;
        var place = place(mouseX, mouseY);
        if (hit(place, mouseX, mouseY) >= 0) return;
        String text;
        float at = bar.getPositionX() + place.at * bar.getSizeWidth();
        if (GradientKeys.count(value, place.alpha) >= maxKeys) {
            text = LocalizationUtils.format("ldlib.gui.gradient.full", maxKeys);
        } else {
            text = LocalizationUtils.format(place.alpha ? "ldlib.gui.gradient.add_alpha" : "ldlib.gui.gradient.add_color", CurveCanvas.number(place.at, 1));
            var rail = place.alpha ? alphaIndicatorContainer : rgbIndicatorContainer;
            var color = sample(place.at);
            float most = Math.max(1, Math.max(color.x, Math.max(color.y, color.z)));
            int inner = place.alpha ? ColorUtils.color(1, color.w, color.w, color.w) : ColorUtils.color(1, color.x / most, color.y / most, color.z / most);
            drawMark(context, at - MARK / 2, rail.getPositionY(), place.alpha, 0x80ffffff & BODY, inner, false);
            DrawerHelperClient.drawSolidRect(context, at - 0.25f, bar.getPositionY(), 0.5f, bar.getSizeHeight(), 0xc0ffffff);
        }
        float wide = LDFonts.font().width(text) * 0.8f;
        float left = Math.clamp(at + 4, x, Math.max(x, x + width - wide - 3)), top = bar.getPositionY() + bar.getSizeHeight() / 2 - 4;
        DrawerHelperClient.drawSolidRect(context, left - 1, top - 1, wide + 3, 9.5f, 0xc0000000);
        DrawerHelperClient.drawText(context, text, left + 0.5f, top + 0.5f, 0.8f, 0xffffffff);
    }

    private void drawAlphaSlider(GUIContext context, float x, float y, float width, float height) {
        if (!isSelected() || !selectedAlpha) return;
        DrawerHelperClient.drawSolidRect(context, x - 0.5f, y - 0.5f, width + 1, height + 1, EDGE);
        drawChecker(context, x, y, width, height);
        DrawerHelperClient.drawGradientRect(context, x, y, width, height, 0x00ffffff, 0xffffffff, true);
        float at = x + value.getAP().get(selected).y() * width;
        DrawerHelperClient.drawSolidRect(context, at - 1.5f, y - 1.5f, 3, height + 3, EDGE);
        DrawerHelperClient.drawSolidRect(context, at - 1, y - 1, 2, height + 2, SELECTED);
    }

    /** Draws the gradient where it is edited. */
    protected void drawBar(GUIContext context, float x, float y, float width, float height) {
        drawGradient(context, x, y, width, height, value);
    }

    /** Draws a gradient over a chequered ground that shows through where it is transparent. */
    public static void drawGradient(GUIContext context, float x, float y, float width, float height, GradientColor gradient) {
        drawChecker(context, x, y, width, height);
        int steps = Math.max(1, (int) Math.ceil(width));
        for (int i = 0; i < steps; i++) {
            float left = i, right = Math.min(width, i + 1);
            DrawerHelperClient.drawSolidRect(context, x + left, y, right - left, height, gradient.getColor((left + right) / 2 / width));
        }
    }

    public static void drawChecker(GUIContext context, float x, float y, float width, float height) {
        final float size = 4;
        DrawerHelperClient.drawSolidRect(context, x, y, width, height, 0xff8d8f94);
        for (int row = 0; row * size < height; row++) {
            for (int column = row % 2; column * size < width; column += 2) {
                DrawerHelperClient.drawSolidRect(context, x + column * size, y + row * size, Math.min(size, width - column * size), Math.min(size, height - row * size), 0xff5c5e63);
            }
        }
    }
}
