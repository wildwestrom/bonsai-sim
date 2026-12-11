# Bonsai Sim

**A procedural bonsai tree simulation.**

![An example of a bonsai tree simulated with Bonsai Sim](tree.png)

[**Presentation Link**](slides/presentation.pdf)

## Problem Statement & Objectives

Real bonsai cultivation takes years of patience, watering, and careful pruning to see how a tree responds to shaping.
Bonsai Sim provides an interactive desktop sandbox that lets users experiment with procedural bonsai growth, pruning,
and care in minutes instead of years.

1. Simulate the growth of a small tree under different growth conditions, such as watering and pruning.
2. Simulate at least two different kinds of tree growth.
3. Give an intuitive user interface to tweak the simulation as one sees fit.
4. Allow the user to save and reload their work.

## Features

1. Choose from two kinds of tree growth.
2. Display information about the structure of the tree itself.
3. Control the amount of water given to the tree.
4. Change the speed of the simulation to see the tree grow faster.
5. Prune branches to control how the tree grows.
6. Save and reload the tree any time you want.

## Program structure

```
$ tree --gitignore
.
├── LICENSE
├── README.md
├── src
│   ├── io
│   │   └── BonsaiStorage.java
│   ├── model
│   │   ├── BonsaiTree.java
│   │   └── BranchNode.java
│   ├── sim
│   │   ├── AbstractBonsaiStrategy.java
│   │   ├── BonsaiStyle.java
│   │   ├── CascadeBonsaiStrategy.java
│   │   ├── ClassicBonsaiStrategy.java
│   │   ├── GrowthEngine.java
│   │   ├── GrowthStrategy.java
│   │   └── SimulationThread.java
│   └── ui
│       ├── BonsaiFrame.java
│       └── BonsaiPanel.java
├── test
│   └── BonsaiTestSuite.java
└── tree.png

7 directories, 16 files
```

### Model

Model contains two classes. `BonsaiTree` holds the structure of the tree itself and the environment it grows in. A tree
is composed of nodes as defined in the `BranchNode` class. Both classes are serializable so that they can easily be
saved and reloaded.

### IO

There is only one class, `BonsaiStorage`, which contains everything needed to save and load a tree from the file system.
It makes use of Java's `ObjectInputStream` and `ObjectOutputStream` classes to avoid creating a custom file format or
writing serialization and deserialization logic by hand. It handles a few edge-cases with exceptions.

### Simulation

Inside `sim` are various classes related to simulating tree growth.

#### Abstractions of trees

Trees use the _strategy pattern_ for flexibility and less duplicated code.

`GrowthStrategy` has a minimal set of parameters needed to run the main tree growth loop. The sole implementer of this
interface is the abstract class `AbstractBonsaiStrategy`. This provides shared logic for tree growth. Other styles of
bonsai tree can be implemented with less code by extending that abstract class. `ClassicBonsaiStrategy` and
`CascadeBonsaiStrategy` only have to specify some values I had to hand-tune in order
to make the tree look decent.

#### Multithreaded update loop

`SimulationThread` drives a real-time loop in a background thread, handling events like `pause` and `resume` without
blocking the Swing UI. `GrowthEngine` manages all the rules of the simulation and owns the `BonsaiTree` instance. It
communicates between the simulation thread and notifies the UI via a callback whenever the state of the tree changes.

### UI

`BonsaiFrame` is the entry point to the program and launches the window that the user will interact with. It contains
all the buttons, inputs, and sliders needed to control tree growth, as well as the rendered view of the tree in
`BonsaiPanel`. Any exceptions thrown during execution are shown to the user via a pop-up window with `showError`.
`BonsaiPanel` makes use of `Graphics2D` to paint the current state of `BonsaiTree`.

## Build and run

This program may be downloaded via GitHub at <https://github.com/wildwestrom/bonsai-sim/tree/main>. At the top you should find a menu with a URL so you can use `git clone` or download a zip file of this repository and extract the source code.

To run this program you must have a JDK installed and on your `PATH` environment variable. This program was tested with
Java 11 and Java 25. Any version between 11 and 25 should work just fine, and it likely works on earlier versions as
well.

The following commands were tested and confirmed to work on Linux. They may also work for MacOS. I'm unfamiliar with
development on Windows, so I cannot guarantee these commands will work on Windows.

If you're using an IDE like IntelliJ IDEA, you can run the project by opening `src/ui/BonsaiFrame.java` via the file
tree and clicking run from the top of the window (or pressing Shift+F10).

**Compile:**

```bash
javac -d out src/model/*.java src/sim/*.java src/io/*.java src/ui/*.java
```

**Run:**

```bash
java -cp out ui.BonsaiFrame
```

If you are on a system that uses Wayland, you can prepend the run command with `_JAVA_AWT_WM_NONREPARENTING=1` if you
run into rendering issues.

## Usage

1. **Grow the tree:** Launch the application and drag the **Simulation Speed** slider to the right (up to
   `500 sim hrs/sec`) to watch the tree grow quickly, or click **Pause Simulation** / **Resume Simulation** to freeze
   and inspect it.
