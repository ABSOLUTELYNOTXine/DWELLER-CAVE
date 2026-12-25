# Hard project requirements: Raymond

These requirements are non-negotiable. They define the intended implementation, not merely the current code state. Do not weaken them to make a test pass or keep an incomplete system alive.

## 1. Engineering rule: no workarounds

Temporary patches, bandaids, hacks, placeholder hitboxes, fake behavior, hard-coded exception lists and "we will replace this later" solutions are prohibited. Do not rename an incorrect implementation and call it complete. Find and fix the responsible source of truth. Prefer a complete, testable subsystem over a sequence of local corrections that conceal the underlying defect.

A passing compilation is not proof that movement, collision or the renderer is correct. Changes need focused automated tests and, where visuals or live AI matter, an in-game verification record.

## 2. Open-gap jump: exact 2–9 block rule

Raymond must jump when a simple open floor gap lies directly between him and his committed destination and ordinary walking / climbing cannot cross that same unsupported interval.

The width is measured **from the physical takeoff support boundary to the physical opposite-side landing support boundary**, projected along the intended horizontal travel direction. It is not:
- distance from Raymond to the near edge;
- distance to a wall or obstacle;
- distance from the root to a block hit by a ray;
- length of the full route to the player.

Eligibility is inclusive: **2.0 through 9.0 blocks**. A gap below 2 blocks is not a jump case. A gap above 9 blocks is not a jump case. Do not silently expand either boundary with a gameplay tolerance.

A valid launch also requires:
- stable support at the takeoff edge;
- a real unsupported interval on the direct pursuit line;
- a supported landing platform on the far side, large enough for the creature's landing footprint;
- no intervening wall, ceiling, fluid, unloaded chunk or world-border violation along the complete swept head path;
- a bounded ballistic trajectory that reaches the landing platform without damaging the target.

This is a dedicated locomotion action, not combat `Pounce`, and it deals no attack damage. The procedural throw pose remains active for the whole unsupported flight and ends only after actual landing support is confirmed. Ordinary blocks, doors, trapdoors, gates, cobwebs and tagged glass remain handled by normal locomotion or their dedicated interactions. Do not jump over an ordinary obstacle merely because it happens to be near the route.

Required automated coverage:
- 1-block gap: rejected;
- 2-block gap: accepted;
- 9-block gap: accepted;
- 10-block gap: rejected;
- no real gap / ordinary obstacle: rejected;
- unsafe landing footprint, blocked head trajectory, fluid, unloaded chunk and world border: rejected;
- live controller maintains the jump pose until actual far-side landing.

## 3. Accurate hitboxes derived from the actual model

Every rendered model part must have its own accurate hit geometry. It follows that part's actual mesh geometry and the complete parent-to-child transform chain, including position, orientation, pivot and procedural animation.

For a cuboid mesh, use the exact transformed cuboid (oriented box / equivalent exact narrow-phase geometry). For a non-cuboid mesh or thin detail, use collision geometry that actually matches that mesh. Do not replace a curved, irregular, thin or compound part with an enclosing AABB and pretend the fit is accurate.

The render mesh and its hit geometry must come from one shared model-part definition. Do not maintain separate manual lists of part sizes, parent relationships, pivots, or offsets for rendering and collision. The server-authoritative pose and client renderer must evaluate the same hierarchy and transforms.

Procedural part lifecycle is automatic:
- when a model part is created at runtime, its geometry and transform enter the hitbox registry in that same lifecycle operation;
- while the part animates, its hit geometry follows the exact current pose;
- when the part is removed, its hit geometry is removed as well;
- no stale hitbox remains after a procedural part disappears.

Ray picking, melee/projectile validation, swept movement and embedded-arrow attachment use the registered per-part geometry and resolve the nearest actual part. Broad-phase bounds may reduce candidate work, but an AABB test can never be the final proof of a hit or collision.

The current implementation is beyond the original fixed 19-OBB baseline: it resolves 19 primary region OBBs, 15 separately tracked facial mesh components, 12 individual claw hit shapes, and a server-authoritative registry for additional procedural parts. These built-in catalogues and the runtime registry have geometry, parent transforms, hit queries, synchronization and lifecycle coverage; movement and ballistic clearance consume the merged `Hunter.anatomyPose()` snapshot. This still does **not** complete the requirement above: the primary region enum and built-in component catalogues remain explicitly declared rather than being emitted automatically by one universal renderer-owned model-part lifecycle. Keep the generic model-part graph as outstanding work. Do not treat the existing catalogues as a waiver for arbitrary future renderer-created parts.

## 4. Vanilla entity AABB is non-authoritative

Keep the ordinary entity AABB only as an engine-compatible envelope / broad-phase query bound. It must have no gameplay authority:
- no block collision;
- no movement clipping;
- no hit confirmation;
- no damage selection;
- no substitution for any model-part hit geometry.

The existing no-physics root movement must remain independent from this envelope. Any narrow-phase result is decided by the accurate model-part geometry.

## 5. Separate damage geometry from terrain blocking

Every model part can be resolved as an accurate hit region. Terrain blocking remains restricted to actual head geometry, preserving the approved head-first collision design. Neck, torso, waist, arms, legs and appendages remain soft pose/inertia regions and never become rigid world blockers or alter root locomotion.

The head's separate parts keep their own geometry. Do not merge them into one approximate head box. The root AABB is not a collider.

## 6. Procedural body pose must stay anatomically correct

The renderer and hit geometry must use the same joint hierarchy. A mesh's long-axis alignment quaternion is not interchangeable with the root-relative rotation of its skeleton joint. Never compose a solved mesh-alignment rotation as though it were another joint rotation.

The head-to-neck and neck-to-torso chain uses inertia / visual lag rather than turning every soft segment into a rigid terrain collider. A bent or downward-folded model must be debugged at the pose source and transform composition. Do not move hitboxes to disguise a bad rendered pose.

## 7. Verification and reporting

For every change, record:
- the actual rule being tested;
- the boundary / negative case;
- the Forge GameTest or deterministic check that covers it;
- CI result and exact commit;
- remaining live in-game checks.

Never report a feature as complete because it compiles or because one positive test passes. Distinguish implemented, automatically tested, and visually verified behavior.
