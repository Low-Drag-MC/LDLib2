# ChangeLogs
## v26.4.2.54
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
## v26.4.2.53
* Moved to Minecraft 26.4.1, which is required now; 26.4 is no longer supported
* Added `ModularUI#screenBackground(ScreenBackground)` to draw one of vanilla's backgrounds behind a UI (`DIMMED`, `BLURRED`) or none (`NONE`), for menu screens and plain ones
* Added custom menu and screen classes for container UIs: override `createUIMenu` and `getUIScreenFactory` of `BlockUI`, `HeldItemUI` or `IContainerUIHolder`
* Added a simulated network delay to UI tests (`ScenarioBuilder#networkDelay`)
* Improved hovering in large UIs: only the elements a rule selects by the hover are matched against the stylesheets again, instead of the whole UI
* Improved saving and loading persisted objects: what a class saves is looked up once, and nested objects are no longer encoded one more time per level
* Fixed menu screens not dimming the game behind them as vanilla's do; a UI with `ScreenBackground.NONE` keeps it bright
* Fixed graph variables not being draggable from the blackboard, or within it, while the graph is docked in an editor (since v26.4.2.51), and ones dropped onto a port not being wired to it
* Fixed resources referenced by their location, such as the template of a HUD, not being read from the game folder, and the empty UIs shown in their place crashing the game by sharing one root element
* Fixed LSS selectors: every combinator after a `>` meaning child, and states without a base selector, such as `:not(:disabled)`, matching nothing
* Fixed a stylesheet added again leaving old values behind, a style listener that keeps changing styles freezing the game, and removed elements staying in memory until the menu closes
* Fixed elements not being found by their id after their state is restored
* Fixed loading enum fields from several threads at once hanging the game

## v26.4.2.52
* Added JOML double vectors (`Vector2d`, `Vector3d`, `Vector4d`) to synced and persisted fields, configurators and graph ports, with codecs in `LDLibExtraCodecs`
* Added `GraphModel#adaptConstantValue` to convert a port's value when its type changes to one the value no longer fits; by default such a port resets to its default
* Added `TypeHandleHelpers.setCustomCodec`, a codec every constant of a type persists with, so constant nodes and variables keep values outside the class the type resolves to
* Improved nine-slice and tiled sprites by submitting each as one GUI element, which cuts the UI CPU time of sprite-heavy screens, e.g. a page of item slots from 7.5 to 0.7 ms per frame
* Improved the number of draws a GUI takes by picking the layer of every element from the pixels it covers and what it is drawn with, instead of Minecraft's own search: a graph of 100 nodes takes 16 draws instead of about 550 and less than a third of the CPU time; also applies to vanilla screens and other mods, and can be turned off with the client config `rendering.uiBatching`
* Improved lines and graph wires by drawing them as quads, so any number of them share a draw; `LDLibRenderPipelines.GRAPH_WIRE` takes quads now
* Fixed graph ports falling out of step with a node definition that changes their type, codec, default or serialization (from an option or a newer version of the node): retyped ports losing their settings or misreading their saved value on load, and values saved before a port had a codec failing to load and costing the port its wires
* Fixed loaded ports losing their wires over a stale or unreadable saved default; a port's default is now always its definition's, and a saved value the port's codec rejects resets it to that default
* Fixed elements in scaled or panned views being sorted under what they cover by a fraction of a pixel
* Fixed translucent and masked elements being drawn up to a few pixels off, and what is clipped in them being cut in the wrong place, in windows whose size is not a multiple of the GUI scale or that have a GUI scale of their own
* Fixed enchanted items standing still in translucent and masked elements
* Fixed the game hanging on some tiled sprites whose borders are larger than the sprite
* Fixed the collapse arrow of graph nodes being cut off under most themes
* Fixed nested objects in the scene editor being ticked, drawn and sent mouse events once more for every ancestor
* Fixed parallel UI test runs sharing the OS clipboard, reading each other's copies and overwriting the user's

## v26.4.2.51
* Hello 26.4
* Fixed clicking a container UI outside the container's bounds throwing the carried item, whether or not an element there took the click
* Fixed configurator edits in the editor's undo history: a list item edit recorded as two entries, separate edits of one row merged into one, and pasting onto vector rows not recorded

