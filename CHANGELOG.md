## v2.2.50
* Added layered asset files: a namespace's files are read from the game directory's `ldlib2/assets/<namespace>/`, then resource packs, then mod jars, so assets a mod ships can be browsed and referenced; they are read-only, and a copy saved into your folder overrides them
* Added asset mounts (`-Dldlib2.assets.<namespace>=<folder>`, `AssetMounts`) to keep a namespace in a folder of its own, such as a mod's source folder in dev, and file dialogs over several root folders
* Added UI draw batching: draws that do not overlap are merged with identical output, e.g. a large node graph goes from 2126 to 136 draw calls per frame (UI CPU 8.4 → 4.0 ms) and a page of widgets from 896 to 6 (4.1 → 1.4 ms). Turn it off with the client config `rendering.uiBatching`; custom render types can join through `UIBatching`
* Improved large UIs by skipping off-screen subtrees when drawing and hit testing and idle subtrees when ticking, so long trees and lists draw and tick many times faster
* Improved resizing resource views to keep their cells and thumbnails instead of rebuilding them
* Fixed a scene renderer released mid-frame making the UI drawn after it go missing
* Fixed server tick listeners throwing when only one propagation phase listens
* Fixed multi-selection issues in resource views: stale panels and no undo after deleting loaded resources together, Shift+click ranges, keyboard focus after a rename, the marquee offset, and Delete in the resource selector
* Fixed a new or pasted graph variable taking a name another variable had been renamed to
