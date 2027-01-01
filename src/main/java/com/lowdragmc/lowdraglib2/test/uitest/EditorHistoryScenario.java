package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.editor.ui.view.HistoryView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventDispatcher;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.ArrayList;
import java.util.List;

/** What is attached to an entry of an editor's history is one step with it. */
@LDLRegisterClient(name = "editor_history", group = "ldlib2", registry = UIScenario.REGISTRY,
        environment = RegistrationEnvironment.DEV_ONLY)
public class EditorHistoryScenario implements UIScenario {
    @Override
    public void define(ScenarioBuilder s) {
        s.step("undo and redo", ctx -> {
            var done = new ArrayList<String>();
            var history = new TestEditor().historyView;
            push(history, done, "opened");
            push(history, done, "added");
            history.attach(() -> {
                push(history, done, "selected");
                push(history, done, "inspected");
            });
            push(history, done, "moved");
            holds(ctx, "all of it", done, "opened", "added", "selected", "inspected", "moved");
            history.undo();
            holds(ctx, "not moved", done, "opened", "added", "selected", "inspected");
            history.undo();
            holds(ctx, "not added", done, "opened");
            history.undo();
            holds(ctx, "the first one stays", done, "opened");
            history.redo();
            holds(ctx, "added again", done, "opened", "added", "selected", "inspected");
            history.redo();
            holds(ctx, "moved again", done, "opened", "added", "selected", "inspected", "moved");

            history.jumpToHistory(history.getUndoStack().get(1));
            holds(ctx, "picked in the list", done, "opened", "added");
            history.redo();
            holds(ctx, "what is attached comes back", done, "opened", "added", "selected", "inspected");
            history.jumpToHistory(history.getUndoStack().get(2));
            history.undo();
            holds(ctx, "from between them", done, "opened");

            history.clearHistory();
            done.clear();
            history.attach(() -> push(history, done, "alone"));
            push(history, done, "next");
            history.undo();
            holds(ctx, "nothing to be attached to", done, "alone");
        });
        s.step("a change that is taken back ends there", ctx -> {
            var editor = new TestEditor();
            var number = new Number();
            editor.historyView.recordSerializableObject(Component.literal("opened"), number);
            set(editor, number, 5);
            press(editor);
            set(editor, number, 6);
            set(editor, number, 5);
            set(editor, number, 7);
            editor.historyView.undo();
            ctx.check("undone", number.value == 5, 5, number.value);
            editor.historyView.undo();
            ctx.check("undone twice", number.value == 0, 0, number.value);
        });
    }

    private static final class Number implements INBTSerializable<IntTag> {
        private int value;

        @Override
        public IntTag serializeNBT(HolderLookup.Provider provider) {
            return IntTag.valueOf(value);
        }

        @Override
        public void deserializeNBT(HolderLookup.Provider provider, IntTag tag) {
            value = tag.getAsInt();
        }
    }

    private static void set(TestEditor editor, Number number, int value) {
        number.value = value;
        editor.historyView.recordSerializableObject(Component.literal("changed"), number, "number");
    }

    private static void press(TestEditor editor) {
        var event = UIEvent.create(UIEvents.MOUSE_DOWN);
        event.target = editor;
        UIEventDispatcher.dispatchEvent(event);
    }

    private static void push(HistoryView history, List<String> done, String what) {
        history.pushHistory(Component.literal(what), EditAction.of(() -> done.add(what), done::removeLast));
    }

    private static void holds(TestContext ctx, String when, List<String> done, String... expected) {
        ctx.check(when, done.equals(List.of(expected)), List.of(expected), List.copyOf(done));
    }
}
