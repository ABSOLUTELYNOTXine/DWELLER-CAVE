# Subsystem and dependency map

This document expands the architecture audit with the responsibilities and interaction boundaries of the supporting classes. It is based on source inspection of the imported Vorax implementation.

## Server bootstrap and event flow

`Vorax` is the registration root. It creates entity, sound, and effect registrations; owns the server configuration; and subscribes server events to `Encounter` and `Impact`.

The event flow is:

- `Encounter` receives world tick, player block placement/breaking, entity join/leave, command registration, and server-stop events.
- `Impact` receives player attack/use, player tick, fall, death, and logout events needed to manage temporary grab/throw states and optional ragdoll integration.
- `VoraxClient` is a separate client-only entry point. It registers renderers and forwards client camera, FOV, stride, and debris events to presentation helpers.

This division is useful: server lifecycle data is not owned by the renderer, and client presentation hooks are not registered as the source of authoritative gameplay.

## Forge multipart API status

The API path is source-audited in [`FORGE-MULTIPART-AUDIT.md`](FORGE-MULTIPART-AUDIT.md). The isolated three-part `MultipartProbe` remains as an API regression test. Production `Hunter` now owns sixteen cached `PartEntity` children for central and limb regions; `AnatomyPose` supplies geometry-sized bounds and nearest OBB selection. CI #200/#204 verifies server registration, child packet IDs, damage routing and cleanup. Live client tracking, client selection and full `Player.attack` remain open.

## Personality and environmental systems

- `BehaviorProfile` defines the curious, ordinary, and aggressive individual profiles. The value is synchronized and saved on the parent entity.
- `SocialMemory` keeps bounded player familiarity records and per-player witnessed wooden-door positions; both are saved with the entity. It is not an ownership or taming system.
- `GlassBreaching` plans a body-sized opening through tagged glass in all six axis-aligned travel directions and validates the complete exit volume before removing blocks.
- `ObstacleJump` plans a non-combat grounded hop over a finite low obstruction; it checks the full tucked-body swept volume and a supported landing.
- `TraversalGeometry` contains pure, registry-independent helpers for two-block door position normalization, body-scaled glass opening depth, and diagonal-axis travel projection. The same helpers are exercised by `checkBehavior`.
- `BodyFrame` provides the shared six-direction local basis (lateral, support normal, forward), world/local transforms and support-frame orientation. Both vision and anatomy use it, so wall/ceiling logic is not tied to world-up.
- `VisionModel` evaluates a primary/peripheral horizontal sector with a support-plane elevation limit. Player and wildlife recognition share the same world-space cone and still require block line-of-sight.
- `AggressiveFlank` derives a horizontal heading from player view/movement and scores only rear-hemisphere candidates. `Hunter` commits only after `Surface` proves a connected route; scoring includes route cost, distance, block light and occlusion. The route is bounded by last-confirmed perception memory.
- `AnatomyKinematics` is the shared deterministic two-bone joint solver used by server `BodyPose` and client `VoraxClient`. It handles degenerate poles and coincident endpoints without normalizing zero vectors.
- `BodyPose` defines central posture anchors, the mass-weighted head/neck/torso spring chain, and twelve appendage transforms. Server two-bone IK is driven by traveled-distance gait and action-aware hand targets; `Hunter` fits limb OBBs against cave geometry before publishing them.
- `AnatomyPose` and `AnatomyRegion` convert server transforms into sixteen OBB regions. Muzzle, bridge and jaw remain unresolved rather than receiving guessed transforms.
- `Hunter` packs the twelve appendage endpoint/orientation transforms into synchronized entity data. `VoraxClient` interpolates and consumes them for limb rendering when the complete set is present. Central head/neck/trunk rendering still has additional procedural and clearance stages, so exact visual alignment requires live calibration.
- `WorldCollision` provides block-only collision checks with world-border validation. It deliberately does not treat nearby entities as solid terrain.
- `Surface` stores route-search cost by packed block position and a six-slot face array, keeping multiple valid support states distinct without per-node key allocations.

These are shared behavior / world-interaction systems. They must not create alternate render rigs or separate navigation graphs for each profile.

## Supporting class responsibilities

### Perception and encounter