## v26.3.2.50
* Added layered asset files: a namespace's files are read from the game directory's `ldlib2/assets/<namespace>/`, then resource packs, then mod jars, so assets a mod ships can be browsed and referenced; they are read-only, and a copy saved into your folder overrides them
* Added asset mounts (`-Dldlib2.assets.<namespace>=<folder>`, `AssetMounts`) to keep a namespace in a folder of its own, such as a mod's source folder in dev, and file dialogs over several root folders
* Improved large UIs by skipping off-screen subtrees when drawing and hit testing and idle subtrees when ticking, so long trees and lists draw and tick many times faster
* Improved resizing resource views to keep their cells and thumbnails instead of rebuilding them
* Fixed server tick listeners throwing when only one propagation phase listens
* Fixed multi-selection issues in resource views: stale panels and no undo after deleting loaded resources together, Shift+click ranges, keyboard focus after a rename, the marquee offset, and Delete in the resource selector
* Fixed a new or pasted graph variable taking a name another variable had been renamed to
* Fixed `Transform#lookAt` giving the wrong rotation since JOML 1.10.9

## v26.3.2.49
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

## v26.3.2.47
* Added resource groups: `Resources.builder().group(...)` puts several resource types behind one tab of the resource view, which opens a reorderable panel of its types
* Added a HUD preview to the UI editor, at the game screen's size over a live copy of the game, and an "Add a New HUD" preset with named screen regions
* Added reading resources safely from worker threads, and `ResourceInstance#release` and `keep` to let go of what was read while still handing it out to whatever holds it; `getBuiltinProviders` and `getCustomProviders` now return read-only maps
* Added `GizmoView`, so a transform gizmo can be drawn and dragged outside a scene editor, and `TransformGizmo#setHandleFilter` to offer only some of its handles
* Added `StructuredTagEditor#setExpanded` and `isExpanded` to fold entries from code; a new entry now opens into view, selected and ready to be named
* Added nodes of the source node's group first in a wire drag's recommendations, which also no longer open scrolled down
* Added `ScenarioOptions#skipUnless`, so a UI test scenario can report itself skipped with a reason instead of failing
* Fixed resource panels rescanning their folder every tick (now once a second), and resource files being read a byte at a time
* Fixed a failed save shown as a success with the editor closing anyway, and Save As on a folder closing without saving
* Fixed exiting an editor leaving its project open and the editor behind
* Fixed an editor closed by Esc, the server or another screen keeping its own gui scale, and a closed one still taken as shown
* Fixed copying a builtin resource named with a colon crashing the game
* Fixed dropdown dialogs of selectors and search fields staying narrow in a zoomed-in graph, long previews running under the dropdown arrow, and dialogs at the screen edge laying out again every frame
* Fixed narrow text fields showing the end of their text and keeping a scroll they no longer need, number fields taking a drag while inactive, and fields staying marked as error after a value set from code
* Fixed gizmo plane and ring drags flipping the target once the cursor passed the plane's horizon, and the gizmo bar losing its tool when a key picked another
* Fixed closing the selected tab selecting an arbitrary one instead of the one selected before it
* Fixed a scroller's thumb staying put when its range changed
* Fixed UI test worlds not freezing their time of day, weather and mob spawning, so a long run reached night

## v26.3.2.46
* Added compact counts to item slots past three digits, with the full count in the tooltip
* Fixed fields held back by `@ConditionalSynced` never being saved, and array fields re-sending after their elements changed
* Fixed a saved editor layout without one of the editor's panes crashing the next layout load, and docked views going missing when a layout rearranged the panes
* Fixed scenes making the game rebuild its chunk section buffers every frame while it draws the world by multi-draw indirect
* Fixed SDF rects cutting off their anti-aliased edge
* Fixed compact numbers, such as fluid slot amounts, never showing their decimal
* Fixed text fields keeping their old placeholder after it changed
* Fixed `LocalizationUtils.exist` answering false for every key, so enum constants never picked up their translations
* Fixed uitest clients left running when the game never exits

## v26.3.2.45.a
* Added improved transparency to scenes: while the game uses it, a `WorldSceneRenderer` draws its translucent blocks and features through the order-independent transparency phases, as the level does. `setFollowImprovedTransparency(false)` keeps a scene blending classically, as do orthographic scenes and scenes drawn without depth

