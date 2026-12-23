# Forge 1.20.1 multipart entity API audit

**Target:** Minecraft 1.20.1, Forge 47.4.28, Java 17.  
**Status:** Both the isolated multipart probe and production Hunter multipart are runtime-tested on Forge 47.4.28 / Java 17. CI run [#204](https://github.com/ABSOLUTELYNOTXine/DWELLER-CAVE/actions/runs/51440004864), commit `f77a1b6`, passed `checkBehavior`, all ten required Forge GameTests, checksum generation and JAR upload. Production Hunter now exposes eighteen independent `PartEntity` children; the current region test checks unique IDs, server registration, packet target lookup, OBB bounds, nearest-region ray selection, one accepted parent-damage route per child and full child cleanup. The isolated `MultipartProbe` remains a separate three-part API regression test. Live client tracking, client ray selection, network packet-handler dispatch and the full player attack path remain unverified.  
**Source snapshot inspected:** MinecraftForge `1.20.x`, commit `9bdb05a3ccdf1a2c849013fe3dac646d47083f37`. The pinned Forge build remains the final compatibility check.

## Parent entity contract

Forge extends Minecraft entities through `IForgeEntity`:

- `isMultipartEntity()` returns `true` for a multipart parent.
- `getParts()` returns the cached `PartEntity<?>[]`.
- Child parts are not saved or independently tracked. The parent owns their lifetime, positions, and client/server counterpart arrangement.
- The parent moves the child parts on both logical sides.

This fits Raymond as one real `Hunter` entity with cached child parts for the head, neck, trunk, waist, arms, hands, thighs, shins and feet. The children are parent-owned and are not separate saved or spawned mobs.

## World registration and queries

The Forge 1.20.x source patches show:

- `ServerLevel` maintains an ID-indexed part map. Its entity-added callback inserts the parent's parts; its removal callback removes them.
- The server avoids ticking each `PartEntity` as an independent entity.
- `ClientLevel` maintains its own part map. Parent tracking start inserts the parts, and tracking end removes them.
- `IForgeLevel#getPartEntities()` exposes the parts in the level.
- `Level` AABB queries consider both parts returned by a multipart parent and the level's part collection. The second path matters when a part overlaps the query but its parent bounds do not.
- `IForgeLevel` exposes `increaseMaxEntityRadius(double)`; the prototype must set an adequate query radius for the actual part layout instead of assuming the default is sufficient.

## Selection and damage routing

The Forge patch to `Player.attack(Entity)` first invokes `hurt(...)` on the selected `PartEntity`. The Forge debug `PartEntityTest` demonstrates the region-preserving route: the part's `hurt(DamageSource, float)` delegates to its parent exactly once. Later in `Player.attack`, Forge resolves the part's parent for post-hit weapon durability/enchantment handling; that later lookup does not replace the initial part damage target.

The intended route is:

1. Client ray selection returns one child part.
2. The interaction packet carries that part's entity ID.
3. Server resolution returns the matching child part.
4. The part delegates damage once to the parent.
5. The parent applies the authoritative region identifier and decides damage effects.

**Runtime-verified:** the isolated probe round-trips HEAD, NECK and TORSO packet targets. The production Hunter test performs the same child-ID lookup for all eighteen regions, checks nearest OBB ray selection, and verifies that every child delegates one accepted damage call to the parent. CI #200/#204 passed the marker-gated production multipart test.

**Still open:** these server tests do not run a real network connection, `ServerGamePacketListenerImpl` dispatch, client ray selection or the complete `Player.attack` path. Dedicated-server/client coverage must prove the client selects the intended child and the network attack applies damage exactly once.

## Part construction and packet IDs

This repository retains a separate `vorax:multipart_probe` test entity based on the Forge debug example. It has HEAD, NECK and TORSO parts and records `LastPartHit` / `PartHitCount` in parent persistent data. Production `Hunter` has its own eighteen cached children driven by `AnatomyPose` and `BodyPose`; the probe remains a small Forge API regression test.

Forge's debug `PartEntityTest` uses this pattern:

- Construct and cache child objects in the parent constructor.
- Return the same array from `getParts()`.
- Make parts pickable.
- Override `hurt` to delegate to the parent.
- Override `is(Entity)` so the part recognizes itself and its parent.
- Return `false` from `shouldBeSaved()`.
- Do not spawn child packets independently; the example's `getAddEntityPacket()` throws `UnsupportedOperationException`.
- Override the parent's `recreateFromPacket(ClientboundAddEntityPacket)` and assign child IDs using the same `i + packet.getId()` pattern as the Forge 1.20.x debug example.

This is a reference pattern, not proof of a fully accepted client lifecycle. The pinned Forge 47.4.28 child-ID scheme is exercised by both the isolated probe and the production Hunter's eighteen-part GameTest. Live client tracking, interpolation under latency and full network attack routing remain separate acceptance tests.

## Raymond implementation boundary

The current runtime still has one posture-sized root `Hunter` AABB for world movement. It is separate from the eighteen damage-only children (HEAD, MUZZLE, BRIDGE, NECK, TORSO, WAIST and twelve appendage regions). `BodyPose` and `AnatomyPose` publish server-authored transforms for four central regions and twelve limb regions; shared two-bone kinematics drives the limbs, server clearance fits their OBBs against cave geometry, and packed limb transforms are synchronized for client interpolation. The renderer consumes synchronized limb transforms when the complete set is present. Muzzle and bridge now have independent renderer-derived mesh transforms and production PartEntity regions. The animated jaw remains grouped with SKULL until its hinge angle is moved into the shared server-authoritative pose; the central head/neck/trunk still needs live visual calibration.

The implemented order is: stable root anchor and six-face BodyFrame; server central/appendage transforms; shared two-bone IK; eighteen cached PartEntity children; geometry-sized broad-phase bounds; nearest-hit OBB selection and parent damage routing. Parts remain separate from block collision and independent saving. Remaining work includes the dynamic jaw, arrow attachment, live client selection, multiplayer and the final head-led world-collision solution.

Multipart parts are for hit selection. They are **not** a replacement for the world-block collider, soft body constraints, or a server-authoritative head sweep.

## Probe test procedure

1. In a Forge 1.20.1 world, run `/summon vorax:multipart_probe ~ ~ ~`.
2. Toggle F3+B and confirm the three child boxes are distinct and follow the parent.
3. Attack head, neck, and torso separately.
4. Run `/data get entity @e[type=vorax:multipart_probe,sort=nearest,limit=1] ForgeData`.
5. Inspect the four `Multipart*Id` fields to record the server-side IDs. Then confirm `LastPartHit` matches the selected region and `PartHitCount` increments exactly once per accepted hit. CI additionally round-trips `ServerboundInteractPacket` for every part and verifies `getTarget(ServerLevel)` returns that exact child object. The in-game attack still validates client ray selection and complete packet-handler / `Player.attack` behavior.
6. Repeat with a dedicated server and remote client to verify server target-ID resolution.

CI #204 passed the historical production sixteen-region GameTest and the separate isolated probe. The eighteen-region extension is pending the current marker-gated CI run. Record live dedicated-server/client results separately; they are not covered by these server GameTests.

## Required acceptance tests

- Parent add/remove registers and unregisters every part on the server.
- Client parent tracking adds/removes the same part IDs.
- Parent unload, reload, death, discard, and chunk-border transitions leave no stale entries.
- AABB queries find a part even when the parent root bounds do not overlap the query.
- All eighteen implemented central/facial/limb regions are selectable through broad-phase AABBs and nearest OBB selection; live testing must extend coverage to standing, crouching, turning, climbing and jumping.
- A serverbound attack resolves the correct child ID and causes exactly one parent damage call with the correct region.
- Parent-root interaction still works and does not double-apply a child hit.
- Parts do not block players, push entities, affect pathfinding, or collide with blocks.
- No child is independently saved, spawned, or ticked.
- Tracking and interpolation remain correct in multiplayer at different latencies.

Server-side eighteen-region damage selection is implemented and automatically tested. Projectile sweep resolution is covered by marker-gated GameTests; native Player.attack critical forwarding uses one CriticalHitEvent listener for PartEntity targets; the child resolver never re-applies Forge's damage modifier. Regional damage is not release-complete until live client ray selection, network attack routing, facial submeshes, arrow attachment and in-world behavior are verified.

## Source references

- [Forge `IForgeEntity`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/common/extensions/IForgeEntity.java)
- [Forge `IForgeLevel`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/common/extensions/IForgeLevel.java)
- [Forge `PartEntity`](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/main/java/net/minecraftforge/entity/PartEntity.java)
- [Forge multipart debug example](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/src/test_old/java/net/minecraftforge/debug/entity/PartEntityTest.java)
- [Server-side part registration](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/server/level/ServerLevel.java.patch)
- [Client-side part tracking](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/client/multiplayer/ClientLevel.java.patch)
- [Level part selection queries](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/world/level/Level.java.patch)
- [Player attack redirection](https://github.com/MinecraftForge/MinecraftForge/blob/9bdb05a3ccdf1a2c849013fe3dac646d47083f37/patches/minecraft/net/minecraft/world/entity/player/Player.java.patch)
