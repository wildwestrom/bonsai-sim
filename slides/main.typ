#import "@preview/typslides:1.4.0": *

// Project configuration
#show: typslides.with(
  ratio: "16-9",
  theme: rgb("2E5A36"),
  font: "Atkinson Hyperlegible Next",
  font-size: 16pt,
  link-style: "color",
  show-progress: true,
)

#show raw: set text(font: "JetBrains Mono", size: 0.86em)
#set par(leading: 0.52em)
#set list(spacing: 0.42em)
#set enum(spacing: 0.45em)

// Compact accent banner (replaces tall #framed boxes)
#let banner(title, body) = block(
  width: 100%,
  fill: rgb("EAF2EC"),
  stroke: (left: 4pt + rgb("2E5A36"), rest: 0.6pt + rgb("C5D8C9")),
  radius: 4pt,
  inset: (x: 12pt, y: 8pt),
  breakable: false,
)[
  #text(weight: "bold", fill: rgb("2E5A36"), size: 0.95em)[#title]
  #v(2pt)
  #set text(size: 0.92em)
  #body
]

// Compact content card
#let card(title, body) = block(
  width: 100%,
  fill: rgb("F6F9F6"),
  stroke: (left: 3pt + rgb("2E5A36"), rest: 0.5pt + rgb("D5E0D7")),
  radius: 4pt,
  inset: (x: 11pt, y: 8pt),
  breakable: false,
)[
  #text(weight: "bold", fill: rgb("2E5A36"), size: 0.96em)[#title]
  #v(2.5pt)
  #set text(size: 0.88em)
  #body
]

// Slide 1: Front Slide
#front-slide(
  title: "Bonsai Sim",
  subtitle: [A Procedural Bonsai Tree Growth Simulator in Java],
  authors: [Christian Westrom (24013672) \ Dept. of AI & Data Science, Sejong University],
  info: [
    Problem Solving and Practice: JAVA (2026-2) \
    #link("https://github.com/wildwestrom/bonsai-sim")[https://github.com/wildwestrom/bonsai-sim]
  ],
)

// Slide 2: Table of Contents
#table-of-contents(title: "Overview")

// Slide 3: Project Objectives
#slide(title: "Project Objectives", outlined: true)[
  #banner("Problem Statement")[
    Real bonsai cultivation takes *years* of patience, watering, and careful pruning to observe how a tree responds to shaping. *Bonsai Sim* provides an interactive desktop sandbox to experiment with procedural bonsai growth and care in *minutes*.
  ]

  #v(0.5em)

  #cols(columns: (1fr, 1fr), gutter: 1em)[
    #card("1. Physiological Growth Simulation")[
      Simulate real-time branch elongation, thickening, foliage sprouting, watering, and drought pause.
    ]
    #v(0.5em)
    #card("2. Multiple Growth Styles")[
      Support at least two distinct procedural growth forms (*Classic* upright and *Cascade*) via extensible OOP design.
    ]
  ][
    #card("3. Intuitive Interactive GUI")[
      Provide live tree telemetry, logarithmic speed control, pause/resume, and direct click-to-prune shaping on canvas.
    ]
    #v(0.5em)
    #card("4. State Persistence")[
      Save and reload complete simulation state (tree structure, seed, water, age, and speed) to `.bonsai` files.
    ]
  ]
]

// Slide 4: Key Features
#slide(title: "Key Features", outlined: true)[
  #cols(columns: (1fr, 1fr), gutter: 1em)[
    #card("Two Procedural Growth Styles")[
      Switch dynamically between *Classic* (upright balanced canopy) and *Cascade* (dramatic sweeping growth) or start fresh.
    ]
    #v(0.45em)
    #card("Live Tree Telemetry")[
      Displays age (hours & days), active branches, foliage pads, pruned count, deterministic seed, and max branch depth.
    ]
    #v(0.45em)
    #card("Watering, Drought & Auto-Water")[
      Evaporation & transpiration deplete soil water; growth pauses at `0%`. Water manually (`+25%`) or toggle *Auto Water*.
    ]
  ][
    #card("Logarithmic Speed & Pause")[
      Adjust simulation speed smoothly from `0.01` to `500 sim hrs/sec` and pause/resume without freezing the UI.
    ]
    #v(0.45em)
    #card("Interactive Click-to-Prune")[
      Hover to highlight any branch or foliage pad in orange; click to prune its subtree and redirect vigor to siblings.
    ]
    #v(0.45em)
    #card("Deterministic Seeding & Save/Load")[
      Reproduce identical trees via integer seeds and serialize/restore full sessions in `.bonsai` binary files.
    ]
  ]
]

