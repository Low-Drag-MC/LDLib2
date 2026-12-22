package com.lowdragmc.lowdraglib2.editor.ui.sceneeditor.sceneobject;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface IScene {
    @Nullable
    ISceneObject getSceneObject(UUID uuid);

    Collection<ISceneObject> getAllSceneObjects();

    /**
     * The objects a walk of the whole scene starts from: those not reached through a parent in this scene.
     * Adding an object registers its children as well, and {@link ISceneObject#executeAll} already goes down to
     * them, so a walk from every one of {@link #getAllSceneObjects()} would visit each one again for every
     * ancestor it has.
     */
    default List<ISceneObject> getRootSceneObjects() {
        var roots = new ArrayList<ISceneObject>();
        for (ISceneObject sceneObject : getAllSceneObjects()) {
            var parent = sceneObject.transform().parent();
            if (parent == null || parent.sceneObject().getScene() != this) {
                roots.add(sceneObject);
            }
        }
        return roots;
    }

    /**
     * Called when an object of this scene was put under another parent, or none.
     */
    default void onSceneObjectParentChanged(ISceneObject sceneObject) {
    }

    /**
     * Add a scene object to the scene root.
     */
    default void addSceneObject(ISceneObject sceneObject) {
        sceneObject.setScene(this);
    }

    default void removeSceneObject(ISceneObject sceneObject) {
        if (sceneObject.getScene() == this) {
            sceneObject.setScene(null);
        }
    }

    void addSceneObjectInternal(ISceneObject sceneObject);

    /**
     * Remove a scene object from the scene root.
     */
    void removeSceneObjectInternal(ISceneObject sceneObject);

}
