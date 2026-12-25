package com.lowdragmc.lowdraglib2.test.syncdata;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.math.HDRColor;
import com.lowdragmc.lowdraglib2.misc.FluidStorage;
import com.lowdragmc.lowdraglib2.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib2.syncdata.AccessorRegistries;
import com.lowdragmc.lowdraglib2.syncdata.IManaged;
import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.syncdata.ManagedFieldUtils;
import com.lowdragmc.lowdraglib2.syncdata.accessor.IAccessor;
import com.lowdragmc.lowdraglib2.syncdata.accessor.arraylike.CollectionAccessor;
import com.lowdragmc.lowdraglib2.syncdata.accessor.direct.CustomDirectAccessor;
import com.lowdragmc.lowdraglib2.syncdata.accessor.maplike.MapAccessor;
import com.lowdragmc.lowdraglib2.syncdata.accessor.readonly.IReadOnlyAccessor;
import com.lowdragmc.lowdraglib2.syncdata.accessor.readonly.INBTSerializableReadOnlyAccessor;
import com.lowdragmc.lowdraglib2.syncdata.annotation.ManagedCodec;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.ReadOnlyManaged;
import com.lowdragmc.lowdraglib2.syncdata.field.ManagedKey;
import com.lowdragmc.lowdraglib2.syncdata.ref.DirectRef;
import com.lowdragmc.lowdraglib2.syncdata.ref.ReadOnlyRef;
import com.lowdragmc.lowdraglib2.syncdata.ref.UniqueDirectRef;
import com.lowdragmc.lowdraglib2.syncdata.storage.FieldManagedStorage;
import com.lowdragmc.lowdraglib2.syncdata.storage.IManagedStorage;
import com.lowdragmc.lowdraglib2.syncdata.var.IVar;
import com.lowdragmc.lowdraglib2.syncdata.var.ReadOnlyVar;
import com.lowdragmc.lowdraglib2.utils.PersistedParser;
import com.lowdragmc.lowdraglib2.utils.TagBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JavaOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * {@link IAccessor#createUntrackedRef} saves and loads what {@link IAccessor#createRef} does, without the mark of the
 * value that only noticing changes needs.
 */
@GameTestHolder(LDLib2.MOD_ID)
public class UntrackedRefTest {

    public enum Mode { SLOW, FAST }

    public static class Counter implements INBTSerializable<Tag> {
        public int count;

        public Counter() {}

        public Counter(int count) {
            this.count = count;
        }

        @Override
        public Tag serializeNBT(HolderLookup.@NotNull Provider provider) {
            return IntTag.valueOf(count);
        }

        @Override
        public void deserializeNBT(HolderLookup.@NotNull Provider provider, Tag tag) {
            // from json a small number is a byte
            count = ((NumericTag) tag).getAsInt();
        }
    }

    public static class Managed implements IManaged {
        private final FieldManagedStorage storage = new FieldManagedStorage(this);
        @Persisted
        public int value;
        @Persisted
        @Nullable
        public Vector3f vector;

        @Override
        public IManagedStorage getSyncStorage() {
            return storage;
        }

        @Override
        public void notifyPersistence() {}
    }

    /** A field of each kind; a new one has nothing in those that can be null or empty. */
    public static class Everything {
        @Persisted
        public int anInt;
        @Persisted
        public long aLong;
        @Persisted
        public float aFloat;
        @Persisted
        public double aDouble;
        @Persisted
        public boolean aBoolean;
        @Persisted
        public byte aByte;
        @Persisted
        public short aShort;
        @Persisted
        public char aChar;
        @Persisted
        public Integer boxed;
        @Persisted
        public String text;
        @Persisted
        public Mode mode;
        @Persisted
        public Item item;
        @Persisted
        public BlockState state;
        @Persisted
        public UUID uuid;
        @Persisted
        public ResourceLocation location;
        @Persisted
        public Number number;
        @Persisted
        public HDRColor colour;
        @Persisted
        public Vector3f vector;
        @Persisted
        public Quaternionf rotation;
        @Persisted
        public BlockPos pos;
        @Persisted
        public ItemStack stack;
        @Persisted
        public FluidStack fluid;
        @Persisted
        public Ingredient ingredient;
        @Persisted
        public Tag tag;
        @Persisted
        public Component component;
        @Persisted
        @ManagedCodec("posCodec")
        public BlockPos coded;

        @Persisted
        public int[] ints;
        @Persisted
        public String[] texts;
        @Persisted
        public Vector3f[] vectors;
        @Persisted
        public final Counter[] counters = {new Counter(), new Counter()};

        @Persisted
        public final List<String> textList = new ArrayList<>();
        @Persisted
        public final Set<Mode> modeSet = new LinkedHashSet<>();
        @Persisted
        public final List<Vector3f> vectorList = new ArrayList<>();
        @Persisted
        public final List<Counter> counterList = new ArrayList<>();
        @Persisted
        public final List<List<Integer>> nestedList = new ArrayList<>();
        @Persisted
        public final Map<String, Integer> intMap = new LinkedHashMap<>();
        @Persisted
        public final Map<Mode, Counter> counterMap = new LinkedHashMap<>();
        @Persisted
        public final Map<String, List<String>> listMap = new LinkedHashMap<>();

        @Persisted
        public final Counter counter = new Counter();
        @Persisted
        public final ItemStackTransfer items = new ItemStackTransfer(2);
        @Persisted
        public final FluidStorage tank = new FluidStorage(1000);
        @Persisted
        public final Managed managed = new Managed();
        @Persisted
        @ReadOnlyManaged(serializeMethod = "sizeOf", deserializeMethod = "ofSize")
        public List<Counter> rebuilt;

        private static Codec<BlockPos> posCodec() {
            return Codec.LONG.xmap(BlockPos::of, BlockPos::asLong);
        }

        public Tag sizeOf(List<Counter> counters) {
            return IntTag.valueOf(counters.size());
        }

        public List<Counter> ofSize(Tag size) {
            var counters = new ArrayList<Counter>();
            for (int i = 0; i < ((NumericTag) size).getAsInt(); i++) counters.add(new Counter());
            return counters;
        }

        static Everything filled(int seed) {
            var all = new Everything();
            all.anInt = seed;
            all.aLong = -seed;
            all.aFloat = seed + 0.5f;
            all.aDouble = seed + 0.25;
            all.aBoolean = seed % 2 == 0;
            all.aByte = (byte) seed;
            all.aShort = (short) seed;
            all.aChar = (char) ('a' + seed);
            all.boxed = seed;
            all.text = "text " + seed;
            all.mode = Mode.values()[seed % 2];
            all.item = seed % 2 == 0 ? Items.APPLE : Items.STICK;
            all.state = (seed % 2 == 0 ? Blocks.STONE : Blocks.OAK_LOG).defaultBlockState();
            all.uuid = new UUID(seed, seed);
            all.location = LDLib2.id("path_" + seed);
            all.number = seed % 2 == 0 ? (Number) seed : (Number) (seed + 0.5f);
            all.colour = new HDRColor(1, 0.5f, 0.25f, 1, seed);
            all.vector = new Vector3f(seed, 2, 3);
            all.rotation = new Quaternionf().rotateY(seed);
            all.pos = new BlockPos(seed, -2, 3);
            all.stack = seed % 2 == 0 ? new ItemStack(Items.IRON_INGOT, seed) : ItemStack.EMPTY;
            all.fluid = seed % 2 == 0 ? new FluidStack(Fluids.WATER, seed) : FluidStack.EMPTY;
            all.ingredient = Ingredient.of(all.item);
            all.tag = TagBuilder.compound().add("seed", seed).build();
            all.component = Component.literal("component " + seed);
            all.coded = all.pos;
            all.ints = new int[]{seed, 2, 3};
            // a null among the elements, and another length for each seed
            all.texts = new String[seed];
            all.texts[0] = "first";
            all.vectors = new Vector3f[]{all.vector, null, new Vector3f()};
            all.counters[0].count = seed;
            for (int i = 0; i < seed; i++) {
                all.textList.add(i == 1 ? null : "text " + i);
                all.vectorList.add(new Vector3f(i));
                all.counterList.add(new Counter(i));
                all.nestedList.add(new ArrayList<>(List.of(i, seed)));
                all.intMap.put("key " + i, seed);
                all.listMap.put("key " + i, new ArrayList<>(List.of("value " + seed)));
            }
            all.modeSet.add(all.mode);
            all.counterMap.put(all.mode, new Counter(seed));
            all.counter.count = seed;
            all.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, seed));
            all.tank.fill(new FluidStack(Fluids.WATER, seed), IFluidHandler.FluidAction.EXECUTE);
            all.managed.value = seed;
            all.managed.vector = new Vector3f(seed);
            all.rebuilt = all.ofSize(IntTag.valueOf(seed));
            all.rebuilt.getFirst().count = seed;
            return all;
        }
    }

    private static final List<Supplier<Everything>> STATES =
            List.of(Everything::new, () -> Everything.filled(2), () -> Everything.filled(3));

    private static List<DynamicOps<?>> formats(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        return Stream.of(NbtOps.INSTANCE, JsonOps.INSTANCE, JavaOps.INSTANCE)
                .<DynamicOps<?>>map(access::createSerializationContext).toList();
    }

    private record Loaded(@Nullable Object failure, boolean replaced, @Nullable Object savedAgain) {}

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void savesAndLoadsAsATrackedRefDoes(GameTestHelper helper) throws Exception {
        var failures = new ArrayList<String>();
        for (var field : Everything.class.getDeclaredFields()) {
            if (!field.isAnnotationPresent(Persisted.class)) continue;
            for (var format : formats(helper)) {
                compare(field, format, failures);
            }
        }
        report(helper, failures);
    }

    private static <T> void compare(Field field, DynamicOps<T> op, List<String> failures) throws Exception {
        var key = ManagedFieldUtils.createKey(field);
        for (var source : STATES) {
            var saved = key.createRef(source.get()).readPersisted(op);
            var untracked = key.createUntrackedRef(source.get()).readPersisted(op);
            if (!Objects.equals(saved, untracked)) {
                failures.add(field.getName() + " in " + op + " saved " + untracked + ", tracked " + saved);
            }
            for (var target : STATES) {
                var expected = load(key, target.get(), op, saved, false);
                var loaded = load(key, target.get(), op, saved, true);
                if (!loaded.equals(expected)) {
                    failures.add(field.getName() + " in " + op + " loaded " + loaded + ", tracked " + expected);
                }
                if (!Objects.equals(loaded.savedAgain, saved)) {
                    failures.add(field.getName() + " in " + op + " loaded " + loaded + " from " + saved);
                }
            }
        }
    }

    private static <T> Loaded load(ManagedKey key, Everything into, DynamicOps<T> op, T saved, boolean untracked) throws Exception {
        var before = key.getRawField().get(into);
        try {
            (untracked ? key.createUntrackedRef(into) : key.createRef(into)).writePersisted(op, saved);
        } catch (Exception e) {
            return new Loaded(e.getClass(), false, null);
        }
        return new Loaded(null, key.getRawField().get(into) != before, key.createRef(into).readPersisted(op));
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void everyKindOfFieldSurvivesTheParser(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var failures = new ArrayList<String>();
        for (var format : formats(helper)) {
            for (var source : STATES) {
                for (var target : STATES) {
                    roundTrip(format, source.get(), target.get(), access, failures);
                }
            }
        }
        report(helper, failures);
    }

    private static <T> void roundTrip(DynamicOps<T> op, Everything from, Everything into, HolderLookup.Provider access, List<String> failures) {
        var saved = PersistedParser.serialize(op, from, access).getOrThrow();
        PersistedParser.deserialize(op, saved, into, access);
        var again = PersistedParser.serialize(op, into, access).getOrThrow();
        if (!again.equals(saved)) failures.add("loaded " + again + " from " + saved);
    }

    public static class Node implements IPersistedSerializable {
        private int saves;
        @Persisted
        public int value;
        @Persisted
        public final List<Node> children = new ArrayList<>();
        @Persisted
        public final Map<String, Node> named = new LinkedHashMap<>();

        static Node chain(int length, int value) {
            var node = new Node();
            node.value = value;
            if (length > 1) {
                var next = chain(length - 1, value);
                if (length % 2 == 0) {
                    node.children.add(next);
                } else {
                    node.named.put("next", next);
                }
            }
            return node;
        }

        @Override
        public void beforeSerialize() {
            saves++;
        }

        List<Integer> saves() {
            var all = new ArrayList<>(List.of(saves));
            children.forEach(child -> all.addAll(child.saves()));
            named.values().forEach(child -> all.addAll(child.saves()));
            return all;
        }
    }

    public static class Counting {
        private static int encodes;
        @Persisted
        public final Node root;
        @Persisted
        @ManagedCodec("countingCodec")
        public Vector3f coded;

        Counting(int value) {
            root = Node.chain(6, value);
            coded = new Vector3f(value);
        }

        private static Codec<Vector3f> countingCodec() {
            return ExtraCodecs.VECTOR3F.xmap(vector -> vector, vector -> {
                encodes++;
                return vector;
            });
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aValueIsSavedOnceHoweverDeepItIs(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var saved = new Counting(1);
        Counting.encodes = 0;
        var tag = PersistedParser.serializeNBT(saved, access);
        check(helper, saved.root.saves().equals(List.of(1, 1, 1, 1, 1, 1)), "saved the nodes " + saved.root.saves() + " times");
        check(helper, Counting.encodes == 1, "encoded " + Counting.encodes + " times");

        var loaded = new Counting(2);
        Counting.encodes = 0;
        PersistedParser.deserializeNBT(tag, loaded, access);
        check(helper, loaded.root.saves().equals(List.of(0, 0, 0, 0, 0, 0)), "loading saved the nodes " + loaded.root.saves() + " times");
        check(helper, Counting.encodes == 0, "loading encoded " + Counting.encodes + " times");
        check(helper, PersistedParser.serializeNBT(loaded, access).equals(tag), "loaded another thing than " + tag);
        helper.succeed();
    }

    public static class Unsaveable {
        @Persisted
        public final Counter counter = new Counter(-1) {
            @Override
            public Tag serializeNBT(HolderLookup.@NotNull Provider provider) {
                if (count < 0) throw new IllegalStateException("no count yet");
                return super.serializeNBT(provider);
            }
        };
        @Persisted
        @ManagedCodec("levelCodec")
        public int level;

        private static Codec<Integer> levelCodec() {
            return Codec.intRange(1, 10);
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void loadsOverAValueThatCannotBeSaved(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var loaded = new Unsaveable();
        PersistedParser.deserializeNBT(TagBuilder.compound().add("counter", 3).add("level", 5).build(), loaded, access);
        check(helper, loaded.counter.count == 3 && loaded.level == 5, "loaded " + loaded.counter.count + " and " + loaded.level);
        helper.succeed();
    }

    public static class WithoutCounter {
        @Persisted
        public Counter counter;
        @Persisted
        public List<String> list;
        @Persisted
        public Map<String, String> map;
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aReadOnlyFieldMustNotBeNull(GameTestHelper helper) throws Exception {
        for (var name : List.of("counter", "list", "map")) {
            var key = ManagedFieldUtils.createKey(WithoutCounter.class.getField(name));
            for (var action : List.<Runnable>of(
                    () -> key.createUntrackedRef(new WithoutCounter()).readPersisted(NbtOps.INSTANCE),
                    () -> key.createUntrackedRef(new WithoutCounter()).writePersisted(NbtOps.INSTANCE, IntTag.valueOf(1)))) {
                try {
                    action.run();
                    helper.fail(name + " was accepted");
                } catch (IllegalArgumentException e) {
                    check(helper, e.getMessage().contains(name), "does not name the field: " + e.getMessage());
                }
            }
        }
        helper.succeed();
    }

    /** Fields whose accessors make refs that save and load in their own way. */
    @SuppressWarnings("unchecked")
    public static class OwnRefs {
        private static final IAccessor<String> TEXT = (IAccessor<String>) AccessorRegistries.findByClass(String.class);
        private static final List<String> LOADED = new ArrayList<>();

        @Persisted
        @ManagedCodec("direct")
        public String direct = "";
        @Persisted
        @ManagedCodec("serializable")
        public final Counter serializable = new Counter();
        @Persisted
        @ManagedCodec("list")
        public final List<String> list = new ArrayList<>();
        @Persisted
        @ManagedCodec("map")
        public final Map<String, String> map = new LinkedHashMap<>();

        private static final class OwnRef<TYPE> extends ReadOnlyRef<TYPE> {
            OwnRef(ReadOnlyVar<TYPE> field, ManagedKey key, IReadOnlyAccessor<TYPE> accessor) {
                super(field, key, accessor);
            }

            @Override
            public <T> T readReadOnlyPersisted(DynamicOps<T> op) {
                return op.createString("own " + getKey().getName());
            }

            @Override
            public <T> void writeReadOnlyPersisted(DynamicOps<T> op, T payload) {
                LOADED.add(op.getStringValue(payload).getOrThrow());
            }
        }

        static IAccessor<String> direct() {
            return new CustomDirectAccessor<>(String.class, false, Codec.STRING, ByteBufCodecs.STRING_UTF8, null) {
                @Override
                public DirectRef<String> createDirectRef(ManagedKey managedKey, IVar<String> var) {
                    return new UniqueDirectRef<>(var, managedKey, this) {
                        @Override
                        public <T> T readPersisted(DynamicOps<T> op) {
                            return op.createString("own direct");
                        }

                        @Override
                        public <T> void writePersisted(DynamicOps<T> op, T payload) {
                            LOADED.add(op.getStringValue(payload).getOrThrow());
                        }
                    };
                }
            };
        }

        static IAccessor<INBTSerializable<?>> serializable() {
            return new INBTSerializableReadOnlyAccessor() {
                @Override
                public ReadOnlyRef<INBTSerializable<?>> createReadOnlyRef(ManagedKey managedKey, ReadOnlyVar<INBTSerializable<?>> field) {
                    return new OwnRef<>(field, managedKey, this);
                }
            };
        }

        static IAccessor<?> list() {
            return new CollectionAccessor<>(TEXT, String.class) {
                @Override
                public ReadOnlyRef<Collection<String>> createReadOnlyRef(ManagedKey managedKey, ReadOnlyVar<Collection<String>> field) {
                    return new OwnRef<>(field, managedKey, this);
                }
            };
        }

        static IAccessor<?> map() {
            return new MapAccessor<>(TEXT, String.class, TEXT, String.class) {
                @Override
                public ReadOnlyRef<Map<String, String>> createReadOnlyRef(ManagedKey managedKey, ReadOnlyVar<Map<String, String>> field) {
                    return new OwnRef<>(field, managedKey, this);
                }
            };
        }
    }

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void anAccessorsOwnRefsAreStillUsed(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var tag = PersistedParser.serializeNBT(new OwnRefs(), access);
        var expected = TagBuilder.compound()
                .add("direct", "own direct").add("serializable", "own serializable")
                .add("list", "own list").add("map", "own map").build();
        check(helper, tag.equals(expected), "saved " + tag);
        OwnRefs.LOADED.clear();
        PersistedParser.deserializeNBT(tag, new OwnRefs(), access);
        check(helper, OwnRefs.LOADED.equals(List.of("own direct", "own serializable", "own list", "own map")), "loaded " + OwnRefs.LOADED);
        helper.succeed();
    }

    private static void report(GameTestHelper helper, List<String> failures) {
        check(helper, failures.isEmpty(), failures.size() + " failures: " + String.join("\n", failures.subList(0, Math.min(4, failures.size()))));
        helper.succeed();
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
