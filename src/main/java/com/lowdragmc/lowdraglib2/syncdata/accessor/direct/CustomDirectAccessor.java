package com.lowdragmc.lowdraglib2.syncdata.accessor.direct;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.syncdata.accessor.IMarkFunction;
import com.lowdragmc.lowdraglib2.syncdata.mark.MarkStrategies;
import com.lowdragmc.lowdraglib2.syncdata.field.ManagedKey;
import com.lowdragmc.lowdraglib2.syncdata.ref.DirectRef;
import com.lowdragmc.lowdraglib2.syncdata.ref.IRef;
import com.lowdragmc.lowdraglib2.syncdata.ref.MutableDirectRef;
import com.lowdragmc.lowdraglib2.syncdata.ref.UniqueDirectRef;
import com.lowdragmc.lowdraglib2.syncdata.var.FieldVar;
import com.lowdragmc.lowdraglib2.syncdata.var.IVar;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JavaOps;
import lombok.Getter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;

@Getter
public class CustomDirectAccessor<TYPE> implements IDirectAccessor<TYPE>, IMarkFunction<TYPE, Object> {
    private final Class<TYPE> type;
    private final boolean supportChildClass;
    private final Codec<TYPE> codec;
    private final StreamCodec<? super RegistryFriendlyByteBuf, TYPE> streamCodec;
    @Nullable
    private final IMarkFunction markFunction;

    protected CustomDirectAccessor(Class<TYPE> type, boolean supportChildClass,
                                   Codec<TYPE> codec, StreamCodec<? super RegistryFriendlyByteBuf, TYPE> streamCodec,
                                   @Nullable IMarkFunction<TYPE, ?> markFunction) {
        this.type = type;
        this.supportChildClass = supportChildClass;
        this.codec = codec;
        this.streamCodec = streamCodec;
        this.markFunction = markFunction;
    }

    public static <TYPE> Builder<TYPE> builder(Class<TYPE> type, boolean supportChildClass) {
        return new Builder<>(type, supportChildClass);
    }

    public static <TYPE> Builder<TYPE> builder(Class<TYPE> type) {
        return builder(type, false);
    }

    @Override
    public boolean test(Class<?> type) {
        return supportChildClass ? this.type.isAssignableFrom(type) : this.type == type;
    }

    @Override
    public <T> T readDirectVar(DynamicOps<T> op, IVar<TYPE> var) {
        return codec.encodeStart(op, var.value()).getOrThrow();
    }

    @Override
    public <T> void writeDirectVar(DynamicOps<T> op, IVar<TYPE> var, T payload) {
        var.set(codec.parse(op, payload).getOrThrow());
    }

    @Override
    public void readDirectVarToStream(RegistryFriendlyByteBuf buffer, IVar<TYPE> var) {
        streamCodec.encode(buffer, var.value());
    }

    @Override
    public void writeDirectVarFromStream(RegistryFriendlyByteBuf buffer, IVar<TYPE> var) {
        var.set(streamCodec.decode(buffer));
    }

    @Override
    public DirectRef<TYPE> createDirectRef(ManagedKey managedKey, IVar<TYPE> var) {
        if (markFunction == null) {
            return new UniqueDirectRef<>(var, managedKey, this);
        }
        return new MutableDirectRef<>(var, managedKey, this);
    }

    @Override
    public IRef<TYPE> createUntrackedRef(ManagedKey managedKey, @NotNull Object holder) {
        // a subclass may have refs of its own
        if (getClass() != CustomDirectAccessor.class) return createRef(managedKey, holder);
        return new UniqueDirectRef<>(createDirectVar(managedKey, holder), managedKey, this);
    }

    @Override
    public IVar<TYPE> createDirectVar(ManagedKey managedKey, @NotNull Object holder) {
        return FieldVar.of(managedKey, holder);
    }

    @Override
    public @NotNull Object obtainManagedMark(@NotNull TYPE value) {
        return markFunction == null ? IMarkFunction.lazy().obtainManagedMark(value) : markFunction.obtainManagedMark(value);
    }

