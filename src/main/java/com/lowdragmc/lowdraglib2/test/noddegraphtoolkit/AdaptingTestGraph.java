package com.lowdragmc.lowdraglib2.test.noddegraphtoolkit;

import com.lowdragmc.lowdraglib2.nodegraphtookit.api.type.TypeHandle;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.CustomGraphModelImpl;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** A {@link TestGraph} whose model carries a Vector3f constant over to a port that became a Vector3d. */
public class AdaptingTestGraph extends TestGraph {
    @Override
    protected CustomGraphModelImpl createGraphModel() {
        return new CustomGraphModelImpl(this) {
            @Override
            public @Nullable Object adaptConstantValue(@Nullable Object value, TypeHandle dataTypeHandle) {
                if (value instanceof Vector3f v && dataTypeHandle.resolve() == Vector3d.class) {
                    return new Vector3d(v);
                }
                return null;
            }
        };
    }
}
