# TASPlayback — Progress

| Milestone | Status |
|---|---|
| Plan | Approved 2026-11-27 (decisions in PLAN.md §12) |
| 0 Build skeleton | Done |
| 1 core | Done |
| 2 Vertical slice (1.21.11, 1.12.2-forge, 1.12.2-legacyfabric) | Done |
| 3 GUI Tier 1 (1.21.11, 1.12.2-forge, 1.12.2-legacyfabric) | Done |
| 4 Sound (1.21.11, 1.12.2-forge, 1.12.2-legacyfabric) | Done |
| 5 Exporter (1.21.11, 1.12.2-forge, 1.12.2-legacyfabric) | Done |
| **6 Port to 1.14.4, 1.16.5, 1.20.1, 26.3** | **Done** |
| 7 Savestate/tickrate integrations | not started |
| 8 Tier 2, polish, CI, docs | not started |

## Compatibility matrix

"Boots" = the dev client started headless (Xvfb + Mesa llvmpipe), logged TASPlayback's init line, logged the
smoke mixin line (proving mixin + remapping work), and reached the title screen with no crash report.

| Node | Loader / toolchain | Java | Jar builds | Mixin target namespace in jar | Boots | Record + replay (M2) | GUI screens (M3) | Sound (M4) | Export (M5) | Notes |
|---|---|---|---|---|---|---|---|---|---|---|
| 1.12.2-forge | Forge 14.23.5.2847, RFG 2.0.6, MixinBooter 12.5 | 8 | ✅ | MCP class names + SRG refmap | ✅ | ✅ avg diff 0.04 | ✅ avg diff 0.02 | ✅ | ✅ | |
| 1.12.2-legacyfabric | LegacyFabric, legacy-looming 1.16.1 (Loom 1.16.3), `net.legacyfabric:yarn:1.12.2+build.mcp` | 8 | ✅ | `net/minecraft/class_1600` (LegacyFabric intermediary, same as released TASmod) | ✅ | ✅ avg diff 0.03 | ✅ avg diff 0.02 | ✅ | ✅ | |
| 1.14.4 | Fabric, Loom 1.19.4 (remap), Mojang mappings | 8 | ✅ | `class_310` (Fabric intermediary) | ✅ | ✅ avg diff 0.07 (M6) | ✅ (M6) | ✅ | ✅ | RNG tripwire not measurable |
| 1.16.5 | same | 8 | ✅ | intermediary | ✅ | ✅ avg diff 0.10 (M6) | ✅ (M6) | ✅ | ✅ | RNG tripwire not measurable |
| 1.20.1 | same | 17 | ✅ | intermediary | ✅ | ✅ avg diff 0.17 (M6) | ✅ (M6) | ✅ | ✅ | |
| 1.21.11 | same | 21 | ✅ | `class_310` | ✅ | ✅ avg diff 0.51 | ✅ avg diff 0.29 | ✅ | ✅ | |
| 26.3 | Fabric, Loom 1.19.4 (no remap), unobfuscated | 25 | ✅ | `net/minecraft/client/Minecraft` | ✅ | ✅ avg diff 0.88 (M6) | ✅ (M6) | ✅ | ✅ | headless needs `SDL_VIDEO_FORCE_EGL=1` (see below); under KWin it uses Vulkan |

Evidence: `docs/m0/smoke-contact-sheet.jpg` (title screens of all seven, in table order).

## Milestone 6 report: port to 1.14.4, 1.16.5, 1.20.1 and 26.3

### What works
Recording, replay (world, camera, HUD, hand, cursor, GUI screens), sound and video export now run on all
seven nodes. Each new node is its own era package with its own mixin config (`fabric/mc1144`, `mc1165`,
`mc1201`, `mc263`), copied from the nearest working era and adapted against that version's decompiled
sources. Per era, the main differences:

- **26.3** (from `mc12111`): the frame is split into update, extract and render. Screens, overlay state and
  F1 moved to `Gui`/`Hud`; GUI drawing is `GuiGraphicsExtractor`, and the overlay is injected into
  `Gui.extractRenderState`. Camera pose and both FOVs are set inside `Camera.update` (before culling). Arm
  swing is `LivingEntity.SwingState`; the first-person hand state is on the player; SDL3 input
  (`onMove` relative motion, `CharacterEvent` without modifiers); GPU classes in `com.mojang.renderpearl`.
- **1.20.1** (from `mc12111`): the singleplayer channel passes packet objects, so the world stream records
  each play packet **encoded when the main thread handles it** (as on 1.12.2) by wrapping the task
  `PacketUtils` schedules; bundles are recorded as their parts. Replay decodes and handles them on a play
  listener over an `EmbeddedChannel`. NBT item stacks, the old `Timer`, raw GLFW callbacks, `PoseStack`
  GUI, synchronous screenshots, `OggAudioStream`, `glReadPixels` export read-back.
- **1.16.5** (from `mc1201`, Java 8): nullable packet ids and `createPacket` + `read`; client block changes
  are recorded inside the player's own break/place actions (no prediction handler before 1.19, the
  1.12.2 approach); entity/inventory fields instead of getters; walk animation fields on `LivingEntity`;
  F3 lines via `get{Game,System}Information`; `TextComponent`, `Button` constructors.
