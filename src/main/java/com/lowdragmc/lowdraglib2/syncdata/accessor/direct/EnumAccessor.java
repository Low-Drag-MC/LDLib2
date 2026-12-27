package com.lowdragmc.lowdraglib2.syncdata.accessor.direct;

import com.lowdragmc.lowdraglib2.syncdata.accessor.IMarkFunction;
import com.lowdragmc.lowdraglib2.syncdata.field.ManagedKey;
import com.lowdragmc.lowdraglib2.syncdata.var.FieldVar;
import com.lowdragmc.lowdraglib2.syncdata.ref.DirectRef;
import com.lowdragmc.lowdraglib2.syncdata.var.IVar;
import com.lowdragmc.lowdraglib2.syncdata.ref.UniqueDirectRef;
import com.mojang.serialization.DynamicOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

public class EnumAccessor implements IDirectAccessor<Enum<?>>, IMarkFunction.LAZY<Enum<?>> {
    private static final ClassValue<Map<String, Enum<?>>> CONSTANTS_BY_NAME = new ClassValue<>() {
        @Override
        protected Map<String, Enum<?>> computeValue(Class<?> type) {
            var constants = new HashMap<String, Enum<?>>();
            for (var constant : type.getEnumConstants()) {
                var value = (Enum<?>) constant;
                constants.put(getEnumName(value), value);
            }
            return constants;
        }
    };

    public static Enum<?> getEnum(Class<Enum<?>> type, String name) {
        return CONSTANTS_BY_NAME.get(type).get(name);
    }

    public static Enum<?> getEnum(Class<Enum<?>> type, int ordinal) {
        var values = type.getEnumConstants();
        if (ordinal < 0 || ordinal >= values.length) {
            throw new IllegalArgumentException("Invalid ordinal for enum type " + type.getName() + ": " + ordinal);
        }
        return values[ordinal];
    }

    public static String getEnumName(Enum<?> enumValue) {
        if (enumValue instanceof StringRepresentable provider) {
            return provider.getSerializedName();
        } else {
            return enumValue.name();
        }
    }

    @Override
    public boolean test(Class<?> type) {
        return type.isEnum();
    }

    @Override
    public <T> T readDirectVar(DynamicOps<T> op, IVar<Enum<?>> var) {
        return op.createString(getEnumName(var.value()));
    }

    @Override
    public <T> void writeDirectVar(DynamicOps<T> op, IVar<Enum<?>> var, T payload) {
        var.set(getEnum(var.getType(), op.getStringValue(payload).getOrThrow()));
    }

    @Override
    public void readDirectVarToStream(RegistryFriendlyByteBuf buffer, IVar<Enum<?>> var) {
        buffer.writeVarInt(var.value().ordinal());
    }

    @Override
    public void writeDirectVarFromStream(RegistryFriendlyByteBuf buffer, IVar<Enum<?>> var) {
        var.set(var.getType().getEnumConstants()[buffer.readVarInt()]);
    }

    @Override
    public DirectRef<Enum<?>> createDirectRef(ManagedKey managedKey, IVar<Enum<?>> var) {
        return new UniqueDirectRef<>(var, managedKey, this);
    }

    @Override
    public IVar<Enum<?>> createDirectVar(ManagedKey managedKey, @NotNull Object holder) {
        return FieldVar.of(managedKey, holder);
    }

}
