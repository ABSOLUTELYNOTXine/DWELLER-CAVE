# Single head OBB and landing-driven jump audit

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Active branch:** `port/forge-1.20.1`

This replaces the earlier Forge multipart approach. The old `HunterPart` child rig and `MultipartProbe` are removed from the active design.

## One physical hitbox

Raymond remains one normal `Hunter` entity. No `PartEntity` children are registered for the skull, neck, torso, arms, legs, jaw, or any other anatomical region.

`AnatomyPose` still resolves the 19 mesh regions because the procedural renderer and spring simulation need those transforms. These are not physical entity hitboxes. It builds one composite head collider from the solved skull, muzzle, bridge, and lower-jaw geometry. The mesh corners are transformed into the skull's local basis to produce a single oriented box.

The root's vanilla AABB is the broad-phase envelope of that OBB. The authoritative movement check uses the oriented shape and swept OBB-vs-block collision. Direct player melee rays and projectiles are tested against the same collider. The rest of the body remains soft visual / kinematic geometry and does not block the world.

This distinction matters: the AABB is not itself the precise narrow-phase hitbox. It only lets Minecraft find the entity as a candidate. The exact test is the one composite OBB.

## Obstacle jump

`ObstacleJump` is independent of combat `Pounce`. It considers low forward obstructions whose entry plane is 2–9 blocks ahead, chooses a supported landing beyond the obstacle, solves a ballistic launch velocity and samples the entire arc against the single head OBB.

The runtime controller integrates horizontal velocity and gravity. It does not use a per-jump countdown to end flight. While airborne, action `OBSTACLE_JUMP` remains active and the procedural renderer holds the existing throw pose. The controller exits that state only after it has left the ground, is descending, and the entity's feet contact a block collision surface. It then sends `LAND`, which starts the ordinary pose recovery.

## Optional Simple Blood integration

`ClientEffects.lip` runs at the rendered lower-jaw matrix. It checks the `simpleblood` mod ID, resolves the registered `simpleblood:blood_drip` particle, and calls Simple Blood's standard `ClientBloodParticleSpawner.emit` drip overload, the same low-health emission path used by its 1.21.1 NeoForge client. The integration follows the mod's global enable, low-health threshold, recent-damage window, drip-frequency and per-entity drip-intensity settings, plus each entity's low-health-drip permission and environmental no-bleed rule. Powder-type blood is not emitted. If Simple Blood is absent, disabled, or its particle/API is unavailable, DWELLER-CAVE emits no blood particle at all. No substitute particle, Simple Blood source, or asset is bundled.

## Automated checks required for this change

- `hunterUsesSingleCompositeHeadCollider`: one root entity, one root AABB envelope, and a ray through the composite head OBB.
- `hunterHeadCollisionUsesSolvedAnatomy`: exact OBB sweep, safe-prefix clipping, and unobstructed full movement.
- `hunterWorldColliderIgnoresSoftTorso`: a block that intersects only the former soft-body envelope does not block the head.
- `hunterExecutesObstacleJumpOverOneBlockRise`: controller launch, airborne throw-pose persistence, real block landing, and post-landing recovery.
- The existing surface traversal, glass, audio, wildlife, and wandering GameTests continue to run.

Passing the server suite does not prove visual calibration or all client-side targeting, tracking, and fluid interactions. Those still require an actual Forge client world.