- **1.14.4** (from `mc1165`): fixed-function GUI (`GlStateManager`, no `PoseStack`); `mc.window`; entity
  `x/y/z` fields; `thirdPersonView` instead of `CameraType`; `MultiPlayerLevel`; 3-argument `setBlock`;
  `Timer.advanceTime` returns nothing (the replay sets `timer.ticks`); level type `FLAT`; float sound
  positions.

Shared fixes found while porting:
- **Local connection race (all modern eras).** `Connection.channel` is set in `channelActive` on the netty
  thread and could still be null when `connectToLocalServer` returned; on 26.3 this aborted the world load
  once. The recorder now takes the channel from the completed connect future.
- The scripted session on 1.14.4 and 1.16.5 disables block drops: whether the broken block's drop is
  picked up depends on integrated-server thread timing, which made even two runs without recording differ
  (seen once in each direction across runs).

### How I verified it
All runs headless (virtual KWin session, real GPU), this machine. `buildAll` builds all 7 jars; core tests
70/70 on Java 21 and Java 8.

| Node | Image diff avg / max (frames compared) | Sounds recorded / replayed | Mix vs. live output (correlation) | Determinism off = off = on | RNG tripwire | Export frames (expected) | Sync clicks inside their frame |
|---|---|---|---|---|---|---|---|
| 26.3 | 0.88 / 60.5 (169; max = world join) | 31 / 31 | 0.958 | ✅ | 0 | 2010 (2010) | 30 of 31 |
| 1.20.1 | 0.17 / 20.1 (185) | 32 / 32 | 0.921 | ✅ | 0 | 1970 (1970) | 31 of 31 |
| 1.16.5 | 0.10 / 1.28 (191) | 34 / 34 | 0.932 | ✅ | not measurable | 1934 (1934) | 31 of 31 |
| 1.14.4 | 0.07 / 1.63 (192) | 33 / 33 | 0.776 | ✅ | not measurable | 1934 (1934) | 33 of 33 |

Exported frames checked by eye on every node: upright, GUI and cursor drawn.

### Remaining differences and open risks
- **Intermittent image-diff plateau on the modern nodes.** Some runs (1.21.11, 26.3, 1.20.1) show a steady
  2–3.5 mean difference over the first ~7 s instead of ~0; reruns of the same node are clean. The timing
  matches a toast (the replay logs toast in/out sounds there). Not yet explained; needs a captured bad run.
- **26.3 computes a sound's pitch only after it got a channel**, so sounds muted by their category volume
  are not recorded on this node (1.21.11 and older record them).
- **1.14.4's offline mix matches its live output less well** (correlation 0.776) than the other modern
  nodes (0.92–0.96); timing matches (median −5 ms). Same open question as the 1.12.2 mix (M4).
- **1.14.4 and 1.16.5** use `java.util.Random`, so the RNG tripwire cannot be measured there (as on 1.12.2);
  determinism still holds.
- 1.16.5 was exported before the drop change in its script; the change only affects the scripted session.
- The `fabric.mod.json` version ranges per node (e.g. 1.16.5 → `>=1.16.2 <=1.16.5`) are still unchecked
  against the range endpoints; only the named versions were tested.

## Milestone 5 report: video exporter on 1.21.11, 1.12.2-forge and 1.12.2-legacyfabric

### What works
- **Export a recording to MP4** (H.264 CRF 18 + AAC, 60 fps by default) next to the recording as
  `<recording>.mp4`. In game: the new **Export** button beside each recording in *TAS Replays*. Dev trigger:
  `-Dtasplayback.exportVideo=latest|<path>`, `-Dtasplayback.exportFps=N`, `-Dtasplayback.ffmpeg=<path>`.
  Esc cancels. Needs `ffmpeg` on the PATH.
- **How:** the replay runs in a new `EXPORT` mode. Output frame `n` shows time `n / fps` of the playback
  clock (game time at 20 TPS, frozen spans collapsed); in-between recorded frames are interpolated as in
  real-time playback. The sound mix (`RecordingMix`, M4) is rendered first on a worker thread; then each
  finished frame (world, GUI, replay cursor; no status line) is read back and streamed as raw RGBA into
  ffmpeg through `core/export/FramePipe` (writer thread, bounded queue, back-pressure on the render
  thread). ffmpeg muxes the WAV (`-shortest`). The final wait for ffmpeg runs off the render thread.
  - 1.21.11 (`VideoExport`): asynchronous GPU read-back with `copyTextureToBuffer` + a mapped buffer (the
    same API vanilla screenshots use, without their per-pixel conversion).
  - 1.12.2 (`LegacyVideoExport`): synchronous `glReadPixels` after the overlay. Fine at the sizes tested;
    double-buffered PBOs remain an option if larger exports are too slow.
- **No live sound during export**; the replayed world's own sounds are still dropped.
- **`core/export/ExportTimeline`** (frame count and times) and **`FramePipe`**, both unit-tested.

### How I verified it
`./gradlew :core:test :core:testJava8`: 70 tests, all passing on Java 21 and Java 8 (new: frames arrive in
order through a real child process; an encoder that exits early is reported; timeline frame counts,
including 29.97 fps).

