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
- [ ] In-game verify the actual Hunter jump start, swept movement, landing and recovery from stalking, hunting and retreat states without combat damage.
- [x] Add cautious familiar-shelter door breaking for curious individuals.
- [x] Use the same staged mining path for closed wooden doors instead of a one-tick shoulder shortcut.
- [x] Open wooden trapdoors and fence gates without breaking them; preserve iron/redstone restrictions.
- [x] Slow movement through obstructing cobwebs rather than destroying them.
- [ ] In-game verify door momentum and upper/lower-half memory, remembered door persistence, curious door inspection, curious-phase trapdoor/gate/glass reactions, mechanism restrictions, cobweb movement, posture-sized glass depth, diagonal obstacle-jump geometry, and takeoff / landing / recovery.
- [x] Add a dedicated obstacle-jump planner separate from combat pounce.
- [x] Verify the one-block obstacle arc, landing-side support and every swept collision segment (Forge GameTest #791).
- [x] Verify Surface route topology from floor to wall and onto the ceiling while retaining the requested support face at every node (Forge GameTest #805).
- [x] Verify the live Hunter movement controller traverses floor → wall → ceiling in a Forge world test, retaining support contact and compact posture dimensions (Forge GameTest #426).
- [x] Use the solved SKULL / MUZZLE / BRIDGE OBB sweep as the server-authoritative block-clearance test during `Hunter.travel`; preserve the safe movement prefix and restore the root's prior physics state (Forge GameTest #415).
- [ ] Finish separating the remaining posture-sized vanilla root AABB from every non-travel collision/query path; validate entity tracking, fluid behavior, pushes and multiplayer before claiming a globally head-only root.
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
- [x] Add server-authored oriented damage volumes for all 19 independently selectable anatomical regions; keep damage-region geometry separate from the hard block collider (CI #426).
- [x] Attach accepted vanilla arrows to the selected `AnatomyPose` region with persisted local offset/direction and synchronized client transforms; Forge GameTest #449 verifies NBT reconstruction, pose-following, direction preservation and release on parent removal.

## 3. Refactor without losing the working creature

- [ ] Extract behavior-phase orchestration from `Hunter`.
- [ ] Separate perception / evidence, movement, combat, and interaction code.
- [x] Extract the Forge `HunterPart` child into its own type while preserving the 19-region order, non-physical behavior and parent damage routing (Forge GameTest #449 / next CI).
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
- [ ] Add characterization tests before changing algorithms.
- [ ] Keep public behavior stable during extraction unless a change is explicitly part of the design.

## 4. Raymond body simulation

- [x] Extract all 23 authored mesh dimensions into client-independent `AnatomyGeometry`; preserve exact texel-to-block conversion and zero-depth decorative planes across renderer and geometry code.
- [x] Move UV-bearing `ModelPart.Cube` definitions, the shape-to-mesh registry, and eye/socket texel constants into `SkinMeshes`; keep `Skin` focused on pose and submission.
- [x] Define 19 stable `AnatomyRegion` keys and acyclic parent chains for torso, waist, neck/skull assembly, and both arm / leg chains; resolve all 19 through the shared server-authored `AnatomyPose`, cached production `PartEntity` children and oriented narrow-phase damage selection. The root collision and live remote-client selection limits remain listed separately.
- [x] Keep `Rig.Box` SAT extents and voxel-clearance extents identical, including the wrist-frame palm axis permutation and expanded jaw protection volume; verify both custom shapes in `checkBehavior`.
- [x] Add shared oriented-mesh AABB, point-containment, finite-segment intersection, and earliest segment-hit fraction math from `AnatomyGeometry.Shape`; verify rotated broad bounds and narrow-phase hits / misses.
- [x] Extract the shared six-direction `BodyFrame` coordinate system and use it for renderer orientation.
- [x] Add posture-dependent `BodyPose` rest anchors for torso, neck, and head, with broad-phase bounds and tests across all support faces and postures.
- [x] Add server-tick spring offsets driven by root movement, head/body heading difference, and major action state; synchronize local segment centers.
- [x] Extend the server pose driver with traveled-distance gait phase, independent head/body turn inertia, braking response, and landing / impact compression.
- [x] Interpolate and blend the synchronized torso/neck/head offsets over the existing procedural renderer without removing gait/contact animation.
- [x] Smooth posture-dependent torso, neck and head anchors across posture changes with bounded server-tick movement.
- [ ] Replace the coarse spring driver with support-surface contact constraints and a complete coupled body solver.
- [x] Extend the authoritative root-relative body pose from segment centers to bounded, root-relative segment rotation vectors and normalized quaternions; synchronize torso, neck and head orientations.
- [x] Implement tick-based mass-weighted inertia from head to neck to torso, with separate response rates, damping, velocity limits and segment displacement bounds.
- [ ] Validate head/neck/torso spring coupling against the in-game procedural rig across attack, braking, jumps, wall/ceiling transitions and tight tunnels.
- [x] Sample four server-side hand / foot support rays against sturdy collision faces on floor, wall and ceiling surfaces; feed contact imbalance into the pose solver.
- [x] Rebase segment spring displacements and velocities through world space when the support normal changes; test floor/wall/ceiling vector preservation and floor-to-wall continuity.
- [ ] In-game verify server support probes during floor, wall, ceiling, tunnel, stair, bracing and jump transitions.
- [x] Feed posture, yaw, root acceleration / braking, jumps, landings and strike impacts into the same server simulation.
- [x] Interpolate server-authored segment orientations with normalized quaternion slerp and apply them around torso, neck and head pivots while preserving client clearance fitting and procedural limb contacts.
- [x] Preserve the last perceived head yaw/pitch after GAZE is cleared; continue bounded independent head searches around the remembered bearing (BehaviorCheck).
- [ ] In-game verify that head direction remains natural after sight breaks and during targetless autonomous wandering.
- [ ] Decide the head-first turning response: current root yaw follows 52% of the remaining angle per tick (capped at 13 degrees in STALK / 26 degrees otherwise), while the head can add render-time motion.
- [x] Add a server-authoritative `AnatomyPose` for all 19 primary mesh regions: WAIST, TORSO, NECK, SKULL, MUZZLE, BRIDGE, JAW, and both arms / legs. Limb positions use shared deterministic two-bone IK; JAW uses the synchronized server spring and the renderer's two-stage hinge transform.
- [x] Drive the 19 production `HunterPart` broad-phase children and the server's oriented OBB narrow-phase ray selection from the same `AnatomyPose`; verify region identity, packet target lookup for representative regions, and exactly-once parent damage delegation (Forge GameTest #415).
- [x] Extract and test the server player-melee region resolver: eye ray, `ENTITY_REACH`, creative reach bonus, nearest OBB and block line-of-sight all feed the same selection path used by `hurtFromPart` (Forge GameTest #412).
- [ ] Add a real networked client-side ray-selection and `Player.attack` integration test; current Forge tests verify the shared resolver and packet target object locally, not a full connected client/server attack.
- [ ] Visually calibrate segment rotation composition during wall/ceiling transitions, tight tunnels, attack poses and clearance fallback.
- [ ] Keep the model anatomically connected at extreme poses and in narrow tunnels.

## 5. Collision and regional damage

- [x] Separate the logical Hunter root, the hard head block sweep, and the independently selectable anatomical damage regions. The hard sweep uses SKULL / MUZZLE / BRIDGE; the moving JAW is a damage region, not a hard blocker, because its articulated OBB overlaps the soft torso envelope in normal poses.
- [x] Use the swept head OBB path for the server movement step while the root is moved only through the validated safe prefix (Forge GameTest #415).
- [ ] Prove that the remaining vanilla root-AABB consumers, entity tracking, fluids and multiplayer behavior remain correct on a dedicated client/server world.
- [x] Audit Forge 1.20.x `IForgeEntity` / `PartEntity`, server/client part registration, level AABB queries, and player attack redirection.
- [x] Verify at runtime that `ServerboundInteractPacket#getTarget(...)` resolves serialized HEAD, NECK, and TORSO child IDs to the exact `PartEntity` in the pinned Forge 47.4.28 runtime (packet round-trip Forge GameTest; CI #75 shows the completion marker).
- [x] Add a separate summonable `MultipartProbe` with cached HEAD, NECK, and TORSO parts, no independent save/spawn packet, and parent NBT hit markers.
- [x] Add a Forge GameTest for server-side multipart child-ID registration, AABB lookup, exactly-once parent damage delegation, and child removal.
- [x] Make CI reject GameTest bootstrap failures and require an explicit completion marker before publishing an artifact (verified by successful marker-gated CI #75).
- [x] Verify server-side child registration, unique IDs, level lookup, culling coverage, AABB broad phase, representative `ServerboundInteractPacket` target round-trips and exactly-once parent damage for HEAD / NECK / TORSO / JAW (Forge GameTest #415).
- [ ] In a live dedicated-server/client world verify client tracking start/stop, remote ray selection, add/remove across chunk unloads and exactly-once parent damage over the real network.
- [x] Expand `Hunter` from the initial HEAD / NECK / TORSO prototype to 19 cached `PartEntity` children, retaining the existing first 18 ordinals and appending JAW; all child IDs are distinct, registered, and resolvable in the server level (Forge GameTest #415).
- [x] Use the same immutable server-authored `AnatomyPose` for all 19 visible primary mesh regions and the part placement / OBB narrow phase; no by-eye sample boxes or client-only IK are used as authoritative hit transforms.
- [x] Cover skull, muzzle, bridge, jaw, torso, waist, both upper arms, forearms, palms, thighs, shins and feet with individual oriented bounds and transformed narrow-phase tests; decorative teeth and planes remain assigned to their parent mesh.
- [x] Route the nearest anatomical OBB result through the server melee resolver and parent damage record while keeping the separate JAW region damage-only rather than part of the hard world collider.
- [ ] Validate the complete real client ray-selection and connected `Player.attack` path on a dedicated server/client; local GameTests do not emulate a live Netty connection.
- [ ] Verify child parts do not affect block collision, entity pushing, navigation, or independent world saving.
- [x] Validate server player melee rays against reach, creative bonus, nearest oriented region and block line-of-sight through the production resolver used by `hurtFromPart` (Forge GameTest #412 / #426).
- [ ] Validate client ray selection and the full networked `Player.attack` path on a real remote client.
- [ ] Preserve normal entity targeting while allowing intended body regions to be selected.
- [ ] Keep soft neck and torso constraints from becoming rigid blockers for players or navigation.
- [ ] Test every posture, turn, wall contact, ceiling contact, and transition.

## 6. Obstacle-clearing jump

- [x] Detect when repeated incomplete surface-route searches are blocked by a finite obstacle.
- [x] Classify the obstacle by collision height, width, direction, landing surface, and approach clearance.
- [x] Search nearby support-surface cells for a reachable landing beyond the obstruction.
- [x] Validate the staged takeoff, swept tucked-body volume, world border, loaded chunks, fluids, and final support.
- [x] Commit only after the complete candidate arc passes validation.
- [x] Add cooldown, failure recovery, and route replanning.
- [x] Keep this maneuver separate from attack pounce and elevated drop-leap behavior.
- [x] Validate head/neck clearance on both combat spring and elevated drop-leap trajectories.

## 7. Audio and presentation

- [ ] Trace every sound cue to its gameplay emitter.
- [x] Validate each packaged voice OGG against its 20 Hz jaw envelope: all 31 voice clips match within one tick, and four non-vocal effects correctly have no envelope (CI #791 / #805).
- [x] Normalize Minecraft sound resource paths before jaw-envelope lookup, and verify bare, sounds/clip and packaged .ogg paths resolve to the same envelope (CI #102).
- [ ] Verify perceived playback direction, attack-impact alignment, cue overlap, client tick offset, volume and distance attenuation in a live client and multiplayer session.
- [ ] Design a smaller event vocabulary for breathing, movement, warning, pursuit, impact, attack, and death.
- [ ] Remove redundant events only after updating subtitles, jaw envelopes, and verification.
- [ ] Resolve redistribution rights for all bundled recordings or replace clips that cannot be cleared.
- [ ] Validate levels, overlap, cooldowns, distance attenuation, and multiplayer playback.
- [ ] Keep camera tremor and other accessibility-sensitive presentation configurable.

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

A feature is not complete merely because its code exists or the JAR builds. It needs a defined owner, server/client boundaries, failure behavior, automated coverage where practical, and a reproducible in-game check. A feature that is not tested in the game must be marked as unverified.
