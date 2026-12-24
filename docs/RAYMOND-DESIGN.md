# Raymond design specification

## Purpose

Raymond is the working design codename for the Cave Dweller being developed in DWELLER-CAVE. The target is a large, physically convincing cave predator whose movement and body response are coherent enough to become a useful open reference for other creature projects.

This document describes the intended behavior. It is not a statement that the current Vorax-derived code already implements it.

## Anatomy

The model has a head assembly (skull, muzzle, bridge, jaw and mouth), neck, torso/body, waist, two arms (upper arm, forearm and palm), and two legs (thigh, shin and foot). `AnatomyGeometry` stores the 23 authored mesh dimensions independently of the client renderer, and `AnatomyRegion` defines 19 stable logical region keys with explicit parent chains. `AnatomyPose` is now an immutable server-authored snapshot for all 19 primary regions: WAIST, TORSO, NECK, SKULL, MUZZLE, BRIDGE, JAW, and both arm / leg chains. It carries resolved parent-pivot centers, orientations, oriented bounds, point containment and nearest finite-segment ray selection. Client interpolation and server multipart placement consume the same snapshot. All 19 regions have cached `HunterPart` broad-phase children and share the OBB narrow-phase selector. Forge GameTests cover the production resolver and representative packet target resolution; live remote-client ray selection and the complete networked `Player.attack` path remain open. The final hit-selection system must retain the exact transform of every independently rendered anatomical mesh. Decorative planes such as teeth, fringe, tuft and individual claws may be assigned to a parent anatomical hit volume where a separate damage region is not useful. The new simulation must treat the major body regions as connected physical segments rather than unrelated render parts.

### Head-led inertia

- The head is the leading segment for look direction and environmental response. When perception of a target is lost, the rendered head should retain the last perceived yaw/pitch as the centre of its independent search rather than snap back to the body's forward axis. The search may scan around that bearing while the server continues along its last checked route or enters targetless cave wandering.
- The neck follows the head with a visible delay and damped resistance.
- The torso follows the neck more slowly, with greater apparent mass.
- Acceleration, braking, turning, jumping, landing, climbing, and impacts must feed the same motion state.
- The chain must remain stable and damped. It must not oscillate indefinitely or change behavior with frame rate.
- The client may interpolate the result, but the authoritative simulation must advance on the server tick.

A critically damped spring helper exists in `HeadMotion`, and `Stride` already derives a limited body response from measured motion. Those are starting points, not a complete chain implementation.

## Authoritative pose and support frame

The implementation must have one authoritative body-pose state, advanced on the server tick. It must describe the positions and orientations of the head, neck, and torso relative to a stable entity/navigation anchor.

That same pose is the source for:
- the head's world-collision shape;
- the soft head/neck/torso constraints;
- each per-model-part damage region and its transformed narrow-phase geometry;
- the transforms sent to the client renderer.

The future client renderer should interpolate between server pose snapshots. It must not apply a second, gameplay-relevant head rotation or translation that makes the visible head diverge from the server's collider or damage regions. Any purely cosmetic secondary motion must remain bounded and must not change where the server considers the body to be.

