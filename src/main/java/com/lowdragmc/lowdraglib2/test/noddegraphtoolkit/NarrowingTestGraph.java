package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import org.jetbrains.annotations.Nullable;

/** A {@link TestGraph} whose model carries any number over to a port that became a float or any number. */
public class NarrowingTestGraph extends TestGraph {
    @Override
    protected CustomGraphModelImpl createGraphModel() {
        return new CustomGraphModelImpl(this) {
            @Override
            public @Nullable Object adaptConstantValue(@Nullable Object value, TypeHandle dataTypeHandle) {
                if (!(value instanceof Number n)) return null;
                var type = dataTypeHandle.resolve();
                if (type == Float.class) return n.floatValue();
                return type == Number.class ? n : null;
            }
        };
    }
}
