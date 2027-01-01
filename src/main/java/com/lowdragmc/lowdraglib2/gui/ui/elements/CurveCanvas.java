package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.gui.LDLibFonts;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import com.lowdragmc.lowdraglib2.math.curve.CurveKeys;
import com.lowdragmc.lowdraglib2.math.curve.CurveKeys.Tangent;
import com.lowdragmc.lowdraglib2.math.curve.CurvePreset;
import com.lowdragmc.lowdraglib2.math.curve.ExplicitCubicBezierCurve2;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Where curves are drawn and their keys edited, one curve or several over each other. It works on the lists of segments
 * it is given and tells its owner after every change; {@link CurveTools} has the buttons and number fields for it.
 *
 * <p>Both axes go from 0 to 1. What 0 and 1 stand for upwards is the {@link Range}, which only what is shown and typed
 * goes by.
 */
public class CurveCanvas extends UIElement {
    /** How far (px) from a key or a line still counts as on it. */
    public static final float HIT = 5;
    private static final float MARGIN = 7;
    private static final float TEXT = 0.7f;
    private static final int[] LINES = {0xffffffff, 0xff7fd0ff, 0xffffc46b, 0xff9be58a};
    private static final int BACKGROUND = 0xff141518, OUTSIDE = 0x50000000, GRID = 0x14ffffff, STEPS = 0x2cffffff, ENDS = 0x60ffffff,
            NUMBERS = 0xff9a9da3, BEYOND = 0x80ff6b5e, HANDLE = 0xff5fd35f, KEY = 0xffc8cbd0, SELECTED = 0xffff9f1a;

    public record Key(int series, int index) implements Comparable<Key> {
        @Override
        public int compareTo(Key other) {
            return series != other.series ? Integer.compare(series, other.series) : Integer.compare(index, other.index);
        }
    }

    /** The values that 0 and 1 stand for. */
    public interface Range {
        float lower();

        float upper();

        /** @return whether the range is another one now, so that the keys are to be fitted to it */
        default boolean set(float lower, float upper) {
            return false;
        }

        /** The least and greatest value the range may reach. */
        default float min() {
            return lower();
        }

        default float max() {
            return upper();
        }
    }

    @FunctionalInterface
    public interface Sampler {
        float sample(int series, float x);
    }

    private enum Drag {NONE, KEYS, IN, OUT, MARQUEE, PAN}

    /** All that an edit starts from and can go back to. */
    private record State(List<List<ExplicitCubicBezierCurve2>> curves, List<List<Boolean>> autos, List<Key> selection, float lower, float upper, long gesture) {
    }

    private record Hit(Key key, @Nullable Boolean in, float x, float y) {
    }

    private record OnLine(int series, float x, float y) {
    }

    private final Supplier<List<List<ExplicitCubicBezierCurve2>>> curves;
    /** What lies beyond the keys, if the curve does not just hold its end values. */
    @Setter
    private Sampler sampler;
    @Setter
    private Range range = new Range() {
        @Override
        public float lower() {
            return 0;
        }

        @Override
        public float upper() {
            return 1;
        }
    };
    /** Drawn between the grid and the curves; see {@link #toScreen}. */
    @Setter
    @Nullable
    private Consumer<GuiGraphics> underlay;
    /** The text for a place on the canvas, both from 0 to 1. */
    @Setter
    private BiFunction<Float, Float, String> readout = (x, y) -> "%s, %s".formatted(number(x, 1), number(real(y), span()));
    @Setter
    private Runnable onChanged = () -> {
    };
    @Getter
    @Setter
    private int maxKeys = Integer.MAX_VALUE;
    /** Whether the tangents on both sides of a key turn together. */
    @Getter
    @Setter
    private boolean tangentsLocked = true;

    private final TreeSet<Key> selection = new TreeSet<>();
    private final Set<Key> broken = new HashSet<>();
    private float viewX0 = 0, viewX1 = 1, viewY0 = 0, viewY1 = 1;

    private Drag drag = Drag.NONE;
    private boolean moved;
    private float pressX, pressY, mouseX, mouseY;
    @Nullable
    private Hit grabbed;
    @Nullable
    private State start, typing;
    /** Where Esc goes back to: before a key that the press added. */
    @Nullable
    private State pressed;
    private float panX, panY;
    private boolean additive;
    private long lastNudge;

    public CurveCanvas(Supplier<List<List<ExplicitCubicBezierCurve2>>> curves) {
        this.curves = curves;
        this.sampler = (series, x) -> CurveKeys.sample(curves.get().get(series), x);
        setFocusable(true);
        style(style -> style.backgroundTexture(new ColorRectTexture(BACKGROUND)));
        moveInlineAsDefault();
        addClass("__curve-canvas__");
        addEventListener(UIEvents.MOUSE_DOWN, this::onMouseDown);
        addEventListener(UIEvents.DOUBLE_CLICK, this::onDoubleClick);
        addEventListener(UIEvents.MOUSE_WHEEL, this::onWheel);
        addEventListener(UIEvents.DRAG_SOURCE_UPDATE, this::onDrag);
        addEventListener(UIEvents.DRAG_END, event -> endDrag());
        addEventListener(UIEvents.KEY_DOWN, this::onKeyDown);
        addEventListener(UIEvents.REMOVED, event -> endDrag());
    }

    @Override
    public String name() {
        return "curve-canvas";
    }

