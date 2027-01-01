package com.lowdragmc.lowdraglib2.editor.ui.view;

import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.configurator.SerializableRecordAction;
import com.lowdragmc.lowdraglib2.editor.ui.Editor;
import com.lowdragmc.lowdraglib2.editor.ui.View;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.utils.IHistoryStack;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.network.chat.Component;

import org.jetbrains.annotations.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Stack;

public class HistoryView extends View implements IHistoryStack {
    public static final int MAX_HISTORY_COUNT = 20;

    public final ScrollerView scrollerView = new ScrollerView();
    public final Editor editor;

    @Getter
    @Setter
    private int maxHistoryCount = MAX_HISTORY_COUNT;
    // runtime
    @Getter
    private final Stack<HistoryItem> undoStack = new Stack<>();
    @Getter
    private final Stack<HistoryItem> redoStack = new Stack<>();
    @Nullable
    @Getter
    private HistoryItem currentHistory;
    private final Map<HistoryItem, UIElement> historyUIs = new HashMap<>();
    /**
     * Whether the next push may merge into the newest entry. Pushes of the same source and name merge only within one
     * gesture, such as one drag of a number: a mouse press in the editor, an undo or a redo starts the next one, so
     * two separate edits of the same row stay two entries.
     */
    private boolean mergeable;
    private boolean attaching;

