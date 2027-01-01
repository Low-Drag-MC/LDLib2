## v2.2.54.a
* Fixed the Save button of a graph being off while another graph of the same tab has unsaved changes, which let editors of mods that go by it close without a question, since v2.2.54. Save now saves every graph of the tab that has changes
* Fixed graphs that refer to each other overwriting each other's changes; going into one that is open already goes back to it
* Fixed translation keys in descriptions of variables being replaced by their text when another line was edited, and blank space around descriptions being shown in tooltips, since v2.2.54
* Fixed a subgraph made from a selection getting the same wire several times where one value went to several of its ports, since v2.2.54
* Fixed "Reset Panels" doing nothing until the graph was opened again, and panels losing their size after they were put into another corner
* Fixed the mouse wheel doing nothing on whole-number fields in languages with their own digits, since v2.2.54
* Fixed `setEnforceFocus` no longer calling its handler once that took the focus back, dialogs running `onClose` when they are removed without `close()`, and short selectors giving the focus to their hidden filter when opened for the first time, since v2.2.54
* Fixed popups that are closed while they are dragged forgetting their size and position, and a crash when dragging the tangent of a curve key that is at the same time as the next
* Fixed built-in resources crashing when asked for a resource without a path, since v2.2.54