## v26.3.2.45
* Added `MarkStrategies`, a registry of cheap ways to tell whether values of a class changed, and `IContentVersion` for values that count their own changes
* Added `UIRecording`, scripted UI videos with a smooth pointer, click and key overlays, captions and zooms, run with `-PldRecord`, on OpenGL and Vulkan alike
* Added a gui scale of their own to OS windows, picked by right-clicking a floated tab or from View > Window Size
* Added `UIElement#reorderChildren`, which puts an element's children in a new order without detaching them, so focus and running animations survive it
* Added `UIElement#getContentHost`, the element that children added from outside belong in, which for a `ScrollerView` is its inner container
* Added `ModularUI#addFrameCallback` and `removeFrameCallback`, for work that has to run every frame before styles and layout are computed
* Improved async sync to send one packet per chunk each period, and to leave the changes of chunks nobody watches unencoded until someone does, while still saving them
* Improved async sync to call `setChanged` once per block entity per period instead of once per changed field
* Improved change detection of managed fields, comparing NeoForge's item, fluid and resource stack handlers slot by slot instead of serializing them every period, comparing collections and maps of strings, numbers, enums and registry entries directly, and encoding codec marked fields once instead of twice when they change
* Improved attaching and detaching async logics to constant time, so unloading many block entities at once no longer stalls the server
* Improved `UIElement#getOrCreateMessageRPC` so subclasses can call it, and register the named-message RPC from their constructor on both sides
* Improved a cancelled scene compile to stop at the next block rather than at the end of its block group
* Improved the editor's "minimized" toast to update the one already showing instead of queueing another
* Improved UI test frame waits to allow time for each frame rather than a fixed timeout, so several test clients on one GPU no longer time out
* Fixed translucent and masked elements in an OS window of another gui size being squeezed or stretched to the game window's
* Fixed a scene compile cancelled while still running writing into, or freeing, the buffers the next compile builds into
* Fixed null elements of managed lists and sets loading back as `_NULL_` or as a copy of the element before them
* Fixed item and fluid stack marks sharing component maps with the live stacks
* Fixed sync holders without RPC never leaving the async thread
* Fixed closing an OS window leaving its UI alive, which leaked it and skipped the editor's teardown
* Fixed an editor popped out from code being pulled back into the game window by its settings
* Fixed the UI editor losing JEI after docking back from its own window
* Fixed adaptive scrollers laid out empty never growing, which hid floating windows' tab strips
* Fixed picking a context menu entry leaving focus on the closed menu, so shortcuts did nothing afterwards
* Fixed an element whose id changed after it was added to a UI no longer being found by that id
* Fixed labels and progress bars keeping their tick listener after their data source was unbound
* Fixed `runParTest` and `runMpTest` building the same files from several child builds at once, failing in projects with subprojects, and reporting an earlier run's result when a run died before writing its own
* Fixed UI templates printing a blank line to the console
* Fixed UI test worlds not freezing time, weather, mob spawning and fire, their game rules being set by names that no longer exist
* Fixed recipe viewers being kept on the exclusion areas of a UI's first layout, however its elements moved afterwards

