# Roadmap

This roadmap distinguishes completed repository preparation from features that still need implementation and verification.

## 0. Repository foundation

- [x] Move the imported project files out of the nested `Vorax-main/Vorax-main/` archive directory.
- [x] Preserve the existing code and resource blobs during the structural move.
- [x] Record the inherited architecture and its known constraints.
- [x] Separate the original-code license from third-party asset terms.
- [x] Establish a reproducible Forge 1.20.1 / JDK 17 build on the active port branch.
- [ ] Record a clean in-game baseline before changing movement or rendering.

## 1. Establish a trustworthy baseline

- [x] Run the Windows Gradle build with JDK 17 on Forge 47.4.28.
- [x] Run `checkAtlas`, `checkPulls`, and `checkSounds` through `build` (CI run #23).
- [ ] Run registry, pursuit, and client checks adapted to Forge 1.20.1.
- [x] Key `Surface` route costs by block position and attachment face using compact six-slot arrays; `checkBehavior` verifies independent costs for all faces and positions.
- [ ] Port and run the former registry, pursuit, and client trials against Forge 1.20.1.
- [ ] Test a disposable single-player world and a dedicated-server / multiplayer world.
- [ ] Capture current behavior for stalking, sound tracking, wall / ceiling traversal, attacks, grabs, feeding, and remains.
- [ ] Record regressions and known quirks before refactoring.

## 2. Personality and environmental interaction

- [x] Add three same-species profiles: curious, ordinary, and aggressive.
- [x] Persist and synchronize the profile with each entity; legacy entities without a profile default to ordinary.
- [x] Add bounded per-player familiarity memory for curious individuals.
- [x] Add a body-posture-sized glass opening planner and the default vanilla glass tag.
- [x] Sequence glass breaching into one validated block per procedural strike; GameTest #791 verifies one impact cannot erase the next block.
- [x] Route closed wooden doors through the staged multi-hit mining sequence; remove the instant shoulder-destruction shortcut.
- [ ] In-game verify the three profiles and glass openings across low, upright, wall and ceiling postures, including diagonal approaches.
- [ ] In-game verify the measured 2–9-block open-gap jump, landing and held procedural throw pose from stalking, hunting and retreat states without combat damage.
- [x] Add cautious familiar-shelter door breaking for curious individuals.
- [x] Use the same staged mining path for closed wooden doors instead of a one-tick shoulder shortcut.
- [x] Open wooden trapdoors and fence gates without breaking them; preserve iron/redstone restrictions.
- [x] Slow movement through obstructing cobwebs rather than destroying them.
- [ ] In-game verify door momentum and upper/lower-half memory, remembered door persistence, curious door inspection, curious-phase trapdoor/gate/glass reactions, mechanism restrictions, cobweb movement, posture-sized glass depth, diagonal obstacle-jump geometry, and takeoff / landing / recovery.
- [x] Replace the old low-obstacle controller with a dedicated ballistic open-gap controller; measure the unsupported distance between actual support boundaries and accept only 2–9 blocks inclusive. Ordinary `Surface` routing is attempted first; a reachable detour takes priority over jumping.
- [x] Reject gaps under 2 blocks, over 9 blocks, obstructed head arcs, missing takeoff support and unsafe landing footprints in the planner; test exact 1 / 2 / 9 / 10 boundaries and reject ordinary solid obstacles in Forge GameTests.
- [x] Add a negative Forge GameTest where the landing center has support but the actual collision shape is narrower than the Hunter's full footprint; the planner must reject the landing.
- [x] Verify automatic obstacle-jump selection from ordinary HUNT ticks after repeated disconnected `Surface` routes (`hunterAutomaticallyStartsGapJumpDuringHunt`, isolated Forge server GameTest with a Survival mock player).
- [x] Add negative Forge GameTests for a blocked far-side landing approach and world-border crossings; reject both before launch.
- [x] Add a deterministic unloaded-chunk fixture; both head movement and ballistic clearance reject the remote path without force-loading it (`hunterRejectsUnloadedHeadTrajectory`).
- [ ] Verify the complete chase, takeoff, landing and recovery with a connected client.
- [x] Keep the existing procedural throw pose active for the whole airborne interval; release it only after descending block contact.
- [x] Verify Surface route topology from floor to wall and onto the ceiling while retaining the requested support face at every node (Forge GameTest #805).
- [x] Verify the live Hunter movement controller traverses floor → wall → ceiling in a Forge world test, retaining support contact and compact posture dimensions (Forge GameTest #426).
- [x] Replace the former merged body blocker with four separate solid head-region OBBs; preserve 19 independent region OBBs for damage-only hit detection and keep the root AABB as the broad-phase envelope for all regions.
- [x] Remove Forge `PartEntity` children and the multipart probe; keep the other 18 anatomical transforms as procedural model data only.
- [ ] In-game verify ordinary entity targeting, fluids, pushes and multiplayer tracking against the single head collider.
- [x] Add low-priority autonomous cave wandering when no prey exists; choose only reachable support-surface destinations, without fabricating a target or entering combat (Forge GameTest #615).
- [x] Abandon an exhausted unreachable idle-wander route and choose a fresh waypoint instead of retrying the same dead end forever (BehaviorCheck; CI #102).
- [x] Keep a valid prey committed during retreat, stare-down, and cover/listen states; allow reacquisition when that prey becomes invalid (BehaviorCheck; CI #102).
- [x] Lock a selected prey until it becomes invalid; open stalking no longer changes to a different visible/audible player during a routine scan.
- [x] Define profile-specific close-range spring behavior: calm cannot initiate the close spring before provocation; ordinary keeps the inherited close-range spring after its existing 12-tick / prior-stare gate; aggressive retains the visible-target 25-block / 10-tick escalation and 28-block early-hunt gate. `BehaviorRules.mayAttack` gates the shared spring path; `checkBehavior` covers calm's attack policy and aggressive thresholds.
- [x] Add a 130-degree primary and delayed 220-degree peripheral vision cone with mandatory block line-of-sight; separate the optional HnS suspicion meter from local fallback perception.
- [x] Add connected-cave acoustic routing for noise events, with separate movement / sprint / placement / digging ranges and no direct sound transmission through sealed solid walls. Forge GameTest #104 covers connected-corner versus sealed-divider propagation.
- [x] Add sparse targetless waypoint pauses with listening head/ear turns and occasional sniff cues; verify the deterministic pause policy in BehaviorCheck.
- [ ] In-game verify that targetless listening/sniffing pauses blend naturally with cave wandering and do not interrupt reacquisition.
- [x] Add a separate cave-wildlife prey path for adult villagers, cows, and sheep with support-frame vision, blocked-line rejection, reachable surface routing, committed selection, curious observation, and ordinary / aggressive LivingEntity bites. Keep player grabs and social memory separate; BehaviorCheck and three species-specific Forge GameTests cover the policy and damage path.
- [x] Keep calm (legacy profile ID 0), ordinary (ID 1), and aggressive (ID 2) on the same model / texture / animation renderer; differences are server-side behavior policy. Calm is provocation-gated, ordinary remains the compatibility baseline, and aggressive uses earlier escalation and rear-flank stalking. Live visual comparison of all three profiles remains open in the in-game verification list.
- [x] Add aggressive visible-stalk flank selection with uniform full-circle candidates, rear-facing scoring and at most three connected `Surface.find()` checks; discard candidates that are unreachable through cave geometry.
- [x] Hold the selected aggressive flank route for a bounded 160-tick window, replan when the visible prey moves more than three blocks, and only transition to the existing roar/hunt path after reaching the player's rear 120-degree sector. Lost visibility never refreshes the target position through walls.
- [x] Reuse the existing occlusion-aware `Corner` / `PEEK` system for aggressive micro-appearances: rear-biased corner selection, 6-9 tick preparation, 22-30 tick exposure, three-tick mutual eye-contact reaction, and a 28-tick retract/retry interval when unnoticed. Deterministic timing checks and Forge GameTests cover the route opening, sealed divider, full corner wall and eye-pocket clearance.
- [x] Add the dedicated behind-player freeze response after mutual eye contact; the six-tick transition is policy-tested and emits the existing throat-rattle sound as a separate positional cue.
- [ ] In-game verify the micro-appearance, freeze timing, throat-rattle playback and overlap with the following challenge in a live client.
- [x] Give the current 19 `AnatomyRegion` values independent OBBs; only the four head regions may collide with blocks. This fixed list is not the approved final model-part registry.
- [x] Restrict hard block collision to the four separate primary head-region OBBs and registered skull descendants; resolve direct player/projectile hits against all 19 primary regions, 15 facial components, 12 claws and registered procedural parts, and attach arrows to the struck part's local frame.

## 3. Refactor without losing the working creature

- [x] Split the monolithic `customServerAiStep` dispatch into explicit priority-action, blocked-window, strike, flee, missing-prey, evidence, and phase handlers without changing decision ownership or order (CI #469).
- [ ] Extract behavior-phase orchestration into a dedicated module outside `Hunter`.
- [ ] Separate perception / evidence, movement, combat, and interaction code.
- [x] Extract delayed player and wildlife visual recognition plus shared per-entity exposure history into `HunterPerception`; preserve existing sight ranges, profile thresholds, separate player/wildlife exposure windows, interruption resets and stale-record expiry with deterministic `BehaviorCheck` coverage.
- [x] Remove the obsolete Forge child-entity rig and the `MultipartProbe`; keep the production Hunter as one root entity with 19 primary region OBBs, 15 facial component hit shapes, 12 claw hit shapes and registered procedural parts, with head-only hard world collision.
- [x] Move renderer bootstrap and registration into a thin `VoraxClient` entry point; isolate the procedural entity renderer in `Skin.java`.
- [x] Extract solved mesh submission / clearance inclusion and eye-quad emission into `SkinMeshRenderer`; it consumes the current `Skin` matrix and buffer and owns no pose state.
- [x] Extract rigid skull / muzzle / bridge / jaw / teeth / fringe assembly into `SkinFaceRenderer`; it consumes the solved face gape and fall pose without owning gaze, IK, or clearance state.
- [x] Extract per-Hunter client pose/interpolation state and temporary render buffers into `SkinMotion`, separate from model drawing.
- [x] Extract the authored walk, chase, knuckle, support/contact, flinch and pulse curves into pure `SkinMotionCurves`; preserve the existing formulas and cyclic Catmull-Rom tables, with deterministic boundary and periodicity checks in `checkBehavior`.
- [x] Extract segment lengths, reach limiting, planar two-link geometry, clearance-aware elbow placement and wrist/forearm separation into `SkinKinematics`; add deterministic length and IK checks.
- [x] Extract per-frame sensory attention, gaze memory, head aim and neck response into `SkinAttention`; it mutates the existing `SkinMotion` state and does not own model or clearance state.
- [x] Extract passage folding/unfolding, landing recovery, bracing posture, slope adaptation and work-load pose state into `SkinPosture`; it consumes the renderer's existing `Clearance` samples.
- [ ] Split pose solving, model geometry, and visual clearance inside `Skin` into independently characterized modules.
- [x] Extract sound playback, selected-clip envelope, jaw aperture, and shout timing into `VoiceCueScheduler`; keep gait phase and contact sampling in `Stride`.
- [ ] Complete characterization coverage for the remaining perception, interaction, and renderer extraction paths before changing their algorithms.
- [ ] Keep public behavior stable during extraction unless a change is explicitly part of the design.

## 4. Raymond body simulation

- [x] Extract all 24 authored mesh dimensions into client-independent `AnatomyGeometry`; preserve exact texel-to-block conversion and zero-depth decorative planes across renderer and geometry code.
- [x] Generate client `ModelPart.Cube` meshes and shape lookup from the shared `AnatomyModelCatalog`; retain eye quads as an explicit non-cuboid render kind.
- [x] Define the current 19 stable `AnatomyRegion` keys and acyclic parent chains through the shared server-authored `AnatomyPose`.
- [x] Add 15 individually identified facial mesh hit shapes and 12 individually identified claw hit shapes from shared `AnatomyGeometry` / `AnatomyMeshCatalog` definitions; verify each component's geometry and pose in Forge GameTests.
- [x] Share the muzzle, bridge and jaw mesh transforms between `SkinFaceRenderer` and `AnatomyPose`; verify the jaw hitbox follows the full hinge angle across multiple gape values.
- [x] Add a server-authoritative procedural-part registry with parent transforms, register/update/remove, descendant cleanup, NBT encoding/decoding, synchronized pose snapshots, collision-safe IDs, and direct attachment to any canonical primary, face, or claw part.
- [x] Verify anatomical arrow attachment persistence, updated-part pose following, direction preservation and release after part removal with a Forge GameTest.
- [x] Merge primary regions, built-in rendered details, and runtime procedural parts into one immutable per-tick model-part graph. Ray picking, world bounds, swept anatomy, head-only sweeps and first-contact resolution use one part interface and parent traversal.
- [x] Centralize stable IDs, the nineteen primary region geometries and parent keys, all built-in detail geometries, and atlas UV origins in one client-independent `AnatomyModelCatalog`; make `AnatomyRegion`, `SkinMeshes`, and face/claw definitions consume those definitions.
- [x] Remove duplicated face/claw geometry and parent IDs from articulation recipes; derive both from the canonical model-part ID while retaining only animated offsets, rotations and render-layer flags.
- [x] Store the exact half-texel eye-quad UV centre in the canonical definition and use it in the client quad renderer.
- [x] Keep `Rig.Box` SAT extents and voxel-clearance extents identical, including the wrist-frame palm axis permutation and expanded jaw protection volume; verify both custom shapes in `checkBehavior`.
- [x] Add OBB narrow-phase math for current cuboid regions; verify rotated bounds and ray hits / misses.
- [x] Extract the shared six-direction `BodyFrame` coordinate system and use it for renderer orientation.
- [x] Add posture-dependent `BodyPose` rest anchors for torso, neck, and head, with broad-phase bounds and tests across all support faces and postures.
- [x] Add server-tick spring offsets driven by root movement, head/body heading difference, and major action state; synchronize local segment centers.
- [x] Extend the server pose driver with traveled-distance gait phase, independent head/body turn inertia, braking response, and landing / impact compression.
- [x] Interpolate and blend the synchronized torso/neck/head offsets over the existing procedural renderer without removing gait/contact animation.
- [x] Smooth posture-dependent torso, neck and head anchors across posture changes with bounded server-tick movement.
- [ ] Replace the coarse spring driver with support-surface contact constraints and a complete coupled body solver.
- [x] Extend the authoritative root-relative body pose from segment centers to bounded, root-relative segment rotation vectors and normalized quaternions; synchronize torso, neck and head orientations.
- [x] Add mass-weighted torso–neck and neck–head positional constraints with radial-velocity projection; run a 96-tick deterministic stress test across floor, wall, ceiling and south-facing support frames with attack, jump, landing, turns and changing contact masks.
- [x] Implement tick-based mass-weighted inertia from head to neck to torso, with separate response rates, damping, velocity limits and segment displacement bounds.
- [ ] Validate head/neck/torso spring coupling against the in-game procedural rig across attack, braking, jumps, wall/ceiling transitions and tight tunnels.
- [x] Sample four server-side hand / foot support rays from the exact oriented IK pad support surfaces on floor, wall and ceiling; feed only verified sturdy-face contacts and their measured extension into the pose solver. `checkBodySupportUsesSolvedAppendages` verifies oriented support points and gait movement; CI #619 passed.
- [x] Rebase segment spring displacements and velocities through world space when the support normal changes; test floor/wall/ceiling vector preservation and floor-to-wall continuity.
- [ ] In-game verify server support probes during floor, wall, ceiling, tunnel, stair, bracing and jump transitions.
- [x] Feed posture, yaw, root acceleration / braking, jumps, landings and strike impacts into the same server simulation.
- [x] Interpolate server-authored segment orientations with normalized quaternion slerp and apply them around torso, neck and head pivots while preserving client clearance fitting and procedural limb contacts.
- [x] Preserve the last perceived head yaw/pitch after GAZE is cleared; continue bounded independent head searches around the remembered bearing (BehaviorCheck).
- [ ] In-game verify that head direction remains natural after sight breaks and during targetless autonomous wandering.
- [x] Decide the head-first turning response: keep the head-led look at up to 33 degrees per tick while root yaw follows 52% of remaining angle (capped at 13 degrees in STALK / 26 degrees otherwise). `BehaviorRules` owns the pure turning policy and `checkBehavior` verifies caps, response, symmetry and wrap-boundary behavior. Live visual calibration remains tracked separately.
- [x] Add a server-authoritative `AnatomyPose` for the current 19 primary mesh regions; limb positions use shared deterministic two-bone IK and the jaw uses the synchronized hinge.
- [ ] Replace the fixed primary-region authoring enum and explicit face/claw catalogues with the renderer-owned lifecycle. Adding/removing a rendered or procedural part must register/unregister the exact geometry and transform in the authoritative graph automatically.
- [x] Replace the 19-primary-region damage router with nearest-part anatomical ray resolution for direct player melee and projectiles; the root remains the sole damage entity.
- [ ] In a live dedicated-server/client world verify ordinary entity targeting, actual `Player.attack` selection against the head OBB, tracking across chunk changes, and fluid / push behavior.
- [ ] Visually calibrate segment rotation composition during wall/ceiling transitions, tight tunnels, attack poses and clearance fallback.
- [ ] Keep the model anatomically connected at extreme poses and in narrow tunnels.

## 5. Single head collider and direct-hit validation

- [x] Replace the body-sized / multipart world blocker with four independent head-region OBBs; keep 19 per-region damage OBBs on one root entity.
- [x] Keep the vanilla root AABB as a non-authoritative service envelope, expand culling/pick bounds to include solved anatomy, and disable vanilla full-body block collision; perform terrain movement with swept head-region OBBs only.
- [x] Validate direct player-melee and projectile hits against nearest registered anatomical part geometry with block occlusion. Neck, torso, arms and legs are valid soft damage targets but never hard world blockers. `hunterResolvesServerPlayerMeleeAgainstAnatomy` exercises a real server `DamageSource.playerAttack`, checks health loss and the exact nearest part ID, then verifies that a solid occluder rejects the follow-up hit (CI #660). The networked client-side `Player.attack` path remains separately open.
- [ ] Verify ordinary targeting, fluid behavior, entity pushes, tracking and multiplayer in a live dedicated client/server world.
The earlier multipart prototype was superseded and removed. Current verification covers one root entity, 19 primary region OBBs, 15 facial components, 12 claws, dynamic procedural-part registration, head-only hard world collision, anatomy-aware culling/pick bounds, and custom swept collision. Connected-client targeting and tracking remain open as listed above.

- [ ] Validate client ray selection and the full networked `Player.attack` path on a real remote client.
- [x] Keep one root damage entity with 19 independent anatomical region hitboxes; restrict hard block collision to the four separate head regions and keep the soft body non-blocking.
- [x] Keep soft neck and torso constraints from becoming rigid blockers for players or navigation. The vanilla root is non-collidable/non-pushable; movement and posture fit use head OBBs only. `hunterWorldColliderIgnoresSoftTorso` and the paired soft-body/head-obstacle posture assertions pass in Forge GameTests.
- [ ] Test every posture, turn, wall contact, ceiling contact, and transition.

## 6. Open-gap jump

- [x] Detect an actual unsupported floor interval directly between Raymond and the committed destination; binary-search the support boundaries along the intended travel line.
- [x] Measure the physical gap from the takeoff support boundary to the opposite landing support boundary, not distance to an obstacle or the near edge.
- [x] Jump only when the measured open gap is 2–9 blocks wide inclusive and ordinary surface navigation cannot cross that same interval. `Hunter.walk` attempts the jump only after ordinary `Surface` routing is disconnected and blocked for repeated planning attempts.
- [x] Keep the maneuver separate from combat pounce and reject ordinary obstacles; verify 1 / 2 / 9 / 10 block widths and solid-obstacle rejection in Forge GameTests.
- [x] Require supported takeoff, a landing footprint sampled across the current entity width, and a swept head-geometry path that rejects blocks, fluids, unloaded chunks and world-border violations. Runtime registered head colliders now participate in the same movement and ballistic clearance snapshot.
- [x] Keep gap crossing non-damaging and landing-driven; retain the procedural throw pose until actual support contact.
- [x] Reject a landing platform whose center is supported but whose real collision shape does not cover the full Hunter footprint; Forge GameTest verifies the undersized cactus surface is rejected.
- [x] Verify automatic ballistic jump selection during ordinary HUNT navigation after repeated `Surface` route failures (`hunterAutomaticallyStartsGapJumpDuringHunt`, Survival mock player, isolated server GameTest batch). This proves the server AI transition, not a connected-client chase.
- [x] Add negative Forge GameTests for a blocked far-side landing approach and world-border crossings; CI #612 passed both rejection scenarios.
- [x] Add a deterministic unloaded-chunk fixture; `hunterRejectsUnloadedHeadTrajectory` verifies that head movement and ballistic clearance fail closed without force-loading the remote chunk.

## 7. Audio and presentation

- [x] Trace every sound cue to its gameplay emitter. `checkSoundTiming` maps `Vorax` registration aliases to actual sound IDs (including `CRACK` → `blow`) and verifies gameplay-source references for all 23 sound events; CI #654 passed.
- [x] Validate each packaged voice OGG against its 20 Hz jaw envelope: all 31 voice clips match within one tick, and four non-vocal effects correctly have no envelope (CI #791 / #805).
- [x] Normalize Minecraft sound resource paths before jaw-envelope lookup, and verify bare, sounds/clip and packaged .ogg paths resolve to the same envelope (CI #102).
- [ ] Verify perceived playback direction, attack-impact alignment, cue overlap, client tick offset, volume and distance attenuation in a live client and multiplayer session.
- [ ] Design a smaller event vocabulary for breathing, movement, warning, pursuit, impact, attack, and death.
- [ ] Remove redundant events only after updating subtitles, jaw envelopes, and verification.
- [ ] Resolve redistribution rights for all bundled recordings or replace clips that cannot be cleared.
- [ ] Validate levels, overlap, cooldowns, distance attenuation, and multiplayer playback.
- [x] Keep camera tremor and other accessibility-sensitive presentation configurable. `Tremor.apply` scales voice/impact shake by Minecraft `screenEffectScale` and exits when it is zero; debris also honors `ParticleStatus` including minimal/decreased settings.

## 8. Identity and release migration

- [ ] Decide the final display name and mod identity.
- [ ] Plan migration for entity IDs, resource locations, translation keys, sound event IDs, data/resource directories, configuration file and UI names, commands (`/vorax` and the legacy `/maw` alias), saved entities, and existing worlds.
- [ ] Include Gradle `rootProject.name`, Maven `group`, archive name, mod metadata, package namespace, and integrations in the same identity migration plan.
- [ ] Keep compatibility aliases or explicit data migration for existing worlds and server configurations.
- [x] Add a Windows / JDK 17 CI workflow for the Forge 1.20.1 port build and verification tasks.
- [ ] Record a successful run on the final post-migration commit.
- [ ] Publish asset provenance and contribution rules before accepting redistributed media.
- [ ] Produce a release only after server, client, single-player, and multiplayer checks pass.

## Definition of done

A feature is not complete merely because its code exists or the JAR builds. It needs a defined owner, server/client boundaries, failure behavior, automated coverage where practical, and a reproducible in-game check. A feature that is not tested in the game must be marked as unverified. Implementation, compilation, automated verification, in-game verification, and owner acceptance are separate states; do not infer a later state from an earlier one.