// Slide 5: System Architecture & OOP Design
#slide(title: "Architecture & OOP Design", outlined: true)[
  #cols(columns: (1fr, 1.2fr), gutter: 1.2em)[
    #card("4 Packages, 12 Classes")[
      ```
      src/
      ├── model/  BonsaiTree, BranchNode
      ├── sim/    GrowthStrategy,
      │           AbstractBonsaiStrategy,
      │           ClassicBonsaiStrategy,
      │           CascadeBonsaiStrategy,
      │           BonsaiStyle, GrowthEngine,
      │           SimulationThread
      ├── io/     BonsaiStorage
      └── ui/     BonsaiFrame, BonsaiPanel
      ```
      #v(0.2em)
      *Collections:* `ArrayList<BranchNode>` (node registry & snapshots), `ArrayDeque` (BFS subtree pruning), `HashMap` (rendered geometry & hit-testing).
    ]
  ][
    #card("Strategy Pattern for Growth Styles")[
      - `GrowthStrategy` interface defines the growth contract (`createInitialRoot`, `populateStarterBranches`, `growStep`).
      - `AbstractBonsaiStrategy` implements shared biological growth, branching, and foliage logic.
      - `ClassicBonsaiStrategy` & `CascadeBonsaiStrategy` override style-specific parameters—minimizing duplication.
      - `BonsaiStyle` enum acts as a factory (`createStrategy()`, `fromName()`).
    ]
    #v(0.45em)
    #card("Clean Separation of Concerns")[
      Domain state (`model`), rules & threading (`sim`), persistence (`io`), and Swing rendering (`ui`) are decoupled via listener callbacks.
    ]
  ]
]

// Slide 6: Multithreading & Rendering Pipeline
#slide(title: "Implementation: Threading & Rendering", outlined: true)[
  #banner("Real-Time Simulation Pipeline")[
    #align(center)[
      *`SimulationThread`* (background) #h(0.25em) $arrow.r$ #h(0.25em) *`GrowthEngine`* (synchronized) #h(0.25em) $arrow.r$ #h(0.25em) *`BonsaiFrame / BonsaiPanel`* (Swing EDT)
    ]
  ]

  #v(0.5em)

  #cols(columns: (1fr, 1fr), gutter: 1em)[
    #card("Background Loop & Synchronization")[
      - `SimulationThread` ticks continuously off the EDT, supporting clean `pause()`, `resume()`, and `finish()` lifecycle control.
      - `GrowthEngine` owns `BonsaiTree`, chunks large time deltas at `MAX_STEP_HOURS` for numerical stability, and guards state access.
      - Notifies listeners on state change so UI updates stay responsive even at `500 sim hrs/sec`.
    ]
  ][
    #card("Graphics2D Canvas & Pruning Hit-Test")[
      - `BonsaiPanel` renders the pot, soil, tapered branches, and layered foliage pads via Java2D (`Graphics2D`) with anti-aliasing.
      - Maps screen cursor coordinates against cached branch segments to highlight hovered targets in orange.
      - Left-clicking invokes `pruneBranch(id)`, removing the subtree while protecting the root trunk (`id = 0`).
    ]
  ]
]

// Slide 7: File I/O & Exception Handling
#slide(title: "Implementation: File I/O & Exceptions", outlined: true)[
  #cols(columns: (1fr, 1fr), gutter: 1em)[
    #card("Java Object Serialization (BonsaiStorage)")[
      - Persists a `LoadedState` payload (`BonsaiTree` + `timeScale`) via `ObjectOutputStream` / `ObjectInputStream`.
      - Automatically creates missing parent directories and appends the `.bonsai` extension via `ensureDefaultExtension`.
      - `GrowthStrategy` is marked `transient`; `BonsaiTree.readObject()` restores the matching strategy immediately upon deserialization so growth resumes seamlessly.
    ]
  ][
    #card("Defensive Validation & Error Dialogs")[
      - *File I/O errors:* Throws `FileNotFoundException` for missing paths and `IOException` for directories, empty/corrupt files, wrong object types, or invalid payloads.
      - *Input validation:* Guards against `null` styles/trees, invalid seeds (`NumberFormatException`), and negative/`NaN`/`Infinite` `dtHours` or `timeScale`.
      - *Graceful UX:* `BonsaiFrame.showError()` surfaces every error via a clear modal dialog without crashing or corrupting active state.
    ]
  ]
]

