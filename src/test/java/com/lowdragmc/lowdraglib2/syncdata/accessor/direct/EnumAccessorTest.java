package com.lowdragmc.lowdraglib2.syncdata.accessor.direct;

import net.minecraft.util.StringRepresentable;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EnumAccessorTest {

    enum Plain {
        FIRST, SECOND
    }

    enum Named implements StringRepresentable {
        OWN("own"), EARLIER("shared"), LATER("shared");

        private final String serializedName;

        Named(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return serializedName;
        }
    }

    /** Defines a copy of {@link Plain}, as a class of its own. */
    private static final class PlainCopyLoader extends ClassLoader {
        private Class<?> define(byte[] bytes) {
            return defineClass(null, bytes, 0, bytes.length);
        }
    }

    @SuppressWarnings("unchecked")
    private static Class<Enum<?>> type(Class<?> type) {
        return (Class<Enum<?>>) type;
    }

    @Test
    void findsConstantByName() {
        assertSame(Plain.SECOND, EnumAccessor.getEnum(type(Plain.class), "SECOND"));
        assertNull(EnumAccessor.getEnum(type(Plain.class), "second"));
        assertNull(EnumAccessor.getEnum(type(Plain.class), null));
    }

    @Test
    void findsConstantBySerializedName() {
        assertSame(Named.OWN, EnumAccessor.getEnum(type(Named.class), "own"));
        assertNull(EnumAccessor.getEnum(type(Named.class), "OWN"));
        assertSame(Named.LATER, EnumAccessor.getEnum(type(Named.class), "shared"));
    }

    @Test
    void findsConstantByOrdinal() {
        assertSame(Plain.SECOND, EnumAccessor.getEnum(type(Plain.class), 1));
        assertThrows(IllegalArgumentException.class, () -> EnumAccessor.getEnum(type(Plain.class), -1));
        assertThrows(IllegalArgumentException.class, () -> EnumAccessor.getEnum(type(Plain.class), 2));
    }

    @Test
    void looksUpNewTypesFromSeveralThreads() throws Exception {
        var types = plainCopies(4000);
        int threads = 8;
        var start = new CyclicBarrier(threads);
        var executor = Executors.newFixedThreadPool(threads, task -> {
            var thread = new Thread(task, "enum lookup");
            thread.setDaemon(true);
            return thread;
        });
        try {
            var lookups = new ArrayList<Future<?>>();
            for (int i = 0; i < threads; i++) {
                var order = new ArrayList<>(types);
                Collections.shuffle(order, new Random(i));
                lookups.add(executor.submit(() -> {
                    start.await();
                    for (var type : order) {
                        var found = EnumAccessor.getEnum(type, "SECOND");
                        assertSame(type, found.getDeclaringClass());
                        assertEquals("SECOND", found.name());
                    }
                    return null;
                }));
            }
            for (var lookup : lookups) {
                lookup.get(20, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private static List<Class<Enum<?>>> plainCopies(int count) throws IOException {
        byte[] bytes;
        try (var in = Plain.class.getResourceAsStream("EnumAccessorTest$Plain.class")) {
            // renamed: FML lets no other loader have classes in a mod's packages
            var renamed = new ClassWriter(0);
            new ClassReader(in).accept(new ClassRemapper(renamed,
                    new SimpleRemapper(Opcodes.ASM9, Type.getInternalName(Plain.class), "copied/Plain")), 0);
            bytes = renamed.toByteArray();
        }
        var copies = new ArrayList<Class<Enum<?>>>(count);
        for (int i = 0; i < count; i++) {
            copies.add(type(new PlainCopyLoader().define(bytes)));
        }
        return copies;
    }
}