    // ---- the curves --------------------------------------------------------------------------

    private List<ExplicitCubicBezierCurve2> segments(int series) {
        return curves.get().get(series);
    }

    private boolean exists(Key key) {
        return key.series < curves.get().size() && key.index >= 0 && key.index < CurveKeys.count(segments(key.series));
    }

    private Vector2f at(Key key) {
        return CurveKeys.key(segments(key.series), key.index);
    }

    /** To be called when the curves were changed from outside. */
    public void refresh() {
        selection.removeIf(key -> !exists(key));
        broken.removeIf(key -> !exists(key));
    }

    private float span() {
        return range.upper() - range.lower();
    }

    private float real(float y) {
        return range.lower() + span() * y;
    }

    private State state() {
        var copies = new ArrayList<List<ExplicitCubicBezierCurve2>>();
        var autos = new ArrayList<List<Boolean>>();
        for (var segments : curves.get()) {
            copies.add(CurveKeys.copy(segments));
            autos.add(CurveKeys.autos(segments));
        }
        var mui = getModularUI();
        return new State(copies, autos, new ArrayList<>(selection), range.lower(), range.upper(), mui == null ? -1 : mui.getGesture());
    }

    private void restore(State state) {
        if (state.lower != range.lower() || state.upper != range.upper()) range.set(state.lower, state.upper);
        var all = curves.get();
        for (int s = 0; s < Math.min(all.size(), state.curves.size()); s++) {
            all.get(s).clear();
            all.get(s).addAll(CurveKeys.copy(state.curves.get(s)));
        }
    }

    private void changed() {
        onChanged.run();
    }

    /** Something that is one step for undo, not one with what came before. */
    private void act(Runnable action) {
        var mui = getModularUI();
        if (mui != null) mui.nextGesture();
        action.run();
        changed();
    }

    // ---- the selection -----------------------------------------------------------------------

    public List<Key> getSelection() {
        return List.copyOf(selection);
    }

    public void select(int series, int index) {
        selection.clear();
        var key = new Key(series, index);
        if (exists(key)) selection.add(key);
    }

    public void clearSelection() {
        selection.clear();
    }

    public void selectAll() {
        var all = curves.get();
        for (int s = 0; s < all.size(); s++) {
            for (int i = 0; i < CurveKeys.count(all.get(s)); i++) selection.add(new Key(s, i));
        }
    }

    /** The time of the selected key; null if there is not exactly one. */
    @Nullable
    public Float getTime() {
        return selection.size() == 1 ? (Float) at(selection.first()).x : null;
    }

    /** The value the selected keys have in common, within the range; null if they have none. */
    @Nullable
    public Float getHeight() {
        Float height = null;
        for (var key : selection) {
            float y = at(key).y;
            if (height != null && Math.abs(height - y) > 1e-5f) return null;
            height = y;
        }
        return height == null ? null : (Float) real(height);
    }

    /** Every number typed into a field starts from the same curve, whatever the digits before it did. */
    private void type(Runnable edit) {
        var mui = getModularUI();
        long gesture = mui == null ? -1 : mui.getGesture();
        if (typing == null || typing.gesture != gesture || !typing.selection.equals(new ArrayList<>(selection))) {
            typing = state();
        } else {
            restore(typing);
        }
        edit.run();
        changed();
    }

    public void setTime(float time) {
        if (selection.size() != 1) return;
        var key = selection.first();
        type(() -> CurveKeys.move(segments(key.series), key.index, Math.clamp(time, 0, 1), at(key).y));
    }

    /** Gives the selected keys a value. One beyond the range widens it, if it can be. */
    public void setHeight(float value) {
        if (selection.isEmpty()) return;
        type(() -> {
            float lower = range.lower(), upper = range.upper();
            float to = Math.clamp(value, Math.min(range.min(), Math.min(lower, upper)), Math.max(range.max(), Math.max(lower, upper)));
            if (to < Math.min(lower, upper) || to > Math.max(lower, upper)) {
                float low = upper >= lower ? Math.min(lower, to) : Math.max(lower, to), high = upper >= lower ? Math.max(upper, to) : Math.min(upper, to);
                if (range.set(low, high)) {
                    for (var segments : curves.get()) CurveKeys.fitRange(segments, lower, upper, low, high);
                }
            }
            float y = span() == 0 ? 0 : Math.clamp((to - range.lower()) / span(), 0, 1);
            for (var key : selection) CurveKeys.move(segments(key.series), key.index, at(key).x, y);
        });
    }

    private List<Key> meant() {
        if (!selection.isEmpty()) return List.copyOf(selection);
        var all = new ArrayList<Key>();
        for (int s = 0; s < curves.get().size(); s++) {
            for (int i = 0; i < CurveKeys.count(segments(s)); i++) all.add(new Key(s, i));
        }
        return all;
    }

    /** The kind of tangents of the selected keys, or of all if there is none; null if they differ. */
    @Nullable
    public Tangent getTangent() {
        Tangent tangent = null;
        for (var key : meant()) {
            var other = kind(key);
            if (tangent != null && tangent != other) return null;
            tangent = other;
        }
        return tangent;
    }

    private Tangent kind(Key key) {
        return broken.contains(key) ? Tangent.BROKEN : CurveKeys.tangentOf(segments(key.series), key.index);
    }