`scripts/export-verify.sh` records the scripted session, exports it at 60 fps with
`-Dtasplayback.exportSyncTest=true`, and checks the file with `scripts/check-export.py`. In sync-test mode
the mix replaces every recorded sound with a 5 ms click (no distance attenuation), and the exporter paints
a frame white when a recorded sound starts within it. So every white frame `t` must have a click in
`(t − 1/60 s, t]`, i.e. an offset between −16.7 ms and 0. All runs headless (KWin), 854×480:

| Node | Frames (expected) | Video / audio length | Flash frames with their click inside the frame interval (±2 ms) | Offsets |
|---|---|---|---|---|
| 1.21.11 | same | 21 | ✅ | `class_310` | ✅ | ✅ avg diff 0.51 | ✅ avg diff 0.29 | ✅ | ✅ | |
| 1.21.11, recorded at tick rate 5 | 1938 (1938) | 32.300 / 32.299 s | 30 of 31 | median −9.0 ms |
| 1.12.2-forge | Forge 14.23.5.2847, RFG 2.0.6, MixinBooter 12.5 | 8 | ✅ | MCP class names + SRG refmap | ✅ | ✅ avg diff 0.04 | ✅ avg diff 0.02 | ✅ | ✅ | |
| 1.12.2-legacyfabric | LegacyFabric, legacy-looming 1.16.1 (Loom 1.16.3), `net.legacyfabric:yarn:1.12.2+build.mcp` | 8 | ✅ | `net/minecraft/class_1600` (LegacyFabric intermediary, same as released TASmod) | ✅ | ✅ avg diff 0.03 | ✅ avg diff 0.02 | ✅ | ✅ | |

The tick-rate-5 recording took about 128 s of wall time for its 640 ticks (128 one-second chunks) and
exported to 32.3 s, as game time at 20 TPS should. This is PLAN's M5 acceptance case (60 fps export of a
low-tickrate recording, A/V sync checked with a click track).

Exporting 32 s took about 34 s at 854×480 (libx264 `medium`) on this machine. Exported frames were checked
by eye: upright, GUI and tooltips present, cursor drawn.

### Found and fixed
- **The 1.21.11 replay cursor rendered as the missing-texture square.** The mod runs without Fabric API,
  so its assets never reach the resource manager and the cursor sprite did not exist (the M2/M3 image
  tests ran with `noCursor`, which hid it). The cursor is now drawn from the PNG in the mod jar.
- A race in both exporters: the sound mix could finish between a skipped replay advance and the end of the
  same frame, so a frame was captured before the timeline existed (failed to start ffmpeg). Only frames the
  replay was advanced to are captured now.

### Open risks
- **Export size is the current window's framebuffer size** (rounded down to even). The GUI is exact only
  when it matches the recorded window size; a resolution option (render to an off-screen target) is not
  built yet.
- The *Export* buttons were not clicked in a test (the scripted path calls the same method).
- Image-sequence output (supported by `FfmpegCommand`) is not exposed yet; settings UI comes in M8.
- The 1.12.2 click offsets sit at the early edge of the frame interval, up to 3 ms outside it. Below one
  sample block of the detector plus AAC framing, but not explained exactly.

## Milestone 4 report: sound on 1.21.11, 1.12.2-forge and 1.12.2-legacyfabric

### What works
- **Recording.** Every sound the game starts is written to `sounds.bin` (format: `docs/tasp-format.md`,
  "How the fields are filled"). The hook sits after the game resolved the variant, volume and pitch, so it
  only reads the results; nothing re-rolls. Tickable sounds (minecarts, elytra, ...) record UPDATE events when
  volume, pitch or position change; STOP and STOP_ALL are recorded too. Sounds started in a client tick are
  keyed to the tick boundary.
  - 1.21.11: `SoundEngineEraMixin` (`SoundEngine.play` after `calculatePitch`, `tickInGameSound`, `stop`, `stopAll`).
  - 1.12.2: `SoundManagerLegacyMixin` (`SoundManager.playSound` after `getClampedPitch`, `updateAllSounds`,
    `stopSound`, `stopAllSounds`). The injection points exist in both the Forge-patched and the vanilla
    (LegacyFabric) method bodies; no `@Redirect`, so no clash with TASmod.
- **Live playback.** During replay the replayed world's own sounds are dropped, and the recorded ones play
  through the real sound engine as replay sound instances that carry the recorded variant (`ReplaySound`,
  `LegacyReplaySound`). They run at their recorded tick and frame, subtitles still work, recorded updates
  move them, and pausing the replay pauses them. The viewer's category volumes apply.