2. **Water the tree:** Monitor the **Soil Water Level** bar in the sidebar. Click **Water Tree (+25%)** when the soil
   gets low, or toggle **Auto Water: On** to keep the soil hydrated automatically. If water drops to `0%`, growth pauses
   until watered again.
3. **Prune branches:** Hover over any branch or foliage pad on the canvas to highlight it in orange, then left-click to
   prune that branch and its subtree. Pruning redirects growth vigor to neighboring branches (the root trunk cannot be
   pruned).
4. **Switch styles or start a new tree:** Select **Classic** or **Cascade** from the **Style** dropdown to change the
   active growth strategy. Optionally enter an integer in the **Seed** field (or leave it blank for a random seed) and
   click **Grow New Tree**.
5. **Save and load:** Click **Save...** to write the current tree and simulation speed to a `.bonsai` file, and
   **Load...** at any time to restore a previously saved tree.

## Testing

Automated tests live in `test/BonsaiTestSuite.java` with zero external dependencies.

**Compile and run tests:**

```bash
javac -d out src/model/*.java src/sim/*.java src/io/*.java src/ui/*.java
javac -cp out -d out test/BonsaiTestSuite.java
java -cp out BonsaiTestSuite
```

**Latest run:** `20/20 tests passed` (JDK 11).

### Normal Operation Cases (Automated)

- **Deterministic seeding & growth:** Same seed/style reproduces identical structure; stepping advances age, elongates/thickens branches, sprouts new nodes, and consumes water.
- **Watering & drought:** Manual watering clamps to `0–100%`; growth pauses at `0%` water and resumes after watering; `Auto Water` keeps soil at `100%`.
- **Pruning & vigor shift:** Pruning removes the target branch and its entire subtree while boosting vigor on its parent and surviving siblings.
- **Growth strategies & engine controls:** `Classic` and `Cascade` produce distinct starter/growth structures; `advanceTime` chunks steps at `MAX_STEP_HOURS` and notifies listeners; `setStyle` and `resetTree` update state cleanly; `BonsaiStyle.fromName` parses style names case-insensitively.
- **Background thread lifecycle:** `SimulationThread` advances the simulation, freezes cleanly while paused, resumes on unpause, and terminates cleanly on `finish()`.
- **File persistence:** `BonsaiStorage` saves (creating parent directories if needed) and reloads full tree state + `timeScale`, restores the transient growth strategy so growth continues after loading, and appends `.bonsai` via `ensureDefaultExtension`.

### Error & Exception Handling Cases (Automated)

- **Invalid model inputs:** Rejects `null` `BonsaiStyle` in constructor and `setStyle`; rejects `null`/blank/unknown names in `BonsaiStyle.fromName`; ignores non-positive, `NaN`, or `Infinite` `dtHours` and invalid water amounts.
- **Protected / invalid pruning:** Blocks pruning the root trunk (`id = 0`), negative/out-of-range node IDs, and already-pruned nodes (returns `0` without mutating state).
- **Invalid engine state:** Rejects negative, `NaN`, and `Infinite` `timeScale` values; clamps values above `MAX_TIME_SCALE`; rejects `null` tree in `loadState`.
- **File I/O errors:** Throws `FileNotFoundException` for missing files; throws `IOException` for directories, empty files, corrupted/plain-text files, wrong serialized object types, `null` tree payloads, and negative `timeScale` payloads; rejects `null` tree in `save` without writing a corrupt file.

### Manual GUI Verification

| Scenario | Steps | Expected Result | Verified |
| --- | --- | --- | --- |
| Invalid seed input | Enter `abc` in **Seed** and click **Grow New Tree** | Shows **Invalid Seed** error dialog; current tree is unchanged | [x] |
| Load invalid/corrupt file | Click **Load...** and select a non-`.bonsai` file (e.g., `README.md`) | Shows **Load Failed** error dialog; app remains responsive | [x] |
| Hover & prune branch | Hover a branch on the canvas, then left-click it | Highlighted branch + subtree are removed; status bar reports pruned count | [x] |
| Pause & resume | Click **Pause Simulation**, wait a few seconds, then click **Resume Simulation** | Age and growth freeze while paused and continue on resume | [x] |
| Auto water & speed slider | Toggle **Auto Water: On** and drag **Simulation Speed** slider to max | Water stays at `100.0%` and tree grows rapidly without UI lag | [x] |

### Issues Found & Improvements

1. **`GrowthEngine.loadState` accepted a `null` tree:** Calling `loadState(null, ...)` overwrote the active tree with `null` instead of failing fast. Added upfront validation for `loadedTree` and `loadedTimeScale` before mutating engine state.
2. **`BonsaiStorage.save` allowed writing a `null` tree:** Passing `null` to `save` wrote an unreadable `LoadedState` file to disk. Added input validation in `save` (`filePath`, `tree`, and `timeScale`) so invalid calls throw `IllegalArgumentException` before creating a file.
3. **`BonsaiStorage.load` did not validate `timeScale`:** A save file containing a negative, `NaN`, or `Infinite` `timeScale` passed `load()` and caused an uncaught `IllegalArgumentException` in `GrowthEngine.loadState` instead of triggering the UI's `IOException` error dialog. Added `timeScale` validation in `BonsaiStorage.load` to throw `IOException`.