    /** Changes the tangents of the selected keys, or of all if there is none. */
    public void setTangent(Tangent tangent) {
        act(() -> {
            for (var key : meant()) {
                var segments = segments(key.series);
                var autos = CurveKeys.autos(segments);
                CurveKeys.setTangent(segments, key.index, tangent);
                autos.set(key.index, false);
                CurveKeys.applyAutos(segments, autos);
                if (tangent == Tangent.BROKEN) broken.add(key);
                else broken.remove(key);
            }
        });
    }

    public boolean canRemoveSelected() {
        return selection.stream().anyMatch(key -> CurveKeys.canRemove(segments(key.series), key.index));
    }

    public void removeSelected() {
        if (canRemoveSelected()) act(() -> remove(new ArrayList<>(selection)));
    }

    private void remove(List<Key> keys) {
        for (var key : keys.reversed()) {
            CurveKeys.remove(segments(key.series), key.index);
        }
        selection.clear();
        broken.clear();
    }

    // ---- the whole curve ---------------------------------------------------------------------

    /** Does something to the curve that has a selected key, or to all of them. */
    private void whole(Consumer<List<ExplicitCubicBezierCurve2>> edit) {
        act(() -> {
            var series = new TreeSet<Integer>();
            for (var key : selection) series.add(key.series);
            for (int s = 0; s < curves.get().size(); s++) {
                if (series.isEmpty() || series.contains(s)) edit.accept(segments(s));
            }
            selection.clear();
            broken.clear();
        });
    }

    public void apply(CurvePreset preset) {
        whole(segments -> {
            segments.clear();
            segments.addAll(preset.create());
        });
        showAll();
    }

    public void mirror() {
        whole(CurveKeys::mirror);
    }

    public void invert() {
        whole(CurveKeys::invert);
    }

    // ---- the view ----------------------------------------------------------------------------

    public void showAll() {
        view(0, 1, 0, 1);
    }

    private void view(float x0, float x1, float y0, float y1) {
        viewX0 = x0;
        viewX1 = x1;
        viewY0 = y0;
        viewY1 = y1;
    }

    /** Shows the curves as large as they fit, or everything if they are shown like that already. */
    public void fit() {
        float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y0 = Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (var segments : curves.get()) {
            if (segments.isEmpty()) continue;
            var extent = CurveKeys.extent(segments);
            x0 = Math.min(x0, segments.getFirst().p0.x);
            x1 = Math.max(x1, segments.getLast().p1.x);
            y0 = Math.min(y0, extent.x);
            y1 = Math.max(y1, extent.y);
        }
        if (x0 > x1) {
            showAll();
            return;
        }
        // a flat line needs some room, too
        float room = Math.max(0, 0.1f - (y1 - y0)) / 2;
        y0 -= room;
        y1 += room;
        if (Math.abs(viewX0 - x0) < 1e-4f && Math.abs(viewX1 - x1) < 1e-4f && Math.abs(viewY0 - y0) < 1e-4f && Math.abs(viewY1 - y1) < 1e-4f) {
            showAll();
        } else {
            view(x0, Math.max(x1, x0 + 0.01f), y0, y1);
        }
    }

    private float innerWidth() {
        return Math.max(1, getContentWidth() - 2 * MARGIN);
    }

    private float innerHeight() {
        return Math.max(1, getContentHeight() - 2 * MARGIN);
    }

    /** Where a place on the canvas (both from 0 to 1) is on the screen. */
    public Vector2f toScreen(float x, float y) {
        return new Vector2f(getContentX() + MARGIN + (x - viewX0) / (viewX1 - viewX0) * innerWidth(),
                getContentY() + MARGIN + (viewY1 - y) / (viewY1 - viewY0) * innerHeight());
    }

    public Vector2f toScreen(Key key) {
        var at = at(key);
        return toScreen(at.x, at.y);
    }

    private float toX(float screenX) {
        return viewX0 + (screenX - getContentX() - MARGIN) / innerWidth() * (viewX1 - viewX0);
    }

    private float toY(float screenY) {
        return viewY1 - (screenY - getContentY() - MARGIN) / innerHeight() * (viewY1 - viewY0);
    }

    private void onWheel(UIEvent event) {
        event.stopPropagation();
        if (drag != Drag.NONE) return;
        var mouse = getLocalMouse(event.x, event.y);
        float x = toX(mouse.x), y = toY(mouse.y), factor = (float) Math.pow(0.8, event.deltaY != 0 ? event.deltaY : event.deltaX);
        float fx = event.isCtrlDown() ? 1 : Math.clamp(factor * (viewX1 - viewX0), 0.01f, 4) / (viewX1 - viewX0);
        float fy = event.isShiftDown() ? 1 : Math.clamp(factor * (viewY1 - viewY0), 0.01f, 8) / (viewY1 - viewY0);
        view(x + (viewX0 - x) * fx, x + (viewX1 - x) * fx, y + (viewY0 - y) * fy, y + (viewY1 - y) * fy);
    }

    // ---- what is under the mouse -------------------------------------------------------------