    public HistoryView(Editor editor) {
        super("editor.view.history", Icons.HISTORY);
        this.editor = editor;
        scrollerView.layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        });
        scrollerView.viewPort.layout(layout -> {
            layout.paddingAll(1);
        }).style(style -> style.backgroundTexture(IGuiTexture.EMPTY));;
        scrollerView.viewContainer.layout(layout -> {
            layout.gapAll(1);
        });
        addChild(scrollerView);

        // history may be invisible
        editor.addEventListener(UIEvents.VALIDATE_COMMAND, this::onValidateCommand);
        editor.addEventListener(UIEvents.EXECUTE_COMMAND, this::onExecuteCommand);
        editor.addEventListener(UIEvents.MOUSE_DOWN, event -> mergeable = false, true);
    }

    protected void onValidateCommand(UIEvent event) {
        if (CommandEvents.REDO.equals(event.command) && !redoStack.isEmpty()) {
            event.stopPropagation();
        }
        if (CommandEvents.UNDO.equals(event.command) && !undoStack.isEmpty()) {
            event.stopPropagation();
        }
    }

    protected void onExecuteCommand(UIEvent event) {
        if (CommandEvents.REDO.equals(event.command) && !redoStack.isEmpty()) {
            event.stopPropagation();
            redo();
        }
        if (CommandEvents.UNDO.equals(event.command) && !undoStack.isEmpty()) {
            event.stopPropagation();
            undo();
        }
    }

    private void checkStackSize() {
        checkStackSize(undoStack);
        checkStackSize(redoStack);
    }

    private void checkStackSize(Stack<HistoryItem> stack) {
        if (stack.size() > maxHistoryCount) {
            // Remove only the excess items
            var toRemove = stack.subList(0, stack.size() - maxHistoryCount);
            for (HistoryItem historyItem : toRemove) {
                var ui = historyUIs.get(historyItem);
                if (ui != null) {
                    scrollerView.removeScrollViewChild(ui);
                }
                historyUIs.remove(historyItem);
            }
            toRemove.clear();
        }
    }

    public void clearHistory() {
        undoStack.clear();
        redoStack.clear();
        currentHistory = null;
        mergeable = false;
        scrollerView.clearAllScrollViewChildren();
        historyUIs.clear();
    }

    /**
     * Drops everything that could be redone — for a snapshot record whose restore replaced the objects
     * the entries after it act on, so redoing them would change nothing that is still shown.
     */
    public void clearRedo() {
        for (HistoryItem historyItem : redoStack) {
            var ui = historyUIs.remove(historyItem);
            if (ui != null) {
                scrollerView.viewContainer.removeChild(ui);
            }
        }
        redoStack.clear();
    }

    /**
     * What {@code pushes} adds to the history is one step with the newest entry there is, for those who undo and redo:
     * that something new is selected and inspected, say.
     */
    public void attach(Runnable pushes) {
        boolean outer = attaching;
        attaching = currentHistory != null;
        try {
            pushes.run();
        } finally {
            attaching = outer;
        }
    }

    public void pushHistory(Component name, EditAction action) {
        pushHistory(name, action, null, true);
    }

    public void pushHistory(Component name, EditAction action, boolean execute) {
        pushHistory(name, action, null, execute);
    }

    public void pushHistory(Component name, EditAction action, @Nullable Object source, boolean execute) {
        if (execute) {
            action.execute();
        }
        boolean reuse = false;
        if (currentHistory != null) {
            if (!undoStack.isEmpty()) {
                var popped = undoStack.pop();
                if (mergeable && popped.source() != null && popped.source().equals(source) && popped.name().equals(name)) {
                    // merge action here
                    if (popped.action() instanceof SerializableRecordAction<?> serializableRecord) {
                        serializableRecord.updateSnapshot();
                        if (!undoStack.isEmpty() && serializableRecord.isSameAs(undoStack.peek().action())) {
                            // taken back within the same gesture
                            var takenBack = historyUIs.remove(popped);
                            if (takenBack != null) scrollerView.viewContainer.removeChild(takenBack);
                            currentHistory = undoStack.peek();
                            var ui = historyUIs.get(currentHistory);
                            if (ui != null) ui.style(style -> style.overlayTexture(ColorPattern.T_BLUE.rectTexture()));
                            clearRedo();
                            mergeable = false;
                            return;
                        }
                    } else {
                        popped = new HistoryItem(name, action.mergeExecuteAfter(popped.action()), source, popped.attached());
                    }
                    reuse = true;
                }
                undoStack.push(popped);
            }
            for (HistoryItem historyItem : redoStack) {
                var ui = historyUIs.get(historyItem);
                if (ui != null) {
                    scrollerView.viewContainer.removeChild(ui);
                }
                historyUIs.remove(historyItem);
            }
            redoStack.clear();
        }
        HistoryItem newHistory;
        if (reuse) {
            var ui = historyUIs.remove(currentHistory);
            if (ui != null) {
                scrollerView.viewContainer.removeChild(ui);
            }
            newHistory = undoStack.peek();
            currentHistory = newHistory;
        } else {
            if (currentHistory != null) {
                var ui = historyUIs.get(currentHistory);
                if (ui != null) {
                    ui.style(style -> style.overlayTexture(IGuiTexture.EMPTY));
                }
            }
            newHistory = new HistoryItem(name, action, source, attaching);
            currentHistory = newHistory;
            undoStack.push(currentHistory);
        }
        // update ui
        var ui = new Label().setText(name).textStyle(style -> {
            style.textAlignVertical(Vertical.CENTER);
            style.textWrap(TextWrap.HOVER_ROLL);
        }).layout(layout -> {
            layout.widthPercent(100);
        }).style(style -> {
            style.overlayTexture(ColorPattern.T_BLUE.rectTexture());
        }).addEventListener(UIEvents.MOUSE_DOWN, e -> {
            jumpToHistory(newHistory);
        });
        historyUIs.put(newHistory, ui);
        scrollerView.addScrollViewChild(ui);
        checkStackSize();
        mergeable = true;
    }

    public void undo() {
        int step = undoStack.size() - 1;
        while (step > 0 && undoStack.get(step).attached()) step--;
        if (step > 0) jumpToHistory(undoStack.get(step - 1));
    }

    public void redo() {
        if (redoStack.isEmpty()) return;
        int step = redoStack.size() - 1;
        while (step > 0 && redoStack.get(step - 1).attached()) step--;
        jumpToHistory(redoStack.get(step));
    }

    public void jumpToHistory(HistoryItem historyItem) {
        if (currentHistory == historyItem) return;
        mergeable = false;
        if (currentHistory != null) {
            var ui = historyUIs.get(currentHistory);
            if (ui != null) {
                ui.style(style -> style.overlayTexture(IGuiTexture.EMPTY));
            }
        }
        if (undoStack.contains(historyItem)) {
            while(undoStack.peek() != historyItem) {
                var popped = undoStack.pop();
                popped.action().undo();
                redoStack.push(popped);
            }
            currentHistory = undoStack.peek();
            if (currentHistory.action() instanceof SerializableRecordAction<?> serializableRecord) {
                serializableRecord.execute();
            }
        } else if (redoStack.contains(historyItem)) {
            while (redoStack.peek() != historyItem) {
                var popped = redoStack.pop();
                popped.action().execute();
                undoStack.push(popped);
            }
            currentHistory = redoStack.pop();
            currentHistory.action().execute();
            undoStack.push(currentHistory);
        }
        if (currentHistory != null) {
            var ui = historyUIs.get(currentHistory);
            if (ui != null) {
                ui.style(style -> style.overlayTexture(ColorPattern.T_BLUE.rectTexture()));
            }
        }
        checkStackSize();
    }
}