- **Offline mix (audio half of M5).** `core/audio/SoundSchedule` turns sound events into scheduled sounds on
  a `PlaybackClock`, plus a listener track from the recorded camera; `RecordingMix` renders a recording to a
  48 kHz WAV. OGGs come from the game's resource manager and are decoded with the game's own JOrbis
  (1.21.11: `JOrbisAudioStream`; 1.12.2: the `com.jcraft.jorbis` library paulscode ships, decode loop in
  `LegacySoundExport`). Nothing is vendored. Distance model per node: linear, clamped, reference 0, rolloff 1,
  max = recorded attenuation distance (1.21.11 `Channel.linearAttenuation`; paulscode's linear gain on 1.12.2).
  Dev trigger: `-Dtasplayback.exportWav=true` writes `<recording>.wav` after a replay (`=wall` also writes
  `<recording>.wall.wav` on the recorded wall clock, for A/B checks). The export runs off the game thread.
- **Tests run headless on a desktop without Xvfb.** `scripts/devtest.sh` falls back to a virtual KWin
  session (`kwin_wayland --virtual` + Xwayland), which renders off-screen on the real GPU. Game audio goes
  to OpenAL Soft's wave backend (`<log>.wav`), so no speakers are used and the file is what the game played.
  `scripts/compare-audio.py` compares two WAVs by loudness envelope.

### How I verified it
`./gradlew :core:test :core:testJava8`: 67 tests, all passing on Java 21 and Java 8 (13 new in
`SoundScheduleTest`: tick-exact placement, clamping, stop/update/stop-all, delayed loops, missing files,
category gain, listener track, mixing at the scheduled sample).

Scripted record → replay (`scripts/record-replay-verify.sh`, this machine, RTX 3050):

| Node | Display | Image diff avg / max | Sounds recorded / replayed | Offline mix vs. live game output: envelope correlation, median local lag, RMS live / mix |
|---|---|---|---|---|
| 1.21.11 | same | 21 | ✅ | `class_310` | ✅ | ✅ avg diff 0.51 | ✅ avg diff 0.29 | ✅ | ✅ | |
| 1.21.11 | same | 21 | ✅ | `class_310` | ✅ | ✅ avg diff 0.51 | ✅ avg diff 0.29 | ✅ | ✅ | |
| 1.12.2-forge | Forge 14.23.5.2847, RFG 2.0.6, MixinBooter 12.5 | 8 | ✅ | MCP class names + SRG refmap | ✅ | ✅ avg diff 0.04 | ✅ avg diff 0.02 | ✅ | ✅ | |
| 1.12.2-legacyfabric | LegacyFabric, legacy-looming 1.16.1 (Loom 1.16.3), `net.legacyfabric:yarn:1.12.2+build.mcp` | 8 | ✅ | `net/minecraft/class_1600` (LegacyFabric intermediary, same as released TASmod) | ✅ | ✅ avg diff 0.03 | ✅ avg diff 0.02 | ✅ | ✅ | |

Determinism (`scripts/determinism.sh`, off = off = on): identical on all three nodes; RNG tripwire on
1.21.11: 0 violations.

The A/B comparison uses the mix on the recorded wall clock (`.wall.wav`). The game-time mix (the export
timeline) differs from the live output by design: the live 1.12.2 client ran about 0.5% slower than
20 TPS in wall time (lag drifts 0 → 130 ms over 27 s), and paused spans are collapsed.

### Remaining differences and open risks
- **The 1.12.2 mix matches less well than 1.21.11** (correlation 0.76–0.81 vs 0.94–0.98; Forge mix 25%
  louder). Likely causes, not yet checked: paulscode's listener is the player entity, not the camera
  (third-person shots), UI sounds sit at the world origin and are panned, and 1.12.2 clamps
  `volume × category` together. Timing matches (median lag ≤ 10 ms).
- **What is recorded depends on the audio device.** If the engine has no device (OpenAL failed to open),
  the game plays nothing and nothing is recorded. On 1.12.2 a master volume of 0 also skips recording.
- **The "replayed world made the same sound" match is low (12–24%)** by nature: footsteps and block-hit
  sounds come from local-player simulation, which replay restores instead of simulating. The recorded
  sounds are what is heard, so this does not affect playback.
- **Music in replay** is the recorded music; the replayed client's music manager keeps trying to start
  its own track (dropped). Sounds of paused spans: paused in the recording and collapsed in the export.
- **Speed ≠ 1:** live playback keeps pitch; sounds start at the right game time but play at normal speed.
- **Found and fixed while testing:**
  - On a desktop the 1.21.11 dev window could start unfocused and open the pause menu; DevTest and replay
    now turn off pause-on-lost-focus (1.12.2 already did).
  - The 1.12.2 DevTest could hang forever on world exit: `sendQuittingDisconnectingPacket()` made the
    integrated server stop itself, and `loadWorld(null)` then waited on a task of the stopped server. It
    now calls only `loadWorld(null)`.
- **Still needs a human:** an A/B listening check (the envelope numbers above are the objective part), plus
  the open checks from §3.4 of HANDOFF.md.

## Milestone 3 report: GUI screens (Tier 1) on 1.21.11, 1.12.2-forge and 1.12.2-legacyfabric

### What works

Screens are rebuilt by the real game code, not drawn from a capture. During recording, `gui.bin` gets:

- **INPUT**: raw GUI input as the screen received it. On 1.21.11 that is the GLFW mouse button, move,
  scroll, key and char callbacks, replayed into vanilla's `MouseHandler`/`KeyboardHandler`. On 1.12.2 it is
  the resolved arguments of `mouseClicked`, `mouseReleased`, `mouseClickMove` and `keyTyped`, plus the
  shift/ctrl/alt state. Replay calls the same methods.
- **SCREEN**: client-opened screens. Replay reopens the inventory, the creative inventory, chat (with its
  starting text) and the pause menu. Server-opened containers still come from the replayed packets.
- **MENU_STATE**: slot contents and the carried stack, compared each frame. This is a safety net: replayed
  clicks already produce the same result, and this catches anything the server corrected.
- **SCREEN_STATE** (1.12.2): the creative inventory's scroll position.
- **DEBUG_TEXT**: the F3 lines, recorded when they change and shown verbatim. Live FPS, memory and so on
  would differ.

During replay, live keyboard and mouse input never reaches a screen. Replay controls still work while a
screen is open. Hover highlights and tooltips follow the recorded cursor, and the 1.12.2 pause menu shows
the buttons as recorded ("Save and Quit", LAN enabled), although the replay client has no integrated server.

TASmod compatibility: TASmod `@Redirect`s every LWJGL `Mouse`/`Keyboard` read in `GuiScreen`. TASPlayback
uses `@WrapOperation` on the screen-method call sites and `@Inject` elsewhere, so both mods can apply
their mixins together.

### How I verified it

The scripted dev test continues after the M2 script with a GUI phase, the same on every node:

1. Open the inventory, pick up the stone stack, drop one item with a right click, and place the rest.
2. Hover the planks (tooltip).
3. Open the recipe book and type "plank" into its search box.
4. Wander the cursor over the grid, then press ESC.
5. Open chat, type "hello tas", and press Enter.
6. Turn F3 on, then off.
7. Open the pause menu, then close it.

`scripts/record-replay-verify.sh` records the run, replays it, and compares frames. `scripts/determinism.sh`
compares the final state with recording off, off, and on.

| Node | Frames compared | Mean abs diff (0-255) avg / max | Determinism off = off = on |
|---|---|---|---|
| 1.21.11 | same | 21 | ✅ | `class_310` | ✅ | ✅ avg diff 0.51 | ✅ avg diff 0.29 | ✅ | ✅ | |
| 1.12.2-forge | Forge 14.23.5.2847, RFG 2.0.6, MixinBooter 12.5 | 8 | ✅ | MCP class names + SRG refmap | ✅ | ✅ avg diff 0.04 | ✅ avg diff 0.02 | ✅ | ✅ | |
| 1.12.2-legacyfabric | LegacyFabric, legacy-looming 1.16.1 (Loom 1.16.3), `net.legacyfabric:yarn:1.12.2+build.mcp` | 8 | ✅ | `net/minecraft/class_1600` (LegacyFabric intermediary, same as released TASmod) | ✅ | ✅ avg diff 0.03 | ✅ avg diff 0.02 | ✅ | ✅ | |

The final inventory after replay is identical to the recording on every node (1 stone in slot 10, 29 in
slot 12). Record-vs-replay contact sheets are in `docs/m3/` (recording on the left, replay on the right).

Bugs found and fixed while verifying 1.12.2:

- **Pause menu.** The replay showed "Disconnect" and a disabled LAN button, because there is no
  integrated server. The SCREEN event now carries both states.
- **Hover lag.** The cursor was set from the previous frame's record, so the tooltip appeared one frame
  late (Forge 1.6 diff spike). It is now set after the frame is chosen.

### Remaining differences and open risks

1. **Test input on 1.12.2.** LWJGL 2 has no way to inject input events, so the dev test calls the same
   path the wrapped call sites call (record, then invoke the screen method). The `@WrapOperation` hooks
   themselves are only proven to apply (mixin load), not driven by real input events in CI. They need a
   manual check with a real mouse.
2. **Double clicks on 1.12.2.** `GuiContainer` measures double clicks with `Minecraft.getSystemTime()`,
   not the recorded time, so a fast replay could miss a shift-double-click "collect all".
3. **Mouse precision on 1.12.2.** The mouse is integer-only, so hover over 1-px borders can differ after
   window scaling. Replay is assumed to run at the recorded window size.
4. **Other screens.** Client screens reached by clicks inside a replayed screen (Options…, Statistics,
   recipe book tabs) are rebuilt by the replayed clicks. Screens opened by a keybind with no screen open,
   other than inventory, chat and pause (for example the advancements key), are not reopened yet: Tier 2 (M8).
5. **Modded screens.** Text fields and widgets of other mods replay only through the same input path.
   Mods that read LWJGL directly in `drawScreen` may differ.

## Milestone 2 report: vertical slice on 1.21.11, 1.12.2-forge and 1.12.2-legacyfabric

### What works
- **Recording** (F8 toggles; the recording starts with the next world join and spans every rejoin as a
  new segment). Everything is captured read-only and handed to the non-blocking writer:
  - **World:** on 1.21.11 the singleplayer pipeline already carries encoded packets, so a netty tee
    copies the raw frames, and a hook on the main-thread packet queue records when each one was handled
    (`RAW_FRAME` + `DELIVER`). On 1.12.2 the channel carries packet objects, so each packet is encoded
    with its own codec at the moment the main thread handles it (`PACKET`).
  - **Per tick:** the local player's render state (positions and their "old" values, rotations, body
    and head yaw, view bob, hand sway, swing, use-item, hurt and death, walk animation, cape motion,
    portal and nausea warp, attack cooldown, selected slot, hand-renderer equip state and items, own
    block-break progress), inventory changes as the client saw them, and block changes the client
    predicted for its own actions.
  - **Per frame:** final camera position and rotation, world and hand FOV, perspective, raw and
    GUI-scaled mouse position, buttons, held keys, flags (cursor grabbed, screen open, F1, paused, F3),
    window, framebuffer and GUI scale, wall-clock time (metadata only).
