# Architecture audit

## Audit scope

This document describes the code that was moved into this repository from the earlier Vorax project. It records what the code currently does, what should be preserved, and where the new Raymond design requires additional systems.

The audit is source-based and describes the imported NeoForge 1.21.1 code before the active Forge port. The current working branch targets Forge 47.4.28 / Minecraft 1.20.1 / JDK 17; loader-specific API notes below are historical leads and must be rechecked against that target. A passing port build is not live-game verification.

## Runtime baseline

- Minecraft Java Edition 1.21.1.
- NeoForge 21.1; the development build is pinned to 21.1.268.
- JDK 21.
- Gradle project name: `vorax`.
- Mod ID: `vorax`.
- Main predator entity: `vorax:vorax`, implemented by `Hunter`.
- Remains entity: `vorax:remains`, implemented by `Remains`.
- Main Java package: `io.github.lexlavelock.vorax`.

The repository name and planned creature identity are now DWELLER-CAVE / Raymond, but the runtime namespace remains Vorax. This is a compatibility decision, not an endorsement of the legacy name. A later rename must include a save/config/resource migration plan.

## System map

### Bootstrap and registration

**`Vorax.java`**

Registers the entity types, sound events, stun effect, server configuration, entity attributes, and NeoForge event listeners. The predator is currently registered with a base size of 0.90 × 2.94 blocks, an eye height of 2.44, and the `vorax:vorax` resource location.

The class also centralizes the server configuration values used by encounter timing, spawning, route-search budget, barricade breaking, grabs, zombie feeding, and optional ragdoll integration.

### Server-side AI and entity state

**`Hunter.java`**

This is the primary server-side entity and the largest logic concentration in the project. It contains:

**Single physical head collider**

The active Forge port keeps Raymond as one root entity and exposes no `PartEntity` children. `AnatomyPose` resolves 19 primary region OBBs, 15 built-in facial component hit shapes, 12 claw hit shapes, and registered procedural parts. Exact player melee/projectile queries resolve the nearest intersected part geometry. The ordinary root AABB is a non-authoritative engine envelope; culling and pick bounds expand to cover the full solved anatomy. Hard block sweeps use only the four primary head-region OBBs (`SKULL`, `MUZZLE`, `BRIDGE`, `JAW`) plus explicitly registered skull-descendant procedural colliders. Neck, torso, waist, limbs, facial details and claws remain soft and never block terrain.

- encounter and behavior state;
- target validation and target selection;
- awareness and perception decisions;
- route planning and route consumption;
- custom movement and posture transitions;
- attacks, grabs, feeding, block interaction, and recovery;
- synchronized entity data used by the client renderer.

The high-level phase machine includes `STALK`, `ROAR`, `HUNT`, `BANK`, `FLEE`, `STANDOFF`, and `RETREAT`. A separate action state describes what the body is doing during a phase, such as striking, holding, releasing, sniffing, listening, coiling, leaping, landing, biting, or feeding.

`customServerAiStep()` is the main orchestration point. The current implementation is custom-driven rather than a conventional collection of registered vanilla navigation goals. The entity should therefore not be converted to ordinary `GroundPathNavigation` as a quick cleanup: that would discard behavior and assumptions embedded in the existing route and movement code.

### Perception and encounter lifecycle

**`Awareness.java`**

Calculates how strongly a player is perceived. It feeds the entity's decisions about whether the player is recognized and how the encounter should advance.

**`Encounter.java`**

Owns world-level encounter tracking: spawn/warning lifecycle, player activity evidence, trails, noise and scent records, and related event hooks. It is separate from the per-entity movement and animation code and should remain a distinct boundary.

**`Corner.java`**

Selects cover and corner positions for stalking. It is a behavior helper, not the main route graph.

**`Forage.java`**

Handles the opening roam / zombie-foraging behavior. It should remain a separate behavior module rather than being folded into the main entity tick.

### Navigation and movement

**`Surface.java`**

Implements a custom A*-like graph over supported cells. A node has a block position and an attachment face, allowing routes across floors, walls, and ceilings. It also handles transitions around vertical lips and uses a bounded search budget.

This is a valuable part of the inherited design. It is not equivalent to ordinary ground navigation, because the creature can use non-floor support surfaces.

