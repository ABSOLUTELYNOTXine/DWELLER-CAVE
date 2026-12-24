# Raymond design specification

## Purpose

Raymond is the working design codename for the Cave Dweller being developed in DWELLER-CAVE. The target is a large, physically convincing cave predator whose movement and body response are coherent enough to become a useful open reference for other creature projects.

This document describes the intended behavior. It is not a statement that the current Vorax-derived code already implements it.

## Anatomy

The model has a head assembly (skull, muzzle, bridge, jaw and mouth), neck, torso/body, waist, two arms (upper arm, forearm and palm), and two legs (thigh, shin and foot). The final hit-selection system must retain the identity and exact transform of every independently rendered anatomical mesh. Decorative planes such as teeth, fringe, tuft and individual claws may be assigned to a parent anatomical hit volume where a separate damage region is not useful. The new simulation must treat the major body regions as connected physical segments rather than unrelated render parts.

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

The shared `BodyFrame` defines an orthonormal local basis for all six support faces: lateral (X), support normal (Y), and forward (Z). It provides local/world conversion and quaternion orientation. `Skin.orientation(...)` uses this shared frame, and `checkBehavior` validates its axes, quaternion basis, and round trips. `BodyPose` now supplies posture-dependent torso, neck, and head anchors plus broad-phase segment bounds through `Hunter.bodyPose()`. The server advances posture anchors, traveled-distance gait phase, body/head turning inertia, braking, landing/strike impact and four-point support-balance inputs. Head, neck and torso are solved as a mass-weighted chain: head acceleration loads the neck, then neck acceleration loads the heavier torso. Each segment has separate damping, velocity caps and displacement bounds. Support-normal changes rebase spring displacement and velocity through world space before continuing in the new local frame. The client interpolates these synchronized centers and blends them over the procedural gait/contact pose. The server also maintains bounded root-relative rotation vectors for torso, neck and head, with separate angular spring velocities and a mass-weighted head-to-neck-to-torso angular chain. Each converts to a normalized quaternion. The client now interpolates the server-authored torso, neck, and head quaternions and applies them around the corresponding pivots while preserving procedural pose and clearance fitting. `HeadSearch` remembers the last perceived yaw/pitch after `GAZE` is cleared, then keeps procedural scanning around that bearing. When there is no prey at all, `Hunter` now selects short reachable cave routes through `Surface` and walks them at a low ambient pace without inventing a combat target. CI #615 covers the deterministic head-bearing bounds and actual server-side targetless movement; visual in-game calibration, exact limb-planted constraints, live multiplayer hit-selection, and the final world collider remain unfinished.

The pose solver must use a local support frame rather than assuming that world Y is always the creature's up axis. The frame is derived from the current support face and heading: forward, lateral, and support-normal axes. When the creature moves from floor to wall, wall to roof, or around a corner, the frame must be transported continuously so the body does not snap or roll through an arbitrary half-turn. During a jump or fall, the solver must transition deliberately between the support frame and the airborne/world-gravity frame, then establish the new contact frame on landing.

This requirement matters because the inherited `Surface` navigation can change the creature's attachment face. A body solver that works only while standing on a flat floor is not sufficient.

## Collision model

Three different concepts must remain separate.

### Rigid world collision

The head is the only anatomy segment intended to have a hard collider against the world. It must prevent the creature from pushing its head through solid terrain and must respect cave clearance.

**Current server movement:** `Hunter.travel` resolves the skull, muzzle, and bridge as oriented head volumes and sweeps them continuously against actual Minecraft block collision shapes. The resulting longest-safe-prefix translation is applied to the logical root while the broad posture-sized entity box is temporarily non-physical only for the `Entity.move` call, then restored in a `finally` block. Forge GameTests verify floor/wall/ceiling transitions, obstacle jumping, head-block clipping, torso-only non-blocking geometry, and immediate root-state restoration (CI #343). The root AABB still exists for broad-phase and other entity APIs; fluids, entity queries, teleport/setPos, client interpolation, and multiplayer behavior still require validation.

The neck and torso must not behave as rigid blocks that wedge in passages, stop other entities, or make navigation impossible. Their response to walls and floors should be handled through soft constraints and controlled deformation.

The Minecraft entity's broad-phase bounds and target-selection behavior must be treated separately from the anatomy collider. A broad entity bound must not accidentally become a large invisible physical blocker. The current PartEntity children are legacy prototype code, not part of the accepted anatomy geometry architecture.

The entity position remains the stable body/navigation anchor. `AnatomyPose` maps the skull, muzzle, and bridge into world space, and the head sweep vetoes root translation when those oriented volumes hit solid terrain. During the movement call only, `Hunter.travel` disables the broad root box after computing the safe head-limited displacement; the flag and dimensions are restored immediately. This preserves `blockPosition()` and posture dimensions as the logical root, but it does not yet prove all interactions that consult the broad AABB. `setPos(...)`, teleports, fluids, entity queries, chunk tracking, client interpolation, and dedicated-server/multiplayer behavior still need explicit verification.

The server locomotion path now uses this prototype: a dedicated head/world-collision layer resolves movement against voxel collision shapes, while the parent retains a logical/broad-phase bound and model geometry remains separate. The no-physics interval is limited to the clipped root movement call, not an entity tick or persistent state. The invariant is enforced for `Hunter.travel`: only the skull/muzzle/bridge sweep can veto root movement because of solid terrain. Acceptance remains conditional on explicit validation of fluids, entity queries, player interaction, block effects, fall state, chunk tracking, teleports, client interpolation, and multiplayer.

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

### Per-model-part model geometry

The final anatomy requires geometry derived from the actual rendered model meshes and the shared authoritative body pose. This geometry is non-colliding: it must not block terrain, push entities, alter navigation, or become a second physical body. It remains separate from the root world collider and the soft constraints that keep the articulated body connected.

**Current branch status:** the eighteen-child `PartEntity` implementation and its OBB resolver are legacy prototype code. They do not meet the accepted architecture and must not be counted as completed model geometry. The separate `MultipartProbe` is a Forge API regression fixture only. Passing those tests establishes the behavior of that prototype, not acceptance of the creature's final anatomy.

The model geometry requirement remains open. Keep the root collider, articulated body simulation, and presentation geometry as separate systems. Do not make decorative model pieces into additional physical colliders.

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

The Forge multipart audit is retained as historical evidence for the old `PartEntity` prototype. The current branch still contains coarse proxy children, but they are not accepted final anatomy geometry. The model-derived, non-colliding geometry requirement remains open; see the [archived Forge multipart note](FORGE-MULTIPART-AUDIT.md).
