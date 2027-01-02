## v26.1.2.54
* Added editors for curves and gradients: `CurveCanvas` with `CurveTools` (several curves at once, tangent modes, presets, typed values) and `GradientEditor` (presets, HDR brightness), with `CurveKeys` and `GradientKeys` to edit them from code
* Added `Popup` for what opens on top of a UI: it closes by Esc or a click beside it, and whoever had the focus before gets it back; menus, dialogs, selectors and color pickers use it and stay on the screen
* Added Enter to confirm dialogs, but not those that ask before something is deleted; `Dialog#setConfirmOnEnter` turns it on and off
* Added a filter to selectors with many entries, scrolling to menus higher than the screen, and Tab to go from one text field to the next
* Added a search over all pages of the resource panel; Enter goes to the next page with a match
* Added keywords (`<name>.keywords` in language files), several words and ranking to the search of item libraries; searches for blocks, items and entities also put the best match first and work by keyboard
* Added graph editor panels that remember where they are, with "Reset Panels" in the context menu
* Added fixes to the log of a graph (`GraphLogger#fix`), shown as buttons; nodes the log complains about are outlined, and a click on a message goes to its node
* Added hooks for graph editors: `Node#getFieldDisplayName` and `onDefineCommonPorts`, `GraphView#toSave` and `dropWireOutside`, `PortElement#getDropArea`
* Added `BuiltinResourceProvider#addLazyResource` for resources that are only made once somebody asks for them, and `HistoryView#attach` for steps that are undone and redone with another one
* Added `DummyWorld#setBrightness` for dark scenes
* Added layout features of the new Taffy, in LSS, code and the UI editor: `float` and `clear`, `flex-wrap: balance` with `flex-line-count`, `safe` alignment (`justify-content: safe center`), `display: flow-root` and `position: static`
* Added `ModularUI#setDrawTooltipsWhileCarrying` to draw tooltips while the cursor carries an item
* Added a live UI test client (`-PldTestLive`) that takes over changed code and resources without a restart, and slow motion and smooth view turns to UI recordings; test clients no longer take the focus and the mouse
* Improved layouts by updating Taffy to 1.2.0, which is closer to browsers: content-sized, wrapped and percentage sizes that came out wrong, and sizes that differed after a change from those of a fresh layout. In a row that is only as high as its content and centers it, `height: 100%` now is the height of the element's own content, as in browsers; `align-self: stretch` fills the row
* Improved number fields: a click selects the number, Enter confirms it, Esc takes it back, Ctrl makes dragging finer, and values out of the range become the nearest one in it
* Improved the undo history of inspectors: what one drag or one typing changes is one step
* Improved subgraphs made from a selection: ports are named after what they are for, with one for each value, and new inputs start with the value their variable was declared with
* Improved F in graphs to frame what is selected, and resource files to be shown and opened while no project is
* Fixed auto layout crashing in graphs where a node or wire had been deleted
* Fixed graphs that refer to each other crashing the editor or overwriting each other's changes, and subgraphs within a graph of another resource type not being found
* Fixed changes to graphs opened within others being lost; leaving or closing them asks to save, and Save saves every graph of the tab that has changes
* Fixed the first graph of a session losing the values of its own types, and values of a missing type being lost when the graph is saved
* Fixed keys going nowhere after the focused element was removed, dialogs closing twice, and dialogs that are closed while they are dragged forgetting their size and position
* Fixed the selected tab being out of sight, menus of graph views opening partly outside of the screen, and the name of a new resource being typed behind the resource selector
* Fixed an empty stripe below tabs when more of them are open than fit, like in the debugger, and scroll views that fit their content being too small for it once their scroll bar appears
* Fixed `grid-template-areas` being saved with wrong rows and columns, and rows and columns of only `.` cells being dropped
* Fixed two keys of a gradient at the same time giving NaN
