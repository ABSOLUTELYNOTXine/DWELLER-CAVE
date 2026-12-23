# DWELLER CAVE

An open development project for a physically grounded Minecraft Cave Dweller.

The current design work uses **Raymond** as its working codename. The goal is not simply to add another hostile mob. The project aims to make Cave Dweller creatures more convincing through readable behavior, deliberate movement, weight-driven animation, coherent collision, and maintainable engineering.

This repository continues the author's earlier **Vorax** codebase, which was moved here for further development. The code is an established starting point, not a finished implementation of the new design.

## Current baseline

| Item | Current value |
| --- | --- |
| Minecraft | Java Edition 1.20.1 |
| Mod loader | Forge 47.4.28 |
| Java | JDK 17 |
| Active port branch | `port/forge-1.20.1` |
| Current runtime mod ID | `vorax` |
| Current entity ID | `vorax:vorax` |
| Current main entity class | `Hunter` |
| Current package | `io.github.lexlavelock.vorax` |

The internal identifiers and package still use the legacy Vorax name. They are intentionally retained while the project is audited. Renaming them without a migration plan could break saved entities, configuration files, commands, resource locations, and existing worlds.

## What already exists

The inherited codebase contains a custom predator AI and movement system, including:

- stalking, hunting, retreat, standoff, and target-selection states;
- awareness and encounter tracking for player activity;
- three persistent individual temperaments: curious, ordinary and aggressive;
- individual familiarity memory for curious encounters;
- contextual door interaction, wooden mechanism opening, glass breaching and a separate non-combat obstacle jump;
- a custom support-surface route graph for floors, walls, and ceilings;
- custom locomotion, climbing, pouncing, and ledge behavior;
- a procedural creature renderer with fitted model geometry;
- distance-based gait, hand and foot contacts, and motion response;
- sound events, subtitles, voice-driven jaw movement, and optional mod integrations;
- verification programs for the skin atlas, tunnel pulls, audio registration, and client behavior.

This is a useful foundation, but several systems are still concentrated in large classes and some required Raymond features are not implemented yet. See [the architecture audit](docs/ARCHITECTURE.md) and [the roadmap](docs/ROADMAP.md).

## Design direction

The new creature is being developed around several engineering principles:

1. **Behavior should be legible.** Decisions should arise from perception, navigation, and explicit state rather than arbitrary teleporting or unexplained actions.
2. **Movement should have weight.** Acceleration, turning, contact, recovery, and body response should be coherent and testable.
3. **Collision and damage are different systems.** The shape that blocks the creature from the world must not be confused with the body regions players can hit.
4. **The server owns gameplay.** Client rendering may interpolate and present motion, but must not decide authoritative movement or damage.
5. **Systems should be reusable and documented.** The long-term aim is an open reference implementation that other creature projects can study and build upon.
6. **Assets need traceable rights.** A code license does not silently relicense recordings, screenshots, or other third-party material.

These are development goals, not claims that the current implementation already satisfies them.

## Build

Use the included Gradle wrapper from the repository root.

Windows PowerShell:

```powershell
.\gradlew.bat build
```

Linux or macOS:

```bash
./gradlew build
```

The first build downloads Gradle and the Forge development dependencies. See [DEVELOPMENT.md](DEVELOPMENT.md) for configuration, launch, and verification details.

## Documentation

- [AI start here](AI_START_HERE.md) — required context and rules for future development sessions.
- [Architecture audit](docs/ARCHITECTURE.md) — what the inherited code does, how its systems connect, and the current technical gaps.
- [Subsystem map](docs/SUBSYSTEM-MAP.md) — responsibilities and dependencies of the supporting classes.
- [Raymond design](docs/RAYMOND-DESIGN.md) — target anatomy physics, hit regions, and obstacle-jump behavior.
- [Behavior and environment](docs/BEHAVIOR-AND-ENVIRONMENT.md) — the three personality profiles and environmental interaction rules.
- [Roadmap](docs/ROADMAP.md) — ordered work needed to reach the Raymond design.
- [Contributing](CONTRIBUTING.md) — engineering and review expectations.
- [Asset licensing](ASSET-LICENSES.md) — what the MIT license covers and which assets have separate terms.
- [Development guide](DEVELOPMENT.md) — build, run, configuration, and verification.
- [Sound credits](src/main/resources/SOUND-CREDITS.txt) — recording provenance and source credits.

## License

Original project source code and project-authored documentation are released under the MIT License. Third-party recordings, screenshots, and other assets are not automatically covered by that license. Read [ASSET-LICENSES.md](ASSET-LICENSES.md) before reusing or redistributing assets.

The project is experimental and under active redevelopment. The presence of a build script or verification test does not mean that every gameplay feature has been validated in a live world.
