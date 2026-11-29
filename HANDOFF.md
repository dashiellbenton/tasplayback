# TASPlayback: handoff and developer guide

TASPlayback is a client-side Minecraft mod. It records exactly what the player saw: camera, first-person
view, HUD, GUI screens, mouse and (from M4) sound. The recording is keyed to game time (ticks + partial
ticks). The mod plays the recording back in-game and (from M5) renders it to video. It is a
recording/playback mod only, not a TAS tool. It is designed to work next to TAS tools such as TASmod.

Read with:

- [`PLAN.md`](PLAN.md): the approved design and decisions (§12).
- [`PROGRESS.md`](PROGRESS.md): per-milestone reports, compatibility matrix, measured results.
- [`docs/tasp-format.md`](docs/tasp-format.md): the `.tasp` file format.

License: LGPL-3.0 (`COPYING`, `COPYING.LESSER`). No code is taken from ReplayMod, which is GPL-3.0;
keep it that way.

---

## 0. For the agent picking this up

- **Branch:** M0–M3 are merged into `main`; M4–M6 are on `m4-sound`.
- **Way of working:**
  - Work milestone by milestone.
  - At the end of each milestone, update `PROGRESS.md` with a report (what works, how it was verified
    with numbers, remaining risks) and add a log line.
  - Commit, then report to the owner and wait for an OK before starting the next milestone.
  - Verify with the scripts in §3 rather than by reasoning alone.
- **Owner decisions** (also in PLAN.md §12):
  - It is a recording/playback mod only, not a TAS mod.
  - License LGPL-3.0; package `dev.dbenton.tasplayback`.
  - Frozen spans (tickrate 0 / paused) are skipped on playback.
  - TASmod support matters most, and TASmod mainly targets LegacyFabric 1.12.2, so that node is a
    first-class target alongside Forge 1.12.2.
  - The owner said GUI screens were the top priority. That was M3, now done.
- **Where M6 left off:** M4 (sound), M5 (video export) and M6 (all seven nodes) are complete, on branch
  `m4-sound`. The next milestone is M7 (TASmod savestates and tickrate). The open manual checks are in §3.4,
  plus an A/B listening check of the sound and a look at an exported video.
- **The previous environment needed a Maven mirror** (Maven Central rate-limited it). A normal machine
  needs nothing like that. Plain `./gradlew` works.

---

## 1. Status

| Milestone | Status |
|---|---|
| M0 Build skeleton: 7 nodes, one build | ✅ |
| M1 `core` library: format, codecs, timeline, branches, audio mixer, ffmpeg builder | ✅ |
| M2 Record + replay (world, camera, HUD, hand, cursor) on 1.21.11, 1.12.2-forge, 1.12.2-legacyfabric | ✅ |
| M3 GUI screens (Tier 1) on the same three nodes | ✅ |
| M4 Sound (record, live playback, offline WAV mix) | ✅ |
| M5 Video exporter (MP4 + sound mix) | ✅ |
| M6 Port to the other Fabric nodes (1.14.4, 1.16.5, 1.20.1, 26.3) | ✅ |
| M7 Savestate / tickrate integrations (TASmod etc.) | next |
| M8 Tier-2 screens, polish, CI, docs | |

Measured results (from `PROGRESS.md`): replay vs. recording, mean absolute pixel difference (0–255):

| Node | Mean diff | Worst frame |
|---|---|---|
| 1.12.2-forge | 0.02 | 0.64 |
| 1.12.2-legacyfabric | 0.02 | 0.60 |
| 1.21.11 | 0.29 | 9.4 |

The worst frames are all world-join or loading-screen frames. On all three nodes, the final player state
is bit-identical with recording off, off again, and on, which proves recording does not change the game.

---

## 2. Setting up a machine

### Requirements

- **Git** and a normal internet connection.
- **Any JDK 17+ to start Gradle.** The Gradle daemon itself must run on **Java 25** (required by
  Stonecutter 0.10). `gradle/gradle-daemon-jvm.properties` makes Gradle download it automatically
  through foojay. The per-node toolchains (Java 8, 17, 21, 25) are also downloaded automatically.
- **Python 3**, only for the test scripts' reports. Pillow is optional; it is used only for contact sheets.
- **Disk:** a few GB for the Gradle caches of all seven Minecraft versions.

Nothing else is needed. The first build downloads Minecraft, the mappings and the loaders for every
node, so expect it to take a while once; after that, builds take seconds.

### Build everything

```bash
./gradlew buildAll
```

