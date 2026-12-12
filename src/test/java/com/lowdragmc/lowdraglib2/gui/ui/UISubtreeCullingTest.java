package com.lowdragmc.lowdraglib2.gui.ui;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.IGUIContext.ScissorPlacement;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How a draw walks a tree against a context that places whole subtrees ({@link UISubtreeCulling}): what it passes
 * over, which elements skip their own scissor test, and where that knowledge stops being carried down.
 */
class UISubtreeCullingTest {
    @AfterEach
    void reset() {
        UISubtreeCulling.setOverride(null);
        UIElementRendererRegistry.clear();
    }

    @Test
    void aSubtreeOutsideTheScissorIsPassedOver() {
        var tree = new Tree();
        var context = new Context(ScissorPlacement.OUTSIDE, false);

        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        tree.root.drawInBackground(context);
        assertEquals(1, context.placed);
        assertEquals(0, context.tested);
        assertTrue(tree.leaf.isCulled(), "passed over with its ancestor");

        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.OFF);
        context.count();
        tree.root.drawInBackground(context);
        assertEquals(0, context.placed);
        assertEquals(Tree.SIZE, context.tested);
        assertTrue(tree.leaf.isCulled());
    }

    @Test
    void aSubtreePassedOverIsCulledUntilItIsDrawnAgain() {
        var tree = new Tree();
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        tree.root.drawInBackground(new Context(ScissorPlacement.INSIDE, true));
        assertFalse(tree.leaf.isCulled());
        tree.root.drawInBackground(new Context(ScissorPlacement.OUTSIDE, false));
        assertTrue(tree.leaf.isCulled(), "its own box was last drawn in view, its ancestor's subtree was not");
        tree.root.drawInBackground(new Context(ScissorPlacement.PARTLY, true));
        assertFalse(tree.leaf.isCulled());
    }

    @Test
    void aSubtreeInsideTheScissorSkipsEveryOwnTest() {
        var tree = new Tree();
        var context = new Context(ScissorPlacement.INSIDE, true);
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        tree.root.drawInBackground(context);
        assertEquals(1, context.placed, "the descendants carry the root's placement over");
        assertEquals(0, context.tested);
        assertFalse(tree.leaf.isCulled());
    }

    @Test
    void verifyCountsWhatThePlacementGotWrong() {
        var tree = new Tree();
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.VERIFY);

        var before = UISubtreeCulling.violations();
        var outside = new Context(ScissorPlacement.OUTSIDE, false);
        tree.root.drawInBackground(outside);
        assertEquals(Tree.SIZE, outside.tested, "verify walks what would be passed over");
        assertEquals(before, UISubtreeCulling.violations());
        tree.root.drawInBackground(new Context(ScissorPlacement.OUTSIDE, true));
        assertEquals(before + Tree.SIZE, UISubtreeCulling.violations(), "each drawn element is a violation");

        before = UISubtreeCulling.violations();
        var inside = new Context(ScissorPlacement.INSIDE, true);
        tree.root.drawInBackground(inside);
        assertEquals(Tree.SIZE, inside.tested, "verify tests what would skip its test");
        assertEquals(before, UISubtreeCulling.violations());
        tree.root.drawInBackground(new Context(ScissorPlacement.INSIDE, false));
        assertEquals(before + Tree.SIZE, UISubtreeCulling.violations(), "each culled element is a violation");
    }

    @Test
    void knowledgeIsNotCarriedPastAPoseOrScissorChange() {
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        var root = new UIElement();
        var layered = new UIElement();
        layered.getStyle().opacity(0.5f);
        layered.getStyleBag().compute(0);
        layered.addChildren(new UIElement(), new UIElement());
        root.addChild(layered);

        var unchanged = new Context(ScissorPlacement.INSIDE, true);
        root.drawInBackground(unchanged);
        assertEquals(1, unchanged.placed);

        var moved = new Context(ScissorPlacement.INSIDE, true);
        moved.onLayer = context -> context.pose.translate(4, 0);
        root.drawInBackground(moved);
        assertEquals(3, moved.placed, "the layer's children are placed under the layer's pose");
        assertEquals(0, moved.tested);

        var clipped = new Context(ScissorPlacement.INSIDE, true);
        clipped.onLayer = context -> context.scissor = new Object();
        root.drawInBackground(clipped);
        assertEquals(3, clipped.placed, "the layer's children are placed against the layer's scissor");
    }

    @Test
    void aContextThatCannotTellPlacesNothingInside() {
        var tree = new Tree();
        var context = new Context(ScissorPlacement.INSIDE, true);
        context.scissor = null;
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        tree.root.drawInBackground(context);
        assertEquals(Tree.SIZE, context.tested);
    }

    @Test
    void aTransformedDescendantKeepsItsAncestorsFromBeingPlaced() {
        var tree = new Tree();
        tree.leaf.getStyle().transform2D(new Transform2D().rotation(15));
        tree.leaf.getStyleBag().compute(0);
        var context = new Context(ScissorPlacement.OUTSIDE, false);
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        tree.root.drawInBackground(context);
        assertEquals(2, context.placed, "only the two subtrees not holding the leaf are placed, and passed over");
        assertEquals(3, context.tested, "the leaf and its ancestors are drawn, each testing itself");
    }

    @Test
    void anElementDrawingItsOwnContentsIsNeverPassedOver() {
        var root = new UIElement();
        var painter = new Painter();
        root.addChild(painter);
        var renderer = new PainterRenderer();
        UIElementRendererRegistry.register(Painter.class, renderer);
        var context = new Context(ScissorPlacement.OUTSIDE, false);
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);

        root.drawInBackground(context);
        assertEquals(1, renderer.drawn);
        assertEquals(0, context.placed);
    }

    @Test
    void aRendererRegisteredAfterTheBoundsWereWorkedOutIsHeeded() {
        var root = new UIElement();
        root.addChild(new Painter());
        var context = new Context(ScissorPlacement.OUTSIDE, false);
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);
        root.drawInBackground(context);
        assertEquals(1, context.placed);

        var renderer = new PainterRenderer();
        UIElementRendererRegistry.register(Painter.class, renderer);
        root.drawInBackground(context);
        assertEquals(1, renderer.drawn);
    }

    @Test
    void childrenAddedWhileDrawingWorkOutTheirOwnPlace() {
        var root = new UIElement();
        var grower = new Grower();
        grower.addChild(new UIElement());
        root.addChild(grower);
        var context = new Context(ScissorPlacement.INSIDE, true);
        UISubtreeCulling.setOverride(UISubtreeCulling.Mode.ON);

        root.drawInBackground(context);
        assertEquals(2, grower.getChildren().size());
        assertEquals(3, context.placed, "the root, then each of the grown subtree's children");
        context.count();
        root.drawInBackground(context);
        assertEquals(1, context.placed, "grown no more, the root's placement carries over again");
    }

    /** A root with two children of two children each; {@link #leaf} is one of the grandchildren. */
    private static final class Tree {
        static final int SIZE = 7;
        final UIElement root = new UIElement();
        final UIElement leaf = new UIElement();

        Tree() {
            root.addChildren(new UIElement().addChildren(leaf, new UIElement()),
                    new UIElement().addChildren(new UIElement(), new UIElement()));
        }
    }

    private static final class Painter extends UIElement {
    }

    private static final class PainterRenderer implements UIElementRenderer<Painter> {
        int drawn;

        @Override
        public void drawContents(Painter element, IGUIContext context) {
            drawn++;
            UIElementRenderer.super.drawContents(element, context);
        }
    }

    private static final class Grower extends UIElement {
        private boolean grown;

        @Override
        protected void drawBackgroundAdditional(IGUIContext context) {
            if (grown) return;
            grown = true;
            addChild(new UIElement());
        }
    }

    private static final class Context implements IGUIContext {
        final Matrix3x2fStack pose = new Matrix3x2fStack(4);
        final ScissorPlacement placement;
        final boolean inside;
        @Nullable
        Object scissor = new Object();
        @Nullable
        Consumer<Context> onLayer;
        int placed;
        int tested;

        Context(ScissorPlacement placement, boolean inside) {
            this.placement = placement;
            this.inside = inside;
        }

        void count() {
            placed = 0;
            tested = 0;
        }

        @Override
        public ScissorPlacement placeInScissor(float minX, float minY, float maxX, float maxY) {
            placed++;
            return placement;
        }

        @Override
        public @Nullable Object scissorIdentity() {
            return scissor;
        }

        @Override
        public boolean isInsideScissor(float minX, float minY, float width, float height) {
            tested++;
            return inside;
        }

        @Override
        public Matrix3x2f currentPose() {
            return pose;
        }

        @Override
        public void pushTransform(Transform2D transform, UIElement element) {
            pose.pushMatrix();
        }

        @Override
        public void popTransform(Transform2D transform) {
            pose.popMatrix();
        }

        @Override
        public void pushVisualLayer(UIElement element) {
            pose.pushMatrix();
            if (onLayer != null) onLayer.accept(this);
        }

        @Override
        public void popVisualLayer() {
            pose.popMatrix();
        }

        @Override
        public void drawTexture(IGuiTexture texture, float x, float y, float width, float height) {
        }

        @Override
        public void enableScissor(float x, float y, float width, float height) {
        }

        @Override
        public void disableScissor() {
        }

        @Override
        public int getElementColor() {
            return -1;
        }

        @Override
        public void setElementColor(int color) {
        }

        @Override
        public void resetElementColor() {
        }
    }
}