## v26.3.2.43
* Added `@ManagedCodec`, which saves and syncs a managed field with a codec of your own instead of the accessor registered for its type, from methods a subclass can override
* Added `SceneLighting` and `Scene#setLighting`, for choosing how a scene lights its entities and block entities
* Added highlighting where files dragged in from outside the game would be dropped
* Added popping an editor window out into its own OS window
* Added global search and using a folder as a resource provider in the asset browser, and search and sort in resource grids
* Added project types deciding how their files open and adding their own entries to the asset browser's menu
* Added dropping another view's drag payload on an asset browser folder, for an editor to write it there as a file
* Added undo and redo for adding, removing, pasting and moving elements in the UI editor
* Added debugging a running UI editor simulation with the UI debugger, by F12 inside it or from the target picker
* Added Ctrl+A to select all in the graph view
* Added window dialogs remembering the size they are resized to, and fitting themselves to the screen
* Added translating an enum's selector entries by `<enum class>.<CONSTANT>` keys
* Added configurators remembering the field they edit, taking menu entries from the groups around them, and drawing a value as overridden
* Improved the file dialog with a path to jump to and the system folder picker (thanks @spawner1145)
* Improved shortcut commands to bubble from the focused element up to the view that handles them, so copy, paste and undo still reach a view whose child has the focus (thanks @spawner1145)
* Improved the gizmo so a right-click cancels a drag, and the trackball no longer turns as soon as it is pressed
* Improved the asset browser to stop rebuilding for other folders' providers or twice per change, and to find a resource's entry without reading every one listed before it
* Improved UI test runs to play in a game directory of their own, emptied first, so a developer's run/ neither affects them nor collects what they leave behind
* Fixed block entities and entities behind glass or water in a scene not showing
* Fixed name tags, flames, thrown items and the like in a scene not turning to the scene's camera
* Fixed a scene lighting its entities and block entities by whatever was drawn before it; they are now lit as in the world by default
* Fixed a cached scene's blocks vanishing for good once it was recompiled, and each recompile leaking the GPU buffers it replaced
* Fixed a graph or UI editor opened from the resource panel landing behind the Scene tab, and opening a resource that is already open giving it a second editor instead of bringing its tab forward
* Fixed UI editor undo not bringing back a removed tab's content, and not reverting a property change when another kind of edit was made in between
* Fixed the asset browser's search running on after it was closed, and a file in a folder no provider covers being read twice, with graphs there failing to save
* Fixed a shortcut key being kept from the game whenever a view merely listened for its command, rather than only when one acted on it
* Fixed the file dialog failing to jump to a path it shows itself, and navigating outside its root folder
* Fixed a submenu flipped over its parent menu drawing under that menu's entries
* Fixed tree lists leaving a removed child's row behind when folded, unselecting rows that stay through a re-diff, and not following a flattened root's top rows
* Fixed a tree list row's arrow selecting its row when clicked and turning it a third time when double-clicked
* Fixed unbinding a data source or an observer leaving its tick listener behind (thanks @Darkona)
* Fixed an empty fluid slot showing no tooltip (thanks @Darkona)
* Fixed scene gizmos and overlays being covered by particles
* Fixed a crash when loading an ingredient slot from XML (thanks @vladisfaer)
* Fixed a disabled panel, such as a read-only inspector, still letting its fields, pickers, dialogs, paste and reordering change values, while foldouts, scrolling and selection keep working
* Fixed renaming a resource to a name its provider cannot store deleting the resource, and a removed file resource being read back when one was made again under its path
* Fixed the asset browser losing track of a folder spelled differently from its root, of providers added or removed elsewhere, and of the path of a resource dragged out of a folder with no provider
* Fixed graph and UI editor tabs showing the file's type suffix and not following a rename made elsewhere or undone
* Fixed a node defined inside another node's definition taking the outer node's later ports and options
* Fixed an option that changes a node's ports or options leaving the inspector with the old ones
* Fixed a graph's own variable declaration type being discarded when its variables were read back
* Fixed menus staying 120 wide, with longer entries cut off or spilling out
* Fixed lines drawn into a scene smaller than the window coming out thinner than their width
* Fixed pasting into a text field taking only text copied inside the game, not from other applications

## v26.3.2.41
* Hello 26.3

## v26.2.2.41
* Added a configurable keymap framework for the editor, with rebindable chords, key contexts and a settings page
* Added auto layout to the graph's contextual menu, with layered, grid and force-directed algorithms, and placemats arranged either as one box or from the inside out
* Added selectable wire route styles — curved, octilinear, orthogonal and straight
* Added a Get/Set choice when a variable is dropped on a graph that can write one
* Added canAuthorLiteral, so the item library defaults to the supported types a literal can be authored of
* Added authored tooltips to port builders, matching option builders
* Added a node option API for keeping an option out of the inspector, the opposite of showInInspectorOnly
* Added an lss sprite wrap mode, kebab-case enum values and rect corner segments
* Improved graph snapping to take a node by whichever of its four edges is nearest, and to line it up with the edges and centres of nearby elements behind a guide
* Improved the graph view to remember its snapping and wire style per graph type
* Improved the resource view's tab strip to be resizable, wrapping, reorderable by drag and placeable on any of the four sides, remembered per editor
* Improved the graph toolbar tooltips to show the chord each action is bound to
* Improved a read-only graph to still offer the wire style picker, which decides how the graph is drawn rather than what it holds
* Fixed the game crashing when a UI element was clipped away to nothing, which 26.2's render pass rejects where the old one drew nothing
* Fixed a contextual menu with two separators losing the one in its middle
* Fixed a code editor letting the keys it acts on bubble on to the container's shortcuts, and swallowing Ctrl+Tab to type an indent
* Fixed a client being unable to join a server that does not have LDLib (thanks @TcatHeBlueCreper)
* Fixed dragging several elements at once changing the spacing between them
* Fixed a ResourceProvider crash
* Fixed the item stack configurator crashing on a null stack, which the block state one already survives
* Fixed minimizing an editor window without an id crashing the game
* Fixed every editor sharing one recent projects list instead of keeping its own project types
* Fixed a search box offering only the value already chosen until a character was typed
* Fixed a focused text field letting the keys it types bubble on to the container's shortcuts
* Fixed a loaded constant keeping the type it was saved under instead of following its pin's declared type
* Fixed a freshly opened graph drawing its wires at the layer's old offset until a node was dragged
* Fixed the headless test harness disabling the early window on machines that have a display

