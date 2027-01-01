package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.google.common.base.Predicates;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.client.font.LDFonts;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigNumber;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSelector;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSetter;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.configurator.ui.Configurator;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.configurator.ui.NumberConfigurator;
import com.lowdragmc.lowdraglib2.configurator.ui.StringConfigurator;
import com.lowdragmc.lowdraglib2.editor.ClipboardManager;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.Style;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.DelegatingUIElementRenderer;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.TextCompositionOverlay;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.style.Property;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelperClient;
import com.lowdragmc.lowdraglib2.integration.kjs.KJSBindings;
import com.lowdragmc.lowdraglib2.math.Range;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegister;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.utils.TextUtilities;
import it.unimi.dsi.fastutil.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.Mth;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.SkipPersistedValue;
import com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState;
import com.lowdragmc.lowdraglib2.utils.HistoryStack;
import com.lowdragmc.lowdraglib2.utils.XmlUtils;
import com.mojang.brigadier.StringReader;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.util.Util;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringUtil;
import com.mojang.blaze3d.platform.InputConstants;
import org.w3c.dom.Element;

import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.text.NumberFormat;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@ParametersAreNonnullByDefault
@Accessors(chain = true)
@KJSBindings
@LDLRegister(name = "text-field", group = "basic", registry = "ldlib2:ui_element")
public class TextField extends BindableUIElement<String> {
    private static final class NumberDrag {
        private final String before;
        private final double start;
        /** Whether the press gave the field the focus: a click then selects the whole number. */
        private final boolean first;
        private double from, value, step = Double.NaN;
        private float fromX;
        private boolean moved;

        private NumberDrag(String before, double start, float x, boolean first) {
            this.before = before;
            this.start = from = value = start;
            this.fromX = x;
            this.first = first;
        }
    }
    private record CursorStart(int value){}
    @Configurable(name = "TextFieldStyle")
    public class TextFieldStyle extends Style {
        private static final Property<?>[] PROPERTIES = new Property[] {
                PropertyRegistry.FOCUS_OVERLAY,
                PropertyRegistry.FONT,
                PropertyRegistry.FONT_SIZE,
                PropertyRegistry.TEXT_COLOR,
                PropertyRegistry.ERROR_COLOR,
                PropertyRegistry.CURSOR_COLOR,
                PropertyRegistry.TEXT_SHADOW,
                PropertyRegistry.PLACEHOLDER,
        };

        public TextFieldStyle() {
            super(TextField.this);
            setDefault(PropertyRegistry.FOCUS_OVERLAY, Sprites.RECT_RD_T_SOLID);
        }

        public static void init() {
            PropertyRegistry.FONT_SIZE.addListener(TextFieldStyle::onPropertyChanged);
            PropertyRegistry.FONT.addListener(TextFieldStyle::onPropertyChanged);
            PropertyRegistry.PLACEHOLDER.addListener(TextFieldStyle::onPropertyChanged);
        }

        private static <T> void onPropertyChanged(UIElement element, Property<T> property, @Nullable T oldValue, @Nullable T newValue) {
            if (element instanceof TextField textField) {
                textField.onTextFieldStyleChanged();
            }
        }

        @Override
        protected Property<?>[] getProperties() {
            return PROPERTIES;
        }

        public Identifier font() {
            return getValueSave(PropertyRegistry.FONT);
        }

        public TextFieldStyle font(Identifier font) {
            set(PropertyRegistry.FONT, font);
            return this;
        }

        public float fontSize() {
            return getValueSave(PropertyRegistry.FONT_SIZE);
        }

        public TextFieldStyle fontSize(float fontSize) {
            set(PropertyRegistry.FONT_SIZE, fontSize);
            return this;
        }

        public int textColor() {
            return getValueSave(PropertyRegistry.TEXT_COLOR);
        }

        public TextFieldStyle textColor(int textColor) {
            set(PropertyRegistry.TEXT_COLOR, textColor);
            return this;
        }

        public int errorColor() {
            return getValueSave(PropertyRegistry.ERROR_COLOR);
        }

        public TextFieldStyle errorColor(int errorColor) {
            set(PropertyRegistry.ERROR_COLOR, errorColor);
            return this;
        }

        public int cursorColor() {
            return getValueSave(PropertyRegistry.CURSOR_COLOR);
        }

        public TextFieldStyle cursorColor(int cursorColor) {
            set(PropertyRegistry.CURSOR_COLOR, cursorColor);
            return this;
        }

        public boolean textShadow() {
            return getValueSave(PropertyRegistry.TEXT_SHADOW);
        }

        public TextFieldStyle textShadow(boolean textShadow) {
            set(PropertyRegistry.TEXT_SHADOW, textShadow);
            return this;
        }

        public Component placeholder() {
            return getValueSave(PropertyRegistry.PLACEHOLDER);
        }

        public TextFieldStyle placeholder(Component placeholder) {
            set(PropertyRegistry.PLACEHOLDER, placeholder);
            return this;
        }

        public IGuiTexture focusOverlay() {
            return getValueSave(PropertyRegistry.FOCUS_OVERLAY);
        }

        public TextFieldStyle focusOverlay(IGuiTexture focusOverlay) {
            set(PropertyRegistry.FOCUS_OVERLAY, focusOverlay);
            return this;
        }
    }
    public enum Mode {
        INTERNAL,
        STRING,
        COMPOUND_TAG,
        RESOURCE_LOCATION,
        NUMBER_LONG,
        NUMBER_INT,
        NUMBER_FLOAT,
        NUMBER_DOUBLE,
        NUMBER_SHORT,
        NUMBER_BYTE
        ;

        public boolean isNumber() {
            return this == Mode.NUMBER_LONG || this == Mode.NUMBER_INT || this == Mode.NUMBER_FLOAT || this == Mode.NUMBER_DOUBLE || this == Mode.NUMBER_SHORT || this == Mode.NUMBER_BYTE;
        }

        @Nullable
        public ConfigNumber.Type getNumberType() {
            return switch (this) {
                case NUMBER_LONG -> ConfigNumber.Type.LONG;
                case NUMBER_INT -> ConfigNumber.Type.INTEGER;
                case NUMBER_FLOAT -> ConfigNumber.Type.FLOAT;
                case NUMBER_DOUBLE -> ConfigNumber.Type.DOUBLE;
                case NUMBER_SHORT -> ConfigNumber.Type.SHORT;
                case NUMBER_BYTE -> ConfigNumber.Type.BYTE;
                default -> null;
            };
        }
    }

