package com.lowdragmc.lowdraglib2.test.gametest.syncdata;

import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSetter;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.SkipPersistedValue;
import com.lowdragmc.lowdraglib2.utils.PersistedParser;
import com.lowdragmc.lowdraglib2.utils.TagBuilder;
import io.netty.buffer.Unpooled;
import lombok.SneakyThrows;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

/**
 * What {@link PersistedParser} saves of a class and its superclasses, and whose setters and skips it calls.
 */
public final class PersistedParserGameTest {
    private static final String SUPERCLASS_FIELDS_ARE_SAVED_UNDER_THEIR_KEYS = "persisted_parser_superclass_fields_are_saved_under_their_keys";
    private static final String THE_SUBCLASS_SAVES_OVER_A_FIELD_IT_SHADOWS = "persisted_parser_the_subclass_saves_over_a_field_it_shadows";
    private static final String THE_MOST_DERIVED_SETTER_IS_CALLED = "persisted_parser_the_most_derived_setter_is_called";
    private static final String THE_MOST_DERIVED_SKIP_IS_ASKED = "persisted_parser_the_most_derived_skip_is_asked";
    private static final String SUB_OBJECTS_ARE_SAVED_AS_THEIR_FIELDS_DECLARE_THEM = "persisted_parser_sub_objects_are_saved_as_their_fields_declare_them";
    private static final String HOOKS_ARE_CALLED_ONCE_AROUND_THE_FIELDS = "persisted_parser_hooks_are_called_once_around_the_fields";
    private static final String A_CLASS_FIRST_READ_BY_MANY_THREADS_AT_ONCE_READS_RIGHT = "persisted_parser_a_class_first_read_by_many_threads_at_once_reads_right";
    private static final String A_FIELD_NEVER_SAVED_NEEDS_NOT_HAVE_ITS_TYPE_HERE = "persisted_parser_a_field_never_saved_needs_not_have_its_type_here";
    private static final String WRITING_TO_A_STREAM_NEEDS_NOT_HAVE_THE_TYPES_OF_THE_METHODS_HERE = "persisted_parser_writing_to_a_stream_needs_not_have_the_types_of_the_methods_here";

    private PersistedParserGameTest() {
    }

    static void registerFunctions() {
        SyncDataGameTests.registerFunction(SUPERCLASS_FIELDS_ARE_SAVED_UNDER_THEIR_KEYS, PersistedParserGameTest::superclassFieldsAreSavedUnderTheirKeys);
        SyncDataGameTests.registerFunction(THE_SUBCLASS_SAVES_OVER_A_FIELD_IT_SHADOWS, PersistedParserGameTest::theSubclassSavesOverAFieldItShadows);
        SyncDataGameTests.registerFunction(THE_MOST_DERIVED_SETTER_IS_CALLED, PersistedParserGameTest::theMostDerivedSetterIsCalled);
        SyncDataGameTests.registerFunction(THE_MOST_DERIVED_SKIP_IS_ASKED, PersistedParserGameTest::theMostDerivedSkipIsAsked);
        SyncDataGameTests.registerFunction(SUB_OBJECTS_ARE_SAVED_AS_THEIR_FIELDS_DECLARE_THEM, PersistedParserGameTest::subObjectsAreSavedAsTheirFieldsDeclareThem);
        SyncDataGameTests.registerFunction(HOOKS_ARE_CALLED_ONCE_AROUND_THE_FIELDS, PersistedParserGameTest::hooksAreCalledOnceAroundTheFields);
        SyncDataGameTests.registerFunction(A_CLASS_FIRST_READ_BY_MANY_THREADS_AT_ONCE_READS_RIGHT, PersistedParserGameTest::aClassFirstReadByManyThreadsAtOnceReadsRight);
        SyncDataGameTests.registerFunction(A_FIELD_NEVER_SAVED_NEEDS_NOT_HAVE_ITS_TYPE_HERE, PersistedParserGameTest::aFieldNeverSavedNeedsNotHaveItsTypeHere);
        SyncDataGameTests.registerFunction(WRITING_TO_A_STREAM_NEEDS_NOT_HAVE_THE_TYPES_OF_THE_METHODS_HERE, PersistedParserGameTest::writingToAStreamNeedsNotHaveTheTypesOfTheMethodsHere);
    }