- **Playback** (title screen → "TAS Replays", or `-Dtasplayback.autoplay`). A replay connection with no
  server behind it is fed the recorded packets at their recorded points: on 1.21.11 a vanilla in-memory
  pipeline on a netty `EmbeddedChannel`, so login, configuration and play run through the real
  listeners; on 1.12.2 a `NetHandlerPlayClient` (Forge also gets a `NetworkDispatcher`). The replay
  runs client ticks itself, one at a time, sets the partial tick from the `PlaybackClock`, and restores
  the recorded player state after each tick. The vanilla renderer then produces the frame, with camera
  and FOV overridden from the recording on 1.21.11. Frozen spans are skipped. The cursor is drawn from
  the recorded position, since the OS cursor is never in the framebuffer. Toasts on 1.21.11 animate on
  the recorded wall clock. Controls: Space pause, Left/Right frame step, Up/Down speed.

### How I verified it
`scripts/record-replay-verify.sh` runs a scripted session (fixed-seed superflat world, teleport,
`/give`, walk, turn, jump, hotbar changes, break and place blocks, third-person front and back) with
thumbnails captured every 10 frames, then replays it frame by frame in a fresh client and compares.
`scripts/determinism.sh` runs the same script with recording off, off again (vanilla baseline) and on.

| Node | Frames compared | Mean abs diff (0-255) avg / max | Full-size frames pixel-identical | Determinism off = off = on | RNG tripwire |
|---|---|---|---|---|---|
| 1.21.11 | same | 21 | ✅ | `class_310` | ✅ | ✅ avg diff 0.51 | ✅ avg diff 0.29 | ✅ | ✅ | |
| 1.12.2-forge | Forge 14.23.5.2847, RFG 2.0.6, MixinBooter 12.5 | 8 | ✅ | MCP class names + SRG refmap | ✅ | ✅ avg diff 0.04 | ✅ avg diff 0.02 | ✅ | ✅ | |
| 1.12.2-legacyfabric | LegacyFabric, legacy-looming 1.16.1 (Loom 1.16.3), `net.legacyfabric:yarn:1.12.2+build.mcp` | 8 | ✅ | `net/minecraft/class_1600` (LegacyFabric intermediary, same as released TASmod) | ✅ | ✅ avg diff 0.03 | ✅ avg diff 0.02 | ✅ | ✅ | |