    @Setter
    private Predicate<String> textValidator = Predicates.alwaysTrue();
    @Setter
    private Predicate<Character> charValidator = Predicates.alwaysTrue();
    /**
     * The input method's in-progress composition — the client's {@code PreeditEvent} — or {@code null}
     * when nothing is being composed. Typed as {@code Object} so this element stays loadable on a
     * dedicated server; only the client renderer looks inside it.
     */
    @Getter
    @Nullable
    private Object composition;
    @Getter
    private String text = "";
    @Getter
    private final TextFieldStyle textFieldStyle = new TextFieldStyle();
    @Getter
    private float wheelDur;
    private NumberFormat numberInstance;

    // editor support
    @Configurable(name = "EditorMode")
    @ConfigSelector(subConfiguratorBuilder = "editorModeSubConfigurator")
    private Mode editorMode = Mode.INTERNAL;
    @Persisted
    private String editorRegexValidator = "";
    @Persisted
    private Range editorRange = Range.of(0, 100);

    // runtime
    @Getter
    private final HistoryStack<String> historyStack = new HistoryStack<>(100);
    @Getter
    private Mode mode = Mode.STRING;
    @Getter
    private boolean isError = false;
    @Getter
    @Configurable(name = "value")
    private String rawText = "";
    @Getter @Setter
    @Nullable
    private Function<String, Component> formatter = null;
    @Getter
    private int cursorPos;
    @Getter
    private int selectionStart;
    @Getter
    private int selectionEnd;
    @Getter
    private float displayOffset;
    /**
     * Focus arrives before the press that caused it, so scrolling to the cursor right away would move the
     * text under the pointer the press is about to be mapped against. Done on the next draw instead, unless
     * placing the cursor did it first.
     */
    private boolean revealCursorPending;
    private double minNumber = Double.NEGATIVE_INFINITY, maxNumber = Double.POSITIVE_INFINITY;
    private boolean edited;
    /** What the number was before it was typed over. */
    private String confirmed = "";
    private long focusGesture = -1;
    /**
     * The formatted text to be displayed in the line and its width.
     */
    @Nullable
    private Pair<FormattedCharSequence, Float> formattedLineCache = null;