This builds the jars of all 7 nodes into `dist/` and runs the `core` tests on Java 21 and Java 8
(`:core:test`, `:core:testJava8`). On Windows, use `gradlew.bat` (or `.\gradlew` in PowerShell).

### Run a dev client

```bash
./gradlew :1.21.11:runClient
```

```bash
./gradlew :legacy:1.12.2-forge:runClient
```

```bash
./gradlew :legacy:1.12.2-legacyfabric:runClient
```

The other nodes are `:1.14.4`, `:1.16.5`, `:1.20.1` and `:26.3`; all have recording, replay and export
(M6).

Run directories (game data, worlds and recordings):

| Node | Run dir |
|---|---|
| Fabric nodes | `run/<version>/` |
| 1.12.2-legacyfabric | `run/1.12.2-legacyfabric/` |
| 1.12.2-forge | `legacy/versions/1.12.2-forge/run/` |

Recordings go to `<run dir>/tasplayback/recordings/*.tasp`.

### Using it in-game (every node)

- **F8** (in-world, no screen open): arm recording. Recording starts on the next world join; rejoin to
  start now. Press F8 again to stop.
- **Title screen → "TAS Replays"**: list recordings and play one.
- **During replay**:

  | Key | Action |
  |---|---|
  | Space | Pause |
  | ← / → | Step one frame |
  | ↑ / ↓ | Speed ×2 / ÷2 (1/16 to 16) |
  | Esc | Stop |

  Live input never reaches the replayed game or screens.

- **Title screen → "TAS Replays" → Export**: render the recording to `<recording>.mp4` (60 fps, with sound).
  Needs `ffmpeg` on the PATH. Esc cancels.

---

## 3. Testing

All tests are scripted. A dev client plays a fixed input script, writes its final state to JSON, and
quits. Each script takes about 640 ticks (around 30 s of game time). The scripts are bash.

- **Linux:** run them as-is.
- **Windows:** use WSL2, or run the Gradle commands in §3.3 by hand.

By default the scripts run headless: on Xvfb with software rendering if it is installed, otherwise in a
virtual KWin session (`kwin_wayland --virtual`, off-screen but on the real GPU). Set **`TASP_NO_XVFB=1`**
to use your real display instead (windows open and close by themselves). Game audio goes to
`<log>.wav` through OpenAL Soft's wave backend; `TASP_AUDIO=device` uses the real device.

### 3.1 Record → replay → compare

```bash
TASP_NO_XVFB=1 scripts/record-replay-verify.sh :1.21.11 run/1.21.11 build/test-logs/rr-1.21.11
```

```bash
TASP_NO_XVFB=1 scripts/record-replay-verify.sh :legacy:1.12.2-forge legacy/versions/1.12.2-forge/run build/test-logs/rr-forge
```

```bash
TASP_NO_XVFB=1 scripts/record-replay-verify.sh :legacy:1.12.2-legacyfabric run/1.12.2-legacyfabric build/test-logs/rr-lf
```

This records one scripted session, replays it frame-stepped, and compares the screenshots of every 10th
frame. It prints the mean pixel difference per compared frame.

Options:

- `DEBUG_IMAGES=1`: keep the images in `<run dir>/tasplayback/verify/` (`rec-N.png` and `rep-N.png`).
- `DEVTEST_TIMEOUT=<seconds>`: change the per-run limit (default 900).

**Expect:** an average under about 0.5, with only the first few world-join frames above 1. Look at any
other frame above 1.

### 3.2 Determinism: recording must not change the game

```bash
TASP_NO_XVFB=1 scripts/determinism.sh :1.21.11 run/1.21.11 build/test-logs/det-1.21.11
```

This runs the same script three times: recording off, off again, then on. It exits non-zero unless all
three end in the identical player state (position, rotation, inventory, health…). On 1.21.11 it also
counts **RNG tripwire** violations, i.e. recorder code that drew from a game RNG; that count must be 0. On
1.12.2 the count is not measurable and is reported as such.

**Run this after any change to recording code.** It is the project's hard requirement #1.

### 3.2b Video export and A/V sync

```bash
scripts/export-verify.sh :1.21.11 run/1.21.11 build/test-logs/ex-1.21.11
```

Records the scripted session, exports it at 60 fps with a click track (every sound start becomes a click,
and the frame it starts in is painted white), then checks frame count, streams and that each white frame has
its click within that frame's interval. `TASP_TICKRATE=5` records at tick rate 5 (1.21.11 only); the video
must still be about 32 s long.

### 3.3 Running a scripted session by hand (any OS)

The scripts only pass system properties through `-PtaspJvm`:

```bash
./gradlew :1.21.11:runClient -PtaspJvm="-Dtasplayback.devtest=rec -Dtasplayback.autoRecord=true -Dtasplayback.verifyEvery=10"
```

```bash
./gradlew :1.21.11:runClient -PtaspJvm="-Dtasplayback.autoplay=latest -Dtasplayback.stepFrames=true -Dtasplayback.exitAfterReplay=true -Dtasplayback.noCursor=true"
```

| Property | Effect |
|---|---|
| `tasplayback.devtest=<label>` | Create a fresh flat world, run the input script, write `<run dir>/tasplayback/devtest-<label>.json`, quit |
| `tasplayback.autoRecord=true` | Record from the first world join |
| `tasplayback.tripwire=true` | Count game-RNG use inside recorder code (1.21.11) |
| `tasplayback.verifyEvery=N` | While recording, save a screenshot every N frames for comparison |
| `tasplayback.debugImages=1` | Keep those comparison images |
| `tasplayback.cleanOutput=true` | Delete old recordings/images first |
| `tasplayback.autoplay=latest` | On the title screen, replay the newest recording |
| `tasplayback.stepFrames=true` | Replay frame by frame at recorded times (deterministic comparison) |
| `tasplayback.exitAfterReplay=true` | Quit when the replay ends |
| `tasplayback.noCursor=true` | Hide the OS cursor in screenshots |
| `tasplayback.exportVideo=latest` / `<path>` | On the title screen, export a recording to MP4 (`tasplayback.exportFps`, default 60; `tasplayback.ffmpeg` for the binary; `tasplayback.exportSyncTest=true` for the click-track A/V test) |
| `tasplayback.devtestTickRate=N` | 1.21.11 devtest: run the script at tick rate N |
| `tasplayback.exportWav=true` | After a replay, write the recording's offline sound mix to `<recording>.wav` (`=wall`: also `<recording>.wall.wav` on the recorded wall clock) |

Inspect any recording without Minecraft:

```bash
./gradlew :core:inspect --args="run/1.21.11/tasplayback/recordings/<name>.tasp"
```

### 3.4 Checks that still need a human

These can only be done on a real machine. They are good first things to do on the faster PC:

1. **1.12.2 GUI input hooks with a real mouse and keyboard.** LWJGL 2 cannot inject input events, so
   the 1.12.2 test calls the screen code directly. Record a session where you really click around in
   the inventory, creative inventory, chat and recipe book, then replay it and compare.
2. **TASmod side by side (LegacyFabric).** Put the TASmod Beta2.x jar in
   `run/1.12.2-legacyfabric/mods/`, then record and replay. Both mods must load (the mixins are designed
   to coexist; see §5). Also check that a TASmod savestate load starts a new recording segment.
3. **Window size.** Record at one window size, then replay at the same size. A different size is not
   supported yet on 1.12.2.

---

## 4. Code layout

```
core/                     Pure Java 8 library, no Minecraft. Format, codecs, timeline, branch resolver,
                          audio mixer, ffmpeg command builder, replay helpers (GuiEvents, HudEvents,
                          WorldEvents, SegmentFeed, TickTrack, KeyedTrack). Unit-tested.
platform-api/             Small interfaces shared by loaders.
src/main/java/.../fabric/            Fabric entry point, shared across Fabric nodes.
src/main/java/.../fabric/mc<version>/ One "era" package per node (mc1144, mc1165, mc1201, mc12111, mc263),
                                     each with its own mixin config.
legacy/src/main/java/.../legacy/     1.12.2 implementation shared by Forge and LegacyFabric.
legacy/build.forge.gradle.kts        RetroFuturaGradle + MixinBooter build for Forge 1.12.2.
legacy/build.legacyfabric.gradle.kts legacy-looming build for LegacyFabric 1.12.2.
versions/<node>/          Per-node Gradle properties (Fabric nodes).
legacy/versions/<node>/   Per-node properties (1.12.2 nodes).
scripts/                  smoke-boot, devtest, record-replay-verify, determinism.
docs/                     Format spec and evidence images per milestone.
```

### Build notes

- **Stonecutter 0.10, Gradle 9.9, Fabric Loom 1.19.4** (through loom-back-compat 0.4.3). The legacy
  branch holds both 1.12.2 nodes with separate buildscripts.
- **`loomx.loom_version` is set per node, never in the root** `gradle.properties`. In the root it
  leaks Loom onto the legacy branch's classpath and breaks it.
- **Era packages.** Version-specific Fabric code lives in `fabric/mcXXXXX/` packages with their own
  mixin config. Nodes that don't use an era exclude it in `build.gradle.kts` (`allEras`/`era`), and
  `fabric.mod.json`'s `${mixins}` lists only the configs for the node being built.