    static void register(RegisterGameTestsEvent event, Holder<TestEnvironmentDefinition<?>> environment) {
        TestData<Holder<TestEnvironmentDefinition<?>>> testData = SyncDataGameTests.defaultTestData(environment, "empty");
        SyncDataGameTests.registerFunctionTest(event, SUPERCLASS_FIELDS_ARE_SAVED_UNDER_THEIR_KEYS, SyncDataGameTests.functionKey(SUPERCLASS_FIELDS_ARE_SAVED_UNDER_THEIR_KEYS), testData);
        SyncDataGameTests.registerFunctionTest(event, THE_SUBCLASS_SAVES_OVER_A_FIELD_IT_SHADOWS, SyncDataGameTests.functionKey(THE_SUBCLASS_SAVES_OVER_A_FIELD_IT_SHADOWS), testData);
        SyncDataGameTests.registerFunctionTest(event, THE_MOST_DERIVED_SETTER_IS_CALLED, SyncDataGameTests.functionKey(THE_MOST_DERIVED_SETTER_IS_CALLED), testData);
        SyncDataGameTests.registerFunctionTest(event, THE_MOST_DERIVED_SKIP_IS_ASKED, SyncDataGameTests.functionKey(THE_MOST_DERIVED_SKIP_IS_ASKED), testData);
        SyncDataGameTests.registerFunctionTest(event, SUB_OBJECTS_ARE_SAVED_AS_THEIR_FIELDS_DECLARE_THEM, SyncDataGameTests.functionKey(SUB_OBJECTS_ARE_SAVED_AS_THEIR_FIELDS_DECLARE_THEM), testData);
        SyncDataGameTests.registerFunctionTest(event, HOOKS_ARE_CALLED_ONCE_AROUND_THE_FIELDS, SyncDataGameTests.functionKey(HOOKS_ARE_CALLED_ONCE_AROUND_THE_FIELDS), testData);
        SyncDataGameTests.registerFunctionTest(event, A_CLASS_FIRST_READ_BY_MANY_THREADS_AT_ONCE_READS_RIGHT, SyncDataGameTests.functionKey(A_CLASS_FIRST_READ_BY_MANY_THREADS_AT_ONCE_READS_RIGHT), testData);
        SyncDataGameTests.registerFunctionTest(event, A_FIELD_NEVER_SAVED_NEEDS_NOT_HAVE_ITS_TYPE_HERE, SyncDataGameTests.functionKey(A_FIELD_NEVER_SAVED_NEEDS_NOT_HAVE_ITS_TYPE_HERE), testData);
        SyncDataGameTests.registerFunctionTest(event, WRITING_TO_A_STREAM_NEEDS_NOT_HAVE_THE_TYPES_OF_THE_METHODS_HERE, SyncDataGameTests.functionKey(WRITING_TO_A_STREAM_NEEDS_NOT_HAVE_THE_TYPES_OF_THE_METHODS_HERE), testData);
    }

    public static class Base {
        @Persisted
        public static int shared = 1;
        @Persisted
        public int base;
        @Configurable(key = "renamed")
        public String named = "";
        @Persisted(key = "renamed_too")
        private int hidden;
        @Configurable(persisted = false)
        public int shown;
        @Configurable(persisted = false)
        @Persisted
        public int shownAndPersisted;
        public int plain;
    }

    public static class Derived extends Base {
        @Persisted
        public int own;
        @Persisted
        private int hidden;
    }

    public static void superclassFieldsAreSavedUnderTheirKeys(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var saved = new Derived();
        saved.base = 1;
        saved.named = "two";
        ((Base) saved).hidden = 3;
        saved.shown = 4;
        saved.shownAndPersisted = 5;
        saved.plain = 6;
        saved.own = 7;
        saved.hidden = 8;
        var tag = PersistedParser.serializeNBT(saved, access);
        var expected = TagBuilder.compound()
                .add("base", 1)
                .add("renamed", "two")
                .add("renamed_too", 3)
                .add("own", 7)
                .add("hidden", 8)
                .build();
        check(helper, tag.equals(expected), "saved " + tag);

        var loaded = new Derived();
        PersistedParser.deserializeNBT(tag, loaded, access);
        check(helper, PersistedParser.serializeNBT(loaded, access).equals(expected), "loaded another thing than " + tag);
        check(helper, loaded.shown == 0 && loaded.shownAndPersisted == 0 && loaded.plain == 0, "loaded what is not saved");

        var base = new Base();
        PersistedParser.deserializeNBT(tag, base, access);
        check(helper, base.base == 1 && base.named.equals("two") && base.hidden == 3, "the superclass alone lost a field");
        helper.succeed();
    }

