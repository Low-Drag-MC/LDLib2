package com.lowdragmc.lowdraglib2.test.syncdata;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.configurator.annotation.ConfigSetter;
import com.lowdragmc.lowdraglib2.configurator.annotation.Configurable;
import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib2.syncdata.annotation.SkipPersistedValue;
import com.lowdragmc.lowdraglib2.utils.PersistedParser;
import com.lowdragmc.lowdraglib2.utils.TagBuilder;
import io.netty.buffer.Unpooled;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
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
@GameTestHolder(LDLib2.MOD_ID)
public class PersistedParserTest {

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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void theSubclassSavesOverAFieldItShadows(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var tag = PersistedParser.serializeNBT(new Shadowing(), access);
        check(helper, tag.getInt("value") == 2, "saved " + tag);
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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

    private static List<String> read(WithSetter into, CompoundTag tag, HolderLookup.Provider access) {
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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

    public static class Counter implements INBTSerializable<IntTag> {
        public int count;

        @Override
        public IntTag serializeNBT(HolderLookup.Provider provider) {
            return IntTag.valueOf(count);
        }

        @Override
        public void deserializeNBT(HolderLookup.Provider provider, IntTag tag) {
            count = tag.getAsInt();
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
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
                .add("counter", IntTag.valueOf(5))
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
        check(helper, PersistedParser.serializeNBT(typed, access).getCompound("unknown").isEmpty(), "saved a type variable's fields");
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
        public Tag serializeAdditionalNBT(HolderLookup.Provider provider) {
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
        public void deserializeAdditionalNBT(Tag tag, HolderLookup.Provider provider) {
            calls.add("deserializeAdditional " + value + " " + ((CompoundTag) tag).getInt("more"));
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void hooksAreCalledOnceAroundTheFields(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var saving = List.of("beforeSerialize", "serializeAdditional", "afterSerialize");
        var loading = List.of("beforeDeserialize 0", "deserializeAdditional 1 9", "afterDeserialize");

        var saved = new HookedMore();
        saved.value = 1;
        var tag = saved.serializeNBT(access);
        check(helper, saving, saved.calls);
        var loaded = new HookedMore();
        loaded.deserializeNBT(access, tag);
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aClassFirstReadByManyThreadsAtOnceReadsRight(GameTestHelper helper) throws Exception {
        var access = helper.getLevel().registryAccess();
        var tag = TagBuilder.compound()
                .add("value", 1).add("other", 2).add("own", 3).add("text", "four")
                .add("whole", TagBuilder.compound()
                        .add("under", TagBuilder.compound().add("part", 5).build())
                        .add("part", 6)
                        .add("larger", TagBuilder.compound().add("part", 7).build())
                        .add("counter", IntTag.valueOf(8))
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void aFieldNeverSavedNeedsNotHaveItsTypeHere(GameTestHelper helper) throws Exception {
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

    @GameTest(template = "empty")
    @PrefixGameTestTemplate(false)
    public static void writingToAStreamNeedsNotHaveTheTypesOfTheMethodsHere(GameTestHelper helper) throws Exception {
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