- **Two world-stream designs.** 1.20.5+ (1.21.11, 26.3) tee the encoded bytes of the in-memory channel; older
  nodes (1.12.2, 1.14.4, 1.16.5, 1.20.1) encode each packet when the main thread handles it.
- **Mapping differences on 1.12.2.** LegacyFabric uses MCP names on its own intermediary; Forge uses
  `stable_39`. They are almost identical, but not quite:
  - `Minecraft.networkManager` vs `myNetworkManager`
  - `gameDir` vs `mcDataDir`

  Avoid accessors on those, or go through `LoaderGlue`.

### Design in one paragraph per area

- **Time.** Every record has a `TimeKey(segment, tick, partial, frame)`. Wall-clock time is metadata
  only.
- **Segments.** Each world join or savestate load starts a new segment. The canonical timeline drops
  rewound branches (`CanonicalResolver`). Frozen spans are skipped on playback.
- **Recording.** Recording never blocks a game thread or uses a game RNG. `AsyncRecorder` writes chunked,
  CRC-checked, deflated streams on its own thread, with a bounded non-blocking queue. Crashed recordings
  are recoverable up to the last good chunk.
- **World replay, 1.21.11.** Singleplayer raw network frames are teed from the in-memory pipeline, and
  `DELIVER` markers record when the main thread handled each packet. Replay feeds them through an
  `EmbeddedChannel`, drives `Minecraft.tick()` itself, and sets the partial tick per frame.
- **World replay, 1.12.2.** Packets are re-encoded when the main thread handles them. Replay goes through
  `NetHandlerPlayClient` on an `EmbeddedChannel`; Forge also needs a `NetworkDispatcher`.
- **Local player.** The player's state is restored every tick (position, rotation, hand, attack strength,
  inventory, predicted blocks, break progress). Camera, FOV and hand FOV are set every frame from the
  frame record.
- **GUI.** Raw input is replayed into the real screens (1.21.11), or the resolved screen-method calls are
  (1.12.2). Client-opened screens are reopened. Slot contents, the creative scroll position and the F3
  text are restored as state.

---

## 5. Rules to keep

1. **Recording must never change the game.** Capture code only reads game state: no RNG calls, no
   blocking I/O, no allocation-heavy work on the netty thread. Run `scripts/determinism.sh` after
   changes.
2. **Check decompiled sources before writing a mixin.** Don't guess names or signatures. Use the dev
   environment's sources jar or the IDE's decompiler for that exact node.
3. **TASmod compatibility.** TASmod `@Redirect`s the LWJGL `Mouse`/`Keyboard` calls in `GuiScreen`
   (`next`, all `getEvent*`, `isKeyDown`). Never `@Redirect` those calls: two redirects on one call site
   crash the game. Use `@Inject` or `@WrapOperation` on other call sites. TASmod's release builds use the
   LegacyFabric intermediary, the same as our LegacyFabric node. Its develop branch is moving to Ornithe,
   so keep an eye on that.
4. **License hygiene.** Copy nothing from ReplayMod (GPL-3.0). Writing your own code for the same ideas
   is fine.
5. **One recording plays on the node that recorded it.** Packets and item stacks are stored in that
   version's own encoding.

---

## 6. Known gaps and risks

These are carried over from the milestone reports in `PROGRESS.md`.

- **Client-side randomness.** Particles that the client spawns with its own random numbers can differ
  slightly on replay.
- **Loading-screen frames** don't match. Recordings must start at world join; starting mid-world is not
  supported yet.
- **Rewind detection** is basic until M7. A world reload is treated as a continuation unless a TAS tool
  says otherwise.
- **1.12.2:**
  - The RNG tripwire is not measurable (1.12.2 uses `java.util.Random`).
  - Mouse positions are whole pixels only.
  - Toasts don't use the recorded clock.
  - Shift-double-click "collect all" uses the real clock, so it may fail in a fast replay.
- **Screens opened by a keybind with no screen open** are not reopened unless they are the inventory,
  chat or pause menu (for example, the advancements key). This is Tier 2 (M8).
- **Sound:** the 1.12.2 offline mix matches the live output less well than 1.21.11 (see PROGRESS.md, M4).
- **Video export** uses the current window size; GUI is exact only at the recorded size (PROGRESS.md, M5).

---

## 7. Next steps

1. **M7** TASmod savestates and tickrate (segments and frozen spans), plus other integrations.
2. **M8** Tier-2 screens, settings UI, CI (GitHub Actions running `buildAll` and the headless scripts),
   and user docs.