    public static class Shadowed {
        @Persisted
        private int value = 1;
    }

    public static class Shadowing extends Shadowed {
        @Persisted
        private int value = 2;
    }

    public static void theSubclassSavesOverAFieldItShadows(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var tag = PersistedParser.serializeNBT(new Shadowing(), access);
        check(helper, tag.getIntOr("value", 0) == 2, "saved " + tag);
        tag.putInt("value", 5);
        var loaded = new Shadowing();
        PersistedParser.deserializeNBT(tag, loaded, access);
        check(helper, loaded.value == 5 && ((Shadowed) loaded).value == 5, "loaded one of the two only");
        helper.succeed();
    }

    public static class WithSetter {
        public final List<String> calls = new ArrayList<>();
        @Persisted
        public int value;
        @Configurable
        public int other;

        @ConfigSetter(field = "value")
        private void setValue(int value) {
            calls.add("base value " + value);
        }

        @ConfigSetter(field = "other")
        public void setOther(int other) {
            calls.add("base other " + other);
        }
    }

    public static class SetterReplaced extends WithSetter {
        @Persisted
        public int own;

        @ConfigSetter(field = "value")
        private void setItsValue(int value) {
            calls.add("derived value " + value);
        }

        @ConfigSetter(field = "own")
        public void setOwn(int own) {
            calls.add("derived own " + own);
        }
    }

    public static class SetterOverridden extends WithSetter {
        @Override
        public void setOther(int other) {
            calls.add("overridden other " + other);
        }
    }

    public static void theMostDerivedSetterIsCalled(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var tag = TagBuilder.compound().add("value", 1).add("other", 2).add("own", 3).build();
        // twice: one class's setters are not left to the others that share its superclass
        for (int i = 0; i < 2; i++) {
            check(helper, List.of("base value 1", "base other 2"), read(new WithSetter(), tag, access));
            check(helper, List.of("derived value 1", "base other 2", "derived own 3"), read(new SetterReplaced(), tag, access));
            check(helper, List.of("base value 1", "overridden other 2"), read(new SetterOverridden(), tag, access));
        }
        check(helper, List.of("base other 2"),
                read(new WithSetter(), TagBuilder.compound().add("other", 2).build(), access));

        var buf = buffer(helper);
        var written = new SetterReplaced();
        written.value = 1;
        written.other = 2;
        written.own = 3;
        PersistedParser.writeBuff(buf, written);
        var received = new SetterReplaced();
        PersistedParser.readBuff(buf, received);
        check(helper, List.of("derived value 1", "base other 2", "derived own 3"), received.calls);
        check(helper, received.value == 1 && received.other == 2 && received.own == 3, "lost a value on the way");
        check(helper, !buf.isReadable(), buf.readableBytes() + " bytes left unread");
        helper.succeed();
    }

    private static List<String> read(WithSetter into, CompoundTag tag, HolderGetter.Provider access) {
        PersistedParser.deserializeNBT(tag, into, access);
        return into.calls;
    }

    public static class Skipping {
        @Persisted
        public int value;
        @Persisted
        public int other;

        @SkipPersistedValue(field = "value")
        private boolean skipValue(int value) {
            return value == 0;
        }

        @SkipPersistedValue(field = "other")
        private boolean skipOther(int other) {
            return other == 0;
        }
    }

    public static class SkippingLess extends Skipping {
        @SkipPersistedValue(field = "value")
        private boolean keepValue(int value) {
            return false;
        }
    }

    public static void theMostDerivedSkipIsAsked(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        check(helper, PersistedParser.serializeNBT(new Skipping(), access).isEmpty(), "saved a skipped value");
        var less = PersistedParser.serializeNBT(new SkippingLess(), access);
        check(helper, less.equals(TagBuilder.compound().add("value", 0).build()), "saved " + less);
        var set = new Skipping();
        set.value = 1;
        set.other = 2;
        var both = PersistedParser.serializeNBT(set, access);
        check(helper, both.equals(TagBuilder.compound().add("value", 1).add("other", 2).build()), "saved " + both);
        helper.succeed();
    }

    public static class Part {
        @Persisted
        public int part;

        public Part() {}

        public Part(int part) {
            this.part = part;
        }
    }

    public static class LargerPart extends Part {
        @Persisted
        public int more;

        public LargerPart(int part, int more) {
            super(part);
            this.more = more;
        }
    }

    public static class Counter implements ValueIOSerializable {
        public int count;