Evidence: `docs/m2/1.21.11-record-vs-replay.jpg`, `docs/m2/1.12.2-record-vs-replay.jpg`.

Bugs found and fixed through this verification: the replayed player was frustum-culled (position set
without its bounding box); the wrong default skin on 1.12.2 (the replay used the viewer's random
offline profile; the recorded profile is now in `meta.json`); a missing attack-cooldown indicator;
missing own break cracks and predicted block changes; the viewer's tutorial hints and pause-on-focus-loss
leaking into replays; and a race in the test script itself (it started before the `/tp` had arrived),
which had made vanilla's own baseline non-repeatable on Forge.

### Remaining differences and open risks
1. **Particles from client randomness** (block-hit and break particles, some ambient ones) don't
   reproduce, because the replay client's random state differs. Proposed fix (later milestone): record
   particle spawns, or snapshot and restore the client RNG state per tick.
2. **Loading screen:** the first frames differ. The recording showed the server's chunk-progress view,
   which a server-less replay can't have. Distant chunks may also mesh at a slightly different pace,
   which shows as a thin horizon line.
3. **Recording starts at world join.** A recording can't start mid-session, because playback needs the
   connection from login onwards. Synthesizing the initial state is possible later; TAS workflows rejoin
   or reload anyway.
4. **Rewind detection is basic:** each reconnect is a new segment treated as a continuation. Real
   savestate and rewind detection with TASmod, LoTAS and `/tick` is M7.
5. **No RNG tripwire on 1.12.2:** it uses `java.util.Random`, which a mixin can't instrument. Requirement
   1 rests there on the on/off determinism test and on code review (capture code only reads fields and
   encodes packets).
6. **1.12.2 is not covered on two points:** mouse position is integer pixels (LWJGL2 has no sub-pixel
   cursor), and toast timing isn't driven from the recorded clock yet. Skin and cape textures download
   asynchronously, so whether a cape shows can differ.
7. **Sound** (M4), **GUI screens** (M3) and the **other Fabric nodes** (M6) aren't wired yet. On those
   nodes the jar still loads and logs that it has no implementation.
8. **The two "MCP" mapping sets differ:** LegacyFabric's `build.mcp` mappings differ from Forge's
   `stable_39` in a few member names (found: `Minecraft.networkManager`/`myNetworkManager`,
   `gameDir`/`mcDataDir`). The shared 1.12.2 code avoids both. Any new 1.12.2 hook has to be checked
   against both mapping sets.

## Milestone 1 report: `core`

### What works
Everything below is pure Java 8 with no dependencies outside the JDK and no Minecraft imports
(`core/src/main/java/dev/dbenton/tasplayback/core`). It is shaded into all 7 jars.

