package com.lowdragmc.lowdraglib2.math;

import com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject.SceneObject;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransformLookAtTest {
    private static final float EPS = 1e-5f;

    private static Transform at(float x, float y, float z) {
        var transform = new SceneObject().transform();
        transform.position(new Vector3f(x, y, z));
        return transform;
    }

    private static void assertVector(Vector3f expected, Vector3f actual, String message) {
        assertTrue(expected.distance(actual) < EPS, message + ": expected " + expected + " actual " + actual);
    }

    /** Forward at the target, up as close to {@code up} as that allows. */
    private static void assertLooks(Transform transform, Vector3f target, Vector3f up) {
        var direction = new Vector3f(target).sub(transform.position()).normalize();
        assertVector(direction, transform.forward(), "forward points at the target");
        var expectedUp = new Vector3f(up).sub(new Vector3f(direction).mul(direction.dot(up))).normalize();
        assertVector(expectedUp, transform.up(), "up as close to the given one as forward allows");
        assertEquals(1f, transform.rotation().lengthSquared(), EPS, "a unit rotation");
    }

    @Test
    void forwardPointsAtTheTarget() {
        var up = new Vector3f(0, 1, 0);
        var tilted = new Vector3f(1, 1, 0).normalize();
        for (var target : List.of(new Vector3f(1, 2, -2), new Vector3f(6, 2, 3), new Vector3f(-4, 6, 8),
                new Vector3f(1, -5, 4))) {
            for (var u : List.of(up, tilted)) {
                var transform = at(1, 2, 3);
                transform.lookAt(target, u);
                assertLooks(transform, target, u);
            }
        }
    }

    @Test
    void lookingAlongNegativeZIsNoRotation() {
        var transform = at(0, 0, 0);
        transform.lookAt(new Vector3f(0, 0, -5));
        assertTrue(transform.rotation().equals(new Quaternionf(), EPS), transform.rotation().toString());
    }

    @Test
    void lookingAlongUpStillGivesARotation() {
        for (var target : List.of(new Vector3f(0, 7, 0), new Vector3f(0, -7, 0))) {
            var transform = at(0, 0, 0);
            transform.lookAt(target);
            assertTrue(transform.rotation().isFinite(), transform.rotation().toString());
            assertVector(new Vector3f(target).normalize(), transform.forward(), "forward points at the target");
        }
    }

    @Test
    void aTargetAtThePositionKeepsTheRotation() {
        var transform = at(1, 2, 3);
        var rotation = new Quaternionf().rotateY(0.7f);
        transform.rotation(rotation);
        transform.lookAt(new Vector3f(1, 2, 3));
        assertTrue(transform.rotation().equals(rotation, EPS), transform.rotation().toString());
    }

    @Test
    void aRotatedParentIsTakenIntoAccount() {
        var parent = at(4, 0, 0);
        parent.rotation(new Quaternionf().rotateXYZ(0.3f, 1.1f, -0.4f));
        var child = at(5, 1, 2);
        child.parent(parent);
        var target = new Vector3f(-3, 4, 9);
        child.lookAt(target);
        assertLooks(child, target, new Vector3f(0, 1, 0));
    }
}
