package com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * How a walk of the whole scene reaches its objects.
 *
 * <p>Every object of a tree is registered in the scene, and the editor used to start a walk from each of
 * them: an object was visited once more for every ancestor it had, so a deep tree was ticked, drawn and
 * told about the mouse many times over, and walking it cost the sum of every object's depth.
 */
class SceneWalkTest {

    private static final class Scene implements IScene {
        private final Map<UUID, ISceneObject> objects = new LinkedHashMap<>();
        private final List<ISceneObject> reparented = new ArrayList<>();

        @Override
        public void onSceneObjectParentChanged(ISceneObject sceneObject) {
            reparented.add(sceneObject);
        }

        @Override
        public ISceneObject getSceneObject(UUID uuid) {
            return objects.get(uuid);
        }

        @Override
        public Collection<ISceneObject> getAllSceneObjects() {
            return objects.values();
        }

        @Override
        public void addSceneObjectInternal(ISceneObject sceneObject) {
            objects.put(sceneObject.id(), sceneObject);
        }

        @Override
        public void removeSceneObjectInternal(ISceneObject sceneObject) {
            objects.remove(sceneObject.id(), sceneObject);
        }
    }

    private static final class Named extends SceneObject {
        private final String name;

        Named(String name) {
            this.name = name;
        }

        Named under(Named parent) {
            transform().parent(parent.transform());
            return this;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static Map<String, Integer> visits(IScene scene) {
        Map<String, Integer> visits = new HashMap<>();
        for (ISceneObject root : scene.getRootSceneObjects()) {
            root.executeAll(object -> visits.merge(object.toString(), 1, Integer::sum));
        }
        return visits;
    }

    @Test
    @DisplayName("a tree added to a scene is walked once, from its root")
    void walkedOnceFromTheRoot() {
        var scene = new Scene();
        var root = new Named("root");
        var child = new Named("child").under(root);
        new Named("grandchild").under(child);

        scene.addSceneObject(root);

        assertEquals(3, scene.getAllSceneObjects().size(), "adding the root registers the whole tree");
        assertEquals(List.of(root), scene.getRootSceneObjects());
        assertEquals(Map.of("root", 1, "child", 1, "grandchild", 1), visits(scene));
    }

    @Test
    @DisplayName("an object put under another in the scene stops being a root")
    void parentedInTheSceneIsNoLongerARoot() {
        var scene = new Scene();
        var first = new Named("first");
        var second = new Named("second");
        scene.addSceneObject(first);
        scene.addSceneObject(second);
        assertEquals(List.of(first, second), scene.getRootSceneObjects());

        second.under(first);

        assertEquals(List.of(first), scene.getRootSceneObjects());
        assertEquals(Map.of("first", 1, "second", 1), visits(scene));
    }

    /** What lets a scene keep its roots instead of looking for them among all its objects every frame. */
    @Test
    @DisplayName("an object put under another, or out from under it, tells its scene")
    void reparentingTellsTheScene() {
        var scene = new Scene();
        var first = new Named("first");
        var second = new Named("second");
        scene.addSceneObject(first);
        scene.addSceneObject(second);

        second.under(first);
        second.transform().parent(null, false);

        assertEquals(List.of(second, second), scene.reparented);
        assertEquals(List.of(first, second), scene.getRootSceneObjects());
    }

    @Test
    @DisplayName("a child moved to another scene is a root there")
    void aChildInAnotherSceneIsARootThere() {
        var scene = new Scene();
        var other = new Scene();
        var root = new Named("root");
        var child = new Named("child").under(root);
        scene.addSceneObject(root);

        child.setScene(other);

        assertEquals(List.of(child), other.getRootSceneObjects());
    }

    @Test
    @DisplayName("before and after wrap every object of the tree, its children inside")
    void beforeAndAfterWrapEveryObject() {
        var root = new Named("root");
        var child = new Named("child").under(root);
        new Named("grandchild").under(child);
        new Named("sibling").under(root);
        List<String> log = new ArrayList<>();

        root.executeAll(object -> log.add(object.toString()),
                object -> log.add("(" + object),
                object -> log.add(object + ")"));

        assertEquals(List.of(
                "(root", "root",
                "(child", "child", "(grandchild", "grandchild", "grandchild)", "child)",
                "(sibling", "sibling", "sibling)",
                "root)"), log);
    }
}
