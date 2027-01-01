package com.lowdragmc.lowdraglib2.test.uitest;

import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.editor.ui.view.HistoryView;
import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.test.TestEditor;
import com.lowdragmc.lowdraglib2.uitest.ScenarioBuilder;
import com.lowdragmc.lowdraglib2.uitest.TestContext;
import com.lowdragmc.lowdraglib2.uitest.UIScenario;
import net.minecraft.network.chat.Component;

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
    }

    private static void push(HistoryView history, List<String> done, String what) {
        history.pushHistory(Component.literal(what), EditAction.of(() -> done.add(what), done::removeLast));
    }

    private static void holds(TestContext ctx, String when, List<String> done, String... expected) {
        ctx.check(when, done.equals(List.of(expected)), List.of(expected), List.copyOf(done));
    }
}
