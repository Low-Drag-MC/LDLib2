package com.lowdragmc.lowdraglib2.uitest.live;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassChangeTest {

    private static final Map<String, String> ANNOTATIONS = Map.of(
            "org/spongepowered/asm/mixin/Mixin", "package org.spongepowered.asm.mixin; public @interface Mixin {}",
            "net/neoforged/bus/api/SubscribeEvent", "package net.neoforged.bus.api; @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) public @interface SubscribeEvent {}",
            "net/neoforged/fml/common/EventBusSubscriber", "package net.neoforged.fml.common; @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) public @interface EventBusSubscriber { String modid(); Side[] value() default {}; enum Side { CLIENT, SERVER } }",
            "com/lowdragmc/lowdraglib2/registry/annotation/LDLRegisterClient", "package com.lowdragmc.lowdraglib2.registry.annotation; @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME) public @interface LDLRegisterClient { String name(); String registry(); }");

    @TempDir
    Path directory;
    private int version;

    /** The class {@code A} as javac makes it of {@code source}. */
    private byte[] compile(String source) throws IOException {
        var root = Files.createDirectory(directory.resolve("v" + version++));
        var arguments = new ArrayList<>(List.of("-proc:none", "-g", "-cp", root.toString(), "-d", root.toString()));
        for (var annotation : ANNOTATIONS.entrySet()) {
            var file = root.resolve(annotation.getKey() + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, annotation.getValue());
            arguments.add(file.toString());
        }
        var file = root.resolve("A.java");
        Files.writeString(file, source);
        arguments.add(file.toString());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)));
        return Files.readAllBytes(root.resolve("A.class"));
    }

    private ClassChange loaded(String before, String now) throws IOException {
        return ClassChange.ofLoaded(compile(before), compile(now));
    }

    @Test
    void codeInsideAMethodIsTakenOverWithoutAWord() throws IOException {
        assertEquals(new ClassChange(List.of(), List.of(), List.of()),
                loaded("class A { int f() { return 1; } }", "class A { int f() { int x = 2; return x * 3; } }"));
    }

    @Test
    void newMembersAreNamed() throws IOException {
        var change = loaded("class A { int gone; void f() {} }", "class A { int x; static int y; private void f() {} void g() {} }");
        assertEquals(List.of("removed field gone", "added field x", "added field y", "other modifiers on method f", "added method g"), change.members());
        assertEquals(List.of(), change.launchOnly());
        assertEquals(1, change.notes().size());
        assertTrue(change.notes().getFirst().contains(" x "), change.notes().toString());
    }

    @Test
    void anotherSuperclassOrInterfaceIsNamed() throws IOException {
        assertEquals(List.of("another superclass", "other interfaces"),
                loaded("class A {}", "class A extends Thread implements Cloneable {}").members());
    }

    @Test
    void aStaticInitializerThatChangedIsNotTakenOver() throws IOException {
        var change = loaded("class A { static final Object X = new int[1]; }", "class A { static final Object X = new int[2]; }");
        assertEquals(List.of(), change.members());
        assertEquals(1, change.launchOnly().size());
        assertTrue(change.launchOnly().getFirst().contains("static initializer"));
        assertFalse(loaded("class A { static int X; }", "class A { static int X = \"a\".length(); }").launchOnly().isEmpty());
    }

    @Test
    void aStaticInitializerThatOnlyMovedIsTheSame() throws IOException {
        assertEquals(List.of(), loaded("class A { static Object x = new Object(); int f() { return 1; } }",
                "class A {\n\n\n static Object x = new Object(); int f() { return 2; } }").launchOnly());
    }

    @Test
    void anotherEventHandlerIsNotTakenOver() throws IOException {
        var change = loaded("class A { static void on(String e) {} }", "class A { @net.neoforged.bus.api.SubscribeEvent static void on(String e) {} }");
        assertEquals(1, change.launchOnly().size());
        assertTrue(change.launchOnly().getFirst().contains("@SubscribeEvent"));
    }

    @Test
    void aMixinIsNotTakenOverWhetherItCountsAsLoadedOrNot() throws IOException {
        var before = compile("@org.spongepowered.asm.mixin.Mixin class A { int f() { return 1; } }");
        var now = compile("@org.spongepowered.asm.mixin.Mixin class A { int f() { return 2; } }");
        assertEquals(1, ClassChange.ofUnloaded(before, now).launchOnly().size());
        assertEquals(1, ClassChange.ofLoaded(before, now).launchOnly().size());
    }

    @Test
    void aClassThatIsLookedForAtLaunchIsNotTakenOverWhenItIsNew() throws IOException {
        var subscriber = compile("@net.neoforged.fml.common.EventBusSubscriber(modid = \"m\") class A {}");
        assertEquals(1, ClassChange.ofUnloaded(null, subscriber).launchOnly().size());
        assertEquals(List.of(), ClassChange.ofUnloaded(subscriber, subscriber).launchOnly());
        assertEquals(List.of(), ClassChange.ofUnloaded(null, compile("class A {}")).launchOnly());
    }

    @Test
    void aSubscriberIsTakenOverUnlessItsRegistrationChanges() throws IOException {
        var subscriber = "@net.neoforged.fml.common.EventBusSubscriber(modid = \"m\", value = net.neoforged.fml.common.EventBusSubscriber.Side.%s) class A { int f() { return %d; } }";
        assertEquals(List.of(), loaded(subscriber.formatted("CLIENT", 1), subscriber.formatted("CLIENT", 2)).launchOnly());
        var moved = loaded(subscriber.formatted("CLIENT", 1), subscriber.formatted("SERVER", 1)).launchOnly();
        assertEquals(1, moved.size());
        assertTrue(moved.getFirst().contains("SERVER"), moved.toString());
        var removed = loaded(subscriber.formatted("CLIENT", 1), "class A { int f() { return 1; } }").launchOnly();
        assertEquals(1, removed.size());
        assertTrue(removed.getFirst().contains("no longer registered"), removed.toString());
    }

    @Test
    void deletingAClassMattersOnlyIfTheGameKnowsItByItself() throws IOException {
        assertEquals(List.of(), ClassChange.ofDeleted(compile("class A {}")).launchOnly());
        assertEquals(1, ClassChange.ofDeleted(compile("@net.neoforged.fml.common.EventBusSubscriber(modid = \"m\") class A {}")).launchOnly().size());
        assertEquals(1, ClassChange.ofDeleted(compile("@org.spongepowered.asm.mixin.Mixin class A {}")).launchOnly().size());
        var scenario = compile("@com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient(name = \"a\", registry = \"ldlib2:ui_scenario\") class A {}");
        assertEquals(List.of(), ClassChange.ofDeleted(scenario).launchOnly());
    }

    @Test
    void aConstantIsTakenOverUnlessItsFieldIsRead() throws IOException {
        assertEquals(List.of(), loaded("class A { static final int X = 1; int f() { return X; } }",
                "class A { static final int X = 2; int f() { return X; } }").launchOnly());
        var change = ClassChange.ofLoaded(constantReadFromItsField(1), constantReadFromItsField(2)).launchOnly();
        assertEquals(1, change.size());
        assertTrue(change.getFirst().contains(" X "), change.toString());
        assertEquals(List.of(), ClassChange.ofLoaded(constantReadFromItsField(1), constantReadFromItsField(1)).launchOnly());
    }

    /** What kotlinc makes of {@code val X = value}. */
    private static byte[] constantReadFromItsField(int value) {
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "A", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "X", "I", null, value).visitEnd();
        var getter = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "getX", "()I", null, null);
        getter.visitCode();
        getter.visitFieldInsn(Opcodes.GETSTATIC, "A", "X", "I");
        getter.visitInsn(Opcodes.IRETURN);
        getter.visitMaxs(0, 0);
        getter.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    void aNewScenarioIsRegisteredByTheClientItself() throws IOException {
        var register = "@com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient(name = \"%s\", registry = \"%s\") class A {}";
        var scenario = compile(register.formatted("a", "ldlib2:ui_scenario"));
        assertTrue(ClassChange.isScenario(scenario));
        assertEquals(List.of(), ClassChange.ofUnloaded(null, scenario).launchOnly());
        assertEquals(List.of(), ClassChange.ofLoaded(scenario, compile(register.formatted("b", "ldlib2:ui_scenario"))).launchOnly());

        var element = compile(register.formatted("a", "ldlib2:ui_element"));
        assertFalse(ClassChange.isScenario(element));
        assertEquals(1, ClassChange.ofUnloaded(null, element).launchOnly().size());
        assertEquals(1, ClassChange.ofLoaded(element, compile(register.formatted("b", "ldlib2:ui_element"))).launchOnly().size());
    }
}