The shared `BodyFrame` defines an orthonormal local basis for all six support faces: lateral (X), support normal (Y), and forward (Z). It provides local/world conversion and quaternion orientation. `Skin.orientation(...)` uses this shared frame, and `checkBehavior` validates its axes, quaternion basis, and round trips. `BodyPose` now supplies posture-dependent torso, neck, and head anchors plus broad-phase segment bounds through `Hunter.bodyPose()`. The server advances posture anchors, traveled-distance gait phase, body/head turning inertia, braking, landing/strike impact and four-point support-balance inputs. Head, neck and torso are solved as a mass-weighted chain: head acceleration loads the neck, then neck acceleration loads the heavier torso. Each segment has separate damping, velocity caps and displacement bounds. Support-normal changes rebase spring displacement and velocity through world space before continuing in the new local frame. The client interpolates these synchronized centers and blends them over the procedural gait/contact pose. The server also maintains bounded root-relative rotation vectors for torso, neck and head, with separate angular spring velocities and a mass-weighted head-to-neck-to-torso angular chain. Each converts to a normalized quaternion. The authoritative world centers now apply the same parent-to-child hierarchy as the renderer: the torso rotation carries both neck and head anchors, then the neck rotation carries the head around the transformed neck pivot. The client applies that same order to the skull position. CI #130 covers the pivot order and preserved joint distances. The immutable `AnatomyPose` snapshot now exposes the solved torso, neck, and skull transforms to both client interpolation and server multipart placement, including nearest-region ray ordering through the same geometry math. CI #154 verifies this API and its server-side production wrapper. The same authoritative pose now includes all 19 primary regions, with appendage locations supplied by server-side two-bone kinematics and jaw orientation supplied by the synchronized hinge. The renderer interpolates the same centers and orientations, then applies only bounded presentation fitting. The server uses those shared transforms for multipart placement and OBB hit selection. Live in-game calibration of gaze, jaw articulation, limb contacts, and clearance fallback remains open. The client interpolates the server-authored torso, neck, and head quaternions while preserving procedural pose and clearance fitting. `HeadSearch` remembers the last perceived yaw/pitch after `GAZE` is cleared, then keeps procedural scanning around that bearing. When there is no prey at all, `Hunter` now selects short reachable cave routes through `Surface` and walks them at a low ambient pace without inventing a combat target. CI #615 covers the deterministic head-bearing bounds and actual server-side targetless movement; visual in-game calibration, exact limb-planted constraints, live multiplayer hit-selection, and the final world collider remain unfinished.

The pose solver must use a local support frame rather than assuming that world Y is always the creature's up axis. The frame is derived from the current support face and heading: forward, lateral, and support-normal axes. When the creature moves from floor to wall, wall to roof, or around a corner, the frame must be transported continuously so the body does not snap or roll through an arbitrary half-turn. During a jump or fall, the solver must transition deliberately between the support frame and the airborne/world-gravity frame, then establish the new contact frame on landing.

This requirement matters because the inherited `Surface` navigation can change the creature's attachment face. A body solver that works only while standing on a flat floor is not sufficient.

## Collision model

Three different concepts must remain separate.

### Rigid world collision

The head is the only anatomy segment intended to have a hard collider against the world. It must prevent the creature from pushing its head through solid terrain and must respect cave clearance.

**Important baseline distinction:** the inherited code does not currently expose a separate head collider. `Hunter` uses a posture-dependent whole-entity bounding box (TALL, BENT, LOW, or LOOM), while `Clearance` fits rendered model geometry on the client. The head-only collider described here is therefore a target architecture change, not a verified property of the current code.

The neck and torso must not behave as rigid blocks that wedge in passages, stop other entities, or make navigation impossible. Their response to walls and floors should be handled through soft constraints and controlled deformation.

The Minecraft entity's broad-phase bounds and target-selection behavior must be treated separately from the anatomy collider. A broad entity bound must not accidentally become a large invisible physical blocker. Multipart child boxes are the preferred candidate for hit selection; they are not a replacement for the root entity's world collider.

The root collider decision is more involved. `Entity.makeBoundingBox()` is protected and can be overridden, but normal entity movement is coupled to the root AABB and derives the entity position from its resulting box. The implementation must define whether the entity position represents the head, body anchor, or another stable reference point, and provide explicit conversion functions for the navigation anchor, root collision box, eye/head location, and segment transforms. Do not offset the root AABB around the head without proving that `move(...)`, `setPos(...)`, `refreshDimensions()`, chunk tracking, and `blockPosition()` continue to behave correctly.

