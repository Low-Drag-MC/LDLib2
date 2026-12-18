package com.lowdragmc.lowdraglib2.nodegraphtookit.model.constant;

import com.lowdragmc.lowdraglib2.nodegraphtookit.model.node.PortModel;
import lombok.Getter;
import lombok.Setter;

import java.lang.reflect.Type;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class SubPortCustomConstant extends Constant {
    public final PortModel port;
    @Setter
    private Supplier<Object> getter;
    @Setter
    private Consumer<Object> setter;
    @Getter @Setter
    private Object defaultValue;


    public SubPortCustomConstant(PortModel portModel, Supplier<Object> getter, Consumer<Object> setter) {
        setOwner(portModel);
        this.port = portModel;
        this.getter = getter;
        this.setter = setter;
    }

    @Override
    public Object getValue() {
        return getter.get();
    }

    @Override
    public void setValue(Object value) {
        setter.accept(value);
    }

    @Override
    public Type getType() {
        return port.getDataType();
    }

    /**
     * The copy holds its own value, as {@link TypeConstant#copy()} does. Sharing the getter / setter would make
     * every write to it, starting with {@code init}'s default, land in the original's field.
     */
    @Override
    public Constant copy() {
        var held = new Object[1];
        var copy = new SubPortCustomConstant(port, () -> held[0], value -> held[0] = value);
        copy.init(typeHandle);
        held[0] = getValue();
        copy.defaultValue = defaultValue;
        copy.customCodec = customCodec;
        copy.serializationEnabled = serializationEnabled;
        return copy;
    }
}