| Package | What it does |
|---|---|
| `io`, `json` | Bounds-checked binary I/O with varints. A small strict JSON reader and writer. |
| `time` | `GameTime` and `TimeKey (segment, tick, partial, frame)` with recording order and game order. |
| `format` | The `.tasp` container: stream ids, chunk layout with CRCs, `StreamWriter`, a recovering `StreamReader`, `AsyncRecorder` (writer thread, bounded queue, game threads never block), `RecordingMeta` (including resource-pack mismatch warnings), markers, and `TaspArchive` (open a `.tasp` or a `.part` directory, pack, recover). |
| `frame` | `FrameRecord`, the full per-frame camera, hand, mouse and input state from PLAN §4.3, plus a lossless delta codec (floats stored as XOR of their raw bits, so values round-trip bit-exactly). Under 100 bytes per frame after compression on the synthetic test data (enforced by a test; real recordings will be measured in M2). |
| `event`, `sound` | The generic event stream codec. `SoundEvent` PLAY/UPDATE/STOP/STOP_ALL carrying the resolved variant, attenuation, seed and delay. |
| `branch` | `SegmentGraph` (`segments.json`) and `CanonicalResolver`: drops rewound branches, walks past ancestors that began after the link point, and supports user overrides (choose the final segment, re-link, mark a false positive). |
| `timeline` | `PlaybackClock`: game time maps to output seconds at any TPS and speed. Frozen spans are skipped by default; hold-for-wall-time and hold-fixed are options. Sounds between frames land at their exact tick. `Interp`: shortest-arc angles, step semantics for discrete state. |
| `audio` | `OfflineMixer`: 48 kHz stereo, rendered block-sequentially so long exports stream to disk. Sample-exact starts, OpenAL-style linear distance model, constant-power panning from the listener's right vector, pitch resampling, loops, stops and per-tick updates. Plus a streaming `WavWriter` (16-bit or 32-bit float). |
| `export` | `FfmpegCommand`: an argument-vector builder (no shell) for raw-RGBA stdin, the WAV input, codec/CRF/preset, vflip, rational FPS and image sequences. |

The file format is written up in `docs/tasp-format.md`.

