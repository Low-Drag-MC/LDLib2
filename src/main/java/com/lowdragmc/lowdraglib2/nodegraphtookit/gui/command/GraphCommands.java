package com.lowdragmc.lowdraglib2.nodegraphtookit.gui.command;

import com.lowdragmc.lowdraglib2.editor.resource.IResourcePath;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.GraphElementModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.IMovable;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.Model;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.graph.GraphModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wiget.PlacematModel;
import com.lowdragmc.lowdraglib2.nodegraphtookit.model.wiget.StickyNoteModel;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

public final class GraphCommands {
    public static class DeleteElementsCommand extends UndoableGraphCommand {
        public static final Component NAME = Component.translatable("graph.commands.delete");
        public List<GraphElementModel> elementsToDelete;

        public DeleteElementsCommand(List<GraphElementModel> elementsToDelete) {
            this.elementsToDelete = elementsToDelete;
        }

        @Override
        public void execute() {
            if (elementsToDelete.isEmpty()) return;
            graphModel.deleteElements(elementsToDelete);
            // todo
            elementsToDelete = Collections.emptyList();
        }

        @Override
        public Component getCommandName() {
            return NAME;
        }
    }

    /**
     * Moves every element by the same offset.
     *
     * <p>The offset is applied verbatim — snapping is the caller's business, and
     * {@link com.lowdragmc.lowdraglib2.nodegraphtookit.gui.GraphView#resolveDragOffset} has already
     * done it for a drag. It used to be re-derived here, per element: that pulled each one towards
     * its own nearest grid line and so changed the distances <em>between</em> them, which turned
     * dragging a tidy row of nodes into un-tidying it, and let a drop land somewhere the drag
     * preview never showed.</p>
     */
    public static class MoveElementsCommand extends UndoableGraphCommand {
        public static final Component NAME = Component.translatable("graph.commands.move");
        private final List<Model> movables;
        private final Vector2f localOffset;

        public MoveElementsCommand(List<Model> movables, Vector2f localOffset) {
            this.movables = movables;
            this.localOffset = localOffset;
        }

        @Override
        public void execute() {
            for (var model : movables) {
                if (model instanceof IMovable movable) {
                    movable.setPosition(localOffset.add(movable.getPosition(), new Vector2f()));
                }
            }
        }

        @Override
        public Component getCommandName() {
            return NAME;
        }
    }

    public static class ResizeElementCommand extends UndoableGraphCommand {
        public static final Component NAME = Component.translatable("graph.commands.resize");
        private final PlacematModel model;
        private final Vector2f position;
        private final Vector2f size;

        public ResizeElementCommand(PlacematModel model, Vector2f position, Vector2f size) {
            this.model = model;
            this.position = position;
            this.size = size;
        }

        @Override
        public void execute() {
            model.setPosition(position);
            model.setSize(size);
        }

        @Override
        public Component getCommandName() {
            return NAME;
        }
    }

    public static class PasteElementsCommand extends UndoableGraphCommand {
        public static final Component NAME = Component.translatable("ldlib.gui.editor.menu.paste");
        private final GraphModel.CopyPasteData data;
        private final Vector2f positionOffset;
        private final Predicate<IResourcePath> acceptsExternalPath;

        public PasteElementsCommand(GraphModel.CopyPasteData data, Vector2f positionOffset) {
            this(data, positionOffset, path -> true);
        }

        /**
         * @param acceptsExternalPath external subgraph nodes whose path this rejects are left out of
         *                            the paste, see {@link GraphModel#pasteElementsWithMap(GraphModel.CopyPasteData, Vector2f, Predicate)}
         */
        public PasteElementsCommand(GraphModel.CopyPasteData data, Vector2f positionOffset,
                                    Predicate<IResourcePath> acceptsExternalPath) {
            this.data = data;
            this.positionOffset = positionOffset;
            this.acceptsExternalPath = acceptsExternalPath;
        }

        @Override
        public void execute() {
            var result = graphModel.pasteElementsWithMap(data, positionOffset, acceptsExternalPath);
            // Select the pasted elements
            view.clearAllSelected();
            view.rebuildGraphUI();
            for (var element : result.elements()) {
                view.addSelected(element);
            }
            if (!result.skipped().isEmpty()) {
                view.notifyPasteSkipped(result.skipped());
            }
        }

        @Override
        public Component getCommandName() {
            return NAME;
        }
    }

    public static class CreatePlacematCommand extends UndoableGraphCommand {
        public static final Component NAME = Component.translatable("graph.commands.create_placemat");
        private final String name;
        private final Vector2f position;
        private final Vector2f size;

        public CreatePlacematCommand(String name, Vector2f position, Vector2f size) {
            this.name = name;
            this.position = position;
            this.size = size;
        }

        @Override
        public void execute() {
            var placemat = graphModel.createPlacemat(name, position, size);
            view.clearAllSelected();
            view.addSelected(placemat);
        }

        @Override
        public Component getCommandName() {
            return NAME;
        }
    }

    public static class CreateStickyNoteCommand extends UndoableGraphCommand {
        public static final Component NAME = Component.translatable("graph.commands.create_sticky_note");
        private final Vector2f position;

        public CreateStickyNoteCommand(Vector2f position) {
            this.position = position;
        }

        @Override
        public void execute() {
            var stickyNote = graphModel.createStickyNote(position);
            view.clearAllSelected();
            view.addSelected(stickyNote);
        }

        @Override
        public Component getCommandName() {
            return NAME;
        }
    }
}
