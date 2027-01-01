package com.lowdragmc.lowdraglib2.utils;

import com.google.common.base.Strings;
import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSetter;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.core.mixins.accessor.DelegatingOpsAccessor;
import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.syncdata.ManagedFieldUtils;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.SkipPersistedValue;
import com.lowdragmc.lowdraglib2.syncdata.field.ManagedKey;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import io.netty.buffer.ByteBuf;
import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.*;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.jetbrains.annotations.Nullable;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * This is a tool class to serialize and deserialize the object fields with {@link Persisted} or {@link Configurable} annotation.
 */
@UtilityClass
public final class PersistedParser {

    /** A field its class saves. */
    @RequiredArgsConstructor
    private static final class PersistedField {
        private final Field field;
        private final String key;
        /** Whether its value is saved field by field, or by itself when it is {@link ValueIOSerializable}. */
        private final boolean sub;
        private final boolean flat;
        @Nullable
        private volatile ManagedKey managedKey;

        /**
         * What a value that is not {@link #sub} is saved through. Made when first needed: it resolves the field's
         * generic type, which one side may not have for a field it never saves.
         */
        private ManagedKey managedKey() {
            var key = managedKey;
            if (key == null) {
                managedKey = key = ManagedFieldUtils.createKey(field);
            }
            return key;
        }
    }

    private static boolean isNbt(DynamicOps<?> ops) {
        return ops == NbtOps.INSTANCE || ops instanceof DelegatingOpsAccessor<?> accessor && accessor.getDelegate() == NbtOps.INSTANCE;
    }