A promising prototype is to keep the parent entity's logical position at a stable body/navigation anchor and stop using its broad entity box as the physical block collider. A dedicated `HeadCollider` would sweep only the head volume against voxel collision shapes and resolve the allowed movement; the parent would retain a non-blocking logical/broad-phase bound, while multipart children provide selectable damage regions. This may require a custom movement path or a carefully controlled no-physics root. It is not yet an accepted implementation: first prove that entity queries, player interaction, block effects, fluids, fall state, chunk tracking, and multiplayer tracking still behave correctly. The key invariant is that only the head solver can veto movement because of solid terrain.

### Soft anatomical constraints

The head-to-neck and neck-to-torso connections should resist impossible separation, compression, and rotation without becoming additional hard world colliders.

The solver should account for:
- segment lengths and joint limits;
- position and angular error;
- damping and mass distribution;
- contact with the world;
- posture changes and transitions;
- recovery after a jump, fall, turn, or impact.

Soft constraints must be stable under low frame rates and must not depend on how often the renderer is called.

### Per-model-part damage volumes

Every independently rendered anatomical part must have a corresponding server-authoritative hit region derived from the exact transform used by the renderer. The required set includes skull/head, muzzle, bridge, jaw, neck, torso/body, waist, each upper arm, each forearm, each palm, each thigh, each shin, and each foot. Tiny decorative meshes may be explicitly grouped with their parent anatomy; do not create arbitrary filler regions for every decorative plane.

These regions are for hit selection and damage attribution only. They must not block movement or be confused with rigid world collision. PartEntity AABBs may identify broad-phase candidates, but the server must refine selection against transformed geometry in the shared authoritative pose. Damage routing must retain the anatomical part identity. The renderer must consume the same transform data rather than calculate a different pose on the client.

The Forge 1.20.1 source audit confirms the native `IForgeEntity.isMultipartEntity()` / `getParts()` contract and `net.minecraftforge.entity.PartEntity`. Forge's level queries include child parts, and `Player.attack(...)` contains an explicit PartEntity-to-parent path. Production `Hunter` now has 19 cached children, each mapped to an independently oriented anatomical region from `AnatomyPose`. The Windows / JDK 17 Forge 47.4.28 CI #426 passed 15 required GameTests covering production region registration, selected region damage, representative packet-target resolution, wall traversal, wildlife hunts, obstacle jump, glass and cave acoustics. Live client tracking, render-time client ray selection, packet-handler dispatch over a real connection, and complete networked `Player.attack` targeting remain open; see [Forge multipart audit](FORGE-MULTIPART-AUDIT.md).

Forge documents that child parts are not saved or independently tracked: the parent caches, moves, and manages them on both logical sides. Forge's ServerLevel and ClientLevel maintain part-ID maps while the parent is present/tracked. `PartEntity` bounds are axis-aligned broad-phase volumes; use them to identify a candidate region, then refine against a server-side oriented volume if pose accuracy requires it. Each part's `hurt(...)` path should pass a stable region identifier to the parent so health and damage effects remain authoritative. A cached array, deterministic child IDs, and the parent's `recreateFromPacket(...)` path are part of the prototype contract.

Damage multipliers and special effects are not prescribed here. First make region selection reliable, visible, and testable.

Multipart proof-of-concept acceptance checks:
- a player can select every anatomical model part independently while standing, crouching, turning, climbing, and jumping;
- each part routes damage exactly once to the parent and shares the intended invulnerability / damage cooldown policy;
- the renderer and server use the same server-authored part transforms, and transformed narrow-phase tests select the visible anatomical surface;
- the root entity's hit selection does not hide or overlap the intended part selection;
- parts do not become world blockers or cause player pushing;
- a dedicated server and multiple clients agree on the selected region;
- parent removal, death, unload, and reload leave no orphaned or independently saved parts.

## Obstacle-clearing jump

A general obstacle jump is a locomotion action, not an attack.

### Decision

