## v26.3.2.50
* Added layered asset files: a namespace's files are read from the game directory's `ldlib2/assets/<namespace>/`, then resource packs, then mod jars, so assets a mod ships can be browsed and referenced; they are read-only, and a copy saved into your folder overrides them
* Added asset mounts (`-Dldlib2.assets.<namespace>=<folder>`, `AssetMounts`) to keep a namespace in a folder of its own, such as a mod's source folder in dev, and file dialogs over several root folders
* Improved large UIs by skipping off-screen subtrees when drawing and hit testing and idle subtrees when ticking, so long trees and lists draw and tick many times faster
* Improved resizing resource views to keep their cells and thumbnails instead of rebuilding them
* Fixed server tick listeners throwing when only one propagation phase listens
* Fixed multi-selection issues in resource views: stale panels and no undo after deleting loaded resources together, Shift+click ranges, keyboard focus after a rename, the marquee offset, and Delete in the resource selector
* Fixed a new or pasted graph variable taking a name another variable had been renamed to
* Fixed `Transform#lookAt` giving the wrong rotation since JOML 1.10.9
