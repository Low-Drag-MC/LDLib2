package com.lowdragmc.lowdraglib2.gui.ui.rendering;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;

public interface IGUIContext {
    Matrix3x2f currentPose();

    void pushTransform(Transform2D transform, UIElement element);

    void popTransform(Transform2D transform);

    boolean isInsideScissor(float minX, float minY, float width, float height);

    void drawTexture(IGuiTexture texture, float x, float y, float width, float height);

    void enableScissor(float x, float y, float width, float height);

    void disableScissor();

    void pushVisualLayer(UIElement element);

    void popVisualLayer();

    int getElementColor();

    void setElementColor(int color);

    void resetElementColor();

    /**
     * Where a box, in the screen space {@link #isInsideScissor} takes, lies against the scissor box in force. Lets
     * a whole subtree be passed over, or drawn without each element testing itself; {@link ScissorPlacement#PARTLY}
     * is always a safe answer, and the one a context that cannot tell gives.
     */
    @ApiStatus.Internal
    default ScissorPlacement placeInScissor(float minX, float minY, float maxX, float maxY) {
        return ScissorPlacement.PARTLY;
    }

    /**
     * The scissor box in force, to be compared by identity alone: the same object until another box is pushed over
     * it or it is popped. Null when this context cannot tell.
     */
    @ApiStatus.Internal
    @Nullable
    default Object scissorIdentity() {
        return null;
    }

    enum ScissorPlacement {
        /** No box within it passes {@link IGUIContext#isInsideScissor}. */
        OUTSIDE,
        /** Some boxes within it may pass and some may not, or that is not known. */
        PARTLY,
        /** Every box within it, even an empty one, passes {@link IGUIContext#isInsideScissor}. */
        INSIDE
    }
}