    /** Where a tangent's handle is drawn: at its end, or on the way there if that is out of sight. Null if it has none. */
    @Nullable
    public Vector2f handle(Key key, boolean in) {
        var segments = segments(key.series);
        if (in ? key.index <= 0 : key.index >= segments.size()) return null;
        var segment = segments.get(in ? key.index - 1 : key.index);
        if (segment.isStep()) return null;
        var end = in ? segment.c1 : segment.c0;
        Vector2f from = toScreen(key), to = toScreen(end.x, end.y);
        float part = 1, left = getContentX() + 3, right = getContentX() + getContentWidth() - 3, top = getContentY() + 3, bottom = getContentY() + getContentHeight() - 3;
        if (from.x < left || from.x > right || from.y < top || from.y > bottom) return to;
        if (to.x < left) part = Math.min(part, (left - from.x) / (to.x - from.x));
        if (to.x > right) part = Math.min(part, (right - from.x) / (to.x - from.x));
        if (to.y < top) part = Math.min(part, (top - from.y) / (to.y - from.y));
        if (to.y > bottom) part = Math.min(part, (bottom - from.y) / (to.y - from.y));
        return from.lerp(to, part);
    }

    @Nullable
    private Hit hit(float x, float y) {
        Hit hit = null;
        float nearest = HIT;
        for (int s = 0; s < curves.get().size(); s++) {
            for (int i = 0; i < CurveKeys.count(segments(s)); i++) {
                var key = new Key(s, i);
                var at = toScreen(key);
                float distance = at.distance(x, y) - (selection.contains(key) ? 1 : 0);
                if (distance > nearest) continue;
                nearest = distance;
                hit = new Hit(key, null, at.x, at.y);
            }
        }
        if (selection.size() == 1) {
            for (var in : new Boolean[]{true, false}) {
                var at = handle(selection.first(), in);
                if (at == null || at.distance(x, y) >= nearest) continue;
                nearest = at.distance(x, y);
                hit = new Hit(selection.first(), in, at.x, at.y);
            }
        }
        return hit;
    }

    /** The place on a line that is nearest to the mouse, if it is near. */
    @Nullable
    private OnLine lineAt(float x, float y) {
        OnLine line = null;
        float nearest = HIT;
        for (int s = 0; s < curves.get().size(); s++) {
            if (segments(s).isEmpty()) continue;
            Vector2f before = null;
            for (float px = x - HIT; px <= x + HIT; px += 0.5f) {
                float time = toX(px);
                if (time < 0 || time > 1) continue;
                var at = toScreen(time, sampler.sample(s, time));
                // on steep stretches the line passes by between two samples
                float t = before == null || before.distanceSquared(at) == 0 ? 1
                        : Math.clamp(((x - before.x) * (at.x - before.x) + (y - before.y) * (at.y - before.y)) / before.distanceSquared(at), 0, 1);
                var point = before == null ? at : before.lerp(at, t);
                float distance = point.distance(x, y);
                if (distance < nearest) {
                    nearest = distance;
                    line = new OnLine(s, Math.clamp(toX(point.x), 0, 1), toY(point.y));
                }
                before = at;
            }
        }
        return line;
    }

    private boolean isFull(int series) {
        return CurveKeys.count(segments(series)) >= maxKeys;
    }

    // ---- the mouse ---------------------------------------------------------------------------

    private void onMouseDown(UIEvent event) {
        var mouse = getLocalMouse(event.x, event.y);
        mouseX = pressX = mouse.x;
        mouseY = pressY = mouse.y;
        event.stopPropagation();
        if (event.button == 2) {
            panX = viewX0;
            panY = viewY0;
            begin(Drag.PAN);
            return;
        }
        var hit = hit(mouse.x, mouse.y);
        if (event.button == 1) {
            if (hit != null && hit.in == null) {
                if (!selection.contains(hit.key)) select(hit.key.series, hit.key.index);
                removeSelected();
            } else {
                openMenu(event);
            }
            return;
        }
        if (event.button != 0) return;
        additive = event.isShiftDown() || event.isCtrlDown();
        if (hit != null && hit.in != null) {
            grabbed = hit;
            begin(hit.in ? Drag.IN : Drag.OUT);
        } else if (hit != null) {
            if (additive) {
                if (!selection.remove(hit.key)) selection.add(hit.key);
                return;
            }
            if (!selection.contains(hit.key)) select(hit.key.series, hit.key.index);
            grabbed = hit;
            begin(Drag.KEYS);
        } else {
            var line = additive ? null : lineAt(mouse.x, mouse.y);
            if (line != null && !isFull(line.series)) {
                begin(Drag.KEYS);
                add(line.series, line.x, line.y);
                changed();
            } else {
                begin(Drag.MARQUEE);
            }
        }
    }

    /** Adds a key and makes ready to move it; its tangents, and those that were before, go by themselves as soon as it does. */
    private void add(int series, float x, float y) {
        var segments = segments(series);
        var autos = CurveKeys.autos(segments);
        int count = CurveKeys.count(segments), index = CurveKeys.insert(segments, x);
        if (CurveKeys.count(segments) > count) {
            autos.add(index, true);
            var at = CurveKeys.key(segments, index);
            // beyond the keys the curve may do something else than go on
            if (Math.abs(at.y - y) > 1e-3f) CurveKeys.place(segments, index, at.x, y);
        }
        broken.clear();
        select(series, index);
        var state = state();
        state.autos.set(series, autos);
        var at = toScreen(at(selection.first()));
        grabbed = new Hit(selection.first(), null, at.x, at.y);
        if (drag != Drag.NONE) start = state;
    }