## v26.2.2.39
* Added six themes — dusk, carbon, mint, plum, paper and latte — one design over four dark palettes and two light
* Added free movement and uniform scaling from the transform gizmo's centre box
* Added planar scale handles that scale the two axes they span
* Added headless UI test runs
* Added more builtin lss
* Improved the rotation gizmo to draw only the near half of each ring, over a faint ball outline
* Improved the planar handles by moving them further out from the centre
* Improved the parallel and multi-process test runs to come up on the backend `-PgraphicsBackend` pinned
* Fixed a UI in its own window being clipped to the game window's size
* Fixed a UI test run stopping at NeoForge's mod loading warning screen, which any mod in the runtime can raise
* Fixed the transform gizmo's size and picking under an orthographic camera
* Fixed a scene click being broadcast to every interactable instead of the nearest one
* Fixed an option being invisible in the inspector
* Fixed JEI leaking into the published pom as a runtime dependency
* Fixed datagen crashing because it reached for a Minecraft instance it never has
* Fixed a class-path failure reporting the previous run's result as a pass

## v26.2.2.38
* Added moving the UI debugger into its own window, and inspecting any window from it
* Added parallel UI test runs across several client processes
* Added read-only graph viewing and a copy-to-provider dialog
* Added a reusable ItemLibraryPanel split out of the node graph's item library
* Added ITransform so the scene gizmo can drive anything with a transform
* Improved the JEI integration to use only JEI's public API, so a JEI update no longer breaks it
* Improved the rotation gizmo with screen and trackball handles, and rings that are easier to grab
* Improved OS-level windows with always-on-top and remembered bounds
* Improved the item library to recommend same type ports first
* Improved the two-way ScrollerView to swap the scroll wheel's axes with shift
* Fixed a recipe slot always reporting itself to JEI as render-only, ignoring its IngredientIO
* Fixed a tooltip in a floating window being kept inside the game window
* Fixed builtin UI resources not being openable
* Fixed a test selection that matched nothing reporting a passing run

## v26.2.2.37
* Fixed the resource selector dialog resetting the GUI scale to auto
* Added wire reroute points to the node graph toolkit
* Added MultiPlayer test for dedicated server + clients.
* Fixed cross modular animations
* Improved editor asset browser qol

## v26.2.2.36
* Fixed missing update packet
* Moved JEI calls to use APIs
* Improved view container APIs

## v26.2.2.35
* Improved Auto Tests in the background without taking focus or the physical mouse
* Added DataBindingBuilder hooks
* Improved graphview api
* Routed UIElement modifier checks through a swappable key state source
* Added level of detail and an adaptive grid to the graph view
* Added an in-client UI test harness
* Added hosting a ModularUI in its own OS-level window
* Added dock pane maximize, tab context menus and floating editor views
* Added UI test scenarios for pane maximize and floating windows
* Cached directory listings and made the file tree follow the file system
* Moved the asset browser grid onto the single-pass directory listing
* Rendered scenes into the surface being drawn on rather than the game window
* Added capturing a floating window's own framebuffer in the UI test harness
* Added project icon
* Improved Clipped UI elements against the render target's pixel
* Fixed Closed the gui renderers a floating window and a visual layer leaked

## v26.2.2.33
* Refactored resource file paths to a game relative form
* Added direct file resolution for resource paths without a provider
* Added slider ui element
* Improved the resource container with a bottom bar and reusable cells
* Added an asset browser to the resource view
* Refactored HDR color support
* Improved Menu to keep open when clicking a toggle entry
* Added external file drop to import resources
* Added sorting and resource type filtering to the asset browser
* Improved graph view default max scale
* Added opening projects from the asset browser
* Added recent projects and remembering the asset browser folder per projects
* Improved xei tooltips display
* Improved LocalSlot to support unlimited stack
* Fixed immediately appending tooltip

## v26.2.2.31
* Added smooth font rendering
* Fixed style resolve crash
* Improved resource dialog searching
* Improved ItemLibrary qol
* Improved FileDialog
* Minor Fixes

