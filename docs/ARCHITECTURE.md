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

The entity consumes `Surface.Route` steps, checks immediate support and clearance, manages posture, and performs custom movement. This movement path is not a thin wrapper around vanilla navigation. Changes to it need tests for floors, wall transitions, ceiling traversal, stair lips, corners, narrow passages, and server tick stability.

**`Pounce.java`**

Stores a committed arc and checks swept space, world border, chunk availability, fluid, and headroom. Its current jobs are attack lunges and selected drops/leaps from elevated surfaces. It is not a general obstacle-jump planner.

A future obstacle jump must be a separate movement decision: classify the obstruction, estimate a reachable landing, validate the complete trajectory, and commit only when the launch and landing are safe. It must not reuse the attack pounce in a way that accidentally triggers combat behavior.

### Client rendering, body geometry, and motion

**`VoraxClient.java`**

Contains the procedural renderer, pose assembly, interpolation, and much of the model construction. It is another large class and should eventually be separated by responsibility, but not rewritten wholesale.

**`HeadMotion.java`**

Provides a damped spring-like response for head motion. It is a useful mathematical building block for the requested body inertia. Its current role is head-oriented render motion; it is not yet a complete authoritative head-to-neck-to-torso chain.

**`Rig.java`**

Builds oriented boxes for the rendered anatomy and resolves geometric relationships using oriented-box separation tests. Its helpers include joining, bridging, core fitting, and throat/neck fitting. This is model geometry and visual fitting, not a server-authoritative damage system.

**`Clearance.java`**

Samples nearby block collision shapes and fits rendered geometry around cave surfaces. It helps the visual model avoid intersecting the environment. It operates in the client rendering/geometry path and must not be mistaken for authoritative server collision or hit registration.

**`Stride.java`**

Maintains distance-based gait phase, planted hand/foot contacts, movement response, and audio cue playback. It also derives body-oriented surge, bank, and fall response from measured displacement. Audio and gait currently share a class, which is a coupling point to untangle during refactoring.

**`GripView.java` and `TunnelPull.java`**

Support the planted-hand / tunnel-pull presentation and movement geometry. Their behavior is tied to the current custom locomotion and should be kept together when movement is refactored.

### Audio and effects

**`Vorax.java`, `sounds.json`, `Stride.java`, `VoiceLevels.java`, `Tremor.java`, and `jaw.py`**

The current sound bank defines 23 events and 35 OGG clips. The selected voice clip drives mouth/jaw opening through a precomputed amplitude envelope. Tremor and impact effects are presentation systems layered on top of gameplay events.

The sound bank is expressive but larger than the intended compact Raymond sound vocabulary. Do not simply delete sound registrations: first map each cue to the behavior state that emits it, identify shared or redundant roles, then reduce events and clips while keeping subtitles and verification in sync.

### Optional integrations and remains

- `Impact.java` bridges selected player impacts to optional ragdoll behavior.
- `Presence.java` provides an optional Presence Footsteps integration.
- `Remains.java` and `RemainsRenderer.java` handle the temporary remains entity.
- Optional integrations should fail safely when their target mod is absent.

## Important current gaps

### 1. No independent authoritative head, neck, and torso hit volumes

The current server entity is represented by one entity bounding box whose dimensions vary with posture. `Hunter.getDefaultDimensions(...)` selects among TALL (0.90 × 2.94), BENT (0.76 × 1.79), LOW (0.76 × 0.82), and LOOM (0.98 × 3.95) block profiles. The custom `travel(...)` path checks and moves this entity-wide box. It is not a dedicated head collider. The renderer has more detailed oriented geometry, but that geometry is calculated in the client presentation path.

The current `hurt(...)` method delegates ordinary damage to the parent entity and tracks player attackers; it does not identify a head, neck, or torso impact. There are no independent server-authoritative head, neck, or torso hitboxes in the current implementation. Part damage therefore requires deliberate server-side transforms and hit testing; reusing client-only `Rig.Box` directly would be incorrect. The Forge 1.20.x API audit confirms `IForgeEntity.isMultipartEntity()` / `getParts()`, `PartEntity`, server/client part maps, AABB query support, and a parent-directed player-attack path. The isolated Forge GameTest now round-trips real `ServerboundInteractPacket` instances and verifies `getTarget(ServerLevel)` resolves HEAD, NECK, and TORSO IDs to the exact child parts on Forge 47.4.28. A live client connection, packet-handler dispatch, client ray selection, and full `Player.attack` path remain open; see `docs/FORGE-MULTIPART-AUDIT.md`.

The future design must keep three concepts independent:

- the physical collider that prevents movement through the world;
- the selectable / damage volumes that determine which body region was hit;
- the soft anatomical constraints that keep body segments connected without acting as rigid world blockers.

### 2. No complete head-to-neck-to-torso inertia chain

The current code has head smoothing, geometry fitting, and movement-derived body response. Those are useful ingredients, but they do not yet form one coherent multi-link system in which head motion leads, the neck follows with delay, and the torso responds more slowly with mass and damping.

The chain needs stable simulation state, sensible limits, and deterministic update ownership. It should not be advanced independently from the render frame rate.

### 3. No general-purpose obstacle jump

The current pounce system covers attack lunges and certain elevated drops. It does not provide a general, grounded obstacle-clearing maneuver; that is now handled separately by `ObstacleJump`. Both `Pounce.spring(...)` and `Pounce.find(...)` validate the compact body sweep and extended head/neck clearance for every trajectory segment. Keep combat pounce, elevated drop-leap, and ordinary obstacle traversal as separate decisions.

### 4. Collision responsibilities are split across incompatible layers

The server owns one entity collider and authoritative movement. The client has detailed model geometry and block-clearance fitting. `BodyFrame` now provides the same six-direction coordinate basis to shared code and the renderer. `BodyPose` derives posture-dependent torso, neck, and head anchors. `Hunter` advances bounded spring offsets on the server tick from root displacement, relative head yaw, and major action state, then synchronizes the local segment centers. The server pose now includes traveled-distance gait phase, body/head turning inertia, braking and impact response, a four-point support-balance input, support-frame rebase, and mass-weighted head-to-neck-to-torso chains for both centers and root-relative rotation vectors. All three segment orientations are synchronized as rotation vectors and convert to normalized quaternions. The renderer currently interpolates and blends server centers over its existing procedural gait/contact result; orientation interpolation and application to the rig are the next client-side step. Detailed planted-limb constraints, head/world collision, and final collision fitting remain future work. The next anatomy stage must move gameplay-relevant segment motion into a server-tick solver; client-only geometry cannot make gameplay decisions.

### 5. Oversized central classes

`Hunter.java` combines AI orchestration, perception decisions, routing, movement, combat, and interaction. `VoraxClient.java` combines renderer setup, procedural model construction, pose solving, and geometry operations. Both need staged extraction into cohesive subsystems.

Do not make a large mechanical split before tests exist. First preserve the current behavior with characterization checks, then move one responsibility at a time.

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
| Collision model | world-blocking collider(s) | body-part damage selection |
| Hit-region system | server-side head/neck/torso hit tests | world navigation |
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
