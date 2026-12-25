# Contributing

DWELLER-CAVE is being developed as an open, reusable Cave Dweller project. Contributions should improve the implementation without hiding complexity behind temporary workarounds.

## Before changing code

1. Read [the architecture audit](docs/ARCHITECTURE.md) and [the roadmap](docs/ROADMAP.md).
2. Identify which layer owns the behavior: server AI, perception, navigation, locomotion, body simulation, direct head-hit validation, renderer, or audio.
3. Preserve working behavior unless the change explicitly replaces it.
4. For a large change, describe the failure mode, intended design, and verification plan before editing central systems.

## Engineering rules

- Gameplay decisions, movement, and damage are server-authoritative.
- Client rendering may interpolate synchronized state; it must not become the source of gameplay truth.
- Every rendered model part must own accurate geometry-derived hit geometry, registered and removed with its runtime model-part lifecycle. The current implementation covers 19 primary region OBBs, 15 facial components, 12 claws and an explicit runtime procedural-part registry, but it is not yet the final universal renderer-owned model-part graph. Do not use that gap to omit geometry for new parts. Hard world collision uses primary head geometry and explicitly registered skull-descendant parts only; soft body parts must not block terrain. The vanilla root AABB is non-authoritative and cannot confirm hits or clip movement.
- Gap jumping is only for a directly encountered open floor gap measured at 2–9 blocks wide inclusive; never confuse gap width with distance to an obstacle. Keep it separate from attack pounce and elevated drop-leap behavior.
- Never use temporary patches, fake hitboxes, placeholder behavior, manual duplicate geometry tables or workarounds. Implement the correct shared model/pose source of truth.
- Prefer explicit state and deterministic failure handling over unexplained teleports, invulnerability, or hidden recovery shortcuts.
- Avoid expanding the responsibilities of `Hunter` and `VoraxClient`. Extract cohesive systems when touching those areas.
- Do not replace the custom `Surface` graph with vanilla ground navigation without demonstrating that the required wall and ceiling behavior is preserved.
- Do not rename mod IDs, resource locations, or saved-data identifiers without a migration strategy.

## Verification

At minimum, run:

```bash
./gradlew build
```

On Windows:

```powershell
.\gradlew.bat build
```

The build includes the repository's atlas, tunnel-pull, and sound checks. For movement, collision, and animation changes, automated checks are not enough: include a reproducible in-game test, the world/setup conditions, expected result, observed result, and relevant logs or screenshots.

A build that compiles is not proof that the behavior works in a live world.

## Asset submissions

Every non-code asset must include its source, creator, license, and attribution requirements. Do not contribute recordings, textures, screenshots, models, fonts, or animations whose redistribution rights are unknown. See [ASSET-LICENSES.md](ASSET-LICENSES.md).

## Pull requests

A useful pull request should state:

- the behavior or bug being addressed;
- the code layer changed and why;
- compatibility implications;
- tests run and their results;
- any known limitations or unverified behavior.

Keep unrelated refactors out of behavior fixes so regressions can be understood and reviewed.