## v26.2.2.29
* Fixed EnumAccessor weekmap
* Improved the TreeList to support reordering dragging
* Improved ngt qol
* Fixed camera movement
* Fixed BlockLibrary name
* Improved transform gizmo
* Cached dialogAnchor Pos to remove dialog
* Added fallback missport for ngt deserialization and improved save api
* Bumped up jei compat

## v26.2.2.28
* Improved ngt qol

## v26.2.2.27.a
* Fixed vanilla tooltip rendering missing

## v26.2.2.27
* Improved draw lines smoothness
* Improved LDShaderInstance APIs
* Fixed TextField selection with font size/bold
* Improved model loading
* Improve qol of styles
* Improved progressbar layout

## v26.2.2.26
* Fixed incorrect rpc method calling
* Added RPCMethod annotation support for interface
* Fixed tooltips rendering issue

## v26.2.2.25
* Fixed node preview rebuilt
* Fixed editor split window restore
* Added config to disable layout restore
* Fixed splitwindow crash

## v26.1.2.24
* Fixed DirectArray sync

## v26.1.2.23
* Fixed z-index draw
* Fixed GraphView keydown event doesn’t use
* Improved IDataConsumer + IObserbale apis. + Added xei shift pause scroll

## v26.1.2.22
* Improved itemslot/fluidslot drawing function overridable
* Fixed JEI recipe slot size

## v26.1.2.21
* Fixed Menu API
* Fixed ScrollDataSource (#48 thanks @DaningSnow0517)
* Fixed model loading issue (#49 thanks @Arcomit)
* Fixed GraphModel deserialize clean nodes cache
* Fixed ae2-jei pattern import (help with @DaningSnow0517)

## v26.1.2.20
* Added ResourceManager fallback while server loading
* Added zh_cn.lang (#47, thanks @Arcomit, @Moflop)
* Improved GraphPanel qoe

## v26.1.2.19
* Improved ngt APIs
* Fixed SearchComponent dialog
* Optimize UI rendering hot paths and reduce runtime allocations (#44, thanks @Bogdan)
* Fixed RectTexture Performance
* Fixed FluidSlot pickup (#46, thanks @xinxinsuried)
* Added scene camera context

## v26.1.2.18
* Added port tooltips + Added connection port ui
* Added vertical port container + Preview
* Added more ngt APIs
* Fixed block node preview
* Fixed block node preview
* Fixed locale number parser
* Added GraphLogger
* Added Project default save path

## v26.1.2.17
* Fixed the editor window to restore the stylesheet
* Removed from using `org.apache.commons.compress.utils.Lists`, (some jre doesn't support it)
* Improved ItemLibrary for node hierarchy

## v26.1.2.16
* Fixed renderer loading process
* Fixed sync issue while server is unsafe
* Moved EditorResourceEvent to ModEventBus
* Improved ore styles
* Added BlockStateAccessor

## v26.1.2.14
* Fixed editor layout recovery
* Fixed ItemLibrary searching issue
* Improved ItemLibrary dialog scissor

## v26.1.2.13
* Added Scene custom clip-context support
* Added scene xei lookup
* Fixed slot xei api crash
* Fixed ingredientManager invalid if ldlib jei register late
* Fixed ui adaptive size
* Fixed ReadOnlyRef update sync
* Improved serialization to support stream buffer tag
* Improved map collect accessor to support no arg Constructor class instance
* Improved registry search to support I18n
* Improved itemstack selection from inventory

## v26.1.2.12.a
* Fixed ModularHudLayer screen size to respect scale

## v26.1.2.12
* Improved ngt to support custom serialization / configurator during option/port definition
* Improved WorldSceneRenderer to support sync compilation
* Improved stylesheet manager to support merged multiple lss files
* Added scene editor styles

## v26.1.2.11
* Improved ngt (node graph toolkit) to support custom configurator and field/owner during option definition.
* Improved configurable api + store inspect status
* Added cache editor layout for reusing
* Improved ui editor view, GNE stylesheeTs
* Added node width resize + snap mode + collapse

## v26.1.2.10
* Improved editor project api
* Added ContextNode and BlockNode support
* Added a built-in Ore UI Stylesheet

## v2.2.9
* Fixed kjs onMessage duplicated methods
* Fixed EditorWindow restore gui scale
* Added lss support for the VanillaSpriteTexture
* Added StructuredTagEditor
* Added subgraph system to the graph toolkit
* Added JEI support