The inherited implementation keyed route costs only by `BlockPos` even though each search node also carried an attachment face. This allowed floor, wall, and roof states at the same coordinates to compete for one stored cost. The active Forge 1.20.1 port now uses `Surface.StateCosts`: a primitive map keyed by packed block position, with a six-slot cost array indexed by attachment face. This avoids allocating a separate key object for every node while keeping each support state independent. `checkBehavior` verifies all six slots, independent positions, and updates to one face without overwriting another. In-game characterization of floor-to-wall-to-roof routes is still required.

**`Hunter.walk(...)` and `Hunter.travel(...)`**

The entity consumes `Surface.Route` steps, checks immediate support and clearance, manages posture, and performs custom movement. This movement path is not a thin wrapper around vanilla navigation. All movement-side anatomy collision calls use `Hunter.anatomyPose()`, which merges the server-authored body pose with registered procedural parts; retreat, diagonal stride continuation, fluid checks and ballistic-jump sweeps must not bypass that merged snapshot. Changes to this path need tests for floors, wall transitions, ceiling traversal, stair lips, corners, narrow passages, and server tick stability.

**`Pounce.java` and `ObstacleJump.java`**

`Pounce` remains responsible for combat lunges and selected elevated drops. `ObstacleJump` is a separate non-combat ballistic controller for a true open floor gap measured between physical takeoff and far-side landing support boundaries. It accepts only a strict 2–9 block unsupported interval, and is considered only after repeated failure of ordinary `Surface` routing so a reachable detour remains preferred. It validates the full body-width landing footprint and the swept head path, including registered procedural head colliders, then integrates the arc under gravity. The throw action has no flight-time exit: it remains active until the controller detects actual block support while descending. The existing procedural throw pose stays locked through flight and starts its recovery only after the synchronized LAND action.

### Client rendering, body geometry, and motion

**`VoraxClient.java`**

Owns client initialization, renderer registration, camera event wiring, and client effect setup. It is intentionally a small bootstrap rather than a renderer implementation.

**`Skin.java`**

Owns the procedural Hunter renderer, pose interpolation, articulated model fitting, and visual clearance. It reads a separate `SkinMotion` instance for each Hunter, uses `SkinMeshes` for UV-bearing model cubes, samples pure gait / reaction data from `SkinMotionCurves`, and delegates solved mesh submission to `SkinMeshRenderer`. Pose orchestration and visual clearance remain the next extraction targets.

**`SkinMeshes.java`**

Owns the immutable client UV mesh definitions and maps each shared `AnatomyGeometry.Shape` to its atlas cube. It contains no pose, IK, or collision decisions.

**`SkinMeshRenderer.java`**

Submits the current solved `Skin` mesh transforms, adds measured mesh bounds to the shared clearance object, and emits eye quads. It owns no pose state and does not perform IK or collision decisions.

**`SkinPosture.java`**

Updates passage entry/exit folding, floor-crawl recovery, bracing and lip emergence, landing recovery, slope compensation and temporary work posture. It mutates `SkinMotion` while consuming the renderer's existing `Clearance`; it does not own geometry or a separate collision model.

**`SkinAttention.java`**

Advances per-frame sensory attention, selected-player gaze, remembered search direction, head aim and neck response. It mutates the existing per-Hunter `SkinMotion` state but does not own model geometry, IK or clearance.

**`SkinFaceRenderer.java`**

Builds the skull, muzzle, bridge, jaw, teeth, fringe and tuft from the face pose already solved by `Skin`. The muzzle, bridge and jaw use the same component transforms consumed by `AnatomyPose`, including the full jaw hinge rotation. It does not calculate gaze, choose a jaw angle, or own clearance; all part submission still flows through `SkinMeshRenderer`.

**`SkinKinematics.java`**

Owns texel-derived segment lengths, reach clamping, planar two-link geometry, clearance-aware elbow candidate selection, and oriented wrist / forearm separation. The clearance-aware operation receives the existing `Clearance` instance; it does not create another collision frame. Deterministic checks cover segment lengths, reach direction, link lengths and OBB separation.

**`SkinMotionCurves.java`**

Stores the authored walk, chase and knuckle Catmull-Rom paths together with pure support, contact, pulse and flinch functions. It has no entity or render state; `checkBehavior` verifies curve bounds, cycle wrapping and endpoint behavior.

**`SkinMotion.java`**