        @Override
        public void serialize(ValueOutput output) {
            output.putInt("count", count);
        }

        @Override
        public void deserialize(ValueInput input) {
            count = input.getIntOr("count", -1);
        }
    }

    public static class Whole<T> {
        @Persisted(subPersisted = true)
        public Part under = new Part(1);
        @Configurable(subConfigurable = true, subFlattenPersisted = true)
        public Part flat = new Part(2);
        @Persisted(subPersisted = true)
        public Part larger = new LargerPart(3, 4);
        @Persisted(subPersisted = true)
        public Counter counter = new Counter();
        @Persisted(subPersisted = true)
        public Part none;
        @Persisted(subPersisted = true)
        public T unknown;
    }

    public static void subObjectsAreSavedAsTheirFieldsDeclareThem(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var saved = new Whole<Part>();
        saved.counter.count = 5;
        var tag = PersistedParser.serializeNBT(saved, access);
        var expected = TagBuilder.compound()
                .add("under", TagBuilder.compound().add("part", 1).build())
                .add("part", 2)
                // the field's own type, not its value's
                .add("larger", TagBuilder.compound().add("part", 3).build())
                .add("counter", TagBuilder.compound().add("count", 5).build())
                .build();
        check(helper, tag.equals(expected), "saved " + tag);

        var loaded = new Whole<Part>();
        loaded.under.part = loaded.flat.part = loaded.larger.part = 0;
        PersistedParser.deserializeNBT(tag, loaded, access);
        check(helper, PersistedParser.serializeNBT(loaded, access).equals(expected), "loaded another thing than " + tag);
        check(helper, ((LargerPart) loaded.larger).more == 4, "a value of the object's own type was touched");

        var buf = buffer(helper);
        PersistedParser.writeBuff(buf, saved);
        var received = new Whole<Part>();
        received.under.part = received.flat.part = received.larger.part = 0;
        PersistedParser.readBuff(buf, received);
        check(helper, PersistedParser.serializeNBT(received, access).equals(expected), "received another thing than " + tag);
        check(helper, !buf.isReadable(), buf.readableBytes() + " bytes left unread");

        // a type variable has no class to save the fields of
        var typed = new Whole<Part>();
        typed.unknown = new Part(6);
        check(helper, PersistedParser.serializeNBT(typed, access).getCompoundOrEmpty("unknown").isEmpty(), "saved a type variable's fields");
        helper.succeed();
    }

    public static class Hooked implements IPersistedSerializable {
        public final List<String> calls = new ArrayList<>();
        @Persisted
        public int value;

        @Override
        public void beforeSerialize() {
            calls.add("beforeSerialize");
        }

        @Override
        public Tag serializeAdditionalNBT(HolderGetter.Provider provider) {
            calls.add("serializeAdditional");
            return TagBuilder.compound().add("more", 9).build();
        }

        @Override
        public void afterSerialize() {
            calls.add("afterSerialize");
        }

        @Override
        public void beforeDeserialize() {
            calls.add("beforeDeserialize " + value);
        }

        @Override
        public void deserializeAdditionalNBT(Tag tag, HolderGetter.Provider provider) {
            calls.add("deserializeAdditional " + value + " " + ((CompoundTag) tag).getIntOr("more", 0));
        }

        @Override
        public void afterDeserialize() {
            calls.add("afterDeserialize");
        }
    }

    public static class HookedMore extends Hooked {
        @Persisted
        public int own;
    }

    public static void hooksAreCalledOnceAroundTheFields(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var saving = List.of("beforeSerialize", "serializeAdditional", "afterSerialize");
        var loading = List.of("beforeDeserialize 0", "deserializeAdditional 1 9", "afterDeserialize");

        var saved = new HookedMore();
        saved.value = 1;
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, access);
        saved.serialize(output);
        var tag = output.buildResult();
        check(helper, saving, saved.calls);
        var loaded = new HookedMore();
        loaded.deserialize(TagValueInput.create(ProblemReporter.DISCARDING, access, tag));
        check(helper, loading, loaded.calls);

