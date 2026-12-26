# Implementation audit — 2026-12-26

## Scope and baseline

Repository: `ABSOLUTELYNOTXine/DWELLER-CAVE`  
Audited branch: `port/forge-1.20.1`  
Verified code commit: `66a176a3b28e5af3e6c5040ceee24d72cb022daf`  
CI: [Build and verify #660](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51929322684)

The branch is the Forge 1.20.1 / Forge 47.4.28 / JDK 17 port. The repository's default `main` branch is a separate Minecraft 1.21.1 / NeoForge 21.1.268 / JDK 21 baseline. Do not treat the port branch as the default branch or as merged/owner-accepted work.

The audit follows the project rules in `IDEA/README.txt` and `IDEA/06_CAVE_DWELLER.txt`: source code is the authority; implementation, compilation, automated testing, in-game testing, and owner acceptance are separate states. A passing build is not proof of in-game behavior.

## Checklist reconciliation

The 107 checked roadmap entries were cross-checked against the current source layout, deterministic checks, Forge GameTests, and the CI configuration. They describe implementation milestones, not 107 completed live-game acceptance tests.

| Roadmap section | Checked entries |
| --- | ---: |
| Repository foundation | 5 |
| Trustworthy build/test baseline | 3 |
| Personality and environmental interaction | 37 |
| Refactor without losing the working creature | 12 |
| Raymond body simulation | 30 |
| Single head collider and direct-hit validation | 5 |
| Open-gap jump | 10 |
| Audio and presentation | 4 |
| Identity and release migration | 1 |
| **Total** | **107** |

One duplicate open task described the same renderer-owned anatomy lifecycle twice. The duplicate was removed; the roadmap now has **107 checked entries and 41 distinct open entries**, not 42 distinct remaining tasks. The detailed version of that task remains in section 4. This changes the checklist denominator only; it does not claim any feature was completed by deleting a duplicate.

## What is supported by implementation and automated evidence

### AI, perception, and environmental behavior

The branch contains three persistent behavior profiles, social/familiarity memory, player and wildlife perception, target commitment, corner-peek behavior, acoustic routing, targetless wandering, wildlife prey behavior, doors/glass/cobweb interactions, and explicit obstacle-jump selection. The relevant implementation is in `Hunter.java`, `HunterPerception.java`, `VisionModel.java`, `BehaviorRules.java`, `SocialMemory.java`, `CaveAcoustics.java`, `ObstacleJump.java`, and their supporting classes.

`verification/BehaviorCheck.java` provides deterministic checks for behavior policy, perception exposure, memory, route recovery, flank selection, corner-peek timing, model kinematics, and support/pose calculations. `HunterGameTests.java` provides server integration scenarios for cave acoustics, corner occlusion, wildlife pursuit/damage, wandering, glass impact progression, and movement. These checks support the implementation claims; the separate live-client checks listed as open in `ROADMAP.md` remain open.

### Anatomy, hit detection, and world collision

The current graph contains 19 primary anatomical regions, 15 facial mesh components, 12 claws, and runtime procedural parts. The primary geometry and built-in definitions are shared through `AnatomyGeometry`, `AnatomyModelCatalog`, and `AnatomyMeshCatalog`; `AnatomyPose` builds an immutable solved graph; `AnatomyPartRegistry` handles runtime procedural-part registration, parent transforms, updates, removal, serialization, and synchronization.

The root entity remains a single entity. Head geometry alone participates in hard terrain collision; the neck, torso, limbs, facial details, and claws are soft/damage geometry. `AnatomyCollision` uses swept oriented part geometry for head movement. `HunterGameTests` checks primary/detail geometry, runtime additions/removals, save/load, arrow attachment, anatomy pick bounds, and soft-body non-blocking behavior.

A specific gap was found during this audit: the code had a server-side player-melee resolver, but the server `DamageSource.playerAttack` path did not have its own regression test. The new `hunterResolvesServerPlayerMeleeAgainstAnatomy` GameTest uses a `ServerPlayer`, checks that the real player-attack source reduces health and records the exact nearest part ID, then places a solid occluder on the ray and checks that the second attack is rejected without a health or hit-sequence change. This test is required by the workflow and passed CI #660.

The final renderer-owned lifecycle is **not** implemented yet. The 19 primary regions and built-in face/claw parts still have explicit canonical declarations. The runtime registry is real and functional, but arbitrary renderer-created parts are not automatically born/destroyed through one universal renderer lifecycle. The remaining task is intentionally still open; do not replace it with placeholder boxes or a second geometry table.

### Body simulation

The branch has server-tick head/neck/torso state, bounded spring offsets, mass-weighted positional constraints, segment orientation synchronization, quaternion interpolation, and support samples derived from the solved appendage geometry. `BodyPose` contains the coupled segment state; `BodySupport` samples four support contacts and derives bounded support-load inputs.

This is not yet a complete contact-constrained body solver. `BodySupport` explicitly supplies stabilizing inputs; it does not itself solve a complete set of contact constraints. In-game visual calibration is also absent. The roadmap correctly leaves the full coupled solver and live-rig checks open.

### Open-gap jumping

`ObstacleJump` is separate from combat `Pounce`. It measures the unsupported interval between the actual takeoff and landing support boundaries and accepts only 2–9 blocks inclusive. It checks launch support, landing footprint, head sweep, solids, fluids, unloaded chunks, and world-border constraints. The server suite covers 1/2/9/10 width boundaries, two- and nine-block flights, the ordinary HUNT decision path, landing support, solid/fluid rejection, blocked landing, border rejection, and unloaded-chunk handling.

Those are meaningful server integration checks. They do not prove a connected-client chase, visual takeoff/landing quality, or player-facing animation timing; those tasks remain open.

### Audio checks and rights

The automated audio checks cover 23 registered sound events, 35 OGG clips, subtitle coverage, gameplay-source emitter references, and 31 vocal-clip jaw envelopes against OGG duration. The timing check validates metadata and envelope alignment; it does not judge whether the sounds are pleasant, correctly mixed, directionally convincing, or synchronized in a real multiplayer session.

The licensing blocker is real, not a CI inconvenience: 18 clips are identified as Schizo Cave Dweller recordings that must not be redistributed without permission. They remain in the public source tree. Some other credits also have inconsistent Freesound/Pixabay labels that require source-page reconciliation. The project must not enable JAR publication until the restrictions are resolved or the clips are replaced with properly documented material.

## Current Forge CI evidence

CI #743 ran on Windows Server 2022 with JDK 17 at commit `c838fd0ecfa58bf5b52633bb550c4c8a57ab01fd` and completed successfully. The Gradle build, deterministic verification, separate `clientCheck` compile, and Forge server GameTest batch all passed. The server log reports **31 required GameTests passed**; the job records 32 distinct pass markers because one planner test emits more than one marker. The SHA-256 recording step also passed.

The JAR upload step was **skipped**, as intended, because audio redistribution has not been cleared. The workflow produced no downloadable artifact. The newly added `runClientCheck` launch task has not yet been run in a connected graphical client, so the client-side trials remain open. This result proves source build and server verification, not release readiness.

## Remaining work and why it is not safe to mark complete

The 41 distinct open roadmap entries fall into four real categories:

1. **Client and live-game verification.** A connected Forge client, real single-player world, dedicated-server client, and multiplayer session must verify model alignment, posture transitions, targeting, actual client-side attack selection, tracking, fluids/pushes, visual effects, and audio playback. No such playtest was performed in this audit.
2. **Architecture still to implement.** Extract remaining behavior orchestration out of the 3,420-line `Hunter`; finish separating pose solving/model geometry/clearance from the 1,362-line `Skin`; complete the generic renderer-owned anatomy lifecycle; implement the full coupled contact solver; and complete characterization coverage without changing behavior unintentionally.
3. **Audio and redistribution.** Listen to the actual set in-game before reducing the vocabulary; verify mix, overlap, direction and attenuation; then resolve the restricted recordings and inconsistent source credits. Source filenames and automated timing checks are not substitutes for listening or permission.
4. **Owner-directed identity and release.** The final display name and mod identity are owner decisions. Only after that decision can the migration plan for IDs, resources, commands, saved worlds, configs, and integrations be finalized. The post-migration build and full release verification must happen afterward.

The legacy `verification/client/Check.java` has been adapted to Forge 1.20.1. The separate `clientCheck` source set is compiled by the standard Gradle `check` task and is not packaged in the mod JAR. `runClientCheck` now starts the actual client harness with both mods in an isolated run directory and writes a test report to `run-client-check/result.txt`. This launch task is available, but it has not yet been executed in a connected graphical client; client registry, pursuit, render and interaction trials remain open.

## Audit conclusion

The 107 checked items are supported as **implementation-level milestones** by the current source and the automated verification suite. They do not mean the mod is 107/107 accepted or playable. The project has meaningful AI, movement, anatomy, collision, and server-test infrastructure, but the final universal anatomy lifecycle, complete contact solver, Forge client verification, in-game calibration, audio rights, owner identity decision, and release validation remain outstanding.

No remaining item was checked merely to increase the percentage. The duplicate task was removed, the missing server melee regression test was added and passed, and the real blockers remain visible in `ROADMAP.md`.
