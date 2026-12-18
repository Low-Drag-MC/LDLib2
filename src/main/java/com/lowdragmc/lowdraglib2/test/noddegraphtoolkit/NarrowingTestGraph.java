package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import org.jetbrains.annotations.Nullable;

/** A {@link TestGraph} whose model carries any number over to a port that became a float. */
public class NarrowingTestGraph extends TestGraph {
    @Override
    protected CustomGraphModelImpl createGraphModel() {
        return new CustomGraphModelImpl(this) {
            @Override
            public @Nullable Object adaptConstantValue(@Nullable Object value, TypeHandle dataTypeHandle) {
                return value instanceof Number n && dataTypeHandle.resolve() == Float.class ? n.floatValue() : null;
            }
        };
    }
}
