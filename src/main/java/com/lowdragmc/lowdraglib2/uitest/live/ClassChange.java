package com.lowdragmc.lowdraglib2.uitest.live;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceMethodVisitor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What a new version of a class changes, in terms of what a running client does with it.
 *
 * @param members    changes to the class beyond the code in its methods. An ordinary JVM takes over none of them;
 *                   one with enhanced class redefinition takes over nearly all
 * @param launchOnly changes that take effect only when the game starts, on any JVM. Without a word about them the
 *                   client would look up to date and behave like the old one
 * @param notes      what is taken over, but not by the objects that exist already
 */
record ClassChange(List<String> members, List<String> launchOnly, List<String> notes) {

    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SUBSCRIBE = "Lnet/neoforged/bus/api/SubscribeEvent;";
    private static final String REGISTER_CLIENT = "Lcom/lowdragmc/lowdraglib2/registry/annotation/LDLRegisterClient;";
    /** Classes with one of these are looked for while the game starts, and never again. */
    private static final Set<String> FOUND_AT_LAUNCH = Set.of(
            "Lnet/neoforged/fml/common/Mod;",
            "Lnet/neoforged/fml/common/EventBusSubscriber;",
            "Lnet/neoforged/neoforge/gametest/GameTestHolder;",
            "Lcom/lowdragmc/lowdraglib2/registry/annotation/LDLRegister;",
            REGISTER_CLIENT);
    /** The registries of scenarios and recordings: a live client adds to those itself. */
    private static final Set<String> LIVE_REGISTRIES = Set.of("ldlib2:ui_scenario", "ldlib2:ui_recording");

    /** For a class the client has not loaded, which it will read from the new file when it does. */
    static ClassChange ofUnloaded(byte[] before, byte[] now) {
        var launchOnly = new ArrayList<String>();
        compareRegistration(before == null ? null : read(before), read(now), launchOnly);
        return new ClassChange(List.of(), launchOnly, List.of());
    }

    static ClassChange ofLoaded(byte[] before, byte[] now) {
        var old = read(before);
        var current = read(now);
        var members = new ArrayList<String>();
        var launchOnly = new ArrayList<String>();
        var notes = new ArrayList<String>();

        if (!Objects.equals(old.superName, current.superName)) members.add("another superclass");
        if (!new HashSet<>(old.interfaces).equals(new HashSet<>(current.interfaces))) members.add("other interfaces");
        if (old.access != current.access) members.add("other modifiers");

        var oldFields = byKey(old.fields, field -> field.name + " " + field.desc);
        var newFields = byKey(current.fields, field -> field.name + " " + field.desc);
        compare("field", oldFields, newFields, field -> field.access, field -> field.name, members);
        newFields.forEach((key, field) -> {
            if (!oldFields.containsKey(key) && (field.access & Opcodes.ACC_STATIC) == 0) {
                notes.add("objects created before now have the new field " + field.name + " empty");
            }
        });

        var oldMethods = byKey(old.methods, method -> method.name + method.desc);
        var newMethods = byKey(current.methods, method -> method.name + method.desc);
        compare("method", oldMethods, newMethods, method -> method.access, method -> method.name, members);

        if (!code(oldMethods.get("<clinit>()V")).equals(code(newMethods.get("<clinit>()V")))) {
            launchOnly.add("its static initializer changed, and that has run already: static fields keep their old values");
        }
        if (!subscribers(oldMethods.values()).equals(subscribers(newMethods.values()))) {
            launchOnly.add("its @SubscribeEvent methods changed, and those are registered already");
        }
        compareRegistration(old, current, launchOnly);
        return new ClassChange(members, launchOnly, notes);
    }

    /** Whether the class is a {@code UIScenario} or {@code UIRecording}, which a live client registers by itself. */
    static boolean isScenario(byte[] content) {
        return isScenario(read(content));
    }

    private static boolean isScenario(ClassNode node) {
        for (var annotation : annotations(node)) {
            if (annotation.desc.equals(REGISTER_CLIENT)) {
                var registry = value(annotation, "registry");
                return registry instanceof String name && LIVE_REGISTRIES.contains(name);
            }
        }
        return false;
    }

    private static void compareRegistration(ClassNode old, ClassNode current, List<String> launchOnly) {
        if (has(current, MIXIN)) {
            launchOnly.add("it is a mixin, and mixins are applied while the game loads the class they change");
            return;
        }
        if (isScenario(current)) return;
        var before = old == null ? Set.<String>of() : registrations(old);
        for (var registration : registrations(current)) {
            if (!before.contains(registration)) {
                launchOnly.add("it is registered by " + registration + ", and those are looked for only at launch");
            }
        }
    }

    private static Set<String> registrations(ClassNode node) {
        return annotations(node).stream().filter(annotation -> FOUND_AT_LAUNCH.contains(annotation.desc))
                .map(annotation -> "@" + annotation.desc.substring(annotation.desc.lastIndexOf('/') + 1, annotation.desc.length() - 1)
                        + (annotation.values == null ? "" : annotation.values.stream().map(ClassChange::text).collect(Collectors.joining(" ", "(", ")"))))
                .collect(Collectors.toSet());
    }

    private static String text(Object value) {
        return value instanceof String[] constant ? constant[1] : String.valueOf(value);
    }

    private static Object value(AnnotationNode annotation, String name) {
        if (annotation.values == null) return null;
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (name.equals(annotation.values.get(i))) return annotation.values.get(i + 1);
        }
        return null;
    }

    private static boolean has(ClassNode node, String descriptor) {
        return annotations(node).stream().anyMatch(annotation -> annotation.desc.equals(descriptor));
    }

    private static List<AnnotationNode> annotations(ClassNode node) {
        var all = new ArrayList<AnnotationNode>();
        if (node.visibleAnnotations != null) all.addAll(node.visibleAnnotations);
        if (node.invisibleAnnotations != null) all.addAll(node.invisibleAnnotations);
        return all;
    }

    private static Set<String> subscribers(Iterable<MethodNode> methods) {
        var found = new HashSet<String>();
        for (var method : methods) {
            if (method.visibleAnnotations != null && method.visibleAnnotations.stream().anyMatch(annotation -> annotation.desc.equals(SUBSCRIBE))) {
                found.add(method.name + method.desc);
            }
        }
        return found;
    }

    private static <T> Map<String, T> byKey(List<T> members, Function<T, String> key) {
        var map = new LinkedHashMap<String, T>();
        members.forEach(member -> map.put(key.apply(member), member));
        return map;
    }

    private static <T> void compare(String kind, Map<String, T> old, Map<String, T> current, Function<T, Integer> access,
                                    Function<T, String> name, List<String> out) {
        old.forEach((key, member) -> {
            var now = current.get(key);
            if (name.apply(member).equals("<clinit>")) return;
            if (now == null) {
                out.add("removed " + kind + " " + name.apply(member));
            } else if (!access.apply(member).equals(access.apply(now))) {
                out.add("other modifiers on " + kind + " " + name.apply(member));
            }
        });
        current.forEach((key, member) -> {
            if (!old.containsKey(key) && !name.apply(member).equals("<clinit>")) out.add("added " + kind + " " + name.apply(member));
        });
    }

    /** The instructions of a method as text, without line numbers: code that only moved did not change. */
    private static String code(MethodNode method) {
        if (method == null) return "";
        var printer = new Textifier();
        method.accept(new TraceMethodVisitor(printer));
        return printer.getText().stream().map(String::valueOf).collect(Collectors.joining());
    }

    private static ClassNode read(byte[] content) {
        var node = new ClassNode();
        new ClassReader(content).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }
}
