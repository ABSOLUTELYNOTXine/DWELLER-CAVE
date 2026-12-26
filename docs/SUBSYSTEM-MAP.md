# Subsystem and dependency map

This document expands the architecture audit with the responsibilities and interaction boundaries of the supporting classes. It is based on source inspection of the imported Vorax implementation.

## Server bootstrap and event flow

`Vorax` is the registration root. It creates entity, sound, and effect registrations; owns the server configuration; and subscribes server events to `Encounter` and `Impact`.

The event flow is:

- `Encounter` receives world tick, player block placement/breaking, entity join/leave, command registration, and server-stop events.
- `Impact` receives player attack/use, player tick, fall, death, and logout events needed to manage temporary grab/throw states and optional ragdoll integration.
- `VoraxClient` is a separate client-only entry point. It registers renderers and forwards client camera, FOV, stride, and debris events to presentation helpers.

This division is useful: server lifecycle data is not owned by the renderer, and client presentation hooks are not registered as the source of authoritative gameplay.

## Anatomy, collision and embedded arrows

`Hunter` remains one root entity with no Forge child parts. `AnatomyPose` resolves 19 primary region OBBs, 15 built-in facial mesh parts, 12 individual claws, and additional server-registered procedural parts. Player melee/projectile hit validation uses the nearest exact part geometry; block movement uses only four primary head-region OBBs (`SKULL`, `MUZZLE`, `BRIDGE`, `JAW`) and explicitly collidable skull-descendant procedural parts. All movement-side collision queries, including retreat, stride continuation, fluid checks and ballistic-jump clearance, consume the full `Hunter.anatomyPose()` snapshot rather than the bare `BodyPose` snapshot. Reparent updates validate every descendant before changing the registry, preserving head-only collision. The ordinary root AABB is non-authoritative; anatomy-aware culling/pick bounds provide the broad phase. Neck, torso, waist, limbs, facial details and claws remain soft and never block terrain.

`AnatomicalArrowAttachments` stores each accepted vanilla Arrow by UUID and the struck part ID, plus the arrow's local offset and direction in that part's frame. The state is saved with the Hunter and a client entity-ID snapshot is synchronized for pose-following. `hunterRestoresAndReleasesAnatomicalArrowAttachments` exercises the actual server `Hunter.hurt()` arrow-damage path, exact part ID capture, NBT restoration, updated-part pose following, direction preservation and release after part removal. A connected remote-client playtest is still required for ordinary target selection, arrow visuals, remote tracking, fluid behavior and chunk reload.

## Personality and environmental systems

- `BehaviorProfile` defines the curious, ordinary, and aggressive individual profiles. The value is synchronized and saved on the parent entity.
- `SocialMemory` keeps bounded player familiarity records and per-player witnessed wooden-door positions; both are saved with the entity. It is not an ownership or taming system.
- `GlassBreaching` plans a body-sized opening through tagged glass in all six axis-aligned travel directions and validates the complete exit volume before removing blocks.
- `ObstacleJump` plans a non-combat ballistic jump across a true unsupported floor gap measured between support boundaries; it checks strict 2–9 block width eligibility, a body-width landing footprint, and the swept head path.
- `TraversalGeometry` contains pure, registry-independent helpers for two-block door position normalization, body-scaled glass opening depth, and diagonal-axis travel projection. The same helpers are exercised by `checkBehavior`.
- `BodyFrame` provides the shared six-direction local basis (lateral, support normal, forward), world/local coordinate transforms, and quaternion orientation. Both server pose simulation and renderer use it.
- `BodyPose` defines posture-dependent torso, neck, and head anchors plus broad-phase bounds. `Hunter` advances small server-tick spring offsets from root displacement, relative head yaw, and major actions, then synchronizes the three local centers through `SynchedEntityData`. When the support normal changes, spring displacements and velocities are rebased through world space into the new support frame; previous local movement and turn deltas are reset to avoid false braking/turn impulses. `VoraxClient` interpolates these offsets and adds them over the existing gait/contact pose. The server solves the head first, feeds its acceleration/load into the neck, then feeds neck acceleration/load into the heavier torso. The simulation applies up to 48 inverse-mass positional projection passes to the torso–neck and neck–head joints, stopping when both authored rest-length errors are below 1e-10, and removes relative radial joint velocity. The same mass-weighted chain now exists for root-relative segment rotation vectors. `Hunter` synchronizes center and rotation state for all three segments; each segment has its own damping, response rate, velocity cap and displacement bound. Rotation vectors convert to normalized quaternions for shared pose consumers. `checkBehavior` verifies angular propagation and bounded offsets. `VoraxClient` interpolates the synchronized segment orientations with normalized quaternion slerp and applies torso/neck rotations around their pivots plus the head root-relative rotation before gaze/jaw pose. Clearance fitting remains the final constraint. Visual calibration in tunnels and across wall/ceiling transitions is still open. This is a server-authoritative articulated pose system with bounded spring coupling, not yet a full planted-limb contact solver or final head-only root collider.
- `BodyFrame` provides the shared six-direction local basis (lateral, support normal, forward), local/world coordinate transforms, and quaternion orientation. Server body pose and the renderer share this frame.
- `WorldCollision` provides block-only collision checks with world-border validation. It deliberately does not treat nearby entities as solid terrain.
- `Surface` stores route-search cost by packed block position and a six-slot face array, keeping multiple valid support states distinct without per-node key allocations.

