# Raymond design and architecture contract

## Purpose

Raymond is the working design codename for the Cave Dweller developed in DWELLER-CAVE. This document describes the active Forge 1.20.1 architecture and separates implemented behavior from remaining in-game acceptance work.

## Anatomy and authoritative pose

The procedural model has a head assembly (skull, muzzle, bridge, jaw and mouth), neck, torso, waist, two arms and two legs, plus teeth, eyes, fringe, tufts and claws. The current pose publishes 19 primary logical region OBBs, 15 independently tracked facial mesh components, and 12 individual claws. `AnatomyPartRegistry` supports additional server-registered procedural parts with parent transforms and lifecycle removal. Runtime details can attach to any canonical primary region, facial mesh or claw, inherit that part's current solved transform, and cannot shadow a canonical ID. A client-independent `AnatomyModelCatalog` is now the authored source for stable IDs, parent keys, geometry and atlas UV metadata across all 46 built-in parts; face/claw articulation recipes carry only their changing transforms and render-layer flags. The remaining gap is a fully generic renderer-owned model-part graph: the primary region enum and built-in component catalogues are still declared explicitly rather than being emitted automatically by one universal model-part lifecycle.

The approved target is a model-part geometry registry: every rendered part owns a hit shape derived from its actual mesh geometry and the same hierarchical transform used to render it. Cuboids use their exact oriented geometry; irregular meshes need matching narrow-phase geometry, not an enclosing AABB. Procedural parts are registered on creation and unregistered on removal. This registry replaces parallel hand-maintained region/shape/offset lists. Do not reintroduce `PartEntity` children or a multipart probe. Only actual head geometry participates in hard world-block collision; other parts remain soft for locomotion.

`BodyFrame` supplies the orthonormal support basis for all six attachment directions. `BodyPose` advances bounded head-to-neck-to-torso translation and angular response on the server, rebases spring state when the support face changes, and publishes solved transforms for client interpolation. The renderer applies those transforms through the same parent-pivot order and keeps visual fitting separate from authoritative gameplay.

`BodySupport` casts its four server-side probes from the exact lowest support point of each previous-tick solved foot/palm OBB. It computes that point from the part's true dimensions and solved quaternion, including the palm's axis permutation, then casts along the support normal. Only verified sturdy-face contacts contribute to the support center; measured probe extension and contact positions feed a bounded balance correction into the next server pose step. These remain measurements, not extra colliders or a complete planted-limb solver.

The body simulation has bounded inertia and kinematic appendage poses. It is not yet a complete planted-limb contact solver; contact quality, tunnel posture, wall/ceiling transitions and attack recovery still require live calibration.

## Collision and damage contract

Raymond is one `Hunter` root entity. `AnatomyPose` supplies 19 primary oriented region OBBs, 15 facial component hit shapes, 12 claw hit shapes, and registered procedural part shapes. Direct player melee and projectile hit validation select the nearest intersected part and reject block-occluded hits. The vanilla root AABB is retained only as a non-authoritative engine envelope; anatomy-aware culling/pick bounds provide the broad phase. It cannot confirm hits, block terrain, clip movement or substitute for an anatomical shape.

`AnatomyCollision` must sweep actual head-part geometry against voxel collision shapes and resolve the longest safe movement prefix. Non-head primary OBBs, facial details and claws remain soft pose/damage geometry: they are valid hit targets but cannot veto movement because of solid terrain. The canonical model catalogue owns the built-in hard-collision policy: exactly the skull, muzzle, bridge and jaw. Runtime procedural parts can opt into hard collision only when their full parent chain resolves beneath the skull. No Forge multipart child entities are used.

`AnatomyPose.parts()` exposes one immutable per-tick model-part graph for primary regions, built-in face/claw meshes, and runtime procedural parts. Each node carries a stable ID, parent, exact cuboid geometry, solved transform, hit policy and world-collision policy. Ray picking, broad-phase bounds, swept queries and first-contact resolution all iterate this same graph rather than separate static/dynamic lists. The central graph is now unified, but the primary region and built-in mesh authoring catalogues remain explicit; a renderer-owned lifecycle that automatically emits future parts is still outstanding.

Vanilla arrows accepted by the anatomical part hit resolver are attached in the solved part frame. `AnatomicalArrowAttachments` saves the arrow UUID, part ID, local offset and local direction; the synchronized snapshot lets clients follow the current pose. Attached arrows are non-physical while embedded and are released when the parent is removed. This does not create independent body-part damage volumes.