    public TextField() {
        getLayout().height(14);
        getLayout().paddingAll(2);
        getStyle().backgroundTexture(Sprites.RECT_RD_SOLID);
        setOverflowVisible(false);
        setFocusable(true);
        addEventListener(UIEvents.CHAR_TYPED, this::onCharTyped);
        addEventListener(UIEvents.PREEDIT, this::onPreedit);
        addEventListener(UIEvents.KEY_DOWN, this::onKeyDown);
        addEventListener(UIEvents.MOUSE_DOWN, this::onMouseDown);
        addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onDragSource);
        addEventListener(UIEvents.DRAG_END, this::onDragEnd);
        addEventListener(UIEvents.MOUSE_WHEEL, this::onMouseWheel);
        addEventListener(UIEvents.FOCUS, e -> {
            revealCursorPending = true;
            edited = false;
            confirmed = text;
            var mui = getModularUI();
            focusGesture = mui == null ? -1 : mui.getGesture();
        });
        addEventListener(UIEvents.BLUR, this::onBlur);
        addEventListener(UIEvents.VALIDATE_COMMAND, this::onValidateCommand);
        addEventListener(UIEvents.EXECUTE_COMMAND, this::onExecuteCommand);
        internalSetup();
    }

    public TextField textFieldStyle(Consumer<TextFieldStyle> style) {
        style.accept(textFieldStyle);
        return this;
    }

    protected void onTextFieldStyleChanged() {
        formattedLineCache = null;
        updateDisplayOffset();
    }

    @Override
    protected void onLayoutChanged() {
        super.onLayoutChanged();
        updateDisplayOffset();
    }

    /// events
    protected void onDragSource(UIEvent event) {
        if (isNumberField()) {
            // a drag sets the number: not on a field that is not active, as typing and the wheel are not (isEditable)
            if (event.dragHandler.draggingObject instanceof NumberDrag drag && isActiveInHierarchy()) {
                dragNumber(drag, event);
            }
        } else if (event.dragHandler.draggingObject instanceof CursorStart(int cursorStart)) {
            var cursor = getCursorUnderMouseX(getLocalMouse(event.x, event.y).x);
            if (cursor != -1) {
                setCursor(cursor);
                setSelection(cursorStart, cursorPos);
            }
        }
    }

    protected void onDragEnd(UIEvent event) {
        if (event.dragHandler == null || !(event.dragHandler.draggingObject instanceof NumberDrag drag)) return;
        if (drag.moved) {
            edited = false;
            confirmed = text;
        } else if (drag.first && isEditable()) {
            selectAll();
        }
    }

    private boolean handleNumber(double value, boolean append) {
        if (!isNumberField()) return false;
        String number;
        try {
            if (mode == Mode.NUMBER_LONG) {
                number = numberInstance.format(Math.clamp(append ? Long.parseLong(getRawText()) + (long) wheelStep(value) : (long) value,
                        (long) minNumber, (long) maxNumber));
            } else {
                number = formatNumber(Math.clamp(append ? parseNumber(getRawText()) + wheelStep(value) : value, minNumber, maxNumber));
            }
        } catch (NumberFormatException ignored) {
            return false;
        }
        historyStack.record(getRawText());
        setRawText(number);
        return true;
    }

    /** Ten times as fast with Shift, ten times finer with Ctrl. */
    private double coarseness() {
        return isShiftDown() ? 10 : KeyState.isCtrlDown() ? 0.1 : 1;
    }

    /** Whole numbers are turned by one at least. */
    private double wheelStep(double value) {
        var step = value * coarseness();
        return mode == Mode.NUMBER_FLOAT || mode == Mode.NUMBER_DOUBLE || Math.abs(step) >= 1 ? step : Math.signum(value);
    }

    /** A whole number may be written in the digits of any language. */
    private double parseNumber(String text) {
        if (mode != Mode.NUMBER_FLOAT && mode != Mode.NUMBER_DOUBLE) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) { }
        }
        return LocalizedNumberText.parseDouble(text);
    }

    private String formatNumber(double value) {
        return switch (mode) {
            case NUMBER_FLOAT -> numberInstance.format((float) value);
            case NUMBER_DOUBLE -> numberInstance.format(value);
            default -> numberInstance.format(Math.round(value));
        };
    }

    private void dragNumber(NumberDrag drag, UIEvent event) {
        var x = getLocalMouse(event.x, event.y).x;
        if (!drag.moved) {
            if (Mth.abs(x - drag.fromX) < 4) return;
            drag.moved = true;
        }
        var step = wheelDur * coarseness();
        if (step != drag.step) {
            if (!Double.isNaN(drag.step)) {
                drag.from = drag.value;
                drag.fromX = x;
            }
            drag.step = step;
        }
        drag.value = drag.from + (int) ((x - drag.fromX) / 4) * step;
        if (drag.value < minNumber || drag.value > maxNumber) {
            drag.value = Math.clamp(drag.value, minNumber, maxNumber);
            drag.from = drag.value;
            drag.fromX = x;
        }
        if (drag.value == drag.start) {
            setRawText(drag.before);
        } else {
            handleNumber(drag.value, false);
        }
    }

    /**
     * Whether something was typed that Enter or leaving the field has not confirmed yet. It has been handed on already,
     * but Esc takes it back, unless the screen closes with that key.
     */
    public boolean isEdited() {
        return edited && isFocused();
    }

    public void selectAll() {
        setCursor(rawText.length());
        setSelection(0, rawText.length());
    }

    /** Takes the number that was typed; one that is out of the range becomes the nearest that is not. */
    protected void confirmNumber() {
        edited = false;
        if (isNumberField()) {
            var value = Double.NaN;
            if (isError) {
                try {
                    value = parseNumber(rawText);
                } catch (NumberFormatException ignored) { }
            }
            if (value < minNumber || value > maxNumber) {
                setText(LocalizedNumberText.plain(mode, Math.clamp(value, minNumber, maxNumber)));
            } else if (isError || !rawText.isEmpty()) {
                setText(text, false);
            }
        }
        confirmed = text;
    }

    protected void takeBackNumber() {
        edited = false;
        setText(confirmed);
        selectAll();
    }

    protected void onMouseWheel(UIEvent event) {
        if (isEditable()) {
            if (handleNumber((event.deltaY > 0 ? 1 : -1) * wheelDur, true)) {
                edited = false;
                confirmed = text;
                event.stopPropagation();
            }
        }
    }

    protected void onBlur(UIEvent event) {
        composition = null;
        if (edited || isError) confirmNumber();
        // remove highlight if lose focus
        if (selectionStart != selectionEnd) {
            setSelection(cursorPos, cursorPos);
        }
        updateDisplayOffset();
    }

    protected void onValidateCommand(UIEvent event) {
        if (isEditable() && isTextCommand(event.command)) {
            event.stopPropagation();
        }
    }

    private static boolean isTextCommand(String command) {
        return switch (command) {
            case CommandEvents.COPY, CommandEvents.CUT, CommandEvents.PASTE,
                 CommandEvents.SELECT_ALL, CommandEvents.UNDO, CommandEvents.REDO -> true;
            default -> false;
        };
    }

    protected void onExecuteCommand(UIEvent event) {
        if (CommandEvents.COPY.equals(event.command)) {
            TextFieldClientSupport.copyHighlightedText(this);
            event.stopPropagation();
            return;
        }
        if (!isEditable() || !isTextCommand(event.command)) return;
        event.stopPropagation();
        if (CommandEvents.SELECT_ALL.equals(event.command)) {
            setCursor(rawText.length());
            setSelection(0, rawText.length());
        } else if (CommandEvents.PASTE.equals(event.command)) {
            insertText(TextFieldClientSupport.getClipboardText());
        } else if (CommandEvents.CUT.equals(event.command)) {
            TextFieldClientSupport.copyHighlightedText(this);
            insertText("");
        }
        if (isEditable()) {
            var current = getRawText();
            if (!Objects.deepEquals(historyStack.getCurrent(), current)) {
                historyStack.record(current);
            }
            if (CommandEvents.UNDO.equals(event.command)) {
                if (historyStack.undo()) {
                    setRawText(historyStack.getCurrent());
                }
            } else if (CommandEvents.REDO.equals(event.command)) {
                if (historyStack.redo()) {
                    setRawText(historyStack.getCurrent());
                }
            }
        }
    }

    protected boolean isNumberField() {
        return mode == Mode.NUMBER_INT || mode == Mode.NUMBER_LONG || mode == Mode.NUMBER_FLOAT || mode == Mode.NUMBER_DOUBLE || mode == Mode.NUMBER_SHORT || mode == Mode.NUMBER_BYTE;
    }

    protected void onMouseDown(UIEvent event) {
        if (event.button == 0) {
            var cursor = getCursorUnderMouseX(getLocalMouse(event.x, event.y).x);
            if (cursor != -1) {
                setCursor(cursor);
                if (isShiftDown()) {
                    setSelection(selectionStart, cursorPos);
                } else {
                    setSelection(cursorPos, cursorPos);
                }
                if (isNumberField()) {
                    var startValue = 0d;
                    try {
                        startValue = LocalizedNumberText.parseDouble(getRawText());
                    } catch (NumberFormatException ignored) {}
                    var mui = getModularUI();
                    startDrag(new NumberDrag(getRawText(), startValue, getLocalMouse(event.x, event.y).x,
                            mui != null && mui.getGesture() == focusGesture + 1), null);
                } else {
                    startDrag(new CursorStart(selectionStart), null);
                }
            }
        }
    }

    /**
     * The keys a focused field <b>owns</b>: the ones it acts on below, and the ones that are about to
     * type a character into it.
     *
     * <p>⚠️ Without this an ancestor's shortcut fires while the author is typing — the space bar both
     * types a space and starts a timeline playing, Delete both deletes a character and deletes the
     * selection behind the field, and the arrow keys both move the cursor and step a playhead. Every
     * consumer would otherwise have to walk the focus chain looking for a text field, which is a
     * guard each of them can forget.
     *
     * <p>What is deliberately <b>not</b> owned, so a container still hears it: chords (Ctrl/Alt —
     * they are commands and arrive as {@code EXECUTE_COMMAND} anyway), Escape and Tab (dismiss and
     * traverse), Enter (a field commits on it, and a dialog may take it as OK), and anything else
     * this switch does not handle, F5 and friends included. A number field does stop the Escape that
     * takes back what was typed, see {@link #isEdited()}.
     */
    @Override
    public boolean isTextInput() {
        return isEditable();
    }

    @Override
    public boolean ownsKey(UIEvent event) {
        if (!isEditable() || event.isCtrlDown() || event.isAltDown()) {
            return false;
        }
        return switch (event.keyCode) {
            case InputConstants.KEY_BACKSPACE, InputConstants.KEY_DELETE, InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT,
                 InputConstants.KEY_HOME, InputConstants.KEY_END -> true;
            default -> KeyState.isTextKey(event.keyCode);
        };
    }

    protected void onKeyDown(UIEvent event) {
        if (ownsKey(event)) {
            event.stopPropagation();
        }
        switch (event.keyCode) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                if (isNumberField() && isEditable()) {
                    confirmNumber();
                    selectAll();
                    var mui = getModularUI();
                    if (mui != null) mui.nextGesture();
                }
            }
            case InputConstants.KEY_ESCAPE -> {
                var mui = getModularUI();
                if (mui != null && mui.getDragHandler().draggingObject instanceof NumberDrag drag && drag.moved) {
                    setRawText(drag.before);
                    mui.getDragHandler().stopDrag();
                    event.stopPropagation();
                } else if (isEdited()) {
                    takeBackNumber();
                    event.stopPropagation();
                }
            }
            case InputConstants.KEY_BACKSPACE -> {
                if (isEditable()) {
                    deleteText(-1);
                }
            }
            case InputConstants.KEY_DELETE -> {
                if (isEditable()) {
                    deleteText(1);
                }
            }
            case InputConstants.KEY_LEFT -> {
                if (event.isCtrlDown()) {
                    setCursor(getWordPosition(-1));
                } else {
                    setCursor(getCursorPos(-1));
                }
                if (isShiftDown()) {
                    setSelection(selectionStart, cursorPos);
                } else {
                    setSelection(cursorPos, cursorPos);
                }
            }
            case InputConstants.KEY_RIGHT -> {
                if (event.isCtrlDown()) {
                    setCursor(getWordPosition(1));
                } else {
                    setCursor(getCursorPos(1));
                }
                if (isShiftDown()) {
                    setSelection(selectionStart, cursorPos);
                } else {
                    setSelection(cursorPos, cursorPos);
                }
            }
            case InputConstants.KEY_HOME -> {
                setCursor(0);
                if (isShiftDown()) {
                    setSelection(selectionStart, cursorPos);
                } else {
                    setSelection(cursorPos, cursorPos);
                }
            }
            case InputConstants.KEY_END -> {
                setCursor(rawText.length());
                if (isShiftDown()) {
                    setSelection(selectionStart, cursorPos);
                } else {
                    setSelection(cursorPos, cursorPos);
                }
            }
        }
    }

    /// logic
    public TextField setText(String text, boolean notify) {
        return setValue(text, notify);
    }

    @ConfigSetter(field = "rawText")
    public TextField setText(String text) {
        return setText(text, true);
    }

    @Override
    public String getValue() {
        return text;
    }

    @Override
    public TextField setValue(@Nullable String value, boolean notify) {
        if (value == null) value = "";
        var textValue = value;
        this.rawText = value;
        this.isError = false;
        if (isNumberField() && numberInstance != null && !value.isEmpty()) {
            try {
                switch (mode) {
                    case NUMBER_INT -> this.rawText = numberInstance.format(Integer.parseInt(value));
                    case NUMBER_FLOAT -> {
                        var parsed = LocalizedNumberText.parseFloat(value);
                        this.rawText = numberInstance.format(parsed);
                        textValue = LocalizedNumberText.normalizeFloat(value);
                    }
                    case NUMBER_DOUBLE -> {
                        var parsed = LocalizedNumberText.parseDouble(value);
                        this.rawText = numberInstance.format(parsed);
                        textValue = LocalizedNumberText.normalizeDouble(value);
                    }
                    case NUMBER_BYTE ->  this.rawText = numberInstance.format(Byte.parseByte(value));
                    case NUMBER_SHORT ->  this.rawText = numberInstance.format(Short.parseShort(value));
                    case NUMBER_LONG ->  this.rawText = numberInstance.format(Long.parseLong(value));
                }
            } catch (Exception e) {
                this.rawText = "";
            }
        }
        if (!this.text.equals(textValue)) {
            this.text = textValue;
            if (!edited) this.confirmed = textValue;
            if (notify) {
                notifyListeners();
            }
        }
        this.cursorPos = rawText.length();
        this.selectionStart = cursorPos;
        this.selectionEnd = cursorPos;
        this.formattedLineCache = null;
        updateDisplayOffset();
        return this;
    }

    public TextField setTextRegexValidator(String regex) {
        try {
            var pattern = Pattern.compile(regex);
            return setTextValidator(s -> pattern.matcher(s).matches());
        } catch (Exception e) {
            LDLib2.LOGGER.error("Failed to compile regex{} for text-field: ", regex);
            return setTextValidator(Predicates.alwaysFalse());
        }
    }

    public TextField setTextResponder(Consumer<String> textResponder) {
        registerValueListener(textResponder);
        return this;
    }

    protected TextField setRawText(String text) {
        this.rawText = text;
        this.cursorPos = text.length();
        this.selectionStart = cursorPos;
        this.selectionEnd = cursorPos;
        this.formattedLineCache = null;
        onRawTextUpdate();
        return this;
    }

    public TextField setAnyString() {
        mode = Mode.STRING;
        setCharValidator(Predicates.alwaysTrue());
        setTextValidator(Predicates.alwaysTrue());
        style(style -> style.tooltips(new String[0]));
        return this;
    }

    public TextField setCompoundTagOnly() {
        mode = Mode.COMPOUND_TAG;
        setTextValidator(s -> {
            try {
                TagParser.parseCompoundAsArgument(new StringReader(s));
                return true;
            } catch (Exception ignored) { }
            return false;
        });
        style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.compound_tag")));
        return this;
    }

    public TextField setResourceLocationOnly() {
        mode = Mode.RESOURCE_LOCATION;
        setCharValidator(chr -> chr == ':' || Identifier.isValidNamespace(Character.toString(chr)) || Identifier.isAllowedInIdentifier(chr));
        setTextValidator(LDLib2::isValidResourceLocation);
        style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.resourcelocation")));
        return this;
    }

    public TextField setNumbersOnlyLong(long minValue, long maxValue) {
        mode = Mode.NUMBER_LONG;
        minNumber = minValue;
        maxNumber = maxValue;
        setTextValidator(s -> {
            try {
                long value = Long.parseLong(s);
                if (minValue <= value && value <= maxValue) return true;
            } catch (NumberFormatException ignored) { }
            return false;
        });
        setCharValidator(chr -> Character.isDigit(chr) || chr == '-' || chr == '+');
        if (minValue == Long.MIN_VALUE && maxValue == Long.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.3")));
        } else if (minValue == Long.MIN_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.2", maxValue)));
        } else if (maxValue == Long.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.1", minValue)));
        } else {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.0", minValue, maxValue)));
        }
        return setWheelDur(1);
    }

    public TextField setNumbersOnlyInt(int minValue, int maxValue) {
        mode = Mode.NUMBER_INT;
        minNumber = minValue;
        maxNumber = maxValue;
        setTextValidator(s -> {
            try {
                int value = Integer.parseInt(s);
                if (minValue <= value && value <= maxValue) return true;
            } catch (NumberFormatException ignored) { }
            return false;
        });
        setCharValidator(chr -> Character.isDigit(chr) || chr == '-' || chr == '+');
        if (minValue == Integer.MIN_VALUE && maxValue == Integer.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.3")));
        } else if (minValue == Integer.MIN_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.2", maxValue)));
        } else if (maxValue == Integer.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.1", minValue)));
        } else {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.0", minValue, maxValue)));
        }
        return setWheelDur(1);
    }

    public TextField setNumbersOnlyByte(byte minValue, byte maxValue) {
        mode = Mode.NUMBER_BYTE;
        minNumber = minValue;
        maxNumber = maxValue;
        setTextValidator(s -> {
            try {
                int value = Byte.parseByte(s);
                if (minValue <= value && value <= maxValue) return true;
            } catch (NumberFormatException ignored) { }
            return false;
        });
        setCharValidator(chr -> Character.isDigit(chr) || chr == '-' || chr == '+');
        if (minValue == Byte.MIN_VALUE && maxValue == Byte.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.3")));
        } else if (minValue == Byte.MIN_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.2", maxValue)));
        } else if (maxValue == Byte.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.1", minValue)));
        } else {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.0", minValue, maxValue)));
        }
        return setWheelDur(1);
    }

    public TextField setNumbersOnlyShort(short minValue, short maxValue) {
        mode = Mode.NUMBER_SHORT;
        minNumber = minValue;
        maxNumber = maxValue;
        setTextValidator(s -> {
            try {
                int value = Short.parseShort(s);
                if (minValue <= value && value <= maxValue) return true;
            } catch (NumberFormatException ignored) { }
            return false;
        });
        setCharValidator(chr -> Character.isDigit(chr) || chr == '-' || chr == '+');
        if (minValue == Short.MIN_VALUE && maxValue == Short.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.3")));
        } else if (minValue == Short.MIN_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.2", maxValue)));
        } else if (maxValue == Short.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.1", minValue)));
        } else {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.0", minValue, maxValue)));
        }
        return setWheelDur(1);
    }

    public TextField setNumbersOnlyFloat(float minValue, float maxValue) {
        mode = Mode.NUMBER_FLOAT;
        minNumber = minValue;
        maxNumber = maxValue;
        setTextValidator(s -> {
            try {
                float value = LocalizedNumberText.parseFloat(s);
                if (minValue <= value && value <= maxValue) return true;
            } catch (NumberFormatException ignored) { }
            return false;
        });
        setCharValidator(LocalizedNumberText::isFloatingPointCharacter);
        if (minValue == -Float.MAX_VALUE && maxValue == Float.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.3")));
        } else if (minValue == -Float.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.2", maxValue)));
        } else if (maxValue == Float.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.1", minValue)));
        } else {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.0", minValue, maxValue)));
        }
        return setWheelDur(0.1f);
    }

    public TextField setNumbersOnlyDouble(double minValue, double maxValue) {
        mode = Mode.NUMBER_DOUBLE;
        minNumber = minValue;
        maxNumber = maxValue;
        setTextValidator(s -> {
            try {
                var value = LocalizedNumberText.parseDouble(s);
                if (minValue <= value && value <= maxValue) return true;
            } catch (NumberFormatException ignored) { }
            return false;
        });
        setCharValidator(LocalizedNumberText::isFloatingPointCharacter);
        if (minValue == -Double.MAX_VALUE && maxValue == Double.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.3")));
        } else if (minValue == -Double.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.2", maxValue)));
        } else if (maxValue == Double.MAX_VALUE) {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.1", minValue)));
        } else {
            style(style -> style.tooltips(Component.translatable("ldlib.gui.text_field.number.0", minValue, maxValue)));
        }
        return setWheelDur(0.1f);
    }

    public TextField setWheelDur(float wheelDur) {
        return setWheelDur(4, wheelDur);
    }

    public TextField setWheelDur(int digits, float wheelDur) {
        this.wheelDur = wheelDur;
        this.numberInstance = NumberFormat.getNumberInstance();
        numberInstance.setGroupingUsed(false);
        numberInstance.setMaximumFractionDigits(digits);
        return this;
    }

    public String getHighlighted() {
        if (selectionStart != selectionEnd) {
            return rawText.substring(Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd));
        }
        return "";
    }

    /**
     * An input method is composing text for this element. Not inserted — it is only drawn beside the
     * caret until the composition is committed, which arrives as ordinary typed characters.
     */
    protected void onPreedit(UIEvent event) {
        if (!isEditable()) return;
        composition = event.customData;
        event.hasHandler = true;
    }

    protected void onCharTyped(UIEvent event) {
        if (!isEditable()) return;
        if (StringUtil.isAllowedChatCharacter(event.codePoint) && isAllowedByValidator(event.codePoint)) {
            this.insertText(Character.toString(event.codePoint));
        }
    }

    public boolean isEditable() {
        return isActiveInHierarchy() && isVisible() && isFocused() && isDisplayed();
    }

    /**
     * Runs the char validator over a code point. One outside the basic multilingual plane is two
     * {@code char}s, and has to pass as both.
     */
    private boolean isAllowedByValidator(int codePoint) {
        for (char unit : Character.toChars(codePoint)) {
            if (!charValidator.test(unit)) return false;
        }
        return true;
    }

    private void deleteText(int count) {
        if (count == 0) {
            return;
        }
        historyStack.record(getRawText());
        if (isCtrlOrCmdDown()) {
            this.deleteWords(count);
        } else {
            this.deleteChars(count);
        }
    }

    public void setCursor(int pos) {
        this.cursorPos = Math.clamp(pos, 0, this.rawText.length());
        updateDisplayOffset();
    }

    public void setSelection(int start, int end) {
        this.selectionStart = Math.clamp(start, 0, this.rawText.length());
        this.selectionEnd = Math.clamp(end, 0, this.rawText.length());
    }


    /**
     * Deletes the given number of words from the current cursor's position, unless there is currently a selection, in which case the selection is deleted instead.
     */
    public void deleteWords(int num) {
        if (!this.rawText.isEmpty()) {
            if (this.selectionStart != this.selectionEnd) {
                this.insertText("");
            } else {
                this.deleteCharsToPos(this.getWordPosition(num));
            }
        }
    }

    /**
     * Gets the starting index of the word at the specified number of words away from the cursor position.
     */
    public int getWordPosition(int numWords) {
        return this.getWordPosition(numWords, getCursorPos());
    }

    /**
     * Gets the starting index of the word at a distance of the specified number of words away from the given position.
     */
    private int getWordPosition(int numWords, int pos) {
        return this.getWordPosition(numWords, pos, true);
    }

    /**
     * Like getNthWordFromPos (which wraps this), but adds option for skipping consecutive spaces
     */
    private int getWordPosition(int numWords, int pos, boolean skipConsecutiveSpaces) {
        int i = pos;
        boolean flag = numWords < 0;
        int j = Math.abs(numWords);

        for (int k = 0; k < j; k++) {
            if (!flag) {
                int l = this.rawText.length();
                i = this.rawText.indexOf(32, i);
                if (i == -1) {
                    i = l;
                } else {
                    while (skipConsecutiveSpaces && i < l && this.rawText.charAt(i) == ' ') {
                        i++;
                    }
                }
            } else {
                while (skipConsecutiveSpaces && i > 0 && this.rawText.charAt(i - 1) == ' ') {
                    i--;
                }

                while (i > 0 && this.rawText.charAt(i - 1) != ' ') {
                    i--;
                }
            }
        }

        return i;
    }

    private int getCursorPos(int delta) {
        return Util.offsetByCodepoints(this.rawText, this.cursorPos, delta);
    }

    /**
     * Deletes the given number of characters from the current cursor's position, unless there is currently a selection, in which case the selection is deleted instead.
     */
    public void deleteChars(int num) {
        this.deleteCharsToPos(this.getCursorPos(num));
    }

    private void updateDisplayOffset() {
        if (!LDLib2.isRemote()) return;
        revealCursorPending = false;
        // With no cursor to follow, the start is what matters: a number's leading digits, a name's first words.
        if (!isFocused()) {
            displayOffset = 0;
            return;
        }
        displayOffset = TextFieldClientSupport.computeDisplayOffset(this);
    }

    public void deleteCharsToPos(int pos) {
        if (!this.rawText.isEmpty()) {
            if (this.selectionStart != this.selectionEnd) {
                this.insertText("");
            } else {
                int i = Math.min(pos, this.cursorPos);
                int j = Math.max(pos, this.cursorPos);
                if (i != j) {
                    rawText = new StringBuilder(this.rawText).delete(i, j).toString();
                    cursorPos = i;
                    formattedLineCache = null;
                    onRawTextUpdate();
                }
            }
        }
    }

    /**
     * Adds the given text after the cursor, or replaces the currently selected text if there is a selection.
     */
    public void insertText(String textToWrite) {
        historyStack.record(getRawText());
        if (selectionStart != selectionEnd) {
            var min = Math.min(selectionStart, selectionEnd);
            var max = Math.max(selectionStart, selectionEnd);
            rawText = rawText.substring(0, min) + rawText.substring(max);
            cursorPos = min;
        }
        rawText = rawText.substring(0, cursorPos) + textToWrite + rawText.substring(cursorPos);
        cursorPos += textToWrite.length();
        selectionStart = cursorPos;
        selectionEnd = cursorPos;
        formattedLineCache = null;
        onRawTextUpdate();
    }

    /**
     * It should be called when the raw text is changed. we will check text validator and notify the change.
     */
    protected void onRawTextUpdate() {
        if (isNumberField() && isFocused()) edited = true;
        updateDisplayOffset();
        if (textValidator.test(rawText)) {
            isError = false;
            var textValue = normalizeRawTextValue();
            if (!text.equals(textValue)) {
                text = textValue;
                notifyListeners();
            }
        } else {
            isError = true;
        }
    }

    private String normalizeRawTextValue() {
        try {
            return switch (mode) {
                case NUMBER_FLOAT -> LocalizedNumberText.normalizeFloat(rawText);
                case NUMBER_DOUBLE -> LocalizedNumberText.normalizeDouble(rawText);
                default -> rawText;
            };
        } catch (NumberFormatException ignored) {
            return rawText;
        }
    }

    /**
     * Gets the cursor position under the mouse.
     * @return The cursor position, -1 if not found.
     */
    public int getCursorUnderMouseX(double mouseX) {
        if (!LDLib2.isClient()) {
            return Math.clamp(cursorPos, 0, rawText.length());
        }
        return TextFieldClientSupport.getCursorUnderMouseX(this, mouseX);
    }

    public Pair<FormattedCharSequence, Float> getFormattedLine() {
        if (formattedLineCache == null) {
            if (!LDLib2.isClient()) {
                formattedLineCache = Pair.of(FormattedCharSequence.forward(rawText, net.minecraft.network.chat.Style.EMPTY), 0f);
            } else {
                formattedLineCache = TextFieldClientSupport.computeFormattedLine(this);
            }
        }
        return formattedLineCache;
    }

    Component getDisplayText() {
        return rawText.isEmpty() ? textFieldStyle.placeholder() : (formatter == null ? Component.literal(rawText) : formatter.apply(rawText));
    }

    /**
     * The rendered content of the current text (formatter applied + font). Measuring the width of a
     * {@link TextUtilities#truncateStyled styled} prefix of this keeps caret/selection positions aligned with
     * what is actually drawn, including style-dependent advances such as bold.
     */
    public Component getStyledLine() {
        var formattedText = formatter == null ? Component.literal(rawText) : formatter.apply(rawText);
        return TextUtilities.withFont(formattedText, getTextFieldStyle().font());
    }

    String getClipboardSelectionText() {
        return getHighlighted();
    }

    /// Editor + Xml
    @Override
    public void beforeDeserialize() {
        super.beforeDeserialize();
        this.editorMode = Mode.INTERNAL;
        this.editorRegexValidator = "";
    }

    @SkipPersistedValue(field = "editorMode")
    private boolean skipEditorMode(Mode mode) {
        return mode == Mode.INTERNAL;
    }

    @SkipPersistedValue(field = "editorRegexValidator")
    private boolean skipEditorRegexValidator(String regex) {
        return regex.isEmpty( ) || editorMode != Mode.STRING;
    }

    @SkipPersistedValue(field = "editorRange")
    private boolean skipEditorRange(Range range) {
        return !editorMode.isNumber();
    }

    @Override
    public void afterDeserialize() {
        super.afterDeserialize();
        if (editorMode == Mode.INTERNAL) return;
        if (editorMode == Mode.STRING) {
            // for string
            if (editorRegexValidator.isEmpty()) {
                setTextValidator(Predicates.alwaysTrue());
            } else {
                setTextRegexValidator(editorRegexValidator);
            }
        } else {
            // for others
            switch (editorMode) {
                case RESOURCE_LOCATION -> setResourceLocationOnly();
                case COMPOUND_TAG -> setCompoundTagOnly();
                case NUMBER_INT -> setNumbersOnlyInt(editorRange.getMin().intValue(), editorRange.getMax().intValue());
                case NUMBER_SHORT -> setNumbersOnlyShort(editorRange.getMin().shortValue(), editorRange.getMax().shortValue());
                case NUMBER_FLOAT -> setNumbersOnlyFloat(editorRange.getMin().floatValue(), editorRange.getMax().floatValue());
                case NUMBER_DOUBLE -> setNumbersOnlyDouble(editorRange.getMin().doubleValue(), editorRange.getMax().doubleValue());
                case NUMBER_LONG -> setNumbersOnlyLong(editorRange.getMin().longValue(), editorRange.getMax().longValue());
                case NUMBER_BYTE -> setNumbersOnlyByte(editorRange.getMin().byteValue(), editorRange.getMax().byteValue());
                default -> throw new IllegalStateException("Unexpected value: " + editorMode);
            }
        }
    }

    private void editorModeSubConfigurator(Mode value, ConfiguratorGroup group) {
        if (value == Mode.STRING) {
            group.addConfigurator(new StringConfigurator("EditorRegValidator",
                    () -> this.editorRegexValidator,
                    reg -> this.editorRegexValidator = reg,
                    "", true).setTips("EditorRegValidator.tips"));
        } else if (value.isNumber()) {
            var type = value.getNumberType();
            if (type == null) return;
            var configurator = new Configurator("EditorRange");
            NumberConfigurator min, max;

            configurator.inlineContainer.addChildren(
                    min = new NumberConfigurator("min", () -> editorRange.getMin(),
                            v -> editorRange = Range.of(v.floatValue(), editorRange.getMax()), 0, true),
                    max = new NumberConfigurator("max", () ->editorRange.getMax(),
                            v -> editorRange = Range.of(editorRange.getMin(), v.floatValue()), 0, true)
            ).layout(layout -> {
                layout.gapAll(2);
                layout.marginLeft(2);
                layout.flexDirection(FlexDirection.ROW);
                layout.wrap(FlexWrap.WRAP);
            });
            min.layout(layout -> {
                layout.flex(1);
                layout.minWidth(40);
                layout.height(14);
            });
            max.layout(layout -> {
                layout.flex(1);
                layout.minWidth(40);
                layout.height(14);
            });
            if (type.min != null && type.max != null && type.wheel != null) {
                min.setRange(type.min, type.max).setWheel(type.wheel).setType(type);
                max.setRange(type.min, type.max).setWheel(type.wheel).setType(type);
            }
            group.addConfigurators(configurator);
        }
    }

    @Override
    public void loadXml(Element element) {
        // mode
        if (element.hasAttribute("mode")) {
            editorMode = XmlUtils.getAsEnum(element, "mode", Mode.class, editorMode);
        }
        // regex validator
        if (element.hasAttribute("regex-validator")) {
            editorRegexValidator = element.getAttribute("regex-validator");
        }
        // value
        if (element.hasAttribute("value")) {
            setText(element.getAttribute("value"));
        }
        super.loadXml(element);
        afterDeserialize();
    }

    static final class TextFieldClientSupport {
        private TextFieldClientSupport() {
        }

        static void copyHighlightedText(TextField field) {
            ClipboardManager.INSTANCE.copyDirect(field.getClipboardSelectionText());
        }

        static String getClipboardText() {
            // the system clipboard: text copied outside the game has to paste too
            return Minecraft.getInstance().keyboardHandler.getClipboard();
        }

        static float computeDisplayOffset(TextField field) {
            var font = LDFonts.font();
            var scale = field.getTextFieldStyle().fontSize() / font.lineHeight;
            var styledLine = field.getStyledLine();
            var splitter = font.getSplitter();
            var cursorPosX = splitter.stringWidth(TextUtilities.truncateStyled(styledLine, field.getCursorPos())) * scale;
            var textWidth = splitter.stringWidth(styledLine) * scale;
            var width = field.getContentWidth();
            float rightPad = 1f;
            var displayOffset = field.getDisplayOffset();
            var rel = cursorPosX - displayOffset;
            if (rel > width - rightPad || rel < 0) {
                // out of view: scroll so it sticks to the right edge
                displayOffset = Math.max(cursorPosX - width + rightPad, 0);
            }
            // never scrolled further than the text needs, so a field that has grown shows what now fits
            return Math.clamp(displayOffset, 0, Math.max(textWidth - width + rightPad, 0));
        }

        static int getCursorUnderMouseX(TextField field, double mouseX) {
            var x = field.getContentX();
            var font = LDFonts.font();
            var scale = field.getTextFieldStyle().fontSize() / font.lineHeight;
            // Mouse offset in rendered pixels. substrByWidth() expects unscaled/natural font pixels, so divide by
            // scale for it; the half-character comparison below stays in rendered pixels (like subLength).
            var mouseOffset = (float) (mouseX - x + field.getDisplayOffset());

            // Measure against the styled line so hit-testing matches the rendered (possibly bold) text.
            var styledLine = field.getStyledLine();
            var subWithFont = font.substrByWidth(styledLine, (int) (mouseOffset / scale));
            float fullLength = font.getSplitter().stringWidth(styledLine) * scale;
            float subLength = font.getSplitter().stringWidth(subWithFont) * scale;
            int col;
            if (subLength >= fullLength) {
                col = field.getRawText().length();
            } else {
                var subLen = subWithFont.getString(Integer.MAX_VALUE).length();
                float nextCharWidth = font.getSplitter().stringWidth(TextUtilities.truncateStyled(styledLine, subLen + 1)) * scale - subLength;
                col = (mouseOffset - subLength) - nextCharWidth / 2f > 0 ? subLen + 1 : subLen;
            }
            return Math.clamp(col, 0, field.getRawText().length());
        }

        static Pair<FormattedCharSequence, Float> computeFormattedLine(TextField field) {
            var font = field.getTextFieldStyle().font();
            var formattedText = field.getDisplayText();
            var textWithFont = font.equals(FontDescription.DEFAULT.id())
                    ? formattedText
                    : formattedText.copy().withStyle(net.minecraft.network.chat.Style.EMPTY.withFont(new FontDescription.Resource(font)));
            var lines = TextUtilities.computeFormattedLines(
                    LDFonts.font(),
                    textWithFont,
                    field.getTextFieldStyle().fontSize(),
                    Float.MAX_VALUE
            );
            if (lines.isEmpty()) {
                return Pair.of(FormattedCharSequence.EMPTY, 0f);
            }
            return lines.getFirst();
        }
    }

    @LDLRegisterClient(name = "text_field", registry = "ldlib2:ui_element_renderer")
    public static final class TextFieldRenderer extends DelegatingUIElementRenderer<TextField, TextFieldRenderer> {
        @Override
        public Class<TextField> type() {
            return TextField.class;
        }

        @Override
        public void drawBackgroundOverlay(TextField field, IGUIContext context) {
            if (!(context instanceof GUIContext guiContext)) {
                drawParentBackgroundOverlay(field, context);
                return;
            }
            if (field.isSelfOrChildHover() || field.isFocused()) {
                guiContext.drawTexture(field.getTextFieldStyle().focusOverlay(), field.getPositionX(), field.getPositionY(), field.getSizeWidth(), field.getSizeHeight());
            }
            drawParentBackgroundOverlay(field, context);
        }

        @Override
        public void drawBackgroundAdditional(TextField field, IGUIContext context) {
            if (!(context instanceof GUIContext guiContext)) {
                drawParentBackgroundAdditional(field, context);
                return;
            }
            drawBackgroundAdditional(field, guiContext);
        }

        static void drawBackgroundAdditional(TextField field, GUIContext context) {
            if (field.revealCursorPending) {
                field.updateDisplayOffset();
            }
            var x = field.getContentX();
            var y = field.getContentY();
            var height = field.getContentHeight();
            var formattedLine = field.getFormattedLine();
            Font font = LDFonts.font();
            var fontSize = field.getTextFieldStyle().fontSize();
            var scale = fontSize / font.lineHeight;

            var lineY = y + (height - fontSize) / 2;
            var line = formattedLine.left();
            var lineX = x - field.getDisplayOffset();

            context.pose.pushPose();
            context.pose.translate(lineX, lineY);
            context.pose.scale(scale, scale);
            LDFonts.drawText(context, font, line, 0, 0, field.getRawText().isEmpty() ?
                    ColorPattern.LIGHT_GRAY.color : (field.isError() ? field.getTextFieldStyle().errorColor() : field.getTextFieldStyle().textColor()),
                    !field.getRawText().isEmpty() && field.getTextFieldStyle().textShadow());
            context.pose.popPose();

            var styledLine = field.getStyledLine();
            if (field.isFocused() && field.getSelectionStart() != field.getSelectionEnd()) {
                var min = Math.min(field.getSelectionStart(), field.getSelectionEnd());
                var max = Math.max(field.getSelectionStart(), field.getSelectionEnd());
                var minX = font.getSplitter().stringWidth(TextUtilities.truncateStyled(styledLine, min)) * scale - field.getDisplayOffset();
                var maxX = font.getSplitter().stringWidth(TextUtilities.truncateStyled(styledLine, max)) * scale - field.getDisplayOffset();
                DrawerHelperClient.drawSolidRect(context,
                        GuiPipeline.TEXT_HIGHLIGHT,
                        x + minX,
                        lineY,
                        maxX - minX,
                        fontSize, -16776961);
            }

            var cursorPosX = font.getSplitter().stringWidth(TextUtilities.truncateStyled(styledLine, field.getCursorPos())) * scale;
            var modularUI = field.getModularUI();
            if (field.isEditable() && modularUI != null) {
                TextCompositionOverlay.submit(modularUI, context, field.getComposition(),
                        x + cursorPosX - field.getDisplayOffset(), lineY, fontSize);
            }
            if (field.isFocused() && Util.getMillis() % 1000 < 500) {
                DrawerHelperClient.drawSolidRect(context,
                        x + cursorPosX - field.getDisplayOffset(),
                        lineY,
                        1,
                        fontSize,
                        field.getTextFieldStyle().cursorColor());
            }
        }
    }
}