// Slide 8: Demo Screenshot
#slide(title: "Execution Demo", outlined: true)[
  #cols(columns: (1.48fr, 1fr), gutter: 1em)[
    #align(center)[
      #box(
        stroke: 0.75pt + rgb("CCCCCC"),
        radius: 4pt,
        clip: true,
      )[
        #image("tree.png", width: 100%)
      ]
    ]
  ][
    #card("Interactive GUI Highlights")[
      - *Canvas (`BonsaiPanel`):* Real-time *Cascade* bonsai (`Seed: 979677`, `54.3 days`, `67` branches, `110` foliage pads, `169` pruned).
      - *Tree Status:* Live soil water bar (`100.0%`), manual `+25%` watering, and *Auto Water* toggle.
      - *Simulation Speed:* Logarithmic slider (`0.01–500 hrs/sec`) + *Pause Simulation*.
      - *Style & Seed:* Live style switcher (`Classic` / `Cascade`) and seeded *Grow New Tree*.
      - *Save / Load & Status Bar:* One-click `.bonsai` persistence and action feedback.
    ]
  ]
]

// Slide 9: Testing & Verification
#slide(title: "Testing & Verification", outlined: true)[
  #banner("Automated Test Suite — test/BonsaiTestSuite.java (Zero External Dependencies)")[
    Latest run on JDK 11: #stress("20 / 20 tests passed") #h(1.5em) | #h(1.5em) Manual GUI verification: #stress("5 / 5 scenarios verified")
  ]

  #v(0.45em)

  #cols(columns: (1fr, 1fr), gutter: 1em)[
    #card("Normal Operation Tests")[
      - Deterministic seeding & reproducible growth
      - Watering clamp (`0–100%`), drought pause, & Auto Water
      - Subtree pruning & vigor boost on parent/siblings
      - `Classic` vs `Cascade` strategies & `MAX_STEP_HOURS` chunking
      - `SimulationThread` start / pause / resume / `finish()`
      - Full `.bonsai` save/load + transient strategy restoration
    ]
  ][
    #card("Error Handling & GUI Verification")[
      - Rejects `null` styles/trees, unknown names, & invalid `dtHours`
      - Protects root trunk (`id = 0`) & out-of-range/pruned IDs
      - Rejects negative/`NaN`/`Infinite` `timeScale`; clamps max
      - Handles missing, empty, corrupt, & wrong-type files
      - *Manual GUI checks:* Invalid seed dialog, corrupt load dialog, hover/click prune, pause/resume, & max-speed responsiveness
    ]
  ]
]

// Slide 10: Issues Found, Improvements & Conclusion
#slide(title: "Issues Found, Improvements & Conclusion", outlined: true)[
  #card("3 Edge-Case Bugs Caught & Fixed During Testing")[
    1. *`GrowthEngine.loadState` accepted `null` tree:* Overwrote active tree instead of failing fast #sym.arrow.r added upfront validation for `loadedTree` and `loadedTimeScale`.
    2. *`BonsaiStorage.save` allowed writing a `null` tree:* Produced unreadable files #sym.arrow.r added input validation (`filePath`, `tree`, `timeScale`) throwing `IllegalArgumentException` before writing.
    3. *`BonsaiStorage.load` skipped `timeScale` validation:* Invalid payloads triggered an uncaught exception in `GrowthEngine` #sym.arrow.r validated `timeScale` on load to throw `IOException` for the UI error dialog.
  ]

  #v(0.5em)

  #banner("Conclusion")[
    *Bonsai Sim* delivers a responsive, extensible Java desktop simulation combining OOP design patterns, multithreaded state management, `Graphics2D` rendering, reliable serialization, and thorough automated + manual testing.
    #v(0.25em)
    #align(right)[
      *Repository:* #link("https://github.com/wildwestrom/bonsai-sim")[https://github.com/wildwestrom/bonsai-sim]
    ]
  ]
]