        var buf = buffer(helper);
        saved.calls.clear();
        saved.writeToBuff(buf);
        check(helper, saving, saved.calls);
        var received = new HookedMore();
        received.readFromBuff(buf);
        check(helper, loading, received.calls);
        helper.succeed();
    }

    /** Used by {@link #aClassFirstReadByManyThreadsAtOnceReadsRight} alone, which has to be the first to read it. */
    public static class FirstRead extends SetterReplaced {
        @Persisted
        public String text = "";
        @Persisted(subPersisted = true)
        public Whole<Part> whole = new Whole<>();
    }

    @SneakyThrows
    public static void aClassFirstReadByManyThreadsAtOnceReadsRight(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var tag = TagBuilder.compound()
                .add("value", 1).add("other", 2).add("own", 3).add("text", "four")
                .add("whole", TagBuilder.compound()
                        .add("under", TagBuilder.compound().add("part", 5).build())
                        .add("part", 6)
                        .add("larger", TagBuilder.compound().add("part", 7).build())
                        .add("counter", TagBuilder.compound().add("count", 8).build())
                        .build())
                .build();
        int threads = 8;
        var together = new CyclicBarrier(threads);
        try (var pool = Executors.newFixedThreadPool(threads)) {
            var reading = new ArrayList<Callable<String>>();
            for (int i = 0; i < threads; i++) {
                reading.add(() -> {
                    together.await();
                    for (int round = 0; round < 50; round++) {
                        var read = new FirstRead();
                        PersistedParser.deserializeNBT(tag, read, access);
                        var calls = List.of("derived value 1", "base other 2", "derived own 3");
                        if (!read.calls.equals(calls)) return "called " + read.calls;
                        var again = PersistedParser.serializeNBT(read, access);
                        if (!again.equals(tag)) return "read " + again;
                    }
                    return "";
                });
            }
            for (var each : pool.invokeAll(reading)) {
                check(helper, each.get().isEmpty(), each.get());
            }
        }
        helper.succeed();
    }

    /** A type the other side has not got, as a dedicated server has no client classes. */
    public static class Elsewhere {}

    public static class HoldsElsewhere {
        @Persisted
        public int value = 1;
        @Persisted
        public List<Elsewhere> elsewhere = List.of();

        @SkipPersistedValue(field = "elsewhere")
        public boolean skipElsewhere(List<?> elsewhere) {
            return true;
        }
    }

    public static class TakesElsewhere {
        @Persisted
        public int value = 1;

        public void draw(Elsewhere with) {}
    }

    /** {@code type} as it is where there is no {@link Elsewhere}. */
    private static Object withoutElsewhere(Class<?> type) throws Exception {
        var loader = new ClassLoader(type.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(Elsewhere.class.getName())) throw new ClassNotFoundException(name);
                return name.equals(type.getName()) ? type() : super.loadClass(name, resolve);
            }

            private synchronized Class<?> type() throws ClassNotFoundException {
                var loaded = findLoadedClass(type.getName());
                if (loaded != null) return loaded;
                try (var in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
                    var bytes = in.readAllBytes();
                    return defineClass(type.getName(), bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(type.getName(), e);
                }
            }
        };
        return loader.loadClass(type.getName()).getConstructor().newInstance();
    }

    @SneakyThrows
    public static void aFieldNeverSavedNeedsNotHaveItsTypeHere(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var saved = withoutElsewhere(HoldsElsewhere.class);
        try {
            saved.getClass().getField("elsewhere").getGenericType();
            helper.fail("its type is here");
        } catch (TypeNotPresentException expected) {}
        var tag = PersistedParser.serializeNBT(saved, access);
        check(helper, tag.equals(TagBuilder.compound().add("value", 1).build()), "saved " + tag);
        tag.putInt("value", 2);
        PersistedParser.deserializeNBT(tag, saved, access);
        check(helper, saved.getClass().getField("value").getInt(saved) == 2, "not loaded");
        helper.succeed();
    }

    @SneakyThrows
    public static void writingToAStreamNeedsNotHaveTheTypesOfTheMethodsHere(GameTestHelper helper) {
        var written = withoutElsewhere(TakesElsewhere.class);
        try {
            written.getClass().getDeclaredMethods();
            helper.fail("its type is here");
        } catch (NoClassDefFoundError expected) {}
        var buf = buffer(helper);
        PersistedParser.writeBuff(buf, written);
        var received = new TakesElsewhere();
        received.value = 0;
        PersistedParser.readBuff(buf, received);
        check(helper, received.value == 1 && !buf.isReadable(), "received " + received.value);
        helper.succeed();
    }

    private static RegistryFriendlyByteBuf buffer(GameTestHelper helper) {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
    }

    private static void check(GameTestHelper helper, List<String> expected, List<String> calls) {
        check(helper, calls.equals(expected), "expected " + expected + ", called " + calls);
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