    private Vector2f toScreen(Vector2f at) {
        return toScreen(at.x, at.y);
    }

    private void begin(Drag kind) {
        drag = kind;
        moved = false;
        start = pressed = state();
        startDrag(null, null);
    }

    private void endDrag() {
        if (drag == Drag.MARQUEE) selectWithin();
        drag = Drag.NONE;
        grabbed = null;
        start = pressed = null;
    }

    /** Everything back to where the mouse button was pressed. */
    private void cancelDrag() {
        if (pressed != null && (drag == Drag.KEYS || drag == Drag.IN || drag == Drag.OUT)) {
            restore(pressed);
            selection.clear();
            selection.addAll(pressed.selection);
            changed();
        }
        drag = Drag.NONE;
        grabbed = null;
        start = pressed = null;
    }

    private void onDrag(UIEvent event) {
        if (drag == Drag.NONE || start == null) return;
        var mouse = getLocalMouse(event.x, event.y);
        mouseX = mouse.x;
        mouseY = mouse.y;
        float dx = mouseX - pressX, dy = mouseY - pressY;
        if (!moved && dx * dx + dy * dy < 4) return;
        moved = true;
        event.stopPropagation();
        switch (drag) {
            case PAN -> {
                float x = panX - dx / innerWidth() * (viewX1 - viewX0), y = panY + dy / innerHeight() * (viewY1 - viewY0);
                view(x, x + viewX1 - viewX0, y, y + viewY1 - viewY0);
            }
            case KEYS -> dragKeys(dx, dy, event);
            case IN, OUT -> {
                if (grabbed == null) return;
                restore(start);
                CurveKeys.dragTangent(segments(grabbed.key.series), grabbed.key.index, drag == Drag.IN,
                        toX(grabbed.x + dx), toY(grabbed.y + dy), turnsTogether(grabbed.key));
                changed();
            }
            default -> {
            }
        }
    }

    private boolean turnsTogether(Key key) {
        if (!tangentsLocked || broken.contains(key)) return false;
        var segments = segments(key.series);
        if (key.index == 0 || key.index == segments.size()) return false;
        float in = CurveKeys.slope(segments, key.index, true), out = CurveKeys.slope(segments, key.index, false);
        return Math.abs(in - out) < 0.02f * Math.max(1, Math.max(Math.abs(in), Math.abs(out)));
    }

    private void dragKeys(float dx, float dy, UIEvent event) {
        if (grabbed == null || start == null || !exists(grabbed.key)) return;
        restore(start);
        if (event.isShiftDown()) {
            if (Math.abs(dx) > Math.abs(dy)) dy = 0;
            else dx = 0;
        }
        var from = at(grabbed.key);
        float x = dx / innerWidth() * (viewX1 - viewX0), y = -dy / innerHeight() * (viewY1 - viewY0);
        if (event.isCtrlDown()) {
            if (dx != 0) x = snap(from.x + x, stepX() / 5) - from.x;
            if (dy != 0 && span() != 0) y = (snap(real(from.y + y), stepY() / 5) - range.lower()) / span() - from.y;
        }
        float low = Float.NEGATIVE_INFINITY, high = Float.POSITIVE_INFINITY;
        for (var key : selection) {
            var at = at(key);
            low = Math.max(low, -at.x);
            high = Math.min(high, 1 - at.x);
            var before = new Key(key.series, key.index - 1);
            var after = new Key(key.series, key.index + 1);
            if (exists(before) && !selection.contains(before)) low = Math.max(low, at(before).x + CurveKeys.GAP - at.x);
            if (exists(after) && !selection.contains(after)) high = Math.min(high, at(after).x - CurveKeys.GAP - at.x);
        }
        x = Math.max(low, Math.min(high, x));
        for (var key : selection) {
            var at = new Vector2f(at(key));
            CurveKeys.place(segments(key.series), key.index, at.x + x, Math.clamp(at.y + y, Math.min(0, at.y), Math.max(1, at.y)));
        }
        for (int s = 0; s < start.autos.size(); s++) {
            int series = s;
            if (selection.stream().anyMatch(key -> key.series == series)) CurveKeys.applyAutos(segments(s), start.autos.get(s));
        }
        changed();
    }

    private static float snap(float value, float step) {
        return Math.round(value / step) * step;
    }

    private void selectWithin() {
        if (!moved) {
            if (!additive) selection.clear();
            return;
        }
        if (!additive) selection.clear();
        for (int s = 0; s < curves.get().size(); s++) {
            for (int i = 0; i < CurveKeys.count(segments(s)); i++) {
                var at = toScreen(new Key(s, i));
                if (at.x >= Math.min(pressX, mouseX) - 1 && at.x <= Math.max(pressX, mouseX) + 1
                        && at.y >= Math.min(pressY, mouseY) - 1 && at.y <= Math.max(pressY, mouseY) + 1) {
                    selection.add(new Key(s, i));
                }
            }
        }
    }

