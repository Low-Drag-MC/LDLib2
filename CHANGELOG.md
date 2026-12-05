## v26.1.2.49
* Added copying and pasting graph nodes between graph views through the game's shared clipboard; nodes the target graph cannot hold are skipped with a notice, and pasted variables reuse one with the same id, or the same name and type, before a new one is made
* Added a custom font setting to editors (Settings > Appearance) that overrides the theme's fonts everywhere but in code editors and tooltips, and `StyleOrigin.USER` with `new Stylesheet(rules, StyleOrigin.USER)` for stylesheets of user preferences, which beat any theme rule but not values set from code
* Added multi-selection, marquee drag, batch actions, and wider inline rename to resource views and the asset browser
* Added a draggable width and zoom buttons, styleable in LSS, to the item library's description panel
* Added descriptions to graph variables, shown on their nodes
* Added `TransformGizmo#setOnDragStart` and `setOnDragEnd`, which is told whether the drag was cancelled
* Added settable snap increments (`snapTranslate`, `snapScale`, `snapRotate`) to `TransformGizmo`
* Improved curve and gradient sampling to allocate nothing per sample
* Fixed Paste missing from the graph and UI editor context menus once the copied node was deselected (#85)
* Fixed switching an editor's theme after cancelling its settings leaving the old theme applied as well
* Fixed a gizmo drag released outside the scene editor never ending
* Fixed `ExplicitCubicBezierCurve2` sampling 2D curves at the wrong X whenever their handles are not evenly spaced, and 3D `PerlinNoise` offsetting its seed along X instead of Z
* Fixed the item library popup opening under a dialog
* Fixed adaptive sizes on text elements and scroller views flipping and re-laying out every frame
* Fixed a graph panel collapsed from code keeping its toggle open
* Fixed animated scene camera turns swapping yaw and pitch
* Fixed a new or pasted graph variable taking a name another variable had been renamed to
* Fixed missing Chinese translations and untranslated resource provider names