Consider a jump only when:
- the current route is blocked by a finite obstacle;
- ordinary movement and a reasonable alternate surface route cannot make progress;
- the existing barricade-breaking behavior is not the correct response to that obstruction;
- the creature is in a locomotion state that permits a grounded jump, not an attack, pounce, climb transition, landing, grab, or mining action;
- a valid takeoff space exists;
- a reachable landing surface can be identified;
- the full trajectory has enough clearance.

Do not jump merely because the target is far away, because a route-search tick elapsed, or because the route is temporarily waiting for its next planning update.

### Validation

Before committing, evaluate:
- obstacle height and width;
- approach distance and available launch space;
- overhead clearance for the head and upper body;
- the complete swept volume along the planned arc;
- the landing surface and the space needed to recover;
- loaded chunks, world border, fluids, and unsafe terrain.

The existing `Pounce` checks for swept space, headroom, chunk availability, world border, and fluids may be reused as low-level validation utilities. Both `Pounce.spring(...)` and the elevated-drop search `Pounce.find(...)` now check `headRoom(...)` for every trajectory segment in addition to the compact body sweep. The new obstacle jump has its own planner, action state, decision conditions, and recovery rules. It must not trigger attack damage or inherit the target-seeking semantics of a combat pounce.

### Failure behavior

A failed candidate must not cause repeated jump spam. The controller should remember the rejected obstruction and the reason for rejection, apply a cooldown, and re-evaluate only after meaningful geometry, target, or route changes. If no safe arc exists, the creature should use its ordinary route logic, use the existing permitted barricade response, or find another path. A failed jump plan must never leave the entity stuck in a launch/action state.

## Audio direction

The inherited sound bank has 23 events and 35 clips. Raymond should use a smaller, intentional vocabulary.

Each cue needs:
- one defined gameplay or presentation purpose;
- an emitting state or event;
- a cooldown and overlap policy;
- a subtitle decision;
- a clear rule for stopping or replacing long sounds;
- a documented source license.

Avoid duplicate cues that communicate the same action and avoid continuous or endlessly retriggered audio. Sound reduction must update the event registry, `sounds.json`, translations, jaw envelopes, and verification checks as one change.

## Architectural ownership

| Concern | Authority |
| --- | --- |
| AI decisions and phase transitions | Server |
| Route planning and movement decisions | Server |
| Body simulation and authoritative segment transforms | Server |
| Regional hit selection and damage | Server |
| Rendering, interpolation, and visual smoothing | Client |
| Audio playback and mouth presentation | Client, driven by synchronized cue state |
| World collider | Explicit physics layer |
| Damage regions | Separate hit-region layer |
| Soft joints | Body simulation layer |

No client-only geometry calculation may decide authoritative damage or movement.

## Implementation order

1. Establish a reproducible baseline build and record current in-game behavior.
2. Extract characterization tests around existing locomotion, pounce, and pose behavior.
3. Introduce a server-owned body-pose state without changing the old renderer all at once.
4. Implement the head-to-neck-to-torso inertial chain and synchronize it to the client.
5. Separate rigid head/world collision from soft body constraints and broad entity bounds.
6. Add regional head, neck, and torso hit testing.
7. Add the independent obstacle-jump planner and recovery state.
8. Reduce the sound bank after cue ownership and third-party rights are resolved.
9. Migrate old Vorax runtime identifiers only after world and configuration migration tests exist.

Each step must have automated checks where possible and an in-game regression scenario. A successful compilation alone does not complete a physics or movement feature.

## API verification note

The Forge multipart API family is source-audited, and the 19 production anatomical regions / child parts are runtime-verified on the pinned Forge 47.4.28 build. Their geometry and production resolver are covered by deterministic checks and GameTests. Live dedicated-server/client tracking, remote render-time selection, full networked `Player.attack`, and visual calibration across postures remain open; see [Forge multipart audit](FORGE-MULTIPART-AUDIT.md).
