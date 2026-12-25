package com.lowdragmc.lowdraglib2.syncdata.ref;

import com.lowdragmc.lowdraglib2.syncdata.accessor.readonly.IReadOnlyAccessor;
import com.lowdragmc.lowdraglib2.syncdata.field.ManagedKey;
import com.lowdragmc.lowdraglib2.syncdata.var.ReadOnlyVar;

/**
 * Saves and loads a read only value like {@link ReadOnlyRef}, but keeps no mark of it and so never notices a change.
 */
public final class UntrackedReadOnlyRef<TYPE> extends ReadOnlyManagedRef<TYPE> {

    public UntrackedReadOnlyRef(ReadOnlyVar<TYPE> field, ManagedKey key, IReadOnlyAccessor<TYPE> accessor) {
        super(field, key, accessor);
    }

    @Override
    public void readOnlyUpdate() {
    }
}
