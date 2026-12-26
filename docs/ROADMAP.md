# Roadmap

This roadmap distinguishes completed repository preparation from features that still need implementation and verification.

## 0. Repository foundation

- [x] Move the imported project files out of the nested `Vorax-main/Vorax-main/` archive directory.
- [x] Preserve the existing code and resource blobs during the structural move.
- [x] Record the inherited architecture and its known constraints.
- [x] Separate the original-code license from third-party asset terms.
- [x] Establish a reproducible build result on the current repository head. CI #21 passed on HEAD `42e85bc30d28f02caf291a8254cad67d1414a352` (Windows Server 2022 / JDK 21).
- [ ] Record a clean in-game baseline before changing movement or rendering.

## 1. Establish a trustworthy baseline

- [x] Run the Windows Gradle build with JDK 21 (CI #21, HEAD `42e85bc`).
- [x] Run `checkAtlas`, `checkPulls`, and `checkSounds` through `build` (CI #21: atlas checks passed, 448 tunnel cases / 71,680 pull steps passed, 23 sound events and 35 clips validated).
- [x] Key surface-route costs by both block position and attachment face. `checkSurfaceStates` verifies independent costs for all six faces and multiple positions.
- [ ] Run the registry and pursuit trials described in `DEVELOPMENT.md`.
- [ ] Test a disposable single-player world and a dedicated-server / multiplayer world.
- [ ] Capture current behavior for stalking, sound tracking, wall / ceiling traversal, attacks, grabs, feeding, and remains.
- [ ] Record regressions and known quirks before refactoring.

## 2. Refactor without losing the working creature

- [ ] Extract behavior-phase orchestration from `Hunter`.
- [ ] Separate perception / evidence, movement, combat, and interaction code.
- [ ] Split renderer setup, pose solving, model geometry, and visual clearance out of `VoraxClient`.
- [ ] Separate audio cue scheduling from gait/contact tracking.
- [ ] Add characterization tests before changing algorithms.
- [ ] Keep public behavior stable during extraction unless a change is explicitly part of the design.

## 3. Raymond body simulation

- [ ] Define one authoritative body-pose state with head, neck, and torso transforms.
- [ ] Implement tick-based inertia from head to neck to torso, with separate response rates, damping, limits, and mass weighting.
- [ ] Make body posture, turning, acceleration, braking, jumps, and impacts feed the same simulation.
- [ ] Interpolate that state on the client without making the renderer authoritative.
- [ ] Keep the model anatomically connected at extreme poses and in narrow tunnels.

## 4. Collision and regional damage

- [ ] Define the logical root anchor, head-only world collider, and damage hit regions as separate systems.
- [ ] Prove whether a custom head sweep with a non-blocking root can preserve entity tracking, movement, fluids, and multiplayer behavior.
- [ ] Prototype NeoForge `PartEntity` hit regions for head, neck, and torso, then verify their target-selection and server damage behavior.
- [ ] Implement independent head, neck, and torso hit volumes based on authoritative pose data.
- [ ] Validate player attack rays / hit selection on the server.
- [ ] Preserve normal entity targeting while allowing intended body regions to be selected.
- [ ] Keep soft neck and torso constraints from becoming rigid blockers for players or navigation.
- [ ] Test every posture, turn, wall contact, ceiling contact, and transition.

## 5. Obstacle-clearing jump

- [ ] Detect when the planned surface route is blocked by a finite obstacle.
- [ ] Classify the obstacle by height, width, overhead clearance, landing surface, and approach space.
- [ ] Search for a safe reachable landing beyond the obstacle.
- [ ] Validate the full swept volume, headroom, world border, loaded chunks, and fluid state.
- [ ] Commit the jump only after launch and landing checks pass.
- [ ] Add cooldown, failure recovery, route replanning, and anti-spam rules.
- [ ] Keep this maneuver separate from attack pounce and elevated drop-leap behavior.

## 6. Audio and presentation

- [x] Trace every sound cue to its gameplay emitter. The 23 registered events are mapped in `docs/SOUND-EMITTER-MAP.md`; this is source-level tracing, not live audio acceptance.
- [ ] Design a smaller event vocabulary for breathing, movement, warning, pursuit, impact, attack, and death.
- [ ] Remove redundant events only after updating subtitles, jaw envelopes, and verification.
- [ ] Resolve redistribution rights for all bundled recordings or replace clips that cannot be cleared.
- [ ] Validate levels, overlap, cooldowns, distance attenuation, and multiplayer playback.
- [ ] Keep camera tremor and other accessibility-sensitive presentation configurable.

## 7. Identity and release migration

- [ ] Decide the final display name and mod identity.
- [ ] Plan migration for entity IDs, resource locations, translation keys, sound event IDs, data/resource directories, configuration file and UI names, commands (`/vorax` and the legacy `/maw` alias), saved entities, and existing worlds.
- [ ] Include Gradle `rootProject.name`, Maven `group`, archive name, mod metadata, package namespace, and integrations in the same identity migration plan.
- [ ] Keep compatibility aliases or explicit data migration for existing worlds and server configurations.
- [x] Add a Windows / JDK 21 CI workflow for the supported build and verification tasks.
- [ ] Record a successful run on the final post-migration commit.
- [ ] Publish asset provenance and contribution rules before accepting redistributed media.
- [ ] Produce a release only after server, client, single-player, and multiplayer checks pass.

## Definition of done

A feature is not complete merely because its code exists or the JAR builds. It needs a defined owner, server/client boundaries, failure behavior, automated coverage where practical, and a reproducible in-game check. A feature that is not tested in the game must be marked as unverified.
