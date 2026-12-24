# Forge 1.20.1 multipart and anatomical collision audit

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Active branch:** `port/forge-1.20.1`  
**Latest passing verification:** [CI run #449](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51627655107), commit `790f650576eafadc5d4eac2721400c1ec1dd5437`. The Windows / JDK 17 workflow passed `gradlew build`, deterministic verification, all 16 required Forge GameTests, the JAR checksum step and artifact upload.

This document describes the current tested boundary. A green server GameTest batch is not a substitute for a connected client/server playtest.

## Parent and child entity model

The production `Hunter` is one parent entity with 19 cached `PartEntity` children. The child region order preserves the original first 18 ordinals; `JAW` was appended at the end so existing HEAD / NECK / TORSO and limb child IDs do not shift.

The 19 primary damage regions are:

- Central body: `WAIST`, `TORSO`, `NECK`, `SKULL`.
- Face: `MUZZLE`, `BRIDGE`, `JAW`.
- Arms: left and right upper arm, forearm and palm.
- Legs: left and right thigh, shin and foot.

The parent owns the child array and lifetime. Children are not independent mobs, do not have separate spawn/save lifecycles, and delegate accepted damage to the parent while retaining the selected anatomical region. Server GameTests verify unique IDs, per-child level lookup, broad-phase bounds, culling coverage, representative packet target resolution, and exactly-once parent damage.

## Shared pose and regional hit selection

`BodyPose` is advanced server-side. It publishes torso / neck / head positions and rotations, a synchronized jaw hinge, and twelve independent appendage mesh transforms. Arms and legs use the shared deterministic two-bone kinematics; their endpoints retain authored mesh lengths within the pose codec's 1/4096-block coordinate precision.

`BodyPoseCodec` bounds and synchronizes the appendage pose. The client interpolates snapshots and applies those same transforms to the procedural renderer. The jaw hinge is likewise synchronized from the server spring and interpolated by the renderer; it is not guessed independently on the client.

`AnatomyPose` turns the shared pose into oriented mesh volumes. It exposes per-region broad bounds, exact point containment, finite-segment intersection and nearest-region ray selection. Palms use the same wrist-frame quarter turn as the visible mesh. The server uses this snapshot for multipart placement and the OBB narrow phase.

The server melee resolver used by `hurtFromPart` consumes the attacker's eye position, view vector, `ENTITY_REACH`, creative reach bonus and actor context. It selects the nearest solved OBB and rejects a hit when the block line-of-sight check fails. Forge GameTests exercise the shared production resolver with a forward ray, a reverse ray and a real world-space occluding block.

## Block collision is deliberately separate

The hard block sweep is **not** the union of all damage parts. It is restricted to:

- `SKULL`
- `MUZZLE`
- `BRIDGE`

The articulated `JAW` remains an independent damage / selection OBB but is not a hard block collider. Its open hinge volume overlaps the soft torso envelope in ordinary articulated poses; making it a hard blocker caused a torso-only movement test to be blocked by the jaw. `NECK`, `TORSO`, `WAIST`, arms and legs are also non-blocking articulated geometry.

During `Hunter.travel`, `AnatomyCollision` sweeps the solved start/end head pose through block voxel shapes, clips to the longest safe movement prefix and temporarily disables the ordinary root collision only for the validated entity move. The prior `noPhysics` value is restored immediately afterward.

**Remaining limitation:** the posture-sized vanilla root AABB still exists for other vanilla queries and systems. The head-only sweep is the authoritative block test for the production travel step, but it has not yet been proven to replace every root-AABB consumer. Fluid interactions, all entity tracking behavior and multiplayer physics still need a dedicated in-game test.

## What CI actually verifies

Run #449 passed these 16 required Forge GameTests:

1. Connected-cave audio routing around a corner, but not through a sealed divider.
2. Corner-peek occlusion and eye-gap clearance.
3. Surface flank route through the available opening.
4. Floor-to-wall-to-ceiling route topology.
5. Staged glass breaching.
6. One-block obstacle jump.
7. Live head-only collision, safe-prefix clipping and non-blocking torso behavior.
8. Twelve linked appendage poses published by a live server Hunter, with 19-region AnatomyPose and synchronized jaw data.
9. Hunter multipart child registration, region bounds, packet-target checks and parent damage routing, including JAW.
10. Isolated multipart probe registration and damage routing.
11. Live Hunter traversal across floor, wall and ceiling.
12. Targetless autonomous wandering without prey.
13. Wildlife acquisition, gaze and damage against a cave villager.
14. Wildlife acquisition, gaze and damage against a cave sheep.
15. Wildlife acquisition, gaze and damage against a cave cow.
16. Vanilla Arrow attachment to a struck anatomical region, including NBT restoration, current-pose transform, direction preservation and release on parent removal.

The same run passed the deterministic checks for the 19-region geometry, two-bone IK, jaw hinge transform, ray selection, pose serialization and interpolation. The wildlife checks also passed for the species whitelist, damage policy, and production acquisition / bite path.

## Still unverified

The following claims are intentionally not marked complete:

- A real connected remote client selecting the intended child part with its render-time ray.
- Full networked `ServerGamePacketListenerImpl` dispatch and the complete `Player.attack` path over Netty. GameTests validate local packet target resolution and the shared resolver, not a live connection.
- Client tracking start/stop and stale-part cleanup during remote chunk unload/reload, death and dimension transitions.
- A dedicated-server plus remote-client session covering multipart latency and exactly-once damage.
- Every vanilla subsystem that may still query the posture-sized root AABB, including fluids and non-travel collision consumers.
- Visual calibration of limb / jaw transforms, client-only gaze and final clearance corrections in tunnels, wall and ceiling poses.
- Visual jitter and remote chunk unload/reload behavior for region-relative Arrow attachments; server NBT and current-pose transform are covered by GameTest #449.
- A complete coupled deformable-body / support-contact solver. The current server spring driver is bounded kinematic pose simulation, not a full rigid-body solver.

## Forge references

The implementation was audited against the pinned Forge 1.20.x source snapshot at commit `9bdb05a3ccdf1a2c849013fe3dac646d47083f37`:

- [Forge `IForgeEntity`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/common/extensions/IForgeEntity.java)
- [Forge `IForgeLevel`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/common/extensions/IForgeLevel.java)
- [Forge `PartEntity`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/entity/PartEntity.java)
- [Forge multipart debug example](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/test_old/java/net/minecraftforge/debug/entity/PartEntityTest.java)
- [Server-side part registration](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/server/level/ServerLevel.java.patch)
- [Client-side part tracking](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/client/multiplayer/ClientLevel.java.patch)
- [Level part selection queries](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/world/level/Level.java.patch)
- [Player attack redirection](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/world/entity/player/Player.java.patch)
