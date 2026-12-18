<div align="center">

<img src="store/graphics/feature-graphic-1024x500.png" alt="Orcinus — 3D printing slicer for Android" width="100%">

### The complete OrcaSlicer engine, running natively on Android.

Prepare, slice, and send 3D prints from your phone or tablet.<br>
No computer, no cloud, and the same G-code as desktop OrcaSlicer.

[![License: AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)
[![OrcaSlicer 2.5.3](https://img.shields.io/badge/OrcaSlicer-2.5.3-009688)](https://github.com/OrcaSlicer/OrcaSlicer/releases/tag/v2.5.3)
![Version 0.1.5](https://img.shields.io/badge/version-0.1.5-informational)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![arm64-v8a](https://img.shields.io/badge/ABI-arm64--v8a-555)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)

**English** · [Русский](README.ru.md)

[Screenshots](#screenshots) · [Features](#features) · [How it works](#how-it-works) · [Verification](#verified-against-desktop-orcaslicer) · [Building](#building-from-source) · [Contributing](#contributing)

</div>

---

## Overview

Orcinus is a full 3D-printing slicer for Android. Instead of reimplementing a
slicer or sending your models to a server, it compiles **OrcaSlicer's own C++
engine** (`libslic3r`, its 17 dependencies, and the system profiles of all 71
printer vendors) for Android, and drives it from a touch-first interface.

Every slicing decision comes from the OrcaSlicer code. A model sliced on the
phone produces the G-code that desktop OrcaSlicer 2.5.3 produces with the same
profiles, and an automated comparison checks this on every engine change.

> [!NOTE]
> **Status: pre-release (0.1.5).** OrcaSlicer 2.5.3's FFF workflow is ported
> and verified on a device. To build it yourself, see
> [below](#building-from-source).

## Screenshots

<p align="center">
  <img src="store/screenshots/tablet-10-inch/1-prepare.png" alt="Prepare on a tablet: the sidebar with the printer, filament, and process beside the 3D view" width="49%">
  <img src="store/screenshots/tablet-10-inch/3-layers.png" alt="Preview on a tablet: the sliced layers with the line type legend and the G-code window" width="49%">
</p>
<p align="center">
  <img src="store/screenshots/phone/1-prepare.png" alt="Prepare on a phone" width="24%">
  <img src="store/screenshots/phone/3-layers.png" alt="The sliced layers on a phone" width="24%">
  <img src="store/screenshots/phone/4-legend.png" alt="The legend with the time and filament of each line type" width="24%">
  <img src="store/screenshots/phone/5-sidebar.png" alt="The sidebar with the printer, filament, and process" width="24%">
</p>

## Features

### Prepare
- **Multi-plate workspace** with OrcaSlicer's 3D view: realistic shading with
  shadows and ambient occlusion, a view cube, object labels, overhang
  highlighting, and sequential-print clearances.
- **Open almost anything:** STL, OBJ, 3MF projects, STEP, AMF, glTF and GLB,
  FBX, DRC, SVG, and ZIP archives, from the file picker, from *Open with* and
  *Share*, or by drag and drop. OrcaSlicer's handy models and test models are
  built in.
- **Colour from textures:** the texture of an OBJ (with its MTL file and
  images, or in a ZIP), glTF, GLB, or FBX model becomes painted filaments,
  with a preview of the original and of the result.
- **Mixed filaments:** new colours and gradients printed from the filaments
  you have, with a gradient curve editor, colour decomposition, and automatic
  CMYW and RYBW mixing.
- **Object tools:** move, rotate, scale, lay on face, auto-orient, arrange and
  fill the bed, cut with connectors, mesh booleans, text and SVG embossing,
  measure, brim ears, assembly view, simplify, repair, precise seam modifiers,
  the centre of mass, and the X-ray and section views.
- **Painting:** supports, seams, fuzzy skin, and multi-material colours.
- **Texture displacement:** relief textures painted onto the surface in
  layers, each with its own mapping, from planar to an unwrap you edit island
  by island in the UV editor; fast, checker, and distortion previews; and
  baking into the mesh.
- **Per-object control:** an object list with parts, modifiers, height ranges,
  and copies; per-object and per-plate settings; variable layer height; and
  OrcaSlicer's Parameter Table for every object's key settings at once.

### Slice and preview
- **Background slicing** in a separate process, with progress and Cancel in a
  notification. A crash inside the engine never takes the app down.
- **G-code preview** on OrcaSlicer's own `libvgcode`: layer and move sliders,
  16 legend views (line type, speed, flow, layer time, temperature, pressure
  advance, and more), the G-code window, and the tool position.
- **Warnings that help:** OrcaSlicer's slicing warnings and errors, each with
  *Jump to* the object or setting at fault.
- **Output:** save G-code or a sliced `.gcode.3mf`, export toolpaths as OBJ,
  share through Android, or open any existing `.gcode` and `.gcode.3mf`.

### Printers, filaments, and settings
- **OrcaSlicer's setup wizard** with the profiles of all 71 vendors, plus
  online profile updates (can be turned off).
- **More kinds of printers:** IDEX and IQEX printers with their copy and
  mirror modes, belt printers with their tilted view and infinite length,
  toolchangers with collision volumes, and dual-nozzle printers such as the
  Bambu Lab H2D, with a card for each nozzle.
- **The complete settings tabs** for printer, filament, and process: every
  page and option, with OrcaSlicer's validation, search, preset comparison,
  and the questions it asks before discarding or transferring changes.
- **Multi-material:** filament slots, flushing volumes, wipe tower, and
  ramming; OrcaSlicer's colour picker with gradients, palettes, Bambu Lab's
  official colours, and an eyedropper.
- **Calibration:** temperature, flow ratio, pressure advance, retraction,
  max flow rate, VFA, input shaping, and cornering, also on belt printers.

### Print
- **Send to 16 kinds of printer hosts:** OctoPrint/Klipper, Moonraker,
  PrusaLink, PrusaConnect, Duet, FlashAir, AstroBox, Repetier, MKS, ESP3D,
  CrealityPrint (with CFS material mapping), Flashforge, Elegoo Link, Obico,
  SimplyPrint, and 3DPrinterOS.
- **Printer discovery** on the local network, and an upload queue that keeps
  running after you leave the screen.

### Everywhere
- **Fully translated into OrcaSlicer's 22 languages**, with light and dark
  themes.
- **Speed Dial** finds any command or setting by its name.
- **Phones, tablets, and foldables:** touch-first controls on a phone;
  OrcaSlicer's desktop layout on a tablet, with its keyboard shortcuts and
  mouse controls; split screen, resizable windows, and a foldable's book and
  tabletop postures.
- **Projects:** autosave and recovery after a crash, recent projects, and
  OrcaSlicer's project info.
- **Privacy:** no accounts and no ads. Play builds send anonymous usage
  statistics and crash reports to Firebase, which Stealth mode turns off with
  every other online request; builds from source without a Firebase
  configuration send nothing. Otherwise Orcinus goes online only to check for
  profile updates, to reach the printers you add, and to run the network test
  when you start it. See the [privacy policy](docs/privacy-policy.md).

## How it works

```mermaid
flowchart LR
    subgraph app["App process · Kotlin + Jetpack Compose"]
        direction TB
        ui["Feature screens<br/>Home · Prepare · Preview · Device · Project"]
        render["3D canvas · OpenGL ES<br/>libvgcode toolpaths"]
        domain["Domain use cases"]
        port["SlicerEngine port"]
        ui --> domain
        ui --> render
        domain --> port
    end
    subgraph slicer[":slicer process · foreground service"]
        direction TB
        service["SlicerService"] --> jni["JNI bridge"]
        jni --> orca["OrcaSlicer libslic3r 2.5.3<br/>PresetBundle · Model · Print · GCode"]
    end
    port -- AIDL --> service
    upstream[("upstream/OrcaSlicer<br/>pinned submodule")] -. "built by engine/" .-> orca
```

- **Upstream stays untouched.** OrcaSlicer is a pinned Git submodule. The
  `engine/` build reads its source lists and dependency recipes, so updating
  OrcaSlicer means moving the submodule and rebuilding, not porting code. The
  only patch adapts `libvgcode` to OpenGL ES.
- **A faithful port.** The desktop app's behaviour (its dialogs, menus,
  validation, and edge cases) is ported function by function from
  OrcaSlicer's GUI code, and each port names the original it follows. Only the
  presentation changes, to touch-first mobile patterns.
- **Isolated engine.** `libslic3r` runs only in the `:slicer` process behind
  an AIDL service, so heavy slicing never blocks the interface and a native
  crash cannot close the app.
- **Clean architecture.** Screens are independent feature modules on top of
  domain use cases; the engine is reached only through a port. See
  [`docs/architecture.md`](docs/architecture.md).

<details>
<summary><b>Repository layout</b></summary>

| Path | Contents |
| --- | --- |
| [`app/`](app) | Application shell: dependency wiring, navigation, the `:slicer` service |
| [`feature/`](feature) | Screens: `home`, `prepare`, `preview`, `device`, `project`, `sidebar`, `settings`, `setup`, `preferences`, `objecttable`, `about` |
| [`core/`](core) | `model` (pure Kotlin state), `designsystem` (OrcaSlicer's theme, icons, and components in Compose), `ui` (shared dialogs and menus) |
| [`domain/`](domain) | Use cases: the application logic ported from OrcaSlicer's GUI |
| [`data/`](data) | Plate state repository and third-party license notices |
| [`render/`](render) | `scene`: the 3D canvas; `gcode`: OrcaSlicer's `libvgcode` over JNI |
| [`slicing/`](slicing) | `api`: the engine port; `service`: the AIDL service; `native`: the JNI bridge and the C++ adapter over `libslic3r` |
| [`network/`](network) | Print host clients and printer discovery |
| [`storage/`](storage) | Projects, documents, and scene files on Android storage |
| [`engine/`](engine) | CMake build of OrcaSlicer and its dependencies for Android arm64 |
| [`upstream/`](upstream) | OrcaSlicer, pinned in [`orca.lock.json`](upstream/orca.lock.json) |
| [`scripts/`](scripts) | Engine build, device tests, desktop comparison, license notices |
| [`docs/`](docs) | Architecture, slicing contract, work plan, privacy policy (mostly in Russian) |
| [`store/`](store) | Google Play listing: texts, icon, feature graphic, phone and tablet screenshots, release notes |

</details>

## Verified against desktop OrcaSlicer

Every capability is reported at one of three levels: **C**, it compiles;
**R**, it runs and passes checks on a real device; **G**, its result matches
desktop OrcaSlicer. The engine is held to G.

| Check | Latest result on a Pixel 8 Pro |
| --- | --- |
| OrcaSlicer's own `fff_print_tests` | 675 test cases (2 skipped by the suite itself), 646,333 assertions |
| OrcaSlicer's own `libslic3r_tests` | 1,391 test cases (5 skipped by the suite itself), 106,304 assertions |
| App ↔ engine integration (`orca_engine_adapter_tests`) | 184 test cases, 9,381 assertions |
| G-code vs. the official OrcaSlicer 2.5.3 build | 10 reference models: the same layers, filament within 0.03 %, print time within ±3 s |

The comparison downloads the official desktop release (pinned by hash),
slices the same models with the same profiles on the desktop and on the phone,
and compares the G-code move by move. See
[`docs/golden-comparison.md`](docs/golden-comparison.md).

## Building from source

### Requirements

- Windows 10 or 11: the build scripts use PowerShell, and the engine build
  fetches MSYS2 for GMP and MPFR on its own
- Android Studio, with `JAVA_HOME` pointing to its bundled JDK (`jbr`), and
  the Android SDK with NDK **28.2.13676358**
- CMake 3.25+ and Ninja on `PATH`, and Python 3
- An arm64 device with Android 10 or newer

### Build and install

Open the project once in Android Studio, which writes `local.properties` with
the SDK path, or create the file yourself with `sdk.dir=C:/path/to/Android/Sdk`.

```powershell
git clone --recurse-submodules https://github.com/ArtLoz/-Orcinus.git
cd ./-Orcinus

# OrcaSlicer's dependencies for Android: once, about an hour
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/engine.ps1 -Stage deps

# The app; Gradle builds the engine library together with libslic3r
./gradlew.bat :app:installDebug
```

<details>
<summary><b>Run the tests</b></summary>

```powershell
# Unit tests of the app's logic, UI, and network layers
./gradlew.bat :domain:test :core:ui:testDebugUnitTest :feature:sidebar:testDebugUnitTest :network:printhost:test

# OrcaSlicer's suites and the integration suite on a connected device
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/engine.ps1 -Stage all -Target libslic3r_tests,fff_print_tests,orca_engine_adapter_tests
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/engine-test.ps1 -Suite fff_print_tests
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/engine-test.ps1 -Suite orca_engine_adapter_tests

# G-code comparison with desktop OrcaSlicer
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/engine.ps1 -Stage engine -Target orca_engine_slice
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/golden.ps1
```

More in [`engine/README.md`](engine/README.md).
</details>

<details>
<summary><b>Update OrcaSlicer</b></summary>

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/update-orca.ps1 -Ref v2.5.4
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/engine.ps1 -Stage all -Target libslic3r_tests,fff_print_tests,orca_engine_adapter_tests
./gradlew.bat :domain:test :app:assembleDebug
python scripts/notices/update_notices.py
```

Then run the device suites and the desktop comparison. The rules are in
[`docs/upstream.md`](docs/upstream.md).
</details>

<details>
<summary><b>Build a release</b></summary>

Release builds are minified with R8 and signed with a key kept outside the
repository, in `keystore.properties` or the `ORCINUS_*` environment variables
(see [`app/build.gradle.kts`](app/build.gradle.kts)).

```powershell
./gradlew.bat :app:bundleRelease
```
</details>

## Not included

Some OrcaSlicer features depend on closed services or on a desktop and are
out of scope: Bambu Lab's cloud, device monitor, and AMS sync (they need
Bambu's closed network plug-in), Orca Cloud accounts, model downloads, and
plugins, the Design tab, desktop window and mouse settings, file associations,
and USD, ABC, and PLY import (macOS-only in OrcaSlicer). The nozzle count of
the Bambu Lab H2C is not ported yet.

## Contributing

Issues and pull requests are welcome, in English or Russian. Start with
[`CONTRIBUTING.md`](CONTRIBUTING.md), and say in a pull request what you
verified on a device and what only compiles.

## License

Orcinus is free software under the [GNU Affero General Public License v3.0](LICENSE),
the license of OrcaSlicer, whose engine, profiles, and icons it includes.

Bundled libraries keep their own licenses; the About page in the app lists
every component with its full license text. The interface font is
[Inter](https://rsms.me/inter/) (SIL Open Font License 1.1).

## Acknowledgements

Orcinus stands on the work of [OrcaSlicer](https://github.com/OrcaSlicer/OrcaSlicer)
by SoftFever and contributors, which builds on
[Bambu Studio](https://github.com/bambulab/BambuStudio) by Bambu Lab,
[PrusaSlicer](https://github.com/prusa3d/PrusaSlicer) by Prusa Research, and
Slic3r by Alessandro Ranellucci and the RepRap community.

<sub>Orcinus is an independent project. It is not affiliated with or endorsed by the developers of OrcaSlicer, Bambu Studio, or PrusaSlicer.</sub>
