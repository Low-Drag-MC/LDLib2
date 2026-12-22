## v26.1.2.52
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
* Fixed scenes and entities not being drawn in translucent and masked elements
* Fixed the game hanging on some tiled sprites whose borders are larger than the sprite
* Fixed the collapse arrow of graph nodes being cut off under most themes
* Fixed nested objects in the scene editor being ticked, drawn and sent mouse events once more for every ancestor
* Fixed parallel UI test runs sharing the OS clipboard, reading each other's copies and overwriting the user's