The ordinary entity-targeting path, client tracking, fluid behavior and multiplayer interaction still need a connected client/server playtest. A successful server GameTest does not prove those vanilla engine paths.

## Head-led motion and perception

The head leads gaze and environmental response. When perception is lost, `HeadSearch` retains the last perceived yaw/pitch as the centre of its search rather than snapping immediately to the body's forward direction. The neck follows with damping; the heavier torso responds more slowly. All authoritative spring state advances on the server tick.

`Surface` plans support-aware routes over floors, walls and ceilings. Route identity includes both the block position and support face. Targetless wandering selects reachable support-surface waypoints; it does not invent a combat target. The three behavior profiles share the same appearance and renderer; only server-side decision policy differs.

## Obstacle-clearing jump

`ObstacleJump` is a grounded locomotion action, separate from combat `Pounce` and elevated drop behavior. It applies only to a simple open floor gap directly ahead, whose width is measured between actual support boundaries and is between 2 and 9 blocks inclusive. It validates supported takeoff, a body-width landing footprint, and the complete swept path of authoritative head geometry (including registered hard head components) against blocks, fluids, unloaded chunks and world-border limits. It is not a low-obstacle jump.

The head must be aligned with the jump direction before launch. The controller keeps the jump action and existing procedural throw pose active during unsupported flight. The flight does not end on a fixed timer or when the head collider happens to touch a wall. It ends only when the body anchor reaches the planned landing surface while descending; only then does the ordinary `LAND` recovery begin.

The GameTest suite checks the candidate arc and the live server controller through launch, airborne pose persistence, landing and recovery. A live client test is still needed to tune the animation and feel.

## Environmental interaction

Door handling distinguishes a running shoulder impact from a slower arm-driven interaction. Trapdoors are opened rather than treated as ordinary breakable doors. Glass breaching plans an opening sized for the current posture and advances impacts through a server-owned plan. These systems must preserve `mobGriefing` and Forge block-destruction hooks.

Wildlife hunting is separate from player targeting. The current prey path is limited to the approved adult villagers, cows and sheep, uses the ordinary `LivingEntity` damage path, and never routes wildlife into the player grab/capture state.

## Audio and lower-muzzle effect

The sound bank currently contains 23 events and 35 clips. `VoiceCueScheduler` owns client playback and jaw timing; server AI decides when a cue is emitted. OGG timing checks validate duration against the jaw envelope, not audible direction, mix or event feel.

The lower-muzzle drip uses the Simple Blood particle when that optional client mod is present and its settings permit it. When it is absent or its API fails, DWELLER-CAVE emits a sparse built-in dark-red dust particle at the transformed lower jaw. This fallback is intentionally low-volume and does not copy or redistribute Simple Blood assets.

Third-party audio redistribution rights remain a separate release gate. A passing build does not grant those rights.

## Remaining acceptance work

- Playtest ordinary entity targeting and attack, fluids, tracking, pushes and removal with a real client connected to a Forge server.
- Calibrate head/neck/torso motion, appendage contact, jaw articulation, tight-cave clearance and the obstacle-jump landing pose in the actual renderer.
- Listen to every cue in context and verify direction, overlap, cooldown and impact timing.
- Complete the remaining staged decomposition of the large `Hunter` and `Skin` orchestration classes without changing behavior.
- Resolve third-party media permissions and world/config identifier migration before treating the artifact as distributable.

## Architectural ownership

| Concern | Authority |
| --- | --- |
| AI decisions and phase transitions | Server |
| Route planning and movement decisions | Server |
| Body simulation and authoritative segment transforms | Server |
| 19 primary region OBBs, 15 facial mesh parts, 12 claws, procedural parts; four primary head-region world colliders | Server |
| Rendering, interpolation and visual smoothing | Client |
| Audio playback and mouth presentation | Client, driven by synchronized cue state |
| Soft anatomical constraints | Body simulation |
| Vanilla entity broad-phase | Root AABB envelope |

No client-only geometry calculation may decide authoritative damage or movement.


## Non-negotiable implementation rules

See [Hard project requirements](PROJECT-HARD-REQUIREMENTS.md). Temporary fixes, parallel hitbox dimensions, approximate AABB confirmations, and retaining the old low-obstacle jump as a fallback are prohibited. Rendering and hit geometry must share one model-part source of truth.