Owns the per-Hunter client presentation state: synchronized pose offsets, appendage snapshots, gaze/head-search state, gait reference, and temporary render geometry buffers. It contains no renderer calls.

**`HeadMotion.java`**

Provides a damped spring-like response for head motion. It is a useful mathematical building block for the requested body inertia. Its current role is head-oriented render motion; it is not yet a complete authoritative head-to-neck-to-torso chain.

**`Rig.java`**

Builds oriented boxes for the rendered anatomy and resolves geometric relationships using oriented-box separation tests. Its helpers include joining, bridging, core fitting, and throat/neck fitting. This is model geometry and visual fitting, not a server-authoritative damage system.

**`Clearance.java`**

Samples nearby block collision shapes and fits rendered geometry around cave surfaces. It helps the visual model avoid intersecting the environment. It operates in the client rendering/geometry path and must not be mistaken for authoritative server collision or hit registration.

**`Stride.java`**

Maintains distance-based gait phase, planted hand/foot contacts, and movement response. It also derives body-oriented surge, bank, and fall response from measured displacement. It no longer owns sound playback or voice state.

**`VoiceCueScheduler.java`**

Owns each Hunter's current sound instance, cue-to-event mapping, selected recording envelope, jaw aperture, and pursuit shout timestamp. The renderer and `Tremor` consume the same per-entity scheduler state; `Stride` remains responsible for gait and contact timing.

**`GripView.java` and `TunnelPull.java`**

Support the planted-hand / tunnel-pull presentation and movement geometry. Their behavior is tied to the current custom locomotion and should be kept together when movement is refactored.

### Audio and effects

**`Vorax.java`, `sounds.json`, `VoiceCueScheduler.java`, `VoiceLevels.java`, `Tremor.java`, and `jaw.py`**

The current sound bank defines 23 events and 35 OGG clips. The selected voice clip drives mouth/jaw opening through a precomputed amplitude envelope. Tremor and impact effects are presentation systems layered on top of gameplay events.

The sound bank is expressive but larger than the intended compact Raymond sound vocabulary. Do not simply delete sound registrations: first map each cue to the behavior state that emits it, identify shared or redundant roles, then reduce events and clips while keeping subtitles and verification in sync.

### Optional integrations and remains

- `Impact.java` bridges selected player impacts to optional ragdoll behavior.
- `Presence.java` provides an optional Presence Footsteps integration.
- `Remains.java` and `RemainsRenderer.java` handle the temporary remains entity.
- Optional integrations should fail safely when their target mod is absent.

## Important current gaps

### 1. Single head collider is implemented; live engine integration remains open

The active Forge branch uses one normal Hunter root entity with 19 primary region OBBs, 15 built-in facial component hit shapes, 12 claw hit shapes, and a server-side registry for additional procedural parts. The ordinary root AABB remains the engine-compatible service box and has no authority to confirm hits or block terrain. `getBoundingBoxForCulling()` and `getPickRadius()` account for anatomy outside those service dimensions. The entity disables vanilla body-box collision and performs block movement through swept narrow-phase tests of the four separate primary head-region OBBs and any explicitly registered skull-descendant procedural colliders. Soft body, face-detail and claw geometry remains non-blocking.

Fluid checks and solid-block movement use the same head geometry. Live client/server verification is still required for ordinary targeting, entity pushes, navigation, chunk tracking and multiplayer behavior.

### 2. Body pose is coupled, but the full contact solver is unfinished

The server advances head → neck → torso spring chains for both centers and root-relative rotations. The simulation is tick-driven, bounded, damped, rebased across support-face changes, and informed by movement, impacts and four hand/foot support samples. `VoraxClient` interpolates the synchronized centers and orientations around the same pivots.

This is not yet a complete planted-limb / support-contact solver. Limb constraints, tight-tunnel behavior, and calibration through attack, braking, jump, landing and floor/wall/ceiling transitions still need in-game validation.

### 3. Obstacle jump is landing-driven; live animation calibration remains open

`ObstacleJump` is separate from combat `Pounce`. It measures the unsupported floor interval from the actual takeoff support boundary to the opposite landing support boundary and accepts only a 2–9-block gap. It solves a bounded ballistic trajectory, requires a supported landing footprint, and validates the swept head path against blocks, fluids, unloaded areas and the world border. Flight has no fixed-duration exit. The throw action clears only after descending onto block support; the existing procedural throw pose is held until then and recovers afterward. Forge GameTests cover the width boundaries and controller flights; live AI selection and client animation still require in-game validation.