| Class | Current responsibility | Main relationships |
| --- | --- | --- |
| `Awareness` | Reads the optional Hackers & Slashers stealth/sight meter through reflection; otherwise uses a local fallback based on invisibility, crouching, distance, and block light. | Called by `Hunter`; optional dependency on Hackers & Slashers. |
| `Encounter` | Per-dimension encounter state, player clocks, active hunters, player trails, noise evidence, scent marks, and player-built barricade records. Also owns encounter commands and lifecycle events. | `Hunter` reads trails/plugs; NeoForge events feed the state; `Vorax` registers listeners. |
| `Corner` | Searches for a screened stalking position around a return wall while preserving a sight line from a candidate eye position. | Uses cached geometry from `Surface` and line-of-sight checks from `Encounter`; selected by `Hunter`. |
| `AggressiveFlank` | Pure heading, rear-hemisphere candidate validation and route/light/occlusion scoring. | Called by `Hunter`; the actual route is still validated by `Surface`. |
| `VisionModel` | Support-frame sight direction with primary/peripheral and elevation limits. | Called by `Hunter` for player and wildlife recognition. |
| `AnatomyKinematics` | Registry-independent two-bone joint projection and stable segment orientation. | Shared by server `BodyPose` and client `VoraxClient`; deterministic checks cover mirrored and degenerate inputs. |
| `AnatomyRegion` / `AnatomyPose` | Stable mesh-region catalogue, server OBB transforms and nearest ray selection. | Produced from `BodyPose`; consumed by Hunter multipart children, damage routing and client pose data. |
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
| `TunnelPull` | Encodes a compact floor-relative pull phase so server movement and the rendered hand plant share a reference point across starts, turns, and stops. | Server drive is consumed by `Hunter`; client gait reads the same synchronized pull marker through `Stride`. |
| `Presence` | Optional client bridge to Presence Footsteps, resolving the contacting block material for feet/hands on floors, walls, and ceilings. | Called by `Stride`; reflection-based optional integration. |
| `Tremor` | Client-side camera impulses, visual debris, and presentation response for voice/impact events. | Called by `VoraxClient`, `Stride`, and the entity debris callback. |
| `VoiceLevels` | Maps audio clip identifiers to precomputed per-tick amplitude envelopes. | Used by `Stride` to synchronize jaw opening to the selected sound clip; generated/updated by `jaw.py`. |
| `ClientEffects` | Registers client-only effects and particle/event plumbing. | Initialized by `VoraxClient`. |

### Rendering and animation interaction

The current relationship is approximately:

```text
Hunter synchronized entity state
    ├── posture / surface / action / gaze / contact markers
    ├── capture / strike / voice cue markers
    ├── packed server limb transforms (12 mesh regions)
    └── tunnel-pull marker
          │
          ▼
BodyPose → AnatomyPose → sixteen server OBB regions
          │                   │
          │                   └── Hunter PartEntity broad phase + OBB narrow phase
          ▼
VoraxClient → Skin renderer → Motion state
          ├── synchronized limb-transform interpolation
          ├── Rig / AnatomyKinematics
          ├── Clearance
          └── Stride
                ├── gait phase and contacts
                ├── TunnelPull phase
                ├── Presence footstep bridge
                ├── VoiceLevels jaw envelope
                └── Tremor presentation events
```

The renderer still adds client interpolation, jaw/gaze animation, effects and some central-body clearance stages. Limb transforms now come from the synchronized server pose, and the same server-side OBBs are used for damage selection. Central mesh calibration and the final root/head collision solution remain unfinished.

## Refactoring cautions

1. Do not merge `Encounter` into `Hunter`. It owns per-level/per-player evidence and spawning state, whereas `Hunter` owns an individual predator.
2. Do not merge `Impact` into the new body physics. Player capture/throw compatibility and creature anatomy have different ownership and failure modes.
3. Keep `TunnelPull` as a movement/animation contract until a replacement preserves synchronized contact timing.
4. Audio currently crosses `Vorax`, `Stride`, `VoiceLevels`, `Tremor`, and `jaw.py`. Extract an audio director only after each cue's emitter and state are mapped.
5. Optional integrations use reflection. Test both with and without the optional mod installed; a missing compatibility API must not break base initialization.
6. Any state used by both sides must be synchronized intentionally. A renderer-only field is not automatically safe to use for damage, navigation, or collision.