    @Override
    public boolean areDifferent(@NotNull Object managedMark, @NotNull TYPE value) {
        return markFunction == null ? IMarkFunction.lazy().areDifferent(managedMark, value) : markFunction.areDifferent(managedMark, value);
    }

    @Override
    public Object updateMark(@NotNull Object managedMark, @NotNull TYPE value) {
        // a subclass may override areDifferent or obtainManagedMark, which the default goes through
        if (getClass() != CustomDirectAccessor.class) return IMarkFunction.super.updateMark(managedMark, value);
        return markFunction == null ? IMarkFunction.lazy().updateMark(managedMark, value) : markFunction.updateMark(managedMark, value);
    }

    private record CodecMark<T>(Codec<T> codec) implements IMarkFunction<T, Object> {
        // JavaOps encodes empty values as null, which updateMark returns for "unchanged"
        private static final Object EMPTY = new Object();

        private Object encode(T value) {
            var encoded = codec.encodeStart(Platform.getFrozenRegistry().createSerializationContext(JavaOps.INSTANCE), value).getOrThrow();
            return encoded == null ? EMPTY : encoded;
        }

        @Override
        public @NotNull Object obtainManagedMark(@NotNull T value) {
            return encode(value);
        }

        @Override
        public boolean areDifferent(@NotNull Object managedMark, @NotNull T value) {
            return !Objects.equals(managedMark, encode(value));
        }

        @Override
        public Object updateMark(@NotNull Object managedMark, @NotNull T value) {
            var mark = encode(value);
            return Objects.equals(managedMark, mark) ? null : mark;
        }
    }

    public static class Builder<TYPE> {
        private final Class<TYPE> type;
        private final boolean supportChildClass;
        private Codec<TYPE> codec;
        private StreamCodec<? super RegistryFriendlyByteBuf, TYPE> streamCodec;
        private @Nullable IMarkFunction<TYPE, ?> markFunction;
        private boolean codecMark;

        protected Builder(Class<TYPE> type, boolean supportChildClass) {
            this.type = type;
            this.supportChildClass = supportChildClass;
        }

        public Builder<TYPE> codec(Codec<TYPE> codec) {
            this.codec = codec;
            return this;
        }

        public Builder<TYPE> streamCodec(StreamCodec<? super RegistryFriendlyByteBuf, TYPE> streamCodec) {
            this.streamCodec = streamCodec;
            return this;
        }

        /**
         * Use the codec to mark the value. This will use the {@link JavaOps} to generate the mark, unless the value's
         * class has a {@link MarkStrategies strategy} registered, which is used instead.
         */
        public Builder<TYPE> codecMark() {
            this.markFunction = null;
            this.codecMark = true;
            return this;
        }

        /**
         * Copy the mark from the value.
         * This will use the {@link Objects#equals(Object, Object)} to compare the mark.
         * Make sure the object supports {@link Object#equals(Object)}.
         * @param managedMarkFunction the function to get the mark from the value.
         */
        public Builder<TYPE> copyMark(Function<TYPE, TYPE> managedMarkFunction) {
            this.markFunction = new IMarkFunction.Simple<>(managedMarkFunction, (a, b) -> !Objects.equals(a, b));
            this.codecMark = false;
            return this;
        }

        /**
         * Custom mark function. This will use the given function to get and compare marks.
         * @param managedMarkFunction the function to get the mark from the value.
         * @param areEqualFunction the function to compare the mark with the value.
         * @param <MARK> the type of the mark.
         */
        public <MARK> Builder<TYPE> customMark(Function<TYPE, MARK> managedMarkFunction, BiPredicate<MARK, TYPE> areEqualFunction) {
            this.markFunction = new IMarkFunction.Simple<>(managedMarkFunction, (a, b) -> !areEqualFunction.test(a, b));
            this.codecMark = false;
            return this;
        }

        public CustomDirectAccessor<TYPE> build() {
            Objects.requireNonNull(codec, "Codec is not set");
            return new CustomDirectAccessor<>(type, supportChildClass, codec,
                    Objects.requireNonNull(streamCodec, "Stream codec is not set"),
                    codecMark ? MarkStrategies.orElse(new CodecMark<>(codec)) : markFunction);
        }
    }
}
