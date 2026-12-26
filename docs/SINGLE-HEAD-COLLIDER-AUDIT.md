# Current anatomical hitbox implementation and head-only world collision

> **Status:** This file describes the current Forge 1.20.1 branch implementation. The fixed primary rig plus built-in mesh catalogues are substantially beyond the original 19-region baseline, but they are not yet a fully generic renderer-owned model-part graph. The final requirement is specified in [PROJECT-HARD-REQUIREMENTS.md](PROJECT-HARD-REQUIREMENTS.md).

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Active branch:** `port/forge-1.20.1`

## Anatomical geometry and hit regions

Raymond remains one normal root entity. No `PartEntity` children or multipart probe are used.

The server-authored pose exposes 19 primary anatomical regions: torso, waist, neck, skull, muzzle, bridge, jaw, both upper arms, forearms and palms, both thighs, shins and feet. Each primary region has its own oriented geometry and hierarchical pose transform.

The pose also publishes **15 built-in facial mesh components** and **12 individual claws** as separately addressable mesh parts. Their dimensions and local transforms come from `AnatomyMeshCatalog` and `AnatomyGeometry`; the client renderer consumes the same component descriptions for the facial meshes and claws. The muzzle, bridge and jaw transforms are shared between `SkinFaceRenderer` and `AnatomyPose`. In particular, the jaw hit geometry follows the full articulated hinge angle rather than a half-angle approximation.

A separate server-authoritative `AnatomyPartRegistry` supports runtime procedural-part registration, updates, hierarchical parent transforms, removal (including descendants), persistence, and synchronized pose snapshots. Registered parts declare whether they are hittable and whether they may participate in hard world collision. Hard collision registration is constrained to parts descended from the skull. Every movement and ballistic-clearance query now consumes the complete `Hunter.anatomyPose()` snapshot, including registered parts; registry updates validate the candidate descendant graph before committing reparent operations.

Ray picking resolves the nearest intersection across primary regions, built-in facial components, claws, and registered procedural parts. Client attack selection uses the anatomical ray rather than treating the vanilla root box as the hit shape. The server independently resolves player melee and projectile hits against the current anatomical pose and checks block occlusion before accepting the damage hit. Accepted hits retain the part ID for hit feedback and arrow attachment. `hunterResolvesServerPlayerMeleeAgainstAnatomy` now covers the real server `DamageSource.playerAttack` route: it aims a `ServerPlayer` eye ray at the solved anatomy, asserts accepted damage and the exact nearest part ID, then inserts a solid block on the same ray and asserts that the occluded strike changes neither health nor hit sequence (Forge CI #660). This closes the server-side melee resolver's missing direct regression test; it does not prove the client input interceptor or the remote network round-trip.

## Vanilla root bounds and terrain collision

The root AABB remains a normal engine-compatible entity envelope. It does not confirm anatomical hits and does not perform hard terrain collision. The culling and pick bounds expand to cover the full solved anatomy, including components outside the ordinary root dimensions.

Hard terrain collision and head-fluid clearance use only the four separate primary head regions: `SKULL`, `MUZZLE`, `BRIDGE`, and `JAW`, plus any registered procedural parts explicitly marked world-collidable beneath the skull. The neck, torso, waist, limbs, palms, feet, facial details and claws remain soft pose or damage regions and do not become independent terrain blockers.

## Remaining architectural boundary

The implementation is not yet the final fully generic model-part graph. The 19 primary regions remain a fixed `AnatomyRegion` catalogue, and the built-in facial and claw catalogues are explicit shared definitions. The runtime registry is available, but arbitrary renderer-created parts are not yet automatically registered and removed by one universal renderer-owned lifecycle operation. That final consolidation must preserve the current server authority, parent transforms, exact geometry, and head-only collision rules.

Do not replace this remaining work with approximate root-AABB hits, placeholder boxes, separate duplicate geometry tables, or a return to Forge multipart child entities.

## Native lower-jaw blood droplets

Blood drops are registered by DWELLER-CAVE as its own Forge particle type, with an in-mod particle provider, sprite, and particle definition. The jaw renderer spawns the native particle after recent damage while health is below the configured threshold. Forge server configuration controls enablement, health threshold, damage window, and drip probability. No Simple Blood runtime lookup, reflection, or NeoForge-only API is used.

Particle appearance, density, and interpolation still require a real Forge client playtest.

## Automated verification

The Forge GameTest suite now contains 31 registered server test methods. CI #660 completed successfully on commit `66a176a3b28e5af3e6c5040ceee24d72cb022daf`; the job log contains 32 distinct `VORAX_GAMETEST_PASS` markers (some test methods emit more than one marker). Coverage includes the 19 primary regions, every built-in facial mesh component, all 12 claws, runtime procedural registration/removal, anatomy-derived pick bounds, head-only world collision, soft-torso non-blocking behavior, open-gap planner boundaries and real two-/nine-block server flights, the automatically selected HUNT jump, arrow NBT/pose/removal, nested head-collider reparent protection, runtime procedural head-collider movement clearance, and the added server player-melee/occlusion regression.

A passing server suite does not prove client visual calibration, ordinary remote-player attack selection, multiplayer tracking, fluid/push behavior, or audible balance. Those remain explicit in-game verification tasks.