These are shared behavior / world-interaction systems. They must not create alternate render rigs or separate navigation graphs for each profile.

## Supporting class responsibilities

### Perception and encounter

| Class | Current responsibility | Main relationships |
| --- | --- | --- |
| `Awareness` | Reads the optional Hackers & Slashers stealth/sight meter through reflection; otherwise uses a local fallback based on invisibility, crouching, distance, and block light. | Called by `Hunter`; optional dependency on Hackers & Slashers. |
| `HunterPerception` | Owns delayed visual recognition for players and wildlife, including shared per-entity exposure timestamps, interruption resets, and stale-record expiry. It contains no voxel-ray or support-frame geometry. | Called by `Hunter` with the current target, sight-zone, alert and profile snapshot; deterministic exposure checks live in `BehaviorCheck`. |
| `Encounter` | Per-dimension encounter state, player clocks, active hunters, player trails, noise evidence, scent marks, and player-built barricade records. Also owns encounter commands and lifecycle events. | `Hunter` reads trails/plugs; NeoForge events feed the state; `Vorax` registers listeners. |
| `Corner` | Searches for a screened stalking position around a return wall while preserving a sight line from a candidate eye position. | Uses cached geometry from `Surface` and line-of-sight checks from `Encounter`; selected by `Hunter`. |
| `Forage` | Optional opening-roam detour that seeks eligible adult zombies in dark cave areas, checks a safe lift, and runs the feeding sequence. | Owned by `Hunter`; uses `Surface` and `Encounter.clear`; controlled by server config. |

`Encounter` is not just a spawn timer. Its trail records distinguish recent sound evidence from spaced scent marks, allowing `Hunter` to track a player without continuously knowing the player's exact current location. The records are per player and per dimension, and are cleaned as players leave range or the server stops.

The optional `Awareness` bridge is intentionally read-only with respect to the other mod's suspicion meter. If the reflected API is unavailable, local perception remains available.

### Combat, captures, and secondary entities

| Class | Current responsibility | Main relationships |
| --- | --- | --- |
| `Impact` | Tracks temporary player throws/flight, stun restrictions, and optional Ragdollified / Ragdollified PR integrations through reflection. | Called by `Hunter`; event handlers subscribed by `Vorax`. |
| `Remains` | Non-living evidence entity with no AI or meaningful physical occupancy; stores age, orientation/source, and presentation state for the remains left by feeding. | Registered by `Vorax`; created by the feeding/forage flow; rendered by `RemainsRenderer`. |

`Impact` should remain isolated from locomotion and body physics. It manipulates player-side capture/throw states and optional compatibility hooks, not the creature's anatomical segment solver. Reflection failures should fail safely and must not make the base mod require those optional mods.

### Client presentation and movement support

