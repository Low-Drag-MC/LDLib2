# LDLib2 UI Test Harness

Automated UI tests that run in a **real client**. One command launches the game, creates a world,
opens UIs, clicks and types, waits for server round trips, asserts, screenshots, and exits with a
non-zero code if anything failed.

```
gradlew runClient -PldTest=all
  -> build/ldlib2-uitest/report.json     machine-readable results
  -> build/ldlib2-uitest/report.txt      human summary
  -> build/ldlib2-uitest/screenshots/    full frames + per-element crops
```

Nothing is human-in-the-loop, and nothing is mocked: input goes through the real
`Screen` → `ModularUIWidget` → `UIEventDispatcher` path, and machine UIs open through the real
right-click → menu → S2C packet path.

The same scripts also make **documentation videos**: a `UIRecording` is run with `-PldRecord`, never
by `-PldTest`, and encodes MP4s with a smooth pointer, click ripples, the keys pressed, captions,
spotlights and zooms. See [Recording video](#recording-video).

```
gradlew runClient -PldRecord=all
  -> build/ldlib2-recordings/<recording>/<take>.mp4   plus .png poster, .vtt captions, .timeline.json
```

---

## Status

Not everything here carries the same confidence. Worth knowing before you rely on a step:

| | |
|---|---|
| **Proven by real runs** | opening UIs, selector resolution, transform-correct bounds, hover/click/key/type/focus, the hit-test guard, full-frame and per-element screenshots, the report, failure path, exit codes, Gradle wiring, world bootstrap, scenario isolation, watchdog, background runs (no window ever focused, physical pointer never moved or captured), headless runs (no window shown, no monitor attached, triggered over SSH) |
| **Written, not yet exercised** | `server(...)` and everything server-side (`useBlock`, `waitForSync`, `waitUntilServer`, `setBlock`, `withBlockEntity`, …), `drag`, `scroll`, `doubleClick`, `shiftClick`, `typeInto`, most `ElementQuery` filters, `/ldlib2_autotest` |
| **Not built** | UI-tree JSON snapshots + baseline diff, golden-image diff, JUnit XML |

The middle row is the gap that matters: the code compiles and reads correctly but no scenario has
run it end to end. Closing it means writing a machine-UI scenario and a sync scenario against
`TestBlockEntity` — the worked example below is written against exactly that.

## Writing a scenario

Put it in `src/main/java` (not `src/test` — that source set has no Minecraft on the classpath) and
register it with an annotation. Discovery is an annotation scan across every loaded mod, so a mod
that depends on LDLib2 needs **no changes on the LDLib2 side**.

```java
@LDLRegisterClient(name = "furnace_ui", group = "mymod", registry = UIScenario.REGISTRY,
                   environment = RegistrationEnvironment.DEV_ONLY)
public class FurnaceUiScenario implements UIScenario {

    private static final BlockPos POS = new BlockPos(8, 65, 8);

    @Override
    public void configure(ScenarioOptions o) {
        o.tags("machine").guiScale(3);
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.clearArea(POS, 2)
         .setBlock(POS, MyBlocks.FURNACE.get())
         .withBlockEntity(POS, FurnaceBlockEntity.class, be -> be.setFuel(100))
         .awaitClientBlockEntity(POS)
         .useBlock(POS)                                    // real right-click on the server
         .awaitScreen(ModularUIContainerScreen.class)
         .awaitModularUI()
         .click("#btn_start")
         .waitForSync("burn time reaches the client",
                 sc  -> sc.blockEntity(POS, FurnaceBlockEntity.class).getBurnTime(),
                 ctx -> ctx.clientBlockEntity(POS, FurnaceBlockEntity.class).getBurnTime())
         .checkTextContains("#status_label", "Burning")
         .screenshot("running")
         .teardown("close", ctx -> ctx.requirePlayer().closeContainer());
    }
}
```

`RegistrationEnvironment.DEV_ONLY` keeps scenarios out of production builds.

## Running

| Command | Effect |
|---|---|
| `gradlew runClient -PldTest=all` | every registered scenario |
| `-PldTest=furnace_ui` | one by name |
| `-PldTest=a,b,c` | several |
| `-PldTest=group:mymod` | by `@LDLRegisterClient(group=...)` |
| `-PldTest=tag:fast` | by `ScenarioOptions#tags` |
| `-PldTest=regex:.*_ui` | by pattern |
| `-PldTestExclude=slow_one` | subtract from the selection |
| `-PldTestKeepOpen` | leave the game running afterwards |
| `-PldTestWindow=1280x720` | pin the window (default: maximise; 1920x1080 when headless) |
| `-PldTestGuiScale=3` | run-wide GUI scale (default 2; scenarios can override) |
| `-PldTestInputMode=REAL` | drive the real OS cursor instead of the logical one (**foreground only**) |
| `-PldTestLive` | keep one client up and run scenarios when asked, in seconds (see [Iterating](#iterating)) |
| `-PldTestHeadless` | no visible window; works with no monitor attached (see [Headless runs](#headless-runs)) |
| `-PgraphicsBackend=vulkan` | pin the renderer, which is otherwise a video option that tries OpenGL first |
| `-PldRecord=<selection>` | run `UIRecording`s instead of tests and encode their takes to video (see [Recording video](#recording-video)) |

`verifyUiTest` is attached to `runClient` with `finalizedBy`, so it runs even if the client crashes,
and **a missing report is itself a failure**.

### Parallel runs

```bash
gradlew runParTest -PldTestJobs=4 [-PldTest=all]
```

Splits the same selection across N client processes, runs them at once, and merges their reports into
`build/ldlib2-uitest-par/report.json`. `verifyParTest` turns that into the build result, exactly as
`verifyUiTest` does for a serial run. Every `-PldTest*` flag above works and is forwarded to each
shard — as is `-PgraphicsBackend`, so a parallel run renders through the same backend as the serial
run it is reproducing; `-PldTestJobs` is the one that is required, because the shard runs are created
from it at configuration time.

Each job is a whole Minecraft client, so raise it only as far as the machine keeps up — a shard
starved of frames makes timing-sensitive scenarios fail for no reason. The watchdog is 180s here
rather than 90s for the same reason.

Nothing coordinates the split at runtime: every shard resolves the same name-sorted selection and
keeps its own bucket. The merge step then checks that they agreed, and reports a scenario that ran in
no shard — or in two — rather than letting it vanish from the totals. Timings are recorded to
`build/ldlib2-uitest-weights.json` so the next run balances the buckets by duration.

Shards get their own game directory (`runs/uiTestShard<n>`). That is load-bearing, not tidiness:
`WorldBootstrap` deletes every `ldtest_` world it can see before creating its own, so shards sharing
one would delete each other's mid-run.

### Background runs

A run does not need the window focused and never touches your mouse, so you can start one and carry
on working on the same machine.

Input goes straight to `Screen#mouseClicked` and friends, so it never depended on the window manager.
What did was the *pointer*: `ModularUI` recomputes the hovered element every frame from the `mouseX`
/ `mouseY` that `Screen#render` receives, and vanilla derives those from `MouseHandler#xpos()/ypos()`
— the physical cursor. That position now comes from `CursorState`, which a mixin on those two getters
answers with, so hover, tooltips, the carried item and `AbstractContainerScreen`'s hovered slot all
follow the synthetic cursor while the real one stays where you left it. `Minecraft#setScreen(null)`
would normally capture and hide the pointer through `MouseHandler#grabMouse`; that is cancelled for
as long as a virtual cursor is installed. Captures read the main framebuffer, so they are unaffected
by focus or occlusion.

From launch to exit, no window of the client takes the keyboard focus, and nothing captures, hides or
moves the real pointer:

- **The game window opens behind your other windows**, and so do the OS windows the floating-view
  scenarios open. FML's early loading window takes the focus before any mod code exists, so the Gradle
  wiring turns it off for the clients it launches, and LDLib2 opens the game window in its place. Both ask
  for OpenGL 3.3, so a test client has the GL context of a normal one.
- **`MouseHandler#grabMouse` and `InputConstants.grabOrReleaseMouse` do nothing**, whoever calls them.
- **OS-delivered input is dropped while a run is active.** Vanilla has no focus guard on
  `MouseHandler#onPress` or `KeyboardHandler#keyPress`, so a stray click on the *unfocused* game
  window really does reach the game and lands in the middle of a run. `RawInputGate` closes that for
  the duration; while it is up, the ways to interrupt a run are the window's close button, the
  watchdog, or killing Gradle.

A client kept open with `-PldTestKeepOpen` behaves like any other once you click into it, until you leave
it again.

**A mod that calls GLFW itself has to ask first.** LWJGL cannot be patched from a mod, so a direct
`glfwFocusWindow` or `glfwSetInputMode(window, GLFW_CURSOR, ...)` still goes through:

```java
if (HarnessClient.mayTakeFocus()) GLFW.glfwFocusWindow(window);
if (HarnessClient.mayTakeMouse()) GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
```

In a client the harness did not launch both are true, except that `mayTakeMouse` is false while a scenario started
by hand runs.

`-PldTestInputMode=REAL` is the one exception and is foreground-only by definition: it warps the real
cursor and waits for the OS to deliver the event, so it focuses the window and moves your mouse.

The early window is a setting in the game directory's `config/fml.toml` (`earlyWindowControl`), which
NeoForge reads from nowhere else. The wiring writes `false` right before the client starts. Test, recording and
live clients have a game directory of their own; where a multi-process client shares one with a client launched by
hand, a marker file beside the setting makes the next ordinary run put it back. `-PldTestEarlyWindow=true` leaves the
early window on, for `runParTest` and `runMpTest` too; the client then takes the focus once at launch and says so in
the log. **If your build does not use `gradle/ldlib2-uitest.gradle`**, set `earlyWindowControl = false` in the game
directory of your test clients yourself.

### Headless runs

`-PldTestHeadless` goes one step further than a background run: no window is ever shown, and the
machine does not need a monitor at all. A run triggered over SSH, on a box with the display unplugged
and nobody logged in at the console, produces the same report and the same screenshots.

It is opt-in: without the flag the window is maximised and visible, so you can watch the run.

```
gradlew runClient  -PldTest=all   -PldTestHeadless
gradlew runParTest -PldTest=all   -PldTestJobs=4 -PldTestHeadless
gradlew runMpTest  -PldMpTest=all -PldTestHeadless
```

The parallel and multi-process harnesses need it passed explicitly like this, and their orchestrators
forward it to the builds they spawn: a child build is a fresh Gradle invocation and inherits none of
the parent's project properties.

Almost nothing had to change, because the harness never depended on a visible window in the first
place: captures download the main render target's colour texture rather than reading the swap chain,
and `SYNTHETIC` input dispatches straight into `Screen`. What the flag actually does is stop the
runner asking the window system for things a display-less machine cannot answer:

- **The window is created hidden** and never shown, and so is every OS window a scenario opens. A size
  is pinned instead of being read off the monitor — see [Resolution](#resolution) below.
- **FML's early loading window is off**, as in every [background run](#background-runs). Here it would
  do worse than take the focus: it treats a missing monitor as fatal, behind a modal dialog nobody is
  there to dismiss, so the run would *hang* rather than fail. Minecraft's own `Window` handles a null
  monitor fine.
- **Vsync is off.** The runner advances one step per rendered frame, so the frame rate is the clock
  the whole run keeps, and what a hidden window's swap interval does is a driver decision.
- **`-PldTestInputMode=REAL` is rejected**, not downgraded, and rejected at Gradle configuration time
  so it costs nothing. Real input needs a focusable window; accepting it here would let a run pass
  while testing nothing.

#### Resolution

Two numbers, and confusing them is the usual mistake:

| | value | set by |
|---|---|---|
| **Framebuffer** — the pixel size of every screenshot | e.g. 3840x2160 | `-PldTestWindow=WxH` |
| **Logical viewport** — the coordinate space the UI lays out in | 1920x1080 | framebuffer ÷ GUI scale |

```
-PldTestWindow given       -> that size, headless or not
omitted, headless          -> 1920x1080
omitted, not headless      -> maximise / fill the monitor work area (unchanged)
```

The headless default exists because maximising reads the primary monitor's work area and there may be
no primary monitor. A malformed `WxH` falls back to it rather than aborting the run.

- **A hidden window is not clamped to the desktop.** `-PldTestWindow=3840x2160` really does produce
  3840x2160 PNGs on a machine with *no monitor at all* — verified, not assumed. The ceiling is
  `GL_MAX_TEXTURE_SIZE` (Minecraft calls `glfwSetWindowSizeLimits` with it), not any display.
- **Raising the resolution alone enlarges the layout, it does not sharpen it.** 4K at GUI scale 2
  gives the UI a 1920x1080 logical viewport — a different layout from 1080p at scale 2, not a
  crisper picture of the same one. For "same layout, more pixels" scale both:
  `-PldTestWindow=3840x2160 -PldTestGuiScale=4`.
- **Never let the GUI scale go auto.** Auto picks the largest scale the window supports, which on a
  4K frame is 8 — a 480x257 viewport that collapses any full-screen UI. `-PldTestGuiScale` defaults
  to 2 for exactly this reason; individual scenarios raise it via `ScenarioOptions#guiScale`.
- **Pass `-PldTestWindow` explicitly whenever captures are compared between machines.** Left out, the
  size is 1920x1080 headless but "whatever this monitor's work area is" otherwise, so the two do not
  line up.
- 4K costs time and memory: one RGBA frame is 32 MB and the readback is a synchronous GPU stall, so
  capture-heavy scenarios slow down measurably (`snake_hud` went 2261 ms → 2755 ms).

#### When it is not the harness

None of this touches the graphics stack below GLFW. A headless run still needs a real GPU OpenGL 3.3
or newer core context, and on Windows the ICD is bound to a display device: RDP replaces the console session's
display driver, and some drivers fall back to GDI Generic (OpenGL 1.1) with nothing attached, which
Minecraft cannot start on.

Check `GL_RENDERER` before blaming the harness. A dozen lines of LWJGL — `glfwInit`, Minecraft's own
window hints, `glfwCreateWindow`, `GL.createCapabilities`, print `GL_RENDERER` — answers it in
seconds, where a failing `runClient` takes minutes. Two things that probe should also tell you:

- **Read back from an FBO, not the default framebuffer.** A hidden window's default framebuffer reads
  back black, which is why captures go through the main render target. A probe that only checks the
  default framebuffer will report failure on a machine that works fine.
- `glfwGetPrimaryMonitor() == 0` and `glfwGetMonitors() == null` are **not** by themselves a problem.
  On an NVIDIA + Windows 11 box in session 0 with zero monitors enumerated, a real 3.2 core context
  comes back and the whole suite passes.

If the context really is GDI Generic, a virtual display driver or an HDMI dummy plug fixes it and
needs no code change here.

### Recording video

The same DSL scripts videos for documentation: a pointer that glides from target to target, clicks
that ripple, the keys being pressed, captions in several languages, spotlights and camera zooms, all
encoded straight to MP4 while the script drives a real client.

A video is a **`UIRecording`**, not a test. It lives in a registry of its own, so `-PldTest` never
selects one and a test run never pays for it, and it runs with `-PldRecord` instead:

```java
@LDLRegisterClient(name = "add_node", group = "mymod", registry = UIRecording.REGISTRY,
                   environment = RegistrationEnvironment.DEV_ONLY)
public class AddNodeRecording implements UIRecording {
    @Override
    public void configure(ScenarioOptions options) {
        options.guiScale(4);                      // written for a 3840x2160 window
    }

    @Override
    public void define(ScenarioBuilder s) {
        s.openModularUI("editor", AddNodeRecording::ui).awaitModularUI()
         .take("add_node", o -> o.size(1920, 1080).burnCaptions("en"), t -> t
             .caption("Click + to add a node")
             .caption("zh", "点击 + 添加节点")
             .click("#add")
             .hold(800)                           // a beat for the viewer
             .click("#confirm"))
         .checkExists(".node");                   // the video only counts if this holds
    }
}
```

```
gradlew runClient -PldRecord=add_node -PldTestHeadless -PldTestWindow=3840x2160
gradlew runClient -PldRecord=all ...          # every recording; group:, tag:, mod:, regex: work too
```

| | tests (`UIScenario`) | recordings (`UIRecording`) |
|---|---|---|
| run with | `-PldTest=<selection>` | `-PldRecord=<selection>` (bare `-PldRecord` = all) |
| output | `build/ldlib2-uitest/`, wiped by every test run | `build/ldlib2-recordings/<recording>/`; a recording only replaces its own folder |
| game directory | `runs/uiTest`, emptied before every run | the same, so a video never depends on what a developer's `run/` remembers |
| `take`, `caption`, `hold`, `spotlight`, `zoom` | run their steps, record nothing, wait for nothing | record |
| checks | fail the build (`verifyUiTest`) | fail the build too (`verifyUiRecording`): a video of a UI that did not do what the script says is not one to publish |

`-PldTest` and `-PldRecord` cannot be combined. Every other `-PldTest*` property (window, GUI scale,
headless, keep open, input mode) applies to recordings as well. To iterate on one without relaunching,
start with `-PldRecord=<name> -PldTestKeepOpen` and run `/ldlib2_autotest record <name>` in the game.

A recording and a test can share their steps: put them in a static method both `define` methods call.
In the test the takes, captions and holds simply do nothing.

Next to each `<take>.mp4` go `<take>.png` (poster), `<take>.<language>.vtt` per caption language and
`<take>.timeline.json`; the build log lists them all. LDLib2's own recordings are the demos
`demo_form` (`VideoDemoFormRecording`, framed tightly around one panel) and `demo_graph`
(`VideoDemoGraphRecording`, a whole editor with a zoom), written for a 3840x2160 window, and two checks
on the recorder itself: `video_clock` (the stepped clock) and `recorder_outputs` (framing, scale, frame
rate, poster, caption tracks, timeline, two takes in a row).

`take(name, selector, body)` records only the part of the screen around one element (its bounds when
the take starts, 12 GUI pixels around them, and a strip below for the key display) instead of the whole
window. For a component demo that is usually what you want, combined with a larger GUI scale so the UI
is big and crisp.

Everything else about a take is set per take with `take(name, options, body)`:

```java
s.take("graph", o -> o
        .region("#graph").padding(16)   // or region(x, y, w, h); default: the whole window
        .size(1920, 1080)               // exact video size; the region grows to match its aspect
        .fps(30)                        // default -PldRecordFps
        .burnCaptions("en")             // also draw these captions into the video
        .poster(1500),                  // still from 1.5 s in; noPoster() for none
    t -> t ...);
```

| Option | Default | |
|---|---|---|
| `region(selector)` / `region(x, y, w, h)` | whole window | GUI coordinates, resolved when the take starts |
| `padding` | 12 | GUI pixels around a region |
| `keyStrip` | on | a region gets a strip below it for the key display |
| `size(w, h)` | the region's pixel size | exact video size; record a bigger window (4K at GUI scale 4) and output 1080p for a supersampled video that stays sharp under `zoom` |
| `scale(f)` | 1 | video size as a multiple of the region's pixels, when `size` is not set |
| `fps` | `-PldRecordFps` | video time steps `1/fps` per rendered frame |
| `cursor` / `clicks` / `keys` | on | which overlays the video shows |
| `burnCaptions(lang)` | none | draws that language's captions into the video |
| `poster(ms)` / `noPoster()` | first frame | the `.png` still written next to the video |

Directing steps, all no-ops outside a recording take so they cost a test run nothing:

- `caption(text)` / `caption(language, text)` start a caption on the next frame. It lasts until the next
  caption in that language, an empty text, or the end of the take. Every language goes to its own
  `<take>.<language>.vtt`, ready for `<video><track>`, so one video serves the English and Chinese
  wiki alike.
- `spotlight(selector)` dims everything but one element, following it if it moves, until
  `clearSpotlight()`.
- `zoom(selector, ms)` / `zoomTo(description, rect, ms)` glide the camera in until the element fills the
  video, and `zoomOut(ms)` glides back. The UI and pointer are magnified; captions and keys keep their
  size.

Two more kinds of steps direct what the *game* does. Outside a take the view turns at once and the speed
stays as it is:

- `turnTo(yaw, pitch, ms)`, `turnBy(yaw, pitch, ms)` and `lookAt(description, ctx -> point, ms)` turn the
  player's view, starting and stopping gently, a little **every frame**. `lookAt` follows a point that
  moves. Setting the player's rotation in a `step` or on the server does not do that: it changes the view
  once a tick, 20 times a second, and the video shows it. For a turn of your own, call
  `ctx.input().turnPlayer(yawDegrees, pitchDegrees)` from a step that runs every frame.
- `gameSpeed(factor)` sets how much game time passes per second of video: `0.25` for slow motion, `0`
  to freeze, `2` for fast forward, `1` for normal. `gameSpeed(factor, ms)` changes it gradually. A take
  starts and ends at normal speed.

```java
s.take("impact", t -> t
    .turnTo(135, 20, 1200)
    .step("Fire", ctx -> fire(ctx))
    .gameSpeed(0.1, 400)                        // ease into slow motion
    .lookAt("the explosion", ctx -> centre, 1500)
    .gameSpeed(0).hold(1000)                    // a still moment; the camera could move on
    .gameSpeed(1, 300));
```

Slow motion is real, not stretched: client and server tick less often and partial ticks fill every frame
in between, so motion stays smooth at any factor. Captions, spotlights, zooms, view turns, click ripples and
`hold` run on **video time** and keep their pace; `waitMs`, `ticks`, `serverTicks`, gestures and everything
the game animates through `Util` run on **game time**, so `waitMs(1000)` at `gameSpeed(0.1)` fills ten seconds of video.
Waiting for game time while the game is frozen fails when the step times out, and the message says why.
From code of your own, `VideoClock.setGameSpeed(factor)` can be called every frame, and
`VideoClock.videoNanos()` is the time to animate on for anything that should ignore slow motion.

Next to `<take>.mp4` a take writes `<take>.png` (poster), one `.vtt` per caption language, and
`<take>.timeline.json`: the video time of every step, press, key, scroll, caption, spotlight and zoom.
All of them are listed in the report on the take's closing step.

**Gestures look like a person's while a take records**, and only then:

- The cursor travels to every target instead of jumping. Duration follows Fitts's law (far and small
  targets take longer), the path bows gently, and speed follows a minimum-jerk profile. Inside a menu it
  goes across and then down, so it never crosses a sibling entry and closes the submenu it is heading
  for. A move is dispatched every frame, so whatever it crosses is really hovered on the way: hover
  styles light up, tooltips appear.
- Presses wait a moment after arriving, buttons and keys stay down for a natural time, `type` runs at
  typing speed with pauses after spaces and punctuation, and `scroll` turns the wheel a notch at a time.
- The video shows a pointer (an I-beam over text inputs), a ripple for each click (blue, orange for right, green for middle) and the
  keys being pressed: chords like `Ctrl + A`, typed text gathered into one key, repeats counted. The
  overlay is drawn into the video only; screenshots and the game window never contain it.

The rhythm varies a little from gesture to gesture, from a generator seeded by the scenario's name, so
recording a scenario again produces the same video. Custom steps that call `ctx.input()` directly still
jump; use `hoverAt(description, point)`, `clickAt(description, point, button)`,
`hover(description, element)`, `click(description, element, button)` or
`drag(description, element, destination)` for targets that a selector cannot name. The element and
point variants resolve their target once, so a click that closes what it clicked (a menu entry, a
dropdown candidate) still releases.

**Time is stepped, not sampled.** While a take records, every rendered frame becomes exactly one video
frame and advances `Util.getNanos()` by exactly `1/fps` seconds (times the game speed), however long that frame took to render,
read back and encode. Client ticks, the integrated server, transitions, the caret blink and
`waitMs` all run on that clock, so the video never stutters or drops a frame, on any machine and at any
resolution. A take renders faster than real time when it can (the run finishes sooner), and slower when
it must (the video is unaffected). When it runs ahead, it waits each frame for the integrated server to
tick up to video time, so what the server drives keeps pace in the video. The `video_clock` recording
asserts all of this.

Two consequences when writing UI code:

- **Read time through `Util.getMillis()`/`Util.getNanos()`**, never `System.currentTimeMillis()` or
  `System.nanoTime()`, for anything that shows on screen or decides an interaction (animations, blink,
  double-click windows, debounces). A direct `System` read keeps running at wall-clock speed while the
  video is stepped, and will look too fast or too slow in a recording.
- Outside a take the clock reports wall-clock time plus a fixed offset, so time never jumps when a take
  opens or closes.

| Property | Default | |
|---|---|---|
| `-PldRecordFfmpeg` | `ffmpeg` on `PATH` | path to the executable; must support `rawvideo` input (`winget install Gyan.FFmpeg`) |
| `-PldRecordCodec` | `auto` | `h264_nvenc` where it works, else `libx264`; any ffmpeg encoder name |
| `-PldRecordQuality` | `18` | `-cq` for NVENC, `-crf` otherwise; lower is better |
| `-PldRecordFps` | `60` | |

Frames are converted to I420 (BT.709, limited range) on the GPU and read back asynchronously through a
ring of pixel buffers, so the CPU moves 1.5 bytes per pixel and the render thread never waits on the GPU.
Measured on an RTX 4080 SUPER, with headless runs, NVENC and a full-window take:

| frame | recording speed | recorder cost per frame |
|---|---|---|
| 3840x2160 | 107 fps (1.8x real time) | ~2 ms |
| 1920x1080, node graph editor | 274 fps (4.6x real time) | ~0.6 ms |
| 972x570 region at GUI scale 3 | 411 fps (6.9x real time) | ~0.4 ms |

The window must not be resized during a take. A take a scenario aborts out of is still closed and keeps
what it recorded.

While a take records, the video grows in `<take>.recording.mp4`, a file that can be played up to its last
second whatever happens to the client or to ffmpeg. When the take ends it is repackaged, without encoding
again, into `<take>.mp4` with its index at the front, for the web. A `.recording.mp4` still there after a
run is a take that was cut off. If ffmpeg stops during a take, or stops accepting frames, the step fails
and says which, with ffmpeg's exit code and where its log is; the video up to there is still made.

### Iterating

A cold run spends most of its wall clock on Gradle, mod loading and world creation — none of which
changes between attempts. A **live client** stays up, takes over what you changed and runs what you ask for:

```
gradlew runClient -PldTestLive -PldTestHeadless            # once, in the background
PORT=$(cat build/ldlib2-live/port)                         # there as soon as it takes requests

gradlew classes                                            # after a change to code or resources
curl -sN localhost:$PORT/run -d scenarios=my_scenario
```
```
{"job":4,"state":"accepted","request":"run"}
{"job":4,"state":"reloaded","classes":["my.mod.Furnace"],"resources":[],"packs":false,"millis":271}
{"job":4,"state":"running","scenario":"my_scenario"}
{"job":4,"state":"passed","seconds":4.8,"scenarios":"1/1","checks":"13/13","report":".../jobs/4/report.json"}
```

The answer is one JSON object per line, as things happen; the last line is the outcome. Without
`-PldTestHeadless` the window is visible and stays in the background, like that of any other run.

| Request | |
|---|---|
| `POST /run` | `scenarios=<selection>` as in `-PldTest`, or `recordings=<selection>` as in `-PldRecord`; `exclude=` |
| `POST /shots` | screenshots of the world from several cameras at several moments, see below |
| `POST /screenshot` | the frame on screen now; `name=` |
| `POST /reload` | takes over changes without running anything; `all=true` reloads every resource whether it changed or not |
| `POST /quit` | ends the client |
| `GET /` | what it is doing, what it can take over, and whether it still renders frames |
| `GET /jobs/<id>` | the answer to an earlier request again |

Parameters go in the URL or the body, as a form or as JSON. Requests are carried out one after the other;
`wait=false` answers right after `accepted`.

| Last `state` | |
|---|---|
| `passed` / `failed` | the scenarios ran. `failed` lists `failures`, and `captures` has the screenshots |
| `restart_needed` | **nothing ran**, because of a change only a restart takes over; `reasons` says which and why |
| `done` | for requests that run no scenario |
| `error` | the request could not be carried out, see `error` |

If the connection ends without one of these, the client is gone. A client that hangs answers `failed` with status
`HUNG` when the watchdog (`-PldTestWatchdogSec`, 90 by default) ends it.

**Every run starts clean**: no screen open, the options of a fresh run, no input held, and a new world. With
`world=keep` it reuses the loaded world, which saves a few seconds and leaves in it what the last run did.

**Before every run the client takes over what is different on disk**, or refuses to run. The classes and resources
of every mod that runs from folders are compared by content; mods in jars are not looked at.

- *Classes* are redefined with what the game's class loader makes of the new file, mixins included. On a JetBrains
  Runtime that covers new methods and fields; any other JVM only takes over changed code inside methods. `GET /`
  says which it is (`takesOver`).
- *Scenarios and recordings* are registered when they are new and dropped when they are gone. Other new classes load
  when they are used.
- *Resources* are reloaded with the resource packs. A change under `data/` also gets the run a new world.
- *A restart is needed* for a changed static initializer or Kotlin constant (static fields keep their values), a mixin,
  a class in a new package, a class whose registration by annotation is new, different or gone, changed
  `@SubscribeEvent` methods, a file under `META-INF`, and on an ordinary JVM any new or removed method or field.

`force=true` goes ahead anyway with what can be taken over. The answer then lists the rest under `stale`, and so does
every later one until the client restarts or the change is put back.

If a pack does not load or a listener throws, the request ends in `error`, and the next one tries again.

A build while a run is going on is not taken over until the next one. The answer then has `changedDuringRun` with the
classes and files that changed: a class loads when it is first used, so the result may be of old and new code mixed. Run
it again.

What the client cannot see is state that was made from the old code: a map filled while the game started, an object
that exists already, a lambda registered as a listener. If a result makes no sense, restart before you doubt the code.

**Caches of your own** that do not follow a resource reload get an event, on the game bus and the render thread, after
classes were redefined and before the packs are reloaded:

```java
@SubscribeEvent
public static void onLiveReload(LiveReloadEvent event) {
    MyShaders.dropAll();
    event.changedResources().stream().filter(path -> path.startsWith("assets/mymod/shaders/")).forEach(event::handle);
}
```

`handle` says that the listener has taken care of a file. If every changed file is taken care of, the packs are not
reloaded, which is a matter of milliseconds instead of five seconds or so.

#### Shots

`/shots` runs commands in an empty world and takes a screenshot from each camera at each moment:

```
curl -sN localhost:$PORT/shots -d '{
  "commands": ["summon minecraft:lightning_bolt 8 -60 8"],
  "at": [0, 100, 250],
  "player": [8, -60, 0],
  "cameras": [
    {"name": "front", "from": [8, -57, 16], "to": [8, -58, 8]},
    {"name": "top",   "from": [8, -45, 8.1], "to": [8, -60, 8], "fov": 50}
  ]}'
```

`at` is milliseconds of game time after the commands. Time is held in between, so all cameras see the same instant,
and whatever the client animates without random numbers looks the same every time. The commands are run by the player
with all permissions, client commands too, and one that fails fails the request with what it said. `player` matters
because only the chunks around the player are loaded; a flat test world has its surface at y = -60. A camera takes
`yaw` and `pitch` instead of `to`, and sees the player like anything else in the world. Without `cameras` the shots show
what the player sees. Blocks a command places
arrive with the next server tick, so not yet at 0.

A scenario does the same with `holdTime()`, `stepTime(ms)`, `resumeTime()`, `camera(...)`, `cameraBetween(from, to)`
and `cameraBack()`. While time is held, steps that wait for the game (`ticks`, `waitMs`) time out; `settleMs` and
`frames` go on as usual.

#### By hand

In a client kept open with `-PldTestKeepOpen`, or a visible live one:

```
/ldlib2_autotest run my_scenario
/ldlib2_autotest list
```

## The API

Every builder method returns the builder. The whole vocabulary is convenience over three primitives,
so anything the named steps do not cover is one lambda away:

```java
s.step("anything on the client thread", ctx -> { ... })   // TestContext
 .server("anything on the server thread", sc -> { ... })  // ServerContext, submitted and awaited
 .waitUntil("any condition", ctx -> ...)                  // the single waiting mechanism
```

**World / server** — `setBlock` `fill` `clearArea` `withBlockEntity` `teleportPlayer` `setGameMode`
`giveItem` `setHeldItem` `runCommand` `serverTicks` `awaitClientChunk` `awaitClientBlockEntity`
`networkDelay`

**Open UI** — `openScreenTest` `openScreen` `openModularUI` `useBlock` `awaitScreen`
`awaitModularUI` `awaitElement` `closeScreen`

**View** — `turnTo` `turnBy` `lookAt` `camera` `cameraBetween` `cameraBack`

**Time** — `holdTime` `stepTime` `resumeTime`

**Input** — `hover` `click` `rightClick` `middleClick` `shiftClick` `doubleClick` `clickAt` `scroll`
`drag` `dragTo` `focus` `blur` `key` `keyDown` `keyUp` `type` `typeInto`

**Wait / sync** — `frames` `ticks` `waitMs` `waitUntil` `waitUntilServer` `waitForText`
`waitForTextContains` **`waitForSync`**

**Assert** — `check` `checkServer` `checkEquals` `checkExists` `checkNotExists` `checkCount`
`checkText` `checkTextContains` `checkVisible` `checkHidden` `checkFocused` `checkHovered`
`checkClass` `checkBounds` `checkScreen` `checkValue`

**Capture** — `screenshot` `screenshotElement` `screenshotSurface`

**Structure** — `group` `repeat` `teardown` `teardownServer` `settleMs` `timeoutMs` `log`

**Video** — `take` `hold` `caption` `spotlight` `clearSpotlight` `zoom` `zoomTo` `zoomOut` `gameSpeed`

`timeoutMs` (5 seconds by default) is how long a step may wait for something that never happens. Steps that
take a known time - `waitMs`, `hold`, `ticks`, `serverTicks`, `turnTo`, `zoom` - get that time on top of
it, so `waitMs(14_000)` needs no `timeoutMs` of its own. `frames` gets a quarter of a second for each frame.

### A slow connection

`networkDelay(oneWayMs, jitterMs)` makes the client play as if the server were far away: every packet, in
both directions, arrives `oneWayMs` later, plus up to `jitterMs` more. It is **one way**, so a round trip
takes twice that - for a ping of 100 ms pass 50.

```java
s.networkDelay(50, 15)                 // from here on
 .click("#btn")
 .waitForText("#label", "43")
 .networkDelay(0)                      // off
 .step("or from code", ctx -> ctx.networkDelay(100, 0));
```

- It can be changed at any time, and is turned off when the scenario ends, also when it fails or times out.
- Packets keep their order. A line made faster delivers what is already on it first; one that is turned
  off delivers that at once.
- The jitter is the same sequence after every call, so a run repeats.
- `server(..)` steps do not go over the connection and are not delayed. In a multi-process test neither are
  barriers and probes, and each client sets its own delay: `.client("A", "far away", b -> b.networkDelay(100))`.
- It can only be turned on while in a world, and then outlives a trip back to the configuration phase.

### Targeting

Selectors go through LDLib2's own CSS engine: `tag`, `.class`, `#id`, `*`, descendant, `>`,
`:not(...)`, and state pseudo-classes (`:hover` → `.__hovered__`).

Selector **lists (`,`), attribute selectors (`[...]`) and `:nth-child` are rejected with an error**,
because the matcher silently mis-parses them rather than failing. Use `ctx.query(...)` instead:

```java
ctx.query("button").withText("+").excludeInternal().nth(1).one();
```

Every input step hit-tests the target's centre before acting, and fails with
`"resolved X but hit test returned Y"` if the element is occluded, clipped or off screen — so a test
can never silently click nothing and pass.

### A UI in its own OS window

`ctx.el`, `ctx.query` and every input step resolve through the UI behind `Minecraft#screen`. A UI
hosted in a `ModularUIWindow` is behind no screen at all: it takes its input from raw GLFW callbacks
on its own window and is drawn into an off-screen target that never reaches the game's frame. Three
things address that, and each is the only way to do its job:

```java
ctx.in(window.getModularUI(), "button")   // query that window's UI instead of the screen's
   .withText("Save").one();

ctx.input(window)                         // post into the window's own event queue
   .moveTo(element).mouseDown(MOUSE_LEFT);

s.screenshotSurface("label", ctx -> window.surface());   // read back the window's own framebuffer
```

`ctx.input(window)` posts real `OsWindowEvent`s, so the drain, the hit test, the move/resize gesture
check and the dispatch are all the window's own — not a shortcut around them. Coordinates are that
window's GUI space, which is what `ElementBounds` already reports for elements in its UI. Post one
primitive per step, exactly as with the screen driver: the queue is drained once per frame, so
anything that needs a frame to pass in between — a drag — will not start if you batch it.

Two things about it that are load-bearing rather than incidental:

- **One driver per window, kept for the whole scenario.** It remembers where `moveTo` last aimed and
  re-states that position with every button event. A window reads its *own* cached cursor when a
  button arrives, and the platform writes that cache too — so without the re-aim, a physical mouse
  drifting over the window between the aim and the press takes the synthetic click with it.
- **Press and release in the same step for a control that tears down its host** — a window's close
  button, or the debugger's window toggle. LDLib2 controls fire on MOUSE_DOWN, so by the next step
  there is no window left to release into.

## What gets verified

1. **Assertions** — `check(desc, cond)` records expected/actual; a failure marks the step failed and
   the scenario keeps going, so one run surfaces several problems.
2. **Screenshots** — full frames plus per-element crops, taken on the frame *after* the step so they
   never show stale state. A flat-colour image is flagged `SUSPECT` (usually a wrong framebuffer).
   Failures capture automatically.
3. **`report.json`** — schema-versioned, atomically written, with per-step status, timings, target
   bounds, hit-test result, checks, capture paths, and the full environment including the loaded mod
   list.

## Gotchas the harness handles for you

- **Hover is resolved during rendering.** Mouse events on `ModularUIWidget` route to a cached hovered
  element, so a click in the same frame as a cursor move hits the *previous* target. The runner runs
  one step per rendered frame and refreshes the hover before every dispatch.
- **Drags are multi-frame by nature.** A drag only starts when the source sees `MOUSE_LEAVE` while a
  button is held. `drag(...)` expands into eight frame-separated steps and tells you if the drag
  never started.
- **Settle is wall-clock, never frames.** A dev world renders far faster than it ticks, and
  `ModularUI#tick` — which refreshes data-bound labels — runs at 20 Hz. Use `ticks(n)` or a condition
  wait for anything data-driven.
- **The pointer.** `glfwSetCursorPos` moves the pointer of whoever is at the machine, and GLFW ignores
  it outright while the window is unfocused — so a harness built on it can only run in the foreground
  of an idle machine. `CursorState` is the seam that replaces it, the sibling of `KeyState` and there
  for the same reason.
- **Modifier keys.** `glfwGetKey` reads the physical keyboard and nothing in-process can move it, so
  `KeyState` is overridden for the duration of a run. `key(k, MOD_CONTROL)` therefore holds control
  as a real key rather than only setting the event's modifier mask — `UIEvent#isCtrlDown()` reads
  held state, so a mask alone would make ctrl+A behave like a bare A.
- **Stale worlds.** Each run gets a uniquely named world and sweeps `saves/ldtest_*` first — a leaked
  session lock breaks the *next* run, which is much harder to diagnose.

## Adopting it in your own mod

1. Depend on LDLib2 as usual.
2. Write scenarios in `src/main/java` with `@LDLRegisterClient(registry = UIScenario.REGISTRY)`.
3. Copy `gradle/ldlib2-uitest.gradle` into your mod and `apply from:` it — it carries both the
   `-PldTest` wiring and the `verifyUiTest` task, and is inert without `-PldTest`.
4. `gradlew runClient -PldTest=group:<yourmod>`.

---

# Multi-process tests (dedicated server + N clients)

Everything above runs one client against its integrated server. The multi-process harness tests the
**full wire**: one real dedicated server plus one client per role, connected over localhost, driven
in lockstep. This is how you test what a *second* player sees — `@DescSynced` world sync, per-player
UI sessions, C2S interaction packets, RPC — against the same code paths production runs.

```
gradlew runMpTest -PldMpTest=mp_sync_smoke
  -> build/ldlib2-mptest/report.json      merged, machine-readable
  -> build/ldlib2-mptest/report.txt       human summary
  -> build/ldlib2-mptest/server/          the dedicated server's own report + gradle.log
  -> build/ldlib2-mptest/clientA|B/       each client's report, log and screenshots
```

One command spawns `runMpServer` + `runMpClientA`/`runMpClientB` as child Gradle builds, prepares
`runs/mpServer` (fresh flat world, offline mode, a free port), coordinates everything over a local
TCP hub, merges the three reports, and fails the build via `verifyMpTest` if anything failed —
a missing report included. A dying orchestrator can never leak game processes: every process treats
a dropped hub connection as "shut down now".

## Writing a multi-process scenario

A scenario is an ordered list of **segments**. Each segment is owned by one side; everyone else
waits at a barrier. Inside a `client(..)` block the entire `ScenarioBuilder` DSL above is available
unchanged.

```java
@LDLRegister(name = "my_sync", group = "mymod", registry = MPScenario.REGISTRY,
             environment = RegistrationEnvironment.DEV_ONLY)   // plain @LDLRegister - both dists discover it
public class MySyncScenario implements MPScenario {
    public void configure(MPScenarioOptions o) { o.clients("A", "B"); }

    public void define(MPScenarioBuilder s) {
        s.server("place machine", sc -> { ... })               // dedicated server thread
         .client("A", "open ui and click", b -> b              // ordinary ScenarioBuilder steps
                 .useBlock(POS)                                // real C2S use packet in MP mode
                 .awaitScreen(ModularUIContainerScreen.class)
                 .click("#btn").screenshot("clicked"))
         .serverWaitUntil("server saw it", sc -> ...)          // re-checked every tick
         .server("assert authoritative state", sc -> sc.check(...))
         .client("B", "other client sees it", b -> b
                 .useBlock(POS).waitForText("#label", "43"))
         .sync("value converged on B", "B",                    // cross-process waitForSync
                 sc  -> sc.blockEntity(POS, MyBE.class).getValue(),
                 ctx -> ctx.clientBlockEntity(POS, MyBE.class).getValue())
         .allClients("close", b -> b.closeScreen())            // every client, barrier waits for all
         .teardownServer("clean", sc -> { ... });              // teardown = owned-only, no barriers
    }
}
```

Segment vocabulary: `server` (one task), `serverWaitUntil` (per-tick poll), `client(role, block)`,
`allClients(block)`, `sync`/`syncAll` (client polls until its value equals the server's, fetched as
a probe over the control channel and compared by Gson JSON form — keep values to primitives/strings),
`fetch`/`fetchOn` (below), `teardownServer`/`teardownClient`/`teardownAllClients`.

The server may enter a scenario while a client is still closing its screens after the previous one.
Before a `server` segment that opens a menu, put a `client` segment, or the client may close it again.

### Asserting with a tolerance: `fetch`

`sync` compares by JSON equality, which is right for a synced integer and useless for anything
continuous — two processes whose body angles differ by a twentieth of a degree agree about
everything that matters, and no rounding makes a live float converge on the nose. `fetch` copies
the server's number into every client's scratch state once, and leaves the comparison to the client:

```java
.fetch("server.yaw", "the body angle the server holds", Double.class,
        sc -> (double) mover(sc).yaw())
.client("B", "and this client agrees", b -> b.check("within a tick of turning", ctx -> {
    double server = ctx.get("server.yaw");
    double here   = moverOf(ctx, "LDTestA").yaw();
    ctx.log("server " + server + ", here " + here);        // in the report either way
    return Math.abs(Mth.wrapDegrees(server - here)) < 2.0;
}))
```

The reading is taken when the segment runs, so put the `fetch` where you want the sample taken —
what a later step compares against is the server at a known point in the scenario, not at whenever
that step happened to fire. `fetchOn(role, ...)` restricts it to one client. Use `Double.class`
for anything numeric: Gson reads a bare JSON number as a double.

Semantics worth knowing:

- **Soft check failures do not gate other processes** — `check(..)` marks the step failed and the
  run FAIL, exactly like solo. Only a *thrown* step (or a timeout) aborts: the owner broadcasts its
  unfinished segments as ABORTED, every other process's barrier throws, and everyone converges on
  its own teardown, then the next scenario.
- **`server(..)` helpers inside client blocks throw.** A multi-process client has no integrated
  server; world mutation belongs in `s.server(..)` segments, cross-process waits in `s.sync(..)`.
  `useBlock` is the exception — in MP mode it switches to the real client-side interaction path.
- **`ServerContext.player(role)`** resolves a role's player on the dedicated server
  (usernames are `LDTest<role>`); `players()` gives all of them.
- **`define()` runs in every process and must be deterministic** — same segments, same order,
  everywhere. Never branch on live state in `define`; segment bodies are where that happens.
- **A client skips scenarios it has no role in, but its next scenario's clock starts immediately** —
  while the others are still on the earlier scenario, it sits in its first barrier. When scenarios
  with different `clients(..)` sets share a run, size `scenarioTimeoutMs` to cover the scenarios a
  non-participant waits through.

## The dist rule (the one way to break the harness)

`define()` also runs in the **dedicated-server process**, so the scenario class must stay loadable
there. Method *signatures* resolve when a class links; bodies are lazy. In practice:

- Fine: `Consumer<ServerContext>`, `Consumer<ScenarioBuilder>` blocks, inner `ctx -> ...` steps,
  `Predicate<TestContext>`, sync getters returning boxed values, class literals like
  `awaitScreen(Foo.class)` (resolved only when the owning client expands the block).
- **Not fine**: a lambda whose erased signature names a client-only type — e.g.
  `Function<TestContext, Screen>` factories (`openScreen`), or a lambda capturing a client-typed
  local. Use `openScreenTest(name)` or move the code into an `@OnlyIn(Dist.CLIENT)` helper class
  referenced only inside step bodies.

`MPScenarioDistLoadingTest` (a game test, so it runs in every `runGameTestServer`) instantiates and
defines every registered MP scenario on the dedicated dist — a violation fails there with the
scenario's name instead of crashing a live `runMpTest`.

## Running

| Command | Effect |
|---|---|
| `gradlew runMpTest` | every registered MP scenario (`-PldMpTest=all`) |
| `-PldMpTest=<name\|a,b\|group:x\|tag:y\|regex:p>` | the same selection grammar as `-PldTest` |
| `-PldMpClients=A,B` | which client processes to launch (default `A,B`; scenarios needing absent roles are skipped) |

A cold run takes ~1–2 minutes: three child Gradle builds boot in parallel, clients join over
localhost, scenarios run in lockstep, reports merge. Timings inside client blocks are the solo
defaults; barriers use the scenario budget (`MPScenarioOptions#scenarioTimeoutMs`, default 5 min)
because they legitimately span another process's whole segment.

Debugging order when a run fails: `build/ldlib2-mptest/report.txt` (which role, which segment),
then that role's `report.json` and screenshots, then its `gradle.log`. The orchestrator's own
`[mptest]` lines in the build output show the hub's view: who connected, who joined, which
scenario ended how, who exited with what.

## Where the multi-process code lives

| Piece | Location |
|---|---|
| public API (`MPScenario`, `MPScenarioBuilder`, `MPScenarioOptions`, `MPSegment`) | `com.lowdragmc.lowdraglib2.uitest.mp` |
| control protocol + hub client + orchestrator (no Minecraft imports) | `...uitest.mp` (`MPMessages`, `MPHubClient`, `MPTestOrchestrator`) |
| client-side compiler/session glue | `com.lowdragmc.lowdraglib2.uitest.MPClientSession` |
| dedicated-server runner + bootstrap | `...uitest.MPServerRunner`, `...uitest.MPServerBootstrap` |
| Gradle wiring (`runMpTest`, `verifyMpTest`, the three child runs) | `gradle/ldlib2-mptest.gradle` |
| LDLib2's own MP scenarios | `com.lowdragmc.lowdraglib2.test.uitest.mp` |

Adopting it downstream mirrors the solo harness: write `MPScenario`s in `src/main/java`, copy
`gradle/ldlib2-mptest.gradle` next to your `runs { }` block, and run
`gradlew runMpTest -PldMpTest=group:<yourmod>`.

## Where the code lives

| Package | Contents |
|---|---|
| `com.lowdragmc.lowdraglib2.uitest` | public API + engine: `UIScenario`, `UIRecording`, `ScenarioBuilder`, `TestContext`, `ServerContext`, `UITestRunner`, `HarnessClient` for mods that call GLFW, and the shard split (`ShardPlan`, `ShardWeights`) |
| `...uitest.input` | `InputDriver`, synthetic/real drivers, `Keys`, `WindowInput` (a UI in its own OS window) |
| `...uitest.target` | selector validation, stable element paths, text extraction |
| `...uitest.capture` | framebuffer readback and cropping |
| `...uitest.record` | video takes: the stepped clock, GPU YUV conversion, ffmpeg encoding |
| `...uitest.live` | the live client: HTTP requests, class and resource reloading, `LiveReloadEvent` |
| `...uitest.report` | report model and writer |
| `...uitest.par` | `ParallelTestOrchestrator` (no Minecraft imports); Gradle wiring in `gradle/ldlib2-uitest-par.gradle` |
| `...uitest.proc` | `ChildBuilds`, shared by both orchestrators for launching and reaping child Gradle builds |
| `com.lowdragmc.lowdraglib2.gui.ui.utils` | the seams a run installs itself into: `KeyState`, `CursorState`, `RawInputGate` |
| `com.lowdragmc.lowdraglib2.test.uitest` | LDLib2's own scenarios and recordings (dev only) |
