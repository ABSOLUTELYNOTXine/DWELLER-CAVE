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
- [ ] Verify the complete Hunter movement controller traverses that route in-world without losing contact, snapping its body frame or wedging its root collider. Surface GameTests cover route topology, not actual locomotion.
- [ ] Replace the posture-sized axis-aligned root AABB with the agreed head-only world-collision and articulated-body solution; the current root box does not rotate with the wall/ceiling support frame.
- [x] Add low-priority autonomous cave wandering when no prey exists; choose only reachable support-surface destinations, without fabricating a target or entering combat (Forge GameTest #615).
- [x] Abandon an exhausted unreachable idle-wander route and choose a fresh waypoint instead of retrying the same dead end forever (BehaviorCheck; CI #102).
- [x] Keep a valid prey committed during retreat, stare-down, and cover/listen states; allow reacquisition when that prey becomes invalid (BehaviorCheck; CI #102).
- [x] Lock a selected prey until it becomes invalid; open stalking no longer changes to a different visible/audible player during a routine scan.
- [ ] Decide how close-range spring-pounce overrides the watch timer for ordinary individuals and whether aggressive escalation should retain its 25-block / 10-tick trigger.
- [x] Add a 130-degree primary and delayed 220-degree peripheral vision cone with mandatory block line-of-sight; separate the optional HnS suspicion meter from local fallback perception.
- [x] Add connected-cave acoustic routing for noise events, with separate movement / sprint / placement / digging ranges and no direct sound transmission through sealed solid walls. Forge GameTest #104 covers connected-corner versus sealed-divider propagation.
- [x] Add sparse targetless waypoint pauses with listening head/ear turns and occasional sniff cues; verify the deterministic pause policy in BehaviorCheck.
- [ ] In-game verify that targetless listening/sniffing pauses blend naturally with cave wandering and do not interrupt reacquisition.
- [ ] Generalize prey selection and combat response to villagers, cows, and sheep while guarding player-only grabs and social memory.
- [ ] Finalize calm (legacy profile ID 0), ordinary (ID 1), and aggressive (ID 2) behavior with identical appearance and animation.
- [x] Add aggressive visible-stalk flank selection with uniform full-circle candidates, rear-facing scoring and at most three connected `Surface.find()` checks; discard candidates that are unreachable through cave geometry.
- [x] Hold the selected aggressive flank route for a bounded 160-tick window, replan when the visible prey moves more than three blocks, and only transition to the existing roar/hunt path after reaching the player's rear 120-degree sector. Lost visibility never refreshes the target position through walls.
- [x] Reuse the existing occlusion-aware `Corner` / `PEEK` system for aggressive micro-appearances: rear-biased corner selection, 6-9 tick preparation, 22-30 tick exposure, three-tick mutual eye-contact reaction, and a 28-tick retract/retry interval when unnoticed. Deterministic timing checks and Forge GameTests cover the route opening, sealed divider, full corner wall and eye-pocket clearance.
- [ ] Add a dedicated behind-player freeze/twitch decision and the separate freeze sound; the current noticed-peek response reuses the existing roar cue. Verify the micro-appearance and timing visually in a live client.
- [ ] Add damage-only anatomical hit volumes and arrow embedding that follows the struck part without changing block collision or movement physics.

## 3. Refactor without losing the working creature

- [ ] Extract behavior-phase orchestration from `Hunter`.
- [ ] Separate perception / evidence, movement, combat, and interaction code.
- [ ] Split renderer setup, pose solving, model geometry, and visual clearance out of `VoraxClient`.
- [ ] Separate audio cue scheduling from gait/contact tracking.
- [ ] Add characterization tests before changing algorithms.
- [ ] Keep public behavior stable during extraction unless a change is explicitly part of the design.

## 4. Raymond body simulation

- [x] Extract all 23 authored mesh dimensions into client-independent `AnatomyGeometry`; preserve exact texel-to-block conversion and zero-depth decorative planes across renderer and geometry code.
- [x] Define 19 stable `AnatomyRegion` keys and acyclic parent chains for torso, waist, neck/skull assembly, and both arm / leg chains; verify key round-trips and bilateral identity in `checkBehavior`. This is metadata, not live hitboxes.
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
- [x] Add an immutable shared `AnatomyPose` snapshot for the currently solved TORSO / NECK / SKULL anchors. Client interpolation and production Hunter multipart placement consume the same anchors; oriented bounds, point tests and nearest-region segment ray queries are exposed and verified by `checkBehavior` and Forge GameTests.
- [ ] Extend `AnatomyPose` to all independently rendered meshes using actual procedural IK, gaze, jaw, and clearance transforms, then route live client selection and server damage validation through the complete shared snapshot. The current three broad PartEntity regions are still proxies.
- [ ] Visually calibrate segment rotation composition during wall/ceiling transitions, tight tunnels, attack poses and clearance fallback.
- [ ] Keep the model anatomically connected at extreme poses and in narrow tunnels.

## 5. Collision and regional damage

- [ ] Define the logical root anchor, head-only world collider, and damage hit regions as separate systems.
- [ ] Prove whether a custom head sweep with a non-blocking root can preserve entity tracking, movement, fluids, and multiplayer behavior.
- [x] Audit Forge 1.20.x `IForgeEntity` / `PartEntity`, server/client part registration, level AABB queries, and player attack redirection.
- [x] Verify at runtime that `ServerboundInteractPacket#getTarget(...)` resolves serialized HEAD, NECK, and TORSO child IDs to the exact `PartEntity` in the pinned Forge 47.4.28 runtime (packet round-trip Forge GameTest; CI #75 shows the completion marker).
- [x] Add a separate summonable `MultipartProbe` with cached HEAD, NECK, and TORSO parts, no independent save/spawn packet, and parent NBT hit markers.
- [x] Add a Forge GameTest for server-side multipart child-ID registration, AABB lookup, exactly-once parent damage delegation, and child removal.
- [x] Make CI reject GameTest bootstrap failures and require an explicit completion marker before publishing an artifact (verified by successful marker-gated CI #75).
- [ ] In a live world verify add/remove, tracking, child IDs, AABB selection, and exactly-once parent damage on a dedicated server/client.
- [x] Add an initial three-region HEAD / NECK / TORSO PartEntity prototype to `Hunter`, driven by server-authored BodyPose anchors; Forge GameTest verifies registration, pose following, packet lookup and exactly-once damage delegation.
- [x] Apply torso-to-neck and parent-to-child torso-plus-neck rotations to the head pivot; share the transform order with the procedural renderer and verify it with deterministic pivot-distance tests.
- [ ] Replace the three broad proxy boxes with accurate hit volumes for every independently rendered anatomical model part. The current three PartEntity children are still broad, axis-aligned proxy regions. The proxy regions are an integration prototype, not accepted final hitboxes.
- [ ] Extract a shared server-authoritative AnatomyPose / transform representation used by both renderer and hit selection; do not add sample boxes by eye or derive authoritative hit regions from client-only IK.
- [ ] Cover skull, muzzle, bridge, jaw, torso, waist, both upper arms, forearms, palms, thighs, shins and feet with the same part transforms used to render those meshes; explicitly assign tiny decorative planes and teeth to their parent volume where appropriate.
- [ ] Add transformed narrow-phase hit tests after broad-phase PartEntity selection, preserving the anatomical part identity and damage routing.
- [ ] Verify child parts do not affect block collision, entity pushing, navigation, or independent world saving.
- [ ] Validate player attack rays / hit selection on the server.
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