| Class | Current responsibility | Main relationships |
| --- | --- | --- |
| `GripView` | Local-player camera turn during a committed grab, plus FOV compensation while the stun effect suppresses movement speed. | Reads synchronized capture/action state from `Hunter`; subscribed to camera/FOV events in `VoraxClient`. |
| `SkinMotion` | Per-Hunter client presentation state, including interpolated body anchors, appendage snapshot cache, head-search state, gait reference, and transient render buffers. | Owned by `Skin` in a weak per-entity cache; does not perform drawing or model construction. |
| `TunnelPull` | Encodes a compact floor-relative pull phase so server movement and the rendered hand plant share a reference point across starts, turns, and stops. | Server drive is consumed by `Hunter`; client gait reads the same synchronized pull marker through `Stride`. |
| `Presence` | Optional client bridge to Presence Footsteps, resolving the contacting block material for feet/hands on floors, walls, and ceilings. | Called by `Stride`; reflection-based optional integration. |
| `AnatomicalArrowAttachments` | Stores accepted vanilla Arrow hits in the selected region's local frame, persists UUID / offset / direction and publishes compact client transforms. | Owned by `Hunter`; consumes `AnatomyPose` on both sides. |
| `Stride` | Distance-based gait phase, planted foot/hand contacts, locomotion response, and footsteps. | Advanced by the client tick from `VoraxClient`; reads synchronized Hunter posture/action and updates `Presence`. |
| `VoiceCueScheduler` | Per-Hunter sound cue playback, selected-clip envelope, jaw aperture, and pursuit shout timing. | Advanced by `Stride`; consumed by `Skin` for mouth motion and by `Tremor` for voice-linked camera response.
| `Tremor` | Client-side camera impulses, visual debris, and presentation response for voice/impact events. | Called by `VoraxClient`, `Stride`, and the entity debris callback. |
| `VoiceLevels` | Maps audio clip identifiers to precomputed per-tick amplitude envelopes. | Used by `VoiceCueScheduler` to synchronize jaw opening to the selected sound clip; generated/updated by `jaw.py`. |
| `SkinAttention` | Per-frame player gaze, remembered search direction, head aim and neck response. | Called by `Skin`; mutates the existing `SkinMotion` state. |
| `SkinPosture` | Passage folding/unfolding, landing recovery, bracing, slope and work posture transitions. | Called by `Skin`; consumes the existing `Clearance` object and updates `SkinMotion`. |
| `ClientEffects` | Registers client-only effects and particle/event plumbing. | Initialized by `VoraxClient`. |

### Rendering and animation interaction

The current relationship is approximately:

```text
Hunter synchronized entity state
    ├── posture / surface / action / gaze / contact markers
    ├── capture / strike / voice cue markers
    └── tunnel-pull marker
          │
          ▼
VoraxClient bootstrap → Skin renderer → SkinMotion state
          ├── SkinMeshes UV geometry
          ├── HeadMotion
          ├── Rig
          ├── Clearance
          ├── Stride
          │     ├── gait phase and contacts
          │     ├── TunnelPull phase
          │     └── Presence footstep bridge
          └── VoiceCueScheduler
                ├── VoiceLevels jaw envelope
                ├── sound cue playback
                └── Tremor voice-linked presentation
```

This is a presentation pipeline, not an authoritative simulation pipeline. The renderer samples synchronized entity state and adds client-side interpolation, geometry fitting, gait and effects. The new Raymond body simulation must introduce an authoritative server-owned transform/state that the renderer can consume, rather than trying to infer the gameplay pose from client render state.

## Refactoring cautions

1. Do not merge `Encounter` into `Hunter`. It owns per-level/per-player evidence and spawning state, whereas `Hunter` owns an individual predator.
2. Do not merge `Impact` into the new body physics. Player capture/throw compatibility and creature anatomy have different ownership and failure modes.
3. Keep `TunnelPull` as a movement/animation contract until a replacement preserves synchronized contact timing.
4. Audio crosses `Vorax`, `VoiceCueScheduler`, `VoiceLevels`, `Tremor`, and `jaw.py`. Keep cue playback and envelope state out of gait/contact code; change the cue map only with matching sound and jaw-timing tests.
5. Optional integrations use reflection. Test both with and without the optional mod installed; a missing compatibility API must not break base initialization.
6. Any state used by both sides must be synchronized intentionally. A renderer-only field is not automatically safe to use for damage, navigation, or collision.