    /** A key wherever there is none and no line either; the nearest curve gets it. */
    private void onDoubleClick(UIEvent event) {
        event.stopPropagation();
        if (event.button != 0) return;
        var mouse = getLocalMouse(event.x, event.y);
        if (hit(mouse.x, mouse.y) != null) return;
        float x = Math.clamp(toX(mouse.x), 0, 1), y = Math.clamp(toY(mouse.y), 0, 1), nearest = Float.MAX_VALUE;
        int series = -1;
        for (int s = 0; s < curves.get().size(); s++) {
            if (segments(s).isEmpty() || isFull(s)) continue;
            float distance = Math.abs(sampler.sample(s, x) - y);
            if (distance >= nearest) continue;
            nearest = distance;
            series = s;
        }
        if (series < 0) return;
        var segments = segments(series);
        var autos = CurveKeys.autos(segments);
        int count = CurveKeys.count(segments), index = CurveKeys.insert(segments, x);
        if (CurveKeys.count(segments) > count) autos.add(index, true);
        CurveKeys.place(segments, index, CurveKeys.key(segments, index).x, y);
        CurveKeys.applyAutos(segments, autos);
        broken.clear();
        select(series, index);
        changed();
    }

    // ---- the keyboard ------------------------------------------------------------------------

    private void onKeyDown(UIEvent event) {
        boolean shift = event.isShiftDown(), ctrl = event.isCtrlDown();
        switch (event.keyCode) {
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (drag == Drag.NONE) return;
                cancelDrag();
            }
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> {
                if (selection.isEmpty()) return;
                removeSelected();
            }
            case GLFW.GLFW_KEY_A -> {
                if (!ctrl) return;
                selectAll();
            }
            case GLFW.GLFW_KEY_F -> {
                if (ctrl) return;
                fit();
            }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                if (selection.isEmpty()) return;
                float step = shift ? 0.1f : ctrl ? 0.001f : 0.01f;
                int x = event.keyCode == GLFW.GLFW_KEY_LEFT ? -1 : event.keyCode == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
                int y = event.keyCode == GLFW.GLFW_KEY_DOWN ? -1 : event.keyCode == GLFW.GLFW_KEY_UP ? 1 : 0;
                nudge(x * step, y * step);
            }
            default -> {
                return;
            }
        }
        event.stopPropagation();
    }

    private void nudge(float x, float y) {
        var mui = getModularUI();
        long now = Util.getMillis();
        if (mui != null && now - lastNudge > 600) mui.nextGesture();
        lastNudge = now;
        // the one in front makes room for the one behind it
        for (var key : x > 0 ? selection.descendingSet() : selection) {
            var at = at(key);
            CurveKeys.move(segments(key.series), key.index, Math.clamp(at.x + x, 0, 1), Math.clamp(at.y + y, Math.min(0, at.y), Math.max(1, at.y)));
        }
        changed();
    }

    /** Whether a key press is for this rather than for the editor around it. */
    @Override
    public boolean ownsKey(UIEvent event) {
        return switch (event.keyCode) {
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> !selection.isEmpty();
            case GLFW.GLFW_KEY_A -> event.isCtrlDown();
            case GLFW.GLFW_KEY_F -> !event.isCtrlDown();
            default -> super.ownsKey(event);
        };
    }

    // ---- the menu ----------------------------------------------------------------------------

    protected TreeBuilder.Menu createMenu() {
        var menu = TreeBuilder.Menu.start();
        menu.leaf(tangentsLocked ? Icons.CHECK_SPRITE : IGuiTexture.EMPTY, "ldlib.gui.curve.lock", () -> tangentsLocked = !tangentsLocked);
        menu.crossLine();
        menu.branch(selection.isEmpty() ? "ldlib.gui.curve.tangents_all" : "ldlib.gui.curve.tangents", tangents -> {
            var current = getTangent();
            for (var tangent : Tangent.values()) {
                tangents.leaf(tangent == current ? Icons.CHECK_SPRITE : IGuiTexture.EMPTY, langKey(tangent), () -> setTangent(tangent));
            }
        });
        menu.branch("ldlib.gui.curve.presets", this::addPresets);
        menu.leaf("ldlib.gui.curve.mirror", this::mirror);
        menu.leaf("ldlib.gui.curve.invert", this::invert);
        menu.crossLine();
        menu.leaf("ldlib.gui.curve.fit", this::fit);
        if (canRemoveSelected()) menu.leaf(Icons.REMOVE, "ldlib.gui.editor.menu.remove", this::removeSelected);
        return menu;
    }

    void addPresets(TreeBuilder.Menu menu) {
        for (var preset : CurvePreset.values()) {
            if (preset.create().size() < maxKeys) menu.leaf(new CurveIcon(preset.create()), preset.langKey(), () -> apply(preset));
        }
    }

    static String langKey(Tangent tangent) {
        return "ldlib.gui.curve.tangent." + tangent.name().toLowerCase(Locale.ROOT);
    }

    private void openMenu(UIEvent event) {
        ToolButtons.open(createMenu(), this, event.x, event.y);
    }

    /** A preset as an icon. */
    private record CurveIcon(List<ExplicitCubicBezierCurve2> segments) implements IGuiTexture {
        @Override
        public void draw(GuiGraphics graphics, float mouseX, float mouseY, float x, float y, float width, float height, float partialTicks) {
            var points = new ArrayList<Vector2f>();
            for (int i = 0; i <= 24; i++) {
                points.add(new Vector2f(x + width * i / 24f, y + 1 + (height - 2) * (1 - CurveKeys.sample(segments, i / 24f))));
            }
            stroke(graphics, points, 0xff000000 | SELECTED, 0.5f);
        }
    }

    // ---- drawing -----------------------------------------------------------------------------

    /** Steps of 1, 2 or 5 of which each takes at least that many pixels. */
    private static float step(float span, float pixels, float atLeast) {
        double raw = Math.abs(span) / Math.max(1, pixels) * atLeast;
        if (!(raw > 0) || !Double.isFinite(raw)) return 1;
        double power = Math.pow(10, Math.floor(Math.log10(raw)));
        double part = raw / power;
        return (float) (power * (part <= 1 ? 1 : part <= 2 ? 2 : part <= 5 ? 5 : 10));
    }

    private float stepX() {
        return step(viewX1 - viewX0, innerWidth(), 34);
    }

    private float stepY() {
        return step((viewY1 - viewY0) * span(), innerHeight(), 17);
    }

    /** A number as exact as it has to be to tell apart what differs by a hundredth of the span. */
    public static String number(float value, float span) {
        int digits = span == 0 || !Float.isFinite(span) ? 2 : Math.clamp(2 - (int) Math.floor(Math.log10(Math.abs(span))), 0, 6);
        return trim(String.format(Locale.ROOT, "%." + digits + "f", value));
    }

    static String trim(String number) {
        if (number.indexOf('.') >= 0) {
            number = number.replaceAll("0+$", "");
            if (number.endsWith(".")) number = number.substring(0, number.length() - 1);
        }
        return number.equals("-0") ? "0" : number;
    }

    static void stroke(GuiGraphics graphics, List<Vector2f> points, int color, float width) {
        if (points.size() < 2) return;
        // seen from both sides
        DrawerHelper.drawLines(graphics, points, color, color, width);
        Collections.reverse(points);
        DrawerHelper.drawLines(graphics, points, color, color, width);
    }

    @Override
    public void drawBackgroundAdditional(GUIContext context) {
        super.drawBackgroundAdditional(context);
        var graphics = context.graphics;
        graphics.flush();
        context.enableScissor(getContentX(), getContentY(), getContentWidth(), getContentHeight());
        drawGrid(graphics);
        if (underlay != null) underlay.accept(graphics);
        for (int s = 0; s < curves.get().size(); s++) {
            if (!segments(s).isEmpty()) drawCurve(graphics, s);
        }
        drawKeys(graphics, context.localMouseX, context.localMouseY);
        graphics.flush();
        context.disableScissor();
    }

    private void drawGrid(GuiGraphics graphics) {
        float left = getContentX(), top = getContentY(), width = getContentWidth(), height = getContentHeight(), right = left + width, bottom = top + height;
        float stepX = stepX(), stepY = stepY();
        var low = toScreen(0, 0);
        var high = toScreen(1, 1);
        // what no key can be at
        if (low.x > left) DrawerHelper.drawSolidRect(graphics, left, top, Math.min(low.x, right) - left, height, OUTSIDE);
        if (high.x < right) DrawerHelper.drawSolidRect(graphics, Math.max(high.x, left), top, right - Math.max(high.x, left), height, OUTSIDE);
        if (high.y > top) DrawerHelper.drawSolidRect(graphics, left, top, width, Math.min(high.y, bottom) - top, OUTSIDE);
        if (low.y < bottom) DrawerHelper.drawSolidRect(graphics, left, Math.max(low.y, top), width, bottom - Math.max(low.y, top), OUTSIDE);
        var numbers = new ArrayList<Runnable>();
        long first = (long) Math.ceil(toX(left) / stepX * 5), last = (long) Math.floor(toX(right) / stepX * 5);
        for (long i = first; i <= Math.min(last, first + 400); i++) {
            float x = i * stepX / 5, at = toScreen(x, 0).x;
            boolean whole = i % 5 == 0;
            DrawerHelper.drawSolidRect(graphics, at, top, 0.5f, height, whole ? STEPS : GRID);
            if (whole) {
                var text = number(x, viewX1 - viewX0);
                float wide = LDLibFonts.font().width(text) * TEXT;
                numbers.add(() -> DrawerHelper.drawText(graphics, text, Math.max(left + 1, Math.min(right - wide - 1, at + 1.5f)), bottom - 7, TEXT, NUMBERS));
            }
        }
        if (span() != 0) {
            float from = real(toY(bottom)), to = real(toY(top));
            first = (long) Math.ceil(Math.min(from, to) / stepY * 5);
            last = (long) Math.floor(Math.max(from, to) / stepY * 5);
            for (long i = first; i <= Math.min(last, first + 400); i++) {
                float value = i * stepY / 5, at = toScreen(0, (value - range.lower()) / span()).y;
                boolean whole = i % 5 == 0;
                DrawerHelper.drawSolidRect(graphics, left, at, width, 0.5f, whole ? STEPS : GRID);
                // the lowest one would be on those of the time
                if (whole && at < bottom - 9) {
                    var text = number(value, (viewY1 - viewY0) * span());
                    numbers.add(() -> DrawerHelper.drawText(graphics, text, left + 2, Math.max(top + 1, at - 6.5f), TEXT, NUMBERS));
                }
            }
        }
        DrawerHelper.drawSolidRect(graphics, low.x, high.y, 0.5f, low.y - high.y, ENDS);
        DrawerHelper.drawSolidRect(graphics, high.x, high.y, 0.5f, low.y - high.y, ENDS);
        DrawerHelper.drawSolidRect(graphics, low.x, high.y, high.x - low.x, 0.5f, ENDS);
        DrawerHelper.drawSolidRect(graphics, low.x, low.y, high.x - low.x, 0.5f, ENDS);
        numbers.forEach(Runnable::run);
    }

    private void drawCurve(GuiGraphics graphics, int series) {
        var segments = segments(series);
        float first = segments.getFirst().p0.x, last = segments.getLast().p1.x;
        float from = Math.max(0, toX(getContentX())), to = Math.min(1, toX(getContentX() + getContentWidth()));
        if (from >= to) return;
        var times = new TreeSet<Float>();
        float pixel = (viewX1 - viewX0) / innerWidth();
        for (float x = from; x < to; x += pixel / 2) times.add(x);
        times.add(to);
        for (int i = 0; i < CurveKeys.count(segments); i++) {
            float x = CurveKeys.key(segments, i).x;
            // both sides of a step
            for (float at : new float[]{x, x + pixel / 50}) {
                if (at > from && at < to) times.add(at);
            }
        }
        drawPart(graphics, series, times.headSet(first, true), BEYOND, 0.35f);
        drawPart(graphics, series, times.subSet(first, true, last, true), LINES[series % LINES.length], 0.5f);
        drawPart(graphics, series, times.tailSet(last, true), BEYOND, 0.35f);
    }

    private void drawPart(GuiGraphics graphics, int series, Iterable<Float> times, int color, float width) {
        var points = new ArrayList<Vector2f>();
        float top = getContentY() - 20, bottom = getContentY() + getContentHeight() + 20;
        for (float x : times) {
            var at = toScreen(x, sampler.sample(series, x));
            at.y = Math.clamp(at.y, top, bottom);
            points.add(at);
        }
        stroke(graphics, points, color, width);
    }

    private static void mark(GuiGraphics graphics, float x, float y, float size, int color, boolean lit) {
        if (lit) DrawerHelper.drawSolidRect(graphics, x - size / 2 - 1, y - size / 2 - 1, size + 2, size + 2, 0xffffffff);
        else DrawerHelper.drawSolidRect(graphics, x - size / 2 - 0.5f, y - size / 2 - 0.5f, size + 1, size + 1, 0xc0000000);
        DrawerHelper.drawSolidRect(graphics, x - size / 2, y - size / 2, size, size, color);
    }

    private void drawKeys(GuiGraphics graphics, float mx, float my) {
        boolean over = drag == Drag.NONE && isHover();
        var hovered = over ? hit(mx, my) : grabbed;
        Vector2f told = null;
        for (int s = 0; s < curves.get().size(); s++) {
            for (int i = 0; i < CurveKeys.count(segments(s)); i++) {
                var key = new Key(s, i);
                var at = toScreen(key);
                boolean lit = hovered != null && hovered.in == null && hovered.key.equals(key);
                mark(graphics, at.x, at.y, 4, selection.contains(key) ? SELECTED : KEY, lit);
                if (lit) told = new Vector2f(at(key));
            }
        }
        if (selection.size() == 1 && exists(selection.first())) {
            var key = selection.first();
            var from = toScreen(key);
            for (boolean in : new boolean[]{true, false}) {
                var at = handle(key, in);
                if (at == null) continue;
                stroke(graphics, new ArrayList<>(List.of(from, at)), 0xc0000000 | HANDLE & 0xffffff, 0.35f);
                boolean lit = hovered != null && hovered.in != null && hovered.in == in;
                mark(graphics, at.x, at.y, 3, HANDLE, lit);
                if (lit) told = new Vector2f(toX(at.x), toY(at.y));
            }
            mark(graphics, from.x, from.y, 4, SELECTED, hovered != null && hovered.in == null && hovered.key.equals(key));
        }
        if (drag == Drag.MARQUEE && moved) {
            float x = Math.min(pressX, mouseX), y = Math.min(pressY, mouseY), width = Math.abs(mouseX - pressX), height = Math.abs(mouseY - pressY);
            DrawerHelper.drawSolidRect(graphics, x, y, width, height, 0x30ffffff);
            DrawerHelper.drawBorder(graphics, x, y, width, height, 0xa0ffffff, -1);
        }
        String text = told == null ? null : readout.apply(told.x, told.y);
        if (over && hovered == null) {
            var line = lineAt(mx, my);
            if (line != null) {
                var at = toScreen(line.x, line.y);
                boolean full = isFull(line.series);
                if (!full) {
                    DrawerHelper.drawBorder(graphics, at.x - 2, at.y - 2, 4, 4, SELECTED, 1);
                }
                text = full ? I18n.get("ldlib.gui.curve.full", maxKeys) : "+ " + readout.apply(line.x, line.y);
            }
        }
        if (text == null) return;
        float wide = LDLibFonts.font().width(text) * 0.8f, x = drag == Drag.NONE ? mx : mouseX, y = drag == Drag.NONE ? my : mouseY;
        float left = x + 8 + wide > getContentX() + getContentWidth() ? x - 8 - wide : x + 8;
        float top = Math.clamp(y - 12, getContentY() + 1, Math.max(getContentY() + 1, getContentY() + getContentHeight() - 11));
        graphics.flush();
        DrawerHelper.drawSolidRect(graphics, left - 2, top - 1, wide + 4, 10, 0xe0000000);
        DrawerHelper.drawText(graphics, text, left, top + 0.5f, 0.8f, 0xffffffff);
    }
}