    /**
     * What each class saves, its superclass's fields before its own. A class is looked through once: looking its
     * annotations up again for every object is a good part of what reading one costs. An annotation changed by a plain
     * hot swap is seen after a restart.
     */
    private static final ClassValue<List<PersistedField>> FIELDS = new ClassValue<>() {
        @Override
        protected List<PersistedField> computeValue(Class<?> type) {
            var superclass = type.getSuperclass();
            var inherited = superclass == null ? List.<PersistedField>of() : get(superclass);
            var fields = new ArrayList<>(inherited);
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                var key = persistedKey(field);
                if (key == null) {
                    continue;
                }
                field.setAccessible(true);
                fields.add(new PersistedField(field, key, isPersistedSub(field), isPersistedFlat(field)));
            }
            return fields.size() == inherited.size() ? inherited : List.copyOf(fields);
        }
    };

    /**
     * Whether this thread is asking an object for its additional data. That is copied as a whole, so what is saved in
     * the course of it is not copied at every level it is nested in.
     */
    private static final ThreadLocal<Boolean> IN_ADDITIONAL = ThreadLocal.withInitial(() -> false);

    private static final ClassValue<Map<String, Method>> SETTERS = methodsByField(ConfigSetter.class, ConfigSetter::field);
    private static final ClassValue<Map<String, Method>> SKIPS = methodsByField(SkipPersistedValue.class, SkipPersistedValue::field);

    /**
     * Each class's methods with the annotation, by the name of the field it gives; the most derived one of each. Apart
     * from {@link #FIELDS}: looking through the methods loads the types they name, which a server that only writes the
     * fields may not have.
     */
    private static <A extends Annotation> ClassValue<Map<String, Method>> methodsByField(Class<A> annotation, Function<A, String> field) {
        return new ClassValue<>() {
            @Override
            protected Map<String, Method> computeValue(Class<?> type) {
                var superclass = type.getSuperclass();
                var inherited = superclass == null ? Map.<String, Method>of() : get(superclass);
                var methods = new HashMap<String, Method>();
                for (Method method : type.getDeclaredMethods()) {
                    if (method.isAnnotationPresent(annotation)) {
                        method.setAccessible(true);
                        methods.putIfAbsent(field.apply(method.getAnnotation(annotation)), method);
                    }
                }
                if (methods.isEmpty()) {
                    return inherited;
                }
                inherited.forEach(methods::putIfAbsent);
                return Map.copyOf(methods);
            }
        };
    }

    /**
     * The key {@code field} is saved under, or null when it is not saved at all — the rule the
     * serializer below follows, in one place: {@link Configurable#key()} or {@link Persisted#key()}
     * when given, the field's name otherwise, and nothing for a {@link Configurable} field that is
     * not {@link Configurable#persisted() persisted}.
     *
     * <p>For anything that has to find a field's value in what an object saved — an editor marking a
     * row whose value differs from a template's, with the row's field in hand
     * ({@link com.lowdragmc.lowdraglib2.configurator.ui.Configurator#getSourceField()}).
     */
    @Nullable
    public static String persistedKey(Field field) {
        if (field.isAnnotationPresent(Configurable.class)) {
            Configurable configurable = field.getAnnotation(Configurable.class);
            if (!configurable.persisted()) {
                return null;
            }
            return Strings.isNullOrEmpty(configurable.key()) ? field.getName() : configurable.key();
        }
        if (field.isAnnotationPresent(Persisted.class)) {
            Persisted persisted = field.getAnnotation(Persisted.class);
            return Strings.isNullOrEmpty(persisted.key()) ? field.getName() : persisted.key();
        }
        return null;
    }

    private static boolean isPersistedSub(Field field) {
        if (field.isAnnotationPresent(Configurable.class)) {
            return field.getAnnotation(Configurable.class).subConfigurable();
        }
        return field.isAnnotationPresent(Persisted.class) && field.getAnnotation(Persisted.class).subPersisted();
    }

    /**
     * Whether a saved sub-object field writes its values into its owner's rather than under its own
     * key — {@link Configurable#subFlattenPersisted()} / {@link Persisted#subFlattenPersisted()} — so
     * that a path to one of its values has no segment for it.
     */
    public static boolean isPersistedFlat(Field field) {
        if (field.isAnnotationPresent(Configurable.class)) {
            Configurable configurable = field.getAnnotation(Configurable.class);
            return configurable.subConfigurable() && configurable.subFlattenPersisted();
        }
        if (field.isAnnotationPresent(Persisted.class)) {
            Persisted persisted = field.getAnnotation(Persisted.class);
            return persisted.subPersisted() && persisted.subFlattenPersisted();
        }
        return false;
    }

    /**
     * Creates a {@link MapCodec} for a specific type utilizing the provided {@link Supplier}.
     * This method internally constructs a codec through {@link PersistedParser#createCodec(Supplier)}
     * and wraps it to assume map-based data serialization.
     *
     * @param <T> The type of the object for which the {@link MapCodec} is created.
     * @param creator The supplier used to instantiate objects of type {@code T}.
     * @return A {@link MapCodec} for the specified type.
     */
    public static <T> MapCodec<T> createMapCodec(Supplier<T> creator) {
        return MapCodec.assumeMapUnsafe(createCodec(creator));
    }

    /**
     * This method is used to create a codec for the type serialized with {@link Persisted} or {@link Configurable} annotation.
     * @param creator The supplier to create the instance of the type.
     */
    public static <T> Codec<T> createCodec(Supplier<T> creator) {
        return new Codec<>() {
            @Override
            public <T1> DataResult<Pair<T, T1>> decode(DynamicOps<T1> ops, T1 input) {
                T instance = creator.get();
                HolderLookup.Provider provider = Platform.getFrozenRegistry();
                if (ops instanceof RegistryOps<T1> registryOps) {
                    provider = CommonHooks.extractLookupProvider(registryOps);
                }
                if (instance instanceof IPersistedSerializable persistedSerializable) {
                    CompoundTag tag;
                    if (input instanceof CompoundTag compoundTag) {
                        tag = compoundTag;
                    } else {
                        tag = (CompoundTag) ops.convertMap(NbtOps.INSTANCE, input);
                    }
                    try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                        persistedSerializable.deserialize(TagValueInput.create(reporter, provider, tag));
                    }
                } else {
                    deserialize(ops, input, instance, provider);
                }
                return DataResult.success(Pair.of(instance, input));
            }

            @Override
            public <T1> DataResult<T1> encode(T input, DynamicOps<T1> ops, T1 prefix) {
                HolderLookup.Provider provider = Platform.getFrozenRegistry();
                if (ops instanceof RegistryOps<T1> registryOps) {
                    provider = CommonHooks.extractLookupProvider(registryOps);
                }
                if (input instanceof IPersistedSerializable persistedSerializable) {
                    try {
                        try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                            var valueOutput = TagValueOutput.createWithContext(reporter, provider);
                            persistedSerializable.serialize(valueOutput);
                            var tag = valueOutput.buildResult();
                            if (isNbt(ops)) {
                                return (DataResult<T1>) DataResult.success(tag);
                            }
                            return DataResult.success(NbtOps.INSTANCE.convertTo(ops, tag));
                        }
                    } catch (Exception e) {
                        return DataResult.error(e::getMessage);
                    }
                }
                return serialize(ops, input, provider);
            }

            @Override
            public String toString() {
                return "PersistedCodec";
            }
        };
    }

    /**
     * Creates a {@link StreamCodec} for serializing and deserializing objects of the specified type.
     * The provided {@link Supplier} is used to create new instances of the type during deserialization.
     * Serialization and deserialization employ internal stream operations.
     *
     * @param <T> The type of objects to be serialized and deserialized by the {@link StreamCodec}.
     * @param creator The {@link Supplier} responsible for creating new instances of the type {@code T} during deserialization.
     * @return A {@link StreamCodec} capable of handling serialization and deserialization of {@code T}-typed objects.
     */
    public static <T> StreamCodec<ByteBuf, T> createStreamCodec(Supplier<T> creator) {
        return StreamCodec.of((buf, value) -> {
            if (value instanceof IPersistedSerializable persistedSerializable) {
                persistedSerializable.writeToBuff(buf);
            } else {
                writeBuff(buf, value);
            }
        }, buf -> {
            T instance = creator.get();
            if (instance instanceof IPersistedSerializable persistedSerializable) {
                persistedSerializable.readFromBuff(buf);
            } else {
                readBuff(buf, instance);
            }
            return instance;
        });
    }

    /**
     * This method is used to serial the specific type data to the object fields with {@link Persisted} or {@link Configurable} annotation.
     */
    public static void serialize(Object object, ValueOutput output) {
        if (output instanceof TagValueOutput tagValueOutput) {
            var ops = tagValueOutput.ops;
            DataResult<Tag> dataResult;
            if (ops instanceof RegistryOps<?> registryOps && registryOps.lookupProvider instanceof RegistryOps.HolderLookupAdapter adapter) {
                dataResult = serialize(ops, object, adapter.lookupProvider);
            } else {
                dataResult = serialize(ops, object, Platform.getFrozenRegistry());
            }
            dataResult.result().ifPresent(tag -> {
                if (tag instanceof CompoundTag compoundTag) {
                    output.store(compoundTag);
                }
            });
        } else {
            output.store(serializeNBT(object, Platform.getFrozenRegistry()));
        }
    }

    /**
     * This method is used to deserialize the specific type data to the object fields with {@link Persisted} or {@link Configurable} annotation.
     */
    public static void deserialize(Object object, ValueInput input) {
        if (input instanceof TagValueInput tagValueInput) {
            var ops = tagValueInput.context.ops();
            var provider = tagValueInput.context.lookup();
            var data = tagValueInput.input;
            deserialize(ops, data, object, provider);
        } else {
            var provider = input.lookup();
            input.read(MapCodec.assumeMapUnsafe(CompoundTag.CODEC)).ifPresent(data -> {
                deserializeNBT(data, object, provider);
            });
        }
    }


    /**
     * This method is used to serial the specific type data to the object fields with {@link Persisted} or {@link Configurable} annotation.
     */
    public static CompoundTag serializeNBT(Object object, HolderLookup.Provider provider) {
        return (CompoundTag) serialize(provider.createSerializationContext(NbtOps.INSTANCE), object, provider).result().orElse(new CompoundTag());
    }

    /**
     * This method is used to deserialize the NBT data to the object fields with {@link Persisted} or {@link Configurable} annotation.
     */
    public static void deserializeNBT(CompoundTag tag, Object object, HolderLookup.Provider provider) {
        deserialize(provider.createSerializationContext(NbtOps.INSTANCE), tag, object, provider);
    }

    /**
     * This method is used to serialize the object fields with {@link Persisted} or {@link Configurable} annotation to specific type data.
     */
    public static <T> DataResult<T> serialize(DynamicOps<T> op, Object object, HolderLookup.Provider provider) {
        var builder = op.mapBuilder();
        serializeInternal(builder, op, object.getClass(), object, provider);
        return builder.build(op.empty());
    }

    /**
     * Writes an object into the provided {@link ByteBuf} for serialization.
     * This method ensures that the object is serialized using a {@link RegistryFriendlyByteBuf},
     * which handles special registries and connection types.
     */
    public static void writeBuff(ByteBuf buf, Object object) {
        var provider = buf instanceof RegistryFriendlyByteBuf registryBuf ?
                registryBuf.registryAccess() : Platform.getFrozenRegistry();
        var registryBuf = buf instanceof RegistryFriendlyByteBuf rb ?
                rb : new RegistryFriendlyByteBuf(buf, provider, ConnectionType.NEOFORGE);
        writeStreamBuffInternal(registryBuf, object.getClass(), object, provider);
    }

    /**
     * This method is used to deserialize the specific type data to the object fields with {@link Persisted} or {@link Configurable} annotation.
     */
    public static <T> void deserialize(DynamicOps<T> op, T data, Object object, HolderLookup.Provider provider) {
        op.getMap(data).ifSuccess(map -> deserializeInternal(map, op, object.getClass(), object, provider));
    }

    /**
     * Reads the serialized object data from the provided {@link ByteBuf}.
     * This method utilizes either the existing {@link RegistryFriendlyByteBuf}
     * or creates a new instance to handle registries and support specific
     * connection types. The deserialization is processed through an internal
     * utility method to populate object fields.
     */
    public static void readBuff(ByteBuf buf, Object object) {
        var provider = buf instanceof RegistryFriendlyByteBuf registryBuf ?
                registryBuf.registryAccess() : Platform.getFrozenRegistry();
        var registryBuf = buf instanceof RegistryFriendlyByteBuf rb ?
                rb : new RegistryFriendlyByteBuf(buf, provider, ConnectionType.NEOFORGE);
        readStreamBuffInternal(registryBuf, object.getClass(), object, provider);
    }

    /**
     * This method is used to serialize the object fields with {@link Persisted} or {@link Configurable} annotation to the op data.
     */
    private static <T> void serializeInternal(RecordBuilder<T> recordBuilder, DynamicOps<T> op, @Nullable Class<?> clazz, Object object, HolderLookup.Provider provider) {
        if (clazz == Object.class || clazz == null) return;

        if (object instanceof IPersistedSerializable serializable) {
            serializable.beforeSerialize();
        }

        var skips = SKIPS.get(clazz);
        for (var persisted : FIELDS.get(clazz)) {
            var field = persisted.field;
            var skipMethod = skips.get(field.getName());
            if (skipMethod != null) {
                try {
                    if (skipMethod.invoke(object, field.get(object)) instanceof Boolean skip && skip) {
                        continue;
                    }
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new RuntimeException(e);
                }
            }

            T data = null;
            if (persisted.sub) {
                // sub configurable
                try {
                    var value = field.get(object);
                    if (value != null) {
                        if (value instanceof ValueIOSerializable serializable) {
                            try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                                var output = TagValueOutput.createWithContext(reporter, provider);
                                serializable.serialize(output);
                                var subDataTag = output.buildResult();
                                var subData = isNbt(op) ?
                                        (T) subDataTag :
                                        NbtOps.INSTANCE.convertTo(op, subDataTag);
                                if (persisted.flat) {
                                    var mapResult = op.getMap(subData);
                                    if (mapResult.isSuccess()) {
                                        mapResult.getOrThrow().entries().forEachOrdered(entry ->
                                                recordBuilder.add(entry.getFirst(), entry.getSecond())
                                        );
                                    } else {
                                        data = subData;
                                    }
                                } else {
                                    data = subData;
                                }
                            }
                        } else {
                            var builder = persisted.flat ? recordBuilder : op.mapBuilder();
                            serializeInternal(builder, op, ReflectionUtils.getRawType(field.getGenericType()), value, provider);
                            if (!persisted.flat) {
                                data = builder.build(op.empty()).getOrThrow();
                            }
                        }
                    }
                } catch (IllegalAccessException ignored) {}
            } else {
                data = persisted.managedKey().createUntrackedRef(object).readPersisted(op);
            }
            if (data != null) {
                recordBuilder.add(persisted.key, data);
            }
        }

        // additional data
        if (object instanceof IPersistedSerializable serializable) {
            var within = IN_ADDITIONAL.get();
            IN_ADDITIONAL.set(true);
            Tag additional;
            try {
                additional = serializable.serializeAdditionalNBT(provider);
            } finally {
                IN_ADDITIONAL.set(within);
            }
            if (additional != null && additional != EndTag.INSTANCE) {
                recordBuilder.add("_additional", !isNbt(op) ? NbtOps.INSTANCE.convertTo(op, additional) : (T) (within ? additional : additional.copy()));
            }
            serializable.afterSerialize();
        }
    }

    /**
     * This method is used to deserialize the op data to the object fields with {@link Persisted} or {@link Configurable} annotation.
     */
    private static <T> void deserializeInternal(MapLike<T> map, DynamicOps<T> op, @Nullable Class<?> clazz, Object object, HolderLookup.Provider provider) {
        if (clazz == Object.class || clazz == null) return;

        if (object instanceof IPersistedSerializable serializable) {
            serializable.beforeDeserialize();
        }

        var setters = SETTERS.get(clazz);
        for (var persisted : FIELDS.get(clazz)) {
            var field = persisted.field;
            T data = map.get(persisted.key);
            if (persisted.sub) {
                // sub configurable
                try {
                    var value = field.get(object);
                    if (value != null) {
                        if (data != null) {
                            if (value instanceof ValueIOSerializable serializable) {
                                try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                                    if (data instanceof CompoundTag tag) {
                                        serializable.deserialize(TagValueInput.create(reporter, provider, tag));
                                    } else if (op.convertTo(NbtOps.INSTANCE, data) instanceof CompoundTag tag) {
                                        serializable.deserialize(TagValueInput.create(reporter, provider, tag));
                                    }
                                }
                            } else {
                                op.getMap(data).ifSuccess(mapData -> deserializeInternal(mapData, op,
                                        ReflectionUtils.getRawType(field.getGenericType()), value, provider));
                            }
                        } else if (persisted.flat) {
                            if (value instanceof ValueIOSerializable serializable) {
                                try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                                    if (isNbt(op)) {
                                        serializable.deserialize(TagValueInput.create(reporter, provider,
                                                (CompoundTag) op.createMap(map.entries())));
                                    } else {
                                        serializable.deserialize(TagValueInput.create(reporter, provider,
                                                (CompoundTag) op.convertTo(NbtOps.INSTANCE, op.createMap(map.entries()))));
                                    }
                                }
                            } else {
                                deserializeInternal(map, op,
                                        ReflectionUtils.getRawType(field.getGenericType()), value, provider);
                            }
                        }
                    }
                } catch (IllegalAccessException ignored) {}
            } else if (data != null) {
                persisted.managedKey().createUntrackedRef(object).writePersisted(op, data);
                callSetter(setters.get(field.getName()), field, object);
            }
        }

        // additional data
        if (object instanceof IPersistedSerializable serializable) {
            var additional = map.get("_additional");
            if (additional != null) {
                serializable.deserializeAdditionalNBT(op.convertTo(NbtOps.INSTANCE, additional), provider);
            }
            serializable.afterDeserialize();
        }
    }

    /**
     * Serializes the fields of the given object into a {@link RegistryFriendlyByteBuf} stream,
     * processing only the fields annotated with {@link Persisted} or {@link Configurable}.
     * This internal method performs recursive serialization, traversing the class hierarchy and handling special cases
     * for serializable interfaces and additional data handling.
     */
    private static void writeStreamBuffInternal(RegistryFriendlyByteBuf buf, @Nullable Class<?> clazz, Object object, HolderLookup.Provider provider) {
        if (clazz == Object.class || clazz == null) return;

        if (object instanceof IPersistedSerializable serializable) {
            serializable.beforeSerialize();
        }

        for (var persisted : FIELDS.get(clazz)) {
            if (persisted.sub) {
                try {
                    var value = persisted.field.get(object);
                    if (value != null) {
                        buf.writeBoolean(true);
                        if (value instanceof ValueIOSerializable serializable) {
                            try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                                var output = TagValueOutput.createWithContext(reporter, provider);
                                serializable.serialize(output);
                                buf.writeNbt(output.buildResult());
                            }
                        } else {
                            writeStreamBuffInternal(buf, ReflectionUtils.getRawType(persisted.field.getGenericType()), value, provider);
                        }
                    } else {
                        buf.writeBoolean(false);
                    }
                } catch (IllegalAccessException ignored) {}
            } else {
                persisted.managedKey().createRef(object).readSyncToStream(buf);
            }
        }

        if (object instanceof IPersistedSerializable serializable) {
            var additional = serializable.serializeAdditionalNBT(provider);
            if (additional != null && additional != EndTag.INSTANCE) {
                buf.writeBoolean(true);
                buf.writeNbt(additional);
            } else {
                buf.writeBoolean(false);
            }
            serializable.afterSerialize();
        }
    }

    /**
     * Deserializes the object's fields from the given {@link RegistryFriendlyByteBuf},
     * processing fields annotated with {@link Persisted} or {@link Configurable}.
     * Handles recursive deserialization across class hierarchies and manages
     * pre- and post-deserialization hooks for objects implementing {@link IPersistedSerializable}.
     * Additionally supports fields capable of serialization using {@link ValueIOSerializable}.
     */
    private static void readStreamBuffInternal(RegistryFriendlyByteBuf buf, @Nullable Class<?> clazz, Object object, HolderLookup.Provider provider) {
        if (clazz == Object.class || clazz == null) return;

        if (object instanceof IPersistedSerializable serializable) {
            serializable.beforeDeserialize();
        }

        var setters = SETTERS.get(clazz);
        for (var persisted : FIELDS.get(clazz)) {
            var field = persisted.field;
            if (persisted.sub) {
                try {
                    var value = field.get(object);
                    if (buf.readBoolean() && value != null) {
                        if (value instanceof ValueIOSerializable serializable) {
                            if (buf.readNbt(NbtAccounter.unlimitedHeap()) instanceof CompoundTag tag) {
                                try (var reporter = new ProblemReporter.ScopedCollector(LDLib2.LOGGER)) {
                                    serializable.deserialize(TagValueInput.create(reporter, provider, tag));
                                }
                            }
                        } else {
                            readStreamBuffInternal(buf, ReflectionUtils.getRawType(field.getGenericType()), value, provider);
                        }
                    }
                } catch (IllegalAccessException ignored) {}
            } else {
                persisted.managedKey().createRef(object).writeSyncFromStream(buf);
                callSetter(setters.get(field.getName()), field, object);
            }
        }

        if (object instanceof IPersistedSerializable serializable) {
            if (buf.readBoolean()) {
                var tag = buf.readNbt(NbtAccounter.unlimitedHeap());
                if (tag == null) return;
                serializable.deserializeAdditionalNBT(tag, provider);
            }
            serializable.afterDeserialize();
        }
    }

    private static void callSetter(@Nullable Method setter, Field field, Object object) {
        if (setter == null) return;
        try {
            setter.invoke(object, field.get(object));
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new RuntimeException(e);
        }
    }
}