### 4. Physical collision uses one head OBB, not anatomy-part entities

The production Hunter is one root entity with 19 primary region OBBs, 15 facial mesh hit shapes, 12 claw hit shapes and additional registered procedural parts. Only the four primary head-region OBBs and explicitly collidable skull descendants participate in hard world collision; all other geometry remains damage-only / soft. No `PartEntity` children or multipart probe are used. The root AABB is a non-authoritative service envelope; anatomy-aware culling/pick bounds provide the broad phase.

A real connected remote client must still verify the ordinary targeting and attack path against the single root entity, as well as tracking and collision behavior in a live world.

### 5. Oversized central classes remain a refactoring target

`Hunter.java` still combines AI phase orchestration, target/evidence coordination, routing, movement, combat and world interaction. Delayed visual player/wildlife recognition and per-entity exposure history now live in `HunterPerception.java`; optional/local alert scoring remains in `Awareness.java`. `Skin.java` still combines procedural model construction, interpolation, articulated geometry and visual clearance, but per-entity presentation state is isolated in `SkinMotion.java`. The bootstrap, voice scheduler, perception exposure store and render-state container have been separated; remaining large classes require staged extraction with characterization tests rather than mechanical rewriting.

### 6. Audio presentation and redistribution are not release-ready

The current sound bank's playback and per-entity cue state are owned by `VoiceCueScheduler`; `VoiceLevels` supplies the selected-clip envelope, while `Tremor` consumes that envelope for camera response. Runtime direction, overlap, latency and attenuation need client/multiplayer listening tests. Some bundled recordings have unresolved redistribution rights; see `ASSET-LICENSES.md`. A CI artifact is not a distributable release while those rights remain unresolved.

### 7. Runtime identity migration is unresolved

The project and creature design are named DWELLER-CAVE / Raymond, but runtime IDs, resource namespace, package names and config identifiers still use `vorax`. Changing them requires a tested world, saved-entity, config and resource migration plan.
## Recommended subsystem boundaries

The target structure should separate responsibilities without replacing working algorithms:

| Subsystem | Owns | Must not own |
| --- | --- | --- |
| Encounter director | warning, spawn, world evidence, encounter lifecycle | per-limb animation |
| Perception | sight, sound, scent, awareness, target evidence | physical movement |
| Behavior controller | phase transitions and action intent | rendered model transforms |
| Surface navigation | support graph and route decisions | attack damage |
| Locomotion controller | movement, posture, jump execution | sound asset licensing |
| Body simulation | head/neck/torso transforms, inertia, limits | renderer-only interpolation |
| Collision model | 19 primary regions + 15 face parts + 12 claws + registered procedural parts; four primary head OBBs for hard world collision | Forge multipart child entities, root-AABB hit confirmation, or soft-body block blockers |
| Direct-hit validation | server-side nearest-part geometry tests with block occlusion | root-AABB hit confirmation or unregistered rendered parts |
| Soft anatomy constraints | non-blocking neck, torso and appendage pose constraints | world-blocking collision or damage targets |
| Renderer | client interpolation and mesh presentation | authoritative AI or damage |
| Audio director | cue selection, cooldowns, subtitles | gait phase calculation |

## Preservation rules

- Preserve the custom `Surface` route graph unless tests show it should be replaced.
- Preserve the current pounce behavior as a distinct combat / traversal maneuver.
- Keep perception and encounter evidence server-authoritative.
- Keep visual fitting in the client layer, but do not use it as the sole source of damage decisions.
- Do not rename `vorax` IDs or package paths until world-save and resource migration are covered.
- Do not remove sounds until every emitting cue and subtitle has been traced.
- Do not claim a feature is verified because the project compiles; movement, collision, and animation need in-world checks.

## Existing verification

The repository contains:

- `checkAtlas`: validates the packaged skin atlas.
- `checkPulls`: exercises tunnel-pull geometry over 71,680 steps.
- `checkSounds`: verifies event definitions, subtitle keys, and packaged sound clips.
- JVM-flagged pursuit and registry trials described in `DEVELOPMENT.md`.
- a separate client verification mod in `verification/client/`.

These checks are useful starting coverage. Their presence is not evidence that they passed in this session. A clean build and an in-game regression run still need to be recorded against the current repository revision.