### How I verified it
`./gradlew :core:test :core:testJava8`: **54 tests, all passing on both Java 21 and Java 8** (Azul 8u, the
runtime of the 1.12.2–1.16.5 nodes). `buildAll` now depends on both test runs. Highlights:
- **Audio sync (the PLAN's required test):** for 24, 30, 60 and 144 fps, a click on frame N of a 2-TPS
  recording goes through `PlaybackClock` to `OfflineMixer` and its first non-zero output sample is exactly
  at `round(N / fps × 48000)` (within 1 sample, from float rounding of the partial tick). Starts are
  sample-exact for any block alignment and for 48k, 44.1k and 22.05k sources, and rendering in pieces is
  bit-identical to rendering in one go.
- **Crash recovery:** 300 random truncation points and 200 random byte flips. The reader always keeps
  exactly the chunks before the damage and decodes them bit-exactly. A simulated crash (status still
  "recording", frames file cut mid-chunk) recovers, and packing it produces a clean archive.
- **Round-trips:** 5000 frames across 16 chunks are bit-exact, as are events, sound payloads, `meta.json`,
  `segments.json` and `markers.json`.
- **Branch resolution:** single segment; simple rewind; rewind to before the current segment's start;
  nested rewind; rewind to a state saved in an already discarded branch; promote a branch; re-link;
  false-positive boundary; partial-tick link points.
- **Never blocking the game:** flooding a recorder with an 8-slot queue (20,000 frames plus 20,000 4 KiB
  GUI-capture records). Every record is either written or counted as dropped, the GUI-capture stream is
  dropped first, and no single offer took longer than 50 ms. (That ceiling only catches gross blocking;
  the actual non-blocking guarantee comes from `ArrayBlockingQueue.offer`.)
- **Fuzzing:** 20,000 random inputs each into the frame, event, sound and whole-stream decoders. Only
  `FormatException` is allowed. This found and fixed one bug: a corrupt event type surfaced as
  `IllegalArgumentException`.

### Open risks and deferred items
- **The mixer's model parameters are placeholders until M4:** linear distance with reference 0, rolloff 1,
  max = attenuation distance, and constant-power panning. I'll confirm them against each version's sound
  engine and OpenAL setup in the decompiled sources. Timing is exact; the mix is approximate (as stated
  in the plan).
- **Not built yet:** the pure-Java Vorbis decoder (needed to feed the mixer real OGGs) comes in M4. I'll
  check its license before vendoring it. The settings model will be built alongside the UI that uses it
  (M5/M8).
- `TaspArchive.open` reads whole streams into memory. That's fine for hours of frames (tens of MB), but
  `world.bin` for long runs may need streaming chunk access during M2's world reconstruction.

## Milestone 0 report

### What works
- **One command, one Gradle build:** `./gradlew buildAll` tests `core`, builds all 7 nodes and copies the
  jars into `dist/`. Loom 1.19.4, RetroFuturaGradle 2.0.6 and legacy-looming 1.16.1 (which brings Loom 1.16.3)
  all run in the same build on Gradle 9.9.1. None of the fallbacks from the plan were needed.
- Stonecutter 0.10 layout: a root branch (`src/`) for the modern Fabric nodes and a `legacy` branch
  (`legacy/src/`) for both 1.12.2 nodes. The 1.12.2 code is shared verbatim between Forge and LegacyFabric,
  because both use MCP names. Loader glue lives in `legacy/src/forge` and `legacy/src/legacyfabric`.
- `core` and `platform-api` (Java 8 bytecode, no Minecraft imports) are shaded into every jar.
- Each jar carries a read-only smoke mixin on `Minecraft.<init>`, and every one of them applied at runtime.

### How I verified it
- `./gradlew buildAll` → `BUILD SUCCESSFUL`, 7 jars.
- I ran `javap` on each jar's mixin class to confirm its target namespace (the table above).
- `scripts/smoke-boot.sh <node> <outdir>` booted each client headless and checked for both log lines and
  no crash report, then took a screenshot.

### Problems found and how they were handled
1. **Stonecutter 0.10 requires a Java 25 Gradle daemon.** Pinned through `gradle/gradle-daemon-jvm.properties`
   (auto-provisioned via foojay). The launcher JVM can be anything ≥17.
2. **loom-back-compat puts Loom on the classpath of every project that has `loomx.loom_version`.** If that
   property were in the root `gradle.properties`, Loom 1.19 would leak onto the root and `legacy` classloaders
   and clash with RFG and legacy-looming. So it's set per modern node in `versions/<node>/gradle.properties`.
3. **TASmod's intermediary.** Released TASmod (Beta2.0/2.1) is built on the LegacyFabric intermediary
   (`class_1600` = `Minecraft`). TASmod's `develop` branch has moved to OrnitheMC `ploceus` with **gen2
   intermediary**, which differs from LegacyFabric for 3320 of 3344 classes. Our LegacyFabric jar matches the
   **released** TASmod. If a future TASmod release moves to Ornithe, adding a `1.12.2-ornithe` node is a
   buildscript-only change, because the source uses MCP names either way.
4. **26.3 headless:** the new `renderpearl` OpenGL backend asks SDL3 for an sRGB-capable framebuffer
   (`SDL_GL_FRAMEBUFFER_SRGB_CAPABLE=1`, GL 3.3 core forward-compatible). That's from reading the decompiled
   `GlBackend`. Xvfb's GLX visuals have no sRGB visual, and Vulkan has no surface support here.
   `SDL_VIDEO_FORCE_EGL=1` makes SDL use Mesa EGL, which works. This only affects headless/CI; real desktops
   have sRGB visuals.
5. **1.12.2 headless:** LWJGL2 shells out to the `xrandr` binary to list display modes, so CI and this
   container need `x11-xserver-utils` installed.
6. **This sandbox only:** `repo.maven.apache.org` returns HTTP 429 through the egress proxy. Local builds here
   use an init script passed with `--init-script` that rewrites Central to Google's official Central mirror.
   Nothing about this is committed, and CI uses Central directly.
7. **Not part of M0's scope, but flagged for M4 (sound):** there's no audio device in this container, so
   OpenAL fails to open (`Failed to open OpenAL device`) and the game runs without sound. Live-playback sound
   tests will need a virtual audio device (PulseAudio null sink or ALSA loopback). The offline mixer doesn't
   need one.

### Open risks carried forward
- Range claims in `fabric.mod.json` (for example 1.16.5 → `>=1.16.2 <=1.16.5`) are still hypotheses until
  M6 checks them against decompiled sources.
- 1.12.2-forge uses MixinBooter 12.5 (CleanMix 0.9 / Mixin 0.8.7). LoTAS for 1.12.2 is Forge, and whether it
  also uses MixinBooter is checked in M7.
- `/tasp` command stub from the plan: not added. A command API isn't available uniformly on every node
  without Fabric API, and it isn't needed until the M2 UI.

## Log
- 2026-11-27: Re-checked toolchain versions (Stonecutter 0.10, Loom 1.19.4, loom-back-compat 0.4.3,
  RFG 2.0.6, MixinBooter 12.5, Gradle 9.9.2). Wrote PLAN.md. Plan approved with decisions in PLAN.md §12.
- 2026-11-27: Milestone 0. One build, 7 nodes, all boot headless. Details above.
- 2026-11-27: Milestone 1. `core` complete, 54 tests green on Java 21 and Java 8. Details above.
- 2026-11-27: Milestone 2. Record + replay on 1.21.11, 1.12.2-forge and 1.12.2-legacyfabric; verified frame by frame and with on/off determinism runs. Details above.
- 2026-11-27: Milestone 3. GUI screens record and replay on 1.21.11 (M3a) and both 1.12.2 nodes (M3b); verified frame by frame, determinism unchanged. Details above.
- 2026-11-27: Milestone 4. Sound recorded and played back on 1.21.11 and both 1.12.2 nodes, offline WAV mix; verified record/replay, determinism and live-vs-mix audio. Details above.
- 2026-11-29: Milestone 5. Video export (MP4 with the offline sound mix) on 1.21.11 and both 1.12.2 nodes; frame counts exact, A/V sync within one frame by click-track test, including a tick-rate-5 recording. Details above.
- 2026-11-29: Milestone 6. Recording, replay, sound and export ported to 26.3, 1.20.1, 1.16.5 and 1.14.4 (one era each); all seven nodes verified headless. Details above.
