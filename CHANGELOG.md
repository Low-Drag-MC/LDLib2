## v2.2.53
* Added `ModularUI#screenBackground(ScreenBackground)` to draw one of vanilla's backgrounds behind a UI (`DIMMED`, `BLURRED`) or none (`NONE`), for menu screens and plain ones
* Added custom menu and screen classes for container UIs: override `createUIMenu` and `getUIScreenFactory` of `BlockUI`, `HeldItemUI` or `IContainerUIHolder`
* Added a simulated network delay to UI tests (`ScenarioBuilder#networkDelay`)
* Improved hovering in large UIs: only the elements a rule selects by the hover are matched against the stylesheets again, instead of the whole UI
* Improved saving and loading persisted objects: what a class saves is looked up once, and nested objects are no longer encoded one more time per level
* Fixed graph variables not being draggable from the blackboard, or within it, while the graph is docked in an editor (since v2.2.51), and ones dropped onto a port not being wired to it
* Fixed the collapse arrow of graph nodes being cut off by themes
* Fixed resources referenced by their location, such as the template of a HUD, not being read from the game folder, and the empty UIs shown in their place crashing the game by sharing one root element
* Fixed LSS selectors: every combinator after a `>` meaning child, and states without a base selector, such as `:not(:disabled)`, matching nothing
* Fixed a stylesheet added again leaving old values behind, a style listener that keeps changing styles freezing the game, and removed elements staying in memory until the menu closes
* Fixed elements not being found by their id after their state is restored
* Fixed loading enum fields from several threads at once hanging the game
* Fixed the defines of a shader that failed to compile leaking into the next one, and its holder closing the base shader twice
* Fixed the EMI recipe screen mixin loading on dedicated servers (thanks @QiuYe-QAQ)
