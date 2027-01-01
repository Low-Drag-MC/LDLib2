package com.lowdragmc.lowdraglib2.gui.ui.utils;

import com.lowdragmc.lowdraglib2.configurator.EditAction;
import com.lowdragmc.lowdraglib2.configurator.SerializableRecordAction;
import net.minecraft.network.chat.Component;

import net.neoforged.neoforge.common.util.ValueIOSerializable;
import org.jetbrains.annotations.Nullable;

public interface IHistoryStack {
    /** @param attached whether it is taken back, and comes back, together with the entry before it */
    record HistoryItem(Component name, EditAction action, @Nullable Object source, boolean attached) {
        public HistoryItem(Component name, EditAction action, @Nullable Object source) {
            this(name, action, source, false);
        }
    }

    default <T extends ValueIOSerializable> SerializableRecordAction<T> recordSerializableObject(Component name, T object) {
        return recordSerializableObject(name, object, null);
    }

    default <T extends ValueIOSerializable> SerializableRecordAction<T> recordSerializableObject(Component name, T object, @Nullable Object source) {
        var recordAction = SerializableRecordAction.of(object);
        pushHistory(name, recordAction, source, false);
        return recordAction;
    }

    default void pushHistory(Component name, EditAction action) {
        pushHistory(name, action, null, true);
    }

    default void pushHistory(Component name, EditAction action, boolean execute) {
        pushHistory(name, action, null, execute);
    }

    void pushHistory(Component name, EditAction action, @Nullable Object source, boolean execute);

    void undo();

    void redo();

    void jumpToHistory(HistoryItem historyItem);
}
